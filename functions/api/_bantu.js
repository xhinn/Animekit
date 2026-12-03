'use strict';

/**
 * Pembantu bersama untuk endpoint animekit-api (Cloudflare Pages Functions).
 *
 * Dipakai semua rute di functions/api/ dan semua modul di _sumber/.
 * Tanpa dependensi npm — hanya fetch + regex bawaan Workers.
 *
 * ATURAN CACHE (supaya API tidak ambil ulang tiap permintaan):
 * - katalog: 1 jam (3600 dtk) — daftar berubah lambat.
 * - cari: 10 menit (600 dtk).
 * - detail: 30 menit (1800 dtk).
 * - episode/video: 10 menit (600 dtk) — tautan video bisa cepat basi.
 * - health: tanpa cache (no-store).
 * Cache memakai Cache API edge (caches.default). Di luar Workers
 * (mis. harness uji Node) caches tidak ada — kode tetap jalan tanpa
 * cache, tidak pernah throw karena itu.
 *
 * ATURAN JUJUR (tanpa data palsu):
 * - Sumber mati / halaman berubah / parse kosong = daftar kosong atau
 *   null, TIDAK PERNAH jawaban karangan. Rute membalas {"judul":[]} atau
 *   {"servers":[]} dengan galat HTTP 200 — pemanggil (aplikasi)
 *   menampilkan kosong; API saja, tanpa cadangan (perintah
 *   "Jangan ada cadangan").
 * - Tiap modul _sumber TIDAK PERNAH throw: gagal di langkah mana pun =
 *   kembalikan [] (daftar) atau null (detail).
 */

export const AGEN_PENGGUNA =
  'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36';
export const BATAS_AMBIL_MS = 20000;

/** Batas cache per jenis jawaban (detik). */
export const TTL = {
  katalog: 3600,
  cari: 600,
  detail: 1800,
  video: 600,
};

/** Ambil teks satu alamat; throw bila HTTP tidak sukses / habis waktu. */
export async function ambilTeks(alamat, { referer, header = {} } = {}) {
  const res = await fetch(alamat, {
    headers: {
      'User-Agent': AGEN_PENGGUNA,
      Accept: 'text/html,application/json,*/*',
      ...(referer ? { Referer: referer } : {}),
      ...header,
    },
    redirect: 'follow',
    signal: AbortSignal.timeout(BATAS_AMBIL_MS),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} dari ${alamat}`);
  return await res.text();
}

/** Ambil JSON satu alamat; throw bila HTTP tidak sukses / badan bukan JSON. */
export async function ambilJson(alamat, { referer, header = {} } = {}) {
  const teks = await ambilTeks(alamat, { referer, header });
  return JSON.parse(teks);
}

/** Jadikan alamat relatif absolut terhadap alamat dasar; null bila bukan http(s). */
export function jadikanAbsolut(url, dasar) {
  try {
    const hasil = new URL(String(url).trim(), dasar).toString();
    return hasil.startsWith('http') ? hasil : null;
  } catch {
    return null;
  }
}

/** Kualitas (angka p) dari sebuah URL, 0 bila tidak terbaca. */
export function kualitasDari(url) {
  let m = /(\d{3,4})p/.exec(url || '');
  if (m) return Number(m[1]);
  m = /\d{3,4}x(\d{3,4})/.exec(url || '');
  if (m) return Number(m[1]);
  return 0;
}

/** Rapikan teks: buang tag sisa, rapatkan spasi, potong ujung. */
export function bersihkanTeks(teks) {
  return String(teks || '')
    .replace(/<[^>]*>/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#039;|&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

/** Ekstrak alamat MP4/m3u8 langsung dari teks HTML/JS satu halaman. */
export function ekstrakMediaLangsung(teks) {
  const hasil = new Set();
  for (const m of String(teks).matchAll(/https?:\/\/[^\s"'<>]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?/g)) {
    hasil.add(m[0]);
  }
  return [...hasil];
}

/** Balasan JSON dengan CORS; ttlDetik > 0 = boleh di-cache edge selama itu. */
export function balasan(obj, status = 200, ttlDetik = 0) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Access-Control-Allow-Origin': '*',
      'Cache-Control': ttlDetik > 0 ? `public, max-age=${ttlDetik}` : 'no-store',
    },
  });
}

/** Jawaban preflight CORS. */
export function preflight() {
  return new Response(null, {
    status: 204,
    headers: {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type',
    },
  });
}

/**
 * Jalankan bangun() dengan cache edge: kena cache = kembalikan simpanan,
 * tidak kena = bangun lalu simpan (bila jawaban ok). Di luar Workers
 * (caches tidak ada) langsung bangun tanpa cache.
 */
export async function denganCache(request, ttlDetik, bangun) {
  const cache = typeof caches !== 'undefined' ? caches.default : null;
  if (cache) {
    try {
      const kena = await cache.match(request);
      if (kena) return kena;
    } catch {
      // Cache gagal dibaca — lanjut bangun seperti biasa.
    }
  }
  const hasil = await bangun();
  if (cache && hasil && hasil.ok) {
    try {
      await cache.put(request, hasil.clone());
    } catch {
      // Cache gagal ditulis — jawaban tetap dikembalikan.
    }
  }
  return hasil;
}
