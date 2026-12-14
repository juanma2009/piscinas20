// Pruebas de «Prueba tras el despliegue» con una app simulada (sin red).
// Ejecutar: node --test .github/scripts/prueba-despliegue.test.js
'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const main = require('./prueba-despliegue.js');
const { PruebaDespliegue, recursosLocales, mismoCommit } = main;

const SHA = 'abcdef1234567890abcdef1234567890abcdef12';
const LOGIN = '<html><link href="/css/style.css"><script src="/js/app.js"></script><img src="/images/logo.png">'
  + '<a href="https://cdn.x/y.css"></a><a href="/signup">x</a>'
  + '<form action="/login" method="post"><input name="username"><input name="password"></form></html>';

/** App simulada: `rutas` sustituye respuestas; `versiones` = commits que va devolviendo /version. */
function app({ rutas = {}, versiones = [SHA] } = {}) {
  const llamadas = [];
  let iv = 0;
  const base = {
    '/login': { status: 200, tipo: 'text/html;charset=UTF-8', texto: LOGIN },
    '/listar': { status: 302, location: 'https://app/login' },
    '/superadmin': { status: 404, tipo: 'text/html', texto: 'no' },
  };
  const fn = async (url, opts) => {
    assert.equal(opts.redirect, 'manual');
    const ruta = new URL(url).pathname;
    llamadas.push(ruta);
    let r;
    if (ruta === '/version' && !rutas['/version']) {
      const c = versiones[Math.min(iv++, versiones.length - 1)];
      r = { status: 200, tipo: 'application/json', texto: JSON.stringify({ commit: c }) };
    } else if (rutas[ruta]) r = rutas[ruta];
    else if (base[ruta]) r = base[ruta];
    else if (/\.css$/.test(ruta)) r = { status: 200, tipo: 'text/css' };
    else if (/\.js$/.test(ruta)) r = { status: 200, tipo: 'application/javascript' };
    else if (/\.png$/.test(ruta)) r = { status: 200, tipo: 'image/png' };
    else r = { status: 404, tipo: 'text/html', texto: '' };
    if (r.error) throw new Error(r.error);
    const h = { 'content-type': r.tipo || '', location: r.location || '' };
    return { status: r.status, headers: { get: (k) => h[k.toLowerCase()] || null }, text: async () => r.texto || '' };
  };
  fn.llamadas = llamadas;
  return fn;
}

function githubFake({ abiertos = [] } = {}) {
  const g = { creados: [], etiquetas: [] };
  g.request = async (ruta, p) => {
    if (ruta === 'GET /repos/{owner}/{repo}/labels/{name}') throw Object.assign(new Error('nf'), { status: 404 });
    if (ruta === 'POST /repos/{owner}/{repo}/labels') { g.etiquetas.push(p.name); return { data: {} }; }
    if (ruta === 'POST /repos/{owner}/{repo}/issues') { g.creados.push(p); return { data: { number: 500 } }; }
    throw new Error(`ruta no simulada ${ruta}`);
  };
  g.paginate = async () => abiertos;
  return g;
}

function crear(fetchFn, env = {}, github = githubFake()) {
  let t = 0;
  const core = { info() {}, warning() {}, avisos: [] };
  core.warning = (m) => core.avisos.push(m);
  const p = new PruebaDespliegue({
    github, context: { repo: { owner: 'o', repo: 'r' } }, core,
    env: { COMMIT_ESPERADO: SHA, ESPERA_MAX_SEG: '60', INTERVALO_SEG: '20', MARGEN_SIN_VERSION_SEG: '30', ...env },
    fetchFn, dormir: async (ms) => { t += ms; }, ahora: () => t,
  });
  p.esperado = () => t;
  return { p, github, core };
}

const fallos = (r) => r.fallos.map((f) => f.nombre);

test('recursos locales y comparación de commits', () => {
  assert.deepEqual(recursosLocales(LOGIN), ['/css/style.css', '/js/app.js', '/images/logo.png']);
  assert.ok(mismoCommit('abcdef1', SHA));
  assert.ok(!mismoCommit('1234567', SHA));
  assert.ok(!mismoCommit('', SHA));
});

test('app sana: todo OK y no abre issue', async () => {
  const { p, github } = crear(app());
  const r = await p.ejecutar();
  assert.deepEqual(fallos(r), []);
  assert.equal(github.creados.length, 0);
  assert.ok(p.resultados.some((x) => x.nombre === 'Estático /images/logo.png' && x.ok));
});

test('espera a que la versión nueva esté activa', async () => {
  const { p } = crear(app({ versiones: ['1111111', '1111111', SHA] }));
  const r = await p.ejecutar();
  assert.deepEqual(fallos(r), []);
  assert.equal(p.esperado(), 40000, 'dos esperas de 20 s');
});

test('si la versión no llega a estar activa, falla con activa y desplegada', async () => {
  const { p, github } = crear(app({ versiones: ['1111111'] }));
  const r = await p.ejecutar();
  assert.deepEqual(fallos(r), ['Versión activa = desplegada']);
  assert.match(r.fallos[0].detalle, /activa 1111111, desplegada abcdef1/);
  assert.equal(github.creados.length, 1);
});

test('app sin commit conocido: espera un margen y no lo cuenta como fallo', async () => {
  const { p } = crear(app({ versiones: ['desconocido'] }));
  const r = await p.ejecutar();
  assert.deepEqual(fallos(r), []);
  assert.equal(p.esperado(), 30000);
});

test('/version con más datos de los previstos es un fallo', async () => {
  const { p } = crear(app({ rutas: { '/version': { status: 200, tipo: 'application/json', texto: '{"commit":"abcdef1","usuario":"x"}' } } }), { COMMIT_ESPERADO: '' });
  const r = await p.ejecutar();
  assert.deepEqual(fallos(r), ['Versión (/version)']);
});

test('login 500, sin formulario, estático 404, ruta protegida 500 y /superadmin redirigido: fallos e issue urgente', async () => {
  const { p, github, core } = crear(app({
    rutas: {
      '/login': { status: 200, tipo: 'text/html', texto: '<html>Mantenimiento</html>' },
      '/js/app.js': { status: 404, tipo: 'text/html' },
      '/listar': { status: 500, tipo: 'text/html', texto: 'Error' },
      '/superadmin': { status: 302, location: 'https://app/login' },
    },
  }));
  const r = await p.ejecutar();
  assert.deepEqual(fallos(r), ['Login (/login)', 'Estático /js/app.js', 'Ruta protegida (/listar)', '/superadmin en modo company']);
  assert.equal(github.creados.length, 1);
  const i = github.creados[0];
  assert.deepEqual(i.labels, ['urgente', 'jefe-proyecto']);
  assert.match(i.title, /^Prueba tras el despliegue: falla Login \(\/login\), Estático \/js\/app\.js… \(commit abcdef1\)$/);
  assert.match(i.body, new RegExp(`Commit desplegado:\\*\\* \`${SHA}\``));
  assert.match(i.body, /https:\/\/taller-92fe56841c15\.herokuapp\.com/);
  assert.match(i.body, /<!-- prueba-despliegue:abcdef123456 -->/);
  assert.match(i.body, /Generated by \[Claude Code\]/);
  assert.deepEqual(github.etiquetas, ['urgente', 'jefe-proyecto']);
  assert.equal(core.avisos.length, 4);
});

test('no duplica el issue del mismo commit', async () => {
  const gh = githubFake({ abiertos: [{ number: 77, body: 'x <!-- prueba-despliegue:abcdef123456 -->' }] });
  const { p } = crear(app({ rutas: { '/superadmin': { status: 500 } } }), {}, gh);
  const r = await p.ejecutar();
  assert.equal(r.issue, 77);
  assert.equal(gh.creados.length, 0);
});

test('app caída (sin respuesta): fallos, sin excepción', async () => {
  const caida = async () => { throw new Error('ECONNREFUSED'); };
  const { p, github } = crear(caida);
  const r = await p.ejecutar();
  assert.ok(r.fallos.length >= 4);
  assert.equal(github.creados.length, 1);
});

test('simulacro: comprueba pero no abre issue', async () => {
  const { p, github } = crear(app({ rutas: { '/superadmin': { status: 500 } } }), { SIMULACRO: 'true' });
  const r = await p.ejecutar();
  assert.equal(r.fallos.length, 1);
  assert.equal(github.creados.length, 0);
});

test('main nunca falla el job aunque todo explote, y escribe el resumen', async () => {
  const escrito = [];
  const summary = new Proxy({}, { get: (t, k) => (k === 'write' ? async () => escrito.push('write') : (...a) => { escrito.push([k, a]); return summary; }) });
  const core = { info() {}, warning() {}, setFailed() { throw new Error('no debe llamarse'); }, summary };
  const env = process.env;
  process.env = { ...env, APP_URL: 'http://127.0.0.1:9', COMMIT_ESPERADO: '', SIMULACRO: 'true', MARGEN_SIN_VERSION_SEG: '0' };
  try {
    await main({ github: githubFake(), context: { repo: { owner: 'o', repo: 'r' } }, core });
  } finally { process.env = env; }
  assert.ok(escrito.includes('write'));
  assert.ok(escrito.some((e) => Array.isArray(e) && e[0] === 'addTable'));
});
