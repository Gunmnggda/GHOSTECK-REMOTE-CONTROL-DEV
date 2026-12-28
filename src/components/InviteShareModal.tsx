import React, { useCallback, useEffect, useState } from 'react';
import {
  Check,
  Copy,
  Link2,
  Loader2,
  RefreshCw,
  Share2,
  Trash2,
  X,
} from 'lucide-react';

interface InviteRecord {
  code: string;
  ownerName: string;
  createdAt?: string;
  expiresAt: string;
  maxUses: number;
  usedCount: number;
  revoked?: boolean;
  status?: 'active' | 'used' | 'expired' | 'revoked';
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

function formatExpiryShort(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '-';
  return d.toLocaleString('id-ID', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function statusBadge(status?: InviteRecord['status']) {
  switch (status) {
    case 'active':
      return {
        label: 'Aktif',
        cls: 'bg-emerald-500/20 border-emerald-400/35 text-emerald-200',
      };
    case 'used':
      return {
        label: 'Terpakai',
        cls: 'bg-sky-500/20 border-sky-400/35 text-sky-200',
      };
    case 'revoked':
      return {
        label: 'Dicabut',
        cls: 'bg-rose-500/20 border-rose-400/35 text-rose-200',
      };
    case 'expired':
    default:
      return {
        label: 'Kedaluwarsa',
        cls: 'bg-zinc-500/20 border-zinc-400/30 text-zinc-300',
      };
  }
}

export function InviteShareModal({ token, onClose }: InviteShareModalProps) {
  const [tab, setTab] = useState<'create' | 'history'>('create');
  const [loading, setLoading] = useState(false);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [revokingCode, setRevokingCode] = useState<string | null>(null);
  const [invite, setInvite] = useState<InviteRecord | null>(null);
  const [history, setHistory] = useState<InviteRecord[]>([]);
  const [expiresInHours, setExpiresInHours] = useState(24);
  const [maxUses, setMaxUses] = useState(1);
  const [error, setError] = useState<string | null>(null);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  const loadHistory = useCallback(async () => {
    setHistoryLoading(true);
    try {
      const res = await fetch('/api/invites/mine?includeHistory=1', {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!res.ok) return;
      const data = await res.json();
      if (Array.isArray(data.invites)) {
        setHistory(data.invites as InviteRecord[]);
      }
    } catch {
      // ignore fetch error
    } finally {
      setHistoryLoading(false);
    }
  }, [token]);

  useEffect(() => {
    void loadHistory();
  }, [loadHistory]);

  const markCopied = (key: string) => {
    setCopiedKey(key);
    window.setTimeout(() => setCopiedKey((prev) => (prev === key ? null : prev)), 2200);
  };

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
        body: JSON.stringify({ expiresInHours, maxUses }),
      });
      const data = await res.json();
      if (!res.ok) {
        setError(data?.error || 'Gagal membuat tautan undangan');
        return;
      }
      setInvite(data as InviteRecord);
      void loadHistory();
    } catch {
      setError('Gagal menghubungi server.');
    } finally {
      setLoading(false);
    }
  };

  const handleRevoke = async (code: string) => {
    setRevokingCode(code);
    try {
      const res = await fetch(`/api/invites/${encodeURIComponent(code)}`, {
        method: 'DELETE',
        headers: { Authorization: `Bearer ${token}` },
      });
      if (res.ok) {
        if (invite?.code === code) setInvite(null);
        await loadHistory();
      }
    } catch {
      setError('Gagal menghubungi server.');
    } finally {
      setRevokingCode(null);
    }
  };

  const handleShare = async (item: InviteRecord) => {
    if (typeof navigator.share === 'function') {
      try {
        await navigator.share({
          title: 'Undangan NEXUS Agent',
          text: `Buka tautan ini di HP target untuk mengunduh & menghubungkan NEXUS Agent otomatis ke akun ${item.ownerName} (kode: ${item.code})`,
          url: item.joinUrl,
        });
        return;
      } catch {
        // fallback to copy
      }
    }
    if (await copyText(item.joinUrl)) {
      markCopied(`link:${item.code}`);
    }
  };

  const activeCount = history.filter((h) => h.status === 'active').length;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/65 backdrop-blur-md">
      <div className="w-full max-w-lg glass-panel rounded-3xl border border-white/25 p-5 sm:p-6 space-y-4 shadow-2xl max-h-[88vh] flex flex-col">
        <div className="flex items-start justify-between gap-3 shrink-0">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-2xl bg-cyan-400/20 border border-cyan-300/35 flex items-center justify-center shrink-0">
              <Link2 className="w-4 h-4 text-cyan-200" />
            </div>
            <div>
              <h2 className="text-sm sm:text-base font-bold text-white">
                Kelola Tautan Undangan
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

        {/* Tab switch */}
        <div className="grid grid-cols-2 gap-1.5 p-1 rounded-2xl bg-white/[0.06] border border-white/10 shrink-0">
          <button
            type="button"
            onClick={() => setTab('create')}
            className={`py-2 px-3 rounded-xl text-xs font-semibold transition cursor-pointer ${
              tab === 'create' ? 'bg-cyan-400/25 text-white border border-cyan-300/35' : 'text-zinc-300 hover:text-white'
            }`}
          >
            Buat Tautan
          </button>
          <button
            type="button"
            onClick={() => {
              setTab('history');
              void loadHistory();
            }}
            className={`py-2 px-3 rounded-xl text-xs font-semibold transition cursor-pointer ${
              tab === 'history' ? 'bg-cyan-400/25 text-white border border-cyan-300/35' : 'text-zinc-300 hover:text-white'
            }`}
          >
            Riwayat ({activeCount} Aktif)
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-rose-500/15 border border-rose-400/30 px-3.5 py-2.5 text-xs text-rose-100 shrink-0">
            {error}
          </div>
        )}

        {tab === 'create' ? (
          <div className="space-y-3.5 overflow-y-auto pr-0.5">
            {/* Options */}
            <div className="grid grid-cols-2 gap-2.5">
              <div className="space-y-1.5">
                <label className="text-[11px] text-zinc-300 font-medium block">Masa Berlaku</label>
                <div className="flex flex-wrap gap-1.5">
                  {[
                    { label: '1 Jam', value: 1 },
                    { label: '24 Jam', value: 24 },
                    { label: '7 Hari', value: 168 },
                  ].map((opt) => (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => setExpiresInHours(opt.value)}
                      className={`px-2.5 py-1 rounded-xl text-[11px] font-semibold border transition cursor-pointer ${
                        expiresInHours === opt.value
                          ? 'bg-cyan-400/25 border-cyan-300/45 text-cyan-100'
                          : 'bg-white/[0.05] border-white/10 text-zinc-300 hover:text-white'
                      }`}
                    >
                      {opt.label}
                    </button>
                  ))}
                </div>
              </div>
              <div className="space-y-1.5">
                <label className="text-[11px] text-zinc-300 font-medium block">Batas Pakai</label>
                <div className="flex flex-wrap gap-1.5">
                  {[1, 5, 10].map((val) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => setMaxUses(val)}
                      className={`px-2.5 py-1 rounded-xl text-[11px] font-semibold border transition cursor-pointer ${
                        maxUses === val
                          ? 'bg-cyan-400/25 border-cyan-300/45 text-cyan-100'
                          : 'bg-white/[0.05] border-white/10 text-zinc-300 hover:text-white'
                      }`}
                    >
                      {val}x
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {!invite ? (
              <button
                type="button"
                onClick={() => void handleCreate()}
                disabled={loading}
                className="w-full py-3 rounded-2xl nexus-cta-primary text-xs sm:text-sm font-semibold flex items-center justify-center gap-2 cursor-pointer disabled:opacity-60"
              >
                {loading ? <Loader2 className="w-4 h-4 animate-spin" /> : <Link2 className="w-4 h-4" />}
                <span>{loading ? 'Membuat Tautan...' : 'Buat Tautan Undangan'}</span>
              </button>
            ) : (
              <div className="space-y-3">
                <div className="rounded-2xl bg-white/[0.06] border border-white/15 p-3.5 space-y-2">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] uppercase tracking-wider text-cyan-300 font-semibold">
                      Kode ({invite.usedCount}/{invite.maxUses} pakai)
                    </span>
                    <span className="font-mono text-sm font-bold text-white tracking-wider">
                      {invite.code}
                    </span>
                  </div>
                  <div className="text-[11px] font-mono text-zinc-300 break-all bg-black/25 rounded-xl px-2.5 py-2 border border-white/10">
                    {invite.joinUrl}
                  </div>
                  <div className="text-[11px] text-zinc-400">
                    Berlaku sampai {formatExpiryShort(invite.expiresAt)}
                  </div>
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() => void handleShare(invite)}
                    className="py-2.5 px-3 rounded-2xl nexus-cta-primary text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <Share2 className="w-3.5 h-3.5" />
                    <span>Bagikan Link</span>
                  </button>
                  <button
                    type="button"
                    onClick={async () => {
                      if (await copyText(invite.joinUrl)) markCopied(`link:${invite.code}`);
                    }}
                    className="py-2.5 px-3 rounded-2xl glass-interactive text-xs font-semibold text-white flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    {copiedKey === `link:${invite.code}` ? <Check className="w-3.5 h-3.5 text-emerald-300" /> : <Copy className="w-3.5 h-3.5" />}
                    <span>{copiedKey === `link:${invite.code}` ? 'Tersalin!' : 'Salin Link'}</span>
                  </button>
                </div>

                <div className="flex items-center justify-between gap-2 pt-1">
                  <button
                    type="button"
                    onClick={async () => {
                      if (await copyText(invite.clipboardPayload)) markCopied(`code:${invite.code}`);
                    }}
                    className="text-[11px] text-cyan-200 hover:text-cyan-100 inline-flex items-center gap-1 cursor-pointer"
                  >
                    {copiedKey === `code:${invite.code}` ? <Check className="w-3 h-3 text-emerald-300" /> : <Copy className="w-3 h-3" />}
                    <span>{copiedKey === `code:${invite.code}` ? 'Kode tersalin!' : 'Salin kode cadangan'}</span>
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
        ) : (
          <div className="space-y-2.5 overflow-y-auto pr-0.5 flex-1 min-h-[160px]">
            {historyLoading ? (
              <div className="py-10 flex items-center justify-center gap-2 text-xs text-zinc-300">
                <Loader2 className="w-4 h-4 animate-spin text-cyan-300" />
                <span>Memuat riwayat tautan...</span>
              </div>
            ) : history.length === 0 ? (
              <div className="py-10 text-center text-xs text-zinc-400">
                Belum ada tautan undangan yang dibuat.
              </div>
            ) : (
              history.map((item) => {
                const badge = statusBadge(item.status);
                return (
                  <div
                    key={item.code}
                    className="rounded-2xl bg-white/[0.05] border border-white/12 p-3 space-y-2"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono text-xs font-bold text-white tracking-wider">
                        {item.code}
                      </span>
                      <span className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border ${badge.cls}`}>
                        {badge.label}
                      </span>
                    </div>
                    <div className="flex items-center justify-between text-[11px] text-zinc-300">
                      <span>Terpakai {item.usedCount}/{item.maxUses}x</span>
                      <span>Batas {formatExpiryShort(item.expiresAt)}</span>
                    </div>
                    {item.status === 'active' && (
                      <div className="flex items-center gap-2 pt-0.5">
                        <button
                          type="button"
                          onClick={async () => {
                            if (await copyText(item.joinUrl)) markCopied(`h:${item.code}`);
                          }}
                          className="px-2.5 py-1 rounded-xl bg-white/10 hover:bg-white/18 text-[11px] font-medium text-white inline-flex items-center gap-1 cursor-pointer"
                        >
                          {copiedKey === `h:${item.code}` ? <Check className="w-3 h-3 text-emerald-300" /> : <Copy className="w-3 h-3" />}
                          <span>{copiedKey === `h:${item.code}` ? 'Tersalin' : 'Salin Link'}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => void handleShare(item)}
                          className="px-2.5 py-1 rounded-xl bg-cyan-400/18 hover:bg-cyan-400/28 text-[11px] font-medium text-cyan-100 inline-flex items-center gap-1 cursor-pointer"
                        >
                          <Share2 className="w-3 h-3" />
                          <span>Bagikan</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => void handleRevoke(item.code)}
                          disabled={revokingCode === item.code}
                          className="ml-auto px-2.5 py-1 rounded-xl bg-rose-500/15 hover:bg-rose-500/25 text-[11px] font-medium text-rose-200 inline-flex items-center gap-1 cursor-pointer disabled:opacity-50"
                        >
                          <Trash2 className="w-3 h-3" />
                          <span>{revokingCode === item.code ? '...' : 'Cabut'}</span>
                        </button>
                      </div>
                    )}
                  </div>
                );
              })
            )}
          </div>
        )}
      </div>
    </div>
  );
}
