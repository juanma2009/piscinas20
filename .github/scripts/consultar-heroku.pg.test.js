// Integración de «Consultar Heroku» con un PostgreSQL de verdad (encargo #189).
// La ejecuta el job «Probar consultas de Heroku» de ci.yml, con un postgres:16 de
// servicio y el esquema mínimo .github/heroku-consultas/pruebas/esquema-minimo.sql.
// Variables (valores ficticios del propio job, no secretos):
//   CONSULTAR_HEROKU_PG_URL        rol «lectura» (solo SELECT)
//   CONSULTAR_HEROKU_PG_ADMIN_URL  administrador del servicio (para comprobar que
//                                  la transacción de solo lectura frena también a un rol que sí puede escribir)
// Sin CONSULTAR_HEROKU_PG_URL las pruebas se omiten.
// Ejecutar: node --test .github/scripts/consultar-heroku.pg.test.js
'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');
const main = require('./consultar-heroku.js');
const { ConsultaHeroku, consultasDisponibles, partesUrlBd, secretosEnTexto, RE_COLUMNA_PERSONAL } = main;

const URL_LECTURA = process.env.CONSULTAR_HEROKU_PG_URL || '';
const URL_ADMIN = process.env.CONSULTAR_HEROKU_PG_ADMIN_URL || '';
const RAIZ = path.resolve(__dirname, '..', '..');
const DIR_CONSULTAS = path.join(RAIZ, '.github', 'heroku-consultas');
const DIR_PRUEBAS = path.join(DIR_CONSULTAS, 'pruebas');
const DIR_MIGRACIONES = path.join(RAIZ, 'src', 'main', 'resources', 'db', 'migration');
const omitir = URL_LECTURA ? false : 'sin CONSULTAR_HEROKU_PG_URL (solo en el job de CI con PostgreSQL)';

function core() {
  const c = { avisos: [], secretos: [], info() {} };
  c.warning = (m) => c.avisos.push(m);
  c.setSecret = (s) => c.secretos.push(s);
  c.setFailed = () => { throw new Error('setFailed no debe usarse'); };
  c.summary = { texto: '', addRaw(t) { this.texto += t; return this; }, async write() { return this; } };
  return c;
}

function consulta(url) {
  const c = new ConsultaHeroku({ github: null, context: null, core: core(), env: { HEROKU_DB_LECTURA_URL: url, DIR_CONSULTAS, DIR_MIGRACIONES } });
  c.enmascararSecretosIniciales();
  return c;
}

test('CA 8: las 7 consultas funcionan con el rol de lectura y no devuelven columnas personales', { skip: omitir }, async () => {
  const c = consulta(URL_LECTURA);
  const nombres = consultasDisponibles(DIR_CONSULTAS);
  assert.equal(nombres.length, 7);
  for (const n of nombres) {
    const r = await c.ejecutarConsulta(path.join(DIR_CONSULTAS, `${n}.sql`));
    assert.ok(r.ok, `${n}: ${r.codigo} ${r.mensaje}`);
    const [cab] = r.filas;
    assert.ok(cab && cab.length, `${n}: sin cabecera`);
    for (const col of cab) assert.ok(!RE_COLUMNA_PERSONAL.test(col), `${n}: columna personal ${col}`);
    console.log(`${n}: columnas ${cab.join(', ')} · ${r.filas.length - 1} fila(s)`);
  }
});

test('las consultas de diagnóstico dan el resultado esperado con los datos ficticios', { skip: omitir }, async () => {
  const c = consulta(URL_LECTURA);
  const filas = async (n) => (await c.ejecutarConsulta(path.join(DIR_CONSULTAS, `${n}.sql`))).filas;
  assert.deepEqual(await filas('facturas-sin-total'), [['empresa_id', 'facturas_sin_total'], ['2', '1']]);
  assert.deepEqual(await filas('facturas-total-descuadrado'), [['empresa_id', 'facturas_descuadradas'], ['1', '1']]);
  assert.deepEqual(await filas('lineas-sin-snapshot'), [['empresa_id', 'lineas_sin_snapshot'], ['1', '1']]);
  assert.deepEqual(await filas('productos-descuento-null'), [['empresa_id', 'productos_descuento_null'], ['1', '1']]);
  assert.deepEqual(await filas('flyway-fallidas'), [['version', 'fallos'], ['1020', '1']]);
  const v = await filas('flyway-versiones');
  assert.deepEqual(v[0], ['installed_rank', 'version', 'description', 'type', 'installed_on', 'execution_time', 'success']);
  assert.deepEqual(v.slice(1).map((f) => f[1]), ['1020', '999', '998']);
});

test('CA 5: una escritura falla con SQLSTATE 25006 (transacción de solo lectura), también con un rol que puede escribir', { skip: omitir }, async () => {
  for (const url of [URL_LECTURA, URL_ADMIN].filter(Boolean)) {
    const c = consulta(url);
    const r = await c.ejecutarConsulta(path.join(DIR_PRUEBAS, 'escritura.sql'));
    assert.equal(r.ok, false);
    assert.equal(r.codigo, '25006', r.mensaje);
    assert.match(r.mensaje, /read-only transaction/);
    const p = partesUrlBd(url);
    assert.deepEqual(secretosEnTexto(r.mensaje, [url, p.usuario, p.clave]), []);
  }
});

test('statement_timeout: una consulta de más de 15 s se cancela con SQLSTATE 57014', { skip: omitir, timeout: 60000 }, async () => {
  const c = consulta(URL_LECTURA);
  const inicio = Date.now();
  const r = await c.ejecutarConsulta(path.join(DIR_PRUEBAS, 'espera.sql'));
  assert.equal(r.ok, false);
  assert.equal(r.codigo, '57014', r.mensaje);
  assert.ok(Date.now() - inicio < 19000, 'cancelada antes de los 20 s');
});

test('modo local: el script completo (sin token) publica las consultas sin secretos ni datos personales', { skip: omitir }, async () => {
  const k = core();
  const dirInforme = fs.mkdtempSync(path.join(os.tmpdir(), 'informe-pg-'));
  const antes = { ...process.env };
  Object.assign(process.env, { HEROKU_DB_LECTURA_URL: URL_LECTURA, DIR_CONSULTAS, DIR_MIGRACIONES, DIR_INFORME: dirInforme, CONSULTAS: 'todas' });
  delete process.env.HEROKU_API_KEY_LECTURA;
  try {
    await main({ github: null, context: null, core: k });
  } finally {
    for (const key of Object.keys(process.env)) if (!(key in antes)) delete process.env[key];
    Object.assign(process.env, antes);
  }
  const md = k.summary.texto;
  console.log(md);
  assert.match(md, /Falta HEROKU_API_KEY_LECTURA/);
  assert.doesNotMatch(md, /Falta HEROKU_DB_LECTURA_URL/);
  for (const n of consultasDisponibles(DIR_CONSULTAS)) assert.match(md, new RegExp(`### ${n}\\n`));
  assert.doesNotMatch(md, /\*\*Error\*\*/);
  assert.match(md, /Scripts del repositorio no registrados en el historial/);
  assert.match(md, /Scripts con ejecución fallida en el historial \(`success = f`\), no cuentan como aplicados:\*\* V1020\./);
  const p = partesUrlBd(URL_LECTURA);
  const textos = [md, ...fs.readdirSync(path.join(dirInforme, 'consultas')).map((f) => fs.readFileSync(path.join(dirInforme, 'consultas', f), 'utf8'))];
  assert.equal(textos.length, 8, 'informe.md y 7 CSV');
  for (const t of textos) {
    assert.deepEqual(secretosEnTexto(t, [URL_LECTURA, p.usuario, p.clave]), []);
    for (const dato of ['Cliente Ficticio', 'cliente@ejemplo.invalid', '600000000', 'X0000000A', 'F-1', 'usuario_ficticio']) {
      assert.ok(!t.includes(dato), `no debe aparecer ${dato}`);
    }
  }
  assert.equal(fs.readFileSync(path.join(dirInforme, 'informe.md'), 'utf8'), md);
});
