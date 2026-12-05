'use strict';

/**
 * GET /api/tg-seg?mal=<id MAL>&ep=<nomor>&dari=<awal>&sampai=<akhir>
 *   -> {"segmen":["<alamat langsung Telegram>", ...]}
 *
 * Mengurai sebagian segmen HLS Telegram menjadi alamat unduh langsung
 * (getFile per file_id). Dipakai /api/putar untuk membangun playlist
 * segar tiap putar (Cara 1): satu putar memanggil endpoint ini 6x
 * paralel (40 segmen per panggilan), jadi segmen mengalir langsung
 * dari server Telegram tanpa lewat API.
 *
 * Batasan yang dijaga:
 * - Maksimal 40 segmen per panggilan (sampai - dari dipotong ke 40).
 *   Angka 40, bukan 50: satu pemanggilan memakai 1 ambil indeks
 *   (cache.match + fetch + cache.put ikut kuota subrequest) + N
 *   getFile; 1 + 3 + 40 = 44, masih di bawah batas 50 per pemanggilan
 *   paket gratis. Batch 50 terbukti 502 (1 + 3 + 50 = 54 > 50).
 * - Hanya file_id dari indeks yang sudah diterbitkan (hls/telegram/
 *   <mal>-e<ep>.json di data-aplikasi) yang diurai — endpoint ini
 *   BUKAN getFile bebas; file_id dari luar tidak diterima.
 * - Token bot diambil dari rahasia proyek (env TG_BOT_TOKEN), tidak
 *   pernah tertulis di kode/repo. Alamat hasil MEMUAT token (sifat
 *   tautan file Bot API) — itu trade-off Cara 1 yang sudah dipilih
 *   pengguna; bot hosting sebaiknya bot khusus + channel privat.
 */

import { balasan, preflight, indeksTelegram } from './_bantu.js';

async function tangani(request, env) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') {
    return balasan({ segmen: [], galat: 'hanya GET' }, 405);
  }
  const param = new URL(request.url).searchParams;
  const mal = Number(param.get('mal') || 0);
  const ep = Number(param.get('ep') || 0);
  let dari = Number(param.get('dari') || 0);
  let sampai = Number(param.get('sampai') || 0);
  if (!mal || !ep) {
    return balasan({ segmen: [], galat: 'parameter tidak lengkap' }, 400);
  }
  if (!Number.isFinite(dari) || dari < 0) dari = 0;
  if (!Number.isFinite(sampai) || sampai <= dari) sampai = dari + 40;
  if (sampai - dari > 40) sampai = dari + 40;
  const token = env && typeof env.TG_BOT_TOKEN === 'string' ? env.TG_BOT_TOKEN.trim() : '';
  if (!token) {
    return balasan({ segmen: [], galat: 'token telegram belum dipasang' }, 503);
  }
  const indeks = await indeksTelegram(mal, ep);
  const daftar = Array.isArray(indeks && indeks.segmen) ? indeks.segmen : [];
  if (daftar.length === 0) {
    return balasan({ segmen: [], galat: 'episode telegram tidak ditemukan' }, 404);
  }
  const potong = daftar.slice(dari, sampai);
  const hasil = await Promise.all(potong.map(async (s) => {
    const id = s && typeof s.id === 'string' ? s.id : '';
    if (!id) return null;
    try {
      const res = await fetch(
        `https://api.telegram.org/bot${token}/getFile?file_id=${encodeURIComponent(id)}`,
        { signal: AbortSignal.timeout(10000) },
      );
      if (!res.ok) return null;
      const data = await res.json().catch(() => null);
      const path = data && data.ok && data.result && data.result.file_path;
      if (typeof path !== 'string' || !path) return null;
      return `https://api.telegram.org/file/bot${token}/${path}`;
    } catch {
      return null;
    }
  }));
  const segmen = hasil.filter((u) => typeof u === 'string' && u);
  if (segmen.length !== potong.length) {
    return balasan({ segmen, galat: 'sebagian segmen gagal diurai' }, 502);
  }
  // Jawaban boleh di-cache tepi 10 menit (s-maxage): tautan file
  // Telegram dijamin minimal 1 jam, dan putar yang sama dalam 10 menit
  // tidak perlu mengurai ulang. Token ada di dalam alamat — sama
  // seperti playlist yang memakai jawaban ini.
  return new Response(JSON.stringify({ segmen }), {
    status: 200,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Access-Control-Allow-Origin': '*',
      'Cache-Control': 'public, max-age=600, s-maxage=600',
    },
  });
}

export async function onRequest(context) {
  return tangani(context.request, context.env);
}

export default {
  async fetch(request) {
    return tangani(request, {});
  },
};
