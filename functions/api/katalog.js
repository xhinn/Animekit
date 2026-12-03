'use strict';

/**
 * GET /api/katalog?sumber=<id> -> {"sumber":id,"judul":[...]}
 *
 * Daftar rilisan terbaru / sedang tayang satu sumber (beranda sumber itu).
 * Aplikasi HANYA memanggil API ini (tanpa cadangan ambil langsung).
 * Cache edge 1 jam (lihat TTL.katalog di _bantu.js).
 */

import { balasan, preflight, denganCache, TTL } from './_bantu.js';
import { petaBaseUrl, modulDariId } from './_daftar.js';

async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') return balasan({ sumber: '', judul: [], galat: 'hanya GET' }, 405);
  const param = new URL(request.url).searchParams;
  const id = (param.get('sumber') || '').trim();
  const modul = modulDariId(id);
  if (!modul) return balasan({ sumber: id, judul: [], galat: 'sumber tidak dikenal' });
  return denganCache(request, TTL.katalog, async () => {
    try {
      const peta = await petaBaseUrl(request);
      const baseUrl = peta[id] || '';
      if (!baseUrl) return balasan({ sumber: id, judul: [], galat: 'alamat sumber tidak ada' });
      const judul = await modul.beranda(baseUrl);
      return balasan({ sumber: id, judul: Array.isArray(judul) ? judul : [] }, 200, TTL.katalog);
    } catch {
      return balasan({ sumber: id, judul: [], galat: 'gagal mengambil katalog' });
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
