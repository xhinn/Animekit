'use strict';

/**
 * Sumber ZokoAnime (HiAnime) — porter JS (zero-dep, Cloudflare Workers).
 *
 * Arsitektur (TERVERIFIKASI dari edge Cloudflare, 2026-12-03):
 * - Katalog/cari/detail TIDAK dari hianimes.se: halaman HTML-nya dari
 *   edge hanya cangkang Next.js (beranda 82 KB tanpa kartu; /search,
 *   /ajax/search/suggest, /az-list, dan halaman judul semuanya
 *   redirect ke /home; /filter hanya gema kata kunci, tanpa kartu).
 *   Yang dipakai untuk metadata adalah API PUBLIK KITSU (200 dari
 *   edge): cari, trending, detail, poster, jumlah episode, dan
 *   mapping ke MAL ID (include=mappings -> myanimelist/anime).
 * - Video TIDAK dari hianimes.se: dari server embed ZokoAnime
 *   (zokoanime.video) — 200 dari edge, window.__P ada. Metode sama
 *   seperti zoko.py: halaman embed
 *   https://zokoanime.video/stream/mal/<MAL_ID>/<EP>/sub
 *   -> window.__P="..." -> base64 -> XOR kunci "otaku-embed-v1"
 *   -> JSON {src: master .m3u8, subtitles: [{lang, label, src}]}.
 * - Alamat video yang dikembalikan BUKAN master mentah, melainkan
 *   /api/putar (lihat putar.js): master DITULIS ULANG di API —
 *   URI varian dijadikan absolut + disisipi trek SUBTITLES
 *   (Indonesia bila ada, Inggris juga). Master mentah TIDAK memuat
 *   trek subtitle sama sekali (teruji: 0 TYPE=SUBTITLES), jadi tanpa
 *   tulis ulang, pemutar tidak akan menampilkan subtitle apa pun.
 * - URL .m3u8/.vtt penyedia TIDAK butuh Referer untuk segmen video
 *   (teruji 200 tanpa Referer), tapi .vtt WAJIB Referer = alamat embed
 *   (403 tanpa Referer) — header itu dikembalikan bersama server
 *   (VideoSumber.header) dan pemutar mengirimkannya ke semua
 *   permintaan, termasuk subtitle. Token tanda tangan (?v=...) TIDAK
 *   dibutuhkan varian/segmen (teruji 200 tanpa token).
 * - Tautan TIDAK PERNAH disimpan mentah: tiap ketukan, API mengambil
 *   embed segar (cache edge 1 jam — umur URL terukur berjam-jam).
 *
 * Format id judul: "zokoanime:<id Kitsu>".
 * Format alamat episode: "zokoanime:<id Kitsu>:<id MAL>:<nomor>".
 *
 * JAMINAN SUB INDO (jujur): trek Indonesia dipakai bila penyedia
 * memilikinya (cek dari LABEL "Indonesian", BUKAN lang — jebakan lama:
 * entri Indo bisa ber-lang "en"); bila tidak ada, dipakai terjemahan
 * cache pabrik (lihat putar.js + sub/index.json di data-aplikasi).
 * Bila keduanya tidak ada, episode itu TIDAK punya trek Indo —
 * API tidak mengarang. Cakupan cache tumbuh lewat pabrik.
 *
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 */

import { ambilTeks, ambilJson, jadikanAbsolut, bersihkanTeks, daftarTelegram } from '../_bantu.js';

/** Basis API Kitsu (alamat layanan tetap, bukan cermin yang berpindah). */
export const KITSU = 'https://kitsu.io/api/edge';
/** Basis server embed ZokoAnime (alamat layanan tetap). */
export const EMBED_DASAR = 'https://zokoanime.video/stream/mal';
/** Kunci XOR payload embed (sama seperti zoko.py). */
const KUNCI_EMBED = 'otaku-embed-v1';

/** Dekode payload window.__P: base64 lalu XOR kunci. */
export function dekodeEmbed(payload) {
  const b64 = atob(String(payload || '').trim());
  const bytes = new Uint8Array(b64.length);
  for (let i = 0; i < b64.length; i++) {
    bytes[i] = b64.charCodeAt(i) ^ KUNCI_EMBED.charCodeAt(i % KUNCI_EMBED.length);
  }
  return JSON.parse(new TextDecoder().decode(bytes));
}

/** Ambil + dekode JSON embed satu episode; null bila gagal. */
export async function ambilEmbed(malId, nomor) {
  const embed = `${EMBED_DASAR}/${malId}/${nomor}/sub`;
  try {
    const html = await ambilTeks(embed);
    const m = /window\.__P="([^"]+)"/.exec(html);
    if (!m) return null;
    const data = dekodeEmbed(m[1]);
    if (!data || typeof data.src !== 'string' || !data.src) return null;
    return { embed, master: data.src, subtitles: Array.isArray(data.subtitles) ? data.subtitles : [] };
  } catch {
    return null;
  }
}

/** Alamat embed satu episode (untuk header Referer). */
export function alamatEmbed(malId, nomor) {
  return `${EMBED_DASAR}/${malId}/${nomor}/sub`;
}

// ------------------------------------------------------------------ kartu

/** Kartu dari satu objek anime Kitsu. */
function kartuDariKitsu(o) {
  if (!o || !o.id) return null;
  const a = o.attributes || {};
  const judul = (a.canonicalTitle || (a.titles && a.titles.en) || a.slug || '').trim();
  if (!judul) return null;
  const poster = a.posterImage || {};
  const status = a.status || '';
  const ep = a.episodeCount;
  const info = [status, ep ? `${ep} episode` : ''].filter(Boolean).join(' · ') || null;
  return {
    id: `zokoanime:${o.id}`,
    judul,
    poster: poster.small || poster.medium || poster.large || poster.original || null,
    alamat: `zokoanime:${o.id}`,
    info,
  };
}

/** Kartu dari jawaban list Kitsu (data[]). */
function kartuDariDaftar(data) {
  const hasil = [];
  const daftar = Array.isArray(data) ? data : [];
  for (const o of daftar) {
    const k = kartuDariKitsu(o);
    if (k) hasil.push(k);
  }
  return hasil;
}

export async function beranda() {
  try {
    const data = await ambilJson(`${KITSU}/anime?sort=-updatedAt&page[limit]=20`);
    return kartuDariDaftar(data && data.data);
  } catch {
    return [];
  }
}

export async function cari(baseUrl, kata) {
  try {
    const q = encodeURIComponent(String(kata || '').trim());
    if (!q) return [];
    const data = await ambilJson(`${KITSU}/anime?filter[text]=${q}&page[limit]=20`);
    return kartuDariDaftar(data && data.data);
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- detail

/** ID MAL dari mappings Kitsu (included); null bila tidak ada. */
function malDariMappings(jawaban) {
  const included = Array.isArray(jawaban && jawaban.included) ? jawaban.included : [];
  for (const inc of included) {
    const a = inc && inc.attributes;
    if (inc && inc.type === 'mappings' && a && a.externalSite === 'myanimelist/anime' && a.externalId) {
      const n = Number(a.externalId);
      if (n > 0) return n;
    }
  }
  return null;
}

/**
 * Peta darurat Kitsu -> MAL untuk judul yang pemetaan MAL-nya belum
 * ada di Kitsu (musim baru, pemetaan Kitsu tertinggal). Tanpa id MAL,
 * detail() tidak bisa membangun daftar episode (alamat episode butuh
 * id MAL) sehingga halaman detail aplikasi kosong padahal episode
 * sudah tayang di ZokoAnime. Tambah entri bila judul lain kena
 * masalah yang sama — verifikasi id MAL lewat zoko.py (embed
 * ZokoAnime hidup untuk MAL itu) sebelum menambah.
 */
const MAL_DARURAT = {
  50626: 63801, // Ranma 1/2 (2024) 3
};

export async function detail(baseUrl, alamatJudul) {
  const m = /^zokoanime:(\d+)$/.exec(String(alamatJudul || '').trim());
  if (!m) return null;
  const kitsuId = m[1];
  let jawaban;
  try {
    jawaban = await ambilJson(`${KITSU}/anime/${kitsuId}?include=mappings`);
  } catch {
    return null;
  }
  const o = jawaban && jawaban.data;
  if (!o) return null;
  const a = o.attributes || {};
  const judul = (a.canonicalTitle || (a.titles && a.titles.en) || a.slug || '').trim();
  const poster = a.posterImage || {};
  const status = a.status || '';
  let jumlah = Number(a.episodeCount) || 0;
  // episodeCount kosong (seri tayang) -> hitung dari meta endpoint episode.
  if (!jumlah) {
    try {
      const ep = await ambilJson(`${KITSU}/anime/${kitsuId}/episodes?page[limit]=1`);
      jumlah = Number(ep && ep.meta && ep.meta.count) || 0;
    } catch {
      jumlah = 0;
    }
  }
  const malId = malDariMappings(jawaban) || MAL_DARURAT[Number(kitsuId)] || null;
  const episode = [];
  if (malId && jumlah > 0) {
    for (let n = 1; n <= jumlah; n++) {
      episode.push({
        nomor: n,
        judul: `Episode ${n}`,
        alamat: `zokoanime:${kitsuId}:${malId}:${n}`,
      });
    }
  }
  const info = [status, jumlah ? `${jumlah} episode` : ''].filter(Boolean).join(' · ') || null;
  if (!judul && episode.length === 0) return null;
  return {
    judul,
    poster: poster.small || poster.medium || poster.large || poster.original || null,
    sinopsis: (a.synopsis || '').trim() || null,
    info,
    episode,
  };
}

// ------------------------------------------------------------------ video

/** Kualitas tertinggi (p) dari teks master .m3u8; 0 bila tidak terbaca. */
function kualitasMaster(teksMaster) {
  let maks = 0;
  for (const m of String(teksMaster || '').matchAll(/RESOLUTION=\d+x(\d+)/g)) {
    const n = Number(m[1]);
    if (n > maks) maks = n;
  }
  return maks;
}

export async function video(baseUrl, alamatEpisode) {
  const m = /^zokoanime:\d+:(\d+):(\d+)$/.exec(String(alamatEpisode || '').trim());
  if (!m) return [];
  const malId = Number(m[1]);
  const nomor = Number(m[2]);
  const hasil = [];
  // Telegram HLS (tanpa tunggu) DIDAHULUKAN bila episode ini sudah
  // diunggah ke Telegram — dicek dari daftar hls/telegram/daftar.json
  // di data-aplikasi. Sengaja dicek SEBELUM embed Zoko: bila Zoko
  // mati, episode Telegram tetap bisa diputar ("Harus bisa semua").
  try {
    const daftar = await daftarTelegram();
    const eps = Array.isArray(daftar[String(malId)]) ? daftar[String(malId)] : [];
    if (eps.includes(nomor)) {
      hasil.push({
        label: 'Telegram 1080p',
        server: 'Telegram',
        url: '',
        // Penanda untuk episode.js: ganti url dengan /api/putar
        // sumber=telegram (playlist segar dari segmen Telegram).
        putar: { sumber: 'telegram', mal: malId, ep: nomor },
      });
    }
  } catch {
    // Daftar Telegram tidak terbaca — bukan penghalang, lanjut Zoko.
  }
  const embed = await ambilEmbed(malId, nomor);
  if (!embed) return hasil;
  // Ambil master untuk label kualitas (sekaligus memastikan master hidup).
  let kualitas = 0;
  try {
    const teksMaster = await ambilTeks(embed.master, { referer: embed.embed });
    kualitas = kualitasMaster(teksMaster);
  } catch {
    return hasil;
  }
  hasil.push({
    label: kualitas > 0 ? `${kualitas}p` : 'ZokoAnime',
    server: 'ZokoAnime',
    url: embed.master,
    header: { Referer: embed.embed },
    // Penanda untuk episode.js: ganti url dengan /api/putar (master
    // ditulis ulang + trek subtitle disisipkan). Bukan bagian jawaban
    // akhir — episode.js menghapusnya sesudah dipakai.
    putar: { mal: malId, ep: nomor },
  });
  return hasil;
}
