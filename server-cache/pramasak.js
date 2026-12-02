'use strict';

/**
 * pramasak.js — masak episode di daftar-episode.txt SEBELUM ada yang nonton.
 *
 * Ini inti Dapur Bersama v2 ("Pramasak"): bukan menunggu penonton pertama
 * memasak, melainkan job terjadwal (lihat pramasak.yml) yang memasak
 * episode-episode populer tiap jam, lalu menitipkan hasilnya di catatan
 * bersama (Worker /simpan). Penonton pertama pun tinggal membaca catatan.
 *
 * Alur per episode:
 *   1. GET <SERVER_URL>/video?episode=<URL> (server video v1, folder server/)
 *   2. Bila servers kosong / fetch gagal -> catat di log, LEWATI, lanjut
 *      episode berikutnya. Job TIDAK PERNAH gagal karena satu episode.
 *   3. Bila ada tautan -> POST <WORKER_URL>/simpan {episode, tautan}
 *      (header X-Animekit-Kunci ikut dikirim bila KUNCI_TULIS diisi).
 *
 * Pakai:
 *   SERVER_URL=http://localhost:3000 WORKER_URL=https://animekit-cache.<sub>.workers.dev \
 *     KUNCI_TULIS=<rahasia, opsional> node server-cache/pramasak.js
 *
 * Env:
 *   SERVER_URL  alamat server video v1 (bawaan http://localhost:3000)
 *   WORKER_URL  alamat Worker cache — WAJIB (tanpa ini tidak ada yang disimpan)
 *   KUNCI_TULIS kata sandi tulis Worker (opsional; bila Worker dipasang
 *               secret, ini wajib cocok — lihat server-cache/README.md)
 *   DAFTAR      berkas daftar episode (bawaan server-cache/daftar-episode.txt)
 *   JEDA_MS     jeda antar episode, mdtk (bawaan 2000 — jangan menembak
 *               server tanpa jeda)
 *
 * Keluar: selalu 0 bila daftar selesai dibaca (episode yang gagal hanya
 * dicatat di log); 2 bila pemakaian salah (WORKER_URL tidak diisi atau
 * daftar tidak bisa dibaca).
 *
 * CATATAN JUJUR: pramasak hanya bisa memasak bila server video v1 bisa
 * mengambil dari situs target. Bila situs memblokir IP runner (Cloudflare),
 * /video balas daftar kosong dan episode itu dilewati — job tetap hijau.
 * Itu memang disengaja: pramasak adalah jalan pintas, bukan kewajiban.
 */

const fs = require('node:fs');

const UA_BROWSER =
  'Mozilla/5.0 (Linux; Android 14; SM-A155F) AppleWebKit/537.36 ' +
  '(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36';

function tidur(ms) {
  return new Promise((s) => setTimeout(s, ms));
}

/** Baca daftar: buang baris kosong + baris yang diawali '#'. */
function bacaDaftar(jalan) {
  const isi = fs.readFileSync(jalan, 'utf-8');
  return isi
    .split('\n')
    .map((b) => b.trim())
    .filter((b) => b.length > 0 && !b.startsWith('#'));
}

function tautanSah(t) {
  if (typeof t !== 'string') return false;
  try {
    const u = new URL(t.trim());
    return u.protocol === 'http:' || u.protocol === 'https:';
  } catch {
    return false;
  }
}

async function ambilVideo(serverUrl, episode) {
  const alamat = `${serverUrl.replace(/\/$/, '')}/video?episode=${encodeURIComponent(episode)}`;
  const jawaban = await fetch(alamat, {
    headers: { 'User-Agent': UA_BROWSER },
    signal: AbortSignal.timeout(60000),
  });
  if (!jawaban.ok) throw new Error(`server balas HTTP ${jawaban.status}`);
  const data = await jawaban.json();
  if (!data || !Array.isArray(data.servers)) throw new Error('balasan server bukan JSON /video');
  return data.servers.map((s) => s && s.url).filter(tautanSah);
}

async function simpanKeCache(workerUrl, kunci, episode, tautan) {
  const alamat = `${workerUrl.replace(/\/$/, '')}/simpan`;
  const header = { 'Content-Type': 'application/json', 'User-Agent': UA_BROWSER };
  if (kunci) header['X-Animekit-Kunci'] = kunci;
  const jawaban = await fetch(alamat, {
    method: 'POST',
    headers: header,
    body: JSON.stringify({ episode, tautan }),
    signal: AbortSignal.timeout(15000),
  });
  if (!jawaban.ok) {
    let pesan = '';
    try {
      pesan = (await jawaban.json()).galat || '';
    } catch { /* abaikan */ }
    throw new Error(`Worker balas HTTP ${jawaban.status}${pesan ? ': ' + pesan : ''}`);
  }
  return true;
}

async function utama() {
  const serverUrl = (process.env.SERVER_URL || 'http://localhost:3000').trim();
  const workerUrl = (process.env.WORKER_URL || '').trim();
  const kunci = (process.env.KUNCI_TULIS || '').trim();
  const daftarJalan = (process.env.DAFTAR || 'server-cache/daftar-episode.txt').trim();
  const jedaMs = Number(process.env.JEDA_MS || 2000) || 2000;

  if (!workerUrl) {
    console.log('WORKER_URL wajib diisi (alamat Worker cache).');
    process.exitCode = 2;
    return;
  }
  let daftar;
  try {
    daftar = bacaDaftar(daftarJalan);
  } catch (e) {
    console.log(`Daftar tidak bisa dibaca (${daftarJalan}): ${e.message}`);
    process.exitCode = 2;
    return;
  }
  if (daftar.length === 0) {
    console.log('Daftar kosong (hanya komentar?) — tidak ada yang dimasak.');
    process.exitCode = 0;
    return;
  }

  console.log(`Pramasak: ${daftar.length} episode, server ${serverUrl}, Worker ${workerUrl}`);
  let ok = 0;
  let kosong = 0;
  let gagal = 0;
  for (const episode of daftar) {
    try {
      const tautan = await ambilVideo(serverUrl, episode);
      if (tautan.length === 0) {
        console.log(`KOSONG ${episode} — server tidak menemukan tautan, dilewati.`);
        kosong++;
      } else {
        await simpanKeCache(workerUrl, kunci, episode, tautan);
        console.log(`OK ${episode} — ${tautan.length} tautan tersimpan.`);
        ok++;
      }
    } catch (e) {
      console.log(`GAGAL ${episode} — ${e.message} (lanjut episode berikutnya).`);
      gagal++;
    }
    await tidur(jedaMs);
  }
  console.log(`SELESAI: ${ok} tersimpan, ${kosong} kosong, ${gagal} gagal dari ${daftar.length} episode.`);
  process.exitCode = 0;
}

utama().catch((e) => {
  console.log('GALAT tak terduga: ' + (e && e.message ? e.message : e));
  process.exitCode = 0; // job terjadwal tidak boleh gagal karena pramasak
});
