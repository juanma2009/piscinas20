// Pruebas de «Consultar Heroku» sin red (fetch y psql simulados). Encargo #189.
// Ejecutar: node --test .github/scripts/consultar-heroku.test.js
'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');
const main = require('./consultar-heroku.js');
const {
  ConsultaHeroku, validarInputs, revisarConsulta, consultasDisponibles, sanear, ocultarSecretos, secretosEnTexto,
  filtrarRegistroRelease, resumirRegistroApp, descripcionRelease, parsearCsv, entornoPsql,
} = main;

const RAIZ = path.resolve(__dirname, '..', '..');
const DIR_CONSULTAS = path.join(RAIZ, '.github', 'heroku-consultas');
const DIR_MIGRACIONES = path.join(RAIZ, 'src', 'main', 'resources', 'db', 'migration');
const WORKFLOW = path.join(RAIZ, '.github', 'workflows', 'consultar-heroku.yml');

// Valores ficticios (CA 9).
const TOKEN = 'tok-ficticio-0123456789abcdef';
const DB_USER = 'usuarioficticio';
const DB_PASS = 'claveficticia987';
const DB_HOST = 'bd-ficticia.ejemplo.invalid';
const DB_URL = `postgres://${DB_USER}:${DB_PASS}@${DB_HOST}:5432/bdficticia`;
const URL_RELEASE = 'https://busl.heroku.com/streams/firmado-release-ficticio';
const URL_LOG = 'https://logplex.heroku.com/sessions/firmado-log-ficticio?srv=1';

const REGISTRO_RELEASE = [
  'Release command executing: java ...',
  '2026-12-15 10:00:00 INFO  MigracionesRelease - Migraciones: conexión tomada de DATABASE_URL.',
  'algo con correo cliente@ejemplo.com y otra cosa',
  '2026-12-15 10:00:01 INFO  MigracionesRelease - Migraciones: aplicado V1020 invalidar codigos 2fa (12 ms).',
  '2026-12-15 10:00:01 INFO  MigracionesRelease - Migraciones: 1 script(s) aplicados; versión actual 1020.',
  'Migraciones: ERROR, el despliegue se detiene. Motivo: fallo con postgres://u:p@h/db y pepe@correo.es desde 10.1.2.3',
  'Release command completed: exited with status 0',
].join('\n');

const REGISTRO_APP = [
  '2026-12-15T10:00:00.000000+00:00 heroku[web.1]: State changed from starting to up',
  '2026-12-15T10:00:01.000000+00:00 heroku[router]: at=info method=GET path="/clientes?email=ana@ejemplo.com" host=taller.herokuapp.com fwd="83.44.12.9" dyno=web.1 status=200 bytes=10',
  '2026-12-15T10:00:02.000000+00:00 heroku[router]: at=error code=H12 desc="Request timeout" method=POST path="/login" fwd="83.44.12.9" status=503',
  '2026-12-15T10:00:03.000000+00:00 app[web.1]: 2026-12-15 10:00:03.000 ERROR 4 --- [nio-1] c.b.s.a.ClienteService : No se encontró el cliente Ana Pérez 600123123',
  '2026-12-15T10:00:04.000000+00:00 app[web.1]: 2026-12-15 10:00:04.000  WARN 4 --- [nio-1] c.b.s.a.Login : intento fallido de ana@ejemplo.com desde 83.44.12.9',
  '2026-12-15T10:00:05.000000+00:00 app[web.1]: 2026-12-15 10:00:05.000  INFO 4 --- [nio-1] c.b.s.a.X : todo bien ERROR en el texto no cuenta? ',
  '2026-12-15T10:00:06.000000+00:00 heroku[web.1]: Error R14 (Memory quota exceeded)',
  '2026-12-15T10:00:07.000000+00:00 heroku[web.1]: Process exited with status 137',
  '2026-12-15T10:00:08.000000+00:00 heroku[web.1]: State changed from up to crashed',
  '2026-12-15T10:00:09.000000+00:00 heroku[web.1]: Restarting',
].join('\n');

function respuesta(status, cuerpo) {
  const texto = typeof cuerpo === 'string' ? cuerpo : JSON.stringify(cuerpo);
  return { status, headers: { get: () => null }, text: async () => texto };
}

/** Heroku simulado. `sobre` sustituye respuestas por «MÉTODO ruta». */
function heroku(sobre = {}) {
  const llamadas = [];
  const base = {
    'GET /apps/taller/releases': [
      { version: 120, status: 'succeeded', description: 'Deploy 0123456789abcdef', created_at: '2026-12-15T10:00:00Z', current: true, slug: { id: '01234567-89ab-cdef-0123-456789abcdef' }, user: { email: 'autor@ejemplo.com' } },
      { version: 119, status: 'succeeded', description: 'Set SECRETO_RARO, OTRA_VARIABLE config vars', created_at: '2026-12-14T10:00:00Z', current: false, user: { email: 'autor@ejemplo.com' } },
    ],
    'GET /apps/taller/releases/120': { version: 120, output_stream_url: URL_RELEASE },
    'GET /apps/taller/builds': [{ status: 'succeeded', created_at: '2026-12-15T09:55:00Z', source_blob: { version: '0123456789abcdef0123456789abcdef01234567' } }],
    'GET /apps/taller/formation': [{ type: 'web', quantity: 1, size: 'Basic' }],
    'GET /apps/taller/dynos': [{ name: 'web.1', type: 'web', state: 'up', updated_at: '2026-12-15T10:00:00Z', command: 'java -Dclave=SECRETO_DEL_COMANDO -jar app.jar', release: { version: 120 } }],
    'POST /apps/taller/log-sessions': { logplex_url: URL_LOG },
  };
  const fn = async (url, opts) => {
    const u = new URL(url);
    const clave = u.hostname === 'api.heroku.com' ? `${opts.method} ${u.pathname}` : `${opts.method} ${url}`;
    llamadas.push({ url, metodo: opts.method, auth: (opts.headers || {}).Authorization || null, cuerpo: opts.body, range: (opts.headers || {}).Range });
    if (sobre[clave] !== undefined) {
      const r = typeof sobre[clave] === 'function' ? sobre[clave]() : sobre[clave];
      if (r instanceof Error) throw r;
      return respuesta(r.status, r.cuerpo);
    }
    if (url === URL_RELEASE) return respuesta(200, REGISTRO_RELEASE);
    if (url === URL_LOG) return respuesta(200, REGISTRO_APP);
    if (base[clave] !== undefined) return respuesta(200, base[clave]);
    return respuesta(404, { id: 'not_found', message: 'no' });
  };
  fn.llamadas = llamadas;
  return fn;
}

function githubFake({ falla = false } = {}) {
  const g = { llamadas: [] };
  g.request = async (ruta, p) => {
    g.llamadas.push(ruta);
    if (falla) throw Object.assign(new Error('x'), { status: 500 });
    if (ruta === 'GET /repos/{owner}/{repo}/deployments') {
      assert.equal(p.environment, 'taller');
      return { data: [{ id: 7, sha: 'abcdef0123456789abcdef0123456789abcdef01', created_at: '2026-12-15T10:00:00Z', creator: { login: 'alguien' } }] };
    }
    if (ruta === 'GET /repos/{owner}/{repo}/deployments/{deployment_id}/statuses') return { data: [{ state: 'success' }] };
    throw new Error(`ruta no simulada ${ruta}`);
  };
  return g;
}

/** psql simulado: devuelve CSV según el fichero de consulta. */
function psqlFake(respuestas = {}) {
  const llamadas = [];
  const fn = (cmd, args, opts, cb) => {
    const archivo = args[args.indexOf('-f') + 1];
    const contenido = fs.readFileSync(archivo, 'utf8');
    llamadas.push({ cmd, args, opts, contenido });
    const clave = Object.keys(respuestas).find((k) => contenido.includes(k));
    const r = clave ? respuestas[clave] : { stdout: 'n\n1\n' };
    setImmediate(() => cb(r.error || null, r.stdout || '', r.stderr || ''));
  };
  fn.llamadas = llamadas;
  return fn;
}

function coreFake() {
  const core = { avisos: [], secretos: [], registro: [] };
  core.info = (m) => core.registro.push(m);
  core.startGroup = (n) => core.registro.push(`[grupo ${n}]`);
  core.endGroup = () => core.registro.push('[fin grupo]');
  core.warning = (m) => core.avisos.push(m);
  core.setSecret = (s) => core.secretos.push(s);
  core.setFailed = () => { throw new Error('setFailed no debe usarse: el job termina siempre en verde'); };
  core.summary = { texto: '', addRaw(t) { this.texto += t; return this; }, async write() { return this; } };
  return core;
}

function crear({ env = {}, fetchFn = heroku(), execFileFn = psqlFake(), github = githubFake() } = {}) {
  const core = coreFake();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-'));
  const c = new ConsultaHeroku({
    github, context: { repo: { owner: 'o', repo: 'r' } }, core,
    env: { DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme, ...env },
    fetchFn, execFileFn, dormir: async () => {},
  });
  return { c, core, fetchFn, execFileFn, github };
}

const CON_TODO = { HEROKU_API_KEY_LECTURA: TOKEN, HEROKU_DB_LECTURA_URL: DB_URL };

// --------------------------------------------------------------- CA 1

test('CA 1: sin secretos termina sin error, dice qué falta y quién lo crea; solo lee despliegues de GitHub', async () => {
  const { c, core, fetchFn, execFileFn, github } = crear();
  const md = await c.ejecutar();
  assert.match(md, /Falta HEROKU_API_KEY_LECTURA/);
  assert.match(md, /Falta HEROKU_DB_LECTURA_URL/);
  assert.match(md, /lo crea Juanma/);
  assert.match(md, /la crea Juanma/);
  assert.match(md, /Repositorio público: este informe es visible para cualquiera/);
  assert.match(md, /Despliegues \(GitHub, entorno taller\)/);
  assert.match(md, /abcdef01/);
  assert.equal(fetchFn.llamadas.length, 0, 'sin token no se llama a Heroku');
  assert.equal(execFileFn.llamadas.length, 0, 'sin URL de BD no se lanza psql');
  assert.ok(github.llamadas.length >= 1);
  assert.ok(core.avisos.some((a) => /Falta HEROKU_API_KEY_LECTURA/.test(a)));
});

test('CA 1: main() sin secretos escribe resumen y artefacto, sin setFailed', async () => {
  const core = coreFake();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-'));
  const r = await main({ github: githubFake(), context: { repo: { owner: 'o', repo: 'r' } }, core },
    { env: { DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme }, fetchFn: heroku(), execFileFn: psqlFake() });
  assert.match(core.summary.texto, /Falta HEROKU_API_KEY_LECTURA/);
  assert.equal(fs.readFileSync(path.join(dirInforme, 'informe.md'), 'utf8'), core.summary.texto, 'el artefacto es lo mismo que el resumen');
  assert.equal(r.dirInforme, dirInforme);
});

// --------------------------------------------------------- CA 2, 3, 4

test('CA 2 y 3: con token solo hace GET a rutas permitidas, POST a log-sessions y nunca /config-vars', async () => {
  const { c, fetchFn } = crear({ env: CON_TODO });
  await c.ejecutar();
  assert.ok(fetchFn.llamadas.length >= 7);
  for (const l of fetchFn.llamadas) {
    const u = new URL(l.url);
    assert.ok(!/config-vars/.test(u.pathname), 'nunca /config-vars');
    if (u.hostname === 'api.heroku.com') {
      const ok = (l.metodo === 'GET' && main.RUTAS_GET.some((re) => re.test(u.pathname)))
        || (l.metodo === 'POST' && u.pathname === '/apps/taller/log-sessions');
      assert.ok(ok, `llamada no permitida: ${l.metodo} ${u.pathname}`);
      assert.equal(l.auth, `Bearer ${TOKEN}`);
    } else {
      assert.equal(l.metodo, 'GET');
      assert.equal(l.auth, null, 'las URL firmadas van sin autorización');
      assert.ok(u.hostname.endsWith('.heroku.com'));
    }
  }
  const post = fetchFn.llamadas.filter((l) => l.metodo === 'POST');
  assert.equal(post.length, 1);
  assert.deepEqual(JSON.parse(post[0].cuerpo), { lines: 100, tail: false });
  assert.equal(fetchFn.llamadas.find((l) => l.url.endsWith('/apps/taller/releases')).range, 'version ..; order=desc, max=10');
});

test('CA 2: cualquier otro método o ruta lanza error antes de llamar', async () => {
  const { c, fetchFn } = crear({ env: CON_TODO });
  const prohibidas = [
    ['GET', '/apps/taller/config-vars'],
    ['PATCH', '/apps/taller/config-vars'],
    ['DELETE', '/apps/taller/dynos'],
    ['DELETE', '/apps/taller/dynos/web.1'],
    ['PATCH', '/apps/taller/formation'],
    ['POST', '/apps/taller/releases'],
    ['POST', '/apps/taller/dynos'],
    ['PUT', '/apps/taller/formation/web'],
    ['GET', '/apps/young-tundra-97296/releases'],
    ['GET', '/apps/taller/addons'],
    ['GET', '/apps/taller/releases/../config-vars'],
    ['GET', '/account'],
  ];
  for (const [m, r] of prohibidas) {
    await assert.rejects(() => c.peticionHeroku(m, r), /llamada no permitida/, `${m} ${r}`);
  }
  await assert.rejects(() => c.apiGet('/apps/taller/config-vars'), /llamada no permitida/);
  assert.equal(fetchFn.llamadas.length, 0);
});

test('CA 2: el código fuente solo usa los métodos GET y POST y no nombra /config-vars fuera de comentarios', () => {
  const fuente = fs.readFileSync(path.join(__dirname, 'consultar-heroku.js'), 'utf8');
  const sinComentarios = fuente.split('\n').filter((l) => !/^\s*\/\//.test(l)).join('\n');
  const metodos = [...sinComentarios.matchAll(/method:\s*([^,}]+)/g)].map((m) => m[1].trim());
  assert.deepEqual(metodos, ["metodo === 'POST' ? 'POST' : 'GET'", "'GET'"]);
  assert.ok(!/config-vars/.test(sinComentarios));
  assert.ok(!/\b(PATCH|DELETE|PUT)\b/.test(sinComentarios));
});

test('CA 4: releases sin correo, dynos sin command, líneas Migraciones de la release', async () => {
  const { c } = crear({ env: CON_TODO });
  const md = await c.ejecutar();
  assert.match(md, /## Releases \(10 últimas\)/);
  assert.match(md, /\| 120 \| succeeded \| Deploy 01234567 \|/);
  assert.match(md, /Cambio de variables de configuración/);
  assert.ok(!md.includes('SECRETO_RARO') && !md.includes('OTRA_VARIABLE'), 'ni nombres de variables de configuración');
  assert.ok(!md.includes('autor@ejemplo.com'));
  assert.ok(!md.includes('SECRETO_DEL_COMANDO') && !md.includes('java -D'), 'sin command de los dynos');
  assert.match(md, /\| web\.1 \| web \| up \|/);
  assert.match(md, /Migraciones: aplicado V1020 invalidar codigos 2fa \(12 ms\)\./);
  assert.match(md, /Release command executing/);
  assert.match(md, /exited with status 0/);
  assert.ok(!md.includes('algo con correo'), 'el resto del registro de la release no se publica');
  assert.match(md, /Builds \(5 últimos\)/);
  assert.match(md, /\| succeeded \| 2026-12-15T09:55:00Z \| 01234567 \|/);
});

test('P2: del registro de la app solo se publican recuentos, sin texto libre', async () => {
  const { c } = crear({ env: CON_TODO });
  const md = await c.ejecutar();
  for (const prohibido of ['ana@ejemplo.com', '83.44.12.9', 'Ana Pérez', '600123123', 'ClienteService', '/clientes', '/login', 'Request timeout', 'Memory quota']) {
    assert.ok(!md.includes(prohibido), `no debe publicarse «${prohibido}»`);
  }
  assert.match(md, /\| ERROR \| 1 \|/);
  assert.match(md, /\| WARN \| 1 \|/);
  assert.match(md, /\| H12 \| 1 \|/);
  assert.match(md, /\| R14 \| 1 \|/);
  assert.match(md, /\| caída \| 1 \|/);
  assert.match(md, /\| salida \(estado 137\) \| 1 \|/);
  assert.match(md, /\| 2xx \| 1 \|/);
  assert.match(md, /\| 5xx \| 1 \|/);
});

test('resumirRegistroApp: niveles, códigos, eventos y router', () => {
  const r = resumirRegistroApp(REGISTRO_APP);
  assert.equal(r.lineas, 10);
  assert.deepEqual(r.niveles, { ERROR: 1, WARN: 1 });
  assert.deepEqual(r.codigos, { H12: 1, R14: 1 });
  assert.deepEqual(r.router, { '2xx': 1, '5xx': 1 });
  assert.deepEqual(r.eventos, { levantado: 1, 'salida (estado 137)': 1, 'caída': 1, reinicio: 1 });
});

// ----------------------------------------------------- errores de la API

for (const status of [401, 403, 500]) {
  test(`API con HTTP ${status}: aviso y sin excepción`, async () => {
    const todo = () => ({ status, cuerpo: { id: status === 401 ? 'unauthorized' : status === 403 ? 'forbidden' : 'internal_server_error', message: `detalle con ${TOKEN}` } });
    const sobre = {};
    for (const k of ['GET /apps/taller/releases', 'GET /apps/taller/builds', 'GET /apps/taller/formation', 'POST /apps/taller/log-sessions']) sobre[k] = todo;
    const { c, core, fetchFn } = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN }, fetchFn: heroku(sobre) });
    const md = await c.ejecutar();
    assert.ok(core.avisos.length >= 1);
    assert.ok(!md.includes('detalle con'), 'no se publica el cuerpo del error');
    assert.ok(!md.includes(TOKEN));
    assert.match(md, new RegExp(`HTTP ${status}`));
    if (status === 500) {
      assert.equal(fetchFn.llamadas.filter((l) => l.url === 'https://api.heroku.com/apps/taller/releases').length, 2, 'un reintento en 5xx');
    } else {
      assert.equal(fetchFn.llamadas.filter((l) => l.url === 'https://api.heroku.com/apps/taller/releases').length, 1, 'sin reintento en 4xx');
    }
  });
}

test('log-sessions con 403: se omite el registro de la app y se explica', async () => {
  const { c } = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN }, fetchFn: heroku({ 'POST /apps/taller/log-sessions': { status: 403, cuerpo: { id: 'forbidden' } } }) });
  const md = await c.ejecutar();
  assert.match(md, /no permite abrir una sesión de registro \(HTTP 403\)/);
});

test('registro de release caducado o sin URL: «registro de release no disponible»', async () => {
  let r = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN }, fetchFn: heroku({ [`GET ${URL_RELEASE}`]: { status: 403, cuerpo: '' } }) });
  assert.match(await r.c.ejecutar(), /registro de release no disponible \(la URL firmada ha caducado\)/);
  r = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN }, fetchFn: heroku({ 'GET /apps/taller/releases/120': { status: 200, cuerpo: { version: 120, output_stream_url: null } } }) });
  assert.match(await r.c.ejecutar(), /registro de release no disponible/);
});

test('input release: se lee esa versión; si no es válida no se lee', async () => {
  let r = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN, RELEASE: '118' }, fetchFn: heroku({ 'GET /apps/taller/releases/118': { status: 200, cuerpo: { version: 118, output_stream_url: URL_RELEASE } } }) });
  assert.match(await r.c.ejecutar(), /Registro de la release v118/);
  r = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN, RELEASE: '1; rm -rf /' } });
  const md = await r.c.ejecutar();
  assert.match(md, /el input `release` no es válido/);
  assert.ok(!r.fetchFn.llamadas.some((l) => /releases\/[^?]/.test(new URL(l.url).pathname)));
});

test('lineas_log = 0 no abre sesión de registro', async () => {
  const { c, fetchFn } = crear({ env: { HEROKU_API_KEY_LECTURA: TOKEN, LINEAS_LOG: '0' } });
  await c.ejecutar();
  assert.ok(!fetchFn.llamadas.some((l) => l.metodo === 'POST'));
});

// ------------------------------------------------------------ CA 6 inputs

test('CA 6: validación de inputs', () => {
  assert.deepEqual(validarInputs({}).consultas, { modo: 'todas', nombres: [] });
  assert.deepEqual(validarInputs({ CONSULTAS: 'ninguna' }).consultas, { modo: 'ninguna', nombres: [] });
  assert.deepEqual(validarInputs({ CONSULTAS: 'flyway-versiones,recuentos-tablas' }).consultas, { modo: 'lista', nombres: ['flyway-versiones', 'recuentos-tablas'] });
  const malos = ['"; drop table facturas', '../etc/passwd', '$(id)', '`id`', 'Flyway', 'a b', 'a,,b', 'a,', ',a',
    'a;b', 'flyway-versiones, recuentos-tablas', 'a,b,c,d,e,f,g,h,i,j,k', 'pruebas/escritura', 'escritura.sql', 'a\nb'];
  for (const m of malos) {
    const v = validarInputs({ CONSULTAS: m });
    assert.equal(v.consultas.modo, 'error', m);
    assert.ok(v.errores.length >= 1, m);
  }
  assert.equal(validarInputs({ CONSULTAS: 'flyway-versiones,flyway-versiones' }).consultas.modo, 'error', 'nombres repetidos');
  assert.equal(validarInputs({ CONSULTAS: 'a,b,c,d,e,f,g,h,i,j' }).consultas.modo, 'lista', 'hasta 10');
  assert.equal(validarInputs({ LINEAS_LOG: '200' }).lineas, 200);
  assert.equal(validarInputs({ LINEAS_LOG: '' }).lineas, 100);
  for (const m of ['201', '-1', '1.5', '1e2', 'abc', '$(id)', '0100']) assert.equal(validarInputs({ LINEAS_LOG: m }).lineas, null, m);
  assert.equal(validarInputs({ RELEASE: '' }).release, null);
  assert.equal(validarInputs({ RELEASE: '123' }).release, 123);
  for (const m of ['1234567', 'v12', '1;2', '../1']) assert.equal(validarInputs({ RELEASE: m }).releaseOk, false, m);
});

test('CA 6: un nombre inexistente o con caracteres no válidos no ejecuta ninguna consulta y lo explica', async () => {
  for (const consultas of ['flyway-versiones,no-existe', 'escritura', 'flyway-versiones;drop', '../pruebas']) {
    const { c, execFileFn } = crear({ env: { ...CON_TODO, CONSULTAS: consultas } });
    const md = await c.ejecutar();
    assert.equal(execFileFn.llamadas.length, 0, consultas);
    assert.match(md, /no se ejecuta ninguna/, consultas);
  }
});

test('consultas disponibles: las 7 de la lista; la carpeta pruebas/ se ignora', () => {
  assert.deepEqual(consultasDisponibles(DIR_CONSULTAS), [
    'facturas-sin-total', 'facturas-total-descuadrado', 'flyway-fallidas', 'flyway-versiones',
    'lineas-sin-snapshot', 'productos-descuento-null', 'recuentos-tablas',
  ]);
});

// ------------------------------------------------------------- CA 5 psql

test('CA 5: psql sin shell, conexión en variables PG*, transacción de solo lectura y statement_timeout', async () => {
  const { c, execFileFn } = crear({ env: { ...CON_TODO, CONSULTAS: 'flyway-versiones' } });
  await c.ejecutar();
  assert.equal(execFileFn.llamadas.length, 1);
  const { cmd, args, opts, contenido } = execFileFn.llamadas[0];
  assert.equal(cmd, 'psql');
  assert.equal(opts.shell, false);
  assert.deepEqual(args.slice(0, 7), ['-X', '-q', '-v', 'ON_ERROR_STOP=1', '-v', 'VERBOSITY=verbose', '--csv']);
  for (const a of args) for (const s of [DB_URL, DB_PASS, DB_USER, DB_HOST]) assert.ok(!a.includes(s), 'nada de la conexión en los argumentos');
  assert.equal(opts.env.PGPASSWORD, DB_PASS);
  assert.equal(opts.env.PGUSER, DB_USER);
  assert.equal(opts.env.PGHOST, DB_HOST);
  assert.equal(opts.env.PGSSLMODE, 'require');
  assert.match(opts.env.PGOPTIONS, /default_transaction_read_only=on/);
  assert.match(opts.env.PGOPTIONS, /statement_timeout=15000/);
  assert.equal(opts.env.HEROKU_API_KEY_LECTURA, undefined, 'el token no llega a psql');
  assert.equal(opts.env.HEROKU_DB_LECTURA_URL, undefined);
  assert.match(contenido, /^BEGIN TRANSACTION READ ONLY;\nSET LOCAL statement_timeout = '15s';\n/);
  assert.match(contenido, /\n;\nROLLBACK;\n$/);
  assert.match(contenido, /from flyway_schema_history/);
});

test('consulta que falla: SQLSTATE y mensaje sin la conexión; sigue con las demás', async () => {
  const psql = psqlFake({
    flyway_schema_history: { error: Object.assign(new Error('x'), { code: 3 }), stderr: `psql:/tmp/a.sql:3: ERROR:  42P01: relation "flyway_schema_history" does not exist en ${DB_HOST} para ${DB_USER}\nLOCATION:  x` },
  });
  const { c } = crear({ env: CON_TODO, execFileFn: psql });
  const md = await c.ejecutar();
  assert.match(md, /\*\*Error\*\* 42P01: relation "flyway_schema_history" does not exist/);
  assert.ok(!md.includes(DB_HOST) && !md.includes(DB_USER));
  assert.equal(psql.llamadas.length, 7, 'ejecuta las 7');
  const conexion = psqlFake({ 'select': { error: new Error('x'), stderr: `psql: error: connection to server at "${DB_HOST}" (10.0.0.1), port 5432 failed: FATAL:  password authentication failed for user "${DB_USER}"` } });
  const r2 = crear({ env: CON_TODO, execFileFn: conexion });
  const md2 = await r2.c.ejecutar();
  assert.match(md2, /\*\*Error\*\* conexión: no se pudo conectar/);
  assert.ok(!md2.includes(DB_HOST) && !md2.includes('10.0.0.1'));
});

test('máximo 200 filas por consulta, con aviso; y columnas personales no se publican', async () => {
  const muchas = `n\n${Array.from({ length: 250 }, (_, i) => i).join('\n')}\n`;
  const { c } = crear({ env: { ...CON_TODO, CONSULTAS: 'recuentos-tablas,flyway-versiones' }, execFileFn: psqlFake({ pg_stat_user_tables: { stdout: muchas }, flyway_schema_history: { stdout: 'id,email\n1,a@b.es\n' } }) });
  const md = await c.ejecutar();
  assert.match(md, /Recortado: se muestran 200 de 250 filas/);
  assert.equal(c.csv['recuentos-tablas'].trim().split('\n').length, 201);
  assert.match(md, /No se publica: devuelve columnas con datos personales \(email\)/);
  assert.ok(!md.includes('a@b.es'));
});

test('Flyway: scripts del repositorio no registrados en el historial', async () => {
  const hist = 'installed_rank,version,description,type,installed_on,execution_time,success\n2,999,x,SQL,2026-12-01,1,t\n1,998,b,BASELINE,2026-12-01,0,t\n';
  const { c } = crear({ env: { ...CON_TODO, CONSULTAS: 'flyway-versiones' }, execFileFn: psqlFake({ flyway_schema_history: { stdout: hist } }) });
  const md = await c.ejecutar();
  assert.match(md, /Scripts del repositorio no registrados en el historial:\*\* V1000/);
  assert.match(md, /Registro de la release: aplicados V1020; versión 1020/);
});

// ------------------------------------------------------ CA 9 secretos

test('CA 9: enmascara token, URL, usuario, contraseña y URL firmadas', async () => {
  const { c, core } = crear({ env: CON_TODO });
  await c.ejecutar();
  for (const s of [TOKEN, DB_URL, DB_USER, DB_PASS, DB_HOST, URL_RELEASE, URL_LOG]) assert.ok(core.secretos.includes(s), `enmascarado: ${s}`);
  assert.deepEqual(core.secretos.slice(0, 5), [TOKEN, DB_URL, DB_USER, DB_PASS, DB_HOST], 'los secretos se enmascaran al empezar');
});

test('CA 9: resumen y artefacto sin secretos ni datos de los registros, aunque la API los devuelva', async () => {
  const fetchFn = heroku({
    'GET /apps/taller/releases': { status: 200, cuerpo: [{ version: 120, status: 'succeeded', description: `Deploy con ${TOKEN} y ${DB_PASS}`, created_at: 'x', current: true }] },
  });
  const csvConFuga = `tabla,filas_aprox\n${DB_USER},1\n`;
  const core = coreFake();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-'));
  await main({ github: githubFake(), context: { repo: { owner: 'o', repo: 'r' } }, core }, {
    env: { ...CON_TODO, DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme },
    fetchFn, execFileFn: psqlFake({ pg_stat_user_tables: { stdout: csvConFuga } }), dormir: async () => {},
  });
  const textos = [core.summary.texto];
  const recorrer = (d) => { for (const f of fs.readdirSync(d, { withFileTypes: true })) { const p = path.join(d, f.name); if (f.isDirectory()) recorrer(p); else textos.push(fs.readFileSync(p, 'utf8')); } };
  recorrer(dirInforme);
  assert.ok(textos.length >= 3, 'informe.md y CSV');
  for (const t of textos) {
    assert.deepEqual(secretosEnTexto(t, [TOKEN, DB_URL, DB_USER, DB_PASS, DB_HOST, URL_RELEASE, URL_LOG]), []);
    for (const dato of ['cliente@ejemplo.com', 'pepe@correo.es', '10.1.2.3', 'postgres://u:p@h/db', 'ana@ejemplo.com', '83.44.12.9']) {
      assert.ok(!t.includes(dato), `no debe aparecer ${dato}`);
    }
  }
  assert.equal(fs.readFileSync(path.join(dirInforme, 'informe.md'), 'utf8'), core.summary.texto);
});

test('comprobador y ocultación de secretos', () => {
  assert.deepEqual(secretosEnTexto(`a ${TOKEN} b`, [TOKEN, 'otro-secreto']), [TOKEN]);
  assert.deepEqual(secretosEnTexto('limpio', [TOKEN]), []);
  assert.equal(ocultarSecretos(`x ${DB_URL} y ${DB_PASS}`, [DB_PASS, DB_URL]), 'x *** y ***');
  assert.equal(ocultarSecretos('abc', ['ab']), 'abc', 'valores de menos de 4 caracteres no se sustituyen');
});

test('saneado de registros: correos, IP, teléfonos, tokens, Bearer y URL postgres', () => {
  const t = sanear('mail ana.p@ejemplo.com ip 192.168.1.10 tel +34 600 123 123 y 612345678 token=abc123 password: hola '
    + 'Authorization: Bearer abc.def postgres://u:p@h:5432/db ipv6 2001:db8::1 clave larga ' + 'x'.repeat(40));
  for (const d of ['ana.p@ejemplo.com', '192.168.1.10', '600 123 123', '612345678', 'abc123', 'hola', 'abc.def', 'postgres://', '2001:db8::1', 'x'.repeat(40)]) {
    assert.ok(!t.includes(d), `${d} → ${t}`);
  }
  assert.match(sanear('2026-12-15T10:00:00+00:00 versión 1020 (12 ms)'), /2026-12-15T10:00:00\+00:00 versión 1020 \(12 ms\)/, 'no rompe fechas ni versiones');
});

test('filtro del registro de la release: solo Migraciones e inicio/fin, saneado', () => {
  const l = filtrarRegistroRelease(REGISTRO_RELEASE);
  assert.equal(l.length, 6);
  assert.ok(l.every((x) => /Migraciones:|Release command|exited with status/.test(x)));
  assert.ok(!l.join('\n').includes('pepe@correo.es') && !l.join('\n').includes('10.1.2.3') && !l.join('\n').includes('postgres://'));
});

test('descripción de release: nunca nombres de variables de configuración', () => {
  assert.equal(descripcionRelease('Set FOO, BAR config vars'), 'Cambio de variables de configuración');
  assert.equal(descripcionRelease('Remove FOO config var'), 'Cambio de variables de configuración');
  assert.equal(descripcionRelease('Deploy 0123456789abcdef'), 'Deploy 01234567');
  assert.equal(descripcionRelease('Rollback to v12'), 'Rollback to v12');
  assert.equal(descripcionRelease('Attach DATABASE (@ref:postgresql-x)'), 'Cambio de add-ons');
});

test('CSV y entorno de psql', () => {
  assert.deepEqual(parsearCsv('a,b\n1,"x,""y"""\n'), [['a', 'b'], ['1', 'x,"y"']]);
  const e = entornoPsql('postgres://u%40x:p%2Fq@h:6543/d?sslmode=disable');
  assert.equal(e.PGUSER, 'u@x');
  assert.equal(e.PGPASSWORD, 'p/q');
  assert.equal(e.PGPORT, '6543');
  assert.equal(e.PGSSLMODE, 'disable');
  assert.throws(() => entornoPsql('no es una url'));
});

// ------------------------------------------------------------- CA 7 SQL

test('CA 7: las consultas de la lista son una sola sentencia SELECT/WITH sin palabras prohibidas', () => {
  const nombres = consultasDisponibles(DIR_CONSULTAS);
  assert.equal(nombres.length, 7);
  for (const n of nombres) {
    const sql = fs.readFileSync(path.join(DIR_CONSULTAS, `${n}.sql`), 'utf8');
    assert.deepEqual(revisarConsulta(sql), [], n);
  }
});

test('CA 7: el revisor detecta escrituras, varias sentencias y metacomandos', () => {
  const cab = '-- Descripción: x\n-- Origen: y\n';
  const malos = [
    'insert into t values (1)', 'select 1; delete from t', 'select 1; select 2', 'select * from t \\g',
    'with x as (update t set a = 1 returning *) select * from x', 'select set_config(\'a\', \'b\', false)',
    'select nextval(\'s\')', 'select pg_read_file(\'/etc/passwd\')', 'select lo_import(\'/x\')', 'select * from dblink(\'x\')',
    'copy t to stdout', 'do $$ begin end $$', 'select pg_terminate_backend(1)', 'vacuum t', 'select 1 for update',
  ];
  for (const m of malos) assert.ok(revisarConsulta(cab + m).length > 0, m);
  assert.ok(revisarConsulta('select 1').some((p) => /Descripción/.test(p)), 'exige cabecera');
  assert.deepEqual(revisarConsulta(`${cab}select 1;\n`), [], 'admite un ; final');
  assert.ok(revisarConsulta(fs.readFileSync(path.join(DIR_CONSULTAS, 'pruebas', 'escritura.sql'), 'utf8')).length > 0, 'la trampa del CI no pasaría el revisor');
});

// -------------------------------------------------------- CA 10 workflow

test('CA 10 y seguridad del workflow: solo workflow_dispatch, permisos mínimos, inputs por env y retención de 3 días', () => {
  const y = fs.readFileSync(WORKFLOW, 'utf8');
  assert.match(y, /retention-days: 3\b/);
  assert.match(y, /^on:\n {2}workflow_dispatch:/m);
  for (const d of ['push:', 'pull_request', 'schedule:', 'workflow_run', 'deployment_status', 'repository_dispatch']) assert.ok(!y.includes(d), `sin disparador ${d}`);
  assert.match(y, /^permissions:\n {2}contents: read\n {2}deployments: read\n\n/m);
  assert.match(y, /github\.repository == 'juanma2009\/piscinas20'/);
  assert.match(y, /persist-credentials: false/);
  assert.match(y, /timeout-minutes: 10/);
  assert.ok(!/set -x/.test(y));
  // Nada de ${{ inputs.* }} ni ${{ secrets.* }} dentro de bloques run:/script:.
  const bloques = y.split(/\n(?=\s*- name:)/);
  for (const b of bloques) {
    const cuerpo = (/(?:run|script):\s*\|?\n?([\s\S]*)$/.exec(b) || [])[1] || '';
    assert.ok(!/\$\{\{\s*(inputs|secrets|github\.event)\./.test(cuerpo), `interpolación en run/script: ${b.slice(0, 60)}`);
  }
  assert.match(y, /HEROKU_API_KEY_LECTURA: \$\{\{ secrets\.HEROKU_API_KEY_LECTURA \}\}/);
  assert.match(y, /HEROKU_DB_LECTURA_URL: \$\{\{ secrets\.HEROKU_DB_LECTURA_URL \}\}/);
  assert.ok(!/secrets\.DATABASE_URL|secrets\.HEROKU_API_KEY\b/.test(y), 'nunca la credencial principal');
  assert.match(y, /^ {4}environment: heroku-lectura$/m, 'los secretos se leen del Environment limitado a master');
});

// --------------------------------------------- observaciones de QA (#190)

test('QA 1: el comprobador detecta el secreto en mayúsculas, codificado para URL y partido por espacios o saltos', () => {
  const s = 'Clave/Secreta@123';
  assert.deepEqual(secretosEnTexto('error CLAVE/SECRETA@123', [s]), [s], 'mayúsculas');
  assert.deepEqual(secretosEnTexto(`url ${encodeURIComponent(s)}`, [s]), [s], 'codificado');
  assert.deepEqual(secretosEnTexto('x Clave/Sec\nreta@ 123 y', [s]), [s], 'con salto y espacio');
  assert.deepEqual(secretosEnTexto(`x ${encodeURIComponent(s).toLowerCase()}`, [s]), [s], 'codificado en minúsculas');
  assert.deepEqual(secretosEnTexto('sin nada que ver', [s]), []);
  const enc = 'p%40ss%2FW%C3%B6rd%3A1';
  assert.deepEqual(secretosEnTexto('clave p@ss/Wörd:1', [enc]), [enc], 'secreto codificado que aparece decodificado');
  assert.equal(ocultarSecretos(`a CLAVE/SECRETA@123 b ${encodeURIComponent(s)} c`, [s]), 'a *** b *** c');
});

test('QA 1: si el informe contiene un secreto que no se pudo ocultar (partido por un salto), no se publica', async () => {
  const core = coreFake();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-'));
  const partido = `${DB_PASS.slice(0, 6)}\n${DB_PASS.slice(6)}`;
  await main({ github: githubFake(), context: { repo: { owner: 'o', repo: 'r' } }, core }, {
    env: { ...CON_TODO, CONSULTAS: 'recuentos-tablas', LINEAS_LOG: '0', DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme },
    fetchFn: heroku(), execFileFn: psqlFake({ pg_stat_user_tables: { stdout: `tabla,filas_aprox\n"${partido}",1\n` } }), dormir: async () => {},
  });
  assert.match(core.summary.texto, /Informe retenido: contenía un valor secreto/);
  assert.ok(!core.summary.texto.includes(DB_PASS.slice(6)));
  assert.deepEqual(fs.readdirSync(path.join(dirInforme, 'consultas')), [], 'sin CSV');
  assert.ok(core.avisos.some((a) => /no se publica/.test(a)));
});

/** Líneas del registro entre los delimitadores del informe (sin incluirlos). */
function informeEnRegistro(core) {
  const i = core.registro.indexOf(main.INICIO_INFORME_LOG);
  const f = core.registro.indexOf(main.FIN_INFORME_LOG);
  assert.ok(i >= 0 && f > i, 'el informe va entre los delimitadores');
  return core.registro.slice(i + 1, f);
}

test('Registro: el informe comprobado sale en el registro del job, en el grupo Informe, entre delimitadores', async () => {
  const core = coreFake();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-'));
  await main({ github: githubFake(), context: { repo: { owner: 'o', repo: 'r' } }, core }, {
    env: { ...CON_TODO, CONSULTAS: 'recuentos-tablas', LINEAS_LOG: '0', DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme },
    fetchFn: heroku(), execFileFn: psqlFake(), dormir: async () => {},
  });
  const lineas = informeEnRegistro(core);
  assert.equal(lineas.join('\n') + '\n', core.summary.texto, 'el registro lleva el MISMO informe que el resumen');
  assert.equal(core.registro[0], '[grupo Informe]');
  assert.equal(core.registro[core.registro.length - 1], '[fin grupo]');
  // Comandos del runner desactivados mientras se escribe el informe.
  const parar = core.registro[1].match(/^::stop-commands::([0-9a-f]{32})$/);
  assert.ok(parar, 'desactiva los comandos de flujo de trabajo');
  assert.equal(core.registro[core.registro.length - 2], `::${parar[1]}::`);
  const todo = core.registro.join('\n');
  for (const s of [TOKEN, DB_PASS]) assert.ok(!todo.includes(s), 'sin secretos en el registro');
  assert.ok(!todo.includes('filas_aprox'), 'sin CSV crudos en el registro');
});

test('Registro: si el informe contiene un secreto, en el registro solo sale «Informe retenido»', async () => {
  const core = coreFake();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-'));
  const partido = `${DB_PASS.slice(0, 6)}\n${DB_PASS.slice(6)}`;
  await main({ github: githubFake(), context: { repo: { owner: 'o', repo: 'r' } }, core }, {
    env: { ...CON_TODO, CONSULTAS: 'recuentos-tablas', LINEAS_LOG: '0', DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme },
    fetchFn: heroku(), execFileFn: psqlFake({ pg_stat_user_tables: { stdout: `tabla,filas_aprox\n"${partido}",1\n` } }), dormir: async () => {},
  });
  assert.deepEqual(informeEnRegistro(core), ['Informe retenido']);
  const todo = core.registro.join('\n');
  assert.ok(!todo.includes(DB_PASS.slice(0, 6)) && !todo.includes(DB_PASS.slice(6)), 'ni un trozo del secreto en el registro');
});

test('QA 2: descripciones de release solo de patrones seguros; el resto, texto genérico', () => {
  assert.equal(descripcionRelease('Update DATABASE by heroku-postgresql'), 'Cambio de add-ons');
  assert.equal(descripcionRelease('Attach HEROKU_POSTGRESQL_RED by user@ejemplo.com'), 'Cambio de add-ons');
  assert.equal(descripcionRelease('Detach REDIS by heroku-redis'), 'Cambio de add-ons');
  assert.equal(descripcionRelease('Set MI_VARIABLE config vars'), 'Cambio de variables de configuración');
  assert.equal(descripcionRelease('Remove MI_VARIABLE config var'), 'Cambio de variables de configuración');
  assert.equal(descripcionRelease('Promote taller-staging v12'), 'Promoción desde otra app');
  assert.equal(descripcionRelease('Deploy 0123abc extra'), 'Otro cambio (descripción no publicada)');
  assert.equal(descripcionRelease('Algo raro con FOO_BAR'), 'Otro cambio (descripción no publicada)');
  assert.equal(descripcionRelease(''), 'Otro cambio (descripción no publicada)');
  assert.equal(descripcionRelease('Rollback to v12 por pepe'), 'Otro cambio (descripción no publicada)');
});

test('QA 3: el revisor bloquea dblink*, pg_read_*, pg_ls_*, lo_*, COPY, SELECT … INTO, pg_sleep* y similares', () => {
  const cab = '-- Descripción: x\n-- Origen: y\n';
  const malos = [
    "select dblink_exec('c', 'x')", "select dblink_connect('c')", "select pg_read_binary_file('/etc/passwd')",
    "select pg_ls_waldir()", 'select lo_get(1)', 'select 1 into t', 'select a into temp t from x', 'select pg_sleep(20)',
    'select pg_sleep_for(\'1 min\')', 'with x as (select 1) select * into nueva from x', "select query_to_xml('delete from t', true, true, '')",
    'select 1 from t for share', "select pg_stat_file('/x')", 'select pg_advisory_lock(1)', 'select pg_reload_conf()',
    "select pg_create_logical_replication_slot('s', 'p')", 'select 1 from t for no key update',
  ];
  for (const m of malos) assert.ok(revisarConsulta(cab + m).length > 0, m);
  assert.ok(revisarConsulta(fs.readFileSync(path.join(DIR_CONSULTAS, 'pruebas', 'espera.sql'), 'utf8')).length > 0, 'pg_sleep de la prueba del CI no pasaría');
});

test('QA 4: una versión con success = f cuenta como fallida, no como registrada', async () => {
  const hist = 'installed_rank,version,description,type,installed_on,execution_time,success\n'
    + '3,1020,x,SQL,2026-12-01,1,f\n2,999,x,SQL,2026-12-01,1,t\n1,998,b,BASELINE,2026-12-01,0,t\n';
  const { c } = crear({ env: { ...CON_TODO, CONSULTAS: 'flyway-versiones' }, execFileFn: psqlFake({ flyway_schema_history: { stdout: hist } }) });
  const md = await c.ejecutar();
  assert.match(md, /Scripts con ejecución fallida en el historial \(`success = f`\), no cuentan como aplicados:\*\* V1020\./);
  const noRegistrados = /no registrados en el historial:\*\* ([^\n]*)/.exec(md)[1];
  assert.ok(!noRegistrados.includes('V1020'));
  assert.doesNotMatch(md, /Todos los scripts/);
  // Si la misma versión tiene una fila fallida y otra correcta, cuenta como aplicada.
  const todo = 'installed_rank,version,description,type,installed_on,execution_time,success\n'
    + versionesRepo().map((v, i) => `${i + 10},${v},x,SQL,2026-12-01,1,t`).join('\n') + '\n9,1020,x,SQL,2026-12-01,1,f\n';
  const r = crear({ env: { ...CON_TODO, CONSULTAS: 'flyway-versiones' }, execFileFn: psqlFake({ flyway_schema_history: { stdout: todo } }) });
  assert.match(await r.c.ejecutar(), /Todos los scripts del repositorio desde V999 están aplicados correctamente/);
});

function versionesRepo() { return main.versionesRepositorio(DIR_MIGRACIONES); }
