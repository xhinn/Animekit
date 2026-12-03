'use strict';

/**
 * Sumber Animein — klien API JSON (BUKAN scraper HTML), port JS (zero-dep,
 * Workers) dari AnimeinSrc.kt yang sudah diperbaiki dari bedah APK 5.2.3.
 *
 * PETA ENDPOINT DARI BEDAH APK, BUKAN KARANGAN (jadx okeko.animein.stream
 * 5.2.3, HASIL-BEDAH.md):
 * - API utama: https://alpha-api.animein.net (hardcode, base TIDAK berubah
 *   lewat setup). xyz-api.animein.net HANYA host gambar.
 * - api.animein.net + gate.nextanimelist.com TIDAK ADA di APK — tidak dipakai.
 * - Setup: GET data/setup/data -> kunci data.domain_api_alpha.value
 *   (dibaca lalu dibuang; base tetap alpha-api).
 * - Auth: TIDAK ADA param query (interceptor APK justru menghapus
 *   id_user/key_client/apk_ver). Header: Authorization Bearer +
 *   X-Guest-Token; token tamu dari POST auth/guest {app_id: "animein-apk",
 *   package_name: "okeko.animein.stream", timestamp: detik epoch} ->
 *   tokens.guest_token (+expires_in, refresh_after). Endpoint publik
 *   (beranda/detail/episode/stream) TIDAK wajib auth — gagal ambil token =
 *   lanjut tanpa auth, bukan gagal.
 * - Beranda: data/home/list_new_episode + cadangan 3/2/home/hot|new|popular.
 * - Cari: 3/2/explore/movie + kunci "keyword" (data/movie/find mati di 5.2.3).
 * - Detail: 3/2/movie/detail/{id} -> data.movie + data.episode + data.season.
 * - Episode: 3/2/movie/episode/{id}.
 * - Stream: 3/2/episode/streamnew/{id} -> data.server[] {id, name, quality,
 *   link, type, domain, server_id, username}.
 * - Jadwal: 3/2/schedule/data (tidak dipakai di sini).
 * - Amplop jawaban: {data, error: bool, message}.
 * - VERSI_APK 5.2.3 (UA pemutar: "okhttp/4.12.0 ANIMEIN/5.2.3").
 *
 * TIPE SERVER (dari APK): direct = putar langsung; semi = muat di WebView;
 * web = buka browser luar. video() mengembalikan ketiganya supaya aplikasi
 * tahu: direct sebagai VideoSumber biasa; semi/web dengan label "WebView" /
 * "Browser" (dan kolom server yang sama) — pemutar yang menentukan, modul
 * ini TIDAK PERNAH mengarang tautan putar dari server embed.
 *
 * Bentuk jawaban (sama dengan modul _sumber lain):
 * - beranda(baseUrl)/cari(baseUrl, kata): [{id, judul, poster, alamat, info}]
 *   id judul "animein:<id>" seperti Kotlin.
 * - detail(baseUrl, alamatJudul): {judul, sinopsis, episode: [{nomor, judul, alamat}]} atau null
 *   alamatJudul STRING alamat detail; alamat episode "animein://episode/<id>" seperti Kotlin.
 * - video(baseUrl, alamatEpisode): [{label, server, url, header}]
 *   baseUrl diterima supaya tanda tangan sama dengan modul lain; host API
 *   tetap alpha-api (ditulis keras, sesuai bedah APK) — baseUrl tidak
 *   dipakai untuk fetch API.
 *
 * ATURAN JUJUR: semua fungsi async dan TIDAK PERNAH throw — gagal di
 * langkah mana pun = [] (daftar) atau null (detail). Tanpa data palsu.
 */

import { ambilJson, jadikanAbsolut } from '../_bantu.js';

/** API utama Animein (hardcode di APK; base TIDAK berubah lewat setup). */
export const API_UTAMA = 'https://alpha-api.animein.net';

/** Versi APK yang dibedah (dipakai di UA pemutar). */
export const VERSI_APK = '5.2.3';

const ID_APLIKASI_TAMU = 'animein-apk';
const PAKET_APLIKASI = 'okeko.animein.stream';
const BATAS_HALAMAN = 100;
const MAKS_HALAMAN_CARI = 10;

/** Kunci cari yang dicoba berurutan; "keyword" dulu — itu kunci nyata di APK. */
const KUNCI_CARI = ['keyword', 'query', 'q', 'search', 'title', 'name'];

/** Jalur cari. Hanya 3/2/explore/movie — data/movie/find mati di 5.2.3. */
const JALUR_CARI = ['3/2/explore/movie'];

/** Jalur beranda yang dicoba berurutan sampai ada isinya. */
const JALUR_BERANDA = [
  'data/home/list_new_episode',
  '3/2/home/hot',
  '3/2/home/new',
  '3/2/home/popular',
];

/** UA API (okhttp) + UA pemutar (UA bawaan + " ANIMEIN/5.2.3"). */
const UA_API = 'okhttp/4.12.0';
const UA_PEMUTAR = `okhttp/4.12.0 ANIMEIN/${VERSI_APK}`;

/** Token tamu + batas berlakunya (epoch ms) + jeda coba ulang sesudah gagal. */
let tokenTamu = null;
let tokenTamuBerlakuSampaiMs = 0;

// ------------------------------------------------------------ HTTP + JSON

/**
 * Ambil token tamu (POST auth/guest) bila belum ada / sudah mau habis.
 * Null bila gagal — endpoint publik tidak wajib auth, jadi pemanggil
 * lanjut tanpa header auth. Token diperbarui sebelum habis (refresh_after,
 * bawaan 540 dtk; potong 30 dtk pengaman). Bila gagal, jangan coba lagi
 * selama 60 dtk. Token basi tidak pernah dikirim.
 */
async function ambilTokenTamu() {
  const sekarang = Date.now();
  if (sekarang < tokenTamuBerlakuSampaiMs) return tokenTamu;
  tokenTamu = null;
  let teks;
  try {
    const res = await fetch(`${API_UTAMA}/auth/guest`, {
      method: 'POST',
      headers: {
        'User-Agent': UA_API,
        'Content-Type': 'application/json',
        Accept: 'application/json',
      },
      body: JSON.stringify({
        app_id: ID_APLIKASI_TAMU,
        package_name: PAKET_APLIKASI,
        timestamp: Math.floor(sekarang / 1000),
      }),
      signal: AbortSignal.timeout(20000),
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    teks = await res.text();
  } catch {
    tokenTamuBerlakuSampaiMs = sekarang + 60000;
    return null;
  }
  let tokenObj = null;
  try {
    tokenObj = JSON.parse(teks).data?.tokens || null;
  } catch {
    tokenObj = null;
  }
  if (!tokenObj) {
    tokenTamuBerlakuSampaiMs = sekarang + 60000;
    return null;
  }
  const token = String(tokenObj.guest_token || '').trim() || null;
  const habis = Number(tokenObj.expires_in) || 0;
  if (!token || habis <= 0) {
    tokenTamuBerlakuSampaiMs = sekarang + 60000;
    return null;
  }
  const segar = tokenObj.refresh_after !== undefined ? Number(tokenObj.refresh_after) || 540 : 540;
  tokenTamu = token;
  tokenTamuBerlakuSampaiMs = sekarang + Math.min(segar, Math.max(1, habis - 30)) * 1000;
  return token;
}

/** Header tiap panggil API: UA + auth tamu bila ada token. */
async function headerApi() {
  const peta = { 'User-Agent': UA_API };
  const token = await ambilTokenTamu().catch(() => null);
  if (token) {
    peta.Authorization = `Bearer ${token}`;
    peta['X-Guest-Token'] = token;
  }
  return peta;
}

/** Ambil satu alamat sebagai JSON; null bila gagal / bukan JSON / error=true. */
async function ambilJsonApi(alamat) {
  try {
    const header = await headerApi();
    const json = await ambilJson(alamat, { header });
    if (!json || typeof json !== 'object' || json.error === true) return null;
    return json;
  } catch {
    return null;
  }
}

/**
 * Tentukan domain API hidup lewat setup. Base SELALU alpha-api (seperti
 * APK — nilai setup dibaca lalu dibuang); setup di sini hanya penanda
 * host hidup. Kunci yang dibaca: data.domain_api_alpha.value.
 * Setup gagal pun tidak menggagalkan apa pun; api() tetap mencoba.
 */
let dasarDitentukan = false;
async function tentukanDasar(paksa = false) {
  if (dasarDitentukan && !paksa) return;
  try {
    await ambilJsonApi(`${API_UTAMA}/data/setup/data`);
  } catch {
    // Setup gagal — lanjut saja, api() tetap mencoba.
  }
  dasarDitentukan = true;
}

/** Bangun URL API tanpa param auth (interceptor APK justru menghapusnya). */
function bangunUrl(jalur, param = {}) {
  const query = new URLSearchParams(param).toString();
  const dasar = `${API_UTAMA}/${String(jalur).replace(/^\/+/, '')}`;
  return query ? `${dasar}?${query}` : dasar;
}

/**
 * Panggil satu endpoint API. Satu host (alpha-api); bila gagal, setup
 * diulang sekali lalu coba sekali lagi. Null bila tetap gagal.
 */
async function api(jalur, param = {}) {
  await tentukanDasar();
  const pertama = await ambilJsonApi(bangunUrl(jalur, param));
  if (pertama) return pertama;
  await tentukanDasar(true);
  return await ambilJsonApi(bangunUrl(jalur, param));
}

/** Ambil larik di bawah data.{kunci...} (atau di akar); kosong bila tidak ada. */
function larikDiBawah(root, kunci, cariApaPun = false) {
  if (!root || typeof root !== 'object') return [];
  const data = root.data;
  if (Array.isArray(data)) return data;
  if (data && typeof data === 'object') {
    for (const k of kunci) {
      if (Array.isArray(data[k])) return data[k];
    }
  }
  for (const k of kunci) {
    if (Array.isArray(root[k])) return root[k];
  }
  if (cariApaPun && data && typeof data === 'object') {
    for (const k of Object.keys(data)) {
      const v = data[k];
      if (Array.isArray(v) && v.length > 0 && v[0] && typeof v[0] === 'object') return v;
    }
  }
  return [];
}

/** Ambil string pertama yang tidak kosong dari beberapa kunci. */
function teks(obj, ...kunci) {
  if (!obj || typeof obj !== 'object') return null;
  for (const k of kunci) {
    const v = obj[k];
    if (v === null || v === undefined) continue;
    if (typeof v === 'boolean' || typeof v === 'object') continue;
    const s = String(v).trim();
    if (s && s.toLowerCase() !== 'null') return s;
  }
  return null;
}

/** Jadikan alamat relatif absolut terhadap apiBase. */
function urlPenuh(u) {
  const s = String(u || '').trim();
  if (!s || s.toLowerCase() === 'null') return null;
  if (s.startsWith('//')) return `https:${s}`;
  if (s.includes('://')) return perbaikiUrl(s);
  return perbaikiUrl(jadikanAbsolut(s, `${API_UTAMA}/`));
}

/** Rapikan garis miring ganda di dalam URL (kecuali sesudah skema). */
function perbaikiUrl(u) {
  if (!u) return u;
  const idx = u.indexOf('://');
  if (idx < 0) return u;
  return u.slice(0, idx + 3) + u.slice(idx + 3).replace(/\/+/g, '/');
}

/** Bersihkan teks sinopsis dari karakter rusak (seperti cleanText provider). */
function bersihkanSinopsis(s) {
  if (s === null || s === undefined) return null;
  return String(s)
    .replace(/â€œ/g, '“')
    .replace(/â€\u009d/g, '”')
    .replace(/â€™/g, '’')
    .replace(/â€"/g, '—')
    .replace(/â€¦/g, '…')
    .trim() || null;
}

function tahunDari(obj) {
  const mulai = teks(obj, 'aired_start');
  const tahun = mulai ? Number(String(mulai).slice(0, 4)) : NaN;
  if (Number.isFinite(tahun) && tahun > 1900) return tahun;
  const t = Number(teks(obj, 'year'));
  return Number.isFinite(t) && t > 0 ? t : null;
}

function statusDari(s) {
  if (!s) return null;
  const atas = String(s).toUpperCase();
  if (atas === 'ONGOING') return 'Ongoing';
  if (atas === 'FINISHED' || atas === 'COMPLETED') return 'Completed';
  return s;
}

// ---------------------------------------------------------------- Beranda

/** Daftar rilisan terbaru; coba tiap jalur sampai ada isinya. */
export async function beranda(baseUrl) {
  void baseUrl; // Host API tetap alpha-api (bedah APK); baseUrl hanya penanda tangan.
  try {
    for (const jalur of JALUR_BERANDA) {
      const root = await api(jalur, { page: '1', limit: String(BATAS_HALAMAN) });
      const daftar = parseFilm(root);
      if (daftar.length > 0) return daftar;
    }
    return [];
  } catch {
    return [];
  }
}

// ------------------------------------------------------------------- Cari

/** Cari judul berdasarkan kata kunci. */
export async function cari(baseUrl, kata) {
  void baseUrl; // Host API tetap alpha-api (bedah APK); baseUrl hanya penanda tangan.
  try {
    const q = String(kata || '').trim();
    if (!q) return [];
    for (const jalur of JALUR_CARI) {
      // Garis dasar: halaman 1 TANPA kata kunci. Bila hasil cari sama
      // persis dengan garis dasar, situs mengabaikan kata kunci —
      // jangan laporkan daftar generik itu sebagai hasil cari.
      const dasar = idDari(await cariSatu(jalur, null, 1));
      for (const kunci of KUNCI_CARI) {
        const pertama = await cariSatu(jalur, [kunci, q], 1);
        if (pertama.length === 0) continue;
        if (dasar.length > 0 && samaDaftar(idDari(pertama), dasar)) continue;
        return await kumpulkanCari(jalur, kunci, q, pertama);
      }
    }
    return [];
  } catch {
    return [];
  }
}

/** Satu halaman cari; kunciNilai null = tanpa kata kunci (untuk garis dasar). */
async function cariSatu(jalur, kunciNilai, halaman) {
  const param = { page: String(halaman) };
  if (kunciNilai) param[kunciNilai[0]] = kunciNilai[1];
  const root = await api(jalur, param);
  return larikDiBawah(root, ['movie', 'movies', 'list', 'items', 'results'], true);
}

function idDari(larik) {
  return larik.slice(0, 10).map((o) => teks(o, 'id')).filter((id) => id !== null);
}

function samaDaftar(a, b) {
  return a.length === b.length && a.every((v, i) => v === b[i]);
}

/** Kumpulkan semua halaman cari sampai kosong (maks. 10 halaman). */
async function kumpulkanCari(jalur, kunci, q, pertama) {
  const terlihat = new Set();
  const semua = [];
  let halaman = 1;
  let larik = pertama;
  for (;;) {
    let ditambah = 0;
    for (const obj of larik) {
      if (!obj || typeof obj !== 'object') continue;
      const id = teks(obj, 'id');
      if (!id || terlihat.has(id)) continue;
      terlihat.add(id);
      semua.push(obj);
      ditambah++;
    }
    if (ditambah === 0 || halaman >= MAKS_HALAMAN_CARI) break;
    halaman++;
    larik = await cariSatu(jalur, [kunci, q], halaman);
  }
  return parseLarikFilm(semua);
}

// ----------------------------------------------------------------- Detail

/**
 * Ambil sinopsis + daftar episode satu judul.
 * alamatJudul: STRING alamat detail (dari rute); objek {id, alamat}
 * lama tetap diterima sebagai cadangan.
 */
export async function detail(baseUrl, alamatJudul) {
  void baseUrl; // Host API tetap alpha-api (bedah APK); baseUrl hanya penanda tangan.
  try {
    const id = idJudulDari(alamatJudul);
    if (!id) return null;
    const akar = await api(`3/2/movie/detail/${id}`);
    if (!akar) return null;
    const dataObj = akar.data && typeof akar.data === 'object' ? akar.data : akar;
    const film = dataObj.movie && typeof dataObj.movie === 'object' ? dataObj.movie : dataObj;
    const namaJudul = teks(film, 'title');
    if (!namaJudul) return null;

    const posterLama = (alamatJudul && typeof alamatJudul === 'object' && alamatJudul.poster) || null;
    const poster = urlPenuh(teks(film, 'image_poster') || teks(film, 'image_cover'))
      || posterLama;
    const sinopsis = bersihkanSinopsis(teks(film, 'synopsis', 'description'));

    let larikEp = larikDiBawah(await api(`3/2/movie/episode/${id}`), ['episode', 'episodes', 'list']);
    if (larikEp.length === 0) {
      larikEp = larikDiBawah(akar, ['episode', 'episodes']);
    }
    const alamat = typeof alamatJudul === 'string'
      ? alamatJudul.trim()
      : `${API_UTAMA}/3/2/movie/detail/${id}`;
    return {
      judul: { id: `animein:${id}`, judul: namaJudul, poster, alamat },
      sinopsis: sinopsis || null,
      episode: parseEpisode(larikEp),
    };
  } catch {
    return null;
  }
}

/**
 * Id film dari alamat detail .../detail/<id> (STRING dari rute),
 * bentuk "animein:<id>", atau objek {id, alamat} lama.
 */
function idJudulDari(alamatJudul) {
  if (!alamatJudul) return null;
  if (typeof alamatJudul === 'object') {
    const alamat = String(alamatJudul.alamat || '');
    const dariAlamat = alamat.split('/').pop().split('?')[0].trim();
    if (dariAlamat) return dariAlamat;
    const id = String(alamatJudul.id || '');
    return id.includes(':') ? id.split(':').pop().trim() : id.trim() || null;
  }
  const s = String(alamatJudul).trim();
  if (!s) return null;
  if (s.includes('://')) {
    return s.split('/').pop().split('?')[0].trim() || null;
  }
  if (s.includes(':')) {
    return s.split(':').pop().trim() || null;
  }
  return s.split('/').pop().split('?')[0].trim() || null;
}

// ------------------------------------------------------------------ Video

/**
 * Selesaikan episode menjadi daftar aliran dari streamnew.
 * alamatEpisode: "animein://episode/<id>" atau objek {alamat}.
 * - direct (atau tautan .mp4/.m3u8/googlevideo/storages.animein/assets_xyz):
 *   VideoSumber biasa yang bisa diputar langsung.
 * - semi: label "WebView - <nama>" (server "WebView") — muat di WebView.
 * - web: label "Browser - <nama>" (server "Browser") — buka browser luar.
 * Aplikasi membaca kolom server/label untuk menentukan pemutarnya.
 */
export async function video(baseUrl, alamatEpisode) {
  void baseUrl; // Host API tetap alpha-api (bedah APK); baseUrl hanya penanda tangan.
  try {
    const epId = idEpisodeDari(alamatEpisode);
    if (!epId) return [];
    const akar = await api(`3/2/episode/streamnew/${epId}`);
    if (!akar) return [];
    const dataObj = akar.data && typeof akar.data === 'object' ? akar.data : {};
    const server = Array.isArray(dataObj.server) ? dataObj.server : [];
    const terkumpul = new Map();
    for (const s of server) {
      if (!s || typeof s !== 'object') continue;
      const tautan = urlPenuh(teks(s, 'link', 'url'));
      if (!tautan || terkumpul.has(tautan)) continue;
      const tipe = String(teks(s, 'type') || '').toLowerCase();
      const namaServer = teks(s, 'name') || 'Animein';
      const kualitas = teks(s, 'quality') || '';
      const header = { Referer: API_UTAMA, 'User-Agent': UA_PEMUTAR };
      if (tipe === 'semi') {
        // WebView — tautan embed, bukan aliran langsung.
        terkumpul.set(tautan, {
          label: kualitas ? `WebView - ${kualitas} - ${namaServer}` : `WebView - ${namaServer}`,
          server: 'WebView',
          url: tautan,
          header,
        });
        continue;
      }
      if (tipe === 'web') {
        // Browser luar — tautan halaman, bukan aliran langsung.
        terkumpul.set(tautan, {
          label: kualitas ? `Browser - ${kualitas} - ${namaServer}` : `Browser - ${namaServer}`,
          server: 'Browser',
          url: tautan,
          header,
        });
        continue;
      }
      // direct: hanya yang benar-benar aliran langsung.
      const langsung = tipe === 'direct'
        || tautan.toLowerCase().includes('.mp4')
        || tautan.toLowerCase().includes('.m3u8')
        || tautan.includes('googlevideo')
        || tautan.includes('storages.animein')
        || tautan.includes('assets_xyz');
      if (!langsung) continue;
      const label = kualitas ? `${kualitas} - ${namaServer}` : namaServer;
      terkumpul.set(tautan, { label, server: namaServer, url: tautan, header });
    }
    return [...terkumpul.values()];
  } catch {
    return [];
  }
}

/** Id episode dari "animein://episode/<id>" atau segmen terakhir alamat. */
function idEpisodeDari(alamatEpisode) {
  const alamat = typeof alamatEpisode === 'string'
    ? alamatEpisode
    : (alamatEpisode && alamatEpisode.alamat ? String(alamatEpisode.alamat) : '');
  const bersih = alamat.replace(/^animein:\/\/episode\//, '').trim();
  const id = bersih.split('/').pop().split('?')[0].trim();
  return id || null;
}

// ------------------------------------------------------------------ Parse

function parseFilm(root) {
  if (!root) return [];
  return parseLarikFilm(
    larikDiBawah(root, ['movie', 'movies', 'list', 'items', 'results'], true),
  );
}

function parseLarikFilm(larik) {
  const hasil = [];
  for (const obj of larik) {
    if (!obj || typeof obj !== 'object') continue;
    const id = teks(obj, 'id', 'id_movie');
    if (!id) continue;
    const judulTeks = teks(obj, 'title', 'movie_title');
    if (!judulTeks) continue;
    const poster = urlPenuh(teks(obj, 'image_poster', 'image_cover', 'poster', 'image'));
    const tahun = tahunDari(obj);
    const status = statusDari(teks(obj, 'status'));
    const info = [tahun ? String(tahun) : null, status].filter(Boolean).join(' • ') || null;
    hasil.push({
      id: `animein:${id}`,
      judul: judulTeks,
      poster: poster || null,
      alamat: `${API_UTAMA}/3/2/movie/detail/${id}`,
      info,
    });
  }
  return hasil;
}

function parseEpisode(larik) {
  const hasil = [];
  larik.forEach((obj, i) => {
    if (!obj || typeof obj !== 'object') return;
    const epId = teks(obj, 'id');
    if (!epId) return;
    const angka = Number(teks(obj, 'index', 'episode', 'number'));
    const nomor = Number.isFinite(angka) ? Math.trunc(angka) : i + 1;
    const judulEp = teks(obj, 'title') || `Episode ${nomor}`;
    hasil.push({
      nomor,
      judul: judulEp,
      alamat: `animein://episode/${epId}`,
    });
  });
  return hasil.sort((a, b) => a.nomor - b.nomor);
}
