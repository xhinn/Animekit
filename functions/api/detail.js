'use strict';

/**
 * GET /api/detail?sumber=<id>&url=<alamat judul>
 *   -> {"judul":{...},"sinopsis":"...","episode":[{"nomor","judul","alamat"}]}
 *
 * Sinopsis + daftar episode satu judul. Bila detail tidak bisa diambil,
 * balas {"judul":null,"sinopsis":null,"episode":[],"galat":"..."} (HTTP 200)
 * — aplikasi menampilkan kosong; API saja, tanpa cadangan.
 * Cache edge 30 menit (lihat TTL.detail).
 */

import { balasan, preflight, denganCache, TTL } from './_bantu.js';
import { petaBaseUrl, modulDariId } from './_daftar.js';

async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') {
    return balasan({ judul: null, sinopsis: null, episode: [], galat: 'hanya GET' }, 405);
  }
  const param = new URL(request.url).searchParams;
  const id = (param.get('sumber') || '').trim();
  const alamat = (param.get('url') || '').trim();
  const modul = modulDariId(id);
  if (!modul) {
    return balasan({ judul: null, sinopsis: null, episode: [], galat: 'sumber tidak dikenal' });
  }
  if (!alamat) {
    return balasan({ judul: null, sinopsis: null, episode: [], galat: 'alamat judul kosong' });
  }
  return denganCache(request, TTL.detail, async () => {
    try {
      const peta = await petaBaseUrl(request);
      const baseUrl = peta[id] || '';
      if (!baseUrl) {
        return balasan({ judul: null, sinopsis: null, episode: [], galat: 'alamat sumber tidak ada' });
      }
      const hasil = await modul.detail(baseUrl, alamat);
      if (!hasil) {
        return balasan({ judul: null, sinopsis: null, episode: [], galat: 'detail tidak ditemukan' });
      }
      // Gabung poster/info yang modul letakkan di luar objek judul (bila ada)
      // ke dalam judul — bentuk jawaban aplikasi (JudulDetail) membawanya
      // di dalam judul.poster / judul.info.
      const judul = { ...(hasil.judul || {}) };
      if (!judul.poster && hasil.poster) judul.poster = hasil.poster;
      if (!judul.info && hasil.info) judul.info = hasil.info;
      return balasan(
        {
          judul,
          sinopsis: hasil.sinopsis || null,
          episode: Array.isArray(hasil.episode) ? hasil.episode : [],
        },
        200,
        TTL.detail
      );
    } catch {
      return balasan({ judul: null, sinopsis: null, episode: [], galat: 'gagal mengambil detail' });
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
