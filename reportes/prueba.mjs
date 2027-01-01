// Prueba el servicio de reportes con un GitHub y un Cloudflare falsos (node reportes/prueba.mjs).
import assert from 'node:assert';
import {readFileSync} from 'node:fs';
const src = readFileSync(new URL('./src/index.js', import.meta.url), 'utf8');
const W = (await import('data:text/javascript;base64,' + Buffer.from(src).toString('base64'))).default;
globalThis.FixedLengthStream = class extends TransformStream { constructor() { super(); } };
const kv = new Map();
const env = {REPO: 'x/y', POR_DIA: '2', GITHUB_TOKEN: 't', LLAVE: 'k', LIMITES: {get: async k => kv.get(k) ?? null, put: async (k, v) => void kv.set(k, v)}};
const issues = [], comments = [], assets = [], borrados = []; let rel = null;
globalThis.fetch = async (u, i = {}) => {
  const p = String(u), m = i.method || 'GET', R = (b, s = 200) => new Response(JSON.stringify(b), {status: s});
  assert.equal(i.headers.Authorization, 'Bearer t');
  if (p.endsWith('/issues') && m === 'POST') { issues.push(JSON.parse(i.body)); return R({number: issues.length}, 201); }
  if (m === 'DELETE' || m === 'PATCH') { borrados.push(m + ' ' + p.split('/x/y')[1]); return new Response(null, {status: 204}); }
  if (p.includes('/releases?')) return R([{id: 1, tag_name: 'archivos-2020-01'}, {id: 2, tag_name: 'archivos-' + new Date().toISOString().slice(0, 7)}]);
  if (p.includes('/issues?')) return R(p.includes('labels=web') ? [] : [{number: 3, created_at: '2020-01-02T00:00:00Z'}, {number: 4, created_at: new Date().toISOString()}]);
  if (p.includes('/comments') && m === 'POST') { comments.push(JSON.parse(i.body)); return R({}, 201); }
  if (p.includes('/comments')) return R(comments);
  if (p.includes('/releases/tags/')) return rel ? R(rel) : R({}, 404);
  if (p.endsWith('/releases')) { rel = {id: 7}; return R(rel, 201); }
  if (p.startsWith('https://uploads.github.com/')) { const b = new Uint8Array(await new Response(i.body).arrayBuffer()); assets.push([p, b.length]); return R({id: 9, name: 'a.zip', browser_download_url: 'https://g/a.zip'}, 201); }
  if (/\/issues\/\d+$/.test(p)) return R({state: 'open'});
  throw new Error('sin imitar: ' + m + ' ' + p);
};
const call = (path, init = {}, ip = '1.1.1.1') => W.fetch(new Request('https://r.dev' + path, Object.assign({duplex: 'half'}, init, {headers: Object.assign({'CF-Connecting-IP': ip}, init.headers)})), env);
const nuevo = (o, ip) => call('/nuevo', {method: 'POST', body: JSON.stringify(o)}, ip);
assert.equal((await (await call('/estado')).json()).ok, true);
let r = await nuevo({tema: 'musica', nota: 'No sale @octocat ``` #12', diagnostico: 'Posición: 10.46314, -73.25322\nTW', equipo: 'a|b', canal: 'app', contacto: 'x@y.co'});
assert.equal(r.status, 200);
const {id, subir} = await r.json();
assert.match(id, /^R-1-[0-9A-F]{6}$/);
assert(!issues[0].body.includes('10.46314') && !/```\s*#12/.test(issues[0].body) && issues[0].body.includes('`x@y.co`'));
const up = (q, n = 5) => call('/archivo?' + q, {method: 'PUT', body: new Uint8Array(n), headers: {'Content-Length': String(n)}});
assert.equal((await up('id=' + id + '&k=' + subir + '&n=apps.zip')).status, 200);
assert.equal(assets[0][1], 5);
assert.equal((await up('id=' + id + '&k=1.ABC&n=apps.zip')).status, 403);
assert.equal((await up('id=' + id + '&k=' + subir + '&n=virus.exe')).status, 415);
assert.equal((await call('/archivo?id=' + id + '&k=' + subir + '&n=a.zip', {method: 'PUT', body: new Uint8Array(3), headers: {'Content-Length': String(200 * 1048576)}})).status, 413);
assert.equal((await (await call('/ver?id=' + id)).json()).estado, 'en revisión');
comments.push({body: 'RESPUESTA: listo en la 2.63'});
assert.deepEqual(await (await call('/ver?id=' + id)).json(), {estado: 'respondido', respuesta: 'listo en la 2.63'});
assert.equal((await call('/ver?id=R-1-000000')).status, 404);
assert.equal((await nuevo({tema: 'x', nota: 'dos'})).status, 200);
assert.equal((await nuevo({tema: 'x', nota: 'tres'})).status, 429);
assert.equal((await nuevo({tema: 'x', nota: 'otra conexión'}, '2.2.2.2')).status, 200);
assert.equal((await nuevo({tema: 'x'}, '3.3.3.3')).status, 400);
await W.scheduled({}, env);
assert.deepEqual(borrados, ['DELETE /releases/1', 'DELETE /git/refs/tags/archivos-2020-01', 'PATCH /issues/3']);
console.log('servicio de reportes: todo bien');
