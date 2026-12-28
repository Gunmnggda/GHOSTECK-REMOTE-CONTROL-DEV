export interface ReadyWispbyteZip {
  blobUrl: string;
  blob: Blob;
  filename: string;
  sizeKb: number;
  mode: 'full' | 'delta';
  included: string;
}

export type WispbyteDownloadResult =
  | { ok: true; zip: ReadyWispbyteZip }
  | { ok: false; noChanges?: boolean; error: string };

export async function prepareServerWispbyteCache(
  token: string,
  mode: 'both' | 'full' | 'delta' = 'both'
): Promise<boolean> {
  try {
    const query = mode === 'both' ? '?both=1' : mode === 'full' ? '?full=1' : '';
    const res = await fetch(`/api/project/prepare-wispbyte-zip${query}`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}` },
      credentials: 'same-origin',
    });
    return res.ok;
  } catch {
    return false;
  }
}

export function triggerBlobSaveAnchor(blobUrl: string, filename: string): void {
  const a = document.createElement('a');
  a.href = blobUrl;
  a.download = filename;
  a.style.display = 'none';
  document.body.appendChild(a);
  a.click();
  window.setTimeout(() => {
    a.remove();
  }, 1500);
}

async function fetchVerifiedWispbyteInternal(
  token: string,
  full: boolean,
  autoSave: boolean
): Promise<WispbyteDownloadResult> {
  const endpoint = full
    ? '/api/project/download-wispbyte-zip?full=1&allowFullFallback=1'
    : '/api/project/download-wispbyte-zip?full=0&allowFullFallback=1';

  let res: Response;
  try {
    res = await fetch(endpoint, {
      headers: { Authorization: `Bearer ${token}` },
      credentials: 'same-origin',
      cache: 'no-store',
    });
  } catch {
    return {
      ok: false,
      error: 'Koneksi ke server terputus saat mengunduh paket Wispbyte. Coba lagi.',
    };
  }

  if (res.status === 409) {
    const body = (await res.json().catch(() => ({}))) as { error?: string };
    return {
      ok: false,
      noChanges: true,
      error: body.error || 'Tidak ada file backend server yang berubah sejak sinkronisasi terakhir.',
    };
  }

  if (!res.ok) {
    const contentType = res.headers.get('Content-Type') || '';
    if (contentType.includes('application/json')) {
      const errBody = (await res.json().catch(() => ({}))) as { error?: string };
      return {
        ok: false,
        error: errBody.error || `Gagal mengunduh paket Wispbyte (HTTP ${res.status}).`,
      };
    }
    return {
      ok: false,
      error: `Gagal mengunduh paket Wispbyte (HTTP ${res.status}).`,
    };
  }

  let arrayBuffer: ArrayBuffer;
  try {
    arrayBuffer = await res.arrayBuffer();
  } catch {
    return {
      ok: false,
      error: 'Gagal membaca data arsip ZIP dari server. Coba lagi.',
    };
  }
  const bytes = new Uint8Array(arrayBuffer);
  // Verify PKZIP magic bytes ('P' 'K' = 0x50 0x4B) so an HTML proxy response is never saved as .zip.html
  if (bytes.length < 22 || bytes[0] !== 0x50 || bytes[1] !== 0x4b) {
    return {
      ok: false,
      error: 'Respons server bukan arsip ZIP yang valid. Muat ulang halaman lalu coba lagi.',
    };
  }

  const disposition = res.headers.get('Content-Disposition') || '';
  const nameMatch = /filename="([^"]+)"/i.exec(disposition);
  const rawName = nameMatch?.[1] || (full ? 'nexus-wispbyte-deploy.zip' : 'nexus-wispbyte-update-delta.zip');
  const filename = rawName.toLowerCase().endsWith('.zip') ? rawName : `${rawName}.zip`;
  const modeHeader = res.headers.get('X-Nexus-Wispbyte-Mode');
  const mode: 'full' | 'delta' = modeHeader === 'delta' ? 'delta' : full ? 'full' : 'delta';
  const included = res.headers.get('X-Nexus-Wispbyte-Included') || '';

  const blob = new Blob([arrayBuffer], { type: 'application/zip' });
  const blobUrl = URL.createObjectURL(blob);
  const sizeKb = Math.max(1, Math.round(bytes.length / 1024));

  if (autoSave) {
    triggerBlobSaveAnchor(blobUrl, filename);
  }

  return {
    ok: true,
    zip: {
      blobUrl,
      blob,
      filename,
      sizeKb,
      mode,
      included,
    },
  };
}

export async function preloadWispbyteZip(
  token: string,
  full = false
): Promise<WispbyteDownloadResult> {
  return fetchVerifiedWispbyteInternal(token, full, false);
}

export async function fetchVerifiedWispbyteZip(
  token: string,
  full = false
): Promise<WispbyteDownloadResult> {
  return fetchVerifiedWispbyteInternal(token, full, true);
}

export function canShareWispbyteFile(zip: ReadyWispbyteZip): boolean {
  try {
    if (typeof navigator === 'undefined' || typeof navigator.share !== 'function' || typeof navigator.canShare !== 'function') {
      return false;
    }
    const file = new File([zip.blob], zip.filename, { type: 'application/zip' });
    return navigator.canShare({ files: [file] });
  } catch {
    return false;
  }
}

export async function shareWispbyteZip(zip: ReadyWispbyteZip): Promise<boolean> {
  try {
    const file = new File([zip.blob], zip.filename, { type: 'application/zip' });
    await navigator.share({
      title: zip.filename,
      files: [file],
    });
    return true;
  } catch {
    return false;
  }
}
