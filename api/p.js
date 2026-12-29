'use strict';

/**
 * StreamLine serverless stream proxy (`/api/p`).
 *
 * Deploy this file with any Vercel/Netlify-style Node runtime and point players
 * at https://your-host/api/p?url=<stream>. It exists to bridge the two things a
 * browser or one-off client cannot do on its own:
 *
 *   - CORS: every response carries Access-Control-Allow-Origin, so a web player
 *     can range-request segments cross-origin.
 *   - HTTP on HTTPS: the page can stay on https while the upstream playlist or
 *     segment is plain http, because the fetch happens server-side.
 *
 * HLS playlists are rewritten so variant playlists, encryption keys, init maps
 * and media segments all come back through the same proxy. Byte ranges are
 * forwarded untouched, so seeking still works.
 *
 * Segments are piped, never buffered: backpressure runs from the player socket
 * to the upstream body, the socket has Nagle disabled, and a client disconnect
 * aborts the upstream read. Bodies are sent identity-encoded (fetch decodes on
 * the way in), so nothing sits between the CDN and the player.
 *
 * Set PROXY_TOKEN to require ?token=... (recommended for any public deploy);
 * the token is carried into rewritten playlist URLs automatically.
 */

const { Readable, Transform } = require('node:stream');
const { pipeline } = require('node:stream/promises');

const BROWSER_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 ' +
  '(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36';
const MAX_PLAYLIST_BYTES = 4 * 1024 * 1024;
const UPSTREAM_TIMEOUT_MS = 30_000;
const REMEMBERED_URL_LIMIT = 512;
const PASS_THROUGH_HEADERS = [
  'content-type',
  'content-length',
  'content-range',
  'accept-ranges',
  'etag',
  'last-modified',
  'cache-control',
  'expires',
  'retry-after'
];
const FORWARD_REQUEST_HEADERS = new Set([
  'user-agent',
  'referer',
  'origin',
  'cookie',
  'authorization',
  'range',
  'if-range',
  'accept',
  'accept-language'
]);
const URI_ATTRIBUTE = /URI=(?:"([^"]+)"|([^,\s]+))/gi;

// Explicit stream types. Native players pick their demuxer from Content-Type,
// so a provider that omits the header or answers application/octet-stream must
// not leave the app guessing.
const STREAM_TYPES = {
  m3u8: 'application/vnd.apple.mpegurl',
  m3u: 'application/vnd.apple.mpegurl',
  mpd: 'application/dash+xml',
  ts: 'video/mp2t',
  m2ts: 'video/mp2t',
  mts: 'video/mp2t',
  m4s: 'video/iso.segment',
  mp4: 'video/mp4',
  m4v: 'video/mp4',
  fmp4: 'video/mp4',
  cmfv: 'video/mp4',
  mov: 'video/quicktime',
  webm: 'video/webm',
  mkv: 'video/x-matroska',
  aac: 'audio/aac',
  m4a: 'audio/mp4',
  mp3: 'audio/mpeg',
  ac3: 'audio/ac3',
  ec3: 'audio/eac3',
  vtt: 'text/vtt',
  webvtt: 'text/vtt',
  srt: 'application/x-subrip',
  ass: 'text/x-ssa',
  ssa: 'text/x-ssa',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
  key: 'application/octet-stream'
};
const GENERIC_TYPES = new Set([
  'application/octet-stream',
  'binary/octet-stream',
  'application/unknown',
  'text/plain'
]);

function contentTypeFor(target, upstreamType) {
  let path = '';
  try {
    path = new URL(target).pathname.toLowerCase();
  } catch {
    path = String(target || '').toLowerCase().split('?')[0];
  }
  if (path.endsWith('.mpd.xml')) return 'application/dash+xml';
  const name = path.substring(path.lastIndexOf('/') + 1);
  const dot = name.lastIndexOf('.');
  const extension = dot >= 0 ? name.slice(dot + 1) : '';
  if (STREAM_TYPES[extension]) return STREAM_TYPES[extension];
  const offered = String(upstreamType || '')
    .split(';')[0]
    .trim()
    .toLowerCase();
  // MPEG-TS live routes (for example /1/mpegts or /live/mpegts/1) have no
  // file extension for the demuxer to sniff. Force video/mp2t only when the
  // upstream omits Content-Type or sends a generic type; keep an explicit HLS
  // manifest or other real type unchanged.
  if (path.split('/').some((segment) => segment.includes('mpegts'))) {
    if (offered.includes('mpegurl')) return 'application/vnd.apple.mpegurl';
    if (offered.includes('dash')) return 'application/dash+xml';
    if (!offered || GENERIC_TYPES.has(offered) || offered === 'video/mpeg') {
      return 'video/mp2t';
    }
    return offered;
  }
  if ((offered === 'video/mpeg' || offered === 'video/mp2t') && !extension) {
    return 'video/mp2t';
  }
  if (offered.includes('mpegurl')) return 'application/vnd.apple.mpegurl';
  if (!offered || GENERIC_TYPES.has(offered)) return 'application/octet-stream';
  return offered;
}

function applyCors(res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET,HEAD,OPTIONS');
  res.setHeader(
    'Access-Control-Allow-Headers',
    'Content-Type, Range, X-Proxy-Token, User-Agent, Referer'
  );
  res.setHeader(
    'Access-Control-Expose-Headers',
    'Content-Length, Content-Range, Accept-Ranges, ETag, Last-Modified, Retry-After'
  );
}

function sendError(res, status, message) {
  if (res.headersSent) {
    res.destroy();
    return;
  }
  res.statusCode = status;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.end(JSON.stringify({ error: message }));
}

function requestUrl(req) {
  return new URL(req.url || '/', 'http://localhost');
}

function authorized(req, query) {
  const expected = process.env.PROXY_TOKEN;
  if (!expected) return true;
  const supplied = String(
    query.get('token') || req.headers['x-proxy-token'] || ''
  ).trim();
  return supplied === expected;
}

function decodeHeaderBlob(raw) {
  const source = String(raw || '').trim();
  if (!source) return {};
  try {
    const json = Buffer.from(source, 'base64url').toString('utf8');
    const parsed = JSON.parse(json);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return {};
    const headers = {};
    for (const [key, value] of Object.entries(parsed)) {
      if (typeof value !== 'string') continue;
      const name = key.toLowerCase();
      if (!FORWARD_REQUEST_HEADERS.has(name)) continue;
      if (value.length > 4096) continue;
      headers[name] = value;
    }
    return headers;
  } catch {
    return {};
  }
}

const goneTargets = new Map();
const limitedTargets = new Map();

function pruneMemory(map, now) {
  for (const [key, until] of map) {
    if (map === limitedTargets && until <= now) map.delete(key);
  }
  while (map.size > REMEMBERED_URL_LIMIT) {
    map.delete(map.keys().next().value);
  }
}

function rememberGone(target, limitTarget) {
  const now = Date.now();
  pruneMemory(goneTargets, now);
  goneTargets.set(target, now);
  pruneMemory(limitedTargets, now);
  limitedTargets.delete(limitTarget);
}

// 429 memory is keyed by origin + path, not the full query string. A provider
// that rotates its token on each retry must not get a fresh probe per token.
function limitKeyFor(url) {
  return `${url.origin}${url.pathname}`;
}

function rememberLimited(target, retryAfterSeconds) {
  const now = Date.now();
  const seconds = Number.isFinite(retryAfterSeconds)
    ? Math.min(180, Math.max(5, Math.trunc(retryAfterSeconds)))
    : 60;
  pruneMemory(limitedTargets, now);
  limitedTargets.set(target, now + seconds * 1000);
  while (limitedTargets.size > REMEMBERED_URL_LIMIT) {
    limitedTargets.delete(limitedTargets.keys().next().value);
  }
}

function rememberedBlock(target, limitTarget) {
  const now = Date.now();
  pruneMemory(goneTargets, now);
  pruneMemory(limitedTargets, now);
  if (goneTargets.has(target)) return { status: 410 };
  const until = limitedTargets.get(limitTarget);
  if (until && until > now) {
    return { status: 429, retryAfter: Math.ceil((until - now) / 1000) };
  }
  return null;
}

function parseRetryAfterSeconds(raw) {
  const value = String(raw || '').trim();
  if (!value) return null;
  if (/^\d+$/.test(value)) return Number(value);
  const at = Date.parse(value);
  if (Number.isFinite(at)) return Math.max(0, Math.ceil((at - Date.now()) / 1000));
  return null;
}

function upstreamHeaders(req, query) {
  const headers = { 'user-agent': BROWSER_UA, accept: '*/*' };
  Object.assign(headers, decodeHeaderBlob(query.get('h')));
  const range = req.headers.range;
  if (range) headers.range = String(range);
  const ifRange = req.headers['if-range'];
  if (ifRange) headers['if-range'] = String(ifRange);
  return headers;
}

function proxyBase(req) {
  const proto = String(req.headers['x-forwarded-proto'] || 'https')
    .split(',')[0]
    .trim();
  const host = String(req.headers['x-forwarded-host'] || req.headers.host || '')
    .split(',')[0]
    .trim();
  return `${proto}://${host}/api/p`;
}

function headerBlobForLink(absolute, allowedOrigin, headerBlob) {
  if (!headerBlob) return '';
  try {
    const origin = new URL(absolute).origin;
    if (origin === allowedOrigin) return headerBlob;
    // Never send cookies or Authorization to a different origin. Other
    // headers (for example Referer) stay so a CDN-bound segment still plays.
    const parsed = JSON.parse(Buffer.from(headerBlob, 'base64url').toString('utf8'));
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return '';
    let changed = false;
    for (const key of Object.keys(parsed)) {
      const lower = key.toLowerCase();
      if (lower === 'authorization' || lower === 'cookie') {
        delete parsed[key];
        changed = true;
      }
    }
    return changed
      ? Buffer.from(JSON.stringify(parsed), 'utf8').toString('base64url')
      : headerBlob;
  } catch {
    return '';
  }
}

function proxiedLink(absolute, base, headerBlob, token, allowedOrigin) {
  const params = new URLSearchParams({ url: absolute });
  const blob = headerBlobForLink(absolute, allowedOrigin, headerBlob);
  if (blob) params.set('h', blob);
  if (token) params.set('token', token);
  return `${base}?${params.toString()}`;
}

function rewritePlaylist(text, playlistUrl, base, headerBlob, token, allowedOrigin) {
  return text
    .split('\n')
    .map((raw) => {
      const line = raw.replace(/\r$/, '');
      const trimmed = line.trim();
      if (!trimmed) return '';
      if (trimmed.startsWith('#')) {
        return trimmed.replace(URI_ATTRIBUTE, (match, quoted, bare) => {
          const absolute = resolve(quoted || bare, playlistUrl);
          return absolute
            ? `URI="${proxiedLink(absolute, base, headerBlob, token, allowedOrigin)}"`
            : match;
        });
      }
      const absolute = resolve(trimmed, playlistUrl);
      return absolute
        ? proxiedLink(absolute, base, headerBlob, token, allowedOrigin)
        : trimmed;
    })
    .join('\n');
}

function resolve(value, base) {
  try {
    const url = new URL(value, base);
    if (url.protocol !== 'http:' && url.protocol !== 'https:') return null;
    return url.toString();
  } catch {
    return null;
  }
}

function isPlaylist(response, target) {
  const contentType = String(response.headers.get('content-type') || '').toLowerCase();
  if (contentType.includes('mpegurl')) return true;
  try {
    const path = new URL(target).pathname.toLowerCase();
    return path.endsWith('.m3u8') && !contentType.includes('html');
  } catch {
    return false;
  }
}

async function readPlaylistBody(body, maxBytes, onChunk) {
  if (!body) return Buffer.alloc(0);
  const reader = body.getReader();
  const chunks = [];
  let total = 0;
  let exceeded = false;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (onChunk) onChunk();
      total += value.byteLength;
      if (total > maxBytes) {
        exceeded = true;
        const error = new Error('Playlist is too large to rewrite');
        error.code = 'PLAYLIST_TOO_LARGE';
        throw error;
      }
      chunks.push(Buffer.from(value));
    }
  } finally {
    if (exceeded) {
      try {
        await reader.cancel();
      } catch {
        // The body is already aborted or closed.
      }
    }
    reader.releaseLock();
  }
  return Buffer.concat(chunks, total);
}

async function handler(req, res) {
  const requestStartedAt = Date.now();
  console.log(`[proxy] ${new Date(requestStartedAt).toISOString()} start ${req.method} ${req.url}`);
  applyCors(res);
  // Dispatch as soon as bytes exist. Nagle would coalesce small live chunks
  // into a delayed packet, which the player sees as a late segment.
  const socket = res.socket || res.connection;
  if (socket && typeof socket.setNoDelay === 'function') socket.setNoDelay(true);
  // A seek, channel change or app exit closes the response. Cancelling the
  // upstream read then releases its pooled socket instead of draining a
  // segment nobody will watch.
  const abort = new AbortController();
  let clientGone = false;
  res.on('close', () => {
    if (res.writableFinished) return;
    clientGone = true;
    abort.abort();
    console.log(`[proxy] ${new Date().toISOString()} client-close ${req.method} ${req.url}`);
  });
  if (req.method === 'OPTIONS') {
    res.statusCode = 204;
    res.end();
    return;
  }
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    return sendError(res, 405, 'Only GET and HEAD are proxied');
  }

  const query = requestUrl(req).searchParams;
  if (!authorized(req, query)) {
    return sendError(res, 401, 'Invalid proxy token');
  }

  const target = String(query.get('url') || '').trim();
  let parsed;
  try {
    parsed = new URL(target);
  } catch {
    return sendError(res, 400, 'Provide ?url=http(s)://…');
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return sendError(res, 400, 'Only http and https targets are supported');
  }

  const headerBlob = query.get('h') || '';
  const token = query.get('token') || '';
  const targetKey = parsed.toString();
  const limitKey = limitKeyFor(parsed);
  const blocked = rememberedBlock(targetKey, limitKey);
  if (blocked) {
    if (blocked.retryAfter) res.setHeader('Retry-After', String(blocked.retryAfter));
    return sendError(
      res,
      blocked.status,
      blocked.status === 410
        ? 'Stream unavailable this session'
        : 'Provider is limiting this stream'
    );
  }

  let timedOut = false;
  let upstreamTimer = null;
  const armUpstreamTimeout = () => {
    if (upstreamTimer) clearTimeout(upstreamTimer);
    upstreamTimer = setTimeout(() => {
      timedOut = true;
      abort.abort();
    }, UPSTREAM_TIMEOUT_MS);
  };
  armUpstreamTimeout();

  let upstream;
  try {
    upstream = await fetch(parsed, {
      method: req.method === 'HEAD' ? 'HEAD' : 'GET',
      headers: upstreamHeaders(req, query),
      redirect: 'follow',
      signal: abort.signal
    });
  } catch (error) {
    clearTimeout(upstreamTimer);
    // An abort here is the client leaving before any byte went upstream.
    if (clientGone) return;
    if (timedOut) return sendError(res, 504, 'Upstream timed out');
    return sendError(res, 502, `Upstream unreachable: ${error.message}`);
  }

  if (upstream.status === 404 || upstream.status === 410) {
    rememberGone(targetKey, limitKey);
  } else if (upstream.status === 429) {
    rememberLimited(limitKey, parseRetryAfterSeconds(upstream.headers.get('retry-after')));
  }

  try {
    if (isPlaylist(upstream, parsed.toString())) {
      let buffer;
      try {
        buffer = await readPlaylistBody(
          upstream.body,
          MAX_PLAYLIST_BYTES,
          armUpstreamTimeout
        );
      } catch (error) {
        if (error && error.code === 'PLAYLIST_TOO_LARGE') {
          return sendError(res, 502, 'Playlist is too large to rewrite');
        }
        throw error;
      }
      const text = buffer.toString('utf8');
      const finalUrl = upstream.url || parsed.toString();
      const rewritten = rewritePlaylist(
        text,
        finalUrl,
        proxyBase(req),
        headerBlob,
        token,
        parsed.origin
      );
      res.statusCode = upstream.status;
      res.setHeader(
        'Content-Type',
        contentTypeFor(finalUrl, upstream.headers.get('content-type'))
      );
      res.setHeader('Cache-Control', 'no-cache, no-store');
      res.setHeader('Content-Length', Buffer.byteLength(rewritten));
      res.end(req.method === 'HEAD' ? undefined : rewritten);
      return;
    }

    const targetUrl = upstream.url || parsed.toString();
    let upstreamType = upstream.headers.get('content-type');
    // Some providers disguise MPEG-TS segments as .jpg (or serve them with an
    // image/* type). Media3 then refuses to extract them, so sniff the first
    // packet and, when it is MPEG-TS, serve video/mp2t instead of image/jpeg.
    let pathForType = '';
    try {
      pathForType = new URL(targetUrl).pathname.toLowerCase();
    } catch {
      pathForType = String(targetUrl || '').toLowerCase().split('?')[0];
    }
    const leafForType = pathForType.substring(pathForType.lastIndexOf('/') + 1);
    const extForType = leafForType.includes('.')
      ? leafForType.slice(leafForType.lastIndexOf('.') + 1)
      : '';
    const imageLike =
      extForType === 'jpg' || extForType === 'jpeg' || extForType === 'png' ||
      String(upstreamType || '').toLowerCase().startsWith('image/');
    let disguisedTs = false;
    let bodyStream = upstream.body;
    if (imageLike && upstream.body && req.method !== 'HEAD') {
      const reader = upstream.body.getReader();
      const chunks = [];
      let total = 0;
      while (total < 188) {
        const { done, value } = await reader.read();
        if (done) break;
        const buf = Buffer.from(value);
        chunks.push(buf);
        total += buf.length;
        if (total >= 188) break;
      }
      const prefix = Buffer.concat(chunks);
      disguisedTs =
        prefix.length >= 188 &&
        prefix[0] === 0x47 &&
        (prefix.length < 376 || prefix[188] === 0x47);
      async function* prefixed() {
        if (prefix.length) yield prefix;
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          yield Buffer.from(value);
        }
        try {
          reader.releaseLock();
        } catch {
          // The reader may already be released.
        }
      }
      bodyStream = Readable.from(prefixed());
    }

    res.statusCode = upstream.status;
    // fetch has already decoded any compressed body, so a forwarded
    // content-length would be the length of the encoded bytes and truncate
    // what the player reads. Media segments are not compressed in practice,
    // but a CDN can still label one.
    const encoding = String(upstream.headers.get('content-encoding') || '')
      .trim()
      .toLowerCase();
    const bodyWasDecoded = Boolean(encoding) && encoding !== 'identity';
    for (const name of PASS_THROUGH_HEADERS) {
      if (name === 'content-type') continue;
      if (name === 'content-length' && bodyWasDecoded) continue;
      const value = upstream.headers.get(name);
      if (value) res.setHeader(name, value);
    }
    res.setHeader(
      'Content-Type',
      disguisedTs ? 'video/mp2t' : contentTypeFor(targetUrl, upstreamType)
    );
    if (!res.getHeader('accept-ranges')) res.setHeader('accept-ranges', 'bytes');
    if (req.method === 'HEAD' || !upstream.body) {
      res.end();
      return;
    }

    // pipeline carries the response socket's backpressure straight to the
    // fetch body and tears down both ends on failure, so a slow player never
    // grows an in-memory copy of the segment. A client that seeks or switches
    // channel closes the response (ERR_STREAM_PREMATURE_CLOSE) and that is
    // routine; an upstream body that dies mid-segment destroys the response
    // so the player's range retry re-fetches it instead of accepting a short
    // read as a complete segment.
    const stream = bodyStream && typeof bodyStream.getReader === 'function'
      ? Readable.fromWeb(bodyStream)
      : bodyStream;
    const idleWatch = new Transform({
      transform(chunk, encoding, callback) {
        armUpstreamTimeout();
        callback(null, chunk);
      }
    });
    try {
      await pipeline(stream, idleWatch, res);
    } catch (error) {
      if (error && error.code !== 'ERR_STREAM_PREMATURE_CLOSE' && !clientGone) {
        res.destroy(error);
      }
    }
    return;
  } catch (error) {
    if (timedOut && !res.headersSent) {
      sendError(res, 504, 'Upstream timed out');
    } else {
      sendError(res, 502, `Proxy failed: ${error.message}`);
    }
  } finally {
    console.log(`[proxy] ${new Date().toISOString()} finish ${req.method} ${req.url} ${Date.now() - requestStartedAt}ms`);
    clearTimeout(upstreamTimer);
  }
}

module.exports = handler;
module.exports.contentTypeFor = contentTypeFor;
module.exports.config = { maxDuration: 300 };
