'use strict';

/**
 * Sumber Kopidong — port JS (zero-dep, Cloudflare Workers) dari KopidongSrc.kt.
 *
 * Situs WordPress (tema Themesia): judul di /anime/<slug>/, episode di
 * /<slug>-episode-<n>-subtitle-indonesia/, daftar lengkap di /anime/
 * (40 kartu per halaman, paginasi ?page=N — beranda di sini hanya
 * halaman pertama, sama seperti Kotlin), cari standar /?s=<kata>.
 * Jumlah judul terverifikasi Kotlin 2026-12-02: 639.
 *
 * Detail: poster .thumb img (cadangan img.ts-post-image); sinopsis .desc
 * DIBUANG bila hanya teks baku "Tonton streaming ..." (berlaku di semua
 * judul yang dicek) lalu cadangan meta description; status dari .spe;
 * episode .eplister ul li a (nomor .epl-num, judul .epl-title).
 *
 * Video — HANYA jalan pintas best-effort (sesuai tugas):
 * .m3u8/.mp4 yang tertulis langsung di halaman episode + src iframe
 * dari <select class="mirror"> (nilai option = iframe HTML di-Base64,
 * lewati opsi "Pilih Server Video") + iframe #pembed / .player-embed.
 * Tiap embed dikembalikan apa adanya sebagai "Embed".
 * Yang TIDAK diport: alur penuh Mp4Upload (fetch embed -> MP4 langsung)
 * dan Ok.ru (fetch embed -> flashvars -> HLS okcdn.ru), serta pola umum
 * videoplayer.vip / DoodStream / LuluStream. Tanpa cadangan: yang tidak
 * diekstrak API, tidak bisa diputar di aplikasi.
 *
 * Format id SAMA PERSIS dengan Kotlin: "kopidong:<jalur>" dengan jalur =
 * alamat tanpa baseUrl — MISAL "kopidong:anime/renegade-immortal"
 * (awalan "anime/" ikut, karena Kotlin memakai href.removePrefix(baseUrl)).
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 *
 * BATAS REGEX (tidak bisa dicerminkan dari Jsoup):
 * - a.closest(".bsx") tidak bisa dicari ke atas dengan regex, jadi info
 *   kartu (.status + .epx) hanya dibaca bila span itu ada DI DALAM
 *   tautan; bila tema menaruhnya di luar tautan, info jadi null.
 */

import {
  ambilTeks,
  bersihkanTeks,
  ekstrakMediaLangsung,
  jadikanAbsolut,
  kualitasDari,
} from '../_bantu.js';
import { selesaikanEmbed } from '../_ekstraktor.js';

const ID = 'kopidong';

function rapikanBase(baseUrl) {
  return String(baseUrl || '').replace(/\/+$/, '');
}

/** Ambil nilai atribut dari potongan tag pembuka. */
function attr(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*(?:"([^"]*)"|'([^']*)')`, 'i').exec(tag || '');
  return m ? (m[1] ?? m[2] ?? '') : '';
}

/** Semua tautan <a ...>...</a> di HTML: {attrs, dalam}. */
function* semuaTautan(html) {
  const pola = /<a\b([^>]*)>([\s\S]*?)<\/a\s*>/gi;
  for (const m of html.matchAll(pola)) {
    yield { attrs: m[1], dalam: m[2] };
  }
}

/** Poster dari <img> di dalam kartu, lalu gambar latar CSS. */
function posterDari(dalam, base) {
  const img = /<img\b([^>]*)>/i.exec(dalam);
  if (img) {
    const src = attr(img[1], 'src') || attr(img[1], 'data-src');
    if (src) return jadikanAbsolut(src, base);
  }
  const latar = /background-image[^;]*url\(\s*['"]?([^'")\s]+)['"]?\s*\)/i.exec(dalam);
  if (latar && !latar[1].startsWith('data:')) {
    return jadikanAbsolut(latar[1], base);
  }
  return null;
}

/** Teks span dengan kelas tertentu di dalam potongan HTML. */
function teksKelas(html, kelas) {
  const m = new RegExp(
    `<[^>]*class=["'][^"']*${kelas}[^"']*["'][^>]*>([^<]*)<`,
    'i',
  ).exec(html);
  return m ? bersihkanTeks(m[1]) : '';
}

function ekstrakKartu(html, base) {
  const hasil = new Map();
  for (const a of semuaTautan(html)) {
    const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
    if (!href || !href.startsWith(`${base}/anime/`)) continue;
    if (href.includes('/episode/')) continue;
    if (href.includes('?')) continue;
    if (href.endsWith('/feed/')) continue;
    if (href.replace(/\/$/, '') === `${base}/anime`) continue;
    if (hasil.has(href)) continue;

    const img = /<img\b([^>]*)>/i.exec(a.dalam);
    let judulTeks = attr(a.attrs, 'title');
    if (!judulTeks) judulTeks = /<h2[^>]*>([\s\S]*?)<\/h2>/i.exec(a.dalam)?.[1] || '';
    if (!judulTeks && img) judulTeks = attr(img[1], 'alt');
    if (!judulTeks) judulTeks = teksKelas(a.dalam, 'tt');
    if (!judulTeks) judulTeks = bersihkanTeks(a.dalam);
    judulTeks = bersihkanTeks(judulTeks);
    if (!judulTeks) continue;

    const status = teksKelas(a.dalam, 'status');
    const ep = teksKelas(a.dalam, 'epx');
    const info = [status, ep].filter(Boolean).join(' · ') || null;
    const jalur = href.slice(base.length).replace(/^\/+|\/+$/g, '');

    hasil.set(href, {
      id: `${ID}:${jalur}`,
      judul: judulTeks,
      poster: posterDari(a.dalam, base),
      alamat: href,
      info,
    });
  }
  return [...hasil.values()];
}

export async function beranda(baseUrl) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(`${base}/anime/`, { referer: baseUrl });
    return ekstrakKartu(html, base);
  } catch {
    return [];
  }
}

export async function cari(baseUrl, kata) {
  try {
    const base = rapikanBase(baseUrl);
    const q = encodeURIComponent(String(kata || '').trim());
    if (!q) return [];
    const html = await ambilTeks(`${base}/?s=${q}`, { referer: baseUrl });
    return ekstrakKartu(html, base);
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- detail

function ogImage(html) {
  const m =
    /<meta[^>]*property=["']og:image["'][^>]*content=["']([^"']+)["']/i.exec(html) ||
    /<meta[^>]*content=["']([^"']+)["'][^>]*property=["']og:image["']/i.exec(html);
  return m ? m[1] : null;
}

function metaDescription(html) {
  const m =
    /<meta[^>]*name=["']description["'][^>]*content=["']([^"']+)["']/i.exec(html) ||
    /<meta[^>]*content=["']([^"']+)["'][^>]*name=["']description["']/i.exec(html);
  return m ? bersihkanTeks(m[1]) : null;
}

export async function detail(baseUrl, alamatJudul) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(alamatJudul, { referer: baseUrl });
    const judul =
      /<meta[^>]*property=["']og:title["'][^>]*content=["']([^"']+)["']/i.exec(html)?.[1] ||
      /<title[^>]*>([^<]*)<\/title>/i.exec(html)?.[1]?.trim() ||
      null;

    // Poster: gambar utama .thumb, cadangan img.ts-post-image.
    let poster = null;
    const thumb = /<[^>]*class=["'][^"']*\bthumb\b[^"']*["'][^>]*>([\s\S]*?)<\/div>/i.exec(html);
    if (thumb) {
      const img = /<img\b([^>]*)>/i.exec(thumb[1]);
      if (img) poster = jadikanAbsolut(attr(img[1], 'src'), base);
    }
    if (!poster) {
      const img = /<img\b([^>]*\bts-post-image\b[^>]*)>/i.exec(html);
      if (img) poster = jadikanAbsolut(attr(img[1], 'src'), base);
    }
    if (!poster) poster = ogImage(html);

    // Sinopsis: .desc dibuang bila hanya teks baku situs.
    let sinopsis = null;
    const desc = /<[^>]*class=["'][^"']*\bdesc\b[^"']*["'][^>]*>([\s\S]*?)<\/div>/i.exec(html);
    if (desc) sinopsis = bersihkanTeks(desc[1]) || null;
    if (sinopsis && sinopsis.startsWith('Tonton streaming')) sinopsis = null;
    if (!sinopsis) sinopsis = metaDescription(html);

    const status =
      /Status:\s*(Ongoing|Completed)/i.exec(bersihkanTeks(html))?.[1] || null;

    // Episode: .eplister bila ketemu, kalau tidak seluruh dokumen
    // disaring alamat -episode- (tautan sidebar ikut terbuang oleh dedup).
    const i = html.search(/class=["'][^"']*\beplister\b[^"']*["']/i);
    const wilayah = i >= 0 ? html.slice(i) : html;
    const peta = new Map();
    for (const a of semuaTautan(wilayah)) {
      const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
      if (!href || peta.has(href)) continue;
      if (i < 0 && !/-episode-/i.test(href)) continue;
      const nomor =
        Number(teksKelas(a.dalam, 'epl-num')) ||
        Number(/episode[-_ ]?(\d+)/i.exec(href)?.[1]) ||
        Number((/\d+/.exec(bersihkanTeks(a.dalam)) || [])[0]) ||
        null;
      const judulEp = teksKelas(a.dalam, 'epl-title');
      let teks;
      if (judulEp && nomor !== null) teks = `Episode ${nomor}: ${judulEp}`;
      else if (judulEp) teks = judulEp;
      else if (nomor !== null) teks = `Episode ${nomor}`;
      else teks = bersihkanTeks(a.dalam);
      if (!teks) continue;
      peta.set(href, { nomor, judul: teks, alamat: href });
    }
    const episode = [...peta.values()].sort((a, b) => {
      if (a.nomor === null && b.nomor === null) return 0;
      if (a.nomor === null) return 1;
      if (b.nomor === null) return -1;
      return a.nomor - b.nomor;
    });
    return {
      judul,
      poster,
      sinopsis: sinopsis || null,
      info: status,
      episode,
    };
  } catch {
    return null;
  }
}

// ------------------------------------------------------------------ video

/** Pasangan (label opsi -> src iframe) dari select.mirror (Base64). */
function kumpulkanEmbed(html, base) {
  const hasil = new Map();
  const pilih = /<select\b[^>]*class=["'][^"']*mirror[^"']*["'][^>]*>([\s\S]*?)<\/select>/i.exec(html);
  if (pilih) {
    const polaOpsi = /<option\b[^>]*value=["']([^"']+)["'][^>]*>([\s\S]*?)<\/option>/gi;
    for (const o of pilih[1].matchAll(polaOpsi)) {
      const label = bersihkanTeks(o[2]);
      if (!label || /^Pilih Server Video$/i.test(label)) continue;
      let src = null;
      try {
        const bingkai = atob(o[1].trim());
        src = /src\s*=\s*["']([^"']+)["']/i.exec(bingkai)?.[1] || null;
      } catch {
        src = null;
      }
      if (!src) continue;
      if (src.startsWith('//')) src = `https:${src}`;
      else if (src.startsWith('/')) src = base + src;
      else if (!src.startsWith('http')) continue;
      if (!hasil.has(src)) hasil.set(src, label);
    }
  }
  // Cadangan Kotlin: iframe pemutar yang tampil langsung di halaman.
  const polaBingkai = /<iframe\b([^>]*)>/gi;
  for (const f of html.matchAll(polaBingkai)) {
    const src = jadikanAbsolut(attr(f[1], 'src'), base);
    if (!src) continue;
    // Hanya iframe di dekat penanda pemutar, bukan semua iframe halaman.
    if (!hasil.has(src) && /pembed|player-embed/i.test(html.slice(Math.max(0, f.index - 300), f.index))) {
      hasil.set(src, 'All In One');
    }
  }
  return [...hasil.entries()].map(([src, label]) => ({ server: label, src }));
}

export async function video(baseUrl, alamatEpisode) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(alamatEpisode, { referer: baseUrl });
    const terkumpul = new Map();
    const tambah = (v) => {
      if (v.url && !terkumpul.has(v.url)) terkumpul.set(v.url, v);
    };
    // Jalan pintas: media langsung yang tertulis di halaman episode.
    for (const url of ekstrakMediaLangsung(html)) {
      tambah({
        label: url.includes('.m3u8') ? 'HLS' : 'MP4',
        server: 'Kopidong',
        url,
      });
    }
    // Embed dari pemilih server — diuraikan paralel menjadi alamat
    // langsung; yang tidak terurai disimpan mentah sebagai jalan terakhir.
    const daftarEmbed = kumpulkanEmbed(html, base);
    const hasilUrai = await Promise.all(
      daftarEmbed.map(async (e) => ({ ...e, langsung: await selesaikanEmbed(e.src, alamatEpisode) })),
    );
    for (const e of hasilUrai) for (const v of e.langsung) tambah(v);
    for (const e of hasilUrai) {
      if (e.langsung.length === 0) tambah({ label: 'Embed', server: e.server, url: e.src });
    }
    // Langsung dulu (urut kualitas), embed mentah terakhir.
    const skor = (v) => (v.label === 'Embed' ? 1 : 0);
    return [...terkumpul.values()].sort(
      (a, b) => skor(a) - skor(b) || kualitasDari(b.url) - kualitasDari(a.url),
    );
  } catch {
    return [];
  }
}
