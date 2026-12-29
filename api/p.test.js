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