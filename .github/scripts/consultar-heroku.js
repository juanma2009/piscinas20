// Consultar Heroku en solo lectura desde GitHub Actions (encargo #189).
// Guía: docs/guias/consultar-heroku.md · Spec: docs/proyecto/specs/P-189-consultar-heroku.md
//
// Lo ejecuta .github/workflows/consultar-heroku.yml (solo workflow_dispatch) con
// actions/github-script. Lee, sin cambiar nada, de la app «taller»:
//  - releases, builds, formación y dynos (Platform API, token --scope read);
//  - las líneas «Migraciones:» del registro de la release (Flyway, P-166);
//  - el registro de la app, del que SOLO se publican recuentos (repo público);
//  - los despliegues que la integración de Heroku publica en GitHub;
//  - una lista cerrada de consultas SQL (.github/heroku-consultas/*.sql) en una
//    transacción de solo lectura, con la credencial de solo lectura.
//
// Seguridad:
//  - Lista blanca de llamadas: apiGet() (solo GET a rutas fijas) y crearSesionLog()
//    (POST /apps/taller/log-sessions, única excepción). Cualquier otra lanza error.
//    Nunca se llama a /config-vars.
//  - Los secretos (token, URL de BD, usuario, contraseña, host) y las URL firmadas
//    se enmascaran con core.setSecret en cuanto se conocen, y el informe pasa por
//    un comprobador que impide publicarlo si contiene alguno.
//  - Los inputs llegan por variables de entorno y se validan con lista blanca.
//  - psql se lanza con execFile (sin shell); la conexión va en variables PG* del
//    proceso hijo, nunca en argumentos.
//  - El informe ya comprobado se publica en el Job summary, en el artefacto y,
//    tal cual, en el registro del job (grupo «Informe», entre
//    «=== INFORME CONSULTAR HEROKU ===» y «=== FIN INFORME ===»), para poder
//    leerlo con `gh api .../actions/jobs/<id>/logs`. Nunca CSV crudos.
//  - El job termina SIEMPRE en verde: los problemas se avisan con core.warning.

'use strict';

const fs = require('fs');
const os = require('os');
const path = require('path');
const childProcess = require('child_process');
const crypto = require('crypto');

const APP = 'taller';
const API = 'https://api.heroku.com';
const ACCEPT = 'application/vnd.heroku+json; version=3';
const TIEMPO_API_MS = 20000;
const TIEMPO_FLUJO_MS = 30000;
const MAX_FLUJO_BYTES = 2 * 1024 * 1024;
const MAX_FILAS = 200;
const MAX_CELDA = 200;

// Únicas rutas GET permitidas en api.heroku.com.
const RUTAS_GET = [
  new RegExp(`^/apps/${APP}/releases$`),
  new RegExp(`^/apps/${APP}/releases/[0-9]{1,6}$`),
  new RegExp(`^/apps/${APP}/builds$`),
  new RegExp(`^/apps/${APP}/formation$`),
  new RegExp(`^/apps/${APP}/dynos$`),
];
// Única llamada que no es GET (sesión de lectura temporal del registro; no cambia la app).
const RUTA_LOG_SESSIONS = `/apps/${APP}/log-sessions`;

const RE_CONSULTAS = /^(todas|ninguna|[a-z0-9-]+(,[a-z0-9-]+){0,9})$/;
const RE_NOMBRE_CONSULTA = /^[a-z0-9-]+$/;
const RE_RELEASE = /^[0-9]{1,6}$/;
const RE_LINEAS = /^[0-9]{1,3}$/;
const RE_HASH = /^[0-9a-f]{7,40}$/i;

// Palabras que no puede contener una consulta de la lista (CA 7).
const PALABRAS_PROHIBIDAS = [
  'insert', 'update', 'delete', 'merge', 'truncate', 'drop', 'alter', 'create', 'grant', 'revoke',
  'copy', 'call', 'do', 'set', 'reset', 'lock', 'vacuum', 'listen', 'notify', 'pg_terminate_backend',
  'pg_cancel_backend', 'pg_read_file', 'pg_ls_dir', 'dblink', 'set_config', 'nextval', 'setval',
];
// Familias de funciones y construcciones prohibidas (además de las palabras).
const PATRONES_PROHIBIDOS = [
  [/\blo_\w+/i, 'funciones lo_* (objetos grandes)'],
  [/\bdblink\w*/i, 'funciones dblink*'],
  [/\bpg_read_\w+/i, 'funciones pg_read_* (lectura de ficheros)'],
  [/\bpg_ls_\w+/i, 'funciones pg_ls_* (listado de ficheros)'],
  [/\bpg_stat_file\b/i, 'pg_stat_file'],
  [/\bpg_file_\w+/i, 'funciones pg_file_*'],
  [/\bpg_sleep\w*/i, 'funciones pg_sleep*'],
  [/\bpg_(?:terminate|cancel)_backend\b/i, 'funciones que paran sesiones'],
  [/\bpg_(?:reload_conf|rotate_logfile|switch_wal|promote)\b/i, 'funciones de administración'],
  [/\bpg_advisory\w*/i, 'bloqueos consultivos'],
  [/\bpg_notify\b/i, 'pg_notify'],
  [/\bpg_(?:create|drop|replication|logical)\w*/i, 'funciones de replicación'],
  [/\bquery_to_\w+/i, 'funciones query_to_* (ejecutan texto como consulta)'],
  [/\b(?:execute|prepare|deallocate|refresh|cluster|reindex|analyze|discard|checkpoint|load|import|security|comment)\b/i, 'una orden que no es de consulta'],
  [/\binto\b/i, 'SELECT … INTO'],
  [/\bfor\s+(?:no\s+key\s+)?(?:update|share|key\s+share)\b/i, 'bloqueos FOR UPDATE/SHARE'],
  [/\bcopy\w*/i, 'COPY'],
];

// Columnas que no puede devolver una consulta (datos personales, CA 8).
const RE_COLUMNA_PERSONAL = /(nombre|apellido|email|telefono|movil|direccion|nif|dni|password|token|nfactura)/i;

const AVISO_PUBLICO = '> **Repositorio público: este informe es visible para cualquiera.** Solo contiene estado y recuentos; '
  + 'sin variables de configuración, sin datos personales y sin secretos.';

// ------------------------------------------------------------ utilidades puras

/** Valida los inputs del workflow (llegan por env, nunca interpolados en run:). */
function validarInputs(env) {
  const errores = [];
  const consultasTxt = (env.CONSULTAS === undefined || env.CONSULTAS === '' ? 'todas' : String(env.CONSULTAS)).trim();
  let consultas = { modo: 'error', nombres: [] };
  if (!RE_CONSULTAS.test(consultasTxt)) {
    errores.push('consultas: solo se admite «todas», «ninguna» o hasta 10 nombres con letras minúsculas, números y guiones separados por comas, sin espacios.');
  } else if (consultasTxt === 'todas' || consultasTxt === 'ninguna') {
    consultas = { modo: consultasTxt, nombres: [] };
  } else {
    const nombres = consultasTxt.split(',');
    if (new Set(nombres).size !== nombres.length) errores.push('consultas: hay nombres repetidos.');
    else consultas = { modo: 'lista', nombres };
  }

  const lineasTxt = (env.LINEAS_LOG === undefined || env.LINEAS_LOG === '' ? '100' : String(env.LINEAS_LOG)).trim();
  let lineas = null;
  if (!RE_LINEAS.test(lineasTxt) || Number(lineasTxt) > 200) errores.push('lineas_log: debe ser un número entero de 0 a 200.');
  else lineas = Number(lineasTxt);

  const releaseTxt = (env.RELEASE || '').trim();
  let release = null;
  let releaseOk = true;
  if (releaseTxt !== '') {
    if (RE_RELEASE.test(releaseTxt)) release = Number(releaseTxt);
    else { releaseOk = false; errores.push('release: debe ser un número de versión (hasta 6 cifras) o quedar vacío.'); }
  }
  return { consultas, lineas, release, releaseOk, errores };
}

/** Partes secretas de una URL de base de datos (para enmascarar). */
function partesUrlBd(url) {
  try {
    const u = new URL(url);
    return {
      usuario: decodeURIComponent(u.username || ''),
      clave: decodeURIComponent(u.password || ''),
      host: u.hostname || '',
      puerto: u.port || '5432',
      bd: decodeURIComponent((u.pathname || '/').slice(1)),
      sslmode: u.searchParams.get('sslmode') || 'require',
    };
  } catch (e) {
    return null;
  }
}

/** Entorno mínimo del proceso psql: conexión en variables PG*, nada heredado (ni el token). */
function entornoPsql(url, extra = {}) {
  const p = partesUrlBd(url);
  if (!p) throw new Error('la URL de la base de datos no tiene un formato válido');
  return {
    PATH: process.env.PATH || '/usr/bin:/bin',
    PGHOST: p.host,
    PGPORT: p.puerto,
    PGUSER: p.usuario,
    PGPASSWORD: p.clave,
    PGDATABASE: p.bd,
    PGSSLMODE: p.sslmode,
    PGCONNECT_TIMEOUT: '10',
    PGAPPNAME: 'consultar-heroku',
    PGOPTIONS: '-c default_transaction_read_only=on -c statement_timeout=15000 -c idle_in_transaction_session_timeout=30000',
    ...extra,
  };
}

/** Quita los comentarios «--» y los bloques. */
function sinComentarios(sql) {
  return sql.replace(/\/\*[\s\S]*?\*\//g, ' ').replace(/--[^\n]*/g, ' ');
}

/** Análisis estático de una consulta de la lista (CA 7). Devuelve los problemas encontrados. */
function revisarConsulta(sql) {
  const problemas = [];
  if (!/^\s*--\s*Descripci[oó]n:\s*\S/m.test(sql)) problemas.push('falta la cabecera «-- Descripción:»');
  if (!/^\s*--\s*Origen:\s*\S/m.test(sql)) problemas.push('falta la cabecera «-- Origen:»');
  const cuerpo = sinComentarios(sql).trim().replace(/;\s*$/, '');
  if (!/^(select|with)\b/i.test(cuerpo)) problemas.push('no empieza por SELECT o WITH');
  if (cuerpo.includes(';')) problemas.push('tiene más de una sentencia («;» intermedio)');
  if (cuerpo.includes('\\')) problemas.push('contiene «\\» (metacomandos de psql)');
  for (const p of PALABRAS_PROHIBIDAS) {
    if (new RegExp(`\\b${p}\\b`, 'i').test(cuerpo)) problemas.push(`contiene la palabra prohibida «${p}»`);
  }
  for (const [re, que] of PATRONES_PROHIBIDOS) {
    if (re.test(cuerpo)) problemas.push(`contiene ${que}`);
  }
  return problemas;
}

/** Consultas disponibles: ficheros <nombre>.sql de la carpeta (sin subcarpetas: pruebas/ se ignora). */
function consultasDisponibles(dir) {
  try {
    return fs.readdirSync(dir, { withFileTypes: true })
      .filter((d) => d.isFile() && d.name.endsWith('.sql') && RE_NOMBRE_CONSULTA.test(d.name.slice(0, -4)))
      .map((d) => d.name.slice(0, -4))
      .sort();
  } catch (e) {
    return [];
  }
}

/** Versiones de los scripts V<número>__*.sql de db/migration. */
function versionesRepositorio(dir) {
  try {
    return fs.readdirSync(dir)
      .map((f) => /^V([0-9]+)__.+\.sql$/.exec(f))
      .filter(Boolean)
      .map((m) => Number(m[1]))
      .sort((a, b) => a - b);
  } catch (e) {
    return [];
  }
}

/** Saneado de cualquier texto de un registro antes de publicarlo. */
function sanear(texto) {
  return String(texto == null ? '' : texto)
    .replace(/\b(?:postgres(?:ql)?|mysql|redis|rediss|amqps?):\/\/\S+/gi, '[oculto]')
    .replace(/\bBearer\s+\S+/gi, 'Bearer [oculto]')
    .replace(/\b(token|password|passwd|pwd|secret|clave|contrase(?:ñ|n)a|api[_-]?key)(\s*[=:]\s*)("[^"]*"|'[^']*'|\S+)/gi, '$1$2[oculto]')
    .replace(/\b(password|token|secret|clave)\b/gi, '[oculto]')
    .replace(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, '[oculto]')
    .replace(/\b(?:[0-9]{1,3}\.){3}[0-9]{1,3}\b/g, '[oculto]')
    .replace(/\b(?:[0-9a-f]{0,4}:){2,7}[0-9a-f]{0,4}\b/gi, (m) => (m.includes('::') || (m.match(/:/g) || []).length >= 4 ? '[oculto]' : m))
    .replace(/\+[0-9]{2}[\s.-]?[0-9]{2,3}[\s.-]?[0-9]{3}[\s.-]?[0-9]{3,4}\b/g, '[oculto]')
    .replace(/\b[6789][0-9]{2}[\s.]?[0-9]{3}[\s.]?[0-9]{3}\b/g, '[oculto]')
    .replace(/\b[A-Za-z0-9_-]{32,}\b/g, '[oculto]');
}

/** Sustituye cualquier valor secreto (de 4 o más caracteres) por ***. */
/** Formas en que puede aparecer un secreto: tal cual y codificado para URL. */
function variantesSecreto(s) {
  const v = new Set([s]);
  try { v.add(encodeURIComponent(s)); } catch (e) { /* carácter suelto no codificable */ }
  try { v.add(decodeURIComponent(s)); } catch (e) { /* no estaba codificado */ }
  return [...v].filter((x) => x.length >= 4);
}

function escaparRegex(s) {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** Sustituye cualquier valor secreto (de 4 o más caracteres) por ***, sin distinguir mayúsculas y también codificado para URL. */
function ocultarSecretos(texto, secretos) {
  let t = String(texto == null ? '' : texto);
  const lista = [...new Set((secretos || []).filter((s) => typeof s === 'string' && s.length >= 4).flatMap(variantesSecreto))]
    .sort((a, b) => b.length - a.length);
  for (const s of lista) t = t.replace(new RegExp(escaparRegex(s), 'gi'), '***');
  return t;
}

/** Texto normalizado para comparar: minúsculas y sin espacios ni saltos de línea. */
function normalizar(t) {
  return String(t || '').toLowerCase().replace(/\s+/g, '');
}

/**
 * Comprobador (CA 9): valores secretos que aparecen en el texto. Detecta el valor
 * sin distinguir mayúsculas, codificado para URL y partido por espacios o saltos
 * de línea. Ante la duda, cuenta como fuga (el informe no se publica).
 */
function secretosEnTexto(texto, secretos) {
  const t = normalizar(texto);
  return (secretos || []).filter((s) => typeof s === 'string' && s.length >= 4
    && variantesSecreto(s).some((v) => { const n = normalizar(v); return n.length >= 4 && t.includes(n); }));
}

/** Celda de tabla Markdown sin HTML ni saltos. */
function celda(v) {
  let s = v === null || v === undefined ? '' : String(v);
  s = s.replace(/[\r\n]+/g, ' ').replace(/\|/g, '\\|').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/`/g, "'");
  return s.length > MAX_CELDA ? `${s.slice(0, MAX_CELDA)}…` : s;
}

function tabla(cabecera, filas) {
  if (!filas.length) return '_Sin filas._';
  return [
    `| ${cabecera.map(celda).join(' | ')} |`,
    `|${cabecera.map(() => '---').join('|')}|`,
    ...filas.map((f) => `| ${f.map(celda).join(' | ')} |`),
  ].join('\n');
}

/** CSV (RFC 4180, el de psql --csv) a filas. */
function parsearCsv(texto) {
  const filas = [];
  let fila = [];
  let campo = '';
  let comillas = false;
  const t = String(texto || '');
  for (let i = 0; i < t.length; i++) {
    const c = t[i];
    if (comillas) {
      if (c === '"' && t[i + 1] === '"') { campo += '"'; i++; } else if (c === '"') comillas = false; else campo += c;
    } else if (c === '"') comillas = true;
    else if (c === ',') { fila.push(campo); campo = ''; } else if (c === '\n' || c === '\r') {
      if (c === '\r' && t[i + 1] === '\n') i++;
      fila.push(campo); filas.push(fila); fila = []; campo = '';
    } else campo += c;
  }
  if (campo !== '' || fila.length) { fila.push(campo); filas.push(fila); }
  return filas;
}

function aCsv(filas) {
  return filas.map((f) => f.map((v) => {
    const s = v === null || v === undefined ? '' : String(v);
    return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  }).join(',')).join('\n') + (filas.length ? '\n' : '');
}

/** Descripción de una release sin nombres de variables de configuración. */
// Solo se publican descripciones de patrones conocidos y seguros; el resto, un texto genérico.
function descripcionRelease(d) {
  const s = String(d || '').trim();
  if (/^(Set|Remove|Unset)\b.*\bconfig\s+vars?\b/i.test(s) || /config\s+vars?/i.test(s)) return 'Cambio de variables de configuración';
  let m = /^Deploy\s+([0-9a-f]{7,40})$/i.exec(s);
  if (m) return `Deploy ${m[1].slice(0, 8).toLowerCase()}`;
  m = /^Rollback to (v[0-9]{1,6})$/i.exec(s);
  if (m) return `Rollback to ${m[1]}`;
  if (/^(Attach|Detach|Update)\s+.*\bby\s+/i.test(s) || /add-?on|\battach|\bdetach/i.test(s)) return 'Cambio de add-ons';
  if (/^Promote\b/i.test(s)) return 'Promoción desde otra app';
  if (/^Initial release$/i.test(s)) return 'Initial release';
  if (/^Enable Logplex$/i.test(s)) return 'Enable Logplex';
  return 'Otro cambio (descripción no publicada)';
}

/** Filtra el registro de la release: solo «Migraciones:» y arranque/fin del proceso release. */
function filtrarRegistroRelease(texto) {
  const lineas = String(texto || '').split(/\r?\n/);
  const out = [];
  for (const l of lineas) {
    let m = /Migraciones:.*$/.exec(l);
    if (m) { out.push(sanear(m[0]).slice(0, 300)); continue; }
    // Solo la frase fija (no el comando ni el resto de la línea).
    m = /exited with status [0-9]{1,3}/i.exec(l)
      || /Release command executing|Running release command|Release command (?:completed|failed)/i.exec(l);
    if (m) out.push(m[0]);
  }
  return out;
}

/** Versiones aplicadas o informadas en las líneas «Migraciones:». */
function versionesEnRegistro(lineas) {
  const aplicadas = [];
  let actual = null;
  for (const l of lineas) {
    let m = /aplicado V([0-9]+)/.exec(l);
    if (m) aplicadas.push(Number(m[1]));
    m = /(?:versión actual|no hay scripts pendientes \(versión) ([0-9]+)/.exec(l);
    if (m) actual = Number(m[1]);
  }
  return { aplicadas, actual };
}

const EVENTOS_DYNO = [
  [/Starting process/i, 'arranque'],
  [/State changed from \w+ to up/i, 'levantado'],
  [/State changed from \w+ to crashed/i, 'caída'],
  [/State changed from \w+ to down/i, 'parado'],
  [/Restarting|Cycling/i, 'reinicio'],
  [/Stopping (?:all processes|process)/i, 'parada'],
  [/Idling/i, 'reposo'],
];

/**
 * Registro de la app: SOLO recuentos (decisión P2, repositorio público).
 * Nada de texto libre: niveles ERROR/WARN de app[...], códigos H/R/L de Heroku,
 * clases de estado del router y eventos de dyno de un catálogo cerrado.
 */
function resumirRegistroApp(texto) {
  const r = { lineas: 0, niveles: {}, codigos: {}, router: {}, eventos: {} };
  const sumar = (o, k) => { o[k] = (o[k] || 0) + 1; };
  for (const l of String(texto || '').split(/\r?\n/)) {
    if (!l.trim()) continue;
    r.lineas++;
    const m = /^\S+\s+(app|heroku)\[([^\]]+)\]:\s?(.*)$/.exec(l);
    if (!m) continue;
    const [, origen, proceso, resto] = m;
    if (origen === 'app') {
      const n = /^.{0,60}?\b(ERROR|WARN)\b/.exec(resto);
      if (n) sumar(r.niveles, n[1]);
      continue;
    }
    const codigo = /\bcode=([HRL][0-9]{2})\b/.exec(resto) || /\bError ([HRL][0-9]{2})\b/.exec(resto);
    if (codigo) sumar(r.codigos, codigo[1]);
    if (proceso === 'router') {
      const st = /\bstatus=([1-5])[0-9]{2}\b/.exec(resto);
      if (st) sumar(r.router, `${st[1]}xx`);
      continue;
    }
    const salida = /Process exited with status ([0-9]{1,3})\b/.exec(resto);
    if (salida) { sumar(r.eventos, `salida (estado ${salida[1]})`); continue; }
    for (const [re, nombre] of EVENTOS_DYNO) {
      if (re.test(resto)) { sumar(r.eventos, nombre); break; }
    }
  }
  return r;
}

function esUrlFirmadaHeroku(u) {
  try {
    const x = new URL(u);
    return x.protocol === 'https:' && (x.hostname === 'heroku.com' || x.hostname.endsWith('.heroku.com'));
  } catch (e) {
    return false;
  }
}

function senal(ms) {
  return typeof AbortSignal !== 'undefined' && AbortSignal.timeout ? AbortSignal.timeout(ms) : undefined;
}

function motivoRed(e) {
  return e && (e.name === 'TimeoutError' || e.name === 'AbortError') ? 'tiempo agotado' : 'error de red';
}

class ErrorApi extends Error {
  constructor(status, id) {
    super(`HTTP ${status}${id ? ` (${id})` : ''}`);
    this.status = status;
    this.idError = id || '';
  }
}

// ------------------------------------------------------------------ consulta

class ConsultaHeroku {
  constructor({ github, context, core, env, fetchFn, execFileFn, dormir }) {
    this.github = github;
    this.core = core;
    this.context = context;
    this.env = env || process.env;
    this.fetch = fetchFn || fetch;
    this.execFile = execFileFn || childProcess.execFile;
    this.dormir = dormir || ((ms) => new Promise((r) => setTimeout(r, ms)));
    const ws = this.env.GITHUB_WORKSPACE || process.cwd();
    this.token = this.env.HEROKU_API_KEY_LECTURA || '';
    this.urlBd = this.env.HEROKU_DB_LECTURA_URL || '';
    this.dirConsultas = this.env.DIR_CONSULTAS || path.join(ws, '.github', 'heroku-consultas');
    this.dirMigraciones = this.env.DIR_MIGRACIONES || path.join(ws, 'src', 'main', 'resources', 'db', 'migration');
    this.dirInforme = this.env.DIR_INFORME || path.join(this.env.RUNNER_TEMP || os.tmpdir(), 'consultar-heroku');
    this.secretos = [];
    this.llamadas = []; // { metodo, url } de todas las peticiones (para los tests)
    this.secciones = [];
    this.falta = [];
    this.avisos = [];
    this.csv = {};
    this.flyway = { repo: [], registro: null, historial: null };
  }

  // ---------------------------------------------------------- secretos

  /** Enmascara un valor en el registro de Actions y lo recuerda para el comprobador. */
  enmascarar(valor) {
    if (typeof valor !== 'string' || !valor) return;
    if (!this.secretos.includes(valor)) this.secretos.push(valor);
    if (this.core.setSecret) this.core.setSecret(valor);
  }

  enmascararSecretosIniciales() {
    this.enmascarar(this.token);
    if (this.urlBd) {
      this.enmascarar(this.urlBd);
      const p = partesUrlBd(this.urlBd);
      if (p) { this.enmascarar(p.usuario); this.enmascarar(p.clave); this.enmascarar(p.host); }
    }
  }

  aviso(m) {
    const t = ocultarSecretos(m, this.secretos);
    this.avisos.push(t);
    this.core.warning(t);
  }

  // ------------------------------------------------- llamadas permitidas

  /** Única puerta a api.heroku.com: comprueba la lista blanca antes de cualquier petición. */
  async peticionHeroku(metodo, ruta, { range, cuerpo } = {}) {
    const permitida = (metodo === 'GET' && RUTAS_GET.some((re) => re.test(ruta)))
      || (metodo === 'POST' && ruta === RUTA_LOG_SESSIONS);
    if (!permitida) throw new Error(`llamada no permitida a la API de Heroku: ${metodo} ${ruta}`);
    if (!this.token) throw new Error('sin token de Heroku');
    const headers = { Accept: ACCEPT, Authorization: `Bearer ${this.token}`, 'User-Agent': 'consultar-heroku-taller' };
    if (range) headers.Range = range;
    if (cuerpo) headers['Content-Type'] = 'application/json';
    for (let intento = 0; intento < 2; intento++) {
      this.llamadas.push({ metodo, url: API + ruta });
      let res;
      try {
        res = await this.fetch(API + ruta, {
          method: metodo === 'POST' ? 'POST' : 'GET',
          headers,
          body: cuerpo ? JSON.stringify(cuerpo) : undefined,
          redirect: 'error',
          signal: senal(TIEMPO_API_MS),
        });
      } catch (e) {
        throw new Error(motivoRed(e));
      }
      if (res.status >= 500 && intento === 0) { await this.dormir(2000); continue; }
      if (res.status < 200 || res.status >= 300) {
        let id = '';
        try { const j = JSON.parse(await res.text()); if (/^[a-z_]{1,40}$/.test(j.id || '')) id = j.id; } catch (e) { /* sin cuerpo útil */ }
        throw new ErrorApi(res.status, id);
      }
      return JSON.parse(await res.text());
    }
    throw new Error('sin respuesta');
  }

  apiGet(ruta, range) { return this.peticionHeroku('GET', ruta, { range }); }

  crearSesionLog(lineas) { return this.peticionHeroku('POST', RUTA_LOG_SESSIONS, { cuerpo: { lines: lineas, tail: false } }); }

  /** GET de una URL firmada de Heroku (registro de release o logplex), sin autorización y acotada. */
  async leerUrlFirmada(url) {
    if (!esUrlFirmadaHeroku(url)) throw new Error('URL de registro inesperada');
    this.enmascarar(url);
    this.llamadas.push({ metodo: 'GET', url, firmada: true });
    let res;
    try {
      // Sin cabecera de autorización: la URL ya va firmada.
      res = await this.fetch(url, { method: 'GET', headers: { 'User-Agent': 'consultar-heroku-taller' }, redirect: 'follow', signal: senal(TIEMPO_FLUJO_MS) });
    } catch (e) {
      throw new Error(motivoRed(e));
    }
    if (res.status < 200 || res.status >= 300) throw new ErrorApi(res.status, '');
    return this.leerLimitado(res);
  }

  async leerLimitado(res) {
    if (res.body && typeof res.body.getReader === 'function') {
      const lector = res.body.getReader();
      const trozos = [];
      let total = 0;
      try {
        while (total < MAX_FLUJO_BYTES) {
          const { done, value } = await lector.read();
          if (done) break;
          trozos.push(Buffer.from(value));
          total += value.length;
        }
      } catch (e) {
        if (!trozos.length) throw new Error(motivoRed(e));
      } finally {
        try { await lector.cancel(); } catch (e) { /* ya cerrado */ }
      }
      return Buffer.concat(trozos).subarray(0, MAX_FLUJO_BYTES).toString('utf8');
    }
    return (await res.text()).slice(0, MAX_FLUJO_BYTES);
  }

  explicarError(que, e) {
    if (e instanceof ErrorApi) {
      if (e.status === 401) return `${que}: el token no es válido o ha caducado (HTTP 401).`;
      if (e.status === 403) return `${que}: el token no tiene permiso (HTTP 403${e.idError ? `, ${e.idError}` : ''}).`;
      return `${que}: ${e.message}.`;
    }
    return `${que}: ${e.message}.`;
  }

  seccion(titulo, md) { this.secciones.push(`## ${titulo}\n\n${md}`); }

  // ------------------------------------------------------- secciones API

  async releases() {
    const lista = await this.apiGet(`/apps/${APP}/releases`, 'version ..; order=desc, max=10');
    const filas = (Array.isArray(lista) ? lista : []).slice(0, 10).map((r) => [
      r.version, r.status, descripcionRelease(r.description), r.created_at, r.current ? 'sí' : '',
      r.slug && /^[0-9a-f-]{36}$/i.test(r.slug.id || '') ? r.slug.id.slice(0, 8) : '',
    ]);
    this.seccion('Releases (10 últimas)', tabla(['Versión', 'Estado', 'Descripción', 'Fecha', 'Actual', 'Slug'], filas));
    return Array.isArray(lista) ? lista : [];
  }

  async registroRelease(lista, version, releaseOk) {
    if (!releaseOk) { this.seccion('Registro de la release (Flyway)', 'No se lee: el input `release` no es válido.'); return; }
    const v = version || (lista.find((r) => r.current) || lista[0] || {}).version;
    if (!v || !RE_RELEASE.test(String(v))) { this.seccion('Registro de la release (Flyway)', 'No hay releases.'); return; }
    let lineas = null;
    let motivo = '';
    try {
      const rel = await this.apiGet(`/apps/${APP}/releases/${Number(v)}`);
      if (!rel || !rel.output_stream_url) motivo = 'registro de release no disponible (esta release no tiene fase release o no guardó registro).';
      else {
        this.enmascarar(rel.output_stream_url);
        try {
          lineas = filtrarRegistroRelease(await this.leerUrlFirmada(rel.output_stream_url));
        } catch (e) {
          motivo = e instanceof ErrorApi && (e.status === 403 || e.status === 404)
            ? 'registro de release no disponible (la URL firmada ha caducado).'
            : `registro de release no disponible (${e.message}).`;
        }
      }
    } catch (e) {
      motivo = this.explicarError('Release', e);
      this.aviso(`Consultar Heroku: ${motivo}`);
    }
    if (!lineas) { this.seccion(`Registro de la release v${Number(v)} (Flyway)`, motivo); return; }
    this.flyway.registro = versionesEnRegistro(lineas);
    this.seccion(`Registro de la release v${Number(v)} (Flyway)`, lineas.length
      ? `Solo las líneas «Migraciones:» y de inicio/fin del proceso release:\n\n\`\`\`text\n${lineas.map((l) => l.replace(/`/g, "'")).join('\n')}\n\`\`\``
      : 'El registro no tiene líneas «Migraciones:».');
  }

  async builds() {
    const lista = await this.apiGet(`/apps/${APP}/builds`, 'created_at ..; order=desc, max=5');
    const filas = (Array.isArray(lista) ? lista : []).slice(0, 5).map((b) => {
      const c = b.source_blob && typeof b.source_blob.version === 'string' && RE_HASH.test(b.source_blob.version)
        ? b.source_blob.version.slice(0, 8) : '';
      return [b.status, b.created_at, c];
    });
    this.seccion('Builds (5 últimos)', tabla(['Estado', 'Fecha', 'Commit'], filas));
  }

  async dynos() {
    const formacion = await this.apiGet(`/apps/${APP}/formation`);
    const f = (Array.isArray(formacion) ? formacion : []).map((x) => [x.type, x.quantity, x.size]);
    const lista = await this.apiGet(`/apps/${APP}/dynos`);
    // Sin `command`: puede llevar variables.
    const d = (Array.isArray(lista) ? lista : []).map((x) => [x.name, x.type, x.state, x.updated_at, x.release ? x.release.version : '']);
    this.seccion('Dynos', `**Formación**\n\n${tabla(['Tipo', 'Cantidad', 'Tamaño'], f)}\n\n**Dynos**\n\n${tabla(['Nombre', 'Tipo', 'Estado', 'Actualizado', 'Release'], d)}`);
  }

  async registroApp(lineas) {
    const titulo = 'Registro de la app (solo recuentos)';
    if (lineas === null) { this.seccion(titulo, 'No se lee: el input `lineas_log` no es válido.'); return; }
    if (lineas === 0) { this.seccion(titulo, 'No se lee (`lineas_log` = 0).'); return; }
    let texto;
    try {
      const s = await this.crearSesionLog(lineas);
      if (!s || !s.logplex_url) { this.seccion(titulo, 'Heroku no devolvió la sesión de registro.'); return; }
      this.enmascarar(s.logplex_url);
      texto = await this.leerUrlFirmada(s.logplex_url);
    } catch (e) {
      const m = e instanceof ErrorApi && e.status === 403
        ? 'se omite: el token de solo lectura no permite abrir una sesión de registro (HTTP 403).'
        : this.explicarError('Registro de la app', e);
      this.seccion(titulo, m);
      if (!(e instanceof ErrorApi && e.status === 403)) this.aviso(`Consultar Heroku: ${m}`);
      return;
    }
    const r = resumirRegistroApp(texto);
    const lista = (o) => Object.keys(o).sort().map((k) => [k, o[k]]);
    this.seccion(titulo, [
      `Últimas ${r.lineas} líneas leídas. Por ser un repositorio público, solo se publican recuentos; el texto del registro no se guarda en ningún sitio.`,
      '', '**Niveles de la aplicación**', '', tabla(['Nivel', 'Líneas'], lista(r.niveles)),
      '', '**Códigos de error de Heroku**', '', tabla(['Código', 'Veces'], lista(r.codigos)),
      '', '**Eventos de dyno**', '', tabla(['Evento', 'Veces'], lista(r.eventos)),
      '', '**Respuestas del router**', '', tabla(['Clase', 'Peticiones'], lista(r.router)),
    ].join('\n'));
  }

  async despliegues() {
    const titulo = 'Despliegues (GitHub, entorno taller)';
    if (!this.github || !this.context) { this.seccion(titulo, 'No disponible (sin cliente de GitHub).'); return; }
    try {
      const { owner, repo } = this.context.repo;
      const { data } = await this.github.request('GET /repos/{owner}/{repo}/deployments', { owner, repo, environment: APP, per_page: 5 });
      const filas = [];
      for (const d of (data || []).slice(0, 5)) {
        let estado = '';
        try {
          const s = await this.github.request('GET /repos/{owner}/{repo}/deployments/{deployment_id}/statuses', { owner, repo, deployment_id: d.id, per_page: 1 });
          estado = (s.data && s.data[0] && s.data[0].state) || '';
        } catch (e) { estado = '?'; }
        filas.push([d.id, RE_HASH.test(d.sha || '') ? d.sha.slice(0, 8) : '', d.created_at, estado]);
      }
      this.seccion(titulo, tabla(['Id', 'Commit', 'Fecha', 'Último estado'], filas));
    } catch (e) {
      this.seccion(titulo, `No se pudieron leer (HTTP ${e.status || '?'}).`);
      this.aviso(`Consultar Heroku: no se pudieron leer los despliegues de GitHub (HTTP ${e.status || '?'}).`);
    }
  }

  // ---------------------------------------------------------- consultas SQL

  /** Qué consultas ejecutar; null si el input no es válido (no se ejecuta ninguna). */
  seleccionarConsultas(sel) {
    const disponibles = consultasDisponibles(this.dirConsultas);
    if (sel.modo === 'error') return { nombres: null, motivo: 'el input `consultas` no es válido; no se ejecuta ninguna.' };
    if (sel.modo === 'ninguna') return { nombres: [], motivo: 'no se pidió ninguna (`consultas` = ninguna).' };
    if (sel.modo === 'todas') return { nombres: disponibles, motivo: '' };
    const inexistentes = sel.nombres.filter((n) => !disponibles.includes(n));
    if (inexistentes.length) {
      return { nombres: null, motivo: `no existe ninguna consulta llamada ${inexistentes.map((n) => `«${n}»`).join(', ')}; no se ejecuta ninguna. Disponibles: ${disponibles.join(', ')}.` };
    }
    return { nombres: sel.nombres, motivo: '' };
  }

  /** Ejecuta un fichero de consulta en una transacción de solo lectura. */
  ejecutarConsulta(fichero) {
    const sql = fs.readFileSync(fichero, 'utf8');
    const cuerpo = sinComentarios(sql).trim().replace(/;\s*$/, '');
    const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'consultar-heroku-'));
    const archivo = path.join(tmp, 'consulta.sql');
    fs.writeFileSync(archivo, `BEGIN TRANSACTION READ ONLY;\nSET LOCAL statement_timeout = '15s';\n${cuerpo}\n;\nROLLBACK;\n`, { mode: 0o600 });
    const env = entornoPsql(this.urlBd);
    const args = ['-X', '-q', '-v', 'ON_ERROR_STOP=1', '-v', 'VERBOSITY=verbose', '--csv', '-f', archivo];
    return new Promise((resolve) => {
      this.execFile('psql', args, { env, timeout: 60000, maxBuffer: 8 * 1024 * 1024, shell: false }, (err, stdout, stderr) => {
        try { fs.rmSync(tmp, { recursive: true, force: true }); } catch (e) { /* temporal */ }
        if (!err) { resolve({ ok: true, filas: parsearCsv(stdout) }); return; }
        const texto = String(stderr || '');
        const m = /ERROR:\s+([0-9A-Z]{5}):\s*([^\n]*)/.exec(texto);
        let codigo = m ? m[1] : '';
        let mensaje = m ? m[2] : '';
        if (!m && err.code === 'ENOENT') { codigo = 'psql'; mensaje = 'psql no está instalado en el runner'; } else if (!m) {
          if (/connection to server|could not connect|could not translate host|password authentication/i.test(texto)) { codigo = 'conexión'; mensaje = 'no se pudo conectar con la base de datos'; } else if (err.killed) { codigo = 'tiempo'; mensaje = 'psql no terminó a tiempo'; } else { codigo = '?'; mensaje = (texto.split('\n').find((l) => l.trim()) || err.code || 'error').toString(); }
        }
        resolve({ ok: false, codigo, mensaje: sanear(ocultarSecretos(mensaje, this.secretos)).slice(0, 300) });
      });
    });
  }

  async consultas(sel) {
    const titulo = 'Consultas de la base de datos (solo lectura)';
    const { nombres, motivo } = this.seleccionarConsultas(sel);
    if (nombres === null) { this.seccion(titulo, motivo); this.aviso(`Consultar Heroku: ${motivo}`); return; }
    if (!nombres.length) { this.seccion(titulo, motivo || 'No hay consultas.'); return; }
    if (!this.urlBd) { this.seccion(titulo, 'Se omiten: falta el secreto `HEROKU_DB_LECTURA_URL` (lo crea Juanma). Nunca se usa la credencial principal de la base de datos.'); return; }
    if (!partesUrlBd(this.urlBd)) { this.seccion(titulo, 'Se omiten: `HEROKU_DB_LECTURA_URL` no tiene formato de URL.'); this.aviso('Consultar Heroku: HEROKU_DB_LECTURA_URL no tiene formato de URL.'); return; }
    const partes = [];
    for (const n of nombres) {
      const fichero = path.join(this.dirConsultas, `${n}.sql`);
      const sql = fs.readFileSync(fichero, 'utf8');
      const problemas = revisarConsulta(sql);
      const desc = (/^\s*--\s*Descripci[oó]n:\s*(.*)$/m.exec(sql) || [])[1] || '';
      if (problemas.length) { partes.push(`### ${n}\n\n${celda(desc)}\n\nNo se ejecuta: ${problemas.join('; ')}.`); continue; }
      const r = await this.ejecutarConsulta(fichero);
      if (!r.ok) {
        partes.push(`### ${n}\n\n${celda(desc)}\n\n**Error** ${r.codigo}: ${celda(r.mensaje)}`);
        this.aviso(`Consultar Heroku: la consulta ${n} falló (${r.codigo}).`);
        continue;
      }
      const [cab = [], ...datos] = r.filas;
      const personales = cab.filter((c) => RE_COLUMNA_PERSONAL.test(c));
      if (personales.length) { partes.push(`### ${n}\n\nNo se publica: devuelve columnas con datos personales (${personales.join(', ')}).`); continue; }
      const recortadas = datos.slice(0, MAX_FILAS);
      this.csv[n] = aCsv([cab, ...recortadas]);
      if (n === 'flyway-versiones') {
        const iv = cab.indexOf('version');
        const is = cab.indexOf('success');
        this.flyway.historial = recortadas
          .filter((f) => /^[0-9]+$/.test(f[iv] || ''))
          .map((f) => ({ version: Number(f[iv]), ok: /^(t|true)$/i.test(f[is] || '') }));
      }
      partes.push(`### ${n}\n\n${celda(desc)}\n\n${tabla(cab, recortadas)}${datos.length > MAX_FILAS ? `\n\n_Recortado: se muestran ${MAX_FILAS} de ${datos.length} filas._` : ''}`);
    }
    this.seccion(titulo, partes.join('\n\n'));
  }

  resumenFlyway() {
    const repo = versionesRepositorio(this.dirMigraciones);
    if (!repo.length) return;
    const lineas = [`Scripts en el repositorio (rama por defecto): ${repo.length}, del V${repo[0]} al V${repo[repo.length - 1]}.`];
    if (this.flyway.registro) {
      const { aplicadas, actual } = this.flyway.registro;
      lineas.push(`Registro de la release: ${aplicadas.length ? `aplicados ${aplicadas.map((v) => `V${v}`).join(', ')}` : 'ningún script aplicado'}${actual ? `; versión ${actual}` : ''}.`);
    }
    if (this.flyway.historial && this.flyway.historial.length) {
      const h = this.flyway.historial;
      const min = Math.min(...h.map((x) => x.version));
      // Una versión cuenta como registrada solo si tiene alguna fila con success = t.
      const correctas = new Set(h.filter((x) => x.ok).map((x) => x.version));
      const fallidas = [...new Set(h.filter((x) => !x.ok && !correctas.has(x.version)).map((x) => x.version))].sort((a, b) => a - b);
      const faltan = repo.filter((v) => v >= min && !correctas.has(v) && !fallidas.includes(v));
      if (fallidas.length) {
        lineas.push(`**Scripts con ejecución fallida en el historial (\`success = f\`), no cuentan como aplicados:** ${fallidas.map((v) => `V${v}`).join(', ')}.`);
      }
      if (faltan.length) {
        lineas.push(`**Scripts del repositorio no registrados en el historial:** ${faltan.map((v) => `V${v}`).join(', ')} (puede ser normal si aún no se ha desplegado el commit que los trae).`);
      }
      if (!fallidas.length && !faltan.length) {
        lineas.push(`Todos los scripts del repositorio desde V${min} están aplicados correctamente en \`flyway_schema_history\` (\`success = t\`).`);
      }
    }
    this.seccion('Flyway: repositorio frente a producción', lineas.join('\n\n'));
  }

  // ---------------------------------------------------------------- todo

  async ejecutar() {
    this.enmascararSecretosIniciales();
    const inputs = validarInputs(this.env);
    for (const e of inputs.errores) this.aviso(`Consultar Heroku: ${e}`);

    if (!this.token) this.falta.push('Falta HEROKU_API_KEY_LECTURA (token de Heroku con `--scope read`; lo crea Juanma): se omiten releases, builds, dynos y registros.');
    if (!this.urlBd) this.falta.push('Falta HEROKU_DB_LECTURA_URL (credencial de solo lectura `claude_lectura` de Heroku Postgres; la crea Juanma): se omiten las consultas SQL.');
    for (const f of this.falta) this.core.warning(`Consultar Heroku: ${f}`);

    if (this.token) {
      let lista = [];
      try { lista = await this.releases(); } catch (e) { const m = this.explicarError('Releases', e); this.seccion('Releases', m); this.aviso(`Consultar Heroku: ${m}`); }
      await this.registroRelease(lista, inputs.release, inputs.releaseOk);
      try { await this.builds(); } catch (e) { const m = this.explicarError('Builds', e); this.seccion('Builds', m); this.aviso(`Consultar Heroku: ${m}`); }
    }
    await this.despliegues();
    if (this.token) {
      try { await this.dynos(); } catch (e) { const m = this.explicarError('Dynos', e); this.seccion('Dynos', m); this.aviso(`Consultar Heroku: ${m}`); }
      await this.registroApp(inputs.lineas);
    }
    await this.consultas(inputs.consultas);
    this.resumenFlyway();
    return this.informe(inputs);
  }

  informe(inputs) {
    const cab = [
      '# Consultar Heroku (solo lectura)', '', AVISO_PUBLICO, '',
      `App: \`${APP}\` · consultas: \`${inputs.consultas.modo === 'lista' ? inputs.consultas.nombres.join(',') : inputs.consultas.modo}\``
        + ` · líneas de registro: \`${inputs.lineas === null ? 'no válido' : inputs.lineas}\` · release: \`${inputs.release || (inputs.releaseOk ? 'última' : 'no válido')}\``,
    ];
    if (inputs.errores.length) cab.push('', '**Inputs no válidos**', '', ...inputs.errores.map((e) => `- ${e}`));
    if (this.falta.length) cab.push('', '## Qué falta', '', ...this.falta.map((f) => `- ${f}`));
    const md = [...cab, '', ...this.secciones.join('\n\n').split('\n')].join('\n') + '\n';
    return ocultarSecretos(md, this.secretos);
  }

  /** Escribe informe.md y consultas/*.csv (lo mismo que el resumen, nada más). */
  escribirArtefacto(md) {
    fs.rmSync(this.dirInforme, { recursive: true, force: true });
    fs.mkdirSync(path.join(this.dirInforme, 'consultas'), { recursive: true });
    fs.writeFileSync(path.join(this.dirInforme, 'informe.md'), md);
    for (const [n, csv] of Object.entries(this.csv)) {
      fs.writeFileSync(path.join(this.dirInforme, 'consultas', `${n}.csv`), ocultarSecretos(csv, this.secretos));
    }
  }

  /** Textos que se van a publicar (resumen y artefacto) para el comprobador. */
  textosPublicados(md) {
    return [md, ...Object.values(this.csv).map((c) => ocultarSecretos(c, this.secretos))];
  }
}

const INICIO_INFORME_LOG = '=== INFORME CONSULTAR HEROKU ===';
const FIN_INFORME_LOG = '=== FIN INFORME ===';

/**
 * Escribe en el registro del job el MISMO informe ya comprobado (resumen), entre
 * delimitadores fáciles de buscar, dentro del grupo «Informe». Los comandos de
 * flujo de trabajo (líneas «::...») quedan desactivados mientras se escribe, para
 * que un texto del informe no pueda actuar como comando del runner.
 * Si el informe se retuvo, solo se escribe «Informe retenido».
 */
function publicarEnRegistro(core, md, retenido) {
  const lineas = retenido ? ['Informe retenido'] : String(md).replace(/\n$/, '').split('\n');
  const testigo = crypto.randomBytes(16).toString('hex');
  if (core.startGroup) core.startGroup('Informe');
  core.info(`::stop-commands::${testigo}`);
  core.info(INICIO_INFORME_LOG);
  for (const l of lineas) core.info(l);
  core.info(FIN_INFORME_LOG);
  core.info(`::${testigo}::`);
  if (core.endGroup) core.endGroup();
}

async function main({ github, context, core }, pruebas = {}) {
  // `pruebas` solo lo usan los tests (env, fetchFn, execFileFn, dormir simulados).
  const c = new ConsultaHeroku({ github, context, core, env: process.env, ...pruebas });
  let md;
  try {
    md = await c.ejecutar();
  } catch (e) {
    // Nunca en rojo: es un workflow de consulta.
    c.aviso(`Consultar Heroku no pudo completarse: ${sanear(e.message)}`);
    md = `# Consultar Heroku (solo lectura)\n\n${AVISO_PUBLICO}\n\nLa consulta no pudo completarse: ${celda(sanear(ocultarSecretos(e.message, c.secretos)))}\n`;
    c.csv = {};
  }
  const fugas = c.textosPublicados(md).flatMap((t) => secretosEnTexto(t, c.secretos));
  const retenido = fugas.length > 0;
  if (retenido) {
    c.aviso('Consultar Heroku: el informe contenía un valor secreto y no se publica.');
    md = `# Consultar Heroku (solo lectura)\n\n${AVISO_PUBLICO}\n\nInforme retenido: contenía un valor secreto. Revisar el script.\n`;
    c.csv = {};
  }
  c.escribirArtefacto(md);
  if (core.summary) await core.summary.addRaw(md, true).write();
  publicarEnRegistro(core, md, retenido);
  return { informe: md, dirInforme: c.dirInforme };
}

module.exports = main;
module.exports.publicarEnRegistro = publicarEnRegistro;
module.exports.INICIO_INFORME_LOG = INICIO_INFORME_LOG;
module.exports.FIN_INFORME_LOG = FIN_INFORME_LOG;
module.exports.ConsultaHeroku = ConsultaHeroku;
module.exports.ErrorApi = ErrorApi;
module.exports.validarInputs = validarInputs;
module.exports.revisarConsulta = revisarConsulta;
module.exports.consultasDisponibles = consultasDisponibles;
module.exports.versionesRepositorio = versionesRepositorio;
module.exports.sanear = sanear;
module.exports.ocultarSecretos = ocultarSecretos;
module.exports.secretosEnTexto = secretosEnTexto;
module.exports.filtrarRegistroRelease = filtrarRegistroRelease;
module.exports.versionesEnRegistro = versionesEnRegistro;
module.exports.resumirRegistroApp = resumirRegistroApp;
module.exports.descripcionRelease = descripcionRelease;
module.exports.parsearCsv = parsearCsv;
module.exports.partesUrlBd = partesUrlBd;
module.exports.entornoPsql = entornoPsql;
module.exports.RUTAS_GET = RUTAS_GET;
module.exports.RUTA_LOG_SESSIONS = RUTA_LOG_SESSIONS;
module.exports.PALABRAS_PROHIBIDAS = PALABRAS_PROHIBIDAS;
module.exports.PATRONES_PROHIBIDOS = PATRONES_PROHIBIDOS;
module.exports.RE_COLUMNA_PERSONAL = RE_COLUMNA_PERSONAL;
