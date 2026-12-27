import React, { useState } from 'react';
import { Check, Copy, Link2, Loader2, RefreshCw, Share2, X } from 'lucide-react';

interface CreatedInvite {
  code: string;
  ownerName: string;
  expiresAt: string;
  joinUrl: string;
  deepLinkUrl: string;
  clipboardPayload: string;
}

interface InviteShareModalProps {
  token: string;
  onClose: () => void;
}

async function copyText(text: string): Promise<boolean> {
  if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // fallback below
    }
  }
  try {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(ta);
    return ok;
  } catch {
    return false;
  }
}

export function InviteShareModal({ token, onClose }: InviteShareModalProps) {
  const [loading, setLoading] = useState(false);
  const [invite, setInvite] = useState<CreatedInvite | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [copiedLink, setCopiedLink] = useState(false);
  const [copiedCode, setCopiedCode] = useState(false);

  const handleCreate = async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/invites/create', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ expiresInHours: 24, maxUses: 1 }),
      });
      const data = await res.json();
      if (!res.ok) {
        setError(data?.error || 'Gagal membuat tautan undangan');
        return;
      }
      setInvite(data as CreatedInvite);
    } catch {
      setError('Gagal menghubungi server.');
    } finally {
      setLoading(false);
    }
  };

  const handleCopyLink = async () => {
    if (!invite) return;
    if (await copyText(invite.joinUrl)) {
      setCopiedLink(true);
      window.setTimeout(() => setCopiedLink(false), 2200);
    }
  };

  const handleCopyCode = async () => {
    if (!invite) return;
    if (await copyText(invite.clipboardPayload)) {
      setCopiedCode(true);
      window.setTimeout(() => setCopiedCode(false), 2200);
    }
  };

  const handleShare = async () => {
    if (!invite) return;
    if (typeof navigator.share === 'function') {
      try {
        await navigator.share({
          title: 'Undangan NEXUS Agent',
          text: `Buka tautan ini di HP target untuk mengunduh & menghubungkan NEXUS Agent otomatis ke akun ${invite.ownerName} (kode: ${invite.code})`,
          url: invite.joinUrl,
        });
        return;
      } catch {
        // user canceled or unsupported, fallback to copy
      }
    }
    await handleCopyLink();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/65 backdrop-blur-md">
      <div className="w-full max-w-md glass-panel rounded-3xl border border-white/25 p-5 sm:p-6 space-y-4 shadow-2xl">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-2xl bg-cyan-400/20 border border-cyan-300/35 flex items-center justify-center shrink-0">
              <Link2 className="w-4 h-4 text-cyan-200" />
            </div>
            <div>
              <h2 className="text-sm sm:text-base font-bold text-white">
                Tautan Undangan Otomatis
              </h2>
              <p className="text-[11px] text-zinc-300">
                Terhubung otomatis ke akun Anda tanpa PIN &amp; QR
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-full glass-interactive text-zinc-300 hover:text-white cursor-pointer"
            aria-label="Tutup dialog"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-rose-500/15 border border-rose-400/30 px-3.5 py-2.5 text-xs text-rose-100">
            {error}
          </div>
        )}

        {!invite ? (
          <div className="space-y-3">
            <p className="text-xs text-zinc-200 leading-relaxed">
              Kirim tautan ini ke HP target. Setelah pengguna menekan tombol unduh di halaman tersebut, kode undangan akan otomatis disalin dan aplikasi langsung terhubung ke akun Anda saat dibuka pertama kali.
            </p>
            <button
              type="button"
              onClick={() => void handleCreate()}
              disabled={loading}
              className="w-full py-3 rounded-2xl nexus-cta-primary text-xs sm:text-sm font-semibold flex items-center justify-center gap-2 cursor-pointer disabled:opacity-60"
            >
              {loading ? <Loader2 className="w-4 h-4 animate-spin" /> : <Link2 className="w-4 h-4" />}
              <span>{loading ? 'Membuat Tautan...' : 'Buat Tautan Undangan (24 Jam)'}</span>
            </button>
          </div>
        ) : (
          <div className="space-y-3">
            <div className="rounded-2xl bg-white/[0.06] border border-white/15 p-3.5 space-y-2">
              <div className="flex items-center justify-between gap-2">
                <span className="text-[11px] uppercase tracking-wider text-cyan-300 font-semibold">
                  Kode Undangan
                </span>
                <span className="font-mono text-sm font-bold text-white tracking-wider">
                  {invite.code}
                </span>
              </div>
              <div className="text-[11px] font-mono text-zinc-300 break-all bg-black/25 rounded-xl px-2.5 py-2 border border-white/10">
                {invite.joinUrl}
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => void handleShare()}
                className="py-2.5 px-3 rounded-2xl nexus-cta-primary text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <Share2 className="w-3.5 h-3.5" />
                <span>Bagikan Link</span>
              </button>
              <button
                type="button"
                onClick={() => void handleCopyLink()}
                className="py-2.5 px-3 rounded-2xl glass-interactive text-xs font-semibold text-white flex items-center justify-center gap-1.5 cursor-pointer"
              >
                {copiedLink ? <Check className="w-3.5 h-3.5 text-emerald-300" /> : <Copy className="w-3.5 h-3.5" />}
                <span>{copiedLink ? 'Tersalin!' : 'Salin Link'}</span>
              </button>
            </div>

            <div className="flex items-center justify-between gap-2 pt-1">
              <button
                type="button"
                onClick={() => void handleCopyCode()}
                className="text-[11px] text-cyan-200 hover:text-cyan-100 underline-offset-2 hover:underline inline-flex items-center gap-1 cursor-pointer"
              >
                {copiedCode ? <Check className="w-3 h-3 text-emerald-300" /> : <Copy className="w-3 h-3" />}
                <span>{copiedCode ? 'Kode cadangan tersalin!' : 'Salin kode cadangan'}</span>
              </button>
              <button
                type="button"
                onClick={() => void handleCreate()}
                disabled={loading}
                className="text-[11px] text-zinc-300 hover:text-white inline-flex items-center gap-1 cursor-pointer disabled:opacity-50"
              >
                <RefreshCw className={`w-3 h-3 ${loading ? 'animate-spin' : ''}`} />
                <span>Buat Baru</span>
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
