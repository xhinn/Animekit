'use strict';

/**
 * Rute video Animekit v1 — versi tipis (Cloudflare Pages Functions).
 *
 * Logika resolver KuramaDrive SUDAH PINDAH ke ./_sumber/kuramanime.js
 * (fungsi video() + semua pembantunya: ekstrakMp4, namaSkripDari,
 * bacaDataSkrip, csrfDari, serverDari, mintaHash, sumberDariPemutar).
 * Berkas ini hanya rute HTTP: terima ?episode=<URL>, balas
 * {"servers":[...]} — bentuk jawaban TIDAK BERUBAH dari sebelumnya.
 *
 *   GET https://<proyek>.pages.dev/api/video?episode=<URL episode>
 *     -> {"servers":[{"label","server","url"}]}
 *        daftar kosong bila tidak ada — TIDAK PERNAH error 500.
 *
 * Cache edge 1 jam (TTL video) lewat denganCache dari _bantu.js —
 * umur URL video terukur berjam-jam; pemutar aplikasi pindah otomatis
 * ke server berikut bila satu URL keburu basi.
 *
 * v1 HANYA KuramaDrive (yang sudah terbukti). Filemoon, StreamWish,
 * StreamTape, VidGuard adalah v2.
 */

import { video } from './_sumber/kuramanime.js';
import { balasan, preflight, denganCache, TTL } from './_bantu.js';

/** Satu penangan untuk kedua bentuk export di bawah. */
async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') return balasan({ servers: [] }, 405);
  let episode = '';
  try {
    episode = new URL(request.url).searchParams.get('episode') || '';
  } catch {
    episode = '';
  }
  return denganCache(request, TTL.video, async () => {
    try {
      const servers = await video(String(episode));
      return balasan({ servers }, 200, TTL.video);
    } catch {
      return balasan({ servers: [] });
    }
  });
}

/** Routing berkas Pages Functions: functions/api/video.js -> /api/video */
export async function onRequest(context) {
  return tangani(context.request);
}

/** Bentuk module Worker (seperti server-cache/worker.js). */
export default {
  async fetch(request, env, ctx) {
    return tangani(request);
  },
};
