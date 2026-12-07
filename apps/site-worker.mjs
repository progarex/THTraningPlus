function parseRange(value, size) {
  const match = /^bytes=(\d*)-(\d*)$/.exec(value);
  if (!match || (!match[1] && !match[2])) return null;
  const first = Number(match[1]);
  const last = Number(match[2]);
  if (!Number.isSafeInteger(first) || !Number.isSafeInteger(last)) return null;
  const start = match[1] ? first : Math.max(0, size - last);
  const end = match[1] ? (match[2] ? Math.min(last, size - 1) : size - 1) : size - 1;
  if (start >= size || start > end || (!match[1] && last === 0)) return null;
  return { start, end };
}

function sliceStream(body, start, end) {
  const reader = body.getReader();
  let position = 0;
  return new ReadableStream({
    async pull(controller) {
      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) {
            if (position <= end) throw new Error('Video asset ended before its declared length');
            controller.close();
            return;
          }
          const from = Math.max(0, start - position);
          const to = Math.min(value.byteLength, end + 1 - position);
          position += value.byteLength;
          if (to > from) controller.enqueue(value.subarray(from, to));
          if (position > end) {
            controller.close();
            await reader.cancel();
            return;
          }
          if (to > from) return;
        }
      } catch (error) {
        console.error(JSON.stringify({ event: 'video_stream_failed', error: error.name }));
        throw error;
      }
    },
    cancel(reason) {
      return reader.cancel(reason);
    },
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (!url.pathname.startsWith('/assets/videos/') || !['GET', 'HEAD'].includes(request.method)) {
      return env.ASSETS.fetch(request);
    }
    // Static Assets ignores Range. Fetch the original representation, then stream only the requested bytes.
    const assetRequest = new Request(request, { method: 'GET' });
    assetRequest.headers.delete('Range');
    assetRequest.headers.delete('If-Range');
    const asset = await env.ASSETS.fetch(assetRequest);
    if (asset.status !== 200 || !asset.body) return asset;
    const headers = new Headers(asset.headers);
    headers.set('Accept-Ranges', 'bytes');
    // The Assets binding omits length headers; checked-in sizes are verified against the files before deployment.
    const size = Number(headers.get('Content-Length') ?? videoSizes[url.pathname]);
    if (!Number.isSafeInteger(size) || size <= 0) {
      await asset.body.cancel();
      console.error(JSON.stringify({ event: 'video_asset_length_missing', path: url.pathname }));
      return new Response('Video is temporarily unavailable.', { status: 502 });
    }
    headers.set('Content-Length', String(size));
    const range = request.headers.get('Range');
    const ifRange = request.headers.get('If-Range');
    if (request.method === 'HEAD') {
      await asset.body.cancel();
      return new Response(null, { headers });
    }
    if (!range || (ifRange && ifRange !== headers.get('ETag'))) {
      return new Response(asset.body.pipeThrough(new FixedLengthStream(size)), { headers });
    }
    const selected = parseRange(range, size);
    if (!selected) {
      await asset.body.cancel();
      headers.set('Content-Range', `bytes */${size}`);
      headers.set('Content-Length', '0');
      return new Response(null, { status: 416, headers });
    }
    headers.set('Content-Range', `bytes ${selected.start}-${selected.end}/${size}`);
    headers.set('Content-Length', String(selected.end - selected.start + 1));
    const body = sliceStream(asset.body, selected.start, selected.end)
      .pipeThrough(new FixedLengthStream(selected.end - selected.start + 1));
    return new Response(body, { status: 206, headers });
  },
};
import videoSizes from './site-video-metadata.json' with { type: 'json' };

