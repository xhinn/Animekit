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
 * - episode/video: 1 jam (3600 dtk) — umur URL video TERUKUR berjam-jam
 *   (ok.ru ~24 jam, googlevideo ~5-6 jam, vkspeed/Rumble/Pixeldrain
 *   tanpa kedaluwarsa), dan pemutar aplikasi pindah OTOMATIS ke server
 *   berikut bila satu URL keburu basi — jadi 1 jam aman. Ini tuas
 *   terbesar untuk pemakaian PUBLIK: batas gratis Workers 100 ribu
 *   request/hari hanya menghitung MISS (CDN melayani HIT tanpa memanggil
 *   Function — teruji CF-Cache-Status: HIT); episode populer yang
 *   ditonton banyak pengguna dalam 1 jam cukup 1 MISS untuk semuanya.
 *   Subrequest (fetch ke situs asal) TIDAK dihitung ke batas itu, tapi
 *   dibatasi 50 per pemanggilan di paket gratis — pemakaian kita
 *   paling banyak ~15-20 per MISS, masih aman.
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
  video: 3600,
  telegram: 600,
};

/** Dasar indeks HLS Telegram di cermin data-aplikasi. */
export const TG_INDEKS_DASAR =
  'https://raw.githubusercontent.com/xhinn/data-aplikasi/main/hls/telegram/';

/** Ambil JSON dari alamat dengan cache edge; null bila gagal/bukan objek. */
async function ambilJsonCache(alamat, ttlDetik) {
  try {
    const cache = typeof caches !== 'undefined' ? caches.default : null;
    const kunci = new Request(alamat);
    if (cache) {
      const kena = await cache.match(kunci).catch(() => null);
      if (kena) {
        const data = await kena.json().catch(() => null);
        if (data && typeof data === 'object') return data;
      }
    }
    const res = await fetch(alamat, {
      headers: { 'User-Agent': 'Mozilla/5.0' },
      signal: AbortSignal.timeout(10000),
    });
    if (!res.ok) return null;
    const data = await res.json().catch(() => null);
    if (!data || typeof data !== 'object') return null;
    if (cache) {
      const simpan = new Response(JSON.stringify(data), {
        headers: { 'Content-Type': 'application/json', 'Cache-Control': `public, max-age=${ttlDetik}` },
      });
      await cache.put(kunci, simpan).catch(() => {});
    }
    return data;
  } catch {
    return null;
  }
}

/** Daftar episode ber-HLS Telegram: { "<mal>": [ep, ...] }; {} bila gagal. */
export async function daftarTelegram() {
  const data = await ambilJsonCache(`${TG_INDEKS_DASAR}daftar.json`, 600);
  return data || {};
}

/** Indeks segmen satu episode Telegram; null bila belum ada/gagal. */
export async function indeksTelegram(mal, ep) {
  return await ambilJsonCache(`${TG_INDEKS_DASAR}${mal}-e${ep}.json`, 600);
}

/** Ambil teks satu alamat; throw bila HTTP tidak sukses / habis waktu. */
export async function ambilTeks(alamat, { referer, header = {}, batasMs = BATAS_AMBIL_MS } = {}) {
  const res = await fetch(alamat, {
    headers: {
      'User-Agent': AGEN_PENGGUNA,
      Accept: 'text/html,application/json,*/*',
      ...(referer ? { Referer: referer } : {}),
      ...header,
    },
    redirect: 'follow',
    signal: AbortSignal.timeout(batasMs),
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

/** Dekode escape JSON (\uXXXX, \/) + entitas HTML.
 * Dipakai sebelum cari alamat media: URL di JSON pemutar sering tertulis
 * https:\/\/... dengan \u0026, dan di HTML dengan &quot; — tanpa dekode,
 * regex berhenti di tengah dan alamatnya rusak (400 / salah). */
export function dekodeTeks(teks) {
  return String(teks || '')
    .replace(/\\u([0-9a-fA-F]{4})/g, (_, h) => String.fromCharCode(parseInt(h, 16)))
    .replace(/\\\//g, '/')
    .replace(/&quot;/g, '"').replace(/&#0?39;/g, "'")
    .replace(/&lt;/g, '<').replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&');
}

/** Ekstrak alamat MP4/m3u8 langsung dari teks HTML/JS satu halaman.
 * Ekstensi WAJIB di jalur (sebelum '?'): URL yang hanya menyebut .m3u8
 * di query (mis. arsip .tar Rumble ?r_file=chunklist.m3u8) bukan video
 * yang bisa diputar — dulu tertangkap sebagai HLS palsu. */
export function ekstrakMediaLangsung(teks) {
  const bersih = dekodeTeks(teks);
  const hasil = new Set();
  for (const m of bersih.matchAll(/https?:\/\/[^\s"'<>?]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?/g)) {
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
