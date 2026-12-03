'use strict';

/**
 * GET /api/episode?sumber=<id>&url=<alamat episode>
 *   -> {"servers":[{"label","server","url","header"}]}
 *
 * Selesaikan satu halaman episode menjadi alamat aliran, memakai
 * penyelesaian video sumber itu (modul _sumber/<id>.video).
 * Beda dengan /api/video: endpoint ini sadar sumber (id dikirim
 * aplikasi dari pemilik episode); /api/video hanya KuramaDrive.
 * Daftar kosong bila tidak ada — TIDAK PERNAH error 500; aplikasi
 * menampilkan kosong (API saja, tanpa cadangan).
 * Cache edge 1 jam (lihat TTL.video) — umur URL video terukur
 * berjam-jam; pemutar aplikasi pindah otomatis ke server berikut bila
 * satu URL keburu basi.
 */

import { balasan, preflight, denganCache, TTL } from './_bantu.js';
import { petaBaseUrl, modulDariId } from './_daftar.js';

async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') return balasan({ servers: [], galat: 'hanya GET' }, 405);
  const param = new URL(request.url).searchParams;
  const id = (param.get('sumber') || '').trim();
  const alamat = (param.get('url') || '').trim();
  const modul = modulDariId(id);
  if (!modul) return balasan({ servers: [], galat: 'sumber tidak dikenal' });
  if (!alamat) return balasan({ servers: [], galat: 'alamat episode kosong' });
  return denganCache(request, TTL.video, async () => {
    try {
      const peta = await petaBaseUrl(request);
      const baseUrl = peta[id] || '';
      if (!baseUrl) return balasan({ servers: [], galat: 'alamat sumber tidak ada' });
      const servers = await modul.video(baseUrl, alamat);
      return balasan({ servers: Array.isArray(servers) ? servers : [] }, 200, TTL.video);
    } catch {
      return balasan({ servers: [], galat: 'gagal menyelesaikan episode' });
    }
  });
}

export async function onRequest(context) {
  return tangani(context.request);
}

export default {
  async fetch(request) {
    return tangani(request);
  },
};
