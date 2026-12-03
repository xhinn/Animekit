'use strict';

/**
 * Sumber Kazefuri — port JS (zero-dep, Cloudflare Workers) dari KazefuriSrc.kt.
 *
 * Situs Laravel (kazefuri.top): judul anime di /kda/<slug>, donghua di
 * /kds/<slug>; episode /k-anime/<slug>-episode-<N>-sub-indo (varian
 * -sub-indonesia / -subtitle-indonesia) dan /k-donghua/... yang sama;
 * arsip /anime-list/<n> (15 halaman) + /donghua-list/<n> (12 halaman),
 * 20 kartu a.product-grid-item per halaman; 506 judul terverifikasi
 * Kotlin (284 anime + 222 donghua).
 *
 * Beranda: tautan judul halaman depan (carousel + sidebar) + halaman
 * pertama kedua arsip — kartu "Latest" halaman depan menaut ke EPISODE,
 * bukan ke judul, jadi arsip ikut diambil seperti Kotlin.
 *
 * Cari: POST /search JSON {"query": ...} + header X-XSRF-TOKEN dari
 * cookie sesi yang sama (GET beranda dulu) + X-Requested-With.
 * Balasan JSON array [{id, title, slug, image, type}] — type "donghua"
 * -> /kds/, lainnya -> /kda/. Token meta csrf-token TIDAK dipakai
 * (selalu 419, halaman ter-cache). Bila POST gagal, cadangan tanpa
 * CSRF: pindai arsip dan saring judul yang mengandung kata. Kata < 3
 * huruf langsung ke arsip (situs mengabaikannya di app.js).
 * CATATAN WORKERS: fetch tidak menyimpan cookie sendiri, jadi cookie
 * XSRF-TOKEN dibaca manual dari header Set-Cookie lalu dikirim manual.
 *
 * Detail: sinopsis .series-article > p (ekor promo dipotong); episode
 * .episode-table-row > a — di sini dipindai semua tautan /k-anime/ dan
 * /k-donghua/ yang mengandung -episode- atau -ep-<N>.
 *
 * Video — HANYA jalan pintas best-effort (sesuai tugas):
 * .m3u8/.mp4 langsung + a.server-select-item[data-embed-url]:
 * .mp4 -> MP4 langsung; pixeldrain.com/u/<id> -> /api/file/<id>;
 * sisanya dikembalikan apa adanya sebagai "Embed".
 * Yang TIDAK diport: alur penuh embed VIP (fetch halaman embed ->
 * /hls/<id>.m3u8 di host yang sama) dan resolver Dailymotion/OK.ru/
 * Vidhide/Mega. Tidak ada cadangan video di aplikasi (API saja).
 *
 * Format id SAMA PERSIS dengan Kotlin: "kazefuri:<jalur>" dengan jalur =
 * alamat tanpa baseUrl — mis. "kazefuri:kda/one-piece".
 * Semua fungsi async dan TIDAK PERNAH throw: gagal = [] atau null.
 *
 * BATAS REGEX (tidak bisa dicerminkan dari Jsoup):
 * - Kartu grid .product-grid-item dipindai lewat tag <a> ber-kelas itu;
 *   isi kartu (img, h6, p) dibaca dari dalam tautan saja.
 * - Sinopsis: paragraf yang hanya berisi gambar dilewati bila teksnya
 *   < 40 karakter, seperti Kotlin — tapi deteksi <img> di dalam <p>
 *   hanya dari teks mentah paragraf itu.
 */

import {
  ambilTeks,
  bersihkanTeks,
  ekstrakMediaLangsung,
  jadikanAbsolut,
  kualitasDari,
} from '../_bantu.js';
import { selesaikanEmbed } from '../_ekstraktor.js';

const ID = 'kazefuri';
const AGEN = 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36';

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

/** Poster dari <img> pertama di dalam potongan HTML. */
function posterDari(dalam, base) {
  const img = /<img\b([^>]*)>/i.exec(dalam);
  if (!img) return null;
  const src = attr(img[1], 'src') || attr(img[1], 'data-src');
  return src ? jadikanAbsolut(src, base) : null;
}

/** Teks elemen dengan kelas tertentu di dalam potongan HTML. */
function teksKelas(html, kelas) {
  const m = new RegExp(
    `<[^>]*class=["'][^"']*${kelas}[^"']*["'][^>]*>([\\s\\S]*?)<\\/[^>]+>`,
    'i',
  ).exec(html);
  return m ? bersihkanTeks(m[1]) : '';
}

function judulDariTautan(a) {
  const h = /<h[1-6][^>]*>([\s\S]*?)<\/h[1-6]>/i.exec(a.dalam)?.[1];
  if (h && bersihkanTeks(h)) return bersihkanTeks(h);
  const t = attr(a.attrs, 'title');
  if (t) return t.trim();
  return bersihkanTeks(a.dalam);
}

function adalahJudul(href, base) {
  return href.startsWith(`${base}/kda/`) || href.startsWith(`${base}/kds/`);
}

// ---------------------------------------------------------------- beranda

function ekstrakTautanJudul(html, base) {
  const hasil = new Map();
  for (const a of semuaTautan(html)) {
    const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
    if (!href || !adalahJudul(href, base)) continue;
    if (hasil.has(href)) continue;
    const judulTeks = judulDariTautan(a);
    if (!judulTeks) continue;
    const jalur = href.slice(base.length).replace(/^\/+|\/+$/g, '');
    hasil.set(href, {
      id: `${ID}:${jalur}`,
      judul: judulTeks,
      poster: posterDari(a.dalam, base),
      alamat: href,
      info: null,
    });
  }
  return [...hasil.values()];
}

function ekstrakKartuGrid(html, base) {
  const hasil = new Map();
  for (const a of semuaTautan(html)) {
    if (!/\bproduct-grid-item\b/.test(a.attrs)) continue;
    const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
    if (!href || !adalahJudul(href, base)) continue;
    if (hasil.has(href)) continue;
    const img = /<img\b([^>]*)>/i.exec(a.dalam);
    let judulTeks = teksKelas(a.dalam, 'product-grid-title');
    if (!judulTeks && img) judulTeks = attr(img[1], 'alt');
    if (!judulTeks) judulTeks = bersihkanTeks(a.dalam);
    if (!judulTeks) continue;
    const info = teksKelas(a.dalam, 'product-grid-subtitle') || null;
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
  const base = rapikanBase(baseUrl);
  const hasil = new Map();
  try {
    const html = await ambilTeks(base, { referer: baseUrl });
    for (const j of ekstrakTautanJudul(html, base)) hasil.set(j.alamat, j);
  } catch {
    // Halaman depan gagal; arsip di bawah tetap dicoba.
  }
  for (const jalur of ['anime-list', 'donghua-list']) {
    try {
      const html = await ambilTeks(`${base}/${jalur}`, { referer: baseUrl });
      for (const j of ekstrakKartuGrid(html, base)) hasil.set(j.alamat, j);
    } catch {
      // Satu arsip gagal; arsip lain + hasil depan tetap dipakai.
    }
  }
  return [...hasil.values()];
}

// ------------------------------------------------------------------- cari

/** Nilai cookie XSRF-TOKEN dari header Set-Cookie (di-URL-decode). */
function tokenXsrfDari(res) {
  try {
    const daftar = typeof res.headers?.getSetCookie === 'function'
      ? res.headers.getSetCookie()
      : [res.headers?.get?.('set-cookie')].filter(Boolean);
    for (const c of daftar || []) {
      const m = /(?:^|;\s*)XSRF-TOKEN=([^;]+)/.exec(c);
      if (m?.[1]) {
        try {
          return decodeURIComponent(m[1]);
        } catch {
          return m[1];
        }
      }
    }
  } catch {
    // Cookie tidak terbaca — POST akan gagal, lalu cadangan arsip jalan.
  }
  return null;
}

async function cariLewatPost(base, kata) {
  // GET beranda dulu supaya cookie sesi + XSRF-TOKEN tersimpan.
  const resAwal = await fetch(base, {
    headers: { 'User-Agent': AGEN, Accept: 'text/html,application/xhtml+xml,*/*' },
    redirect: 'follow',
    signal: AbortSignal.timeout(20000),
  });
  if (!resAwal.ok) throw new Error(`HTTP ${resAwal.status} dari ${base}`);
  await resAwal.text();
  const token = tokenXsrfDari(resAwal);
  if (!token) throw new Error('Cookie XSRF-TOKEN Kazefuri tidak ditemukan.');

  const res = await fetch(`${base}/search`, {
    method: 'POST',
    headers: {
      'User-Agent': AGEN,
      Accept: 'application/json, text/plain, */*',
      'Content-Type': 'application/json',
      'X-XSRF-TOKEN': token,
      'X-Requested-With': 'XMLHttpRequest',
      Origin: base,
      Referer: `${base}/`,
    },
    body: JSON.stringify({ query: kata }),
    redirect: 'follow',
    signal: AbortSignal.timeout(20000),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} dari ${base}/search`);
  const data = await res.json();
  if (!Array.isArray(data)) return [];
  const hasil = [];
  for (const item of data) {
    const slug = String(item?.slug || '').trim();
    const judulTeks = String(item?.title || '').trim();
    if (!slug || !judulTeks) continue;
    const jalur = item?.type === 'donghua' ? `kds/${slug}` : `kda/${slug}`;
    hasil.push({
      id: `${ID}:${jalur}`,
      judul: judulTeks,
      poster: String(item?.image || '').trim() || null,
      alamat: `${base}/${jalur}`,
      info: null,
    });
  }
  return hasil;
}

async function cariLewatArsip(base, kata) {
  const hasil = new Map();
  const kunci = kata.toLowerCase();
  for (const jalur of ['anime-list', 'donghua-list']) {
    let halaman = 1;
    while (halaman <= 30) {
      const alamat = halaman === 1 ? `${base}/${jalur}` : `${base}/${jalur}/${halaman}`;
      let kartu;
      try {
        kartu = ekstrakKartuGrid(await ambilTeks(alamat, { referer: base }), base);
      } catch {
        break;
      }
      if (!kartu.length) break;
      for (const j of kartu) {
        if (j.judul.toLowerCase().includes(kunci)) hasil.set(j.alamat, j);
      }
      halaman++;
    }
  }
  return [...hasil.values()];
}

export async function cari(baseUrl, kata) {
  try {
    const base = rapikanBase(baseUrl);
    const kunci = String(kata || '').trim();
    if (!kunci) return [];
    if (kunci.length < 3) return await cariLewatArsip(base, kunci);
    for (let percobaan = 0; percobaan < 2; percobaan++) {
      try {
        const hasil = await cariLewatPost(base, kunci);
        if (hasil.length || percobaan === 1) return hasil;
      } catch {
        // Gagal; percobaan berikut memakai sesi segar, lalu arsip.
      }
    }
    return await cariLewatArsip(base, kunci);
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

function bacaSinopsis(html) {
  const i = html.search(/class=["'][^"']*\bseries-article\b[^"']*["']/i);
  if (i >= 0) {
    const wilayah = html.slice(i, i + 30000);
    const potongan = [];
    for (const m of wilayah.matchAll(/<p[^>]*>([\s\S]*?)<\/p>/gi)) {
      const mentah = m[1];
      const teks = bersihkanTeks(mentah);
      if (!teks) continue;
      if (/^Rekomendasi/i.test(teks)) break;
      if (/^Jangan lupa/i.test(teks)) break;
      if (/<img\b/i.test(mentah) && teks.length < 40) continue;
      potongan.push(teks);
    }
    const gabung = potongan.join('\n\n').trim();
    if (gabung.length > 40) return gabung;
  }
  const meta = metaDescription(html);
  if (meta) return meta.replace(/%title%/g, '').replace(/  +/g, ' ').trim() || null;
  return null;
}

export async function detail(baseUrl, alamatJudul) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(alamatJudul, { referer: baseUrl });
    const judul =
      /<meta[^>]*property=["']og:title["'][^>]*content=["']([^"']+)["']/i.exec(html)?.[1] ||
      /<title[^>]*>([^<]*)<\/title>/i.exec(html)?.[1]?.trim() ||
      null;
    const sinopsis = bacaSinopsis(html);

    const peta = new Map();
    for (const a of semuaTautan(html)) {
      const href = jadikanAbsolut(attr(a.attrs, 'href'), base);
      if (!href) continue;
      if (!href.startsWith(`${base}/k-anime/`) && !href.startsWith(`${base}/k-donghua/`)) continue;
      if (!href.includes('-episode-') && !/-ep-\d+/.test(href)) continue;
      if (peta.has(href)) continue;
      const nomor =
        Number(/-episode-(\d+)/.exec(href)?.[1]) ||
        Number(/-ep-(\d+)/.exec(href)?.[1]) ||
        Number(teksKelas(a.dalam, 'ep-number')) ||
        Number((/\d+/.exec(bersihkanTeks(a.dalam)) || [])[0]) ||
        null;
      let teks = teksKelas(a.dalam, 'ep-title');
      if (!teks) teks = bersihkanTeks(a.dalam);
      peta.set(href, {
        nomor,
        judul: teks || `Episode ${nomor ?? '?'}`,
        alamat: href,
      });
    }
    const episode = [...peta.values()].sort((a, b) => {
      if (a.nomor === null && b.nomor === null) return 0;
      if (a.nomor === null) return 1;
      if (b.nomor === null) return -1;
      return a.nomor - b.nomor;
    });
    return {
      judul,
      poster: ogImage(html),
      sinopsis,
      episode,
    };
  } catch {
    return null;
  }
}

// ------------------------------------------------------------------ video

export async function video(baseUrl, alamatEpisode) {
  try {
    const base = rapikanBase(baseUrl);
    const html = await ambilTeks(alamatEpisode, { referer: baseUrl });
    const langsung = new Map();
    const hls = new Map();
    const pixeldrain = new Map();
    const embed = new Map();
    const tambah = (peta, v) => {
      if (v.url && !peta.has(v.url)) peta.set(v.url, v);
    };

    // Dropdown server dulu (label server asli, mis. "Premium 720p").
    // Media langsung baru sesudahnya, hanya bila URL belum terkumpul —
    // kalau tidak, label "MP4" generik menimpa label server.
    for (const a of semuaTautan(html)) {
      if (!/\bserver-select-item\b/.test(a.attrs)) continue;
      const url = jadikanAbsolut(attr(a.attrs, 'data-embed-url'), base);
      if (!url) continue;
      const label = bersihkanTeks(a.dalam) || 'SD';
      const server = label.split(' ')[0] || 'Kazefuri';
      if (url.endsWith('.mp4') || url.includes('.mp4?')) {
        tambah(langsung, { label, server, url });
      } else if (url.includes('pixeldrain.com/u/')) {
        // /u/<id> adalah halaman penampil; berkas langsung di
        // /api/filesystem/<id> (pola /api/file/ menjawab 404).
        const idBerkas = url.split('/u/')[1]?.split(/[?#]/)[0]?.trim();
        if (idBerkas) {
          tambah(pixeldrain, {
            label,
            server,
            url: `https://pixeldrain.com/api/filesystem/${idBerkas}`,
          });
        }
      } else {
        // Embed (Blogspot, Vidhide, Mega, login.wibufile, VIP) — apa adanya.
        tambah(embed, { label, server, url });
      }
    }

    // Jalan pintas: media langsung yang tertulis di halaman episode.
    const sudahAda = (url) =>
      langsung.has(url) || hls.has(url) || pixeldrain.has(url) || embed.has(url);
    for (const url of ekstrakMediaLangsung(html)) {
      if (sudahAda(url)) continue;
      if (url.includes('.m3u8')) tambah(hls, { label: 'HLS', server: 'Kazefuri', url });
      else tambah(langsung, { label: 'MP4', server: 'Kazefuri', url });
    }

    // Cadangan Kotlin: iframe pemutar utama bila dropdown tidak terbaca.
    if (!langsung.size && !pixeldrain.size && !hls.size && !embed.size) {
      const m = /<iframe\b[^>]*id=["']video-player-iframe["'][^>]*src=["']([^"']+)["']/i.exec(html) ||
        /<iframe\b[^>]*src=["']([^"']+)["'][^>]*id=["']video-player-iframe["']/i.exec(html);
      if (m?.[1]) {
        const src = jadikanAbsolut(m[1], base);
        if (src) embed.set(src, { label: 'Default', server: 'Kazefuri', url: src });
      }
    }

    const urutKualitas = (daftar) =>
      [...daftar.values()].sort((a, b) => kualitasDari(b.label) - kualitasDari(a.label));
    // Uraikan embed paralel -> alamat langsung; yang tidak terurai tetap mentah.
    const daftarEmbed = [...embed.values()];
    const hasilUrai = await Promise.all(
      daftarEmbed.map(async (e) => ({ ...e, langsung: await selesaikanEmbed(e.url, alamatEpisode) })),
    );
    const terurai = [];
    const mentah = [];
    for (const e of hasilUrai) {
      if (e.langsung.length) terurai.push(...e.langsung);
      else mentah.push(e);
    }
    return [
      ...urutKualitas(langsung),
      ...hls.values(),
      ...urutKualitas(pixeldrain),
      ...terurai.sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url)),
      ...mentah,
    ];
  } catch {
    return [];
  }
}
