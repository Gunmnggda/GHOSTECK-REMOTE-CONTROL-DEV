import React, { useCallback, useEffect, useState } from 'react';
import {
  BellOff,
  BellRing,
  Clock,
  ExternalLink,
  Eye,
  EyeOff,
  Lock,
  LockOpen,
  MapPin,
  Megaphone,
  RefreshCw,
  Smartphone,
  X,
} from 'lucide-react';
import type { DeviceTelemetry, LocationHistoryPoint } from '../types/nexus';

interface DeviceAdvancedControlsProps {
  token: string;
  devices: DeviceTelemetry[];
  onRefreshAll: () => void;
}

interface LocationHistoryResponse {
  days: number;
  points: LocationHistoryPoint[];
  totalPoints: number;
  totalDistanceKm: number;
}

interface UsageDayRecord {
  date: string;
  screenMinutes: number;
  hourlyMinutes: number[];
  topApps: { packageName: string; name: string; minutes: number }[];
  updatedAt: string;
}

interface UsageReportResponse {
  today: UsageDayRecord;
  yesterday: UsageDayRecord | null;
  deltaMinutes: number;
  deltaPercent: number | null;
  weeklyTotalMinutes: number;
  dailySeries: UsageDayRecord[];
  topAppsToday: { packageName: string; name: string; minutes: number }[];
  weeklyTopApps: { packageName: string; name: string; minutes: number }[];
  peakHour: number | null;
}

function formatDuration(minutes: number): string {
  const safe = Math.max(0, Math.round(minutes || 0));
  const h = Math.floor(safe / 60);
  const m = safe % 60;
  return h > 0 ? `${h}j ${m}m` : `${m}m`;
}

export const DeviceAdvancedControls: React.FC<DeviceAdvancedControlsProps> = ({
  token,
  devices,
  onRefreshAll,
}) => {
  const [selectedDeviceId, setSelectedDeviceId] = useState<string>('');
  const [feedback, setFeedback] = useState<{ kind: 'ok' | 'err'; text: string } | null>(null);
  const [busyAction, setBusyAction] = useState<string | null>(null);

  // Fullscreen message form
  const [msgTitle, setMsgTitle] = useState('Pesan Penting');
  const [msgBody, setMsgBody] = useState('');
  const [durationMinutes, setDurationMinutes] = useState<number>(0);
  const [customMinutesText, setCustomMinutesText] = useState<string>('');

  // Custom numeric PIN lock form
  const [lockTitle, setLockTitle] = useState('Perangkat Terkunci');
  const [lockMessage, setLockMessage] = useState('Masukkan PIN untuk melanjutkan.');
  const [lockPassword, setLockPassword] = useState('');
  const [showLockPassword, setShowLockPassword] = useState(false);

  // Location history (#3)
  const [historyDays, setHistoryDays] = useState<1 | 3 | 7>(1);
  const [locationData, setLocationData] = useState<LocationHistoryResponse | null>(null);
  const [loadingLocation, setLoadingLocation] = useState(false);

  // Usage report (#4)
  const [usageReport, setUsageReport] = useState<UsageReportResponse | null>(null);
  const [loadingUsage, setLoadingUsage] = useState(false);

  useEffect(() => {
    if (!devices.length) {
      setSelectedDeviceId('');
      return;
    }
    if (!selectedDeviceId || !devices.some((d) => d.id === selectedDeviceId)) {
      setSelectedDeviceId(devices[0].id);
    }
  }, [devices, selectedDeviceId]);

  const activeDevice = devices.find((d) => d.id === selectedDeviceId) || null;

  const fetchLocationHistory = useCallback(
    async (deviceId: string, days: 1 | 3 | 7) => {
      setLoadingLocation(true);
      try {
        const res = await fetch(`/api/devices/${encodeURIComponent(deviceId)}/location-history?days=${days}`, {
          headers: { Authorization: `Bearer ${token}` },
        });
        if (res.ok) {
          const data: LocationHistoryResponse = await res.json();
          setLocationData(data);
        } else {
          setLocationData(null);
        }
      } catch {
        setLocationData(null);
      } finally {
        setLoadingLocation(false);
      }
    },
    [token]
  );

  const fetchUsageReport = useCallback(
    async (deviceId: string) => {
      setLoadingUsage(true);
      try {
        const res = await fetch(`/api/devices/${encodeURIComponent(deviceId)}/usage-report?days=7`, {
          headers: { Authorization: `Bearer ${token}` },
        });
        if (res.ok) {
          const data: UsageReportResponse = await res.json();
          setUsageReport(data);
        } else {
          setUsageReport(null);
        }
      } catch {
        setUsageReport(null);
      } finally {
        setLoadingUsage(false);
      }
    },
    [token]
  );

  useEffect(() => {
    if (!activeDevice) {
      setLocationData(null);
      setUsageReport(null);
      return;
    }
    void fetchLocationHistory(activeDevice.id, historyDays);
    void fetchUsageReport(activeDevice.id);
  }, [activeDevice, historyDays, fetchLocationHistory, fetchUsageReport]);

  const sendCommand = async (action: 'FIND_ALARM_ON' | 'FIND_ALARM_OFF') => {
    if (!activeDevice) return;
    setBusyAction(action);
    setFeedback(null);
    try {
      const res = await fetch(`/api/devices/${encodeURIComponent(activeDevice.id)}/command`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          action,
          ...(action === 'FIND_ALARM_ON' ? { durationSeconds: 120 } : {}),
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFeedback({ kind: 'err', text: data.error || 'Gagal mengirim perintah alarm.' });
      } else {
        setFeedback({
          kind: 'ok',
          text:
            action === 'FIND_ALARM_ON'
              ? 'Alarm darurat & kedip senter dikirim ke HP target.'
              : 'Perintah mematikan alarm dikirim ke HP target.',
        });
        onRefreshAll();
      }
    } catch {
      setFeedback({ kind: 'err', text: 'Tidak dapat terhubung ke server.' });
    } finally {
      setBusyAction(null);
    }
  };

  const handleSendMessage = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeDevice || !msgBody.trim()) return;
    setBusyAction('SEND_MSG');
    setFeedback(null);
    try {
      const res = await fetch(`/api/devices/${encodeURIComponent(activeDevice.id)}/message`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          title: msgTitle.trim() || 'Pesan Penting',
          body: msgBody.trim(),
          durationMinutes,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFeedback({ kind: 'err', text: data.error || 'Gagal mengirim pesan fullscreen.' });
      } else {
        setMsgBody('');
        setFeedback({
          kind: 'ok',
          text:
            durationMinutes > 0
              ? `Pesan fullscreen ditampilkan selama ${durationMinutes} menit.`
              : 'Pesan fullscreen aktif dalam mode manual sampai dimatikan.',
        });
        onRefreshAll();
      }
    } catch {
      setFeedback({ kind: 'err', text: 'Tidak dapat terhubung ke server.' });
    } finally {
      setBusyAction(null);
    }
  };

  const handleDismissMessage = async () => {
    if (!activeDevice) return;
    setBusyAction('DISMISS_MSG');
    setFeedback(null);
    try {
      const res = await fetch(`/api/devices/${encodeURIComponent(activeDevice.id)}/message/dismiss`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFeedback({ kind: 'err', text: data.error || 'Gagal mematikan pesan fullscreen.' });
      } else {
        setFeedback({ kind: 'ok', text: 'Pesan fullscreen dimatikan dari jarak jauh.' });
        onRefreshAll();
      }
    } catch {
      setFeedback({ kind: 'err', text: 'Tidak dapat terhubung ke server.' });
    } finally {
      setBusyAction(null);
    }
  };

  const handleActivateCustomLock = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeDevice) return;
    const pwd = lockPassword.trim();
    if (!/^\d{4,8}$/.test(pwd)) {
      setFeedback({ kind: 'err', text: 'PIN custom harus berupa angka 4 hingga 8 digit.' });
      return;
    }
    setBusyAction('LOCK_CUSTOM');
    setFeedback(null);
    try {
      const res = await fetch(`/api/devices/${encodeURIComponent(activeDevice.id)}/custom-lock`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          password: pwd,
          title: lockTitle.trim() || 'Perangkat Terkunci',
          message: lockMessage.trim() || 'Masukkan PIN untuk melanjutkan.',
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFeedback({ kind: 'err', text: data.error || 'Gagal mengunci perangkat dengan password custom.' });
      } else {
        setLockPassword('');
        setFeedback({
          kind: 'ok',
          text: data.delivered
            ? 'Kunci layar password custom aktif di HP target.'
            : 'Kunci password custom disimpan dan akan aktif otomatis saat HP target terhubung.',
        });
        onRefreshAll();
      }
    } catch {
      setFeedback({ kind: 'err', text: 'Tidak dapat terhubung ke server.' });
    } finally {
      setBusyAction(null);
    }
  };

  const handleDismissCustomLock = async () => {
    if (!activeDevice) return;
    setBusyAction('DISMISS_CUSTOM_LOCK');
    setFeedback(null);
    try {
      const res = await fetch(`/api/devices/${encodeURIComponent(activeDevice.id)}/custom-lock/dismiss`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFeedback({ kind: 'err', text: data.error || 'Gagal membuka kunci password custom.' });
      } else {
        setFeedback({ kind: 'ok', text: 'Kunci password custom dimatikan dari jarak jauh.' });
        onRefreshAll();
      }
    } catch {
      setFeedback({ kind: 'err', text: 'Tidak dapat terhubung ke server.' });
    } finally {
      setBusyAction(null);
    }
  };

  if (!devices.length) {
    return null;
  }

  const maxDayMins = Math.max(1, ...(usageReport?.dailySeries || []).map((d) => d.screenMinutes || 0));
  const maxTopAppMins = Math.max(1, ...(usageReport?.topAppsToday || []).map((a) => a.minutes || 0));
  const todayMins = usageReport?.today?.screenMinutes ?? 0;
  const yesterdayMins = usageReport?.yesterday?.screenMinutes ?? 0;
  const pairMaxMins = Math.max(1, todayMins, yesterdayMins);

  return (
    <section className="glass-panel p-5 sm:p-6 space-y-5">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <Smartphone className="w-5 h-5 text-white" />
          <div>
            <h3 className="text-sm font-semibold text-white">
              Kendali Lanjutan, Pesan Layar, Rute & Penggunaan
            </h3>
            <p className="text-xs text-zinc-300/80">
              Mode Cari HP & alarm, pesan fullscreen manual/timer, riwayat rute 7 hari, dan laporan penggunaan.
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <select
            value={selectedDeviceId}
            onChange={(e) => setSelectedDeviceId(e.target.value)}
            className="px-3 py-1.5 rounded-full glass-input text-xs text-white"
          >
            {devices.map((d) => (
              <option key={d.id} value={d.id} className="bg-zinc-900">
                {d.name} ({d.online ? 'Online' : 'Offline'})
              </option>
            ))}
          </select>
          <button
            type="button"
            onClick={() => {
              if (!activeDevice) return;
              void fetchLocationHistory(activeDevice.id, historyDays);
              void fetchUsageReport(activeDevice.id);
              onRefreshAll();
            }}
            className="p-2 rounded-full glass-interactive text-white cursor-pointer"
            title="Segarkan data perangkat"
          >
            <RefreshCw className="w-3.5 h-3.5" />
          </button>
        </div>
      </div>

      {feedback && (
        <div
          className={`px-4 py-2.5 rounded-xl text-xs border ${
            feedback.kind === 'ok'
              ? 'bg-emerald-500/15 border-emerald-400/40 text-emerald-200'
              : 'bg-rose-500/15 border-rose-400/40 text-rose-200'
          }`}
        >
          {feedback.text}
        </div>
      )}

      {activeDevice && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          {/* #5 Cari HP & Alarm + #2 Pesan Fullscreen */}
          <div className="space-y-4">
            {/* #5 Cari HP & Alarm Kencang */}
            <div className="p-4 rounded-2xl bg-white/[0.04] border border-white/12 space-y-3">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  {activeDevice.alarmActive ? (
                    <BellRing className="w-4 h-4 text-rose-400" />
                  ) : (
                    <BellOff className="w-4 h-4 text-amber-300" />
                  )}
                  <div>
                    <div className="text-xs font-semibold text-white">Cari HP & Alarm Kencang</div>
                    <div className="text-[11px] text-zinc-400">
                      {activeDevice.alarmActive
                        ? 'Alarm & kedip senter sedang aktif di HP target.'
                        : 'Bunyikan alarm maksimal (tembus senyap) & kedipkan senter.'}
                    </div>
                  </div>
                </div>
              </div>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  disabled={!activeDevice.online || busyAction !== null || Boolean(activeDevice.alarmActive)}
                  onClick={() => void sendCommand('FIND_ALARM_ON')}
                  className="px-3 py-2 rounded-xl bg-rose-500/85 hover:bg-rose-400 disabled:opacity-45 text-xs font-semibold text-white inline-flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <BellRing className="w-3.5 h-3.5" />
                  <span>Bunyikan Alarm</span>
                </button>
                <button
                  type="button"
                  disabled={!activeDevice.online || busyAction !== null}
                  onClick={() => void sendCommand('FIND_ALARM_OFF')}
                  className="px-3 py-2 rounded-xl glass-interactive disabled:opacity-45 text-xs font-medium text-white inline-flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <BellOff className="w-3.5 h-3.5" />
                  <span>Matikan Alarm</span>
                </button>
              </div>
            </div>

            {/* #2 Pesan Fullscreen Layar Instan */}
            <div className="p-4 rounded-2xl bg-white/[0.04] border border-white/12 space-y-3">
              <div className="flex items-center gap-2">
                <Megaphone className="w-4 h-4 text-cyan-300" />
                <div>
                  <div className="text-xs font-semibold text-white">Pesan Fullscreen Layar Instan</div>
                  <div className="text-[11px] text-zinc-400">
                    Tampil penuh di layar HP target; matikan manual atau dengan timer.
                  </div>
                </div>
              </div>

              {activeDevice.activeMessage && (
                <div className="p-3 rounded-xl bg-rose-500/15 border border-rose-400/40 space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="text-xs font-semibold text-rose-200">
                        Aktif: {activeDevice.activeMessage.title}
                      </div>
                      <div className="text-[11px] text-zinc-200 mt-0.5 break-words">
                        {activeDevice.activeMessage.body}
                      </div>
                      <div className="text-[10px] text-rose-300/90 mt-1">
                        {activeDevice.activeMessage.durationMinutes > 0 && activeDevice.activeMessage.endsAt
                          ? `Mati otomatis: ${new Date(activeDevice.activeMessage.endsAt).toLocaleString('id-ID')}`
                          : 'Mode Manual (sampai dimatikan)'}
                      </div>
                    </div>
                  </div>
                  <button
                    type="button"
                    disabled={!activeDevice.online || busyAction !== null}
                    onClick={() => void handleDismissMessage()}
                    className="w-full px-3 py-1.5 rounded-lg bg-rose-500 hover:bg-rose-400 disabled:opacity-50 text-xs font-semibold text-white inline-flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <X className="w-3.5 h-3.5" />
                    <span>Matikan Pesan Sekarang</span>
                  </button>
                </div>
              )}

              <form onSubmit={handleSendMessage} className="space-y-2.5">
                <input
                  type="text"
                  value={msgTitle}
                  maxLength={80}
                  onChange={(e) => setMsgTitle(e.target.value)}
                  placeholder="Judul pesan"
                  className="w-full px-3 py-2 rounded-xl glass-input text-xs text-white placeholder:text-zinc-400"
                />
                <textarea
                  value={msgBody}
                  maxLength={600}
                  rows={3}
                  onChange={(e) => setMsgBody(e.target.value)}
                  placeholder="Tulis isi pesan fullscreen yang akan tampil di layar HP target..."
                  className="w-full px-3 py-2 rounded-xl glass-input text-xs text-white placeholder:text-zinc-400 resize-none"
                />
                <div className="grid grid-cols-5 gap-1.5">
                  {[
                    { value: 0, label: 'Manual' },
                    { value: 1, label: '1m' },
                    { value: 5, label: '5m' },
                    { value: 15, label: '15m' },
                    { value: 60, label: '60m' },
                  ].map((opt) => (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => {
                        setDurationMinutes(opt.value);
                        setCustomMinutesText(opt.value > 0 ? String(opt.value) : '');
                      }}
                      className={`py-1.5 rounded-lg text-[11px] font-medium cursor-pointer border transition ${
                        durationMinutes === opt.value
                          ? 'bg-cyan-400/90 text-zinc-950 border-cyan-300 font-bold'
                          : 'bg-white/[0.04] text-zinc-200 border-white/15 hover:bg-white/[0.08]'
                      }`}
                    >
                      {opt.label}
                    </button>
                  ))}
                </div>
                <div className="flex items-center gap-2">
                  <input
                    type="number"
                    min={1}
                    max={10080}
                    value={customMinutesText}
                    onChange={(e) => {
                      const raw = e.target.value.replace(/\D/g, '').slice(0, 5);
                      setCustomMinutesText(raw);
                      const parsed = Number(raw);
                      if (Number.isFinite(parsed) && parsed > 0) {
                        setDurationMinutes(Math.min(parsed, 10080));
                      } else if (!raw) {
                        setDurationMinutes(0);
                      }
                    }}
                    placeholder="Durasi custom (menit, mis. 1, 3, 45, 120)"
                    className="flex-1 px-3 py-2 rounded-xl glass-input text-xs text-white placeholder:text-zinc-400"
                  />
                  <span className="text-[11px] text-zinc-300 shrink-0">
                    {durationMinutes > 0 ? `${durationMinutes} mnt` : 'Manual'}
                  </span>
                </div>
                <button
                  type="submit"
                  disabled={!activeDevice.online || !msgBody.trim() || busyAction !== null}
                  className="w-full px-3 py-2 rounded-xl nexus-cta-primary disabled:opacity-45 text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <Megaphone className="w-3.5 h-3.5" />
                  <span>Tampilkan Fullscreen</span>
                </button>
              </form>
            </div>

            {/* #6 Kunci HP Target dengan PIN Angka Custom */}
            <div className="p-4 rounded-2xl bg-white/[0.04] border border-white/12 space-y-3">
              <div className="flex items-center gap-2">
                <Lock className="w-4 h-4 text-emerald-300" />
                <div>
                  <div className="text-xs font-semibold text-white">Kunci HP dengan PIN Angka Custom</div>
                  <div className="text-[11px] text-zinc-400">
                    Blokir penuh layar HP target dengan keypad angka PIN. Bisa dibuka dengan PIN atau dimatikan dari sini.
                  </div>
                </div>
              </div>

              {activeDevice.customLock?.active && (
                <div className="p-3 rounded-xl bg-emerald-500/15 border border-emerald-400/40 space-y-2">
                  <div>
                    <div className="text-xs font-semibold text-emerald-200">
                      Terkunci: {activeDevice.customLock.title} ({activeDevice.customLock.pinLength || 4} digit PIN)
                    </div>
                    <div className="text-[11px] text-zinc-200 mt-0.5 break-words">
                      {activeDevice.customLock.message}
                    </div>
                    <div className="text-[10px] text-emerald-300/90 mt-1">
                      Aktif sejak {new Date(activeDevice.customLock.startedAt).toLocaleString('id-ID')}
                    </div>
                  </div>
                  <button
                    type="button"
                    disabled={busyAction !== null}
                    onClick={() => void handleDismissCustomLock()}
                    className="w-full px-3 py-1.5 rounded-lg bg-emerald-500 hover:bg-emerald-400 disabled:opacity-50 text-xs font-semibold text-zinc-950 inline-flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <LockOpen className="w-3.5 h-3.5" />
                    <span>Matikan Kunci PIN (Buka Sekarang)</span>
                  </button>
                </div>
              )}

              <form onSubmit={handleActivateCustomLock} className="space-y-2.5">
                <input
                  type="text"
                  value={lockTitle}
                  maxLength={80}
                  onChange={(e) => setLockTitle(e.target.value)}
                  placeholder="Judul layar kunci (mis. PERANGKAT TERKUNCI)"
                  className="w-full px-3 py-2 rounded-xl glass-input text-xs text-white placeholder:text-zinc-400"
                />
                <input
                  type="text"
                  value={lockMessage}
                  maxLength={320}
                  onChange={(e) => setLockMessage(e.target.value)}
                  placeholder="Pesan instruksi di layar kunci"
                  className="w-full px-3 py-2 rounded-xl glass-input text-xs text-white placeholder:text-zinc-400"
                />
                <div className="relative">
                  <input
                    type={showLockPassword ? 'text' : 'password'}
                    inputMode="numeric"
                    pattern="[0-9]*"
                    value={lockPassword}
                    maxLength={8}
                    onChange={(e) => setLockPassword(e.target.value.replace(/\D/g, '').slice(0, 8))}
                    placeholder="PIN angka custom (4–8 digit, mis. 1234)"
                    className="w-full pl-3 pr-9 py-2 rounded-xl glass-input text-xs text-white placeholder:text-zinc-400 tracking-widest font-mono"
                  />
                  <button
                    type="button"
                    onClick={() => setShowLockPassword((v) => !v)}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 text-zinc-400 hover:text-white cursor-pointer"
                    aria-label={showLockPassword ? 'Sembunyikan PIN' : 'Lihat PIN'}
                  >
                    {showLockPassword ? <EyeOff className="w-3.5 h-3.5" /> : <Eye className="w-3.5 h-3.5" />}
                  </button>
                </div>
                <button
                  type="submit"
                  disabled={!activeDevice.online || !/^\d{4,8}$/.test(lockPassword.trim()) || busyAction !== null}
                  className="w-full px-3 py-2 rounded-xl bg-emerald-400 hover:bg-emerald-300 disabled:opacity-45 text-xs font-semibold text-zinc-950 inline-flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <Lock className="w-3.5 h-3.5" />
                  <span>Aktifkan Kunci PIN</span>
                </button>
              </form>
            </div>
          </div>

          {/* #3 Riwayat Lokasi & #4 Laporan Penggunaan */}
          <div className="space-y-4">
            {/* #3 Riwayat Lokasi & Rute Harian */}
            <div className="p-4 rounded-2xl bg-white/[0.04] border border-white/12 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <MapPin className="w-4 h-4 text-violet-300" />
                  <div>
                    <div className="text-xs font-semibold text-white">Riwayat Lokasi & Rute Harian</div>
                    <div className="text-[11px] text-zinc-400">
                      {loadingLocation
                        ? 'Memuat...'
                        : `${locationData?.totalPoints ?? 0} titik · ${(locationData?.totalDistanceKm ?? 0).toFixed(2)} km`}
                    </div>
                  </div>
                </div>
                <div className="flex items-center gap-1">
                  {([1, 3, 7] as const).map((d) => (
                    <button
                      key={d}
                      type="button"
                      onClick={() => setHistoryDays(d)}
                      className={`px-2.5 py-1 rounded-lg text-[11px] cursor-pointer border ${
                        historyDays === d
                          ? 'bg-violet-500/80 text-white border-violet-300/60 font-semibold'
                          : 'bg-white/[0.04] text-zinc-300 border-white/12'
                      }`}
                    >
                      {d}H
                    </button>
                  ))}
                </div>
              </div>

              {!locationData || locationData.points.length === 0 ? (
                <div className="text-xs text-zinc-400 py-2">
                  Belum ada titik lokasi tercatat pada {historyDays} hari terakhir.
                </div>
              ) : (
                <div className="max-h-48 overflow-y-auto divide-y divide-white/8 pr-1">
                  {locationData.points.slice(0, 20).map((pt, idx) => (
                    <div key={`${pt.timestamp}-${idx}`} className="py-2 flex items-center justify-between gap-2 text-[11px] tabular-nums">
                      <div className="min-w-0">
                        <div className="text-zinc-100 font-medium">
                          {new Date(pt.timestamp).toLocaleString('id-ID')}
                        </div>
                        <div className="text-zinc-400 font-mono">
                          {pt.latitude.toFixed(5)}, {pt.longitude.toFixed(5)}
                          {pt.accuracyMeters != null ? ` · ±${Math.round(pt.accuracyMeters)}m` : ''}
                        </div>
                      </div>
                      <a
                        href={`https://maps.google.com/?q=${pt.latitude},${pt.longitude}`}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="px-2 py-1 rounded-lg glass-interactive text-cyan-300 inline-flex items-center gap-1 shrink-0"
                      >
                        <span>Peta</span>
                        <ExternalLink className="w-3 h-3" />
                      </a>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* #4 Laporan Penggunaan Harian & Mingguan */}
            <div className="p-4 rounded-2xl bg-white/[0.04] border border-white/12 space-y-3">
              <div className="flex items-center gap-2">
                <Clock className="w-4 h-4 text-emerald-300" />
                <div>
                  <div className="text-xs font-semibold text-white">Laporan Penggunaan Harian & Mingguan</div>
                  <div className="text-[11px] text-zinc-400">
                    {loadingUsage ? 'Memuat statistik layar...' : 'Ringkasan waktu layar & aplikasi teratas'}
                  </div>
                </div>
              </div>

              {!usageReport || usageReport.dailySeries.length === 0 ? (
                <div className="text-xs text-amber-200/90 py-2">
                  Belum ada data penggunaan layar. Pastikan izin Akses Penggunaan aktif di HP Agen.
                </div>
              ) : (
                <div className="space-y-3 tabular-nums">
                  <div className="grid grid-cols-2 gap-2.5 text-xs">
                    <div className="p-2.5 rounded-xl bg-black/25 border border-white/10">
                      <div className="text-[10px] text-zinc-400">Hari Ini</div>
                      <div className="text-base font-semibold text-cyan-300">{formatDuration(todayMins)}</div>
                      <div className="text-[10px] text-zinc-400">
                        {usageReport.yesterday
                          ? usageReport.deltaMinutes > 0
                            ? `+${formatDuration(usageReport.deltaMinutes)} vs kemarin`
                            : usageReport.deltaMinutes < 0
                            ? `-${formatDuration(-usageReport.deltaMinutes)} vs kemarin`
                            : 'Sama dengan kemarin'
                          : 'Belum ada data kemarin'}
                      </div>
                    </div>
                    <div className="p-2.5 rounded-xl bg-black/25 border border-white/10">
                      <div className="text-[10px] text-zinc-400">Total 7 Hari</div>
                      <div className="text-base font-semibold text-white">
                        {formatDuration(usageReport.weeklyTotalMinutes)}
                      </div>
                      <div className="text-[10px] text-zinc-400">
                        {usageReport.peakHour != null
                          ? `Puncak: ${String(usageReport.peakHour).padStart(2, '0')}:00`
                          : 'Jam puncak belum ada'}
                      </div>
                    </div>
                  </div>

                  {usageReport.yesterday && (
                    <div className="space-y-1.5 text-[11px]">
                      <div className="flex items-center gap-2">
                        <span className="w-14 text-zinc-400">Hari ini</span>
                        <div className="flex-1 h-2 rounded-full bg-white/10 overflow-hidden">
                          <div
                            className="h-full bg-cyan-400 rounded-full"
                            style={{ width: `${Math.max(4, Math.round((todayMins / pairMaxMins) * 100))}%` }}
                          />
                        </div>
                        <span className="w-12 text-right text-zinc-200">{formatDuration(todayMins)}</span>
                      </div>
                      <div className="flex items-center gap-2">
                        <span className="w-14 text-zinc-400">Kemarin</span>
                        <div className="flex-1 h-2 rounded-full bg-white/10 overflow-hidden">
                          <div
                            className="h-full bg-violet-400 rounded-full"
                            style={{ width: `${Math.max(4, Math.round((yesterdayMins / pairMaxMins) * 100))}%` }}
                          />
                        </div>
                        <span className="w-12 text-right text-zinc-400">{formatDuration(yesterdayMins)}</span>
                      </div>
                    </div>
                  )}

                  <div className="flex items-end gap-1.5 h-20 pt-2">
                    {usageReport.dailySeries.map((day, idx) => {
                      const pct = Math.max(8, Math.round(((day.screenMinutes || 0) / maxDayMins) * 100));
                      const isToday = idx === usageReport.dailySeries.length - 1;
                      return (
                        <div key={day.date} className="flex-1 flex flex-col items-center gap-1 h-full justify-end">
                          <span className="text-[9px] text-zinc-400">{day.screenMinutes}m</span>
                          <div
                            className={`w-full max-w-[28px] rounded-t-md ${
                              isToday ? 'bg-cyan-400' : 'bg-blue-400/65'
                            }`}
                            style={{ height: `${pct * 0.65}%` }}
                          />
                          <span className="text-[9px] text-zinc-400">{day.date.slice(5)}</span>
                        </div>
                      );
                    })}
                  </div>

                  {usageReport.topAppsToday.length > 0 && (
                    <div className="space-y-1.5 pt-1 border-t border-white/10">
                      <div className="text-[11px] font-medium text-zinc-200">Aplikasi Teratas Hari Ini</div>
                      {usageReport.topAppsToday.slice(0, 5).map((app) => (
                        <div key={app.packageName} className="space-y-0.5 text-[11px]">
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-zinc-200 truncate">{app.name}</span>
                            <span className="text-emerald-300 font-medium shrink-0">
                              {formatDuration(app.minutes)}
                            </span>
                          </div>
                          <div className="h-1.5 rounded-full bg-white/10 overflow-hidden">
                            <div
                              className="h-full bg-emerald-400 rounded-full"
                              style={{
                                width: `${Math.max(5, Math.round((app.minutes / maxTopAppMins) * 100))}%`,
                              }}
                            />
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </section>
  );
};
