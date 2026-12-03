'use strict';

/**
 * Penanda hidup server video Animekit v1 — versi Cloudflare Pages Functions.
 *
 *   GET https://<proyek>.pages.dev/api/health -> {"ok":true}
 *
 * Bentuk handler mengikuti server-cache/worker.js (module Worker)
 * ditambah export onRequest supaya routing berkas Pages juga jalan.
 */

function balasan(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Access-Control-Allow-Origin': '*',
      'Cache-Control': 'no-store',
    },
  });
}

/** Satu penangan untuk kedua bentuk export di bawah. */
async function tangani(request) {
  if (request.method === 'OPTIONS') {
    return new Response(null, {
      status: 204,
      headers: {
        'Access-Control-Allow-Origin': '*',
        'Access-Control-Allow-Methods': 'GET, OPTIONS',
        'Access-Control-Allow-Headers': 'Content-Type',
      },
    });
  }
  return balasan({ ok: true });
}

/** Routing berkas Pages Functions: functions/api/health.js -> /api/health */
export async function onRequest(context) {
  return tangani(context.request);
}

/** Bentuk module Worker (seperti server-cache/worker.js). */
export default {
  async fetch(request, env, ctx) {
    return tangani(request);
  },
};
