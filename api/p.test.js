'use strict';

const assert = require('node:assert/strict');
const { contentTypeFor } = require('./p.js');

assert.equal(
  contentTypeFor('http://example.test/1/mpegts', 'application/vnd.apple.mpegurl'),
  'application/vnd.apple.mpegurl',
  'explicit HLS manifest on an /mpegts route must not be overwritten'
);

assert.equal(
  contentTypeFor('http://example.test/1/mpegts', 'application/octet-stream'),
  'video/mp2t',
  'generic octet-stream on an /mpegts route becomes video/mp2t'
);

assert.equal(
  contentTypeFor('http://example.test/1/mpegts', ''),
  'video/mp2t',
  'missing Content-Type on an /mpegts route becomes video/mp2t'
);

assert.equal(
  contentTypeFor('http://example.test/live/mpegts/1', ''),
  'video/mp2t',
  'a non-ending /mpegts route still becomes video/mp2t'
);

assert.equal(
  contentTypeFor('http://example.test/live/mpegts/1', 'application/vnd.apple.mpegurl'),
  'application/vnd.apple.mpegurl',
  'an explicit HLS manifest on a non-ending /mpegts route is preserved'
);

console.log('p content-type checks: OK');

// Integration check: a .jpg URL whose bytes are MPEG-TS must be served as
// video/mp2t even though the origin labels it image/jpeg.
const http = require('node:http');
const handler = require('./p.js');
const TS_BODY = Buffer.alloc(376, 0);
for (let i = 0; i < TS_BODY.length; i += 188) TS_BODY[i] = 0x47;
function startServer(listener) {
  return new Promise((resolve) => {
    const server = http.createServer(listener);
    server.listen(0, '127.0.0.1', () => resolve(server));
  });
}
(async () => {
  const upstream = await startServer((req, res) => {
    res.statusCode = 200;
    res.setHeader('Content-Type', 'image/jpeg');
    res.setHeader('Content-Length', String(TS_BODY.length));
    res.end(TS_BODY);
  });
  const proxy = await startServer((req, res) => handler(req, res));
  try {
    const upstreamUrl = `http://127.0.0.1:${upstream.address().port}/seg.jpg`;
    const proxyUrl = `http://127.0.0.1:${proxy.address().port}/?url=${encodeURIComponent(upstreamUrl)}`;
    const res = await fetch(proxyUrl);
    assert.equal(res.status, 200);
    assert.equal(res.headers.get('content-type'), 'video/mp2t');
    const body = Buffer.from(await res.arrayBuffer());
    assert.equal(body.length, TS_BODY.length);
    assert.deepEqual(body, TS_BODY);
    console.log('p disguised-jpg checks: OK');
  } finally {
    upstream.close();
    proxy.close();
  }
})().catch((err) => {
  console.error(err);
  process.exit(1);
});