'use strict';

/**
 * Pengekstrak embed -> alamat video langsung (Cloudflare Pages Functions).
 * Port JS (zero-dep, tanpa mesin JS) dari Ekstraktor.kt di aplikasi.
 */

import { ambilTeks, jadikanAbsolut, kualitasDari, dekodeTeks } from './_bantu.js';

const BATAS_EMBED_MS = 8000;

/** Baca literal string JS dari posisi i (teks[i] harus ' atau "). */
function bacaString(teks, i) {
  const kutip = teks[i];
  let nilai = '';
  let j = i + 1;
  while (j < teks.length) {
    const ch = teks[j];
    if (ch === '\\') {
      const nx = teks[j + 1];
      if (nx === 'n') { nilai += '\n'; j += 2; }
      else if (nx === 't') { nilai += '\t'; j += 2; }
      else if (nx === 'r') { nilai += '\r'; j += 2; }
      else if (nx === 'u' && /^[0-9a-fA-F]{4}$/.test(teks.slice(j + 2, j + 6))) {
        nilai += String.fromCharCode(parseInt(teks.slice(j + 2, j + 6), 16)); j += 6;
      } else if (nx === 'x' && /^[0-9a-fA-F]{2}$/.test(teks.slice(j + 2, j + 4))) {
        nilai += String.fromCharCode(parseInt(teks.slice(j + 2, j + 4), 16)); j += 4;
      } else { nilai += nx; j += 2; }
    } else if (ch === kutip) {
      return { nilai, akhir: j + 1 };
    } else {
      nilai += ch; j++;
    }
  }
  return null;
}

/**
 * Bongkar SATU eval packer -> kode asli. Teruji pada halaman embed asli.
 */
export function bongkarPacker(teks) {
  const awal = teks.indexOf('eval(function(p,a,c,k,e,d)');
  if (awal < 0) return null;
  const tutup = teks.indexOf('}(', awal);
  if (tutup < 0) return null;
  let i = tutup + 2;
  while (teks[i] === ' ' || teks[i] === '\n') i++;
  const p = bacaString(teks, i);
  if (!p) return null;
  i = p.akhir;
  const angka = () => {
    while (teks[i] === ' ' || teks[i] === ',' || teks[i] === '\n') i++;
    const m = /^\d+/.exec(teks.slice(i));
    if (!m) return null;
    i += m[0].length;
    return Number(m[0]);
  };
  const a = angka();
  const c = angka();
  if (a === null || c === null) return null;
  while (teks[i] === ' ' || teks[i] === ',' || teks[i] === '\n') i++;
  const k = bacaString(teks, i);
  if (!k) return null;
  const kunci = k.nilai.split('|');
  let hasil = p.nilai;
  let n = c;
  while (n--) {
    if (kunci[n]) {
      hasil = hasil.replace(new RegExp('\\b' + n.toString(a) + '\\b', 'g'), kunci[n]);
    }
  }
  return hasil;
}

/** Bongkar SEMUA eval packer di teks, gabung hasilnya (kode asli + sisa). */
export function bongkarSemua(teks) {
  let sisa = String(teks || '');
  const hasil = [sisa];
  for (let putaran = 0; putaran < 5; putaran++) {
    const buka = bongkarPacker(sisa);
    if (!buka) break;
    hasil.push(buka);
    const awal = sisa.indexOf('eval(function(p,a,c,k,e,d)');
    sisa = sisa.slice(0, awal) + ' ' + sisa.slice(awal + 10);
  }
  return hasil.join('\n');
}

/** Alamat .mp4/.m3u8 + pola file:/sources:[{file:}] dari teks HTML/JS.
 * Ekstensi WAJIB di jalur (sebelum '?'): URL yang hanya menyebut .m3u8
 * di query (mis. arsip .tar Rumble ?r_file=chunklist.m3u8) bukan video
 * yang bisa diputar — dulu tertangkap sebagai HLS palsu. */
export function mediaDariTeks(teks) {
  const bersih = dekodeTeks(teks);
  const hasil = new Set();
  for (const m of bersih.matchAll(/https?:\/\/[^\s"'<>?]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?/g)) {
    hasil.add(m[0]);
  }
  for (const m of bersih.matchAll(/["']?(?:file|source|src)["']?\s*[:=]\s*["']([^"'?]+\.(?:mp4|m3u8)(?:\?[^"']*)?)["']/g)) {
    if (m[1].startsWith('http')) hasil.add(m[1]);
  }
  for (const m of bersih.matchAll(/sources:\s*\[\s*\{\s*file:\s*['"]([^'"]+)['"]/g)) {
    if (m[1].startsWith('http')) hasil.add(m[1]);
  }
  return [...hasil];
}

// ------------------------------------------------------------------ pembantu

/** Nama server dari host embed (untuk kolom server jawaban). */
function namaHost(host) {
  const h = String(host || '').replace(/^www\./, '').toLowerCase();
  if (h.includes('vkspeed')) return 'Vkspeed';
  if (h.includes('dood')) return 'DoodStream';
  if (h.includes('luluvido') || h.includes('lulustream')) return 'LuluStream';
  if (h.includes('playmogo')) return 'DoodStream';
  if (h.includes('vidhide')) return 'Vidhide';
  if (h.includes('mp4upload')) return 'Mp4Upload';
  if (h.includes('streamwish') || h.includes('niramirus') || h.includes('medixiru')) return 'StreamWish';
  if (h.includes('filemoon')) return 'Filemoon';
  if (h.includes('vidguard')) return 'VidGuard';
  if (h.includes('streamtape')) return 'Streamtape';
  if (h.includes('dailymotion')) return 'Dailymotion';
  if (h.includes('blogger')) return 'Blogger';
  if (h.includes('ok.ru')) return 'Ok.ru';
  return h.split('.')[0].replace(/^\w/, (c) => c.toUpperCase()) || 'Embed';
}

/** Satu entri VideoSumber dari URL langsung. */
function entri(url, server, referer) {
  const q = kualitasDari(url);
  const hls = url.includes('.m3u8');
  return {
    label: hls ? (q > 0 ? `HLS ${q}p` : 'HLS') : (q > 0 ? `${q}p` : 'MP4'),
    server,
    url,
    header: { Referer: referer },
  };
}

/** Ambil teks dengan batas waktu embed (8 detik); null bila gagal. */
async function ambilEmbed(alamat, referer) {
  try {
    return await ambilTeks(alamat, { referer, batasMs: BATAS_EMBED_MS });
  } catch {
    return null;
  }
}

/** Pola umum: halaman embed -> (bongkar packer) -> media langsung. */
async function umum(urlEmbed, referer) {
  const html = await ambilEmbed(urlEmbed, referer);
  if (!html) return [];
  const host = namaHost(new URL(urlEmbed).hostname);
  const terkumpul = new Map();
  for (const url of mediaDariTeks(bongkarSemua(html))) {
    if (!terkumpul.has(url)) terkumpul.set(url, entri(url, host, urlEmbed));
  }
  return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
}

// -------------------------------------------------------------- StreamTape

/** Port penuh dari aplikasi: pola robotlink. */
async function streamTape(urlEmbed, referer) {
  try {
    let alamat = urlEmbed;
    if (!urlEmbed.startsWith('https://streamtape.com/e/')) {
      const id = urlEmbed.split('/')[4];
      if (!id) return [];
      alamat = `https://streamtape.com/e/${id}`;
    }
    const html = await ambilEmbed(alamat, referer);
    if (!html) return [];
    const kunci = "document.getElementById('robotlink')";
    const i = html.indexOf(kunci);
    if (i < 0) return [];
    const sesudah = html.slice(i + kunci.length);
    const awal = sesudah.indexOf(".innerHTML = '");
    if (awal < 0) return [];
    const skrip = sesudah.slice(awal + ".innerHTML = '".length);
    const bagian1 = skrip.split("'")[0];
    const sesudahTambah = skrip.split("+ ('xcd")[1];
    if (sesudahTambah === undefined) return [];
    const bagian2 = sesudahTambah.split("'")[0];
    const alamatVideo = `https:${bagian1}${bagian2}`;
    if (!alamatVideo.startsWith('https://')) return [];
    return [entri(alamatVideo, 'Streamtape', alamat)];
  } catch {
    return [];
  }
}

// -------------------------------------------------------------- StreamWish

function idStreamWish(url) {
  const m = /.*\/[efd]\/([a-zA-Z0-9]+)/.exec(url);
  return m ? m[1] : url;
}

function daftarServer(pola, skrip) {
  const m = pola.exec(skrip);
  if (!m) return [];
  return m[1].split(',').map((s) => s.trim().replace(/^["']|["']$/g, '')).filter(Boolean);
}

/** Port jalur langsung dari aplikasi: tarian main.js + skrip m3u8. */
async function streamWish(urlEmbed, referer) {
  try {
    const id = idStreamWish(urlEmbed);
    const absolut = id.startsWith('http://') || id.startsWith('https://');
    const domainCoba = absolut ? [''] : ['streamwish.com', 'niramirus.com', 'medixiru.com'];
    for (const domain of domainCoba) {
      const alamatPenuh = absolut ? id : `https://${domain}/${id}`;
      try {
        let html = await ambilEmbed(alamatPenuh, referer);
        if (!html) continue;
        const elSkrip = /<script[^>]*src=["']([^"']*\/main\.js[^"']*)["']/i.exec(html);
        if (elSkrip) {
          const alamatSkrip = jadikanAbsolut(elSkrip[1], alamatPenuh);
          let isiSkrip = '';
          if (alamatSkrip) isiSkrip = (await ambilEmbed(alamatSkrip, alamatPenuh)) || '';
          const daftarDmca = daftarServer(/dmca\s*=\s*\[(.*?)]/s, isiSkrip);
          const daftarMain = daftarServer(/main\s*=\s*\[(.*?)]/s, isiSkrip);
          const daftarRules = daftarServer(/rules\s*=\s*\[(.*?)]/s, isiSkrip);
          let hostEmbed = '';
          try { hostEmbed = new URL(urlEmbed).host; } catch { hostEmbed = ''; }
          const tujuan = daftarRules.includes(hostEmbed)
            ? daftarMain[0]
            : daftarDmca[0];
          if (!tujuan) continue;
          const alamatPindah = alamatPenuh.replace(/^https:\/\/[^/]+/, `https://${tujuan}`);
          const htmlPindah = await ambilEmbed(alamatPindah, referer);
          if (!htmlPindah) continue;
          html = htmlPindah;
        }
        for (const sk of html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)) {
          const isi = sk[1] || '';
          if (!isi.includes('m3u8')) continue;
          const buka = isi.includes('eval(function(p,a,c') ? (bongkarPacker(isi) || isi) : isi;
          const m = /https[^"]*m3u8[^"]*/.exec(buka);
          if (!m) continue;
          const master = m[0];
          let refererPutar = 'https://streamwish.com/';
          try {
            const u = new URL(master);
            refererPutar = `${u.protocol}//${u.host}/`;
          } catch { /* pakai bawaan */ }
          return [entri(master, 'StreamWish', refererPutar)];
        }
      } catch {
        if (absolut) return [];
      }
    }
    return [];
  } catch {
    return [];
  }
}

// ----------------------------------------------------------------- Filemoon

/** Jalur sederhana: halaman embed -> bongkar packer -> media langsung. */
async function filemoon(urlEmbed, referer) {
  const html = await ambilEmbed(urlEmbed, referer);
  if (!html) return [];
  const terkumpul = new Map();
  for (const url of mediaDariTeks(bongkarSemua(html))) {
    if (!terkumpul.has(url)) terkumpul.set(url, entri(url, 'Filemoon', urlEmbed));
  }
  return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
}

// ----------------------------------------------------------------- VidGuard

/** Buka sandi sig di URL daftar putar (port decodeTandaTangan Kotlin). */
function decodeTandaTangan(url) {
  const sig = url.split('sig=')[1].split('&')[0];
  let s = '';
  for (let i = 0; i < sig.length; i += 2) {
    s += String.fromCharCode(parseInt(sig.slice(i, i + 2), 16) ^ 2);
  }
  const pad = s.length % 4 === 2 ? '==' : s.length % 4 === 3 ? '=' : '';
  let t = atob(s + pad);
  t = t.slice(0, -5).split('').reverse().join('');
  const arr = t.split('');
  for (let i = 0; i < arr.length; i += 2) {
    if (i + 1 < arr.length) {
      const tmp = arr[i];
      arr[i] = arr[i + 1];
      arr[i + 1] = tmp;
    }
  }
  t = arr.join('').slice(0, -5);
  return url.replace(sig, t);
}

/** Port dari aplikasi: bongkar packer -> stream -> sigDecode. */
async function vidGuard(urlEmbed, referer) {
  try {
    const html = await ambilEmbed(urlEmbed, referer);
    if (!html) return [];
    for (const sk of html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)) {
      const isi = sk[1] || '';
      if (!isi.includes('eval')) continue;
      const buka = bongkarPacker(isi);
      if (!buka) continue;
      const m = /"stream"\s*:\s*"([^"]+)"/.exec(buka);
      if (!m) continue;
      return [entri(decodeTandaTangan(m[1]), 'VidGuard', urlEmbed)];
    }
    return [];
  } catch {
    return [];
  }
}

// ------------------------------------------------------------- Dailymotion

/** Metadata pemain Dailymotion (tanpa kunci) -> m3u8 kualitas tertinggi. */
async function dailymotion(urlEmbed, referer) {
  try {
    const m = /\/(?:embed\/video|video)\/([A-Za-z0-9]+)/.exec(urlEmbed)
      || /[?&]video=([A-Za-z0-9]+)/.exec(urlEmbed);
    if (!m) return [];
    const meta = await ambilTeks(
      `https://www.dailymotion.com/player/metadata/video/${m[1]}`,
      { referer, batasMs: BATAS_EMBED_MS },
    );
    const data = JSON.parse(meta);
    if (data.error) return [];
    const kualitas = data.qualities || {};
    const urutan = ['auto', '1080', '720', '480', '380', '240'];
    for (const k of urutan) {
      const entriK = kualitas[k];
      if (!entriK) continue;
      const daftar = Array.isArray(entriK) ? entriK : [entriK];
      for (const e of daftar) {
        if (e && e.url) {
          return [{
            label: k === 'auto' ? 'HLS' : `HLS ${k}p`,
            server: 'Dailymotion',
            url: e.url,
            header: { Referer: urlEmbed },
          }];
        }
      }
    }
    return [];
  } catch {
    return [];
  }
}

// ------------------------------------------------------------------ Blogger

/** video.g Blogger -> config pemutar -> googlevideo videoplayback (itag tertinggi).
 * Halaman mentahnya memakai \u003d/\u0026 + &quot; — dekode dulu supaya
 * regex menangkap URL LENGKAP beserta itag (tanpa dekode, URL terpotong
 * di escape pertama dan itag hilang). */
async function blogger(urlEmbed, referer) {
  try {
    const html = await ambilEmbed(urlEmbed, referer);
    if (!html) return [];
    const bersih = dekodeTeks(html);
    const tautan = new Map();
    for (const m of bersih.matchAll(/https:\/\/[a-z0-9-]+\.googlevideo\.com\/videoplayback\?[^"\\]+/g)) {
      const url = m[0];
      const itag = Number((/[?&]itag=(\d+)/.exec(url) || [])[1] || 0);
      if (!tautan.has(url)) tautan.set(url, itag);
    }
    if (!tautan.size) return [];
    const terbaik = [...tautan.entries()].sort((a, b) => b[1] - a[1])[0];
    const labelItag = { 37: '1080p', 22: '720p', 59: '480p', 18: '360p' };
    return [{
      label: labelItag[terbaik[1]] || 'MP4',
      server: 'Blogger',
      url: terbaik[0],
      header: { Referer: urlEmbed },
    }];
  } catch {
    return [];
  }
}

// -------------------------------------------------------------------- utama

/**
 * Uraikan SATU embed menjadi alamat video langsung yang bisa diputar.
 * [] = host tidak bisa diuraikan dari edge — pemanggil boleh menyimpan
 * embed mentah sebagai jalan terakhir. Host yang butuh sesi JS, captcha,
 * atau dekripsi khusus tidak menghasilkan media di pola umum, jadi
 * jawabannya [] secara alami (tanpa daftar blokir terpisah).
 */
export async function selesaikanEmbed(urlEmbed, referer) {
  try {
    const u = new URL(String(urlEmbed || '').trim());
    const host = u.hostname.replace(/^www\./, '').toLowerCase();
    if (host.includes('streamtape')) return await streamTape(u.toString(), referer);
    if (host.includes('streamwish') || host.includes('niramirus') || host.includes('medixiru')) return await streamWish(u.toString(), referer);
    if (host.includes('filemoon')) return await filemoon(u.toString(), referer);
    if (host.includes('vidguard')) return await vidGuard(u.toString(), referer);
    if (host.includes('dailymotion.com')) return await dailymotion(u.toString(), referer);
    if (host.includes('blogger.com')) return await blogger(u.toString(), referer);
    // Keluarga DoodStream + generik: bongkar packer + media.
    return await umum(u.toString(), referer);
  } catch {
    return [];
  }
}
