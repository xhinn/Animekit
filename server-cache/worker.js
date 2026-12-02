'use strict';

/**
 * Dapur Bersama — catatan bersama untuk tautan video Animekit.
 *
 * BUKAN server video. Worker ini TIDAK PERNAH mengambil video sendiri.
 * Tugasnya hanya dua: menyimpan dan membaca catatan.
 *
 *   HP pertama mengambil tautan video dari situs seperti biasa,
 *   lalu menitipkan hasilnya di sini (POST /simpan).
 *   HP berikutnya yang mau episode yang sama tinggal membaca
 *   catatan (GET /ambil) tanpa mengambil lagi.
 *
 * Karena hanya simpan/baca, pekerjaannya ringan sekali dan muat
 * di batas gratis Cloudflare Workers (100.000 permintaan/hari,
 * 10 mdtk CPU per permintaan — menunggu jaringan tidak dihitung).
 *
 * Endpoint:
 *   GET  /                        -> {"ok":true,"nama":"animekit-cache"}
 *   GET  /ambil?episode=<URL>     -> {"ada":true,"tautan":[...],"umurDetik":N}
 *                                    atau {"ada":false}
 *   POST /simpan {episode,tautan} -> {"ok":true} atau 400 {"ok":false,"galat":...}
 *
 * Kunci KV = SHA-256 (hex) dari URL episode.
 * Nilai KV = {"disimpan":<ms sejak epoch>,"tautan":[...]}.
 *
 * Penjaga tulis (opsional, tapi WAJIB sebelum dibuka ke publik):
 * bila secret KUNCI_TULIS dipasang di Worker, POST /simpan hanya
 * diterima bila header X-Animekit-Kunci cocok. Tanpa secret ini,
 * siapa pun bisa menulis catatan — prototipe ini sengaja dibiarkan
 * terbuka supaya mudah dites, JANGAN dibuka ke publik begitu saja.
 */

// Situs yang dikenal — hanya episode dari situs ini yang boleh dicatat.
const SITUS_DIKENAL = ['kuramanime.ing'];
const MAKS_TAUTAN = 10;
const MAKS_PANJANG_TAUTAN = 2048;

/** Kunci KV = SHA-256 hex dari URL episode (dipotong spasi dulu). */
export async function kunciEpisode(episode) {
  const data = new TextEncoder().encode(String(episode).trim());
  const hash = await crypto.subtle.digest('SHA-256', data);
  return [...new Uint8Array(hash)]
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

/** True bila alamat adalah URL http(s) milik situs yang dikenal. */
export function episodeDikenal(alamat) {
  let u;
  try {
    u = new URL(String(alamat));
  } catch {
    return false;
  }
  if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
  const host = u.hostname.toLowerCase();
  return SITUS_DIKENAL.some((d) => host === d || host.endsWith('.' + d));
}

/** True bila tautan adalah alamat http(s) biasa (bukan data:, javascript:, ...). */
export function tautanSah(tautan) {
  if (typeof tautan !== 'string') return false;
  const t = tautan.trim();
  if (t.length === 0 || t.length > MAKS_PANJANG_TAUTAN) return false;
  let u;
  try {
    u = new URL(t);
  } catch {
    return false;
  }
  return u.protocol === 'http:' || u.protocol === 'https:';
}

/** Umur catatan dalam detik; tidak pernah negatif. */
export function umurDetik(disimpanMs, sekarangMs = Date.now()) {
  return Math.max(0, Math.floor((sekarangMs - disimpanMs) / 1000));
}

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

async function tanganiAmbil(request, env) {
  const episode = new URL(request.url).searchParams.get('episode');
  if (!episode || !episodeDikenal(episode)) {
    return balasan({ ada: false, galat: 'episode tidak dikenal' }, 400);
  }
  const kunci = await kunciEpisode(episode);
  const catat = await env.CACHE.get(kunci, 'json');
  if (!catat || !Array.isArray(catat.tautan) || typeof catat.disimpan !== 'number') {
    return balasan({ ada: false });
  }
  return balasan({
    ada: true,
    tautan: catat.tautan,
    umurDetik: umurDetik(catat.disimpan),
  });
}

async function tanganiSimpan(request, env) {
  // Penjaga tulis: bila secret dipasang, header harus cocok.
  if (env.KUNCI_TULIS) {
    if (request.headers.get('X-Animekit-Kunci') !== env.KUNCI_TULIS) {
      return balasan({ ok: false, galat: 'kunci salah' }, 401);
    }
  }
  let badan;
  try {
    badan = await request.json();
  } catch {
    return balasan({ ok: false, galat: 'badan bukan JSON' }, 400);
  }
  const { episode, tautan } = badan || {};
  if (!episodeDikenal(episode)) {
    return balasan({ ok: false, galat: 'episode tidak dikenal' }, 400);
  }
  if (!Array.isArray(tautan) || tautan.length === 0 || tautan.length > MAKS_TAUTAN) {
    return balasan({ ok: false, galat: 'tautan harus 1-10 alamat' }, 400);
  }
  const bersih = [...new Set(tautan.map((t) => String(t).trim()))];
  if (bersih.some((t) => !tautanSah(t))) {
    return balasan({ ok: false, galat: 'tautan harus http(s)' }, 400);
  }
  const kunci = await kunciEpisode(episode);
  await env.CACHE.put(kunci, JSON.stringify({ disimpan: Date.now(), tautan: bersih }));
  return balasan({ ok: true });
}

export default {
  async fetch(request, env) {
    if (request.method === 'OPTIONS') {
      return new Response(null, {
        status: 204,
        headers: {
          'Access-Control-Allow-Origin': '*',
          'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
          'Access-Control-Allow-Headers': 'Content-Type, X-Animekit-Kunci',
        },
      });
    }
    const url = new URL(request.url);
    if (url.pathname === '/ambil' && request.method === 'GET') {
      return tanganiAmbil(request, env);
    }
    if (url.pathname === '/simpan' && request.method === 'POST') {
      return tanganiSimpan(request, env);
    }
    if (url.pathname === '/' && request.method === 'GET') {
      return balasan({ ok: true, nama: 'animekit-cache' });
    }
    return balasan({ ok: false, galat: 'tidak dikenal' }, 404);
  },
};
