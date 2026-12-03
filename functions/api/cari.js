'use strict';

/**
 * GET /api/cari?sumber=<id>&q=<kata> -> {"sumber":id,"judul":[...]}
 *
 * Cari judul di satu sumber. Aplikasi HANYA memanggil API ini
 * (tanpa cadangan ambil langsung).
 * Cache edge 10 menit (lihat TTL.cari di _bantu.js).
 */

import { balasan, preflight, denganCache, TTL } from './_bantu.js';
import { petaBaseUrl, modulDariId } from './_daftar.js';

async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') return balasan({ sumber: '', judul: [], galat: 'hanya GET' }, 405);
  const param = new URL(request.url).searchParams;
  const id = (param.get('sumber') || '').trim();
  const kata = (param.get('q') || '').trim();
  const modul = modulDariId(id);
  if (!modul) return balasan({ sumber: id, judul: [], galat: 'sumber tidak dikenal' });
  if (!kata) return balasan({ sumber: id, judul: [], galat: 'kata kunci kosong' });
  return denganCache(request, TTL.cari, async () => {
    try {
      const peta = await petaBaseUrl(request);
      const baseUrl = peta[id] || '';
      if (!baseUrl) return balasan({ sumber: id, judul: [], galat: 'alamat sumber tidak ada' });
      const judul = await modul.cari(baseUrl, kata);
      return balasan({ sumber: id, judul: Array.isArray(judul) ? judul : [] }, 200, TTL.cari);
    } catch {
      return balasan({ sumber: id, judul: [], galat: 'gagal mencari' });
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
