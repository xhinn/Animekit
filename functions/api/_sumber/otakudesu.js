'use strict';

/**
 * Sumber Otakudesu — port JS (zero-dep, Cloudflare Workers) dari OtakudesuSrc.kt.
 *
 * Situs WordPress. Detail: /anime/<slug>-sub-indo/ ; episode:
 * /episode/<slug>-episode-<n>-sub-indo/ ; cari: /?s=<kata>&post_type=anime.
 * Format id judul: "otakudesu:<slug>" — SAMA PERSIS dengan kelas Kotlin,
 * supaya penggabungan judul aplikasi jalan.
 *
 * Yang TIDAK bisa dicerminkan dengan regex (dicatat di tempatnya):
 * - Selektor Jsoup berdasar leluhur (div.detpost div.thumb > a, #venkonten
 *   ... div:nth-child(8) > ul > li): regex tidak melihat pohon DOM, jadi
 *   kartu dideteksi dari isi tautannya (img + h2) dan episode dari semua
 *   tautan "-episode-" di halaman. Risiko: tautan episode di luar daftar
 *   utama ikut terambil — didedupe berdasarkan alamat, dan tautan
 *   Batch/Lengkap tetap dibuang seperti di Kotlin.
 * - Info "Episode N" kartu diambil dari teks sesudah tautan (jendela
 *   ~600 karakter), bukan dari teks induknya (a.parent().text()).
 *
 * VIDEO — best-effort saja (sesuai tugas): jalan pintas media langsung +
 * iframe embed. ALUR AJAX WORDPRESS TIDAK DIPORT: cermin streaming
 * (div.mirrorstream a[data-content] base64) + POST /wp-admin/admin-ajax.php
 * (minta nonce, selesaikan cermin) dari Kotlin TIDAK ada di sini — alur
 * itu belum terverifikasi hidup di otakudesu.blog (Cloudflare 403 dari VM)
 * dan butuh POST form + decode base64 bertingkat. Tanpa cadangan:
 * yang tidak diekstrak API, tidak bisa diputar di aplikasi.
 *
 * PERINGATAN CLOUDFLARE (dari Kotlin): dari VM, curl langsung membalas
 * HTTP 403; dari IP residensial kemungkinan lolos tapi BELUM TERBUKTI.
 * Bila 403 juga di HP, kenop yang bisa dicoba adalah cookie "sg=1".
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

// ------------------------------------------------------------------ bantu

/** Nilai atribut dari potongan tag pembuka, '' bila tidak ada. */
function atribut(tag, nama) {
  const m = new RegExp(`${nama}\\s*=\\s*["']([^"']*)["']`, 'i').exec(tag || '');
  return m ? m[1] : '';
}

/** Semua tautan <a>...</a> di HTML beserta isi dan teks sesudahnya. */
function semuaTautan(html) {
  const hasil = [];
  for (const m of String(html).matchAll(/<a\b([^>]*)>([\s\S]*?)<\/a>/gi)) {
    const href = atribut(m[1], 'href');
    if (!href) continue;
    hasil.push({
      href,
      atribut: m[1],
      isi: m[2],
      sesudah: String(html).slice(m.index + m[0].length, m.index + m[0].length + 600),
    });
  }
  return hasil;
}

/** Poster dari <img> di dalam potongan HTML (src lalu data-src). */
function posterDari(isi, dasar) {
  const img = /<img\b[^>]*>/i.exec(isi || '');
  if (!img) return null;
  const src = atribut(img[0], 'src') || atribut(img[0], 'data-src');
  return src ? jadikanAbsolut(src, dasar) : null;
}

/** Teks di dalam tag pertama yang cocok pola, dibersihkan. */
function teksTag(isi, pola) {
  const m = pola.exec(isi || '');
  return m ? bersihkanTeks(m[1]) : '';
}

/** id judul "otakudesu:<slug>" dari alamat absolut (Kotlin: hapus prefix baseUrl). */
function idDariAlamat(alamat, baseUrl) {
  const dasar = String(baseUrl).replace(/\/+$/, '');
  let s = String(alamat);
  if (s.startsWith(dasar)) s = s.slice(dasar.length);
  s = s.replace(/^\/+|\/+$/g, '');
  return `otakudesu:${s}`;
}

/** Isi meta (og:image, description, og:title) dari HTML. */
function isiMeta(html, kunci, namaAtribut = 'property') {
  const m = new RegExp(
    `<meta\\b[^>]*\\b${namaAtribut}\\s*=\\s*["']${kunci}["'][^>]*>`,
    'i',
  ).exec(html);
  if (!m) return null;
  return atribut(m[0], 'content') || null;
}

// ----------------------------------------------------------------- beranda

/** Kartu gaya detpost (Kotlin: div.detpost div.thumb > a berisi img + h2). */
function ekstrakKartuDetpost(html, baseUrl) {
  const hasil = new Map();
  for (const a of semuaTautan(html)) {
    const href = jadikanAbsolut(a.href, baseUrl);
    if (!href || !href.includes('/anime/') || hasil.has(href)) continue;
    // Pendekatan regex: kartu detpost dikenali dari img + h2 di dalam tautan.
    if (!/<img\b/i.test(a.isi) || !/<h2\b/i.test(a.isi)) continue;
    let judul = teksTag(a.isi, /<h2\b[^>]*>([\s\S]*?)<\/h2>/i);
    if (!judul) judul = bersihkanTeks(atribut(a.atribut, 'title'));
    if (!judul) judul = bersihkanTeks(a.isi);
    if (!judul) continue;
    const info = (/Episode\s*\d+/i.exec(a.sesudah) || [])[0] || null;
    hasil.set(href, {
      id: idDariAlamat(href, baseUrl),
      judul: judul.replace(/ Subtitle Indonesia$/, '').trim(),
      poster: posterDari(a.isi, href),
      alamat: href,
      info,
    });
  }
  return [...hasil.values()];
}

/** Cadangan longgar: semua tautan /anime/ di halaman. */
function ekstrakKartuLonggar(html, baseUrl) {
  const hasil = new Map();
  for (const a of semuaTautan(html)) {
    const href = jadikanAbsolut(a.href, baseUrl);
    if (!href || !href.includes('/anime/') || href.includes('/episode/')) continue;
    if (hasil.has(href)) continue;
    const judul = bersihkanTeks(a.isi);
    if (!judul) continue;
    hasil.set(href, {
      id: idDariAlamat(href, baseUrl),
      judul: judul.replace(/ Subtitle Indonesia$/, '').trim(),
      poster: posterDari(a.isi, href),
      alamat: href,
      info: null,
    });
  }
  return [...hasil.values()];
}

export async function beranda(baseUrl) {
  try {
    const html = await ambilTeks(`${baseUrl}/ongoing-anime/`, { referer: baseUrl });
    const hasil = ekstrakKartuDetpost(html, baseUrl);
    if (hasil.length > 0) return hasil;
    const depan = await ambilTeks(baseUrl);
    const dariDepan = ekstrakKartuDetpost(depan, baseUrl);
    if (dariDepan.length > 0) return dariDepan;
    return ekstrakKartuLonggar(depan, baseUrl);
  } catch {
    return [];
  }
}

// ------------------------------------------------------------------- cari

export async function cari(baseUrl, kata) {
  try {
    const q = encodeURIComponent(kata);
    const html = await ambilTeks(`${baseUrl}/?s=${q}&post_type=anime`, { referer: baseUrl });
    const hasil = new Map();
    for (const li of String(html).matchAll(/<li\b[^>]*>([\s\S]*?)<\/li>/gi)) {
      const isi = li[1];
      const a = /<h2\b[^>]*>\s*<a\b([^>]*)>([\s\S]*?)<\/a>/i.exec(isi)
        || /<a\b([^>]*)>([\s\S]*?)<\/a>/i.exec(isi);
      if (!a) continue;
      const href = jadikanAbsolut(atribut(a[1], 'href'), baseUrl);
      if (!href || hasil.has(href)) continue;
      const judul = bersihkanTeks(a[2]);
      if (!judul) continue;
      const info = teksTag(
        isi,
        /class=["'][^"']*\b(?:status|epx)\b[^"']*["'][^>]*>([^<]*)/i,
      ) || null;
      hasil.set(href, {
        id: idDariAlamat(href, baseUrl),
        judul: judul.replace(/ Subtitle Indonesia$/, '').trim(),
        poster: posterDari(isi, href),
        alamat: href,
        info,
      });
    }
    if (hasil.size > 0) return [...hasil.values()];
    return ekstrakKartuLonggar(html, baseUrl);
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

    // Sinopsis: div.sinopc > p.
    let sinopsis = null;
    const kotakSin = /<div\b[^>]*class=["'][^"']*sinopc[^"']*["'][^>]*>([\s\S]*?)<\/div>/i.exec(html);
    if (kotakSin) {
      const para = [...kotakSin[1].matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/gi)]
        .map((m) => bersihkanTeks(m[1]))
        .filter((t) => t);
      if (para.length > 0) sinopsis = para.join('\n\n');
    }
    if (!sinopsis) sinopsis = isiMeta(html, 'description', 'name');
    if (!sinopsis) {
      const panjang = [...String(html).matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/gi)]
        .map((m) => bersihkanTeks(m[1]))
        .filter((t) => t.length > 60)
        .sort((a, b) => b.length - a.length);
      if (panjang.length > 0) sinopsis = panjang[0];
    }

    // Info: div.infozingle ("Status: ...", "Total Episode: ...", "Skor: ...").
    let info = null;
    const kotakInfo = /<div\b[^>]*class=["'][^"']*infozingle[^"']*["'][^>]*>([\s\S]*?)<\/div>/i.exec(html);
    if (kotakInfo) {
      const teks = bersihkanTeks(kotakInfo[1]);
      const status = (/Status:\s*([A-Za-z]+)/i.exec(teks) || [])[1];
      const total = (/Total Episode:\s*(\d+)/i.exec(teks) || [])[1];
      const skor = (/Skor:\s*([\d.]+)/i.exec(teks) || [])[1];
      const bagian = [
        status || null,
        total ? `${total} episode` : null,
        skor ? `Skor ${skor}` : null,
      ].filter(Boolean);
      if (bagian.length > 0) info = bagian.join(' • ');
    }

    // Episode: semua tautan "-episode-" (selektor nth-child(8) Kotlin tidak
    // bisa dicerminkan regex); buang tautan Batch/Lengkap.
    const petaEp = new Map();
    for (const a of semuaTautan(html)) {
      if (!a.href.includes('-episode-')) continue;
      const teks = bersihkanTeks(a.isi);
      if (/batch/i.test(teks) || /lengkap/i.test(teks)) continue;
      const href = jadikanAbsolut(a.href, alamatJudul);
      if (!href || petaEp.has(href)) continue;
      const nomor = Number((/-episode-(\d+)/.exec(href) || [])[1]
        || (/Episode\s*(\d+)/i.exec(teks) || [])[1]
        || NaN) || null;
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

/** Nama server dari host alamat embed. */
function serverDariHost(url) {
  let host = '';
  try {
    host = new URL(url).hostname.replace(/^www\./, '');
  } catch {
    host = '';
  }
  if (/desustream/i.test(host)) return 'DesuStream';
  if (/filelions/i.test(host)) return 'FileLions';
  if (/vidhide/i.test(host)) return 'VidHide';
  if (/yourupload/i.test(host)) return 'YourUpload';
  if (/mp4upload/i.test(host)) return 'Mp4Upload';
  return host || 'Embed';
}

/** Media langsung dari halaman embed (pola DesuStream sources + pola umum). */
function mediaDariEmbed(halaman) {
  const hasil = new Set(ekstrakMediaLangsung(halaman));
  for (const m of String(halaman).matchAll(/sources:\s*\[\s*\{\s*file:\s*['"]([^'"]+)['"]/g)) {
    hasil.add(m[1]);
  }
  for (const m of String(halaman).matchAll(/file\s*[:=]\s*["']([^"']+\.(?:mp4|m3u8)[^"']*)["']/g)) {
    hasil.add(m[1]);
  }
  return [...hasil];
}

export async function video(baseUrl, alamatEpisode) {
  let html;
  try {
    html = await ambilTeks(alamatEpisode, { referer: baseUrl });
  } catch {
    return [];
  }
  const terkumpul = new Map();
  const tambah = (url, server) => {
    if (!url || terkumpul.has(url)) return;
    const q = kualitasDari(url);
    terkumpul.set(url, {
      label: q > 0 ? `${q}p` : 'SD',
      server,
      url,
      header: { Referer: alamatEpisode },
    });
  };
  try {
    // Jalan pintas: MP4/m3u8 tertulis langsung di halaman episode.
    for (const url of ekstrakMediaLangsung(html)) tambah(url, 'DesuStream');
    if (terkumpul.size > 0) {
      return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
    }
    // Iframe embed langsung di halaman episode (tanpa AJAX).
    for (const m of String(html).matchAll(/<iframe\b[^>]*>/gi)) {
      const src = jadikanAbsolut(atribut(m[0], 'src') || atribut(m[0], 'data-src'), alamatEpisode);
      if (!src) continue;
      try {
        const halaman = await ambilTeks(src, { referer: alamatEpisode });
        for (const url of mediaDariEmbed(halaman)) tambah(url, serverDariHost(src));
      } catch {
        // Embed ini gagal; coba berikutnya.
      }
      if (terkumpul.size > 0) break;
    }
  } catch {
    // Jatuh ke daftar kosong di bawah.
  }
  return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
}
