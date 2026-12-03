'use strict';

/**
 * Daftar modul sumber animekit-api + alamat dasar tiap situs.
 *
 * Alamat dasar (baseUrl) dibaca dari server.json cermin data-aplikasi —
 * SATU sumber kebenaran yang sama dengan aplikasi — supaya situs pindah
 * alamat cukup diubah di server.json, API tidak perlu diperbarui.
 * Bila server.json tidak bisa diambil, dipakai tabel bawaan di bawah
 * (alamat terakhir yang diketahui; tulis tanggalnya bila diubah).
 *
 * Tiap modul di _sumber/<id>.js mengekspor {beranda, cari, detail, video}
 * (lihat _bantu.js untuk aturan: tidak pernah throw, tanpa data palsu).
 */

import * as kuramanime from './_sumber/kuramanime.js';
import * as otakudesu from './_sumber/otakudesu.js';
import * as samehadaku from './_sumber/samehadaku.js';
import * as oploverz from './_sumber/oploverz.js';
import * as nontonanimeid from './_sumber/nontonanimeid.js';
import * as anichin from './_sumber/anichin.js';
import * as kopidong from './_sumber/kopidong.js';
import * as kazefuri from './_sumber/kazefuri.js';
import * as animein from './_sumber/animein.js';
import * as zokoanime from './_sumber/zokoanime.js';

export const MODUL = {
  kuramanime,
  otakudesu,
  samehadaku,
  oploverz,
  nontonanimeid,
  anichin,
  kopidong,
  kazefuri,
  animein,
  zokoanime,
};

/** Alamat cermin server.json (sama dengan CERMIN_BOOTSTRAP aplikasi). */
export const SERVER_JSON =
  'https://raw.githubusercontent.com/xhinn/data-aplikasi/main/server.json';

/**
 * Tabel bawaan alamat dasar (terakhir diketahui 2026-12-03).
 * Dipakai HANYA bila server.json tidak bisa diambil.
 */
export const BAWAAN_BASE_URL = {
  kuramanime: 'https://v20.kuramanime.ing',
  otakudesu: 'https://otakudesu.blog',
  samehadaku: 'https://samehadaku.io',
  oploverz: 'https://oploverz.org',
  nontonanimeid: 'https://nontonanimeid.my.id',
  anichin: 'https://anichin.co',
  kopidong: 'https://kopidong.com',
  kazefuri: 'https://kazefuri.top',
  animein: 'https://animein.net',
  // ZokoAnime: alamat situsnya (untuk tampil/cocok pemilik di aplikasi).
  // Metadata diambil porter dari API Kitsu + embed zokoanime.video
  // (alamat layanan tetap, ditulis di porter) — bukan dari baseUrl ini.
  zokoanime: 'https://hianimes.se',
};

/** Daftar id sumber yang didukung API (urut prioritas konfigurasi). */
export const ID_SUMBER = Object.keys(BAWAAN_BASE_URL);

/**
 * Ambil peta id -> baseUrl dari server.json (di-cache 10 menit di edge).
 * Gagal = tabel bawaan. Tidak pernah throw.
 */
export async function petaBaseUrl(request) {
  try {
    const { ambilJson } = await import('./_bantu.js');
    const cache = typeof caches !== 'undefined' ? caches.default : null;
    const kunci = new Request(SERVER_JSON);
    let data = null;
    if (cache) {
      const kena = await cache.match(kunci).catch(() => null);
      if (kena) data = await kena.json().catch(() => null);
    }
    if (!data) {
      data = await ambilJson(SERVER_JSON);
      if (cache) {
        const simpan = new Response(JSON.stringify(data), {
          headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=600' },
        });
        await cache.put(kunci, simpan).catch(() => {});
      }
    }
    const peta = {};
    const daftar = Array.isArray(data?.sumber) ? data.sumber : [];
    for (const s of daftar) {
      if (s && typeof s.id === 'string' && typeof s.baseUrl === 'string' && s.baseUrl.trim()) {
        peta[s.id] = s.baseUrl.trim().replace(/\/+$/, '');
      }
    }
    if (Object.keys(peta).length > 0) return peta;
    return { ...BAWAAN_BASE_URL };
  } catch {
    return { ...BAWAAN_BASE_URL };
  }
}

/** Modul sumber dari id; null bila id tidak dikenal. */
export function modulDariId(id) {
  return MODUL[String(id || '')] || null;
}
