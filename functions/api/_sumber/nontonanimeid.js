'use strict';

/**
 * Sumber NontonAnimeID — port JS (zero-dep, Cloudflare Workers) dari
 * NontonanimeidSrc.kt.
 *
 * Situs Blogger: beranda + cari LEWAT FEED JSON, bukan HTML:
 * - Beranda: {base}/feeds/posts/summary?alt=json&max-results=50
 * - Cari:    {base}/feeds/posts/summary?q=<kata>&alt=json&max-results=50
 * Tiap entri feed = satu judul; tautan rel="alternate" = halaman judul;
 * media$thumbnail s72-c dinaikkan ke s1600; label membawa "Ep N",
 * status, dan tipe (Donghua/Anime).
 *
 * Detail: SATU halaman per judul; TIDAK ADA halaman per episode.
 * Daftar episode = tombol <div class="DagPlayOpt" data-embed="..."
 * data-id="Server-1"><span>15</span></div> di halaman judul itu sendiri,
 * jadi alamat episode = alamat judul + "#ep-<nomor>".
 * Sinopsis Bahasa Indonesia diambil dari teks halaman sesudah "Sinopsis:".
 *
 * Video — alur data-embed DIPORT PENUH (ini memang jalan pintasnya:
 * cukup baca atribut dari halaman judul, tanpa fetch tambahan ke host):
 * .m3u8/.mp4 langsung (Rumble CDN dkk.) -> HLS/MP4; Dailymotion dan
 * embedz blogspot (base64 -> id Dailymotion) -> Embed; sisanya Embed.
 * Yang TIDAK diport: resolver lanjutan host embed (Dailymotion, Rumble
 * embed, drakorku, gogoanime proxy, archive.org) — tanpa cadangan:
 * yang tidak diurai API, tidak bisa diputar di aplikasi.
 *
 * Format id SAMA PERSIS dengan Kotlin: "nontonanimeid:<slug>" dengan
 * slug = alamat judul tanpa baseUrl (mis. "2026/10/spiritual-realm-walker.html").
 *
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 */

import {
  ambilTeks,
  bersihkanTeks,
  ekstrakMediaLangsung,
} from '../_bantu.js';
import { selesaikanEmbed } from '../_ekstraktor.js';

const ID = 'nontonanimeid';

function rapikanBase(baseUrl) {
  return String(baseUrl || '').replace(/\/+$/, '');
}

/** Ambil nilai atribut dari potongan tag pembuka. */
function attr(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*(?:"([^"]*)"|'([^']*)')`, 'i').exec(tag || '');
  return m ? (m[1] ?? m[2] ?? '') : '';
}

/** Slug Kotlin: alamat tanpa baseUrl, tanpa garis miring ujung. */
function slugDari(alamat, base) {
  const s = alamat.startsWith(base) ? alamat.slice(base.length) : alamat;
  return s.replace(/^\/+|\/+$/g, '');
}

// ------------------------------------------------------------------ feed

function ekstrakDariFeed(jsonTeks, base) {
  const hasil = new Map();
  let data;
  try {
    data = JSON.parse(jsonTeks);
  } catch {
    return [];
  }
  const entri = data?.feed?.entry;
  if (!Array.isArray(entri)) return [];
  for (const e of entri) {
    const judulTeks = (e?.title?.$t || '').trim();
    if (!judulTeks) continue;
    let alamat = '';
    const tautan = e?.link;
    if (Array.isArray(tautan)) {
      for (const l of tautan) {
        if (l?.rel === 'alternate' && l.href) {
          alamat = l.href;
          break;
        }
      }
    }
    if (!alamat || hasil.has(alamat)) continue;
    let poster = e?.['media$thumbnail']?.url || '';
    if (poster.includes('/s72-c/')) poster = poster.replace('/s72-c/', '/s1600/');
    const label = Array.isArray(e?.category)
      ? e.category.map((c) => c?.term || '').filter(Boolean)
      : [];
    const info = [
      label.find((t) => /^Ep /i.test(t)),
      label.find((t) => t === 'Ongoing' || t === 'Completed'),
      label.find((t) => t === 'Donghua' || t === 'Anime'),
    ]
      .filter(Boolean)
      .join(' • ') || null;
    hasil.set(alamat, {
      id: `${ID}:${slugDari(alamat, base)}`,
      judul: judulTeks,
      poster: poster || null,
      alamat,
      info,
    });
  }
  return [...hasil.values()];
}

export async function beranda(baseUrl) {
  try {
    const base = rapikanBase(baseUrl);
    const json = await ambilTeks(
      `${base}/feeds/posts/summary?alt=json&max-results=50`,
      { referer: baseUrl },
    );
    return ekstrakDariFeed(json, base);
  } catch {
    return [];
  }
}

export async function cari(baseUrl, kata) {
  try {
    const base = rapikanBase(baseUrl);
    const q = encodeURIComponent(String(kata || '').trim());
    if (!q) return [];
    const json = await ambilTeks(
      `${base}/feeds/posts/summary?q=${q}&alt=json&max-results=50`,
      { referer: baseUrl },
    );
    return ekstrakDariFeed(json, base);
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- detail

/** Sinopsis: teks sesudah "Sinopsis:" sampai blok berikutnya (maks 2000). */
function sinopsisDariTeks(teks) {
  const awal = teks.indexOf('Sinopsis:');
  if (awal < 0) return null;
  let isi = teks.slice(awal + 'Sinopsis:'.length).trim();
  const batas = ['Judul Alternatif:', 'Genre:', 'Status:', 'Total Episode:']
    .map((p) => isi.indexOf(p))
    .filter((i) => i >= 0);
  if (batas.length) isi = isi.slice(0, Math.min(...batas)).trim();
  if (isi.length > 2000) isi = isi.slice(0, 2000).trim();
  return isi || null;
}

/**
 * Tombol episode .DagPlayOpt — regex, bukan DOM.
 * Jsoup: dok.select(".DagPlayOpt[data-embed]") + span di dalamnya.
 */
function tombolEpisode(html) {
  const hasil = [];
  const pola = /<div\b([^>]*\bDagPlayOpt\b[^>]*)>([\s\S]*?)<\/div>/gi;
  for (const m of html.matchAll(pola)) {
    const embed = attr(m[1], 'data-embed').replace(/&amp;/g, '&').trim();
    if (!embed) continue;
    const span = /<span[^>]*>([^<]*)<\/span>/i.exec(m[2]);
    const teksSpan = span ? span[1].trim() : '';
    const nomor =
      /^\d+$/.test(teksSpan) ? Number(teksSpan) : Number((/\d+/.exec(m[2]) || [])[0]);
    if (!Number.isInteger(nomor)) continue;
    const server = attr(m[1], 'data-id') || 'Server';
    hasil.push({ nomor, embed, server });
  }
  return hasil;
}

function ogImage(html) {
  const m =
    /<meta[^>]*property=["']og:image["'][^>]*content=["']([^"']+)["']/i.exec(html) ||
    /<meta[^>]*content=["']([^"']+)["'][^>]*property=["']og:image["']/i.exec(html);
  return m ? m[1] : null;
}

export async function detail(baseUrl, alamatJudul) {
  try {
    const html = await ambilTeks(alamatJudul, { referer: baseUrl });
    const teks = bersihkanTeks(html);
    const sinopsis = sinopsisDariTeks(teks);
    const status = /Status:\s*(Ongoing|Completed)/i.exec(teks)?.[1] || null;
    const rating = /Rating:\s*([0-9]+(?:\.[0-9]+)?)/.exec(teks)?.[1] || null;

    const peta = new Map();
    for (const t of tombolEpisode(html)) {
      if (peta.has(t.nomor)) continue;
      peta.set(t.nomor, {
        nomor: t.nomor,
        judul: `Episode ${t.nomor}`,
        alamat: `${alamatJudul}#ep-${t.nomor}`,
      });
    }
    const episode = [...peta.values()].sort((a, b) => a.nomor - b.nomor);
    const judul = /<title[^>]*>([^<]*)<\/title>/i.exec(html)?.[1]?.trim() || null;
    const info = [
      status,
      rating ? `Rating ${rating}` : null,
      episode.length ? `Ep ${episode[episode.length - 1].nomor}` : null,
    ]
      .filter(Boolean)
      .join(' • ') || null;
    return {
      judul,
      poster: ogImage(html),
      sinopsis,
      info,
      episode,
    };
  } catch {
    return null;
  }
}

// ------------------------------------------------------------------ video

function serverNamaHost(url, server) {
  if (/rumble\.cloud/i.test(url) || /1a-1791\.com/i.test(url)) return 'Rumble';
  if (/animeverse\.id/i.test(url)) return 'AnimeVerse';
  return server;
}

/** Dekode data= base64 pada embedz blogspot -> id video Dailymotion. */
function idDariEmbedz(url) {
  try {
    const terkode = /[?&]data=([^&]+)/.exec(url)?.[1];
    if (!terkode) return null;
    const json = atob(decodeURIComponent(terkode));
    return JSON.parse(json)?.video || null;
  } catch {
    return null;
  }
}

function uraikanEmbed(mentah, server) {
  const url = mentah.trim();
  if (url.includes('.m3u8')) {
    return [{ label: 'HLS', server: serverNamaHost(url, server), url }];
  }
  if (url.includes('.mp4')) {
    return [{ label: 'MP4', server: serverNamaHost(url, server), url }];
  }
  if (/dailymotion\.com/i.test(url)) {
    return [{ label: 'Embed', server: 'Dailymotion', url }];
  }
  if (/embedz\.html/i.test(url)) {
    const idVideo = idDariEmbedz(url);
    if (idVideo) {
      return [
        {
          label: 'Embed',
          server: 'Dailymotion',
          url: `https://geo.dailymotion.com/player/x1h6z6.html?video=${idVideo}`,
        },
      ];
    }
  }
  return [{ label: 'Embed', server, url }];
}

export async function video(baseUrl, alamatEpisode) {
  try {
    const nomor =
      Number(/#ep-(\d+)/.exec(alamatEpisode)?.[1]) || null;
    if (nomor === null) return [];
    const dasar = alamatEpisode.split('#ep-')[0];
    const html = await ambilTeks(dasar, { referer: baseUrl });

    const terkumpul = new Map();
    const tambah = (v) => {
      if (v.url && !terkumpul.has(v.url)) terkumpul.set(v.url, v);
    };
    for (const t of tombolEpisode(html)) {
      if (t.nomor !== nomor) continue;
      const server = t.server.replace(/^Server-/, '').trim();
      for (const v of uraikanEmbed(t.embed, `Server ${server}`)) tambah(v);
    }
    // Cadangan: alamat media langsung yang tertulis di halaman.
    if (terkumpul.size === 0) {
      for (const url of ekstrakMediaLangsung(html)) {
        tambah({
          label: url.includes('.m3u8') ? 'HLS' : 'MP4',
          server: serverNamaHost(url, 'NontonAnimeID'),
          url,
        });
      }
    }
    // Uraikan embed Dailymotion paralel menjadi m3u8 langsung.
    const mentah = [...terkumpul.values()];
    terkumpul.clear();
    const hasilUrai = await Promise.all(mentah.map(async (v) => {
      if (v.label === 'Embed' && /dailymotion\.com/i.test(v.url)) {
        return { asli: v, langsung: await selesaikanEmbed(v.url, alamatEpisode) };
      }
      return { asli: v, langsung: null };
    }));
    for (const r of hasilUrai) {
      if (r.langsung && r.langsung.length) for (const v of r.langsung) tambah(v);
      else tambah(r.asli);
    }
    // Aliran langsung dulu, embed terakhir.
    return [...terkumpul.values()].sort((a, b) => {
      const skor = (v) => (v.label === 'HLS' || v.label === 'MP4' ? 0 : 1);
      return skor(a) - skor(b);
    });
  } catch {
    return [];
  }
}
