import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { createApp, loadConfig } from './server.js';

const listen = (s) => new Promise((r) => s.listen(0, '127.0.0.1', () => r(`http://127.0.0.1:${s.address().port}`)));
const TOKEN = 'token-de-prueba-largo';

async function setup(t, extra = {}, reply) {
  const seen = [];
  const fake = createServer(async (req, res) => {
    let raw = '';
    for await (const c of req) raw += c;
    seen.push({ url: req.url, headers: req.headers, body: JSON.parse(raw) });
    const [status, body] = reply(req);
    res.writeHead(status, { 'content-type': 'application/json' });
    res.end(JSON.stringify(body));
  });
  const base = await listen(fake);
  const app = createApp(loadConfig({ APP_TOKEN: TOKEN, CHAT_API_KEY: 'k1', IMAGE_API_KEY: 'k2', CHAT_BASE_URL: base, IMAGE_BASE_URL: base, ...extra }));
  const url = await listen(app);
  t.after(() => { fake.close(); app.close(); });
  const call = async (path, body, token = TOKEN) => {
    const r = await fetch(url + path, { method: body ? 'POST' : 'GET', headers: { authorization: `Bearer ${token}` }, body: body && JSON.stringify(body) });
    return { status: r.status, json: await r.json() };
  };
  return { call, seen };
}
const chatOk = () => [200, { content: [{ type: 'text', text: 'Hola' }] }];

test('exige token y no arranca sin uno', async (t) => {
  assert.throws(() => createApp(loadConfig({})), /APP_TOKEN/);
  const { call } = await setup(t, {}, chatOk);
  assert.equal((await call('/v1/capabilities', null, 'malo')).status, 401);
  assert.equal((await call('/v1/capabilities')).json.sizes.length, 3);
});

test('chat une mensajes seguidos y no filtra la clave', async (t) => {
  const { call, seen } = await setup(t, {}, chatOk);
  const r = await call('/v1/chat', { messages: [{ role: 'user', content: 'a' }, { role: 'user', content: 'b' }], device: 'RAM 50 %' });
  assert.deepEqual(r, { status: 200, json: { text: 'Hola' } });
  assert.deepEqual(seen[0].body.messages, [{ role: 'user', content: 'a\n\nb' }]);
  assert.equal(seen[0].headers['x-api-key'], 'k1');
  assert.match(seen[0].body.system, /RAM 50/);
});

test('rechaza roles y tamaños no permitidos', async (t) => {
  const { call } = await setup(t, {}, chatOk);
  assert.equal((await call('/v1/chat', { messages: [{ role: 'system', content: 'x' }] })).status, 400);
  assert.equal((await call('/v1/images', { prompt: 'x', size: '9999x9999' })).status, 400);
});

test('imagen', async (t) => {
  const { call, seen } = await setup(t, {}, () => [200, { data: [{ b64_json: 'QUJD' }] }]);
  const r = await call('/v1/images', { prompt: 'dragón', style: 'Anime', size: '1024x1024' });
  assert.equal(r.json.b64, 'QUJD');
  assert.equal(seen[0].headers.authorization, 'Bearer k2');
  assert.match(seen[0].body.prompt, /Anime/);
});

test('errores del proveedor y límites', async (t) => {
  const { call } = await setup(t, { CHAT_PER_DAY: '1' }, () => [401, { error: { message: 'secreto interno' } }]);
  const body = { messages: [{ role: 'user', content: 'a' }] };
  const r = await call('/v1/chat', body);
  assert.equal(r.status, 502);
  assert.doesNotMatch(r.json.error, /secreto/);
  assert.equal((await call('/v1/chat', body)).status, 429);
});
