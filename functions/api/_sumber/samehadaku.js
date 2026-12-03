'use strict';

/**
 * Sumber Samehadaku — port JS (zero-dep, Cloudflare Workers) dari SamehadakuSrc.kt.
 *
 * Tema WordPress "animestream". Daftar lengkap: $baseUrl/anime/
 * (30 kartu/halaman, ±990 judul). Cari: $baseUrl/?s=<kata>.
 * Detail: /anime/<slug>/ — sinopsis .bixbox.synp .entry-content,
 * skor .numscore, status di .spe, episode di .eplister.
 * Format id judul: "samehadaku:<slug>" — SAMA PERSIS dengan kelas Kotlin,
 * supaya penggabungan judul aplikasi jalan.
 *
 * Yang TIDAK bisa dicerminkan dengan regex (dicatat di tempatnya):
 * - Selektor Jsoup berdasar leluhur (article.bs .bsx, .bixbox.synp
 *   .entry-content, .eplister a): regex tidak melihat pohon DOM. Kartu
 *   dideteksi dari blok <article> (tautan /anime/ pertama di dalamnya);
 *   sinopsis diambil dari blok .entry-content pertama di halaman.
 * - Poster background-image (style) hanya dibaca bila <img> tidak ada.
 *
 * BATASAN (dari Kotlin, terverifikasi): halaman detail hanya memuat
 * 25 episode TERBARU (.eplister, tanpa paginasi). Seri panjang hanya
 * menampilkan 25 terakhir lewat jalur ini.
 *
 * VIDEO — best-effort saja (sesuai tugas): iframe #pembed + pemilih
 * server select.mirror (option base64 berisi <iframe>) + tombol
 * button.aspd-server + media langsung. Yang dikembalikan adalah alamat
 * EMBED pihak ketiga (upbolt.to, turbovidhls.com, ...), BUKAN berkas
 * MP4/M3U8 langsung — ExoPlayer tidak bisa memutarnya begitu saja;
 * isi embed BELUM bisa dibedah dari VM (upbolt 403 Cloudflare,
 * turbovidhls tidak terjangkau). Tanpa cadangan: embed yang tidak
 * terurai API, tidak bisa diputar di aplikasi.
 *
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 */

import {
  ambilTeks,
  jadikanAbsolut,
  kualitasDari,
  bersihkanTeks,
  ekstrakMediaLangsung,
} from '../_bantu.js';
import { selesaikanEmbed } from '../_ekstraktor.js';

// ------------------------------------------------------------------ bantu

/** Nilai atribut dari potongan tag pembuka, '' bila tidak ada. */
function atribut(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*["']([^"']*)["']`, 'i').exec(tag || '');
  return m ? m[1] : '';
}

/** Semua tautan <a>...</a> di HTML. */
function semuaTautan(html) {
  const hasil = [];
  for (const m of String(html).matchAll(/<a\b([^>]*)>([\s\S]*?)<\/a>/gi)) {
    const href = atribut(m[1], 'href');
    if (!href) continue;
    hasil.push({ href, atribut: m[1], isi: m[2] });
  }
  return hasil;
}

/** Poster dari <img> (src lalu data-src) atau background-image di style. */
function posterDari(isi, dasar) {
  const img = /<img\b[^>]*>/i.exec(isi || '');
  if (img) {
    const src = atribut(img[0], 'src') || atribut(img[0], 'data-src');
    if (src) return jadikanAbsolut(src, dasar);
  }
  const gaya = /url\(\s*['"]?([^'")\s]+)['"]?\s*\)/i.exec(isi || '');
  if (gaya && !gaya[1].startsWith('data:')) return jadikanAbsolut(gaya[1], dasar);
  return null;
}

/** Teks di dalam tag pertama yang cocok pola, dibersihkan. */
function teksTag(isi, pola) {
  const m = pola.exec(isi || '');
  return m ? bersihkanTeks(m[1]) : '';
}

/** Slug dari alamat /anime/<slug>/ (atau potongan terakhir jalur). */
function slugDariAlamat(alamat) {
  const bersih = String(alamat).split('?')[0].replace(/\/+$/, '');
  return bersih.slice(bersih.lastIndexOf('/') + 1);
}

/** Isi meta (og:image) dari HTML. */
function isiMeta(html, kunci) {
  const m = new RegExp(
    `<meta\\b[^>]*\\bproperty\\s*=\\s*["']${kunci}["'][^>]*>`,
    'i',
  ).exec(html);
  if (!m) return null;
  return atribut(m[0], 'content') || null;
}

// ------------------------------------------------------- kartu (beranda/cari)

/** Kartu tema animestream: article.bs .bsx (Kotlin: a.tip + img + .epx + .typez). */
function ekstrakKartu(html, baseUrl) {
  const hasil = new Map();
  for (const art of String(html).matchAll(/<article\b[^>]*>([\s\S]*?)<\/article>/gi)) {
    const isi = art[1];
    const a = semuaTautan(isi).find((t) => t.href.includes('/anime/'));
    if (!a) continue;
    const href = jadikanAbsolut(a.href, baseUrl);
    if (!href || hasil.has(href)) continue;
    let judul = bersihkanTeks(atribut(a.atribut, 'title'));
    if (!judul) judul = teksTag(isi, /<h2\b[^>]*>([\s\S]*?)<\/h2>/i);
    if (!judul) judul = bersihkanTeks(a.isi);
    if (!judul) continue;
    const status = teksTag(isi, /class=["'][^"']*\bepx\b[^"']*["'][^>]*>([^<]*)/i);
    const tipe = teksTag(isi, /class=["'][^"']*\btypez\b[^"']*["'][^>]*>([^<]*)/i);
    const info = [tipe, status].filter(Boolean).join(' · ') || null;
    hasil.set(href, {
      id: `samehadaku:${slugDariAlamat(href)}`,
      judul: judul.trim(),
      poster: posterDari(isi, href),
      alamat: href,
      info,
    });
  }
  // Cadangan: semua tautan /anime/ di luar kartu (tema berubah).
  if (hasil.size === 0) {
    for (const a of semuaTautan(html)) {
      const href = jadikanAbsolut(a.href, baseUrl);
      if (!href || !href.includes('/anime/') || hasil.has(href)) continue;
      const judul = bersihkanTeks(atribut(a.atribut, 'title')) || bersihkanTeks(a.isi);
      if (!judul) continue;
      hasil.set(href, {
        id: `samehadaku:${slugDariAlamat(href)}`,
        judul: judul.trim(),
        poster: posterDari(a.isi, href),
        alamat: href,
        info: null,
      });
    }
  }
  return [...hasil.values()];
}

export async function beranda(baseUrl) {
  try {
    const html = await ambilTeks(`${baseUrl}/anime/?status=&type=&order=update`);
    return ekstrakKartu(html, baseUrl);
  } catch {
    return [];
  }
}

export async function cari(baseUrl, kata) {
  try {
    const q = encodeURIComponent(kata);
    const html = await ambilTeks(`${baseUrl}/?s=${q}`, { referer: baseUrl });
    return ekstrakKartu(html, baseUrl);
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- detail

export async function detail(baseUrl, alamatJudul) {
  let html;
  try {
    html = await ambilTeks(alamatJudul, { referer: baseUrl });
  } catch {
    return null;
  }
  try {
    const judul = isiMeta(html, 'og:title')
      || teksTag(html, /<h1\b[^>]*>([\s\S]*?)<\/h1>/i)
      || '';

    const poster = isiMeta(html, 'og:image') || null;

    // Sinopsis: .bixbox.synp .entry-content > p. Regex tidak bisa memastikan
    // leluhur .synp, jadi dipakai blok .entry-content pertama di halaman
    // (di tema ini itulah sinopsis). Meta description situs ini hanya teks
    // SEO generik, jadi TIDAK dipakai — sama seperti Kotlin.
    let sinopsis = null;
    const isiKonten = /<div\b[^>]*class=["'][^"']*entry-content[^"']*["'][^>]*>([\s\S]*?)<\/div>/i.exec(html);
    if (isiKonten) {
      const para = [...isiKonten[1].matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/gi)]
        .map((m) => bersihkanTeks(m[1]))
        .filter((t) => t);
      if (para.length > 0) sinopsis = para.join('\n\n');
    }
    if (!sinopsis) {
      const panjang = [...String(html).matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/gi)]
        .map((m) => bersihkanTeks(m[1]))
        .filter((t) => t.length > 60)
        .sort((a, b) => b.length - a.length);
      if (panjang.length > 0) sinopsis = panjang[0];
    }

    // Info: status di .spe span ("Status: ...") + skor .numscore.
    let status = '';
    for (const m of String(html).matchAll(/<span[^>]*>([^<]*)<\/span>/gi)) {
      if (/Status:/i.test(m[1])) {
        status = m[1].split(/Status:/i)[1].trim();
        break;
      }
    }
    const skor = teksTag(html, /class=["'][^"']*numscore[^"']*["'][^>]*>([^<]*)/i);
    const info = [status, skor].filter(Boolean).join(' · ') || null;

    // Episode: .eplister + .inepcx (25 TERBARU saja — lihat catatan kelas).
    // Regex: semua tautan "-episode-" di halaman, dedupe berdasarkan alamat.
    const petaEp = new Map();
    for (const a of semuaTautan(html)) {
      if (!a.href.includes('-episode-')) continue;
      const href = jadikanAbsolut(a.href, alamatJudul);
      if (!href || petaEp.has(href)) continue;
      const nomor = Number((/-episode-(\d+)/.exec(href) || [])[1]
        || teksTag(a.isi, /class=["'][^"']*epl-num[^"']*["'][^>]*>([^<]*)/i)
        || (/\d+/.exec(bersihkanTeks(a.isi)) || [])[0]
        || NaN) || null;
      const teks = teksTag(a.isi, /class=["'][^"']*epl-title[^"']*["'][^>]*>([^<]*)/i)
        || bersihkanTeks(a.isi);
      petaEp.set(href, {
        nomor,
        judul: teks || `Episode ${nomor ?? '?'}`,
        alamat: href,
      });
    }
    const episode = [...petaEp.values()].sort((a, b) => {
      if ((a.nomor === null) !== (b.nomor === null)) return a.nomor === null ? 1 : -1;
      return (a.nomor ?? Infinity) - (b.nomor ?? Infinity);
    });

    if (!judul && !sinopsis && episode.length === 0) return null;
    return { judul, poster, sinopsis: sinopsis || null, info, episode };
  } catch {
    return null;
  }
}

// ------------------------------------------------------------------ video

/** Dekode nilai base64 berisi HTML <iframe src="...">, ambil src-nya. */
function srcDariIframeBerkode(nilai) {
  try {
    const bersih = String(nilai || '').trim();
    if (!bersih || /\s/.test(bersih) || bersih.includes('<')) return null;
    const terdekode = atob(bersih);
    return srcDariTeks(terdekode);
  } catch {
    return null;
  }
}

/** Ambil src dari potongan HTML iframe, atau kembalikan teks bila itu URL. */
function srcDariTeks(teks) {
  const m = /<iframe[^>]*\ssrc=["']([^"']+)["']/i.exec(teks || '');
  if (m) return m[1];
  const t = String(teks || '').trim();
  if (t.startsWith('http')) return t.split('"')[0].split("'")[0];
  return null;
}

export async function video(baseUrl, alamatEpisode) {
  let html;
  try {
    html = await ambilTeks(alamatEpisode, { referer: baseUrl });
  } catch {
    return [];
  }
  const terkumpul = new Map();
  const daftarEmbed = [];
  const tambahEmbed = (url, label) => {
    if (!url || daftarEmbed.some((e) => e.url === url)) return;
    let host = 'Embed';
    try {
      host = new URL(url).hostname.replace(/^www\./, '') || 'Embed';
    } catch {
      host = 'Embed';
    }
    daftarEmbed.push({ url, label, server: host });
  };
  const tambahLangsung = (url) => {
    if (!url || terkumpul.has(url)) return;
    const q = kualitasDari(url);
    terkumpul.set(url, {
      label: q > 0 ? `${q}p` : 'Langsung',
      server: 'Langsung',
      url,
      header: { Referer: alamatEpisode },
    });
  };
  try {
    // 1) Iframe bawaan pemutar #pembed.
    const pembed = /<div\b[^>]*id=["']pembed["'][\s\S]*?<iframe\b[^>]*>/i.exec(html);
    if (pembed) {
      const src = jadikanAbsolut(atribut(pembed[0], 'src'), alamatEpisode);
      if (src) tambahEmbed(src, 'Server 1');
    }

    // 2) Pemilih server: tiap option membawa HTML iframe base64.
    let nomorServer = 2;
    const pilih = /<select\b[^>]*class=["'][^"']*mirror[^"']*["'][^>]*>([\s\S]*?)<\/select>/i.exec(html);
    if (pilih) {
      for (const opt of pilih[1].matchAll(/<option\b([^>]*)>([^<]*)/gi)) {
        const nilai = atribut(opt[1], 'value');
        if (!nilai) continue;
        const src = srcDariIframeBerkode(nilai) || srcDariTeks(nilai);
        if (src) {
          const labelTeks = bersihkanTeks(opt[2]);
          tambahEmbed(
            jadikanAbsolut(src, alamatEpisode) || src,
            labelTeks && !/select video server/i.test(labelTeks)
              ? labelTeks
              : `Server ${nomorServer}`,
          );
          nomorServer++;
        }
      }
    }

    // 3) Tombol server tema baru (data-url langsung / data-embed base64).
    for (const m of String(html).matchAll(/<button\b[^>]*class=["'][^"']*aspd-server[^"']*["'][^>]*>([\s\S]*?)<\/button>/gi)) {
      const tag = m[0];
      const urlLangsung = atribut(tag, 'data-url');
      const src = urlLangsung
        ? (jadikanAbsolut(urlLangsung, alamatEpisode) || urlLangsung)
        : srcDariIframeBerkode(atribut(tag, 'data-embed'));
      if (src) {
        const labelTeks = bersihkanTeks(m[1]);
        tambahEmbed(src, labelTeks || `Server ${nomorServer}`);
        nomorServer++;
      }
    }

    // 4) Jalan pintas: MP4/M3U8 langsung di halaman.
    for (const url of ekstrakMediaLangsung(html)) tambahLangsung(url);
  } catch {
    // Jatuh ke daftar yang terkumpul (bisa kosong).
  }
  // Uraikan embed paralel -> alamat langsung dulu, embed mentah terakhir.
  const hasilUrai = await Promise.all(
    daftarEmbed.map(async (e) => ({ ...e, langsung: await selesaikanEmbed(e.url, alamatEpisode) })),
  );
  const tambah = (v) => {
    if (v.url && !terkumpul.has(v.url)) terkumpul.set(v.url, v);
  };
  for (const e of hasilUrai) for (const v of e.langsung) tambah(v);
  for (const e of hasilUrai) {
    if (e.langsung.length === 0) {
      tambah({ label: e.label, server: e.server, url: e.url, header: { Referer: alamatEpisode } });
    }
  }
  return [...terkumpul.values()];
}
