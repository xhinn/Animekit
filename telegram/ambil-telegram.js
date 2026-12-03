'use strict';

/**
 * Ambil Telegram — "Telegram saja": Telegram sebagai pengumuman, repo JSON
 * sebagai catatan yang dibaca aplikasi.
 *
 * Telegram TIDAK BISA dibaca aplikasi: Telegram sengaja tidak mengirimkan
 * pesan bot itu sendiri lewat getUpdates (terverifikasi 2026-12-03) — jadi
 * tautan yang ditulis bot ke channel tidak pernah terlihat aplikasi. Karena
 * itu skrip ini menulis DUA tempat: (1) pesan ke channel (pengumuman buat
 * manusia), (2) berkas telegram/daftar-terisi.json (catatan yang dibaca
 * aplikasi dari raw GitHub). Workflow perlu langkah git commit/push supaya
 * berkas JSON itu terbit.
 *
 * Alur ambil KuramaDrive DISALIN dari server/server.js (sumber yang sama
 * dengan aplikasi: app/src/main/java/com/animekit/app/sumber/KuramanimeSrc.kt):
 *
 *   halaman episode -> [data-kps] (nama skrip)
 *   -> GET $base/assets/js/<nama>.js -> window.process.env (nilai MIX_*)
 *   -> GET $base/<authPath> dengan header khusus -> hash
 *   -> halaman episode + param token & server -> video#player > source
 *
 * Bila alur berubah, ubah di kedua tempat (server/server.js dan berkas ini).
 * v1 HANYA KuramaDrive (yang sudah terbukti).
 *
 * Satu pesan per episode. Isi pesan:
 *   baris pertama = URL halaman episode
 *   baris berikut = JSON {episode, sumber, diambil (ISO), servers:[{label,url,header?}]}
 *
 * Sesudah semua pesan per episode, dikirim SATU pesan indeks (pesan
 * terbaru di channel) — salinan pengumuman dari indeks yang sama:
 *   baris pertama = "INDEKS"
 *   baris berikut = JSON {diperbarui: <ISO>, episode: {<URL episode>: {servers:[...]}}}
 * Indeks memuat SEMUA episode di daftar yang berhasil diambil di jalan ini.
 * Tiap episode di indeks hanya membawa 3 server terbaik (hemat tempat);
 * pesan per episode tetap membawa sampai 10 server. Bila indeks tidak muat
 * dalam satu pesan Telegram (4000 karakter), episode dari akhir daftar
 * dipotong sampai muat — episode yang terpotong tetap terbaca lewat pesan
 * per episode-nya sendiri. Berkas telegram/daftar-terisi.json memuat indeks
 * yang SAMA tanpa batas 4000 karakter (itu yang dibaca aplikasi).
 *
 * Jalan: BOT_TOKEN=<token bot> CHANNEL_ID=<id channel> node ambil-telegram.js [daftar]
 *   daftar bawaan: telegram/daftar-episode.txt (di samping berkas ini).
 * Env khusus uji lokal: TELEGRAM_API (bawaan https://api.telegram.org) —
 *   hanya untuk menguji kirim ke server tiruan; JANGAN diisi di workflow.
 *
 * TIDAK PERNAH gagal karena episode: episode yang tidak bisa diambil hanya
 * dicatat dan dilewati; skrip selalu keluar 0 bila daftar selesai dibaca.
 */

const fs = require('node:fs');
const path = require('node:path');

const BOT_TOKEN = (process.env.BOT_TOKEN || '').trim();
const CHANNEL_ID = (process.env.CHANNEL_ID || '').trim();
const API_TELEGRAM = (process.env.TELEGRAM_API || 'https://api.telegram.org').replace(/\/$/, '');
const AGEN_PENGGUNA =
  'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36';
const BATAS_AMBIL_MS = 20000;
const BATAS_PESAN = 4000;
const BATAS_SERVER_INDEKS = 3;
const SERVER_DIDUKUNG = new Set(['kuramadrive', 'kuramadrive-v2']);

// ------------------------------------------------------------------ bantu

/** String acak [a-z0-9] untuk header X-Request-ID. */
function acak(panjang = 8) {
  const huruf = 'abcdefghijklmnopqrstuvwxyz0123456789';
  let hasil = '';
  for (let i = 0; i < panjang; i++) {
    hasil += huruf[Math.floor(Math.random() * huruf.length)];
  }
  return hasil;
}

/** Ambil teks satu alamat; throw bila HTTP tidak sukses / habis waktu. */
async function ambilTeks(alamat, { referer, header = {} } = {}) {
  const res = await fetch(alamat, {
    headers: {
      'User-Agent': AGEN_PENGGUNA,
      Accept: 'text/html,application/json,*/*',
      ...(referer ? { Referer: referer } : {}),
      ...header,
    },
    redirect: 'follow',
    signal: AbortSignal.timeout(BATAS_AMBIL_MS),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} dari ${alamat}`);
  return await res.text();
}

/** Kualitas (angka p) dari sebuah URL, 0 bila tidak terbaca. */
function kualitasDari(url) {
  let m = /(\d{3,4})p/.exec(url);
  if (m) return Number(m[1]);
  m = /\d{3,4}x(\d{3,4})/.exec(url);
  if (m) return Number(m[1]);
  return 0;
}

/** Jadikan alamat relatif absolut terhadap alamat dasar; null bila bukan http(s). */
function jadikanAbsolut(url, dasar) {
  try {
    const hasil = new URL(url.trim(), dasar).toString();
    return hasil.startsWith('http') ? hasil : null;
  } catch {
    return null;
  }
}

/** Baca daftar episode: satu URL per baris, lewati kosong + komentar (#). */
function bacaDaftar(berkas) {
  const isi = fs.readFileSync(berkas, 'utf8');
  const hasil = [];
  const ketemu = new Set();
  for (const baris of isi.split('\n')) {
    const bersih = baris.trim();
    if (!bersih || bersih.startsWith('#')) continue;
    let url;
    try {
      url = new URL(bersih);
    } catch {
      continue;
    }
    if (url.protocol !== 'http:' && url.protocol !== 'https:') continue;
    if (ketemu.has(url.toString())) continue;
    ketemu.add(url.toString());
    hasil.push(url.toString());
  }
  return hasil;
}

// ------------------------------------------------------- uraian halaman awal

/** Ekstrak alamat MP4 langsung dari teks HTML/JS satu halaman. */
function ekstrakMp4(teks) {
  const hasil = new Set();
  for (const m of teks.matchAll(/https?:\/\/[^\s"'<>]+\.mp4(?:\?[^\s"'<>]*)?/g)) {
    hasil.add(m[0]);
  }
  for (const m of teks.matchAll(/"file"\s*:\s*"([^"]+)"/g)) {
    if (m[1].includes('.mp4')) hasil.add(m[1]);
  }
  return [...hasil];
}

/** Nama skrip JS dari atribut [data-kps] di halaman episode. */
function namaSkripDari(html) {
  const m = /data-kps\s*=\s*["']([^"']+)["']/.exec(html);
  return m ? m[1].trim() : null;
}

/**
 * Baca nilai MIX_* dari JS aset: window.process = { env: {...} }.
 * Kembalikan { authPath, tokenId, tokenParam, serverParam } atau null.
 */
function bacaDataSkrip(js) {
  const cocok = /window\.process\s*=\s*\{[\s\S]*?env:\s*\{([\s\S]*?)\}[\s\S]*?\}/.exec(js);
  if (!cocok) return null;
  const nilai = {};
  for (const m of cocok[1].matchAll(/(\w+):\s*['"]([^'"]+)['"]/g)) {
    nilai[m[1]] = m[2];
  }
  const prefix = nilai.MIX_PREFIX_AUTH_ROUTE_PARAM || '';
  const suffix = nilai.MIX_AUTH_ROUTE_PARAM || '';
  const kunci = nilai.MIX_AUTH_KEY || '';
  const token = nilai.MIX_AUTH_TOKEN || '';
  const paramToken = nilai.MIX_PAGE_TOKEN_KEY || '';
  const paramServer = nilai.MIX_STREAM_SERVER_KEY || '';
  if (!suffix || !kunci || !token || !paramToken || !paramServer) return null;
  return {
    authPath: prefix + suffix,
    tokenId: `${kunci}:${token}`,
    tokenParam: paramToken,
    serverParam: paramServer,
  };
}

/** Token CSRF dari meta csrf-token (atribut csrf-token, cadangan content). */
function csrfDari(html) {
  const meta = /<meta\b[^>]*\bname\s*=\s*["']csrf-token["'][^>]*>/i.exec(html);
  if (!meta) return null;
  const langsung = /csrf-token\s*=\s*["']([^"']+)["']/i.exec(meta[0]);
  if (langsung && langsung[1]) return langsung[1];
  const isi = /content\s*=\s*["']([^"']+)["']/i.exec(meta[0]);
  return isi && isi[1] ? isi[1] : null;
}

/** Server pemutar dari select#changeServer — hanya KuramaDrive. */
function serverDari(html) {
  const pilih = /<select\b[^>]*\bid\s*=\s*["']changeServer["'][^>]*>([\s\S]*?)<\/select>/i.exec(html);
  if (!pilih) return [];
  const hasil = [];
  for (const m of pilih[1].matchAll(/<option\b[^>]*\bvalue\s*=\s*["']([^"']+)["'][^>]*>([^<]*)/gi)) {
    const idServer = m[1].trim();
    if (!SERVER_DIDUKUNG.has(idServer)) continue;
    const nama = m[2].split(' (')[0].trim() || idServer;
    hasil.push([idServer, nama]);
  }
  return hasil;
}

/** Minta hash auth: GET $base/<authPath> dengan header khusus situs. */
async function mintaHash(dasar, data, csrf, alamatEpisode) {
  const hash = await ambilTeks(`${dasar}/${data.authPath}`, {
    header: {
      Referer: alamatEpisode,
      'X-Requested-With': 'XMLHttpRequest',
      'X-CSRF-TOKEN': csrf,
      'X-Fuck-ID': data.tokenId,
      'X-Request-ID': acak(8),
      'X-Request-Index': '0',
    },
  });
  const bersih = hash.trim().replace(/^"+|"+$/g, '');
  return bersih || null;
}

/**
 * Baca video#player > source dari halaman pemutar (KuramaDrive).
 * Kembalikan [{ label, server, url }].
 */
function sumberDariPemutar(halaman, alamatPemutar, namaServer) {
  const video = /<video\b[^>]*\bid\s*=\s*["']player["'][^>]*>([\s\S]*?)<\/video>/i.exec(halaman);
  const isi = video ? video[1] : halaman;
  const hasil = [];
  for (const m of isi.matchAll(/<source\b[^>]*>/gi)) {
    const tag = m[0];
    const src = /src\s*=\s*["']([^"']+)["']/i.exec(tag);
    if (!src || !src[1]) continue;
    const url = jadikanAbsolut(src[1], alamatPemutar);
    if (!url) continue;
    const ukuran = (/size\s*=\s*["']([^"']*)["']/i.exec(tag) || [])[1] || '';
    const angka = ukuran || (kualitasDari(url) > 0 ? String(kualitasDari(url)) : '');
    const label = angka ? `${angka}p - ${namaServer}` : namaServer;
    hasil.push({ label, server: namaServer, url });
  }
  return hasil;
}

// ------------------------------------------------------------- alur video

/**
 * Selesaikan satu halaman episode menjadi daftar aliran KuramaDrive.
 * TIDAK PERNAH throw — gagal di langkah mana pun = daftar kosong.
 */
async function selesaikanVideo(alamatEpisode) {
  let episode;
  try {
    episode = new URL(alamatEpisode);
    if (episode.protocol !== 'http:' && episode.protocol !== 'https:') return [];
  } catch {
    return [];
  }
  const dasar = episode.origin;
  const terkumpul = new Map();
  const tambah = (url, server, label) => {
    if (!url || terkumpul.has(url)) return;
    const q = kualitasDari(url);
    terkumpul.set(url, {
      label: label || (q > 0 ? `${q}p` : 'SD'),
      server,
      url,
    });
  };

  try {
    const html = await ambilTeks(alamatEpisode, { referer: dasar });
    // Jalan pintas: MP4 yang sudah tertulis langsung di halaman episode.
    for (const url of ekstrakMp4(html)) tambah(url, 'KuramaDrive');
    if (terkumpul.size === 0) {
      const namaSkrip = namaSkripDari(html);
      const csrf = csrfDari(html);
      const server = serverDari(html);
      if (namaSkrip && csrf && server.length > 0) {
        const js = await ambilTeks(`${dasar}/assets/js/${namaSkrip}.js`, { referer: dasar });
        const data = bacaDataSkrip(js);
        if (data) {
          const hash = await mintaHash(dasar, data, csrf, alamatEpisode);
          if (hash) {
            for (const [idServer, namaServer] of server) {
              try {
                const pemutar = new URL(alamatEpisode);
                pemutar.searchParams.set(data.tokenParam, hash);
                pemutar.searchParams.set(data.serverParam, idServer);
                const halaman = await ambilTeks(pemutar.toString(), {
                  referer: alamatEpisode,
                  header: { 'X-Requested-With': 'XMLHttpRequest' },
                });
                for (const s of sumberDariPemutar(halaman, pemutar.toString(), namaServer)) {
                  tambah(s.url, s.server, s.label);
                }
              } catch {
                // Server ini gagal — lanjut ke server berikutnya.
              }
            }
          }
        }
      }
    }
  } catch {
    // Jatuh ke daftar kosong di bawah.
  }
  return [...terkumpul.values()].sort((a, b) => kualitasDari(b.url) - kualitasDari(a.url));
}

// -------------------------------------------------------------- Telegram

/**
 * Rakit isi pesan satu episode: baris pertama URL episode, baris berikut
 * JSON. Server ditambah satu-satu sampai pesan mendekati batas Telegram
 * (4000 karakter); null bila tidak ada satu pun server yang muat.
 */
function rakitPesan(alamatEpisode, servers) {
  const dasar = {
    episode: alamatEpisode,
    sumber: 'kuramanime',
    diambil: new Date().toISOString(),
    servers: [],
  };
  for (const s of servers) {
    dasar.servers.push(s);
    const teks = `${alamatEpisode}\n${JSON.stringify(dasar)}`;
    if (teks.length > BATAS_PESAN) {
      dasar.servers.pop();
      break;
    }
  }
  if (dasar.servers.length === 0) return null;
  return `${alamatEpisode}\n${JSON.stringify(dasar)}`;
}

/**
 * Rakit pesan indeks: baris pertama "INDEKS", baris berikut JSON
 * {diperbarui, episode: {<URL episode>: {servers: [...]}}}.
 * `hasil` = Map URL episode -> daftar server (sudah urut kualitas turun);
 * tiap episode hanya membawa BATAS_SERVER_INDEKS server terbaik.
 * Bila tidak muat dalam satu pesan, episode dari akhir daftar dipotong
 * sampai muat. Null bila tidak ada satu pun episode yang muat.
 */
function rakitIndeks(hasil) {
  const dasar = { diperbarui: new Date().toISOString(), episode: {} };
  for (const [url, servers] of hasil) {
    dasar.episode[url] = { servers: servers.slice(0, BATAS_SERVER_INDEKS) };
    const teks = `INDEKS\n${JSON.stringify(dasar)}`;
    if (teks.length > BATAS_PESAN) {
      delete dasar.episode[url];
      break;
    }
  }
  if (Object.keys(dasar.episode).length === 0) return null;
  return `INDEKS\n${JSON.stringify(dasar)}`;
}

/** Kirim satu pesan teks ke channel. Throw bila Telegram menolak. */
async function kirimPesan(teks) {
  const res = await fetch(`${API_TELEGRAM}/bot${BOT_TOKEN}/sendMessage`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      chat_id: CHANNEL_ID,
      text: teks,
      disable_web_page_preview: true,
    }),
    signal: AbortSignal.timeout(BATAS_AMBIL_MS),
  });
  if (!res.ok) {
    throw new Error(`Telegram HTTP ${res.status}: ${(await res.text()).slice(0, 200)}`);
  }
  const jawab = await res.json();
  if (!jawab.ok) {
    throw new Error(`Telegram menolak: ${jawab.description || 'tanpa keterangan'}`);
  }
}

/**
 * Tulis berkas catatan repo telegram/daftar-terisi.json — format indeks
 * yang sama dengan pesan indeks, tanpa batas 4000 karakter Telegram:
 * {diperbarui, episode: {<URL episode>: {servers: [...]}}}.
 * Tiap episode hanya membawa BATAS_SERVER_INDEKS server terbaik.
 * `hasil` = Map URL episode -> daftar server (sudah urut kualitas turun).
 * Menimpa seluruh berkas (isi = episode yang berhasil di jalan ini).
 * Kembalikan jumlah episode yang ditulis. Throw bila berkas tidak bisa ditulis.
 */
function tulisIndeksRepo(hasil) {
  const dasar = { diperbarui: new Date().toISOString(), episode: {} };
  for (const [url, servers] of hasil) {
    dasar.episode[url] = { servers: servers.slice(0, BATAS_SERVER_INDEKS) };
  }
  const berkas = path.join(__dirname, 'daftar-terisi.json');
  fs.writeFileSync(berkas, `${JSON.stringify(dasar, null, 2)}\n`, 'utf8');
  return Object.keys(dasar.episode).length;
}

function tidur(ms) {
  return new Promise((selesai) => setTimeout(selesai, ms));
}

// ------------------------------------------------------------------ utama

async function main() {
  if (!BOT_TOKEN || !CHANNEL_ID) {
    console.error('Butuh env BOT_TOKEN + CHANNEL_ID (token bot + ID channel).');
    console.error('Contoh: BOT_TOKEN=123:ABC CHANNEL_ID=-1001234567890 node ambil-telegram.js');
    process.exitCode = 2;
    return;
  }
  const berkasDaftar = process.argv[2] || path.join(__dirname, 'daftar-episode.txt');
  let daftar;
  try {
    daftar = bacaDaftar(berkasDaftar);
  } catch (e) {
    console.error(`Daftar tidak bisa dibaca (${berkasDaftar}): ${e.message}`);
    process.exitCode = 2;
    return;
  }
  console.log(`${daftar.length} episode di daftar.`);
  let terkirim = 0;
  let gagal = 0;
  let dilewati = 0;
  const indeks = new Map();
  for (const alamatEpisode of daftar) {
    try {
      const servers = await selesaikanVideo(alamatEpisode);
      if (servers.length === 0) {
        console.log(`KOSONG ${alamatEpisode} — dilewati.`);
        dilewati++;
        continue;
      }
      const pesan = rakitPesan(alamatEpisode, servers.slice(0, 10));
      if (pesan === null) {
        console.log(`KEPANJANGAN ${alamatEpisode} — dilewati.`);
        dilewati++;
        continue;
      }
      await kirimPesan(pesan);
      indeks.set(alamatEpisode, servers);
      terkirim++;
      console.log(`TERKIRIM ${alamatEpisode} (${servers.length} server).`);
    } catch (e) {
      gagal++;
      console.log(`GAGAL ${alamatEpisode}: ${e.message} — dilewati.`);
    }
    await tidur(500);
  }
  // Pesan indeks — satu pesan, paling baru di channel, memuat semua
  // episode yang berhasil di jalan ini. Gagal kirim indeks tidak
  // menggagalkan job: pesan per episode sudah terkirim.
  if (indeks.size > 0) {
    const pesanIndeks = rakitIndeks(indeks);
    if (pesanIndeks === null) {
      console.log('INDEKS tidak muat — dilewati.');
    } else {
      try {
        await kirimPesan(pesanIndeks);
        const isiIndeks = JSON.parse(pesanIndeks.slice('INDEKS\n'.length));
        console.log(`INDEKS terkirim (${Object.keys(isiIndeks.episode).length} dari ${indeks.size} episode).`);
      } catch (e) {
        console.log(`GAGAL INDEKS: ${e.message} — dilewati.`);
      }
    }
  }
  // Berkas catatan repo — ini yang dibaca aplikasi; gagal tulis tidak
  // menggagalkan job (pesan ke channel sudah terkirim).
  if (indeks.size > 0) {
    try {
      const jumlah = tulisIndeksRepo(indeks);
      console.log(`CATATAN REPO ditulis (${jumlah} episode).`);
    } catch (e) {
      console.log(`GAGAL CATATAN REPO: ${e.message} — dilewati.`);
    }
  }
  console.log(`Selesai: ${terkirim} terkirim, ${gagal} gagal, ${dilewati} dilewati.`);
  process.exitCode = 0;
}

main();
