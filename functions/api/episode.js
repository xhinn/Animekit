'use strict';

/**
 * GET /api/episode?sumber=<id>&url=<alamat episode>
 *   -> {"servers":[{"label","server","url","header"}]}
 *
 * Selesaikan satu halaman episode menjadi alamat aliran, memakai
 * penyelesaian video sumber itu (modul _sumber/<id>.video).
 * Beda dengan /api/video: endpoint ini sadar sumber (id dikirim
 * aplikasi dari pemilik episode); /api/video hanya KuramaDrive.
 * Daftar kosong bila tidak ada — TIDAK PERNAH error 500; aplikasi
 * menampilkan kosong (API saja, tanpa cadangan).
 * Cache edge 1 jam (lihat TTL.video) — umur URL video terukur
 * berjam-jam; pemutar aplikasi pindah otomatis ke server berikut bila
 * satu URL keburu basi.
 */

import { balasan, preflight, denganCache, TTL } from './_bantu.js';
import { petaBaseUrl, modulDariId } from './_daftar.js';

async function tangani(request) {
  if (request.method === 'OPTIONS') return preflight();
  if (request.method !== 'GET') return balasan({ servers: [], galat: 'hanya GET' }, 405);
  const param = new URL(request.url).searchParams;
  const id = (param.get('sumber') || '').trim();
  const alamat = (param.get('url') || '').trim();
  const modul = modulDariId(id);
  if (!modul) return balasan({ servers: [], galat: 'sumber tidak dikenal' });
  if (!alamat) return balasan({ servers: [], galat: 'alamat episode kosong' });
  return denganCache(request, TTL.video, async () => {
    try {
      const peta = await petaBaseUrl(request);
      const baseUrl = peta[id] || '';
      if (!baseUrl) return balasan({ servers: [], galat: 'alamat sumber tidak ada' });
      const servers = await modul.video(baseUrl, alamat);
      // Porter boleh menandai server dengan {putar:{mal,ep}}: url-nya
      // diganti alamat /api/putar (master ditulis ulang di sana) —
      // asal (origin) diambil dari permintaan ini supaya tetap benar
      // bila alamat API berubah. Penanda dihapus dari jawaban akhir.
      const asal = new URL(request.url).origin;
      const siap = (Array.isArray(servers) ? servers : []).map((s) => {
        if (!s || typeof s !== 'object') return s;
        if (s.putar && s.putar.mal && s.putar.ep) {
          const { putar, ...sisanya } = s;
          // putar.sumber (bila ada) menunjuk sumber playlist yang
          // sebenarnya — mis. server Telegram yang dititipkan porter
          // ZokoAnime memakai putar.js sumber=telegram.
          const sumberPutar = putar.sumber || id;
          return {
            ...sisanya,
            url: `${asal}/api/putar?sumber=${encodeURIComponent(sumberPutar)}&mal=${putar.mal}&ep=${putar.ep}`,
          };
        }
        return s;
      });
      return balasan({ servers: siap }, 200, TTL.video);
    } catch {
      return balasan({ servers: [], galat: 'gagal menyelesaikan episode' });
    }
  });
}

export async function onRequest(context) {
  return tangani(context.request);
}

export default {
  async fetch(request) {
    return tangani(request);
  },
};
