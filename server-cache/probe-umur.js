'use strict';

/**
 * probe-umur.js — ukur BERAPA LAMA sebuah tautan video benar-benar hidup.
 *
 * Latar: angka "30 menit" di Dapur Bersama v1 masih DUGAN. Tautan video
 * bertanda tangan bisa kedaluwarsa lebih cepat, atau justru tahan berjam-jam.
 * Alat ini memeriksa satu tautan berulang-ulang sampai mati, lalu mencetak
 * total umurnya. Angka hasil ukur inilah yang nanti dipakai sebagai ambang
 * segar catatan (menggantikan dugaan 30 menit).
 *
 * Cara memeriksa: permintaan HEAD dulu (ringan, tanpa unduh isi). Bila
 * server menolak HEAD (405/501), jatuh ke GET dengan Range bytes=0-1023
 * (hanya 1 KB). Tautan dianggap HIDUP bila status 2xx; MATI bila 4xx/5xx
 * atau jaringan gagal. Referer ikut dikirim bila diberi (banyak host video
 * menolak tanpa Referer).
 *
 * Pakai:
 *   node probe-umur.js <URL> [--referer <URL>] [--sekali]
 *   node probe-umur.js <URL> [--referer <URL>] [--interval <detik>] [--maks <detik>]
 *
 *   --sekali            : periksa sekali lalu selesai (untuk tes cepat).
 *   --interval <detik>  : jeda antar periksa (bawaan 60).
 *   --maks <detik>      : berhenti sesudah sekian detik walau masih hidup
 *                         (bawaan 3600). Bila masih hidup saat batas tiba,
 *                         dicetak "masih hidup" + umur sejauh ini.
 *
 * Contoh:
 *   node probe-umur.js https://www.w3schools.com/html/mov_bbb.mp4 --sekali
 *   node probe-umur.js <URL video dari cache> --interval 300 --maks 7200
 *
 * Keluar: 0 bila pengukuran selesai (tautan hidup atau mati — keduanya
 * adalah hasil yang sah); 1 bila periksa pertama gagal karena jaringan;
 * 2 bila pemakaian salah.
 *
 * CATATAN JUJUR: alat ini hanya MENGUKUR, tidak memperpanjang umur tautan.
 * Tautan yang sudah mati tidak bisa dihidupkan lagi — yang bisa dilakukan
 * hanyalah memasak ulang (pramasak.js) sebelum catatan dibaca.
 */

const UA_BROWSER =
  'Mozilla/5.0 (Linux; Android 14; SM-A155F) AppleWebKit/537.36 ' +
  '(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36';

/** Satu periksa: HEAD dulu, jatuh ke GET Range 1 KB bila HEAD ditolak. */
async function periksaSekali(alamat, referer) {
  const header = { 'User-Agent': UA_BROWSER };
  if (referer) header.Referer = referer;
  let jawaban;
  try {
    jawaban = await fetch(alamat, {
      method: 'HEAD',
      headers: header,
      signal: AbortSignal.timeout(15000),
    });
  } catch (e) {
    return { hidup: false, status: 0, galat: String(e && e.message ? e.message : e) };
  }
  if (jawaban.status === 405 || jawaban.status === 501) {
    try {
      jawaban = await fetch(alamat, {
        method: 'GET',
        headers: { ...header, Range: 'bytes=0-1023' },
        signal: AbortSignal.timeout(15000),
      });
    } catch (e) {
      return { hidup: false, status: 0, galat: String(e && e.message ? e.message : e) };
    }
  }
  // Badan tidak dibaca: status saja cukup, lalu batalkan agar koneksi lepas.
  try {
    if (jawaban.body) await jawaban.body.cancel();
  } catch { /* abaikan */ }
  return { hidup: jawaban.status >= 200 && jawaban.status < 300, status: jawaban.status };
}

function sekarangJam() {
  return new Date().toISOString().slice(11, 19);
}

function tidur(ms) {
  return new Promise((s) => setTimeout(s, ms));
}

function pakai() {
  console.log(
    'Pakai: node probe-umur.js <URL> [--referer <URL>] [--sekali]\n' +
    '       node probe-umur.js <URL> [--referer <URL>] [--interval <detik>] [--maks <detik>]'
  );
}

async function utama() {
  const arg = process.argv.slice(2);
  const alamat = arg.find((a) => !a.startsWith('--'));
  let referer = '';
  let intervalDetik = 60;
  let maksDetik = 3600;
  let sekali = false;
  for (let i = 0; i < arg.length; i++) {
    if (arg[i] === '--referer') referer = arg[++i] || '';
    else if (arg[i] === '--interval') intervalDetik = Number(arg[++i]) || 60;
    else if (arg[i] === '--maks') maksDetik = Number(arg[++i]) || 3600;
    else if (arg[i] === '--sekali') sekali = true;
    else if (arg[i].startsWith('--')) {
      console.log('Opsi tidak dikenal: ' + arg[i]);
      pakai();
      process.exitCode = 2;
      return;
    }
  }
  if (!alamat) {
    pakai();
    process.exitCode = 2;
    return;
  }
  try {
    new URL(alamat);
  } catch {
    console.log('URL tidak sah: ' + alamat);
    process.exitCode = 2;
    return;
  }

  console.log('Mengukur: ' + alamat);
  if (referer) console.log('Referer: ' + referer);
  const mulai = Date.now();
  let jumlah = 0;

  for (;;) {
    const hasil = await periksaSekali(alamat, referer);
    jumlah++;
    const umurDetik = Math.floor((Date.now() - mulai) / 1000);
    if (hasil.hidup) {
      console.log(`[${sekarangJam()}] HIDUP (${hasil.status}) — umur ${umurDetik} dtk, periksa ke-${jumlah}`);
    } else {
      const sebab = hasil.status ? `HTTP ${hasil.status}` : `jaringan: ${hasil.galat || 'gagal'}`;
      console.log(`[${sekarangJam()}] MATI (${sebab}) — umur ${umurDetik} dtk, periksa ke-${jumlah}`);
      console.log(`RINGKASAN: tautan hidup selama ${umurDetik} detik (${jumlah} periksa).`);
      process.exitCode = 0;
      return;
    }
    if (sekali) {
      console.log(`RINGKASAN: tautan hidup saat diperiksa (1 periksa, umur ${umurDetik} dtk).`);
      process.exitCode = 0;
      return;
    }
    if (umurDetik >= maksDetik) {
      console.log(
        `RINGKASAN: tautan MASIH HIDUP sesudah ${umurDetik} detik ` +
        `(batas ukur ${maksDetik} dtk tercapai, ${jumlah} periksa).`
      );
      process.exitCode = 0;
      return;
    }
    await tidur(intervalDetik * 1000);
  }
}

utama().catch((e) => {
  console.log('GALAT: ' + (e && e.message ? e.message : e));
  process.exitCode = 1;
});
