import React, { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  ArrowUpRight,
  Check,
  CheckCircle2,
  Copy,
  Download,
  Loader2,
  ShieldCheck,
  Smartphone,
} from 'lucide-react';

interface PublicInviteInfo {
  valid: boolean;
  code: string;
  ownerName: string;
  expiresAt: string;
  maxUses: number;
  usedCount: number;
  serverUrl: string;
  joinUrl: string;
  deepLinkUrl: string;
  clipboardPayload: string;
  agentDownloadUrl: string;
  versionName: string | null;
  error?: string;
}

function copyTextFallback(text: string): boolean {
  try {
    const textarea = document.createElement('textarea');
    textarea.value = text;
    textarea.setAttribute('readonly', '');
    textarea.style.position = 'fixed';
    textarea.style.top = '-9999px';
    textarea.style.left = '-9999px';
    textarea.style.opacity = '0';
    document.body.appendChild(textarea);
    textarea.focus();
    textarea.select();
    textarea.setSelectionRange(0, text.length);
    const ok = document.execCommand('copy');
    document.body.removeChild(textarea);
    return ok;
  } catch {
    return false;
  }
}

async function copyToClipboard(text: string): Promise<boolean> {
  if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      return copyTextFallback(text);
    }
  }
  return copyTextFallback(text);
}

function formatExpiry(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '24 jam';
  return date.toLocaleString('id-ID', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function InviteJoinPage() {
  const [loading, setLoading] = useState(true);
  const [invite, setInvite] = useState<PublicInviteInfo | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [copiedPrimary, setCopiedPrimary] = useState(false);
  const [copiedBackup, setCopiedBackup] = useState(false);
  const [downloaded, setDownloaded] = useState(false);

  const codeParam =
    typeof window !== 'undefined'
      ? (new URLSearchParams(window.location.search).get('code') || '').trim().toUpperCase()
      : '';

  const loadInvite = useCallback(async () => {
    if (!codeParam) {
      setErrorMsg('Tautan undangan tidak memiliki kode perangkat yang valid.');
      setLoading(false);
      return;
    }
    setLoading(true);
    setErrorMsg(null);
    try {
      const res = await fetch(`/api/invites/public/${encodeURIComponent(codeParam)}`);
      const data = (await res.json()) as PublicInviteInfo;
      if (!res.ok || !data.valid) {
        setErrorMsg(data.error || 'Kode undangan tidak valid atau sudah kedaluwarsa.');
        setInvite(null);
      } else {
        setInvite(data);
      }
    } catch {
      setErrorMsg('Tidak dapat menghubungi server saat ini. Coba muat ulang halaman.');
      setInvite(null);
    } finally {
      setLoading(false);
    }
  }, [codeParam]);

  useEffect(() => {
    void loadInvite();
  }, [loadInvite]);

  const handleDownloadAndCopy = async () => {
    if (!invite) return;
    const copied = await copyToClipboard(invite.clipboardPayload);
    setCopiedPrimary(copied);
    setDownloaded(true);

    // Trigger APK download without popup blockers / window.open
    const link = document.createElement('a');
    link.href = invite.agentDownloadUrl;
    link.rel = 'noopener noreferrer';
    link.target = '_self';
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  const handleBackupCopy = async () => {
    if (!invite) return;
    const ok = await copyToClipboard(invite.clipboardPayload);
    if (ok) {
      setCopiedBackup(true);
      window.setTimeout(() => setCopiedBackup(false), 2600);
    }
  };

  return (
    <div className="min-h-screen w-full relative overflow-hidden bg-[#020612] text-white flex flex-col items-center justify-center px-4 py-10">
      {/* Subtle liquid-glass ambient backdrop */}
      <div
        className="pointer-events-none absolute -top-32 left-1/2 -translate-x-1/2 w-[540px] h-[540px] rounded-full opacity-40 blur-3xl"
        style={{
          background:
            'radial-gradient(circle, rgba(34,211,238,0.45) 0%, rgba(59,130,246,0.22) 45%, rgba(2,6,18,0) 72%)',
        }}
      />
      <div
        className="pointer-events-none absolute -bottom-36 -right-24 w-[420px] h-[420px] rounded-full opacity-30 blur-3xl"
        style={{
          background:
            'radial-gradient(circle, rgba(96,165,250,0.4) 0%, rgba(14,165,233,0.18) 50%, rgba(2,6,18,0) 75%)',
        }}
      />

      <main className="relative z-10 w-full max-w-md space-y-4">
        {/* Brand Header */}
        <div className="flex flex-col items-center text-center space-y-3 mb-2">
          <div className="w-20 h-20 rounded-[24px] overflow-hidden border border-cyan-300/35 shadow-[0_0_40px_rgba(34,211,238,0.3)] bg-[#020612]">
            <img
              src="/assets/ghosteck-agent-icon.png"
              alt="GHOSTECK"
              className="w-full h-full object-cover"
            />
          </div>
          <div>
            <h1 className="text-xl font-bold tracking-tight text-white">GHOSTECK</h1>
            <p className="text-xs text-cyan-200/80 mt-0.5">
              Distrax · Undangan Koneksi Otomatis · Tanpa PIN &amp; QR
            </p>
          </div>
        </div>

        {/* Loading state */}
        {loading && (
          <div className="rounded-3xl border border-white/15 bg-white/[0.06] backdrop-blur-2xl p-8 flex flex-col items-center gap-3 text-center">
            <Loader2 className="w-6 h-6 text-cyan-300 animate-spin" />
            <p className="text-sm text-zinc-200">Memeriksa tautan undangan...</p>
          </div>
        )}

        {/* Error / Invalid / Expired state */}
        {!loading && errorMsg && (
          <div className="rounded-3xl border border-rose-400/30 bg-rose-500/[0.08] backdrop-blur-2xl p-6 space-y-4 text-center">
            <div className="w-12 h-12 rounded-2xl bg-rose-500/20 border border-rose-400/35 flex items-center justify-center mx-auto">
              <AlertCircle className="w-6 h-6 text-rose-200" />
            </div>
            <div className="space-y-1">
              <h2 className="text-base font-semibold text-white">Tautan Tidak Tersedia</h2>
              <p className="text-xs text-rose-100/85 leading-relaxed">{errorMsg}</p>
            </div>
            <p className="text-[11px] text-zinc-300/80">
              Minta pemilik akun GHOSTECK REMOTE untuk membuat tautan undangan baru.
            </p>
          </div>
        )}

        {/* Active invite */}
        {!loading && invite && (
          <>
            <section className="rounded-3xl border border-white/20 bg-white/[0.07] backdrop-blur-2xl shadow-[0_20px_60px_rgba(0,0,0,0.45),inset_0_1px_0_rgba(255,255,255,0.28)] p-5 space-y-4">
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-[11px] uppercase tracking-wider text-cyan-300/90 font-semibold">
                    Undangan Dari
                  </div>
                  <div className="text-lg font-bold text-white truncate">{invite.ownerName}</div>
                  <div className="text-[11px] text-zinc-300 mt-0.5">
                    Berlaku hingga {formatExpiry(invite.expiresAt)}
                    {invite.versionName ? ` · Versi ${invite.versionName}` : ''}
                  </div>
                </div>
                <div className="w-10 h-10 rounded-2xl bg-cyan-400/15 border border-cyan-300/30 flex items-center justify-center shrink-0">
                  <ShieldCheck className="w-5 h-5 text-cyan-200" />
                </div>
              </div>

              {/* Primary CTA: Download APK + auto-copy clipboard token */}
              <button
                type="button"
                onClick={() => void handleDownloadAndCopy()}
                className="w-full py-3.5 px-4 rounded-2xl bg-gradient-to-r from-cyan-400 via-sky-400 to-blue-500 text-[#020612] font-bold text-sm shadow-[0_10px_30px_rgba(34,211,238,0.38)] hover:brightness-110 active:scale-[0.99] transition flex items-center justify-center gap-2 cursor-pointer"
              >
                <Download className="w-4 h-4 shrink-0" />
                <span>Unduh APK Agent &amp; Salin Kode Otomatis</span>
              </button>

              {downloaded && (
                <div
                  className={`rounded-2xl px-3.5 py-2.5 border text-xs flex items-start gap-2 ${
                    copiedPrimary
                      ? 'bg-emerald-500/15 border-emerald-400/35 text-emerald-100'
                      : 'bg-amber-500/15 border-amber-400/35 text-amber-100'
                  }`}
                >
                  {copiedPrimary ? (
                    <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5 text-emerald-300" />
                  ) : (
                    <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-amber-300" />
                  )}
                  <span className="leading-relaxed">
                    {copiedPrimary
                      ? 'Kode undangan sudah disalin otomatis ke papan klip! Setelah instalasi selesai, cukup tekan Buka 1x — aplikasi akan langsung terhubung otomatis.'
                      : 'Unduhan dimulai. Jika browser belum mengizinkan salin otomatis, silakan tekan tombol Salin Kode Undangan di bawah sebagai cadangan.'}
                  </span>
                </div>
              )}

              {/* 3-step visual guide */}
              <div className="grid grid-cols-3 gap-2 pt-1">
                <div className="rounded-2xl bg-white/[0.05] border border-white/10 p-2.5 text-center space-y-1">
                  <div className="text-[10px] font-bold text-cyan-300">LANGKAH 1</div>
                  <div className="text-[11px] font-medium text-white leading-tight">
                    Unduh &amp; Instal APK
                  </div>
                </div>
                <div className="rounded-2xl bg-white/[0.05] border border-white/10 p-2.5 text-center space-y-1">
                  <div className="text-[10px] font-bold text-cyan-300">LANGKAH 2</div>
                  <div className="text-[11px] font-medium text-white leading-tight">
                    Tekan Buka 1x
                  </div>
                </div>
                <div className="rounded-2xl bg-white/[0.05] border border-white/10 p-2.5 text-center space-y-1">
                  <div className="text-[10px] font-bold text-cyan-300">LANGKAH 3</div>
                  <div className="text-[11px] font-medium text-white leading-tight">
                    Aktifkan 3 Izin Inti
                  </div>
                </div>
              </div>
            </section>

            {/* Backup Copy Code & Direct Open Card (Explicitly requested) */}
            <section className="rounded-3xl border border-cyan-300/25 bg-white/[0.05] backdrop-blur-2xl p-5 space-y-3.5">
              <div className="flex items-center gap-2">
                <Smartphone className="w-4 h-4 text-cyan-300 shrink-0" />
                <h2 className="text-sm font-semibold text-white">Cadangan Kode Undangan</h2>
              </div>
              <p className="text-[11px] text-zinc-300 leading-relaxed">
                Jika clipboard terhapus sebelum membuka aplikasi, salin kode ini secara manual lalu buka GHOSTECK.
              </p>

              <div className="flex items-center justify-between gap-2 rounded-2xl bg-[#040b1d]/90 border border-cyan-300/25 px-3.5 py-3">
                <span className="font-mono text-base font-bold tracking-[0.14em] text-cyan-200 select-all">
                  {invite.code}
                </span>
                <button
                  type="button"
                  onClick={() => void handleBackupCopy()}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 transition cursor-pointer shrink-0 ${
                    copiedBackup
                      ? 'bg-emerald-400 text-[#020612]'
                      : 'bg-white/12 hover:bg-white/20 text-white border border-white/20'
                  }`}
                >
                  {copiedBackup ? (
                    <>
                      <Check className="w-3.5 h-3.5" />
                      <span>Tersalin!</span>
                    </>
                  ) : (
                    <>
                      <Copy className="w-3.5 h-3.5" />
                      <span>Salin Kode</span>
                    </>
                  )}
                </button>
              </div>

              <a
                href={invite.deepLinkUrl}
                className="w-full py-2.5 px-4 rounded-2xl bg-white/[0.08] hover:bg-white/[0.14] border border-white/20 text-xs font-semibold text-white flex items-center justify-center gap-1.5 transition"
              >
                <span>Sudah Instal? Buka &amp; Hubungkan</span>
                <ArrowUpRight className="w-3.5 h-3.5 text-cyan-300" />
              </a>
            </section>
          </>
        )}

        <p className="text-center text-[11px] text-zinc-400/80 pt-1">
          Setelah terhubung, Anda cukup menyetujui 3 izin sistem Android secara transparan.
        </p>
      </main>
    </div>
  );
}
