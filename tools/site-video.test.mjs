import assert from 'node:assert/strict';
import test from 'node:test';
import { createReadStream, statSync } from 'node:fs';
import { Readable } from 'node:stream';
import worker from '../apps/site-worker.mjs';
import videoSizes from '../apps/site-video-metadata.json' with { type: 'json' };

const bytes = new TextEncoder().encode('0123456789');

// Cloudflare supplies this TransformStream subclass; Node needs a test double.
globalThis.FixedLengthStream = class extends TransformStream {
  constructor(length) {
    let written = 0;
    super({
      transform(chunk, controller) {
        written += chunk.byteLength;
        if (written > length) throw new Error('Fixed length exceeded');
        controller.enqueue(chunk);
      },
      flush() {
        if (written !== length) throw new Error('Fixed length not reached');
      },
    });
  }
};

test('real video sizes match the streaming metadata and Assets can omit Content-Length', async () => {
  for (const [path, size] of Object.entries(videoSizes)) {
    const file = new URL(`../apps/site${path}`, import.meta.url);
    assert.equal(statSync(file).size, size, `Update video metadata for ${path}`);
    const response = await worker.fetch(new Request(`https://example.test${path}`, { headers: { Range: 'bytes=0-63' } }), {
      ASSETS: { fetch: async () => new Response(Readable.toWeb(createReadStream(file))) },
    });
    assert.equal(response.status, 206);
    assert.equal(response.headers.get('Content-Range'), `bytes 0-63/${size}`);
    assert.equal((await response.arrayBuffer()).byteLength, 64);
  }
});
async function serve(range, extra = {}) {
  const headers = { ...extra };
  if (range) headers.Range = range;
  const request = new Request('https://example.test/assets/videos/demo.mp4', { headers });
  const env = {
    ASSETS: {
      async fetch(assetRequest) {
        assert.equal(assetRequest.headers.has('Range'), false);
        assert.equal(assetRequest.headers.has('If-Range'), false);
        return new Response(bytes.slice(), {
          headers: { 'Content-Length': '10', 'Content-Type': 'video/mp4', ETag: '"demo"' },
        });
      },
    },
  };
  return worker.fetch(request, env);
}

test('ordinary video reads retain the whole representation', async () => {
  const response = await serve();
  assert.equal(response.status, 200);
  assert.equal(response.headers.get('Accept-Ranges'), 'bytes');
  assert.equal(await response.text(), '0123456789');
});

test('closed, open-ended, suffix and overlong ranges return exactly the selected bytes', async () => {
  for (const [range, text, contentRange] of [
    ['bytes=2-5', '2345', 'bytes 2-5/10'],
    ['bytes=7-', '789', 'bytes 7-9/10'],
    ['bytes=-3', '789', 'bytes 7-9/10'],
    ['bytes=8-99', '89', 'bytes 8-9/10'],
  ]) {
    const response = await serve(range);
    assert.equal(response.status, 206);
    assert.equal(response.headers.get('Content-Range'), contentRange);
    assert.equal(response.headers.get('Content-Length'), String(text.length));
    assert.equal(await response.text(), text);
  }
});

test('invalid or unsatisfiable ranges fail explicitly', async () => {
  for (const range of ['bytes=10-', 'bytes=8-2', 'bytes=-0', 'bytes=-', 'bytes=0-1,4-5', 'bytes=999999999999999999999-']) {
    const response = await serve(range);
    assert.equal(response.status, 416);
    assert.equal(response.headers.get('Content-Range'), 'bytes */10');
    assert.equal(await response.text(), '');
  }
});

test('a changed If-Range validator returns the full current video', async () => {
  const response = await serve('bytes=2-3', { 'If-Range': '"previous"' });
  assert.equal(response.status, 200);
  assert.equal(await response.text(), '0123456789');
});

test('HEAD reads return metadata without a body', async () => {
  const response = await worker.fetch(new Request('https://example.test/assets/videos/demo.mp4', { method: 'HEAD' }), {
    ASSETS: { fetch: async () => new Response(bytes.slice(), { headers: { 'Content-Length': '10' } }) },
  });
  assert.equal(response.headers.get('Content-Length'), '10');
  assert.equal(response.headers.get('Accept-Ranges'), 'bytes');
  assert.equal(await response.text(), '');
});
