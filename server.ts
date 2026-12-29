import 'dotenv/config';
import express, { type NextFunction, type Request, type Response } from 'express';
import http from 'http';
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';
import { WebSocketServer, WebSocket } from 'ws';
import QRCode from 'qrcode';
import JSZip from 'jszip';

const PORT = Number(process.env.PORT || process.env.SERVER_PORT || 3000);
const ROOT_DIR = process.cwd();
const STORE_PATH = process.env.NEXUS_STORE_PATH
  ? path.resolve(process.env.NEXUS_STORE_PATH)
  : path.resolve(ROOT_DIR, 'data', 'nexus-store.json');
const DATA_DIR = path.dirname(STORE_PATH);
const NEXUS_PROJECT_DIR = path.resolve(ROOT_DIR, 'NEXUS-REMOTE');

const SYSTEM_CRITICAL_PACKAGES = new Set([
  'android',
  'com.android.systemui',
  'com.android.settings',
  'com.android.phone',
  'com.android.providers.settings',
  'com.android.launcher3',
  'com.nexusremote.agent',
]);

type ConnectionType = 'internet' | 'wifi-local';
type AppLockStatus = 'UNLOCKED' | 'LOCK_PENDING' | 'LOCKED_CONFIRMED' | 'LOCK_FAILED';
type AppLockMode = 'NONE' | 'ACCESSIBILITY_OVERLAY' | 'DEVICE_OWNER_SUSPEND';

interface TargetAppInfo {
  packageName: string;
  name: string;
  category: string;
  version: string;
  isSystemCritical: boolean;
  locked: boolean;
  lockStatus: AppLockStatus;
  lockMode: AppLockMode;
  lockError: string | null;
  desiredLocked?: boolean;
  lockedAt: string | null;
  lockedBy: string | null;
  iconKey: string;
}

interface TelemetryHistoryPoint {
  timestamp: number;
  batteryLevel: number;
  isCharging: boolean;
  storageUsedGb: number;
  storageTotalGb: number;
  storagePercent: number;
  ramUsedMb: number;
  ramTotalMb: number;
  ramPercent: number;
  online: boolean;
  networkType: string;
}

interface DeviceLocationInfo {
  latitude: number;
  longitude: number;
  accuracyMeters: number | null;
  altitude: number | null;
  speedMps: number | null;
  bearing: number | null;
  provider: string | null;
  updatedAt: string;
}

interface LocationHistoryPoint {
  latitude: number;
  longitude: number;
  accuracyMeters: number | null;
  timestamp: string;
}

interface GeofenceZone {
  id: string;
  deviceId: string;
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number;
  enabled: boolean;
  alertOnEnter: boolean;
  alertOnExit: boolean;
  lastStatus: 'INSIDE' | 'OUTSIDE' | 'UNKNOWN';
  lastTriggeredAt: string | null;
  createdAt: string;
}

interface AppScheduleRule {
  id: string;
  name: string;
  startTime: string; // HH:MM
  endTime: string;   // HH:MM
  days: number[];    // 0=Sun..6=Sat
  packages: string[];
  enabled: boolean;
}

interface AppDailyLimitRule {
  packageName: string;
  dailyLimitMinutes: number;
  enabled: boolean;
}

interface FocusModeState {
  active: boolean;
  startedAt: string | null;
  endsAt: string | null;
  packages: string[];
  previousDesiredLocked: string[];
}

interface StoredDevice {
  id: string;
  name: string;
  groupLabel?: string | null;
  avatarKey?: string | null;
  model: string;
  manufacturer: string;
  androidVersion: string;
  sdkVersion: number;
  uptimeMs: number;
  agentVersion: string;
  connectionType: ConnectionType;
  batteryLevel: number;
  isCharging: boolean;
  batteryHealth: string;
  batteryTempC: number;
  chargingSource: string;
  networkType: 'Wi-Fi' | '5G' | 'LTE' | 'Seluler' | 'Terhubung' | 'Offline' | 'Terputus';
  networkName: string;
  wifiConnected: boolean;
  mobileDataActive: boolean;
  signalStrengthLevel: number | null;
  networkAvailable: boolean;
  storageUsedGb: number;
  storageTotalGb: number;
  storageAvailableGb: number;
  ramTotalMb: number;
  ramAvailableMb: number;
  ramUsedMb: number;
  flashlightOn: boolean;
  volumeLevel: number;
  isMuted: boolean;
  screenLocked: boolean;
  isDeviceOwner: boolean;
  hasAccessibilityPermission: boolean;
  hasOverlayPermission: boolean;
  hasAdminPermission: boolean;
  hasLocationPermission?: boolean;
  hasBackgroundLocationPermission?: boolean;
  gpsEnabled?: boolean;
  location?: DeviceLocationInfo | null;
  locationHistory?: LocationHistoryPoint[];
  geofences?: GeofenceZone[];
  appLockerActive: boolean;
  enforcementMode: string;
  accessibilityStatusReason: string | null;
  emergencyPinSalt: string | null;
  emergencyPinHash: string | null;
  emergencyPinPbkdf2Salt?: string | null;
  emergencyPinPbkdf2Hash?: string | null;
  pinFailedAttempts: number;
  pinLockoutUntil: number | null;
  activeForegroundApp: string | null;
  lastConnectedAt: string | null;
  lastSyncAt: string | null;
  lastHeartbeatAt: string | null;
  monitoringHistory: TelemetryHistoryPoint[];
  agentTokenHash: string;
  pairedAt: string;
  lastSeenAt: string;
  reconnectRequestedAt?: string | null;
  revoked: boolean;
  ownerUserId?: string | null;
  appSchedules?: AppScheduleRule[];
  appDailyLimits?: AppDailyLimitRule[];
  focusMode?: FocusModeState | null;
  lastLowBatteryAlertAt?: number | null;
  lastGpsOffAlertAt?: number | null;
  lastOfflineAlertAt?: number | null;
  alarmActive?: boolean;
  activeMessage?: {
    id: string;
    title: string;
    body: string;
    durationMinutes: number;
    startedAt: string;
    endsAt: string | null;
    sentBy: string;
  } | null;
  customLock?: {
    active: boolean;
    id: string;
    title: string;
    message: string;
    startedAt: string;
    lockedBy: string;
    pinLength: number;
    pbkdf2Salt: string;
    pbkdf2Hash: string;
  } | null;
  usageDays?: {
    date: string;
    screenMinutes: number;
    hourlyMinutes: number[];
    topApps: { packageName: string; name: string; minutes: number }[];
    updatedAt: string;
  }[];
  apps: TargetAppInfo[];
}

interface UserAccount {
  id: string;
  name: string;
  role: 'admin' | 'operator' | 'member';
  salt: string;
  hash: string;
  createdAt: string;
  lastLoginAt: string | null;
  registeredVia?: 'admin' | 'apk';
}

interface StoredSession {
  id: string;
  tokenHash: string;
  role: 'controller' | 'agent';
  label: string;
  userId?: string | null;
  userRole?: 'admin' | 'operator' | 'member' | null;
  deviceId: string | null;
  ip: string;
  createdAt: string;
  lastSeenAt: string;
  expiresAt: string;
  revoked: boolean;
}

interface AuditLogEntry {
  id: string;
  timestamp: string;
  actorType: 'controller' | 'agent' | 'owner_pin' | 'system';
  actorLabel: string;
  deviceId: string | null;
  deviceName: string | null;
  action: string;
  target: string;
  status: 'success' | 'blocked' | 'denied';
  details: string;
}

interface WispbyteExportSnapshot {
  filesHash: string;
  exportedAt: string;
  backendVersion: string;
  fileHashes: Record<string, string>;
  distAssetHashes?: Record<string, string>;
  acknowledgedRemoteHash?: string | null;
  acknowledgedRemoteVersion?: string | null;
}

interface DeviceInviteRecord {
  code: string;
  ownerUserId: string;
  ownerName: string;
  createdAt: string;
  expiresAt: string;
  maxUses: number;
  usedCount: number;
  revoked: boolean;
  claimedDeviceIds: string[];
}

interface StoreSchema {
  adminAuth: {
    salt: string;
    hash: string;
    createdAt: string;
  } | null;
  users?: UserAccount[];
  devices: StoredDevice[];
  sessions: StoredSession[];
  auditLogs: AuditLogEntry[];
  invites?: DeviceInviteRecord[];
  lastWispbyteExport?: WispbyteExportSnapshot | null;
}

interface PairingRecord {
  id: string;
  pin: string;
  qrPayload: string;
  qrDataUrl: string;
  status: 'waiting_agent' | 'pending_approval' | 'approved' | 'rejected' | 'expired';
  deviceName?: string;
  model?: string;
  manufacturer?: string;
  androidVersion?: string;
  sdkVersion?: number;
  agentVersion?: string;
  connectionType?: ConnectionType;
  isDeviceOwner?: boolean;
  hasAccessibilityPermission?: boolean;
  hasOverlayPermission?: boolean;
  hasAdminPermission?: boolean;
  hasLocationPermission?: boolean;
  hasBackgroundLocationPermission?: boolean;
  gpsEnabled?: boolean;
  apps?: TargetAppInfo[];
  emergencyPin?: string;
  agentWaitToken: string;
  creatorUserId?: string | null;
  issuedDeviceId?: string;
  issuedAgentToken?: string;
  createdAt: string;
  expiresAt: string;
}

function ensureDataDir(): void {
  if (!fs.existsSync(DATA_DIR)) {
    fs.mkdirSync(DATA_DIR, { recursive: true });
  }
}

function loadStore(): StoreSchema {
  ensureDataDir();
  if (!fs.existsSync(STORE_PATH)) {
    const initial: StoreSchema = {
      adminAuth: null,
      users: [],
      devices: [],
      sessions: [],
      auditLogs: [],
    };
    saveStore(initial);
    return initial;
  }
  try {
    const raw = fs.readFileSync(STORE_PATH, 'utf-8');
    const parsed = JSON.parse(raw) as StoreSchema;
    const users: UserAccount[] = Array.isArray(parsed.users) ? parsed.users : [];
    if (users.length === 0 && parsed.adminAuth) {
      users.push({
        id: 'usr_admin_default',
        name: 'Pengendali Utama',
        role: 'admin',
        salt: parsed.adminAuth.salt,
        hash: parsed.adminAuth.hash,
        createdAt: parsed.adminAuth.createdAt,
        lastLoginAt: null,
      });
    }
    return {
      adminAuth: parsed.adminAuth ?? null,
      users,
      devices: Array.isArray(parsed.devices) ? parsed.devices : [],
      sessions: Array.isArray(parsed.sessions) ? parsed.sessions : [],
      auditLogs: Array.isArray(parsed.auditLogs) ? parsed.auditLogs : [],
      invites: Array.isArray(parsed.invites) ? parsed.invites : [],
      lastWispbyteExport: parsed.lastWispbyteExport ?? null,
    };
  } catch {
    return { adminAuth: null, users: [], devices: [], sessions: [], auditLogs: [], invites: [], lastWispbyteExport: null };
  }
}

function saveStore(data: StoreSchema): void {
  ensureDataDir();
  const tmpPath = `${STORE_PATH}.tmp`;
  fs.writeFileSync(tmpPath, JSON.stringify(data, null, 2), 'utf-8');
  fs.renameSync(tmpPath, STORE_PATH);
}

const store: StoreSchema = loadStore();
const pairingMap = new Map<string, PairingRecord>();
const pairingByPin = new Map<string, string>();
const loginAttempts = new Map<string, { count: number; resetAt: number }>();
const registerAttempts = new Map<string, { count: number; resetAt: number }>();
const inviteClaimAttempts = new Map<string, { count: number; resetAt: number }>();

type LiveScreenStatus =
  | 'WAITING_APPROVAL'
  | 'APPROVED'
  | 'STREAMING'
  | 'RECONNECTING'
  | 'STOPPED'
  | 'REJECTED'
  | 'EXPIRED';

interface LiveScreenSession {
  sessionId: string;
  deviceId: string;
  controllerSessionId: string;
  userId: string | null;
  actorLabel: string;
  requestedLiveScreen: boolean;
  requestedRemoteControl: boolean;
  screenApproved: boolean;
  controlApproved: boolean;
  controlTokenHash: string | null;
  status: LiveScreenStatus;
  connectionMode: 'direct-lan' | 'direct-p2p' | 'turn-relay' | 'ws-relay' | 'unknown';
  qualityTier: 'HIGH' | 'BALANCED' | 'LOW';
  createdAt: number;
  expiresAt: number;
  lastHeartbeatAt: number;
  lastControllerSeq: number;
  seenNonces: Map<string, number>;
  controlTimestamps: number[];
  startedAudited: boolean;
  lastStats: Record<string, unknown> | null;
}

const liveSessions = new Map<string, LiveScreenSession>();
const liveDisconnectTimers = new Map<string, NodeJS.Timeout>();
const LIVE_RECONNECT_GRACE_MS = 10 * 60_000;
const liveRequestAttempts = new Map<string, { count: number; resetAt: number }>();

const ALLOWED_LIVE_CONTROL_COMMANDS = new Set([
  'TAP',
  'DOUBLE_TAP',
  'LONG_PRESS',
  'SWIPE',
  'SCROLL',
  'BACK',
  'HOME',
  'RECENTS',
  'TEXT_INPUT',
]);

const controllerSockets = new Map<string, Set<WebSocket>>();
const agentSockets = new Map<string, WebSocket>();
const pairingWaitSockets = new Map<string, WebSocket>();

function sha256(value: string): string {
  return crypto.createHash('sha256').update(value).digest('hex');
}

function hashSecretScrypt(secret: string, salt?: string): { salt: string; hash: string } {
  const usedSalt = salt ?? crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(secret, usedSalt, 64).toString('hex');
  return { salt: usedSalt, hash: derived };
}

function verifySecretScrypt(secret: string, salt: string, expectedHash: string): boolean {
  const derived = crypto.scryptSync(secret, salt, 64);
  const expectedBuf = Buffer.from(expectedHash, 'hex');
  if (derived.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(derived, expectedBuf);
}

function hashPinForAgentPbkdf2(pin: string): { pbkdf2Salt: string; pbkdf2Hash: string } {
  const saltBytes = crypto.randomBytes(16);
  const derived = crypto.pbkdf2Sync(pin, saltBytes, 120_000, 32, 'sha256');
  return {
    pbkdf2Salt: saltBytes.toString('base64'),
    pbkdf2Hash: derived.toString('base64'),
  };
}

function safeCompareStrings(a: string, b: string): boolean {
  const bufA = crypto.createHash('sha256').update(a).digest();
  const bufB = crypto.createHash('sha256').update(b).digest();
  return crypto.timingSafeEqual(bufA, bufB);
}

const DEFAULT_WEB_ADMIN_PIN = '130708';

function getAdminPasscode(): string {
  return process.env.NEXUS_ADMIN_PASSCODE?.trim() || DEFAULT_WEB_ADMIN_PIN;
}

function isEnvPasscodeConfigured(): boolean {
  return Boolean(getAdminPasscode());
}

const BACKEND_RELEASE_VERSION = '1.2.1';
const DEFAULT_GITHUB_REPO = 'Gunmnggda/NEXUS-REMOTE';
const DEFAULT_REMOTE_MANIFEST_URL =
  `https://github.com/${DEFAULT_GITHUB_REPO}/releases/download/latest/version.json`;

interface RemoteBackendManifest {
  versionName: string | null;
  backendVersion: string | null;
  backendBuildHash: string | null;
  backendUpdatedAt: string | null;
  backendChangedFiles: string[];
  backendReleaseNotes: string | null;
}

interface AppReleaseManifestPayload {
  versionCode: number;
  versionName: string;
  releaseDate: string;
  controllerUrl: string;
  agentUrl: string;
  changelog: string[];
  releaseNotes: string;
  checkedAt: string;
}

function formatReleaseDateId(rawIso?: string | null): string {
  if (!rawIso) return '';
  const d = new Date(rawIso);
  if (Number.isNaN(d.getTime())) return '';
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'];
  try {
    const parts = new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Jakarta',
      day: 'numeric',
      month: 'numeric',
      year: 'numeric',
    }).formatToParts(d);
    const day = Number(parts.find((p) => p.type === 'day')?.value || d.getDate());
    const monthIdx = Math.max(0, Math.min(11, Number(parts.find((p) => p.type === 'month')?.value || d.getMonth() + 1) - 1));
    const year = parts.find((p) => p.type === 'year')?.value || String(d.getFullYear());
    return `${day} ${months[monthIdx]} ${year}`;
  } catch {
    return `${d.getDate()} ${months[d.getMonth()]} ${d.getFullYear()}`;
  }
}

let remoteManifestCache: { fetchedAt: number; data: RemoteBackendManifest | null } | null = null;
let appReleaseManifestCache: { fetchedAt: number; data: AppReleaseManifestPayload | null } | null = null;

function isAllowedRemoteManifestUrl(rawUrl: string): boolean {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    return (
      host === 'github.com' ||
      host === 'api.github.com' ||
      host === 'raw.githubusercontent.com' ||
      host === 'objects.githubusercontent.com' ||
      host === 'release-assets.githubusercontent.com' ||
      host.endsWith('.githubusercontent.com')
    );
  } catch {
    return false;
  }
}

function extractGithubRepoFromUrl(rawUrl: string): string {
  const m = /github\.com\/([^/]+\/[^/]+)\//i.exec(rawUrl);
  const found = m?.[1]?.trim();
  if (!found || found.toLowerCase() === 'gunxofficial/nexus-remote') {
    return DEFAULT_GITHUB_REPO;
  }
  return found;
}

async function fetchLatestAppReleaseManifest(forceRefresh = false): Promise<AppReleaseManifestPayload | null> {
  const now = Date.now();
  const minInterval = forceRefresh ? 15_000 : 120_000;
  if (appReleaseManifestCache && now - appReleaseManifestCache.fetchedAt < minInterval) {
    return appReleaseManifestCache.data;
  }
  const configuredUrl = process.env.NEXUS_UPDATE_MANIFEST_URL?.trim() || DEFAULT_REMOTE_MANIFEST_URL;
  const repo = extractGithubRepoFromUrl(configuredUrl);
  const manifestUrls = Array.from(
    new Set([
      ...(isAllowedRemoteManifestUrl(configuredUrl) ? [configuredUrl] : []),
      `https://github.com/${repo}/releases/download/latest/version.json`,
      `https://github.com/${repo}/releases/latest/download/version.json`,
    ])
  );

  for (const baseUrl of manifestUrls) {
    if (!isAllowedRemoteManifestUrl(baseUrl)) continue;
    try {
      const res = await fetch(`${baseUrl}?t=${now}`, {
        headers: { Accept: 'application/json', 'Cache-Control': 'no-cache' },
        signal: AbortSignal.timeout(4000),
      });
      if (!res.ok) continue;
      const json = (await res.json()) as Record<string, unknown>;
      const code = typeof json.versionCode === 'number' && Number.isFinite(json.versionCode) ? Math.trunc(json.versionCode) : 0;
      const name = typeof json.versionName === 'string' && json.versionName.trim() ? json.versionName.trim() : '';
      const controllerUrl = typeof json.controllerUrl === 'string' ? json.controllerUrl.trim() : '';
      const agentUrl = typeof json.agentUrl === 'string' ? json.agentUrl.trim() : '';
      if (
        (code > 0 || name) &&
        isAllowedRemoteManifestUrl(controllerUrl) &&
        isAllowedRemoteManifestUrl(agentUrl)
      ) {
        const changelog = Array.isArray(json.changelog)
          ? json.changelog.filter((c): c is string => typeof c === 'string' && c.trim().length > 0).slice(0, 6)
          : [];
        const notes = typeof json.releaseNotes === 'string' ? json.releaseNotes.trim() : '';
        const releaseDate =
          typeof json.releaseDate === 'string' && json.releaseDate.trim()
            ? json.releaseDate.trim()
            : formatReleaseDateId(typeof json.backendUpdatedAt === 'string' ? json.backendUpdatedAt : null);
        const payload: AppReleaseManifestPayload = {
          versionCode: code > 0 ? code : 101,
          versionName: name || `1.1.${code}`,
          releaseDate,
          controllerUrl,
          agentUrl,
          changelog,
          releaseNotes: notes || changelog.map((c) => `- ${c}`).join('\n'),
          checkedAt: new Date(now).toISOString(),
        };
        appReleaseManifestCache = { fetchedAt: now, data: payload };
        return payload;
      }
    } catch {
      // fall through to next URL / Releases API
    }
  }

  // Fallback ke GitHub Releases REST API bila version.json belum sinkron / versionCode null
  try {
    const apiRes = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, {
      headers: { Accept: 'application/vnd.github+json', 'User-Agent': 'GHOSTECK-SERVER/2.0' },
      signal: AbortSignal.timeout(4500),
    });
    if (apiRes.ok) {
      const release = (await apiRes.json()) as Record<string, unknown>;
      const assets = Array.isArray(release.assets) ? (release.assets as Array<Record<string, unknown>>) : [];
      const controllerAsset = assets.find((a) => {
        const n = String(a?.name || '').toLowerCase();
        return n.includes('controller') && n.endsWith('.apk');
      });
      const agentAsset = assets.find((a) => {
        const n = String(a?.name || '').toLowerCase();
        return n.includes('agent') && n.endsWith('.apk');
      });
      const controllerUrl = String(controllerAsset?.browser_download_url || '').trim();
      const agentUrl = String(agentAsset?.browser_download_url || '').trim();
      const relName = String(release.name || '');
      const relBody = String(release.body || '');
      const relTag = String(release.tag_name || '');
      const buildMatch = /(?:Build|build)\s*[:#]?\s*(\d{2,6})/.exec(relName) || /(?:Build|build)\s*[:#]?\s*(\d{2,6})/.exec(relBody);
      const verMatch = /\bv?(\d+\.\d+\.\d+(?:\.\d+)?)\b/i.exec(relName) || /\bv?(\d+\.\d+\.\d+(?:\.\d+)?)\b/i.exec(relTag) || /\bv?(\d+\.\d+\.\d+(?:\.\d+)?)\b/i.exec(relBody);
      const parsedCode = buildMatch ? Number(buildMatch[1]) : 0;
      const parsedName = verMatch ? verMatch[1] : '';
      if ((parsedCode > 0 || parsedName) && isAllowedRemoteManifestUrl(controllerUrl) && isAllowedRemoteManifestUrl(agentUrl)) {
        const lines = relBody
          .split(/\r?\n/)
          .map((l) => l.trim().replace(/^[-*•]\s*/, ''))
          .filter(
            (l) =>
              l &&
              !l.startsWith('#') &&
              !l.startsWith('**') &&
              !/^(Controller \(|Agen \(|Agent \(|Tanggal Rilis|Release Date|Versi Build|Pembaruan otomatis|APK rilis resmi)/i.test(l)
          )
          .slice(0, 6);
        const releaseDate = formatReleaseDateId(
          typeof release.published_at === 'string' ? release.published_at : null
        );
        const payload: AppReleaseManifestPayload = {
          versionCode: parsedCode > 0 ? parsedCode : 101,
          versionName: parsedName || `1.1.${parsedCode}`,
          releaseDate,
          controllerUrl,
          agentUrl,
          changelog: lines,
          releaseNotes: relBody || lines.map((c) => `- ${c}`).join('\n'),
          checkedAt: new Date(now).toISOString(),
        };
        appReleaseManifestCache = { fetchedAt: now, data: payload };
        return payload;
      }
    }
  } catch {
    // ignore network error
  }

  appReleaseManifestCache = { fetchedAt: now, data: null };
  return null;
}

function collectFilesRecursively(dirPath: string, rootBase: string, out: string[]): void {
  if (!fs.existsSync(dirPath)) return;
  const entries = fs.readdirSync(dirPath, { withFileTypes: true });
  for (const entry of entries) {
    if (
      entry.name === 'node_modules' ||
      entry.name === 'dist' ||
      entry.name === '.wispbyte-dist' ||
      entry.name === '.git'
    ) {
      continue;
    }
    const full = path.join(dirPath, entry.name);
    const rel = path.relative(rootBase, full).replace(/\\/g, '/');
    if (
      rel === 'assets/aistudio' ||
      rel.startsWith('assets/aistudio/') ||
      rel === 'public/assets/aistudio' ||
      rel.startsWith('public/assets/aistudio/')
    ) {
      continue;
    }
    if (entry.isDirectory()) {
      collectFilesRecursively(full, rootBase, out);
    } else if (entry.isFile()) {
      out.push(rel);
    }
  }
}

function hasNonAistudioPublicAssets(): boolean {
  const pubDir = path.resolve(ROOT_DIR, 'public');
  if (!fs.existsSync(pubDir)) return false;
  const out: string[] = [];
  collectFilesRecursively(pubDir, pubDir, out);
  return out.length > 0;
}

interface DownloadTicketRecord {
  userId: string | null;
  label: string;
  expiresAt: number;
}
const adminDownloadTickets = new Map<string, DownloadTicketRecord>();

function issueAdminDownloadTicket(session: StoredSession): string {
  const now = Date.now();
  for (const [k, v] of adminDownloadTickets.entries()) {
    if (v.expiresAt <= now) adminDownloadTickets.delete(k);
  }
  const ticket = crypto.randomBytes(24).toString('hex');
  adminDownloadTickets.set(ticket, {
    userId: session.userId ?? null,
    label: session.label,
    expiresAt: now + 30 * 60 * 1000,
  });
  return ticket;
}

function resolveAdminDownloadAuth(req: Request): { ok: true; label: string } | { ok: false; status: number; error: string } {
  const bearer = extractBearerToken(req);
  if (bearer) {
    const session = findValidControllerSession(bearer);
    if (!session) return { ok: false, status: 401, error: 'Authentication required' };
    if (session.userRole && session.userRole !== 'admin') {
      return { ok: false, status: 403, error: 'Hanya Admin yang dapat mengunduh arsip atau paket Wispbyte' };
    }
    return { ok: true, label: session.label };
  }
  const dlToken = typeof req.query.dlToken === 'string' ? req.query.dlToken.trim() : '';
  if (dlToken) {
    const rec = adminDownloadTickets.get(dlToken);
    if (!rec || rec.expiresAt <= Date.now()) {
      if (rec) adminDownloadTickets.delete(dlToken);
      return { ok: false, status: 401, error: 'Tiket unduhan kedaluwarsa, silakan segarkan halaman' };
    }
    return { ok: true, label: rec.label };
  }
  return { ok: false, status: 401, error: 'Authentication required' };
}

function sendDownloadError(req: Request, res: Response, status: number, message: string): void {
  const accept = String(req.headers.accept || '');
  if (typeof req.query.dlToken === 'string' && accept.includes('text/html')) {
    const safeMsg = message
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
    res
      .status(status)
      .setHeader('Content-Type', 'text/html; charset=utf-8')
      .send(
        `<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Unduhan GHOSTECK SERVER</title></head><body style="margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#0a0a0f;color:#f4f4f5;font-family:system-ui,sans-serif;padding:24px"><div style="max-width:420px;padding:24px;border-radius:20px;background:rgba(255,255,255,0.08);border:1px solid rgba(255,255,255,0.22);text-align:center"><h2 style="margin:0 0 8px;font-size:16px">Tidak Dapat Mengunduh</h2><p style="margin:0 0 18px;font-size:13px;color:#d4d4d8;line-height:1.5">${safeMsg}</p><button onclick="history.back()" style="padding:10px 18px;border-radius:999px;border:1px solid rgba(255,255,255,0.35);background:rgba(255,255,255,0.16);color:#fff;font-size:13px;cursor:pointer">Kembali ke Konsol Admin</button></div></body></html>`
      );
    return;
  }
  res.status(status).json({ error: message });
}

function computeWorkspaceBackendSnapshot(): {
  mode: 'workspace' | 'wispbyte-runtime';
  backendVersion: string;
  filesHash: string;
  fileHashes: Record<string, string>;
  deployedAt: string | null;
} {
  const serverTs = path.resolve(ROOT_DIR, 'server.ts');
  const srcDir = path.resolve(ROOT_DIR, 'src');

  if (fs.existsSync(serverTs) && fs.existsSync(srcDir)) {
    const candidateFiles: string[] = [];
    for (const topFile of ['server.ts', 'package.json', '.env.example', 'index.html', 'vite.config.ts']) {
      if (fs.existsSync(path.resolve(ROOT_DIR, topFile))) {
        candidateFiles.push(topFile);
      }
    }
    collectFilesRecursively(srcDir, ROOT_DIR, candidateFiles);
    const publicMediaDir = path.resolve(ROOT_DIR, 'public', 'media');
    if (fs.existsSync(publicMediaDir)) {
      collectFilesRecursively(publicMediaDir, ROOT_DIR, candidateFiles);
    }
    const publicAssetsDir = path.resolve(ROOT_DIR, 'public', 'assets');
    if (fs.existsSync(publicAssetsDir)) {
      collectFilesRecursively(publicAssetsDir, ROOT_DIR, candidateFiles);
    }
    candidateFiles.sort();

    const fileHashes: Record<string, string> = {};
    const digest = crypto.createHash('sha256');
    for (const rel of candidateFiles) {
      const abs = path.resolve(ROOT_DIR, rel);
      if (!abs.startsWith(ROOT_DIR + path.sep)) continue;
      const content = fs.readFileSync(abs);
      const h = crypto.createHash('sha256').update(content).digest('hex');
      fileHashes[rel] = h;
      digest.update(`${rel}:${h}\n`);
    }

    return {
      mode: 'workspace',
      backendVersion: BACKEND_RELEASE_VERSION,
      filesHash: digest.digest('hex'),
      fileHashes,
      deployedAt: null,
    };
  }

  // Runtime Wispbyte (index.js + dist/ + wispbyte-build.json)
  const buildMetaPath = path.resolve(ROOT_DIR, 'wispbyte-build.json');
  let deployedHash = '';
  let deployedVersion = BACKEND_RELEASE_VERSION;
  let deployedAt: string | null = null;
  if (fs.existsSync(buildMetaPath)) {
    try {
      const parsed = JSON.parse(fs.readFileSync(buildMetaPath, 'utf-8')) as {
        buildHash?: string;
        backendVersion?: string;
        exportedAt?: string;
      };
      if (typeof parsed.buildHash === 'string') deployedHash = parsed.buildHash;
      if (typeof parsed.backendVersion === 'string') deployedVersion = parsed.backendVersion;
      if (typeof parsed.exportedAt === 'string') deployedAt = parsed.exportedAt;
    } catch {
      // ignore malformed wispbyte-build.json
    }
  }
  if (!deployedHash && fs.existsSync(path.resolve(ROOT_DIR, 'index.js'))) {
    deployedHash = crypto
      .createHash('sha256')
      .update(fs.readFileSync(path.resolve(ROOT_DIR, 'index.js')))
      .digest('hex');
  }
  return {
    mode: 'wispbyte-runtime',
    backendVersion: deployedVersion,
    filesHash: deployedHash || 'unknown',
    fileHashes: {},
    deployedAt,
  };
}

async function fetchRemoteBackendManifest(forceRefresh = false): Promise<RemoteBackendManifest | null> {
  if (process.env.NEXUS_SKIP_VITE === 'true' && !forceRefresh) {
    return null;
  }
  const now = Date.now();
  if (!forceRefresh && remoteManifestCache && now - remoteManifestCache.fetchedAt < 5 * 60 * 1000) {
    return remoteManifestCache.data;
  }
  const manifestUrl = process.env.NEXUS_UPDATE_MANIFEST_URL?.trim() || DEFAULT_REMOTE_MANIFEST_URL;
  if (!isAllowedRemoteManifestUrl(manifestUrl)) {
    return null;
  }
  try {
    const res = await fetch(`${manifestUrl}?t=${now}`, {
      headers: { Accept: 'application/json' },
      signal: AbortSignal.timeout(3500),
    });
    if (!res.ok) {
      remoteManifestCache = { fetchedAt: now, data: null };
      return null;
    }
    const json = (await res.json()) as Record<string, unknown>;
    const parsed: RemoteBackendManifest = {
      versionName: typeof json.versionName === 'string' ? json.versionName : null,
      backendVersion: typeof json.backendVersion === 'string' ? json.backendVersion : null,
      backendBuildHash: typeof json.backendBuildHash === 'string' ? json.backendBuildHash : null,
      backendUpdatedAt: typeof json.backendUpdatedAt === 'string' ? json.backendUpdatedAt : null,
      backendChangedFiles: Array.isArray(json.backendChangedFiles)
        ? json.backendChangedFiles.filter((f): f is string => typeof f === 'string').slice(0, 25)
        : [],
      backendReleaseNotes: typeof json.backendReleaseNotes === 'string' ? json.backendReleaseNotes : null,
    };
    remoteManifestCache = { fetchedAt: now, data: parsed };
    return parsed;
  } catch {
    remoteManifestCache = { fetchedAt: now, data: null };
    return null;
  }
}

async function buildBackendUpdateStatus(forceRefresh = false) {
  const snapshot = computeWorkspaceBackendSnapshot();
  const remote = await fetchRemoteBackendManifest(forceRefresh);
  const lastExport = store.lastWispbyteExport ?? null;

  let needsUpdate = false;
  let reason: 'local_changes' | 'never_exported' | 'remote_release' | 'up_to_date' = 'up_to_date';
  let changedFiles: string[] = [];
  let message = 'Semua file backend & website sudah sinkron dengan paket deploy Wispbyte terbaru.';

  if (snapshot.mode === 'workspace') {
    if (!lastExport) {
      needsUpdate = true;
      reason = 'never_exported';
      changedFiles = Object.keys(snapshot.fileHashes);
      message =
        `Paket lengkap GHOSTECK SERVER v${snapshot.backendVersion} siap untuk upload awal (Download Lengkap). Setelah ditandai sudah diupload, pembaruan berikutnya otomatis hanya mengunduh file yang berubah saja.`;
    } else if (lastExport.filesHash !== snapshot.filesHash) {
      needsUpdate = true;
      reason = 'local_changes';
      const prevHashes = lastExport.fileHashes || {};
      const allKeys = new Set([...Object.keys(snapshot.fileHashes), ...Object.keys(prevHashes)]);
      changedFiles = Array.from(allKeys)
        .filter((k) => snapshot.fileHashes[k] !== prevHashes[k])
        .sort();
      message = `Ada ${changedFiles.length} file backend/website yang diperbarui sejak unduhan ZIP Wispbyte terakhir.`;
    }
  } else if (remote?.backendBuildHash && snapshot.filesHash !== 'unknown') {
    const deployedMs = snapshot.deployedAt ? Date.parse(snapshot.deployedAt) : 0;
    const remoteUpdatedMs = remote.backendUpdatedAt ? Date.parse(remote.backendUpdatedAt) : 0;
    const ackedByHash =
      Boolean(lastExport?.acknowledgedRemoteHash && lastExport.acknowledgedRemoteHash === remote.backendBuildHash);
    const ackedByCurrentSnapshot =
      Boolean(
        lastExport &&
          lastExport.filesHash === snapshot.filesHash &&
          (!remoteUpdatedMs || Date.parse(lastExport.exportedAt) >= remoteUpdatedMs)
      );
    const builtAfterRemoteRelease =
      Boolean(deployedMs && remoteUpdatedMs && deployedMs >= remoteUpdatedMs);

    if (
      remote.backendBuildHash !== snapshot.filesHash &&
      !ackedByHash &&
      !ackedByCurrentSnapshot &&
      !builtAfterRemoteRelease
    ) {
      needsUpdate = true;
      reason = 'remote_release';
      changedFiles =
        remote.backendChangedFiles.length > 0
          ? remote.backendChangedFiles
          : ['server.ts', 'src/'];
      message =
        remote.backendReleaseNotes ||
        `Versi backend baru (${remote.backendVersion || remote.versionName || 'terbaru'}) tersedia di repositori. Unggah ulang ZIP Wispbyte terbaru.`;
    }
  }

  const wispbyteArtifactsToReplace = needsUpdate
    ? [
        ...(changedFiles.some((f) => f === 'server.ts') ? ['index.js'] : []),
        ...(changedFiles.some(
          (f) => f.startsWith('src/') || f.startsWith('public/') || f === 'index.html' || f === 'vite.config.ts'
        )
          ? ['dist/']
          : []),
        ...(changedFiles.some((f) => f === 'package.json') ? ['package.json'] : []),
        ...(changedFiles.some((f) => f === '.env.example') ? ['.env.example'] : []),
      ]
    : [];

  const deltaAvailable = Boolean(
    snapshot.mode === 'workspace' &&
      lastExport &&
      needsUpdate &&
      wispbyteArtifactsToReplace.length > 0
  );

  return {
    mode: snapshot.mode,
    needsUpdate,
    deltaAvailable,
    reason,
    message,
    currentVersion: snapshot.backendVersion,
    currentHash: snapshot.filesHash.slice(0, 12),
    lastExportedAt: lastExport?.exportedAt ?? snapshot.deployedAt ?? null,
    changedFiles,
    wispbyteArtifactsToReplace,
    remoteVersion: remote?.backendVersion ?? remote?.versionName ?? null,
    remoteUpdatedAt: remote?.backendUpdatedAt ?? null,
    remoteNotes: remote?.backendReleaseNotes ?? null,
    checkedAt: new Date().toISOString(),
  };
}

function appendAudit(entry: Omit<AuditLogEntry, 'id' | 'timestamp'>, ownerUserIdOverride?: string | null): AuditLogEntry {
  const full: AuditLogEntry = {
    id: crypto.randomUUID(),
    timestamp: new Date().toISOString(),
    ...entry,
  };
  store.auditLogs.unshift(full);
  if (store.auditLogs.length > 300) {
    store.auditLogs = store.auditLogs.slice(0, 300);
  }
  saveStore(store);
  let ownerFilter: string | null | undefined = ownerUserIdOverride;
  if (ownerFilter === undefined && entry.deviceId) {
    const dev = store.devices.find((d) => d.id === entry.deviceId);
    ownerFilter = dev?.ownerUserId ?? null;
  } else if (ownerFilter === undefined && !entry.deviceId) {
    ownerFilter = '__ADMIN_OR_OPERATOR__';
  }
  broadcastToControllers({ type: 'audit:new', entry: full }, ownerFilter);
  return full;
}

function normalizeAppItem(appItem: TargetAppInfo): TargetAppInfo {
  const status: AppLockStatus = appItem.isSystemCritical
    ? 'UNLOCKED'
    : appItem.lockStatus || (appItem.locked ? 'LOCKED_CONFIRMED' : 'UNLOCKED');
  return {
    ...appItem,
    locked: !appItem.isSystemCritical && status === 'LOCKED_CONFIRMED',
    lockStatus: status,
    lockMode: appItem.lockMode || 'NONE',
    lockError: appItem.lockError ?? null,
    desiredLocked: appItem.isSystemCritical
      ? false
      : appItem.desiredLocked ?? (status === 'LOCK_PENDING' || status === 'LOCKED_CONFIRMED' || appItem.locked),
  };
}

function sanitizeDeviceForClient(device: StoredDevice) {
  const normalizedApps = (device.apps || []).map(normalizeAppItem);
  const ownerUser = device.ownerUserId
    ? store.users?.find((u) => u.id === device.ownerUserId)
    : null;
  return {
    id: device.id,
    name: device.name,
    groupLabel: device.groupLabel ?? null,
    avatarKey: device.avatarKey ?? 'smartphone',
    model: device.model,
    manufacturer: device.manufacturer || '',
    ownerUserId: device.ownerUserId ?? null,
    ownerName: ownerUser?.name ?? (device.ownerUserId ? 'Pengguna' : 'Admin Utama'),
    androidVersion: device.androidVersion,
    sdkVersion: Number(device.sdkVersion || 35),
    uptimeMs: Number(device.uptimeMs || 0),
    agentVersion: device.agentVersion || '1.0.0',
    online: agentSockets.has(device.id) && !device.revoked,
    connectionType: device.connectionType,
    batteryLevel: device.batteryLevel,
    isCharging: device.isCharging,
    batteryHealth: device.batteryHealth || 'Baik',
    batteryTempC: Number(device.batteryTempC ?? 30.0),
    chargingSource: device.chargingSource || (device.isCharging ? 'AC / USB' : 'Tidak Mengisi'),
    networkType: device.networkType,
    networkName: device.networkName,
    wifiConnected: Boolean(device.wifiConnected ?? device.networkType === 'Wi-Fi'),
    mobileDataActive: Boolean(device.mobileDataActive),
    signalStrengthLevel: typeof device.signalStrengthLevel === 'number' ? device.signalStrengthLevel : null,
    networkAvailable: Boolean(device.networkAvailable ?? (agentSockets.has(device.id) && !device.revoked)),
    storageUsedGb: device.storageUsedGb,
    storageTotalGb: device.storageTotalGb,
    storageAvailableGb:
      typeof device.storageAvailableGb === 'number'
        ? device.storageAvailableGb
        : Number(Math.max(0, (device.storageTotalGb || 0) - (device.storageUsedGb || 0)).toFixed(1)),
    ramTotalMb: Number(device.ramTotalMb || 0),
    ramAvailableMb: Number(device.ramAvailableMb || 0),
    ramUsedMb: Number(device.ramUsedMb || 0),
    flashlightOn: device.flashlightOn,
    volumeLevel: device.volumeLevel,
    isMuted: device.isMuted,
    screenLocked: device.screenLocked,
    isDeviceOwner: device.isDeviceOwner,
    hasAccessibilityPermission: device.hasAccessibilityPermission,
    hasOverlayPermission: device.hasOverlayPermission,
    hasAdminPermission: Boolean(device.hasAdminPermission),
    hasLocationPermission: Boolean(device.hasLocationPermission),
    hasBackgroundLocationPermission: Boolean(device.hasBackgroundLocationPermission),
    gpsEnabled: Boolean(device.gpsEnabled),
    location: device.location ?? null,
    locationHistory: Array.isArray(device.locationHistory) ? device.locationHistory : [],
    geofences: Array.isArray(device.geofences) ? device.geofences : [],
    appSchedules: Array.isArray(device.appSchedules) ? device.appSchedules : [],
    appDailyLimits: Array.isArray(device.appDailyLimits) ? device.appDailyLimits : [],
    focusMode: device.focusMode?.active
      ? {
          active: true,
          startedAt: device.focusMode.startedAt,
          endsAt: device.focusMode.endsAt,
          packages: Array.isArray(device.focusMode.packages) ? device.focusMode.packages : [],
        }
      : { active: false, startedAt: null, endsAt: null, packages: [] },
    alarmActive: Boolean(device.alarmActive),
    activeMessage: device.activeMessage && (!device.activeMessage.endsAt || Date.parse(device.activeMessage.endsAt) > Date.now())
      ? device.activeMessage
      : null,
    customLock: device.customLock?.active
      ? {
          active: true,
          id: device.customLock.id,
          title: device.customLock.title,
          message: device.customLock.message,
          startedAt: device.customLock.startedAt,
          lockedBy: device.customLock.lockedBy,
          pinLength: device.customLock.pinLength || 6,
        }
      : null,
    usageDays: Array.isArray(device.usageDays) ? device.usageDays.slice(-7) : [],
    appLockerActive: Boolean(
      device.appLockerActive ?? (device.isDeviceOwner || device.hasAccessibilityPermission)
    ),
    enforcementMode:
      device.enforcementMode ||
      (device.isDeviceOwner
        ? 'DEVICE_OWNER_SUSPEND'
        : device.hasAccessibilityPermission
        ? 'ACCESSIBILITY_OVERLAY'
        : 'NONE'),
    accessibilityStatusReason: device.accessibilityStatusReason ?? null,
    emergencyPinConfigured: Boolean(device.emergencyPinHash && device.emergencyPinSalt),
    pinFailedAttempts: device.pinFailedAttempts,
    pinLockoutUntil: device.pinLockoutUntil,
    activeForegroundApp: device.activeForegroundApp,
    lastConnectedAt: device.lastConnectedAt ?? device.lastSeenAt,
    lastSyncAt: device.lastSyncAt ?? device.lastSeenAt,
    lastHeartbeatAt: device.lastHeartbeatAt ?? device.lastSeenAt,
    monitoringHistory: Array.isArray(device.monitoringHistory) ? device.monitoringHistory : [],
    pairedAt: device.pairedAt,
    lastSeenAt: device.lastSeenAt,
    reconnectRequestedAt: device.reconnectRequestedAt ?? null,
    apps: normalizedApps,
  };
}

function haversineMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const R = 6371000;
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function parseValidLocationPayload(raw: unknown, fallbackIso: string): DeviceLocationInfo | null {
  if (!raw || typeof raw !== 'object') return null;
  const loc = raw as Record<string, unknown>;
  const lat = Number(loc.latitude);
  const lng = Number(loc.longitude);
  if (!Number.isFinite(lat) || lat < -90 || lat > 90 || !Number.isFinite(lng) || lng < -180 || lng > 180) {
    return null;
  }
  const accuracy = typeof loc.accuracyMeters === 'number' && Number.isFinite(loc.accuracyMeters) ? loc.accuracyMeters : null;
  const altitude = typeof loc.altitude === 'number' && Number.isFinite(loc.altitude) ? loc.altitude : null;
  const speed = typeof loc.speedMps === 'number' && Number.isFinite(loc.speedMps) ? loc.speedMps : null;
  const bearing = typeof loc.bearing === 'number' && Number.isFinite(loc.bearing) ? loc.bearing : null;
  const provider = typeof loc.provider === 'string' && loc.provider.trim() ? loc.provider.trim().slice(0, 32) : 'gps';
  const updatedAt = typeof loc.updatedAt === 'string' && loc.updatedAt.trim() ? loc.updatedAt.trim() : fallbackIso;
  return { latitude: lat, longitude: lng, accuracyMeters: accuracy, altitude, speedMps: speed, bearing, provider, updatedAt };
}

function applyLocationAndEvaluateGeofences(
  device: StoredDevice,
  loc: DeviceLocationInfo,
  emitAlerts = true
): void {
  device.location = loc;
  if (!Array.isArray(device.locationHistory)) device.locationHistory = [];
  const lastHist = device.locationHistory[device.locationHistory.length - 1];
  const distFromLast = lastHist
    ? haversineMeters(lastHist.latitude, lastHist.longitude, loc.latitude, loc.longitude)
    : Infinity;
  const nowMs = Date.parse(loc.updatedAt) || Date.now();
  const elapsedMs = lastHist ? Math.abs(nowMs - Date.parse(lastHist.timestamp)) : Infinity;
  const sevenDaysAgoMs = nowMs - 7 * 24 * 60 * 60_000;
  if (!lastHist || distFromLast >= 25 || elapsedMs >= 5 * 60_000) {
    device.locationHistory.push({
      latitude: loc.latitude,
      longitude: loc.longitude,
      accuracyMeters: loc.accuracyMeters,
      timestamp: loc.updatedAt,
    });
    device.locationHistory = device.locationHistory
      .filter((pt) => {
        const ts = Date.parse(pt.timestamp);
        return !Number.isFinite(ts) || ts >= sevenDaysAgoMs;
      })
      .slice(-250);
  }

  if (!Array.isArray(device.geofences) || device.geofences.length === 0) return;
  for (const fence of device.geofences) {
    if (!fence.enabled) continue;
    const dist = haversineMeters(loc.latitude, loc.longitude, fence.latitude, fence.longitude);
    const nextStatus: 'INSIDE' | 'OUTSIDE' = dist <= fence.radiusMeters ? 'INSIDE' : 'OUTSIDE';
    const prevStatus = fence.lastStatus;
    fence.lastStatus = nextStatus;

    if (emitAlerts && prevStatus !== 'UNKNOWN' && prevStatus !== nextStatus) {
      const eventType = nextStatus === 'INSIDE' ? 'ENTER' : 'EXIT';
      const shouldAlert = (eventType === 'ENTER' && fence.alertOnEnter) || (eventType === 'EXIT' && fence.alertOnExit);
      if (shouldAlert) {
        fence.lastTriggeredAt = loc.updatedAt;
        const alertPayload = {
          type: 'geofence:alert',
          deviceId: device.id,
          deviceName: device.name,
          fenceId: fence.id,
          fenceName: fence.name,
          eventType,
          distanceMeters: Math.round(dist),
          latitude: loc.latitude,
          longitude: loc.longitude,
          timestamp: loc.updatedAt,
        };
        broadcastToControllers(alertPayload, device.ownerUserId);
        appendAudit({
          actorType: 'agent',
          actorLabel: device.name,
          deviceId: device.id,
          deviceName: device.name,
          action: eventType === 'ENTER' ? 'GEOFENCE_ENTER' : 'GEOFENCE_EXIT',
          target: fence.name,
          status: 'success',
          details: `${device.name} ${eventType === 'ENTER' ? 'memasuki' : 'keluar dari'} zona "${fence.name}" (jarak ${Math.round(dist)} m)`,
        }, device.ownerUserId);
      }
    }
  }
}

function canUserAccessDevice(
  session: { userId?: string | null; userRole?: string | null } | null | undefined,
  device: { ownerUserId?: string | null }
): boolean {
  if (!session) return true;
  if (!session.userRole || session.userRole === 'admin' || session.userRole === 'operator') return true;
  if (session.userRole === 'member') {
    return Boolean(session.userId && device.ownerUserId === session.userId);
  }
  return true;
}

function broadcastToControllers(payload: unknown, ownerUserIdFilter?: string | null): void {
  const msg = JSON.stringify(payload);
  for (const [sessionId, sockets] of controllerSockets.entries()) {
    if (ownerUserIdFilter !== undefined) {
      const sess = store.sessions.find((s) => s.id === sessionId);
      if (sess?.userRole === 'member' && sess.userId !== ownerUserIdFilter) {
        continue;
      }
    }
    for (const ws of sockets) {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(msg);
      }
    }
  }
}

function sendToAgent(deviceId: string, payload: unknown): boolean {
  const ws = agentSockets.get(deviceId);
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify(payload));
    return true;
  }
  return false;
}

function sendToControllerSession(controllerSessionId: string, payload: unknown): boolean {
  const sockets = controllerSockets.get(controllerSessionId);
  if (!sockets || sockets.size === 0) return false;
  const raw = JSON.stringify(payload);
  let sent = false;
  for (const ws of sockets) {
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(raw);
      sent = true;
    }
  }
  return sent;
}

function buildIceServerConfig(subjectTag: string): {
  iceServers: Array<Record<string, unknown>>;
  hasTurn: boolean;
  ttlSeconds: number;
  generatedAt: string;
} {
  const rawJson = process.env.NEXUS_ICE_SERVERS_JSON?.trim();
  if (rawJson) {
    try {
      const parsed = JSON.parse(rawJson);
      if (Array.isArray(parsed) && parsed.length > 0) {
        const hasTurn = parsed.some((entry) => {
          const urls = Array.isArray(entry?.urls) ? entry.urls : [entry?.urls];
          return urls.some((u: unknown) => typeof u === 'string' && /^turns?:/i.test(u));
        });
        return {
          iceServers: parsed,
          hasTurn,
          ttlSeconds: 3600,
          generatedAt: new Date().toISOString(),
        };
      }
    } catch {
      // Fallback to STUN/TURN URL variables if JSON override is invalid
    }
  }

  const stunEnv = process.env.NEXUS_STUN_URLS?.trim();
  const stunUrls = (stunEnv || 'stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302,stun:stun.cloudflare.com:3478')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  const iceServers: Array<Record<string, unknown>> = [];
  if (stunUrls.length > 0) {
    iceServers.push({ urls: stunUrls });
  }

  const turnUrlsRaw = (process.env.NEXUS_TURN_URLS || process.env.NEXUS_TURN_URL || '').trim();
  const turnUrls = turnUrlsRaw
    .split(',')
    .map((s) => s.trim())
    .filter((u) => /^turns?:/i.test(u));

  const ttlSeconds = 3600;
  let hasTurn = false;
  if (turnUrls.length > 0) {
    const sharedSecret = process.env.NEXUS_TURN_SHARED_SECRET?.trim();
    const staticUser = process.env.NEXUS_TURN_USERNAME?.trim();
    const staticCred = process.env.NEXUS_TURN_CREDENTIAL?.trim();

    if (sharedSecret) {
      const expiryEpoch = Math.floor(Date.now() / 1000) + ttlSeconds;
      const cleanTag = subjectTag.replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 20) || 'nexus';
      const username = `${expiryEpoch}:${cleanTag}`;
      const credential = crypto.createHmac('sha1', sharedSecret).update(username).digest('base64');
      iceServers.push({ urls: turnUrls, username, credential });
      hasTurn = true;
    } else if (staticUser && staticCred) {
      iceServers.push({ urls: turnUrls, username: staticUser, credential: staticCred });
      hasTurn = true;
    } else {
      iceServers.push({ urls: turnUrls });
      hasTurn = true;
    }
  }

  return {
    iceServers,
    hasTurn,
    ttlSeconds,
    generatedAt: new Date().toISOString(),
  };
}

function stopLiveSession(
  sessionId: string,
  reason: string,
  actorType: 'controller' | 'agent' | 'system',
  actorLabel: string
): LiveScreenSession | null {
  const live = liveSessions.get(sessionId);
  if (!live) return null;
  live.status = 'STOPPED';
  live.controlApproved = false;
  live.controlTokenHash = null;
  liveSessions.delete(sessionId);

  const dev = store.devices.find((d) => d.id === live.deviceId);
  const payload = {
    type: 'live:stopped',
    sessionId: live.sessionId,
    deviceId: live.deviceId,
    reason,
    stoppedBy: actorLabel,
  };
  sendToControllerSession(live.controllerSessionId, payload);
  sendToAgent(live.deviceId, payload);

  appendAudit({
    actorType,
    actorLabel,
    deviceId: live.deviceId,
    deviceName: dev?.name ?? live.deviceId,
    action: 'LIVE_SCREEN_STOPPED',
    target: dev?.name ?? live.deviceId,
    status: 'success',
    details: reason,
  });

  return live;
}

function canReclaimLiveSession(
  existing: LiveScreenSession,
  controllerSession: StoredSession,
  device: StoredDevice
): boolean {
  if (existing.controllerSessionId === controllerSession.id) return true;
  if (controllerSession.userId && existing.userId === controllerSession.userId) return true;
  if (!controllerSession.userId && !existing.userId && (!controllerSession.userRole || controllerSession.userRole === 'admin')) {
    return true;
  }
  const prevOnlineSockets = controllerSockets.get(existing.controllerSessionId)?.size ?? 0;
  if (prevOnlineSockets === 0 && canUserAccessDevice(controllerSession, device)) {
    return true;
  }
  return false;
}

function resumeApprovedLiveSessionForController(
  live: LiveScreenSession,
  controllerSession: StoredSession,
  device: StoredDevice
): {
  rawControlToken: string | null;
  iceConfig: ReturnType<typeof buildIceServerConfig>;
} {
  const prevTimerKey = `controller:${live.controllerSessionId}`;
  const prevTimer = liveDisconnectTimers.get(prevTimerKey);
  if (prevTimer) {
    clearTimeout(prevTimer);
    liveDisconnectTimers.delete(prevTimerKey);
  }
  const newTimerKey = `controller:${controllerSession.id}`;
  const newTimer = liveDisconnectTimers.get(newTimerKey);
  if (newTimer) {
    clearTimeout(newTimer);
    liveDisconnectTimers.delete(newTimerKey);
  }

  live.controllerSessionId = controllerSession.id;
  live.actorLabel = controllerSession.label;
  if (controllerSession.userId) {
    live.userId = controllerSession.userId;
  }
  live.lastHeartbeatAt = Date.now();
  live.lastControllerSeq = 0;
  live.seenNonces.clear();
  live.controlTimestamps = [];

  const rawControlToken = live.controlApproved ? crypto.randomBytes(24).toString('hex') : null;
  live.controlTokenHash = rawControlToken ? sha256(rawControlToken) : null;

  const iceConfig = buildIceServerConfig(controllerSession.id);
  sendToAgent(device.id, {
    type: 'live:approved',
    sessionId: live.sessionId,
    deviceId: device.id,
    screenApproved: true,
    controlApproved: live.controlApproved,
    controlToken: rawControlToken,
    expiresAt: live.expiresAt,
    serverTimeMs: Date.now(),
    resumed: true,
  });
  sendToAgent(device.id, {
    type: 'live:renegotiate',
    sessionId: live.sessionId,
    deviceId: device.id,
    controllerSessionId: controllerSession.id,
    iceServers: iceConfig.iceServers,
    serverTimeMs: Date.now(),
  });

  return { rawControlToken, iceConfig };
}

function createOrInitiateLiveSession(
  controllerSession: StoredSession,
  device: StoredDevice,
  requestedRemoteControl: boolean
): {
  ok: true;
  live: LiveScreenSession;
  iceConfig: ReturnType<typeof buildIceServerConfig>;
  resumed?: boolean;
  controlToken?: string | null;
} | { ok: false; status: number; error: string } {
  const rateKey = `${controllerSession.id}:${device.id}`;
  const now = Date.now();
  const rate = liveRequestAttempts.get(rateKey);
  if (rate && rate.resetAt > now && rate.count >= 12) {
    return {
      ok: false,
      status: 429,
      error: 'Terlalu banyak permintaan Live Screen dalam 1 menit. Tunggu sebentar sebelum mencoba lagi.',
    };
  }
  liveRequestAttempts.set(rateKey, {
    count: rate && rate.resetAt > now ? rate.count + 1 : 1,
    resetAt: rate && rate.resetAt > now ? rate.resetAt : now + 60_000,
  });

  if (!agentSockets.has(device.id)) {
    return {
      ok: false,
      status: 409,
      error: 'Perangkat target sedang terputus. Pastikan GHOSTECK Agen aktif sebelum memulai Live Screen.',
    };
  }

  for (const existing of liveSessions.values()) {
    if (existing.deviceId === device.id && existing.status !== 'STOPPED' && existing.status !== 'REJECTED') {
      if (!canReclaimLiveSession(existing, controllerSession, device)) {
        return {
          ok: false,
          status: 409,
          error: 'Perangkat target sedang menjalankan sesi Live Screen dengan pengendali lain.',
        };
      }
      if (existing.screenApproved && (!requestedRemoteControl || existing.controlApproved)) {
        const { rawControlToken, iceConfig } = resumeApprovedLiveSessionForController(
          existing,
          controllerSession,
          device
        );
        return {
          ok: true,
          live: existing,
          iceConfig,
          resumed: true,
          controlToken: rawControlToken,
        };
      }
      stopLiveSession(existing.sessionId, 'Digantikan oleh sesi Live Screen baru', 'controller', controllerSession.label);
    }
  }

  const sessionId = `live_${crypto.randomUUID()}`;
  const expiresAt = 0;
  const live: LiveScreenSession = {
    sessionId,
    deviceId: device.id,
    controllerSessionId: controllerSession.id,
    userId: controllerSession.userId ?? null,
    actorLabel: controllerSession.label,
    requestedLiveScreen: true,
    requestedRemoteControl: Boolean(requestedRemoteControl),
    screenApproved: false,
    controlApproved: false,
    controlTokenHash: null,
    status: 'WAITING_APPROVAL',
    connectionMode: 'unknown',
    qualityTier: 'BALANCED',
    createdAt: now,
    expiresAt,
    lastHeartbeatAt: now,
    lastControllerSeq: 0,
    seenNonces: new Map(),
    controlTimestamps: [],
    startedAudited: false,
    lastStats: null,
  };
  liveSessions.set(sessionId, live);

  const iceConfig = buildIceServerConfig(controllerSession.id);
  const sent = sendToAgent(device.id, {
    type: 'live:approval_prompt',
    sessionId,
    deviceId: device.id,
    requesterName: controllerSession.label,
    requestedLiveScreen: true,
    requestedRemoteControl: live.requestedRemoteControl,
    expiresAt,
    serverTimeMs: Date.now(),
    iceServers: iceConfig.iceServers,
  });

  if (!sent) {
    liveSessions.delete(sessionId);
    return {
      ok: false,
      status: 409,
      error: 'Gagal mengirim permintaan persetujuan ke perangkat target.',
    };
  }

  appendAudit({
    actorType: 'controller',
    actorLabel: controllerSession.label,
    deviceId: device.id,
    deviceName: device.name,
    action: 'LIVE_SCREEN_REQUESTED',
    target: device.name,
    status: 'success',
    details: live.requestedRemoteControl
      ? 'Meminta Live Screen + izin Remote Control (menunggu persetujuan pemilik target)'
      : 'Meminta Live Screen mode lihat saja (menunggu persetujuan pemilik target)',
  });

  return { ok: true, live, iceConfig, resumed: false, controlToken: null };
}

function validateLiveControlFrame(
  live: LiveScreenSession,
  msg: Record<string, unknown>
): { ok: true; sanitized: Record<string, unknown> } | { ok: false; auditAction: string; reason: string } {
  const now = Date.now();
  if (live.expiresAt > 0 && now >= live.expiresAt) {
    return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Sesi kontrol Live Screen telah kedaluwarsa' };
  }
  if (!live.screenApproved || !live.controlApproved || !live.controlTokenHash) {
    return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Izin kendali jarak jauh tidak diaktifkan oleh pemilik perangkat target' };
  }

  const controlToken = typeof msg.controlToken === 'string' ? msg.controlToken : '';
  if (!controlToken || !safeCompareStrings(sha256(controlToken), live.controlTokenHash)) {
    return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Token kontrol sesi tidak valid' };
  }

  const recentCut = now - 1000;
  live.controlTimestamps = live.controlTimestamps.filter((ts) => ts > recentCut);
  if (live.controlTimestamps.length >= 35) {
    return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Terlalu banyak perintah kontrol per detik (rate limited)' };
  }
  live.controlTimestamps.push(now);

  const seq = typeof msg.seq === 'number' && Number.isInteger(msg.seq) ? msg.seq : -1;
  if (seq <= live.lastControllerSeq) {
    return { ok: false, auditAction: 'LIVE_REPLAY_BLOCKED', reason: `Nomor urut perintah tidak valid/replay (seq=${seq})` };
  }

  const nonce = typeof msg.nonce === 'string' ? msg.nonce.trim() : '';
  if (!nonce || nonce.length > 64 || live.seenNonces.has(nonce)) {
    return { ok: false, auditAction: 'LIVE_REPLAY_BLOCKED', reason: 'Nonce perintah hilang atau terdeteksi replay' };
  }

  const timestamp = typeof msg.timestamp === 'number' ? msg.timestamp : now;
  if (Math.abs(now - timestamp) > 120_000) {
    return { ok: false, auditAction: 'LIVE_REPLAY_BLOCKED', reason: 'Timestamp perintah kontrol berada di luar jendela waktu aman' };
  }

  const command = typeof msg.command === 'string' ? msg.command.trim().toUpperCase() : '';
  if (!ALLOWED_LIVE_CONTROL_COMMANDS.has(command)) {
    return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: `Perintah kontrol '${command}' tidak dikenali` };
  }

  const checkNorm = (v: unknown, fallback = 0.5): number | null => {
    if (v === undefined || v === null) return fallback;
    if (typeof v !== 'number' || !Number.isFinite(v) || v < 0 || v > 1) return null;
    return v;
  };

  const sanitized: Record<string, unknown> = {
    type: 'live:control',
    sessionId: live.sessionId,
    controlToken,
    seq,
    nonce,
    timestamp: now,
    command,
  };

  if (command === 'TAP' || command === 'DOUBLE_TAP' || command === 'LONG_PRESS') {
    const x = checkNorm(msg.x, -1);
    const y = checkNorm(msg.y, -1);
    if (x === null || y === null || x < 0 || y < 0) {
      return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Koordinat sentuhan tidak valid' };
    }
    sanitized.x = x;
    sanitized.y = y;
  } else if (command === 'SWIPE' || command === 'SCROLL') {
    const x = checkNorm(msg.x, -1);
    const y = checkNorm(msg.y, -1);
    const x2 = checkNorm(msg.x2, x ?? -1);
    const y2 = checkNorm(msg.y2, -1);
    if (x === null || y === null || x2 === null || y2 === null || x < 0 || y < 0 || y2 < 0) {
      return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Koordinat geser/scroll tidak valid' };
    }
    const durationMs = typeof msg.durationMs === 'number'
      ? Math.max(80, Math.min(1200, Math.round(msg.durationMs)))
      : 280;
    sanitized.x = x;
    sanitized.y = y;
    sanitized.x2 = x2;
    sanitized.y2 = y2;
    sanitized.durationMs = durationMs;
  } else if (command === 'TEXT_INPUT') {
    const rawText = typeof msg.text === 'string' ? msg.text : '';
    const cleaned = rawText.replace(/[\x00-\x08\x0b\x0c\x0e-\x1f]/g, '').slice(0, 300);
    if (!cleaned) {
      return { ok: false, auditAction: 'LIVE_CONTROL_DENIED', reason: 'Teks input kosong atau tidak valid' };
    }
    sanitized.text = cleaned;
  }

  live.lastControllerSeq = seq;
  live.seenNonces.set(nonce, now);
  if (live.seenNonces.size > 400) {
    for (const [k, ts] of live.seenNonces.entries()) {
      if (now - ts > 120_000) live.seenNonces.delete(k);
    }
  }
  return { ok: true, sanitized };
}

function extractBearerToken(req: Request): string | null {
  const auth = req.headers.authorization;
  if (!auth || !auth.startsWith('Bearer ')) return null;
  return auth.slice(7).trim();
}

function findValidControllerSession(token: string | null): StoredSession | null {
  if (!token) return null;
  const hash = sha256(token);
  const now = Date.now();
  const session = store.sessions.find(
    (s) => s.tokenHash === hash && s.role === 'controller' && !s.revoked && Date.parse(s.expiresAt) > now
  );
  if (session) {
    session.lastSeenAt = new Date().toISOString();
  }
  return session ?? null;
}

function requireControllerAuth(req: Request, res: Response, next: NextFunction): void {
  const token = extractBearerToken(req);
  const session = findValidControllerSession(token);
  if (!session) {
    res.status(401).json({ error: 'Authentication required' });
    return;
  }
  (req as Request & { controllerSession?: StoredSession }).controllerSession = session;
  next();
}

function requireAgentAuth(req: Request, res: Response, next: NextFunction): void {
  const token = extractBearerToken(req);
  if (!token) {
    res.status(401).json({ error: 'Agent bearer token required' });
    return;
  }
  const hash = sha256(token);
  const device = store.devices.find((d) => d.agentTokenHash === hash && !d.revoked);
  if (!device) {
    res.status(401).json({ error: 'Invalid or revoked agent credentials' });
    return;
  }
  (req as Request & { agentDevice?: StoredDevice }).agentDevice = device;
  next();
}

function createControllerSession(
  ip: string,
  label: string,
  user?: { id: string; role: 'admin' | 'operator' | 'member' } | null
): { token: string; session: StoredSession } {
  const token = crypto.randomBytes(32).toString('hex');
  const now = new Date();
  const expires = new Date(now.getTime() + 12 * 60 * 60 * 1000);
  const session: StoredSession = {
    id: crypto.randomUUID(),
    tokenHash: sha256(token),
    role: 'controller',
    label,
    userId: user?.id ?? null,
    userRole: user?.role ?? 'admin',
    deviceId: null,
    ip,
    createdAt: now.toISOString(),
    lastSeenAt: now.toISOString(),
    expiresAt: expires.toISOString(),
    revoked: false,
  };
  store.sessions.unshift(session);
  if (store.sessions.length > 100) {
    store.sessions = store.sessions.slice(0, 100);
  }
  saveStore(store);
  return { token, session };
}

function generateSixDigitPin(): string {
  const num = crypto.randomInt(100000, 999999);
  return String(num);
}

function buildProjectTree(dirPath: string, baseDir: string): Array<Record<string, unknown>> {
  if (!fs.existsSync(dirPath)) return [];
  const entries = fs.readdirSync(dirPath, { withFileTypes: true }).sort((a, b) => {
    if (a.isDirectory() && !b.isDirectory()) return -1;
    if (!a.isDirectory() && b.isDirectory()) return 1;
    return a.name.localeCompare(b.name);
  });
  return entries.map((entry) => {
    const full = path.join(dirPath, entry.name);
    const rel = path.relative(baseDir, full).replace(/\\/g, '/');
    if (entry.isDirectory()) {
      return {
        name: entry.name,
        path: rel,
        type: 'dir',
        children: buildProjectTree(full, baseDir),
      };
    }
    const stat = fs.statSync(full);
    return {
      name: entry.name,
      path: rel,
      type: 'file',
      size: stat.size,
    };
  });
}

function addDirToZip(zipFolder: JSZip, dirPath: string): void {
  if (!fs.existsSync(dirPath)) return;
  const entries = fs.readdirSync(dirPath, { withFileTypes: true });
  for (const entry of entries) {
    if (
      entry.name === 'node_modules' ||
      entry.name === 'build' ||
      entry.name === '.gradle' ||
      entry.name === '.git'
    ) {
      continue;
    }
    const full = path.join(dirPath, entry.name);
    if (entry.isDirectory()) {
      const sub = zipFolder.folder(entry.name);
      if (sub) addDirToZip(sub, full);
    } else {
      zipFolder.file(entry.name, fs.readFileSync(full));
    }
  }
}

async function startServer(): Promise<void> {
  const app = express();
  app.set('trust proxy', 1);
  app.use(express.json({ limit: '1mb' }));

  const server = http.createServer(app);
  const wss = new WebSocketServer({ noServer: true });

  app.get('/api/health', (_req, res) => {
    res.json({ status: 'ok', service: 'ghosteck-server', timestamp: new Date().toISOString() });
  });

  app.get('/api/app/latest-manifest', async (req, res) => {
    const refresh = req.query.refresh === '1' || req.query.refresh === 'true';
    const manifest = await fetchLatestAppReleaseManifest(refresh);
    if (!manifest) {
      res.status(503).json({ error: 'Manifest pembaruan GitHub belum tersedia' });
      return;
    }
    res.setHeader('Cache-Control', 'no-store');
    res.json(manifest);
  });

  app.get('/api/auth/status', (req, res) => {
    const token = extractBearerToken(req);
    const session = findValidControllerSession(token);
    res.json({
      needsSetup: false,
      envConfigured: true,
      adminPinProtected: true,
      authenticated: Boolean(session),
      sessionId: session?.id ?? null,
      userCount: store.users ? store.users.length : (store.adminAuth ? 1 : 0),
    });
  });

  app.post('/api/auth/setup', (_req, res) => {
    res.status(409).json({ error: 'Admin passcode is already configured' });
  });
  // Open initial setup removed; system uses server-side Admin PIN verification.

  app.post('/api/auth/login', (req, res) => {
    const ip = req.ip || 'unknown';
    const now = Date.now();
    const rate = loginAttempts.get(ip);
    if (rate && rate.resetAt > now && rate.count >= 8) {
      const waitSec = Math.ceil((rate.resetAt - now) / 1000);
      res.status(429).json({ error: `Too many login attempts. Retry in ${waitSec}s.` });
      return;
    }

    const rawPasscode = typeof req.body?.passcode === 'string'
      ? req.body.passcode
      : (typeof req.body?.password === 'string' ? req.body.password : '');
    const passcode = rawPasscode.trim();
    const username = typeof req.body?.username === 'string' ? req.body.username.trim() : '';
    const clientType = typeof req.body?.clientType === 'string' ? req.body.clientType.trim().toLowerCase() : 'apk';
    let label = typeof req.body?.label === 'string' && req.body.label.trim() ? req.body.label.trim().slice(0, 60) : '';
    if (!passcode) {
      res.status(400).json({ error: 'Kata sandi atau PIN wajib diisi' });
      return;
    }
    if (clientType === 'apk' && !username) {
      res.status(400).json({ error: 'Nama pengguna dan kata sandi wajib diisi untuk masuk aplikasi.' });
      return;
    }

    let valid = false;
    let matchedUser: UserAccount | null = null;

    // 1. Jika nama pengguna diisi secara eksplisit, cocokan ke pengguna tersebut terlebih dahulu
    if (username && store.users && store.users.length > 0) {
      const candidate = store.users.find((u) => u.name.toLowerCase() === username.toLowerCase());
      if (candidate && verifySecretScrypt(passcode, candidate.salt, candidate.hash)) {
        valid = true;
        matchedUser = candidate;
      }
    }

    // 2. Cocokkan PIN ke semua pengguna terdaftar (hanya jika username tidak diisi)
    if (!valid && !username && store.users && store.users.length > 0) {
      for (const u of store.users) {
        if (verifySecretScrypt(passcode, u.salt, u.hash)) {
          valid = true;
          matchedUser = u;
          break;
        }
      }
    }

    // 3. Verifikasi PIN Admin server (env NEXUS_ADMIN_PASSCODE atau default 6-digit server-side)
    if (!valid && !username) {
      valid = safeCompareStrings(passcode, getAdminPasscode());
      if (valid) {
        matchedUser = {
          id: 'web_admin',
          name: label || 'Admin Utama',
          role: 'admin',
          salt: '',
          hash: '',
          createdAt: new Date().toISOString(),
          lastLoginAt: new Date().toISOString(),
        };
      }
    }

    // 4. Fallback ke legacy store.adminAuth
    if (!valid && store.adminAuth && verifySecretScrypt(passcode, store.adminAuth.salt, store.adminAuth.hash)) {
      valid = true;
      matchedUser = {
        id: 'legacy_admin',
        name: label || 'Pengendali Utama',
        role: 'admin',
        salt: store.adminAuth.salt,
        hash: store.adminAuth.hash,
        createdAt: store.adminAuth.createdAt,
        lastLoginAt: new Date().toISOString(),
      };
    }

    if (!valid || !matchedUser) {
      const nextCount = rate && rate.resetAt > now ? rate.count + 1 : 1;
      loginAttempts.set(ip, { count: nextCount, resetAt: rate && rate.resetAt > now ? rate.resetAt : now + 5 * 60 * 1000 });
      appendAudit({
        actorType: 'system',
        actorLabel: ip,
        deviceId: null,
        deviceName: null,
        action: 'CONTROLLER_LOGIN_FAILED',
        target: clientType === 'web' ? 'Web Admin Console' : 'Controller APK',
        status: 'denied',
        details: `Failed login attempt (${nextCount}/8)${username ? ` for user '${username}'` : ''}`,
      });
      res.status(401).json({ error: 'PIN verifikasi salah. Silakan periksa kembali.' });
      return;
    }

    // Konsol Web / Backend Wispbyte hanya dapat dibuka oleh Admin
    if (clientType === 'web' && matchedUser.role !== 'admin') {
      appendAudit({
        actorType: 'system',
        actorLabel: matchedUser.name,
        deviceId: null,
        deviceName: null,
        action: 'WEB_ADMIN_ACCESS_DENIED',
        target: 'Web Admin Console',
        status: 'denied',
        details: `Pengguna '${matchedUser.name}' (${matchedUser.role}) ditolak masuk ke panel admin web`,
      });
      res.status(403).json({
        error: 'Halaman web ini hanya untuk Admin pemilik. Gunakan aplikasi GHOSTECK REMOTE (Distrax) di Android untuk masuk dengan PIN Anda.',
      });
      return;
    }

    matchedUser.lastLoginAt = new Date().toISOString();
    label = matchedUser.name;
    loginAttempts.delete(ip);
    const { token, session } = createControllerSession(ip, label, matchedUser);
    saveStore(store);
    appendAudit({
      actorType: 'controller',
      actorLabel: label,
      deviceId: null,
      deviceName: null,
      action: 'CONTROLLER_LOGIN',
      target: 'Controller Console',
      status: 'success',
      details: `Operator '${label}' (${matchedUser.role}) berhasil login ke konsol`,
    });
    res.json({
      token,
      sessionId: session.id,
      user: {
        id: matchedUser.id,
        name: matchedUser.name,
        role: matchedUser.role,
      },
    });
  });

  app.post('/api/auth/register', (req, res) => {
    const ip = req.ip || 'unknown';
    const now = Date.now();
    const rate = registerAttempts.get(ip);
    if (rate && rate.resetAt > now && rate.count >= 6) {
      const waitSec = Math.ceil((rate.resetAt - now) / 1000);
      res.status(429).json({ error: `Terlalu banyak pendaftaran. Coba lagi dalam ${waitSec} detik.` });
      return;
    }

    const username = typeof req.body?.username === 'string'
      ? req.body.username.trim()
      : (typeof req.body?.name === 'string' ? req.body.name.trim() : '');
    const password = typeof req.body?.password === 'string'
      ? req.body.password.trim()
      : (typeof req.body?.passcode === 'string' ? req.body.passcode.trim() : '');

    if (!username || username.length < 3 || username.length > 40 || /[\x00-\x1f<>]/.test(username)) {
      res.status(400).json({ error: 'Nama pengguna harus antara 3 sampai 40 karakter.' });
      return;
    }
    if (!password || password.length < 6 || password.length > 64) {
      res.status(400).json({ error: 'Kata sandi minimal 6 karakter.' });
      return;
    }
    if (safeCompareStrings(password, getAdminPasscode())) {
      res.status(400).json({ error: 'Gunakan kata sandi pribadi Anda sendiri.' });
      return;
    }

    if (!store.users) store.users = [];
    if (store.users.some((u) => u.name.toLowerCase() === username.toLowerCase())) {
      res.status(409).json({ error: `Nama pengguna '${username}' sudah terdaftar. Silakan pilih nama lain atau masuk.` });
      return;
    }

    const nextCount = rate && rate.resetAt > now ? rate.count + 1 : 1;
    registerAttempts.set(ip, {
      count: nextCount,
      resetAt: rate && rate.resetAt > now ? rate.resetAt : now + 15 * 60 * 1000,
    });

    const { salt, hash } = hashSecretScrypt(password);
    const createdAt = new Date().toISOString();
    const newUser: UserAccount = {
      id: crypto.randomUUID(),
      name: username,
      role: 'member',
      salt,
      hash,
      createdAt,
      lastLoginAt: createdAt,
      registeredVia: 'apk',
    };
    store.users.push(newUser);
    const { token, session } = createControllerSession(ip, username, newUser);
    saveStore(store);

    appendAudit(
      {
        actorType: 'controller',
        actorLabel: username,
        deviceId: null,
        deviceName: null,
        action: 'USER_REGISTERED',
        target: username,
        status: 'success',
        details: `Pengguna '${username}' membuat akun baru dari aplikasi Android`,
      },
      '__ADMIN_OR_OPERATOR__'
    );
    broadcastToControllers({ type: 'users:updated' }, '__ADMIN_OR_OPERATOR__');

    res.status(201).json({
      token,
      sessionId: session.id,
      user: {
        id: newUser.id,
        name: newUser.name,
        role: newUser.role,
      },
    });
  });

  app.post('/api/auth/logout', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    session.revoked = true;
    saveStore(store);
    const sockets = controllerSockets.get(session.id);
    if (sockets) {
      for (const ws of sockets) {
        ws.close(4001, 'Logged out');
      }
      controllerSockets.delete(session.id);
    }
    res.json({ ok: true });
  });

  // API Pengelolaan Multi-Pengguna / Operator
  app.get('/api/users', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const isAdmin = !session?.userRole || session.userRole === 'admin';
    const allUsers = store.users || [];
    const now = Date.now();
    const list = (isAdmin
      ? allUsers
      : allUsers.filter((u) => u.id === session?.userId)
    ).map((u) => {
      const deviceCount = store.devices.filter((d) => !d.revoked && d.ownerUserId === u.id).length;
      const activityCount = store.auditLogs.filter(
        (l) => l.actorLabel.toLowerCase() === u.name.toLowerCase()
      ).length;
      const userSessions = store.sessions.filter(
        (s) => !s.revoked && s.userId === u.id && Date.parse(s.expiresAt) > now
      );
      const onlineNow = userSessions.some((s) => (controllerSockets.get(s.id)?.size ?? 0) > 0);
      return {
        id: u.id,
        name: u.name,
        role: u.role,
        createdAt: u.createdAt,
        lastLoginAt: u.lastLoginAt,
        registeredVia: u.registeredVia || 'admin',
        deviceCount,
        activityCount,
        activeSessions: userSessions.length,
        onlineNow,
      };
    });
    res.json({
      currentUser: {
        id: session?.userId || 'admin',
        name: session?.label || 'Pengendali Utama',
        role: session?.userRole || 'admin',
      },
      users: list,
    });
  });

  app.post('/api/users', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat menambahkan pengguna baru' });
      return;
    }

    const name = typeof req.body?.name === 'string' ? req.body.name.trim() : '';
    const pin = typeof req.body?.pin === 'string' ? req.body.pin.trim() : (typeof req.body?.passcode === 'string' ? req.body.passcode.trim() : '');
    const rawRole = typeof req.body?.role === 'string' ? req.body.role.trim().toLowerCase() : 'member';
    const role: 'admin' | 'operator' | 'member' =
      rawRole === 'admin' ? 'admin' : rawRole === 'operator' ? 'operator' : 'member';

    if (!name || name.length < 2 || name.length > 50) {
      res.status(400).json({ error: 'Nama pengguna harus antara 2 sampai 50 karakter' });
      return;
    }
    if (!pin || pin.length < 6 || pin.length > 64) {
      res.status(400).json({ error: 'PIN pengguna minimal 6 digit angka' });
      return;
    }
    if (!store.users) store.users = [];
    if (store.users.some((u) => u.name.toLowerCase() === name.toLowerCase())) {
      res.status(409).json({ error: `Pengguna dengan nama '${name}' sudah terdaftar` });
      return;
    }
    if (
      store.users.some((u) => verifySecretScrypt(pin, u.salt, u.hash)) ||
      safeCompareStrings(pin, getAdminPasscode())
    ) {
      res.status(409).json({ error: 'PIN ini sudah dipakai oleh pengguna lain. Gunakan PIN angka yang berbeda.' });
      return;
    }

    const { salt, hash } = hashSecretScrypt(pin);
    const newUser: UserAccount = {
      id: crypto.randomUUID(),
      name,
      role,
      salt,
      hash,
      createdAt: new Date().toISOString(),
      lastLoginAt: null,
    };
    store.users.push(newUser);
    saveStore(store);

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Admin',
      deviceId: null,
      deviceName: null,
      action: 'USER_CREATED',
      target: name,
      status: 'success',
      details: `Pengguna '${name}' (${role}) ditambahkan dengan PIN pribadi`,
    });

    res.status(201).json({
      user: {
        id: newUser.id,
        name: newUser.name,
        role: newUser.role,
        createdAt: newUser.createdAt,
        lastLoginAt: null,
      },
    });
  });

  app.put('/api/users/:id/pin', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const { id } = req.params;
    const targetId = id === 'me' && session?.userId ? session.userId : id;
    const isAdmin = !session?.userRole || session.userRole === 'admin';
    if (!isAdmin && session?.userId !== targetId) {
      res.status(403).json({ error: 'Anda hanya dapat mengubah PIN Anda sendiri' });
      return;
    }

    const pin = typeof req.body?.pin === 'string' ? req.body.pin.trim() : (typeof req.body?.passcode === 'string' ? req.body.passcode.trim() : '');
    if (!pin || pin.length < 6 || pin.length > 64) {
      res.status(400).json({ error: 'PIN baru minimal 6 digit angka' });
      return;
    }
    const user = store.users?.find((u) => u.id === targetId);
    if (!user) {
      res.status(404).json({ error: 'Pengguna tidak ditemukan' });
      return;
    }
    if (
      (store.users || []).some((u) => u.id !== targetId && verifySecretScrypt(pin, u.salt, u.hash)) ||
      safeCompareStrings(pin, getAdminPasscode())
    ) {
      res.status(409).json({ error: 'PIN ini sudah dipakai oleh pengguna lain. Gunakan PIN angka yang berbeda.' });
      return;
    }

    const { salt, hash } = hashSecretScrypt(pin);
    user.salt = salt;
    user.hash = hash;
    saveStore(store);

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Admin',
      deviceId: null,
      deviceName: null,
      action: 'USER_PIN_UPDATED',
      target: user.name,
      status: 'success',
      details: `PIN pribadi untuk '${user.name}' berhasil diperbarui`,
    });

    res.json({ ok: true, message: `Kata sandi/PIN untuk '${user.name}' berhasil diperbarui` });
  });

  app.put('/api/users/:id/role', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat mengubah peran pengguna' });
      return;
    }
    const { id } = req.params;
    const rawRole = typeof req.body?.role === 'string' ? req.body.role.trim().toLowerCase() : '';
    if (rawRole !== 'admin' && rawRole !== 'operator' && rawRole !== 'member') {
      res.status(400).json({ error: 'Peran pengguna tidak valid' });
      return;
    }
    const user = store.users?.find((u) => u.id === id);
    if (!user) {
      res.status(404).json({ error: 'Pengguna tidak ditemukan' });
      return;
    }
    user.role = rawRole;
    for (const s of store.sessions) {
      if (s.userId === id) s.userRole = rawRole;
    }
    saveStore(store);
    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Admin',
      deviceId: null,
      deviceName: null,
      action: 'USER_ROLE_UPDATED',
      target: user.name,
      status: 'success',
      details: `Peran '${user.name}' diubah menjadi ${rawRole}`,
    });
    res.json({ ok: true, role: rawRole });
  });

  app.delete('/api/users/:id', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat menghapus akun pengguna' });
      return;
    }

    const { id } = req.params;
    const user = store.users?.find((u) => u.id === id);
    if (!user) {
      res.status(404).json({ error: 'Pengguna tidak ditemukan' });
      return;
    }
    if (user.role === 'admin') {
      const adminCount = (store.users || []).filter((u) => u.role === 'admin').length;
      if (adminCount <= 1 && !isEnvPasscodeConfigured()) {
        res.status(400).json({ error: 'Tidak dapat menghapus satu-satunya Admin pengendali sistem' });
        return;
      }
    }
    store.users = (store.users || []).filter((u) => u.id !== id);
    for (const s of store.sessions) {
      if (s.userId === id) s.revoked = true;
    }
    saveStore(store);

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Admin',
      deviceId: null,
      deviceName: null,
      action: 'USER_DELETED',
      target: user.name,
      status: 'success',
      details: `Pengguna '${user.name}' telah dihapus dari sistem`,
    });

    res.json({ ok: true });
  });

  app.get('/api/devices', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const activeDevices = store.devices
      .filter((d) => !d.revoked && canUserAccessDevice(session, d))
      .map(sanitizeDeviceForClient);
    res.json({ devices: activeDevices });
  });

  app.post('/api/pairing/create', requireControllerAuth, async (req, res) => {
    const now = Date.now();
    for (const [id, rec] of pairingMap.entries()) {
      if (Date.parse(rec.expiresAt) < now && rec.status !== 'approved') {
        rec.status = 'expired';
        pairingByPin.delete(rec.pin);
        pairingMap.delete(id);
      }
    }

    const id = crypto.randomUUID();
    let pin = generateSixDigitPin();
    while (pairingByPin.has(pin)) {
      pin = generateSixDigitPin();
    }

    const protocol = req.headers['x-forwarded-proto'] || req.protocol || 'https';
    const host = req.headers['x-forwarded-host'] || req.headers.host || `localhost:${PORT}`;
    const serverUrl = `${protocol}://${host}`;
    const qrObj = {
      type: 'NEXUS_REMOTE_PAIR_V1',
      pairingId: id,
      pin,
      serverUrl,
      expiresAt: new Date(now + 5 * 60 * 1000).toISOString(),
    };
    const qrPayload = JSON.stringify(qrObj);
    const qrDataUrl = await QRCode.toDataURL(qrPayload, {
      margin: 2,
      width: 240,
      color: { dark: '#0F172A', light: '#F8FAFC' },
    });

    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const record: PairingRecord = {
      id,
      pin,
      qrPayload,
      qrDataUrl,
      status: 'waiting_agent',
      agentWaitToken: crypto.randomBytes(24).toString('hex'),
      creatorUserId: session?.userId ?? null,
      createdAt: new Date(now).toISOString(),
      expiresAt: qrObj.expiresAt,
    };

    pairingMap.set(id, record);
    pairingByPin.set(pin, id);

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Controller',
      deviceId: null,
      deviceName: null,
      action: 'PAIRING_CODE_GENERATED',
      target: `PIN ${pin}`,
      status: 'success',
      details: 'Generated 5-minute pairing PIN and QR payload',
    });

    res.json({
      pairing: {
        id: record.id,
        pin: record.pin,
        qrPayload: record.qrPayload,
        qrDataUrl: record.qrDataUrl,
        status: record.status,
        createdAt: record.createdAt,
        expiresAt: record.expiresAt,
      },
    });
  });

  app.get('/api/pairing/pending', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const now = Date.now();
    const list: Array<Record<string, unknown>> = [];
    for (const rec of pairingMap.values()) {
      if (Date.parse(rec.expiresAt) > now && (rec.status === 'waiting_agent' || rec.status === 'pending_approval')) {
        if (session?.userRole === 'member' && rec.creatorUserId !== session.userId) {
          continue;
        }
        list.push({
          id: rec.id,
          pin: rec.pin,
          qrPayload: rec.qrPayload,
          qrDataUrl: rec.qrDataUrl,
          status: rec.status,
          deviceName: rec.deviceName,
          model: rec.model,
          androidVersion: rec.androidVersion,
          connectionType: rec.connectionType,
          createdAt: rec.createdAt,
          expiresAt: rec.expiresAt,
        });
      }
    }
    res.json({ pairings: list });
  });

  // Public Agent endpoint: Agent enters Pairing PIN or QR pairingId + its metadata
  app.post('/api/pairing/agent-request', (req, res) => {
    const pin = typeof req.body?.pin === 'string' ? req.body.pin.trim() : '';
    const pairingIdFromBody = typeof req.body?.pairingId === 'string' ? req.body.pairingId.trim() : '';
    const pairingId = pairingIdFromBody || pairingByPin.get(pin) || '';
    const rec = pairingMap.get(pairingId);

    if (!rec || (pin && rec.pin !== pin)) {
      res.status(404).json({ error: 'Invalid or expired pairing PIN' });
      return;
    }
    if (Date.parse(rec.expiresAt) < Date.now()) {
      rec.status = 'expired';
      res.status(410).json({ error: 'Pairing code has expired' });
      return;
    }
    if (rec.status !== 'waiting_agent') {
      res.status(409).json({ error: 'Pairing request already claimed' });
      return;
    }

    const deviceName = typeof req.body?.deviceName === 'string' && req.body.deviceName.trim()
      ? req.body.deviceName.trim().slice(0, 64)
      : 'Android Target Device';
    const model = typeof req.body?.model === 'string' && req.body.model.trim()
      ? req.body.model.trim().slice(0, 64)
      : 'Pixel 8 Pro';
    const androidVersion = typeof req.body?.androidVersion === 'string' && req.body.androidVersion.trim()
      ? req.body.androidVersion.trim().slice(0, 20)
      : '15';
    const connectionType: ConnectionType = req.body?.connectionType === 'wifi-local' ? 'wifi-local' : 'internet';
    const emergencyPin = typeof req.body?.emergencyPin === 'string' ? req.body.emergencyPin.trim() : '';

    if (emergencyPin && !/^\d{6,8}$/.test(emergencyPin)) {
      res.status(400).json({ error: 'Owner Emergency PIN must be 6 to 8 digits' });
      return;
    }

    const incomingApps: TargetAppInfo[] = Array.isArray(req.body?.apps)
      ? req.body.apps.slice(0, 120).map((a: Record<string, unknown>) => {
          const pkg = String(a?.packageName || '').trim();
          const critical = SYSTEM_CRITICAL_PACKAGES.has(pkg);
          return {
            packageName: pkg,
            name: String(a?.name || pkg).slice(0, 80),
            category: String(a?.category || 'App').slice(0, 40),
            version: String(a?.version || '1.0').slice(0, 24),
            isSystemCritical: critical,
            locked: false,
            lockStatus: 'UNLOCKED' as AppLockStatus,
            lockMode: 'NONE' as AppLockMode,
            lockError: null,
            desiredLocked: false,
            lockedAt: null,
            lockedBy: null,
            iconKey: String(a?.iconKey || 'app').slice(0, 32),
          };
        }).filter((a: TargetAppInfo) => a.packageName.length > 0)
      : [];

    rec.status = 'pending_approval';
    rec.deviceName = deviceName;
    rec.model = model;
    rec.manufacturer = typeof req.body?.manufacturer === 'string' ? req.body.manufacturer.trim().slice(0, 64) : '';
    rec.androidVersion = androidVersion;
    rec.sdkVersion = typeof req.body?.sdkVersion === 'number' ? req.body.sdkVersion : 35;
    rec.agentVersion = typeof req.body?.agentVersion === 'string' ? req.body.agentVersion.trim().slice(0, 24) : '1.0.0';
    rec.connectionType = connectionType;
    rec.isDeviceOwner = Boolean(req.body?.isDeviceOwner);
    rec.hasAccessibilityPermission = req.body?.hasAccessibilityPermission === true;
    rec.hasOverlayPermission = req.body?.hasOverlayPermission === true;
    rec.hasAdminPermission = req.body?.hasAdminPermission === true;
    rec.hasLocationPermission = req.body?.hasLocationPermission === true;
    rec.hasBackgroundLocationPermission = req.body?.hasBackgroundLocationPermission === true;
    rec.gpsEnabled = req.body?.gpsEnabled === true;
    rec.apps = incomingApps;
    rec.emergencyPin = emergencyPin || undefined;

    broadcastToControllers(
      {
        type: 'pairing:pending_approval',
        pairing: {
          id: rec.id,
          pin: rec.pin,
          status: rec.status,
          deviceName: rec.deviceName,
          model: rec.model,
          androidVersion: rec.androidVersion,
          connectionType: rec.connectionType,
          createdAt: rec.createdAt,
          expiresAt: rec.expiresAt,
        },
      },
      rec.creatorUserId ?? null
    );

    appendAudit(
      {
        actorType: 'agent',
        actorLabel: deviceName,
        deviceId: null,
        deviceName,
        action: 'PAIRING_REQUESTED',
        target: `PIN ${rec.pin}`,
        status: 'success',
        details: `${model} (Android ${androidVersion}) requested pairing approval`,
      },
      rec.creatorUserId ?? null
    );

    res.json({
      pairingId: rec.id,
      waitToken: rec.agentWaitToken,
      status: rec.status,
    });
  });

  // Agent polls pairing status if WS is unavailable during pairing handoff
  app.get('/api/pairing/status/:id', (req, res) => {
    const rec = pairingMap.get(req.params.id);
    const waitToken = req.headers['x-wait-token'];
    if (!rec || waitToken !== rec.agentWaitToken) {
      res.status(404).json({ error: 'Pairing record not found' });
      return;
    }
    if (rec.status === 'approved') {
      res.json({
        status: 'approved',
        deviceId: rec.issuedDeviceId,
        agentToken: rec.issuedAgentToken,
      });
      return;
    }
    res.json({ status: rec.status });
  });

  app.post('/api/pairing/approve', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const pairingId = typeof req.body?.pairingId === 'string' ? req.body.pairingId : '';
    const rec = pairingMap.get(pairingId);
    if (!rec || rec.status !== 'pending_approval') {
      res.status(404).json({ error: 'Pending pairing request not found' });
      return;
    }
    if (session?.userRole === 'member' && rec.creatorUserId !== session.userId) {
      res.status(403).json({ error: 'Anda tidak memiliki akses ke permintaan pemasangan ini' });
      return;
    }

    const deviceId = crypto.randomUUID();
    const agentToken = crypto.randomBytes(32).toString('hex');
    const nowIso = new Date().toISOString();
    const pinPair = rec.emergencyPin ? hashSecretScrypt(rec.emergencyPin) : null;
    const pbkdf2Pair = rec.emergencyPin ? hashPinForAgentPbkdf2(rec.emergencyPin) : null;

    const device: StoredDevice = {
      id: deviceId,
      name: rec.deviceName || 'Android Target',
      model: rec.model || 'Android Device',
      manufacturer: rec.manufacturer || '',
      androidVersion: rec.androidVersion || '15',
      sdkVersion: rec.sdkVersion || 35,
      uptimeMs: 0,
      agentVersion: rec.agentVersion || '1.0.0',
      connectionType: rec.connectionType || 'internet',
      batteryLevel: 0,
      isCharging: false,
      batteryHealth: 'Menunggu Telemetri',
      batteryTempC: 0,
      chargingSource: 'Tidak Diketahui',
      networkType: rec.connectionType === 'wifi-local' ? 'Wi-Fi' : 'Terhubung',
      networkName: '',
      wifiConnected: rec.connectionType === 'wifi-local',
      mobileDataActive: rec.connectionType !== 'wifi-local',
      signalStrengthLevel: null,
      networkAvailable: true,
      storageUsedGb: 0,
      storageTotalGb: 0,
      storageAvailableGb: 0,
      ramTotalMb: 0,
      ramAvailableMb: 0,
      ramUsedMb: 0,
      flashlightOn: false,
      volumeLevel: 50,
      isMuted: false,
      screenLocked: false,
      isDeviceOwner: Boolean(rec.isDeviceOwner),
      hasAccessibilityPermission: Boolean(rec.hasAccessibilityPermission),
      hasOverlayPermission: Boolean(rec.hasOverlayPermission),
      hasAdminPermission: Boolean(rec.hasAdminPermission),
      hasLocationPermission: Boolean(rec.hasLocationPermission),
      hasBackgroundLocationPermission: Boolean(rec.hasBackgroundLocationPermission),
      gpsEnabled: Boolean(rec.gpsEnabled),
      location: null,
      locationHistory: [],
      geofences: [],
      appLockerActive: Boolean(rec.isDeviceOwner || rec.hasAccessibilityPermission),
      enforcementMode: rec.isDeviceOwner
        ? 'DEVICE_OWNER_SUSPEND'
        : rec.hasAccessibilityPermission
        ? 'ACCESSIBILITY_OVERLAY'
        : 'NONE',
      accessibilityStatusReason: rec.hasAccessibilityPermission ? null : 'Izin Aksesibilitas belum aktif',
      emergencyPinSalt: pinPair ? pinPair.salt : null,
      emergencyPinHash: pinPair ? pinPair.hash : null,
      emergencyPinPbkdf2Salt: pbkdf2Pair ? pbkdf2Pair.pbkdf2Salt : null,
      emergencyPinPbkdf2Hash: pbkdf2Pair ? pbkdf2Pair.pbkdf2Hash : null,
      pinFailedAttempts: 0,
      pinLockoutUntil: null,
      activeForegroundApp: null,
      lastConnectedAt: nowIso,
      lastSyncAt: nowIso,
      lastHeartbeatAt: nowIso,
      monitoringHistory: [],
      agentTokenHash: sha256(agentToken),
      pairedAt: nowIso,
      lastSeenAt: nowIso,
      revoked: false,
      ownerUserId: rec.creatorUserId ?? null,
      apps: rec.apps && rec.apps.length > 0 ? rec.apps : [],
    };

    store.devices.unshift(device);
    store.sessions.unshift({
      id: crypto.randomUUID(),
      tokenHash: sha256(agentToken),
      role: 'agent',
      label: `${device.name} (${device.model})`,
      deviceId: device.id,
      ip: req.ip || 'agent',
      createdAt: nowIso,
      lastSeenAt: nowIso,
      expiresAt: new Date(Date.now() + 365 * 24 * 60 * 60 * 1000).toISOString(),
      revoked: false,
    });
    saveStore(store);

    rec.status = 'approved';
    rec.issuedDeviceId = deviceId;
    rec.issuedAgentToken = agentToken;
    pairingByPin.delete(rec.pin);

    const waitWs = pairingWaitSockets.get(rec.id);
    if (waitWs && waitWs.readyState === WebSocket.OPEN) {
      waitWs.send(JSON.stringify({ type: 'pairing:approved', deviceId, agentToken }));
    }

    const clientDevice = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:paired', device: clientDevice }, device.ownerUserId);

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Controller',
      deviceId: device.id,
      deviceName: device.name,
      action: 'PAIRING_APPROVED',
      target: device.name,
      status: 'success',
      details: `Approved pairing for ${device.model} via ${device.connectionType}`,
    });

    res.json({ device: clientDevice });
  });

  // ── Multi-Account Deferred Invite Links (Auto-copy clipboard + 1st-open auto-connect) ──
  const INVITE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const generateInviteCode = (): string => {
    const bytes = crypto.randomBytes(8);
    let body = '';
    for (let i = 0; i < 8; i++) {
      body += INVITE_ALPHABET[bytes[i] % INVITE_ALPHABET.length];
    }
    return `NX-${body.slice(0, 4)}-${body.slice(4)}`;
  };
  const normalizeInviteCode = (raw: string): string => raw.trim().toUpperCase().replace(/[^A-Z0-9-]/g, '').slice(0, 20);
  const resolvePublicServerUrl = (req: Request): string => {
    const envUrl = String(process.env.APP_URL || '').trim().replace(/\/+$/, '');
    const protoHeader = String(req.headers['x-forwarded-proto'] || '').split(',')[0].trim();
    const hostHeader = String(req.headers['x-forwarded-host'] || req.get('host') || '').split(',')[0].trim();
    if (hostHeader) {
      const proto = protoHeader || (req.secure ? 'https' : 'http');
      return `${proto}://${hostHeader}`.replace(/\/+$/, '');
    }
    return envUrl;
  };
  const buildInvitePayload = async (req: Request, invite: DeviceInviteRecord) => {
    const serverUrl = resolvePublicServerUrl(req);
    const joinUrl = `${serverUrl}/join?code=${encodeURIComponent(invite.code)}`;
    const deepLinkUrl = `nexusagent://join?code=${encodeURIComponent(invite.code)}&server=${encodeURIComponent(serverUrl)}`;
    const clipboardPayload = `NEXUS_INVITE|v1|${serverUrl}|${invite.code}`;
    const manifest = await fetchLatestAppReleaseManifest().catch(() => null);
    const agentDownloadUrl = manifest?.agentUrl || `https://github.com/${DEFAULT_GITHUB_REPO}/releases/latest`;
    const nowMs = Date.now();
    const status: 'active' | 'used' | 'expired' | 'revoked' = invite.revoked
      ? 'revoked'
      : Date.parse(invite.expiresAt) <= nowMs
      ? 'expired'
      : invite.usedCount >= invite.maxUses
      ? 'used'
      : 'active';
    return {
      code: invite.code,
      ownerName: invite.ownerName,
      createdAt: invite.createdAt,
      expiresAt: invite.expiresAt,
      maxUses: invite.maxUses,
      usedCount: invite.usedCount,
      revoked: invite.revoked,
      status,
      serverUrl,
      joinUrl,
      deepLinkUrl,
      clipboardPayload,
      agentDownloadUrl,
      versionName: manifest?.versionName || null,
    };
  };

  app.post('/api/invites/create', requireControllerAuth, async (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const ownerUserId = session?.userId || 'usr_admin_default';
    const ownerUser = (store.users || []).find((u) => u.id === ownerUserId);
    const ownerName = ownerUser?.name || session?.label || 'Pengendali GHOSTECK';

    const requestedHours = Number(req.body?.expiresInHours);
    const expiresInHours = Number.isFinite(requestedHours) ? Math.min(Math.max(requestedHours, 1), 168) : 24;
    const requestedMaxUses = Number(req.body?.maxUses);
    const maxUses = Number.isFinite(requestedMaxUses) ? Math.min(Math.max(Math.trunc(requestedMaxUses), 1), 20) : 1;

    if (!Array.isArray(store.invites)) store.invites = [];
    // Prune expired invites older than 7 days to keep store compact
    const pruneCutoff = Date.now() - 7 * 24 * 60 * 60 * 1000;
    store.invites = store.invites.filter((inv) => Date.parse(inv.expiresAt) > pruneCutoff);

    let code = generateInviteCode();
    while (store.invites.some((i) => i.code === code)) {
      code = generateInviteCode();
    }
    const nowIso = new Date().toISOString();
    const invite: DeviceInviteRecord = {
      code,
      ownerUserId,
      ownerName,
      createdAt: nowIso,
      expiresAt: new Date(Date.now() + expiresInHours * 60 * 60 * 1000).toISOString(),
      maxUses,
      usedCount: 0,
      revoked: false,
      claimedDeviceIds: [],
    };
    store.invites.unshift(invite);
    saveStore(store);

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || ownerName,
      deviceId: null,
      deviceName: null,
      action: 'INVITE_CREATED',
      target: code,
      status: 'success',
      details: `Membuat tautan undangan otomatis (${maxUses}x pakai, aktif ${expiresInHours} jam)`,
    }, ownerUserId);

    const payload = await buildInvitePayload(req, invite);
    res.json(payload);
  });

  app.get('/api/invites/mine', requireControllerAuth, async (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const includeHistory = req.query.includeHistory === '1' || req.query.includeHistory === 'true';
    const now = Date.now();
    const list = (store.invites || []).filter((inv) => {
      if (session?.userRole === 'member' && inv.ownerUserId !== session.userId) return false;
      if (includeHistory) return true;
      if (inv.revoked) return false;
      if (Date.parse(inv.expiresAt) <= now) return false;
      if (inv.usedCount >= inv.maxUses) return false;
      return true;
    });
    const out = await Promise.all(list.slice(0, includeHistory ? 30 : 20).map((inv) => buildInvitePayload(req, inv)));
    res.json({ invites: out });
  });

  app.delete('/api/invites/:code', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const code = normalizeInviteCode(String(req.params.code || ''));
    const invite = (store.invites || []).find((inv) => inv.code === code);
    if (!invite) {
      res.status(404).json({ error: 'Kode undangan tidak ditemukan' });
      return;
    }
    if (session?.userRole === 'member' && invite.ownerUserId !== session.userId) {
      res.status(403).json({ error: 'Tidak memiliki akses ke kode undangan ini' });
      return;
    }
    invite.revoked = true;
    saveStore(store);
    res.json({ ok: true, code });
  });

  app.get('/api/invites/public/:code', async (req, res) => {
    const code = normalizeInviteCode(String(req.params.code || ''));
    const invite = (store.invites || []).find((inv) => inv.code === code);
    if (!invite) {
      res.status(404).json({ valid: false, error: 'Kode undangan tidak ditemukan' });
      return;
    }
    if (invite.revoked) {
      res.status(410).json({ valid: false, error: 'Kode undangan telah dicabut' });
      return;
    }
    if (Date.parse(invite.expiresAt) <= Date.now()) {
      res.status(410).json({ valid: false, error: 'Kode undangan sudah kedaluwarsa' });
      return;
    }
    if (invite.usedCount >= invite.maxUses) {
      res.status(410).json({ valid: false, error: 'Kode undangan sudah digunakan' });
      return;
    }
    const payload = await buildInvitePayload(req, invite);
    res.json({ valid: true, ...payload });
  });

  app.post('/api/invites/claim', (req, res) => {
    const ipKey = String(req.ip || 'unknown');
    const now = Date.now();
    const attempt = inviteClaimAttempts.get(ipKey);
    if (attempt && attempt.resetAt > now && attempt.count >= 25) {
      res.status(429).json({ error: 'Terlalu banyak percobaan. Coba lagi sebentar.' });
      return;
    }
    if (!attempt || attempt.resetAt <= now) {
      inviteClaimAttempts.set(ipKey, { count: 1, resetAt: now + 60_000 });
    } else {
      attempt.count += 1;
    }

    const code = normalizeInviteCode(typeof req.body?.code === 'string' ? req.body.code : '');
    if (!code) {
      res.status(400).json({ error: 'Kode undangan wajib diisi' });
      return;
    }
    const invite = (store.invites || []).find((inv) => inv.code === code);
    if (!invite) {
      res.status(404).json({ error: 'Kode undangan tidak valid' });
      return;
    }
    if (invite.revoked) {
      res.status(410).json({ error: 'Kode undangan telah dicabut oleh pemiliknya' });
      return;
    }
    if (Date.parse(invite.expiresAt) <= now) {
      res.status(410).json({ error: 'Kode undangan sudah kedaluwarsa' });
      return;
    }
    if (invite.usedCount >= invite.maxUses) {
      res.status(409).json({ error: 'Kode undangan sudah pernah dipakai' });
      return;
    }

    const deviceName = typeof req.body?.deviceName === 'string' && req.body.deviceName.trim()
      ? req.body.deviceName.trim().slice(0, 64)
      : 'Android Target';
    const model = typeof req.body?.model === 'string' && req.body.model.trim()
      ? req.body.model.trim().slice(0, 64)
      : 'Android Device';
    const manufacturer = typeof req.body?.manufacturer === 'string' ? req.body.manufacturer.trim().slice(0, 64) : '';
    const androidVersion = typeof req.body?.androidVersion === 'string' && req.body.androidVersion.trim()
      ? req.body.androidVersion.trim().slice(0, 20)
      : '15';
    const sdkVersion = typeof req.body?.sdkVersion === 'number' ? req.body.sdkVersion : 35;
    const agentVersion = typeof req.body?.agentVersion === 'string' ? req.body.agentVersion.trim().slice(0, 24) : '1.0.0';
    const incomingApps: TargetAppInfo[] = Array.isArray(req.body?.apps)
      ? req.body.apps.slice(0, 120).map((a: Record<string, unknown>) => {
          const pkg = String(a?.packageName || '').trim();
          const critical = SYSTEM_CRITICAL_PACKAGES.has(pkg);
          return {
            packageName: pkg,
            name: String(a?.name || pkg).slice(0, 80),
            category: String(a?.category || 'App').slice(0, 40),
            version: String(a?.version || '1.0').slice(0, 24),
            isSystemCritical: critical,
            locked: false,
            lockStatus: 'UNLOCKED' as AppLockStatus,
            lockMode: 'NONE' as AppLockMode,
            lockError: null,
            desiredLocked: false,
            lockedAt: null,
            lockedBy: null,
            iconKey: String(a?.iconKey || 'app').slice(0, 32),
          };
        }).filter((a: TargetAppInfo) => a.packageName.length > 0)
      : [];

    const deviceId = crypto.randomUUID();
    const agentToken = crypto.randomBytes(32).toString('hex');
    const nowIso = new Date().toISOString();
    const isDeviceOwner = Boolean(req.body?.isDeviceOwner);
    const hasAccessibilityPermission = req.body?.hasAccessibilityPermission === true;

    const device: StoredDevice = {
      id: deviceId,
      name: deviceName,
      model,
      manufacturer,
      androidVersion,
      sdkVersion,
      uptimeMs: 0,
      agentVersion,
      connectionType: 'internet',
      batteryLevel: 0,
      isCharging: false,
      batteryHealth: 'Menunggu Telemetri',
      batteryTempC: 0,
      chargingSource: 'Tidak Diketahui',
      networkType: 'Terhubung',
      networkName: '',
      wifiConnected: false,
      mobileDataActive: false,
      signalStrengthLevel: null,
      networkAvailable: true,
      storageUsedGb: 0,
      storageTotalGb: 0,
      storageAvailableGb: 0,
      ramTotalMb: 0,
      ramAvailableMb: 0,
      ramUsedMb: 0,
      flashlightOn: false,
      volumeLevel: 50,
      isMuted: false,
      screenLocked: false,
      isDeviceOwner,
      hasAccessibilityPermission,
      hasOverlayPermission: req.body?.hasOverlayPermission === true,
      hasAdminPermission: req.body?.hasAdminPermission === true,
      hasLocationPermission: req.body?.hasLocationPermission === true,
      hasBackgroundLocationPermission: req.body?.hasBackgroundLocationPermission === true,
      gpsEnabled: req.body?.gpsEnabled === true,
      location: null,
      locationHistory: [],
      geofences: [],
      appLockerActive: Boolean(isDeviceOwner || hasAccessibilityPermission),
      enforcementMode: isDeviceOwner
        ? 'DEVICE_OWNER_SUSPEND'
        : hasAccessibilityPermission
        ? 'ACCESSIBILITY_OVERLAY'
        : 'NONE',
      accessibilityStatusReason: hasAccessibilityPermission ? null : 'Izin Aksesibilitas belum aktif',
      emergencyPinSalt: null,
      emergencyPinHash: null,
      emergencyPinPbkdf2Salt: null,
      emergencyPinPbkdf2Hash: null,
      pinFailedAttempts: 0,
      pinLockoutUntil: null,
      activeForegroundApp: null,
      lastConnectedAt: nowIso,
      lastSyncAt: nowIso,
      lastHeartbeatAt: nowIso,
      monitoringHistory: [],
      agentTokenHash: sha256(agentToken),
      pairedAt: nowIso,
      lastSeenAt: nowIso,
      revoked: false,
      ownerUserId: invite.ownerUserId,
      apps: incomingApps,
    };

    store.devices.unshift(device);
    store.sessions.unshift({
      id: crypto.randomUUID(),
      tokenHash: sha256(agentToken),
      role: 'agent',
      label: `${device.name} (${device.model})`,
      deviceId: device.id,
      ip: req.ip || 'agent',
      createdAt: nowIso,
      lastSeenAt: nowIso,
      expiresAt: new Date(Date.now() + 365 * 24 * 60 * 60 * 1000).toISOString(),
      revoked: false,
    });
    invite.usedCount += 1;
    invite.claimedDeviceIds.push(deviceId);
    saveStore(store);

    const clientDevice = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:paired', device: clientDevice }, device.ownerUserId);

    appendAudit({
      actorType: 'agent',
      actorLabel: device.name,
      deviceId: device.id,
      deviceName: device.name,
      action: 'INVITE_CLAIMED',
      target: invite.code,
      status: 'success',
      details: `Perangkat ${device.model} terhubung otomatis lewat tautan undangan (${invite.ownerName})`,
    }, invite.ownerUserId);

    res.json({
      deviceId,
      agentToken,
      serverBaseUrl: resolvePublicServerUrl(req),
      ownerName: invite.ownerName,
      deviceName: device.name,
    });
  });

  app.post('/api/pairing/reject', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const pairingId = typeof req.body?.pairingId === 'string' ? req.body.pairingId : '';
    const rec = pairingMap.get(pairingId);
    if (!rec) {
      res.status(404).json({ error: 'Pairing request not found' });
      return;
    }
    if (session?.userRole === 'member' && rec.creatorUserId !== session.userId) {
      res.status(403).json({ error: 'Anda tidak memiliki akses ke permintaan pemasangan ini' });
      return;
    }
    rec.status = 'rejected';
    pairingByPin.delete(rec.pin);

    const waitWs = pairingWaitSockets.get(rec.id);
    if (waitWs && waitWs.readyState === WebSocket.OPEN) {
      waitWs.send(JSON.stringify({ type: 'pairing:rejected' }));
    }

    appendAudit(
      {
        actorType: 'controller',
        actorLabel: session?.label || 'Controller',
        deviceId: null,
        deviceName: rec.deviceName || null,
        action: 'PAIRING_REJECTED',
        target: rec.deviceName || `PIN ${rec.pin}`,
        status: 'denied',
        details: 'Controller rejected incoming pairing request',
      },
      rec.creatorUserId ?? null
    );

    res.json({ ok: true });
  });

  app.post('/api/devices/:id/emergency-pin', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const pin = typeof req.body?.pin === 'string' ? req.body.pin.trim() : '';
    if (!/^\d{6,8}$/.test(pin)) {
      res.status(400).json({ error: 'Emergency PIN must be 6 to 8 numeric digits' });
      return;
    }
    const { salt, hash } = hashSecretScrypt(pin);
    const { pbkdf2Salt, pbkdf2Hash } = hashPinForAgentPbkdf2(pin);
    device.emergencyPinSalt = salt;
    device.emergencyPinHash = hash;
    device.emergencyPinPbkdf2Salt = pbkdf2Salt;
    device.emergencyPinPbkdf2Hash = pbkdf2Hash;
    device.pinFailedAttempts = 0;
    device.pinLockoutUntil = null;
    saveStore(store);

    // Sync PBKDF2-HMAC-SHA256 verifier to Agent for offline emergency PIN verification (never sending plaintext PIN over WS)
    sendToAgent(device.id, {
      type: 'emergency_pin:sync',
      salt,
      hash,
      pbkdf2Salt,
      pbkdf2Hash,
    });

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Controller',
      deviceId: device.id,
      deviceName: device.name,
      action: 'EMERGENCY_PIN_UPDATED',
      target: device.name,
      status: 'success',
      details: 'Updated salted scrypt Owner Emergency PIN hash and synced to Agent',
    });

    broadcastToControllers({ type: 'device:updated', device: sanitizeDeviceForClient(device) }, device.ownerUserId);
    res.json({ device: sanitizeDeviceForClient(device) });
  });

  app.post('/api/devices/:id/command', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const action = typeof req.body?.action === 'string' ? req.body.action : '';
    const packages: string[] = Array.isArray(req.body?.packages)
      ? req.body.packages.filter((p: unknown) => typeof p === 'string')
      : [];
    const targetPackage = typeof req.body?.packageName === 'string' ? req.body.packageName : '';
    const nowIso = new Date().toISOString();

    if (action === 'LOCK_APPS') {
      const blockedCritical = packages.filter((pkg) => SYSTEM_CRITICAL_PACKAGES.has(pkg));
      if (blockedCritical.length > 0) {
        appendAudit({
          actorType: 'controller',
          actorLabel: session.label,
          deviceId: device.id,
          deviceName: device.name,
          action: 'LOCK_APPS_BLOCKED',
          target: blockedCritical.join(', '),
          status: 'blocked',
          details: 'Prevented locking system-critical Android packages to preserve device usability',
        });
        res.status(400).json({
          error: `System-critical packages cannot be locked: ${blockedCritical.join(', ')}`,
        });
        return;
      }

      const delivered = sendToAgent(device.id, {
        type: 'command:dispatch',
        commandId: crypto.randomUUID(),
        action: 'LOCK_APPS',
        packages,
        issuedBy: session.label,
        timestamp: nowIso,
      });

      const canEnforceNow = device.isDeviceOwner || device.hasAccessibilityPermission;
      const lockSet = new Set(packages);
      let count = 0;
      for (const appItem of device.apps) {
        if (lockSet.has(appItem.packageName) && !appItem.isSystemCritical) {
          appItem.desiredLocked = true;
          appItem.locked = false;
          appItem.lockedAt = nowIso;
          appItem.lockedBy = session.label;
          if (!delivered && !canEnforceNow) {
            appItem.lockStatus = 'LOCK_FAILED';
            appItem.lockMode = 'NONE';
            appItem.lockError = 'Izin Aksesibilitas belum aktif di HP target. Aktifkan layanan agar penguncian dapat dikonfirmasi.';
          } else {
            appItem.lockStatus = 'LOCK_PENDING';
            appItem.lockMode = 'NONE';
            appItem.lockError = delivered
              ? 'Menunggu konfirmasi penghalang aktif dari Agen...'
              : 'Perangkat terputus. Akan dikonfirmasi saat Agen terhubung kembali.';
          }
          count++;
        }
      }
      saveStore(store);

      appendAudit({
        actorType: 'controller',
        actorLabel: session.label,
        deviceId: device.id,
        deviceName: device.name,
        action: 'APPS_LOCK_REQUESTED',
        target: `${count} app(s)`,
        status: !delivered && !canEnforceNow ? 'denied' : 'success',
        details: `${packages.join(', ')} (${delivered ? 'awaiting agent confirmation' : 'queued for reconnect'})`,
      });

      const clientDev = sanitizeDeviceForClient(device);
      broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
      res.json({ device: clientDev, delivered });
      return;
    }

    if (action === 'UNLOCK_APPS') {
      const unlockSet = new Set(packages);
      let count = 0;
      for (const appItem of device.apps) {
        if (unlockSet.has(appItem.packageName)) {
          appItem.desiredLocked = false;
          appItem.locked = false;
          appItem.lockStatus = 'UNLOCKED';
          appItem.lockMode = 'NONE';
          appItem.lockError = null;
          appItem.lockedAt = null;
          appItem.lockedBy = null;
          count++;
        }
      }
      saveStore(store);

      const delivered = sendToAgent(device.id, {
        type: 'command:dispatch',
        commandId: crypto.randomUUID(),
        action: 'UNLOCK_APPS',
        packages,
        issuedBy: session.label,
        timestamp: nowIso,
      });

      appendAudit({
        actorType: 'controller',
        actorLabel: session.label,
        deviceId: device.id,
        deviceName: device.name,
        action: 'REMOTE_UNLOCK_APPS',
        target: `${count} app(s)`,
        status: 'success',
        details: `Remote unlock by ${session.label}: ${packages.join(', ')} (${delivered ? 'synced live' : 'queued'})`,
      });

      const clientDev = sanitizeDeviceForClient(device);
      broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
      res.json({ device: clientDev, delivered });
      return;
    }

    if (action === 'SHUTDOWN_DEVICE') {
      res.status(400).json({
        error: 'Matikan perangkat tidak tersedia pada Android non-sistem (memerlukan sertifikat OEM/sistem).',
      });
      return;
    }

    if (action === 'RESTART_DEVICE' && !device.isDeviceOwner) {
      res.status(403).json({
        error: 'Mulai ulang jarak jauh memerlukan mode Pemilik Perangkat (Device Owner).',
      });
      return;
    }

    // Hardware & OS control commands require live WebSocket connection to Agent
    const extraPayload: Record<string, unknown> = {};
    if (action === 'FIND_ALARM_ON') {
      const secs = Number(req.body?.durationSeconds || 120);
      extraPayload.durationSeconds = Number.isFinite(secs) && secs > 0 ? Math.min(Math.round(secs), 300) : 120;
    }
    const delivered = sendToAgent(device.id, {
      type: 'command:dispatch',
      commandId: crypto.randomUUID(),
      action,
      packageName: targetPackage,
      ...extraPayload,
      issuedBy: session.label,
      timestamp: nowIso,
    });

    if (!delivered) {
      res.status(409).json({
        error: 'Target device is offline. Connect the Agent before sending live hardware commands.',
      });
      return;
    }

    if (action === 'FIND_ALARM_ON') {
      device.alarmActive = true;
      saveStore(store);
    } else if (action === 'FIND_ALARM_OFF') {
      device.alarmActive = false;
      saveStore(store);
    }

    if (action !== 'REQUEST_TELEMETRY') {
      appendAudit({
        actorType: 'controller',
        actorLabel: session.label,
        deviceId: device.id,
        deviceName: device.name,
        action,
        target: targetPackage || device.name,
        status: 'success',
        details: action === 'FIND_ALARM_ON'
          ? `Mode Cari HP & alarm kencang diaktifkan pada ${device.name}`
          : action === 'FIND_ALARM_OFF'
          ? `Alarm Cari HP dimatikan pada ${device.name}`
          : `Dispatched ${action} to ${device.name}`,
      }, device.ownerUserId);
    }
    if (action === 'FIND_ALARM_ON' || action === 'FIND_ALARM_OFF') {
      broadcastToControllers({ type: 'device:updated', device: sanitizeDeviceForClient(device) }, device.ownerUserId);
    }

    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ device: clientDev, delivered: true });
  });

  // One-tap reconnect for paired devices without re-entering PIN or QR
  app.post('/api/devices/:id/reconnect', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const nowIso = new Date().toISOString();
    const isOnline = agentSockets.has(device.id);
    if (isOnline) {
      device.reconnectRequestedAt = null;
      device.lastSeenAt = nowIso;
      device.networkAvailable = true;
      sendToAgent(device.id, {
        type: 'agent:reconnect_sync',
        requestedBy: session.label,
        timestamp: nowIso,
      });
      sendToAgent(device.id, {
        type: 'command:dispatch',
        commandId: crypto.randomUUID(),
        action: 'REQUEST_TELEMETRY',
        packageName: '',
        issuedBy: session.label,
        timestamp: nowIso,
      });
      saveStore(store);
      const clientDev = sanitizeDeviceForClient(device);
      broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
      res.json({
        ok: true,
        status: 'connected',
        online: true,
        delivered: true,
        device: clientDev,
        message: `Perangkat ${device.name} berhasil dihubungkan kembali.`,
      });
      return;
    }

    device.reconnectRequestedAt = nowIso;
    saveStore(store);
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'DEVICE_RECONNECT_REQUESTED',
      target: device.name,
      status: 'success',
      details: 'Permintaan hubungkan kembali dicatat; agen akan tersambung otomatis saat sinyal kembali aktif',
    });
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({
      ok: true,
      status: 'awaiting_agent',
      online: false,
      delivered: false,
      device: clientDev,
      message: `Sinyal ${device.name} belum terdeteksi. Agen akan tersambung otomatis begitu perangkat target kembali online tanpa perlu kode pairing.`,
    });
  });

  app.get('/api/devices/:id/geofences', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    res.json({ geofences: Array.isArray(device.geofences) ? device.geofences : [] });
  });

  app.post('/api/devices/:id/geofences', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const name = String(req.body?.name || '').trim().slice(0, 80);
    const latitude = Number(req.body?.latitude);
    const longitude = Number(req.body?.longitude);
    const radiusRaw = Number(req.body?.radiusMeters ?? 200);
    if (!name) {
      res.status(400).json({ error: 'Nama zona geofence wajib diisi' });
      return;
    }
    if (!Number.isFinite(latitude) || latitude < -90 || latitude > 90 || !Number.isFinite(longitude) || longitude < -180 || longitude > 180) {
      res.status(400).json({ error: 'Koordinat lintang/bujur tidak valid' });
      return;
    }
    if (!Number.isFinite(radiusRaw) || radiusRaw < 25 || radiusRaw > 100000) {
      res.status(400).json({ error: 'Radius geofence harus antara 25 hingga 100.000 meter' });
      return;
    }

    const radiusMeters = Math.round(radiusRaw);
    const enabled = req.body?.enabled !== false;
    const alertOnEnter = req.body?.alertOnEnter !== false;
    const alertOnExit = req.body?.alertOnExit !== false;
    let initialStatus: 'INSIDE' | 'OUTSIDE' | 'UNKNOWN' = 'UNKNOWN';
    if (device.location) {
      const dist = haversineMeters(device.location.latitude, device.location.longitude, latitude, longitude);
      initialStatus = dist <= radiusMeters ? 'INSIDE' : 'OUTSIDE';
    }

    const fence: GeofenceZone = {
      id: `gf_${crypto.randomUUID()}`,
      deviceId: device.id,
      name,
      latitude,
      longitude,
      radiusMeters,
      enabled,
      alertOnEnter,
      alertOnExit,
      lastStatus: initialStatus,
      lastTriggeredAt: null,
      createdAt: new Date().toISOString(),
    };
    if (!Array.isArray(device.geofences)) device.geofences = [];
    device.geofences.unshift(fence);
    saveStore(store);

    sendToAgent(device.id, { type: 'geofence:sync', geofences: device.geofences });
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'GEOFENCE_CREATED',
      target: `${name} (${radiusMeters}m)`,
      status: 'success',
      details: `Zona Geofence "${name}" ditambahkan di ${latitude.toFixed(5)}, ${longitude.toFixed(5)} radius ${radiusMeters}m`,
    });
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.status(201).json({ geofence: fence, geofences: device.geofences, device: clientDev });
  });

  app.put('/api/devices/:id/geofences/:fenceId', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const fence = (device.geofences || []).find((f) => f.id === req.params.fenceId);
    if (!fence) {
      res.status(404).json({ error: 'Zona geofence tidak ditemukan' });
      return;
    }
    if (typeof req.body?.name === 'string' && req.body.name.trim()) {
      fence.name = req.body.name.trim().slice(0, 80);
    }
    if (req.body?.latitude !== undefined) {
      const lat = Number(req.body.latitude);
      if (!Number.isFinite(lat) || lat < -90 || lat > 90) {
        res.status(400).json({ error: 'Koordinat lintang tidak valid' });
        return;
      }
      fence.latitude = lat;
    }
    if (req.body?.longitude !== undefined) {
      const lng = Number(req.body.longitude);
      if (!Number.isFinite(lng) || lng < -180 || lng > 180) {
        res.status(400).json({ error: 'Koordinat bujur tidak valid' });
        return;
      }
      fence.longitude = lng;
    }
    if (req.body?.radiusMeters !== undefined) {
      const r = Number(req.body.radiusMeters);
      if (!Number.isFinite(r) || r < 25 || r > 100000) {
        res.status(400).json({ error: 'Radius geofence harus antara 25 hingga 100.000 meter' });
        return;
      }
      fence.radiusMeters = Math.round(r);
    }
    if (typeof req.body?.enabled === 'boolean') fence.enabled = req.body.enabled;
    if (typeof req.body?.alertOnEnter === 'boolean') fence.alertOnEnter = req.body.alertOnEnter;
    if (typeof req.body?.alertOnExit === 'boolean') fence.alertOnExit = req.body.alertOnExit;

    if (device.location) {
      const dist = haversineMeters(device.location.latitude, device.location.longitude, fence.latitude, fence.longitude);
      fence.lastStatus = dist <= fence.radiusMeters ? 'INSIDE' : 'OUTSIDE';
    }
    saveStore(store);

    sendToAgent(device.id, { type: 'geofence:sync', geofences: device.geofences || [] });
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'GEOFENCE_UPDATED',
      target: fence.name,
      status: 'success',
      details: `Zona "${fence.name}" diperbarui (${fence.enabled ? 'Aktif' : 'Nonaktif'}, ${fence.radiusMeters}m)`,
    });
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ geofence: fence, geofences: device.geofences || [], device: clientDev });
  });

  app.delete('/api/devices/:id/geofences/:fenceId', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const prevLen = (device.geofences || []).length;
    const removed = (device.geofences || []).find((f) => f.id === req.params.fenceId);
    device.geofences = (device.geofences || []).filter((f) => f.id !== req.params.fenceId);
    if (device.geofences.length === prevLen) {
      res.status(404).json({ error: 'Zona geofence tidak ditemukan' });
      return;
    }
    saveStore(store);
    sendToAgent(device.id, { type: 'geofence:sync', geofences: device.geofences });
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'GEOFENCE_DELETED',
      target: removed?.name || req.params.fenceId,
      status: 'success',
      details: `Zona Geofence "${removed?.name || req.params.fenceId}" dihapus`,
    });
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ ok: true, geofences: device.geofences, device: clientDev });
  });

  // ── Feature #6: Device Profile Customization (Name, Group, Avatar) ──
  app.patch('/api/devices/:id/profile', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const prevName = device.name;
    if (typeof req.body?.name === 'string') {
      const cleaned = req.body.name.trim().slice(0, 48);
      if (cleaned.length >= 2) device.name = cleaned;
    }
    if (req.body?.groupLabel === null || req.body?.groupLabel === '') {
      device.groupLabel = null;
    } else if (typeof req.body?.groupLabel === 'string') {
      device.groupLabel = req.body.groupLabel.trim().slice(0, 24) || null;
    }
    const allowedAvatars = new Set(['smartphone', 'tablet', 'child', 'work', 'store', 'home', 'shield', 'star']);
    if (typeof req.body?.avatarKey === 'string' && allowedAvatars.has(req.body.avatarKey)) {
      device.avatarKey = req.body.avatarKey;
    }
    saveStore(store);
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'DEVICE_RENAMED',
      target: device.name,
      status: 'success',
      details: `Profil perangkat diperbarui (${prevName} → ${device.name}${device.groupLabel ? `, Grup: ${device.groupLabel}` : ''})`,
    }, device.ownerUserId);
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ device: clientDev });
  });

  // ── Feature #1: App Schedules & Daily Screen-Time Limits ──
  app.get('/api/devices/:id/rules', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    res.json({
      schedules: Array.isArray(device.appSchedules) ? device.appSchedules : [],
      dailyLimits: Array.isArray(device.appDailyLimits) ? device.appDailyLimits : [],
    });
  });

  app.put('/api/devices/:id/rules', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const hhmm = /^([01]\d|2[0-3]):([0-5]\d)$/;
    if (Array.isArray(req.body?.schedules)) {
      device.appSchedules = req.body.schedules.slice(0, 20).map((raw: Record<string, unknown>) => {
        const startTime = typeof raw?.startTime === 'string' && hhmm.test(raw.startTime) ? raw.startTime : '21:00';
        const endTime = typeof raw?.endTime === 'string' && hhmm.test(raw.endTime) ? raw.endTime : '06:00';
        const days = Array.isArray(raw?.days)
          ? raw.days.map(Number).filter((d) => Number.isInteger(d) && d >= 0 && d <= 6)
          : [0, 1, 2, 3, 4, 5, 6];
        const packages = Array.isArray(raw?.packages)
          ? raw.packages.map((p) => String(p).trim()).filter((p) => p.length > 0 && !SYSTEM_CRITICAL_PACKAGES.has(p)).slice(0, 80)
          : [];
        return {
          id: typeof raw?.id === 'string' && raw.id.trim() ? raw.id.trim().slice(0, 48) : crypto.randomUUID(),
          name: typeof raw?.name === 'string' && raw.name.trim() ? raw.name.trim().slice(0, 40) : 'Jadwal Fokus',
          startTime,
          endTime,
          days: days.length > 0 ? Array.from(new Set(days)) : [0, 1, 2, 3, 4, 5, 6],
          packages,
          enabled: raw?.enabled !== false,
        };
      });
    }
    if (Array.isArray(req.body?.dailyLimits)) {
      device.appDailyLimits = req.body.dailyLimits.slice(0, 50).map((raw: Record<string, unknown>) => {
        const packageName = typeof raw?.packageName === 'string' ? raw.packageName.trim().slice(0, 120) : '';
        const minutesRaw = Number(raw?.dailyLimitMinutes);
        const dailyLimitMinutes = Number.isFinite(minutesRaw) ? Math.min(Math.max(Math.round(minutesRaw), 5), 720) : 60;
        return {
          packageName,
          dailyLimitMinutes,
          enabled: raw?.enabled !== false,
        };
      }).filter((r: AppDailyLimitRule) => r.packageName.length > 0 && !SYSTEM_CRITICAL_PACKAGES.has(r.packageName));
    }
    saveStore(store);
    sendToAgent(device.id, {
      type: 'rules:sync',
      schedules: device.appSchedules || [],
      dailyLimits: device.appDailyLimits || [],
    });
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'APP_RULES_UPDATED',
      target: `${(device.appSchedules || []).length} jadwal, ${(device.appDailyLimits || []).length} batas`,
      status: 'success',
      details: `Jadwal & batas waktu aplikasi pada ${device.name} diperbarui`,
    }, device.ownerUserId);
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({
      schedules: device.appSchedules || [],
      dailyLimits: device.appDailyLimits || [],
      device: clientDev,
    });
  });

  // ── Feature #4: 1-Click Focus / Emergency Lock Mode ──
  const entertainmentKeywords = [
    'youtube', 'tiktok', 'musically', 'instagram', 'facebook', 'twitter', 'x.android',
    'snapchat', 'twitch', 'netflix', 'spotify', 'reddit', 'discord', 'game', 'games',
    'pubg', 'freefire', 'mobilelegends', 'legends', 'roblox', 'minecraft', 'genshin',
    'shopee', 'tokopedia', 'lazada', 'telegram', 'pinterest', 'bilibili', 'snackvideo',
  ];
  const essentialSkipKeywords = [
    'dialer', 'phone', 'telecom', 'messaging', 'mms', 'sms', 'contacts', 'settings',
    'nexusremote', 'camera', 'clock', 'deskclock', 'emergency', 'launcher', 'systemui',
  ];

  const disableFocusModeForDevice = (
    device: StoredDevice,
    actorType: 'controller' | 'system',
    actorLabel: string,
    reason: string
  ) => {
    const fm = device.focusMode;
    if (!fm?.active) return;
    const restoreSet = new Set(fm.previousDesiredLocked || []);
    const toUnlock = (fm.packages || []).filter((pkg) => !restoreSet.has(pkg));
    if (toUnlock.length > 0) {
      for (const appItem of device.apps) {
        if (toUnlock.includes(appItem.packageName)) {
          appItem.desiredLocked = false;
          appItem.locked = false;
          appItem.lockStatus = 'UNLOCKED';
          appItem.lockMode = 'NONE';
          appItem.lockError = null;
          appItem.lockedAt = null;
        }
      }
      sendToAgent(device.id, {
        type: 'command:dispatch',
        action: 'UNLOCK_APPS',
        packages: toUnlock,
        requestedBy: actorLabel,
        timestamp: Date.now(),
      });
    }
    device.focusMode = {
      active: false,
      startedAt: null,
      endsAt: null,
      packages: [],
      previousDesiredLocked: [],
    };
    saveStore(store);
    appendAudit({
      actorType,
      actorLabel,
      deviceId: device.id,
      deviceName: device.name,
      action: 'FOCUS_MODE_OFF',
      target: `${toUnlock.length} aplikasi`,
      status: 'success',
      details: `${reason} pada ${device.name}`,
    }, device.ownerUserId);
    broadcastToControllers({
      type: 'device:updated',
      device: sanitizeDeviceForClient(device),
    }, device.ownerUserId);
  };

  app.post('/api/devices/:id/focus-mode', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const active = req.body?.active === true;
    if (!active) {
      disableFocusModeForDevice(device, 'controller', session.label, 'Mode Fokus dimatikan manual');
      res.json({ ok: true, device: sanitizeDeviceForClient(device) });
      return;
    }

    const durationMinutes = Number(req.body?.durationMinutes || 0);
    const validDuration = Number.isFinite(durationMinutes) && durationMinutes > 0
      ? Math.min(Math.round(durationMinutes), 1440)
      : 0;
    const prevLocked = device.apps
      .filter((a) => a.desiredLocked || a.locked || a.lockStatus === 'LOCKED_CONFIRMED')
      .map((a) => a.packageName);

    let targetPackages: string[] = Array.isArray(req.body?.packages)
      ? req.body.packages.map((p: unknown) => String(p).trim()).filter((p: string) => p.length > 0)
      : [];
    if (targetPackages.length === 0) {
      targetPackages = device.apps
        .filter((a) => {
          if (a.isSystemCritical || SYSTEM_CRITICAL_PACKAGES.has(a.packageName)) return false;
          const lower = `${a.packageName} ${a.name} ${a.category}`.toLowerCase();
          if (essentialSkipKeywords.some((k) => lower.includes(k))) return false;
          return entertainmentKeywords.some((k) => lower.includes(k)) ||
            lower.includes('sosial') || lower.includes('social') || lower.includes('hiburan') || lower.includes('video') || lower.includes('game');
        })
        .map((a) => a.packageName);
      // Fallback if no entertainment keyword matched: lock all non-essential non-system apps except phone/sms/settings
      if (targetPackages.length === 0) {
        targetPackages = device.apps
          .filter((a) => {
            if (a.isSystemCritical || SYSTEM_CRITICAL_PACKAGES.has(a.packageName)) return false;
            const lower = `${a.packageName} ${a.name}`.toLowerCase();
            return !essentialSkipKeywords.some((k) => lower.includes(k));
          })
          .map((a) => a.packageName);
      }
    }
    targetPackages = Array.from(new Set(targetPackages.filter((p) => !SYSTEM_CRITICAL_PACKAGES.has(p))));
    if (targetPackages.length === 0) {
      res.status(400).json({ error: 'Tidak ada aplikasi hiburan yang dapat dikunci di perangkat ini' });
      return;
    }

    const nowMs = Date.now();
    const nowIso = new Date(nowMs).toISOString();
    const endsAt = validDuration > 0 ? new Date(nowMs + validDuration * 60_000).toISOString() : null;

    for (const appItem of device.apps) {
      if (targetPackages.includes(appItem.packageName)) {
        appItem.desiredLocked = true;
        if (appItem.lockStatus !== 'LOCKED_CONFIRMED') {
          appItem.lockStatus = 'LOCK_PENDING';
        }
        appItem.lockedAt = nowIso;
        appItem.lockedBy = session.label;
      }
    }
    device.focusMode = {
      active: true,
      startedAt: nowIso,
      endsAt,
      packages: targetPackages,
      previousDesiredLocked: device.focusMode?.active ? device.focusMode.previousDesiredLocked : prevLocked,
    };
    saveStore(store);

    sendToAgent(device.id, {
      type: 'command:dispatch',
      action: 'LOCK_APPS',
      packages: targetPackages,
      requestedBy: session.label,
      timestamp: nowMs,
    });
    const durLabel = validDuration > 0 ? `${validDuration} menit` : 'sampai dibuka kembali';
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'FOCUS_MODE_ON',
      target: `${targetPackages.length} aplikasi`,
      status: 'success',
      details: `Mode Fokus aktif pada ${device.name} (${targetPackages.length} aplikasi terkunci, ${durLabel})`,
    }, device.ownerUserId);
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    broadcastToControllers({
      type: 'device:alert',
      deviceId: device.id,
      deviceName: device.name,
      alertType: 'FOCUS_MODE_ON',
      title: 'Mode Fokus Aktif',
      message: `${device.name}: ${targetPackages.length} aplikasi hiburan dikunci (${durLabel})`,
      timestamp: nowIso,
    }, device.ownerUserId);
    res.json({ ok: true, device: clientDev });
  });

  // Feature #2 (Modified): Fullscreen Message Overlay (manual or timed)
  app.post('/api/devices/:id/message', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const title = String(req.body?.title || 'Pesan Penting').trim().slice(0, 80);
    const body = String(req.body?.body || '').trim().slice(0, 600);
    if (!body) {
      res.status(400).json({ error: 'Isi pesan tidak boleh kosong' });
      return;
    }
    const durationRaw = Number(req.body?.durationMinutes ?? 0);
    const durationMinutes = Number.isFinite(durationRaw) && durationRaw > 0
      ? Math.min(Math.round(durationRaw), 10080)
      : 0;
    const nowMs = Date.now();
    const nowIso = new Date(nowMs).toISOString();
    const endsAt = durationMinutes > 0 ? new Date(nowMs + durationMinutes * 60_000).toISOString() : null;
    const messageId = crypto.randomUUID();
    device.activeMessage = {
      id: messageId,
      title: title || 'Pesan Penting',
      body,
      durationMinutes,
      startedAt: nowIso,
      endsAt,
      sentBy: session.label,
    };
    saveStore(store);

    const delivered = sendToAgent(device.id, {
      type: 'command:dispatch',
      commandId: crypto.randomUUID(),
      action: 'SHOW_FULLSCREEN_MESSAGE',
      messageId,
      title: device.activeMessage.title,
      body: device.activeMessage.body,
      durationMinutes,
      endsAt,
      sentBy: session.label,
      timestamp: nowIso,
    });
    const durLabel = durationMinutes > 0 ? `${durationMinutes} menit` : 'tutup manual';
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'FULLSCREEN_MESSAGE_SENT',
      target: device.name,
      status: delivered ? 'success' : 'blocked',
      details: `Pesan fullscreen "${device.activeMessage.title}" dikirim ke ${device.name} (${durLabel})${delivered ? '' : ' — perangkat sedang offline'}`,
    }, device.ownerUserId);
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ ok: true, delivered, device: clientDev });
  });

  app.post('/api/devices/:id/message/dismiss', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const nowIso = new Date().toISOString();
    device.activeMessage = null;
    saveStore(store);
    const delivered = sendToAgent(device.id, {
      type: 'command:dispatch',
      commandId: crypto.randomUUID(),
      action: 'DISMISS_FULLSCREEN_MESSAGE',
      issuedBy: session.label,
      timestamp: nowIso,
    });
    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'FULLSCREEN_MESSAGE_DISMISSED',
      target: device.name,
      status: 'success',
      details: `Pesan fullscreen dimatikan pada ${device.name}`,
    }, device.ownerUserId);
    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ ok: true, delivered, device: clientDev });
  });

  // Feature #6: Custom Password Target Lock (remote lock/unlock + self-unlock on target via custom password)
  app.post('/api/devices/:id/custom-lock', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const rawPassword = String(req.body?.password ?? '').trim();
    if (!/^\d{6}$/.test(rawPassword)) {
      res.status(400).json({ error: 'PIN custom harus berupa tepat 6 digit angka (0–9, contoh: 012345)' });
      return;
    }
    const pinLength = 6;
    const title = String(req.body?.title || 'Perangkat Terkunci').trim().slice(0, 80) || 'Perangkat Terkunci';
    const message = String(
      req.body?.message || 'Masukkan PIN untuk melanjutkan.'
    ).trim().slice(0, 320);

    const { pbkdf2Salt, pbkdf2Hash } = hashPinForAgentPbkdf2(rawPassword);
    const lockId = crypto.randomUUID();
    const nowIso = new Date().toISOString();

    device.customLock = {
      active: true,
      id: lockId,
      title,
      message,
      startedAt: nowIso,
      lockedBy: session.label,
      pinLength,
      pbkdf2Salt,
      pbkdf2Hash,
    };
    saveStore(store);

    const delivered = sendToAgent(device.id, {
      type: 'command:dispatch',
      commandId: crypto.randomUUID(),
      action: 'SHOW_CUSTOM_PASSWORD_LOCK',
      lockId,
      title,
      message,
      lockedBy: session.label,
      pinLength,
      pbkdf2Salt,
      pbkdf2Hash,
      startedAt: nowIso,
      timestamp: nowIso,
    });

    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'CUSTOM_LOCK_ACTIVATED',
      target: device.name,
      status: delivered ? 'success' : 'blocked',
      details: `Kunci password custom "${title}" diaktifkan pada ${device.name}${delivered ? '' : ' — akan aktif otomatis saat Agen terhubung'}`,
    }, device.ownerUserId);

    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ ok: true, delivered, device: clientDev });
  });

  app.post('/api/devices/:id/custom-lock/dismiss', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const nowIso = new Date().toISOString();
    device.customLock = null;
    saveStore(store);

    const delivered = sendToAgent(device.id, {
      type: 'command:dispatch',
      commandId: crypto.randomUUID(),
      action: 'DISMISS_CUSTOM_PASSWORD_LOCK',
      issuedBy: session.label,
      timestamp: nowIso,
    });

    appendAudit({
      actorType: 'controller',
      actorLabel: session.label,
      deviceId: device.id,
      deviceName: device.name,
      action: 'CUSTOM_LOCK_DISMISSED',
      target: device.name,
      status: 'success',
      details: `Kunci password custom dimatikan dari jarak jauh pada ${device.name}`,
    }, device.ownerUserId);

    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ ok: true, delivered, device: clientDev });
  });

  // Feature #3: Location History & Daily Route Timeline (1-7 days)
  app.get('/api/devices/:id/location-history', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const daysReq = Number(req.query.days || 1);
    const days = Math.max(1, Math.min(7, Number.isFinite(daysReq) ? Math.round(daysReq) : 1));
    const cutoffMs = Date.now() - days * 24 * 60 * 60_000;
    const allPts = Array.isArray(device.locationHistory) ? device.locationHistory : [];
    const points = allPts
      .filter((pt) => {
        const ts = Date.parse(pt.timestamp);
        return Number.isFinite(ts) && ts >= cutoffMs;
      })
      .sort((a, b) => Date.parse(b.timestamp) - Date.parse(a.timestamp));

    let totalMeters = 0;
    for (let i = 1; i < points.length; i++) {
      totalMeters += haversineMeters(
        points[i - 1].latitude,
        points[i - 1].longitude,
        points[i].latitude,
        points[i].longitude
      );
    }
    res.json({
      days,
      points,
      totalPoints: points.length,
      totalDistanceKm: Number((totalMeters / 1000).toFixed(2)),
    });
  });

  // Feature #4: Daily & Weekly Usage Report
  app.get('/api/devices/:id/usage-report', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Perangkat tidak ditemukan' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const todayKey = new Date().toISOString().slice(0, 10);
    const yestKey = new Date(Date.now() - 86_400_000).toISOString().slice(0, 10);
    const records = Array.isArray(device.usageDays) ? [...device.usageDays].sort((a, b) => a.date.localeCompare(b.date)) : [];
    const today = records.find((r) => r.date === todayKey) || {
      date: todayKey,
      screenMinutes: 0,
      hourlyMinutes: Array(24).fill(0),
      topApps: [],
      updatedAt: new Date().toISOString(),
    };
    const yesterday = records.find((r) => r.date === yestKey) || null;
    const deltaMinutes = yesterday ? today.screenMinutes - yesterday.screenMinutes : 0;
    const deltaPercent = yesterday && yesterday.screenMinutes > 0
      ? Math.round((deltaMinutes / yesterday.screenMinutes) * 100)
      : null;

    const last7 = records.slice(-7);
    const weeklyTotalMinutes = last7.reduce((sum, r) => sum + (r.screenMinutes || 0), 0);
    const appTotals = new Map<string, { packageName: string; name: string; minutes: number }>();
    for (const day of last7) {
      for (const appItem of day.topApps || []) {
        const cur = appTotals.get(appItem.packageName) || { packageName: appItem.packageName, name: appItem.name, minutes: 0 };
        cur.minutes += appItem.minutes || 0;
        appTotals.set(appItem.packageName, cur);
      }
    }
    const weeklyTopApps = Array.from(appTotals.values())
      .sort((a, b) => b.minutes - a.minutes)
      .slice(0, 8);

    const hours = Array.isArray(today.hourlyMinutes) && today.hourlyMinutes.length === 24
      ? today.hourlyMinutes
      : Array(24).fill(0);
    let peakHour = 0;
    let peakVal = -1;
    hours.forEach((v, idx) => {
      if (v > peakVal) {
        peakVal = v;
        peakHour = idx;
      }
    });

    res.json({
      today,
      yesterday,
      deltaMinutes,
      deltaPercent,
      weeklyTotalMinutes,
      dailySeries: last7,
      topAppsToday: (today.topApps || []).slice(0, 8),
      weeklyTopApps,
      peakHour: peakVal > 0 ? peakHour : null,
    });
  });

  app.post('/api/agent/heartbeat', requireAgentAuth, (req, res) => {
    const device = (req as Request & { agentDevice?: StoredDevice }).agentDevice!;
    const nowIso = new Date().toISOString();
    device.lastSeenAt = nowIso;
    device.lastHeartbeatAt = nowIso;
    device.networkAvailable = true;
    const reconnectRequested = Boolean(device.reconnectRequestedAt);
    const serverSeesOnline = agentSockets.has(device.id);
    saveStore(store);
    res.json({
      ok: true,
      reconnectRequested,
      serverSeesOnline,
      serverTimeMs: Date.now(),
    });
  });

  // WebRTC ICE Configuration & Live Screen Session Control Endpoints
  app.get('/api/live/ice-config', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    res.json(buildIceServerConfig(session.id));
  });

  app.get('/api/agent/live/ice-config', requireAgentAuth, (req, res) => {
    const device = (req as Request & { agentDevice?: StoredDevice }).agentDevice!;
    res.json(buildIceServerConfig(device.id));
  });

  app.post('/api/devices/:id/live/request', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    const requestedRemoteControl = req.body?.requestRemoteControl === true || req.body?.requestedRemoteControl === true;
    const initiated = createOrInitiateLiveSession(session, device, requestedRemoteControl);
    if (!initiated.ok) {
      res.status(initiated.status).json({ error: initiated.error });
      return;
    }
    res.json({
      sessionId: initiated.live.sessionId,
      deviceId: device.id,
      deviceName: device.name,
      status: initiated.live.status,
      requestedRemoteControl: initiated.live.requestedRemoteControl,
      screenApproved: initiated.live.screenApproved,
      controlApproved: initiated.live.controlApproved,
      ...(initiated.controlToken ? { controlToken: initiated.controlToken } : {}),
      resumed: Boolean(initiated.resumed),
      expiresAt: initiated.live.expiresAt,
      serverTimeMs: Date.now(),
      session: {
        id: initiated.live.sessionId,
        deviceId: device.id,
        status: initiated.live.status,
        requestedRemoteControl: initiated.live.requestedRemoteControl,
        screenApproved: initiated.live.screenApproved,
        controlApproved: initiated.live.controlApproved,
        expiresAt: initiated.live.expiresAt,
      },
      iceServers: initiated.iceConfig.iceServers,
      hasTurn: initiated.iceConfig.hasTurn,
    });
  });

  app.post('/api/live/:sessionId/stop', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const live = liveSessions.get(req.params.sessionId);
    if (!live) {
      res.json({ ok: true, alreadyStopped: true });
      return;
    }
    const isAdmin = !session.userRole || session.userRole === 'admin';
    const sameUser = Boolean(session.userId && live.userId === session.userId);
    if (live.controllerSessionId !== session.id && !isAdmin && !sameUser) {
      res.status(403).json({ error: 'Anda tidak memiliki akses untuk menghentikan sesi Live Screen ini' });
      return;
    }
    stopLiveSession(
      live.sessionId,
      'Sesi Live Screen dihentikan oleh Pengendali',
      'controller',
      session.label
    );
    res.json({ ok: true });
  });

  // Owner Emergency PIN verification from Agent (supports offline fallback when Android verifies locally, or server verification)
  app.post('/api/agent/verify-emergency-pin', requireAgentAuth, (req, res) => {
    const device = (req as Request & { agentDevice?: StoredDevice }).agentDevice!;
    const pin = typeof req.body?.pin === 'string' ? req.body.pin.trim() : '';
    const packageName = typeof req.body?.packageName === 'string' ? req.body.packageName.trim() : '';
    const now = Date.now();

    if (!device.emergencyPinHash || !device.emergencyPinSalt) {
      res.status(400).json({ error: 'Emergency PIN has not been configured for this device' });
      return;
    }

    if (device.pinLockoutUntil && device.pinLockoutUntil > now) {
      const waitSec = Math.ceil((device.pinLockoutUntil - now) / 1000);
      res.status(429).json({
        error: `PIN locked due to too many failed attempts. Try again in ${waitSec}s.`,
        lockoutUntil: device.pinLockoutUntil,
      });
      return;
    }

    const valid = verifySecretScrypt(pin, device.emergencyPinSalt, device.emergencyPinHash);
    if (!valid) {
      device.pinFailedAttempts += 1;
      if (device.pinFailedAttempts >= 5) {
        device.pinLockoutUntil = now + 5 * 60 * 1000;
      }
      saveStore(store);

      appendAudit({
        actorType: 'owner_pin',
        actorLabel: `Device Owner (${device.name})`,
        deviceId: device.id,
        deviceName: device.name,
        action: 'EMERGENCY_PIN_FAILED',
        target: packageName || 'App Locker',
        status: 'denied',
        details: `Failed Owner Emergency PIN attempt (${device.pinFailedAttempts}/5)`,
      });

      broadcastToControllers({ type: 'device:updated', device: sanitizeDeviceForClient(device) }, device.ownerUserId);
      res.status(401).json({
        error: device.pinFailedAttempts >= 5
          ? 'Too many failed attempts. Emergency PIN locked for 5 minutes.'
          : `Incorrect Emergency PIN (${5 - device.pinFailedAttempts} attempts remaining)`,
        remainingAttempts: Math.max(0, 5 - device.pinFailedAttempts),
        lockoutUntil: device.pinLockoutUntil,
      });
      return;
    }

    device.pinFailedAttempts = 0;
    device.pinLockoutUntil = null;
    let unlockedCount = 0;
    for (const appItem of device.apps) {
      const normalized = normalizeAppItem(appItem);
      const isCurrentlyLocked = normalized.desiredLocked || normalized.locked || normalized.lockStatus === 'LOCKED_CONFIRMED' || normalized.lockStatus === 'LOCK_PENDING';
      if (packageName ? appItem.packageName === packageName : isCurrentlyLocked) {
        if (isCurrentlyLocked) {
          appItem.desiredLocked = false;
          appItem.locked = false;
          appItem.lockStatus = 'UNLOCKED';
          appItem.lockMode = 'NONE';
          appItem.lockError = null;
          appItem.lockedAt = null;
          appItem.lockedBy = null;
          unlockedCount++;
        }
      }
    }
    saveStore(store);

    appendAudit({
      actorType: 'owner_pin',
      actorLabel: `Device Owner (${device.name})`,
      deviceId: device.id,
      deviceName: device.name,
      action: 'EMERGENCY_PIN_UNLOCK',
      target: packageName || `${unlockedCount} locked app(s)`,
      status: 'success',
      details: 'Owner Emergency PIN verified; unlocked app access only (no controller privileges granted)',
    });

    const clientDev = sanitizeDeviceForClient(device);
    broadcastToControllers({ type: 'device:updated', device: clientDev }, device.ownerUserId);
    res.json({ ok: true, unlockedCount, device: clientDev });
  });

  app.post('/api/devices/:id/revoke', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const device = store.devices.find((d) => d.id === req.params.id && !d.revoked);
    if (!device) {
      res.status(404).json({ error: 'Device not found' });
      return;
    }
    if (!canUserAccessDevice(session, device)) {
      res.status(403).json({ error: 'Anda tidak memiliki izin akses untuk perangkat ini' });
      return;
    }
    device.revoked = true;
    for (const s of store.sessions) {
      if (s.deviceId === device.id) {
        s.revoked = true;
      }
    }
    saveStore(store);

    const ws = agentSockets.get(device.id);
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify({ type: 'session:revoked', reason: 'Device revoked by Controller' }));
      ws.close(4003, 'Device revoked');
      agentSockets.delete(device.id);
    }

    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Controller',
      deviceId: device.id,
      deviceName: device.name,
      action: 'DEVICE_REVOKED',
      target: device.name,
      status: 'success',
      details: 'Revoked device credentials and closed active WebSocket session',
    });

    broadcastToControllers({ type: 'device:revoked', deviceId: device.id }, device.ownerUserId);
    res.json({ ok: true });
  });

  app.get('/api/sessions', requireControllerAuth, (req, res) => {
    const currentSession = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    const isMember = currentSession?.userRole === 'member';
    const ownedIds = isMember
      ? new Set(store.devices.filter((d) => !d.revoked && d.ownerUserId === currentSession.userId).map((d) => d.id))
      : null;

    const sessions = store.sessions
      .filter((s) => {
        if (!isMember) return true;
        if (s.role === 'controller') return s.userId === currentSession?.userId;
        return Boolean(s.deviceId && ownedIds?.has(s.deviceId));
      })
      .map((s) => ({
        id: s.id,
        role: s.role,
        label: s.label,
        deviceId: s.deviceId,
        ip: s.ip,
        createdAt: s.createdAt,
        lastSeenAt: s.lastSeenAt,
        activeWs: s.role === 'controller'
          ? (controllerSockets.get(s.id)?.size ?? 0) > 0
          : Boolean(s.deviceId && agentSockets.has(s.deviceId)),
        revoked: s.revoked,
      }));
    res.json({ sessions });
  });

  app.post('/api/sessions/emergency-disconnect', requireControllerAuth, (req, res) => {
    const currentSession = (req as Request & { controllerSession?: StoredSession }).controllerSession!;
    const isMember = currentSession.userRole === 'member';
    let closedAgents = 0;
    for (const [deviceId, ws] of agentSockets.entries()) {
      if (isMember) {
        const dev = store.devices.find((d) => d.id === deviceId);
        if (!dev || !canUserAccessDevice(currentSession, dev)) continue;
      }
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type: 'emergency:disconnect', reason: 'Emergency Disconnect triggered by Controller' }));
        ws.close(4009, 'Emergency disconnect');
        closedAgents++;
      }
      agentSockets.delete(deviceId);
    }

    appendAudit({
      actorType: 'controller',
      actorLabel: currentSession.label,
      deviceId: null,
      deviceName: isMember ? 'Owned Agents' : 'All Connected Agents',
      action: 'EMERGENCY_DISCONNECT',
      target: `${closedAgents} active agent socket(s)`,
      status: 'success',
      details: 'Immediately terminated active remote agent connections',
    }, isMember ? currentSession.userId : '__ADMIN_OR_OPERATOR__');

    broadcastToControllers(
      { type: 'devices:all_offline' },
      isMember ? currentSession.userId : undefined
    );
    res.json({ ok: true, closedAgents });
  });

  app.get('/api/audit-logs', requireControllerAuth, (req, res) => {
    const currentSession = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (currentSession?.userRole === 'member') {
      const ownedIds = new Set(
        store.devices.filter((d) => d.ownerUserId === currentSession.userId).map((d) => d.id)
      );
      const filtered = store.auditLogs.filter(
        (l) => (l.deviceId && ownedIds.has(l.deviceId)) || l.actorLabel === currentSession.label
      );
      res.json({ logs: filtered });
      return;
    }
    res.json({ logs: store.auditLogs });
  });

  // Project Source Explorer & Wispbyte Deploy APIs (Admin ONLY + strict path confinement inside /NEXUS-REMOTE/)
  app.get('/api/project/tree', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat mengakses kode sumber proyek' });
      return;
    }
    const tree = buildProjectTree(NEXUS_PROJECT_DIR, NEXUS_PROJECT_DIR);
    res.json({ root: 'NEXUS-REMOTE', tree });
  });

  app.get('/api/project/file', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat membaca file kode sumber' });
      return;
    }
    const relPath = typeof req.query.path === 'string' ? req.query.path : '';
    if (!relPath) {
      res.status(400).json({ error: 'Missing file path' });
      return;
    }
    const resolvedPath = path.resolve(NEXUS_PROJECT_DIR, relPath);
    if (!resolvedPath.startsWith(NEXUS_PROJECT_DIR + path.sep)) {
      res.status(403).json({ error: 'Path outside NEXUS-REMOTE repository' });
      return;
    }
    if (!fs.existsSync(resolvedPath) || fs.statSync(resolvedPath).isDirectory()) {
      res.status(404).json({ error: 'File not found' });
      return;
    }
    const content = fs.readFileSync(resolvedPath, 'utf-8');
    res.json({ path: relPath, content });
  });

  app.get('/api/admin/backend-update-status', requireControllerAuth, async (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat memeriksa status pembaruan backend' });
      return;
    }
    const forceRefresh = req.query.refresh === '1' || req.query.refresh === 'true';
    const statusPayload = await buildBackendUpdateStatus(forceRefresh);
    res.json(statusPayload);
  });

  app.post('/api/admin/backend-update-ack', requireControllerAuth, async (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (session?.userRole && session.userRole !== 'admin') {
      res.status(403).json({ error: 'Hanya Admin yang dapat menyinkronkan status pembaruan backend' });
      return;
    }
    const snapshot = computeWorkspaceBackendSnapshot();
    const remote = await fetchRemoteBackendManifest(!remoteManifestCache?.data).catch(() => null);
    let nextDistAssetHashes: Record<string, string> | undefined = store.lastWispbyteExport?.distAssetHashes;
    if (snapshot.mode === 'workspace') {
      try {
        const distFiles = await getOrBuildWispbyteDist(snapshot.filesHash);
        const hashes: Record<string, string> = {};
        for (const f of distFiles) {
          hashes[f.rel] = f.sha256;
        }
        nextDistAssetHashes = hashes;
      } catch {
        // fallback to previous distAssetHashes if Vite build fails transiently
      }
    }
    const nowIso = new Date().toISOString();
    store.lastWispbyteExport = {
      filesHash: snapshot.filesHash,
      exportedAt: nowIso,
      backendVersion: snapshot.backendVersion,
      fileHashes: snapshot.fileHashes,
      distAssetHashes: nextDistAssetHashes,
      acknowledgedRemoteHash:
        remote?.backendBuildHash ?? store.lastWispbyteExport?.acknowledgedRemoteHash ?? null,
      acknowledgedRemoteVersion:
        remote?.backendVersion ?? remote?.versionName ?? store.lastWispbyteExport?.acknowledgedRemoteVersion ?? null,
    };
    saveStore(store);
    appendAudit({
      actorType: 'controller',
      actorLabel: session?.label || 'Admin',
      deviceId: null,
      deviceName: null,
      action: 'BACKEND_DEPLOY_SYNCED',
      target: 'GHOSTECK SERVER (Wispbyte)',
      status: 'success',
      details: `Admin menandai file backend & website (hash ${snapshot.filesHash.slice(0, 12)}) sudah diperbarui di server`,
    });
    broadcastToControllers({ type: 'backend:update_status' }, '__ADMIN_ONLY__');
    const updatedStatus = await buildBackendUpdateStatus(false);
    res.json({ ok: true, status: updatedStatus });
  });

  app.post('/api/project/wispbyte-ticket', requireControllerAuth, (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (!session || (session.userRole && session.userRole !== 'admin')) {
      res.status(403).json({ error: 'Hanya Admin yang dapat membuat tiket unduhan Wispbyte' });
      return;
    }
    const dlToken = issueAdminDownloadTicket(session);
    res.json({ dlToken, expiresInSec: 1800 });
  });

  app.get('/api/project/download-zip', async (req, res) => {
    const auth = resolveAdminDownloadAuth(req);
    if (!auth.ok) {
      sendDownloadError(req, res, auth.status, auth.error);
      return;
    }
    if (!fs.existsSync(NEXUS_PROJECT_DIR)) {
      sendDownloadError(req, res, 404, 'NEXUS-REMOTE directory not found');
      return;
    }
    const zip = new JSZip();
    const rootFolder = zip.folder('NEXUS-REMOTE');
    if (rootFolder) {
      addDirToZip(rootFolder, NEXUS_PROJECT_DIR);
    }
    const buffer = await zip.generateAsync({ type: 'nodebuffer', compression: 'DEFLATE' });
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', 'attachment; filename="GHOSTECK-DISTRAX-project.zip"');
    res.send(buffer);
  });

  interface CachedWispbyteZip {
    cacheKey: string;
    buffer: Buffer;
    filename: string;
    mode: 'delta' | 'full';
    includedFiles: string[];
    snapshot: ReturnType<typeof computeWorkspaceBackendSnapshot>;
    nextDistAssetHashes: Record<string, string> | undefined;
    exportedAt: string;
  }

  interface CompiledWispbyteArtifacts {
    filesHash: string;
    distFiles?: Array<{ rel: string; data: Buffer; sha256: string }>;
    indexJsCode?: string;
  }

  let compiledWispbyteCache: CompiledWispbyteArtifacts | null = null;
  let compiledDistBuildInFlight: { filesHash: string; promise: Promise<Array<{ rel: string; data: Buffer; sha256: string }>> } | null = null;
  let compiledIndexBuildInFlight: { filesHash: string; promise: Promise<string | undefined> } | null = null;

  async function getOrBuildWispbyteDist(filesHash: string): Promise<Array<{ rel: string; data: Buffer; sha256: string }>> {
    if (compiledWispbyteCache?.filesHash === filesHash && compiledWispbyteCache.distFiles) {
      return compiledWispbyteCache.distFiles;
    }
    if (compiledDistBuildInFlight && compiledDistBuildInFlight.filesHash === filesHash) {
      return await compiledDistBuildInFlight.promise;
    }

    const promise = (async () => {
      const wispbyteDistDir = path.resolve(ROOT_DIR, '.wispbyte-dist-shared');
      const fallbackDistDir = path.resolve(ROOT_DIR, 'dist');
      try {
        let builtDistDir = fallbackDistDir;
        if (process.env.NEXUS_SKIP_VITE !== 'true' && fs.existsSync(path.resolve(ROOT_DIR, 'vite.config.ts'))) {
          const viteMod = 'vite';
          const { build } = await import(/* @vite-ignore */ viteMod);
          await build({
            root: ROOT_DIR,
            logLevel: 'silent',
            publicDir: hasNonAistudioPublicAssets() ? path.resolve(ROOT_DIR, 'public') : false,
            build: {
              outDir: wispbyteDistDir,
              emptyOutDir: true,
            },
          });
          builtDistDir = wispbyteDistDir;
        }
        const files: Array<{ rel: string; data: Buffer; sha256: string }> = [];
        if (fs.existsSync(builtDistDir)) {
          const distRelFiles: string[] = [];
          collectFilesRecursively(builtDistDir, builtDistDir, distRelFiles);
          distRelFiles.sort();
          for (const rel of distRelFiles) {
            const abs = path.resolve(builtDistDir, rel);
            if (!abs.startsWith(builtDistDir + path.sep)) continue;
            const data = fs.readFileSync(abs);
            const sha256 = crypto.createHash('sha256').update(data).digest('hex');
            files.push({ rel, data, sha256 });
          }
        }
        if (compiledWispbyteCache?.filesHash === filesHash) {
          compiledWispbyteCache.distFiles = files;
        } else {
          compiledWispbyteCache = { filesHash, distFiles: files };
        }
        return files;
      } finally {
        if (fs.existsSync(wispbyteDistDir)) {
          fs.rmSync(wispbyteDistDir, { recursive: true, force: true });
        }
      }
    })();

    compiledDistBuildInFlight = { filesHash, promise };
    try {
      return await promise;
    } finally {
      if (compiledDistBuildInFlight?.promise === promise) {
        compiledDistBuildInFlight = null;
      }
    }
  }

  async function getOrBuildWispbyteIndexJs(filesHash: string, serverTsPath: string): Promise<string | undefined> {
    if (compiledWispbyteCache?.filesHash === filesHash && compiledWispbyteCache.indexJsCode) {
      return compiledWispbyteCache.indexJsCode;
    }
    if (compiledIndexBuildInFlight && compiledIndexBuildInFlight.filesHash === filesHash) {
      return await compiledIndexBuildInFlight.promise;
    }

    const promise = (async () => {
      const esbuildMod = 'esbuild';
      const esbuild = await import(/* @vite-ignore */ esbuildMod);
      const compiled = await esbuild.build({
        entryPoints: [serverTsPath],
        bundle: true,
        platform: 'node',
        format: 'esm',
        target: 'node22',
        write: false,
        external: ['express', 'ws', 'qrcode', 'jszip', 'dotenv', 'vite', 'esbuild'],
      });
      const code = compiled.outputFiles?.[0]?.text;
      if (code) {
        if (compiledWispbyteCache?.filesHash === filesHash) {
          compiledWispbyteCache.indexJsCode = code;
        } else {
          compiledWispbyteCache = { filesHash, indexJsCode: code };
        }
      }
      return code;
    })();

    compiledIndexBuildInFlight = { filesHash, promise };
    try {
      return await promise;
    } finally {
      if (compiledIndexBuildInFlight?.promise === promise) {
        compiledIndexBuildInFlight = null;
      }
    }
  }

  const wispbyteZipCache = new Map<string, CachedWispbyteZip>();
  const wispbyteBuildInFlight = new Map<
    string,
    Promise<
      | { ok: true; data: CachedWispbyteZip }
      | { ok: false; status: number; error: string; needsUpdate?: boolean }
    >
  >();

  async function buildWispbyteZipPackage(
    forceFull: boolean,
    allowFullFallback = false
  ): Promise<
    | { ok: true; data: CachedWispbyteZip }
    | { ok: false; status: number; error: string; needsUpdate?: boolean }
  > {
    const serverTsPath = path.resolve(ROOT_DIR, 'server.ts');
    const envExamplePath = path.resolve(ROOT_DIR, '.env.example');
    const snapshot = computeWorkspaceBackendSnapshot();
    if (snapshot.mode !== 'workspace' || !fs.existsSync(serverTsPath)) {
      return {
        ok: false,
        status: 400,
        error:
          'Paket ZIP Wispbyte hanya dapat dibuat dari workspace pengembangan (tidak tersedia di server Wispbyte berjalan).',
      };
    }

    const lastExport = store.lastWispbyteExport ?? null;
    if (!forceFull && !lastExport && !allowFullFallback) {
      return {
        ok: false,
        status: 409,
        error: 'Belum ada riwayat sinkronisasi awal. Gunakan Download Lengkap (.zip) untuk paket lengkap.',
        needsUpdate: true,
      };
    }

    let isDelta = Boolean(lastExport) && !forceFull;

    const prevHashes = lastExport?.fileHashes ?? {};
    const allKeys = new Set([...Object.keys(snapshot.fileHashes), ...Object.keys(prevHashes)]);
    const changedSourceFiles = Array.from(allKeys).filter((k) => snapshot.fileHashes[k] !== prevHashes[k]);

    let needIndexJs = !isDelta || changedSourceFiles.includes('server.ts');
    let needDist =
      !isDelta ||
      changedSourceFiles.some(
        (f) => f.startsWith('src/') || f.startsWith('public/') || f === 'index.html' || f === 'vite.config.ts'
      );
    let needPackageJson = !isDelta || changedSourceFiles.includes('package.json');
    let needEnvExample =
      fs.existsSync(envExamplePath) && (!isDelta || changedSourceFiles.includes('.env.example'));

    if (isDelta && !needIndexJs && !needDist && !needPackageJson && !needEnvExample) {
      if (allowFullFallback) {
        isDelta = false;
        needIndexJs = true;
        needDist = true;
        needPackageJson = true;
        needEnvExample = fs.existsSync(envExamplePath);
      } else {
        return {
          ok: false,
          status: 409,
          error: 'Tidak ada file backend server yang perlu diperbarui.',
          needsUpdate: false,
        };
      }
    }

    const cacheKey = `${snapshot.filesHash}:${isDelta ? `delta:${lastExport?.filesHash ?? ''}` : 'full'}`;
    const cachedZip = wispbyteZipCache.get(cacheKey);
    if (cachedZip) {
      return { ok: true, data: cachedZip };
    }

    const pendingBuild = wispbyteBuildInFlight.get(cacheKey);
    if (pendingBuild) {
      return await pendingBuild;
    }

    const runBuild = async (): Promise<
      | { ok: true; data: CachedWispbyteZip }
      | { ok: false; status: number; error: string; needsUpdate?: boolean }
    > => {
      try {
        const zip = new JSZip();
        const includedFiles: string[] = [];

        let nextDistAssetHashes: Record<string, string> | undefined = lastExport?.distAssetHashes;
        if (needDist) {
          const distFiles = await getOrBuildWispbyteDist(snapshot.filesHash);
          if (distFiles.length > 0) {
            const currentDistHashes: Record<string, string> = {};
            for (const f of distFiles) {
              currentDistHashes[f.rel] = f.sha256;
            }
            const prevDistHashes = isDelta ? (lastExport?.distAssetHashes ?? {}) : {};
            const changedDistFiles = isDelta && lastExport?.distAssetHashes
              ? distFiles.filter((f) => prevDistHashes[f.rel] !== f.sha256)
              : distFiles;
            if (changedDistFiles.length > 0) {
              const distZip = zip.folder('dist');
              if (distZip) {
                for (const f of changedDistFiles) {
                  distZip.file(f.rel, f.data);
                }
              }
              includedFiles.push(
                isDelta && lastExport?.distAssetHashes
                  ? `dist/ (${changedDistFiles.length} file berubah)`
                  : 'dist/'
              );
            }
            nextDistAssetHashes = currentDistHashes;
          }
        }

        if (needIndexJs) {
          const indexJsCode = await getOrBuildWispbyteIndexJs(snapshot.filesHash, serverTsPath);
          if (!indexJsCode) {
            return { ok: false, status: 500, error: 'Gagal mengompilasi index.js untuk Wispbyte' };
          }
          zip.file('index.js', indexJsCode);
          includedFiles.push('index.js');
        }

        if (needPackageJson) {
          const wispbytePkg = {
            name: 'ghosteck-server',
            version: '1.0.0',
            private: true,
            description: 'GHOSTECK SERVER — Backend GHOSTECK Distrax (Wispbyte)',
            type: 'module',
            main: 'index.js',
            scripts: {
              start: 'node index.js',
            },
            dependencies: {
              dotenv: '^17.2.3',
              express: '^4.21.2',
              jszip: '^3.10.2',
              qrcode: '^1.5.4',
              ws: '^8.23.2',
            },
          };
          zip.file('package.json', JSON.stringify(wispbytePkg, null, 2));
          includedFiles.push('package.json');
        }

        if (needEnvExample && fs.existsSync(envExamplePath)) {
          zip.file('.env.example', fs.readFileSync(envExamplePath, 'utf-8'));
          includedFiles.push('.env.example');
        }

        if (isDelta && includedFiles.length === 0) {
          return {
            ok: false,
            status: 409,
            error: 'Tidak ada file backend server yang perlu diperbarui.',
            needsUpdate: false,
          };
        }

        const exportedAt = new Date().toISOString();
        if (!isDelta) {
          const guideTxt = [
            'GHOSTECK SERVER (GHOSTECK DISTRAX) - PANDUAN UPLOAD LENGKAP KE WISPBYTE',
            '=======================================================================',
            '1. Buka panel GHOSTECK SERVER di Wispbyte -> Data & Cadangan (File Manager).',
            '2. Upload file ghosteck-server-deploy.zip ke folder utama (/home/container/).',
            '3. Klik file ZIP tersebut lalu pilih Extract / Unarchive agar file berada di /home/container/.',
            '4. Pastikan Docker Image adalah nodejs_22 dan Startup menunjuk ke index.js.',
            '5. Klik Start / Mulai pada panel Wispbyte.',
            '',
          ].join('\n');

          const wispbyteBuildMeta = {
            serverName: 'GHOSTECK SERVER',
            brand: 'GHOSTECK Distrax',
            backendVersion: snapshot.backendVersion,
            buildHash: snapshot.filesHash,
            exportedAt,
            updateMode: 'full',
            includedFiles,
          };

          zip.file('wispbyte-build.json', JSON.stringify(wispbyteBuildMeta, null, 2));
          zip.file('BACA-SAYA-WISPBYTE.txt', guideTxt);
        }

        const buffer = await zip.generateAsync({ type: 'nodebuffer', compression: 'DEFLATE' });
        const filename = isDelta ? 'ghosteck-server-update-delta.zip' : 'ghosteck-server-deploy.zip';
        const data: CachedWispbyteZip = {
          cacheKey,
          buffer,
          filename,
          mode: isDelta ? 'delta' : 'full',
          includedFiles,
          snapshot,
          nextDistAssetHashes,
          exportedAt,
        };
        wispbyteZipCache.set(cacheKey, data);
        return { ok: true, data };
      } catch (err) {
        return {
          ok: false,
          status: 500,
          error: err instanceof Error ? err.message : 'Gagal membuat paket ZIP Wispbyte',
        };
      }
    };

    const currentPromise = runBuild();
    wispbyteBuildInFlight.set(cacheKey, currentPromise);
    try {
      return await currentPromise;
    } finally {
      if (wispbyteBuildInFlight.get(cacheKey) === currentPromise) {
        wispbyteBuildInFlight.delete(cacheKey);
      }
    }
  }

  app.post('/api/project/prepare-wispbyte-zip', requireControllerAuth, async (req, res) => {
    const session = (req as Request & { controllerSession?: StoredSession }).controllerSession;
    if (!session || (session.userRole && session.userRole !== 'admin')) {
      res.status(403).json({ error: 'Hanya Admin yang dapat menyiapkan paket Wispbyte' });
      return;
    }
    const prepareBoth = req.query.both === '1' || req.body?.both === true;
    if (prepareBoth) {
      const fullRes = await buildWispbyteZipPackage(true, false);
      if (store.lastWispbyteExport) {
        await buildWispbyteZipPackage(false, false);
      }
      if (!fullRes.ok) {
        res.status(fullRes.status).json({ error: fullRes.error });
        return;
      }
      res.json({
        ok: true,
        filename: fullRes.data.filename,
        mode: fullRes.data.mode,
        sizeBytes: fullRes.data.buffer.length,
        includedFiles: fullRes.data.includedFiles,
      });
      return;
    }
    const forceFull = req.query.full === '1' || req.query.full === 'true' || req.body?.full === true;
    const result = await buildWispbyteZipPackage(forceFull, false);
    if (!result.ok) {
      res.status(result.status).json({
        error: result.error,
        ...(result.needsUpdate !== undefined ? { needsUpdate: result.needsUpdate } : {}),
      });
      return;
    }
    res.json({
      ok: true,
      filename: result.data.filename,
      mode: result.data.mode,
      sizeBytes: result.data.buffer.length,
      includedFiles: result.data.includedFiles,
    });
  });

  app.get('/api/project/download-wispbyte-zip', async (req, res) => {
    const auth = resolveAdminDownloadAuth(req);
    if (!auth.ok) {
      sendDownloadError(req, res, auth.status, auth.error);
      return;
    }
    const forceFull = req.query.full === '1' || req.query.full === 'true';
    const result = await buildWispbyteZipPackage(forceFull, false);
    if (!result.ok) {
      if (typeof req.query.dlToken === 'string' && String(req.headers.accept || '').includes('text/html')) {
        sendDownloadError(req, res, result.status, result.error);
      } else {
        res.status(result.status).json({
          error: result.error,
          ...(result.needsUpdate !== undefined ? { needsUpdate: result.needsUpdate } : {}),
        });
      }
      return;
    }

    // Do NOT auto-mark store.lastWispbyteExport here — otherwise if the browser blocks
    // the download, the UI loses its update banner & buttons before the user ever receives the file.
    // The user explicitly clicks "Tandai Sudah Diupload" once uploaded to Wispbyte.
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Length', String(result.data.buffer.length));
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Content-Disposition', `attachment; filename="${result.data.filename}"`);
    res.setHeader('X-Nexus-Wispbyte-Mode', result.data.mode);
    res.setHeader('X-Nexus-Wispbyte-Included', result.data.includedFiles.join(','));
    res.send(result.data.buffer);
  });

  // WebSocket Upgrade Handling on Port 3000
  server.on('upgrade', (request, socket, head) => {
    const url = new URL(request.url || '/', `http://${request.headers.host || 'localhost'}`);
    if (url.pathname !== '/ws') {
      socket.destroy();
      return;
    }

    const role = url.searchParams.get('role');
    if (role === 'controller') {
      const token = url.searchParams.get('token');
      const session = findValidControllerSession(token);
      if (!session) {
        socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
        socket.destroy();
        return;
      }
      wss.handleUpgrade(request, socket, head, (ws) => {
        const pendingCtrlTimer = liveDisconnectTimers.get(`controller:${session.id}`);
        if (pendingCtrlTimer) {
          clearTimeout(pendingCtrlTimer);
          liveDisconnectTimers.delete(`controller:${session.id}`);
        }
        if (!controllerSockets.has(session.id)) {
          controllerSockets.set(session.id, new Set());
        }
        controllerSockets.get(session.id)!.add(ws);

        ws.send(JSON.stringify({
          type: 'init',
          devices: store.devices.filter((d) => !d.revoked && canUserAccessDevice(session, d)).map(sanitizeDeviceForClient),
        }));

        for (const live of liveSessions.values()) {
          if (live.screenApproved && live.status !== 'STOPPED' && live.status !== 'REJECTED') {
            const dev = store.devices.find((d) => d.id === live.deviceId && !d.revoked);
            if (!dev || !agentSockets.has(dev.id)) continue;
            if (!canReclaimLiveSession(live, session, dev)) continue;
            const { rawControlToken, iceConfig } = resumeApprovedLiveSessionForController(live, session, dev);
            ws.send(JSON.stringify({
              type: 'live:approved',
              sessionId: live.sessionId,
              deviceId: live.deviceId,
              deviceName: dev.name,
              screenApproved: true,
              controlApproved: live.controlApproved,
              ...(rawControlToken ? { controlToken: rawControlToken } : {}),
              expiresAt: live.expiresAt,
              serverTimeMs: Date.now(),
              iceServers: iceConfig.iceServers,
              resumed: true,
            }));
          }
        }

        ws.on('message', (raw) => {
          try {
            const msg = JSON.parse(raw.toString()) as Record<string, unknown>;
            const msgType = typeof msg?.type === 'string' ? msg.type : '';
            if (msgType === 'ping') {
              ws.send(JSON.stringify({ type: 'pong', timestamp: Date.now() }));
              return;
            }

            if (msgType === 'live:request') {
              const targetDeviceId = typeof msg.deviceId === 'string' ? msg.deviceId.trim() : '';
              const targetDev = store.devices.find((d) => d.id === targetDeviceId && !d.revoked);
              if (!targetDev || !canUserAccessDevice(session, targetDev)) {
                ws.send(JSON.stringify({
                  type: 'live:error',
                  deviceId: targetDeviceId,
                  error: 'Perangkat target tidak ditemukan atau tidak diizinkan',
                }));
                return;
              }
              const wantControl = msg.requestedRemoteControl === true || msg.requestRemoteControl === true;
              const initiated = createOrInitiateLiveSession(session, targetDev, wantControl);
              if (!initiated.ok) {
                ws.send(JSON.stringify({
                  type: 'live:error',
                  deviceId: targetDeviceId,
                  error: initiated.error,
                }));
                return;
              }
              ws.send(JSON.stringify({
                type: 'live:requested',
                sessionId: initiated.live.sessionId,
                deviceId: targetDev.id,
                deviceName: targetDev.name,
                status: initiated.live.status,
                requestedRemoteControl: initiated.live.requestedRemoteControl,
                screenApproved: initiated.live.screenApproved,
                controlApproved: initiated.live.controlApproved,
                ...(initiated.controlToken ? { controlToken: initiated.controlToken } : {}),
                resumed: Boolean(initiated.resumed),
                expiresAt: initiated.live.expiresAt,
                serverTimeMs: Date.now(),
                iceServers: initiated.iceConfig.iceServers,
                hasTurn: initiated.iceConfig.hasTurn,
              }));
              return;
            }

            const sessionId = typeof msg.sessionId === 'string' ? msg.sessionId.trim() : '';
            if (!sessionId) return;
            const live = liveSessions.get(sessionId);
            if (!live || live.controllerSessionId !== session.id) {
              if (msgType.startsWith('live:')) {
                ws.send(JSON.stringify({
                  type: 'live:stopped',
                  sessionId,
                  reason: 'Sesi Live Screen tidak aktif atau sudah kedaluwarsa',
                }));
              }
              return;
            }

            if (live.expiresAt > 0 && Date.now() >= live.expiresAt) {
              stopLiveSession(sessionId, 'Batas waktu sesi Live Screen habis', 'system', 'GHOSTECK System');
              return;
            }

            if (msgType === 'live:stop') {
              const reason = typeof msg.reason === 'string' && msg.reason.trim()
                ? msg.reason.trim().slice(0, 120)
                : 'Sesi Live Screen dihentikan oleh Pengendali';
              stopLiveSession(sessionId, reason, 'controller', session.label);
              return;
            }

            if (msgType === 'live:answer') {
              if (!live.screenApproved) return;
              sendToAgent(live.deviceId, {
                type: 'live:answer',
                sessionId,
                sdp: msg.sdp,
              });
              return;
            }

            if (msgType === 'live:ice') {
              if (!live.screenApproved) return;
              sendToAgent(live.deviceId, {
                type: 'live:ice',
                sessionId,
                candidate: msg.candidate,
                sdpMid: msg.sdpMid,
                sdpMLineIndex: msg.sdpMLineIndex,
              });
              return;
            }

            if (msgType === 'live:lan_candidates') {
              if (!live.screenApproved) return;
              sendToAgent(live.deviceId, {
                type: 'live:lan_candidates',
                sessionId,
                candidates: Array.isArray(msg.candidates) ? msg.candidates.slice(0, 12) : [],
              });
              return;
            }

            if (msgType === 'live:quality_hint') {
              if (!live.screenApproved) return;
              const tier = msg.tier === 'HIGH' || msg.tier === 'LOW' ? msg.tier : 'BALANCED';
              live.qualityTier = tier;
              sendToAgent(live.deviceId, {
                type: 'live:quality_hint',
                sessionId,
                tier,
                maxBitrateKbps: typeof msg.maxBitrateKbps === 'number' ? msg.maxBitrateKbps : undefined,
                maxFps: typeof msg.maxFps === 'number' ? msg.maxFps : undefined,
                scaleDownBy: typeof msg.scaleDownBy === 'number' ? msg.scaleDownBy : undefined,
              });
              return;
            }

            if (msgType === 'live:heartbeat') {
              live.lastHeartbeatAt = Date.now();
              return;
            }

            if (msgType === 'live:relay_mode') {
              if (!live.screenApproved) return;
              sendToAgent(live.deviceId, {
                type: 'live:relay_mode',
                sessionId,
                enabled: Boolean(msg.enabled),
              });
              return;
            }

            if (msgType === 'live:control') {
              const validation = validateLiveControlFrame(live, msg);
              if (!validation.ok) {
                const targetDev = store.devices.find((d) => d.id === live.deviceId);
                appendAudit({
                  actorType: 'controller',
                  actorLabel: session.label,
                  deviceId: live.deviceId,
                  deviceName: targetDev?.name ?? live.deviceId,
                  action: validation.auditAction,
                  target: typeof msg.command === 'string' ? msg.command : 'REMOTE_CONTROL',
                  status: 'denied',
                  details: validation.reason,
                });
                ws.send(JSON.stringify({
                  type: 'live:control_ack',
                  sessionId,
                  seq: msg.seq ?? -1,
                  command: msg.command ?? '',
                  success: false,
                  message: validation.reason,
                }));
                return;
              }
              sendToAgent(live.deviceId, validation.sanitized);
            }
          } catch {
            // ignore malformed JSON
          }
        });

        ws.on('close', () => {
          controllerSockets.get(session.id)?.delete(ws);
          if ((controllerSockets.get(session.id)?.size ?? 0) === 0) {
            const hasLive = Array.from(liveSessions.values()).some((l) => l.controllerSessionId === session.id);
            if (hasLive) {
              const key = `controller:${session.id}`;
              const prev = liveDisconnectTimers.get(key);
              if (prev) clearTimeout(prev);
              const timer = setTimeout(() => {
                liveDisconnectTimers.delete(key);
                if ((controllerSockets.get(session.id)?.size ?? 0) > 0) return;
                for (const [liveId, live] of Array.from(liveSessions.entries())) {
                  if (live.controllerSessionId === session.id) {
                    stopLiveSession(
                      liveId,
                      'Koneksi Pengendali terputus dari server',
                      'system',
                      session.label
                    );
                  }
                }
              }, LIVE_RECONNECT_GRACE_MS);
              timer.unref();
              liveDisconnectTimers.set(key, timer);
            }
          }
        });
      });
      return;
    }

    if (role === 'pairing-wait') {
      const pairingId = url.searchParams.get('pairingId') || '';
      const waitToken = url.searchParams.get('waitToken') || '';
      const rec = pairingMap.get(pairingId);
      if (!rec || rec.agentWaitToken !== waitToken) {
        socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
        socket.destroy();
        return;
      }
      wss.handleUpgrade(request, socket, head, (ws) => {
        pairingWaitSockets.set(pairingId, ws);
        if (rec.status === 'approved') {
          ws.send(JSON.stringify({
            type: 'pairing:approved',
            deviceId: rec.issuedDeviceId,
            agentToken: rec.issuedAgentToken,
          }));
        }
        ws.on('close', () => {
          pairingWaitSockets.delete(pairingId);
        });
      });
      return;
    }

    if (role === 'agent') {
      const deviceId = url.searchParams.get('deviceId') || '';
      const agentToken = url.searchParams.get('token') || '';
      const tokenHash = sha256(agentToken);
      const device = store.devices.find(
        (d) => d.id === deviceId && d.agentTokenHash === tokenHash && !d.revoked
      );
      if (!device) {
        socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
        socket.destroy();
        return;
      }

      wss.handleUpgrade(request, socket, head, (ws) => {
        const pendingAgentTimer = liveDisconnectTimers.get(`agent:${device.id}`);
        if (pendingAgentTimer) {
          clearTimeout(pendingAgentTimer);
          liveDisconnectTimers.delete(`agent:${device.id}`);
        }
        const existing = agentSockets.get(device.id);
        const nowConnectedIso = new Date().toISOString();
        agentSockets.set(device.id, ws);
        if (existing && existing.readyState === WebSocket.OPEN) {
          existing.close(4000, 'Replaced by new connection');
        }
        device.lastSeenAt = nowConnectedIso;
        device.lastConnectedAt = nowConnectedIso;
        device.lastHeartbeatAt = nowConnectedIso;
        device.networkAvailable = true;
        device.reconnectRequestedAt = null;
        device.lastOfflineAlertAt = null;
        saveStore(store);

        // Send authoritative desired lock state and emergency PIN verifier to agent immediately on connect
        ws.send(JSON.stringify({
          type: 'agent:sync',
          device: sanitizeDeviceForClient(device),
          lockedPackages: device.apps
            .map(normalizeAppItem)
            .filter((a) => !a.isSystemCritical && (a.desiredLocked || a.lockStatus === 'LOCKED_CONFIRMED' || a.lockStatus === 'LOCK_PENDING'))
            .map((a) => a.packageName),
          geofences: Array.isArray(device.geofences) ? device.geofences : [],
          schedules: Array.isArray(device.appSchedules) ? device.appSchedules : [],
          dailyLimits: Array.isArray(device.appDailyLimits) ? device.appDailyLimits : [],
          focusMode: device.focusMode ?? null,
          activeMessage: device.activeMessage && (!device.activeMessage.endsAt || Date.parse(device.activeMessage.endsAt) > Date.now())
            ? device.activeMessage
            : null,
          customLock: device.customLock?.active
            ? {
                active: true,
                id: device.customLock.id,
                title: device.customLock.title,
                message: device.customLock.message,
                startedAt: device.customLock.startedAt,
                lockedBy: device.customLock.lockedBy,
                pinLength: device.customLock.pinLength || 6,
                pbkdf2Salt: device.customLock.pbkdf2Salt,
                pbkdf2Hash: device.customLock.pbkdf2Hash,
              }
            : null,
          emergencyPinSalt: device.emergencyPinSalt,
          emergencyPinHash: device.emergencyPinHash,
          emergencyPinPbkdf2Salt: device.emergencyPinPbkdf2Salt ?? null,
          emergencyPinPbkdf2Hash: device.emergencyPinPbkdf2Hash ?? null,
        }));

        broadcastToControllers({
          type: 'device:updated',
          device: sanitizeDeviceForClient(device),
        }, device.ownerUserId);

        ws.on('message', (raw) => {
          try {
            const msg = JSON.parse(raw.toString());
            const nowFrameIso = new Date().toISOString();
            device.lastSeenAt = nowFrameIso;
            device.lastHeartbeatAt = nowFrameIso;

            if (msg?.type === 'ping') {
              saveStore(store);
              ws.send(JSON.stringify({ type: 'pong', timestamp: Date.now() }));
              return;
            }

            if (msg?.type === 'device:telemetry') {
              const prevAccess = device.hasAccessibilityPermission;
              const prevGpsEnabled = Boolean(device.gpsEnabled);
              if (typeof msg.manufacturer === 'string') device.manufacturer = msg.manufacturer.slice(0, 64);
              if (typeof msg.sdkVersion === 'number') device.sdkVersion = msg.sdkVersion;
              if (typeof msg.uptimeMs === 'number') device.uptimeMs = msg.uptimeMs;
              if (typeof msg.agentVersion === 'string') device.agentVersion = msg.agentVersion.slice(0, 24);
              if (typeof msg.batteryLevel === 'number') device.batteryLevel = Math.max(0, Math.min(100, msg.batteryLevel));
              if (typeof msg.isCharging === 'boolean') device.isCharging = msg.isCharging;
              if (typeof msg.batteryHealth === 'string') device.batteryHealth = msg.batteryHealth.slice(0, 32);
              if (typeof msg.batteryTempC === 'number') device.batteryTempC = Number(msg.batteryTempC.toFixed(1));
              if (typeof msg.chargingSource === 'string') device.chargingSource = msg.chargingSource.slice(0, 24);
              if (typeof msg.networkType === 'string') device.networkType = msg.networkType;
              if (typeof msg.networkName === 'string') device.networkName = msg.networkName.slice(0, 64);
              if (typeof msg.wifiConnected === 'boolean') device.wifiConnected = msg.wifiConnected;
              if (typeof msg.mobileDataActive === 'boolean') device.mobileDataActive = msg.mobileDataActive;
              if (typeof msg.signalStrengthLevel === 'number' || msg.signalStrengthLevel === null) {
                device.signalStrengthLevel = msg.signalStrengthLevel;
              }
              if (typeof msg.networkAvailable === 'boolean') device.networkAvailable = msg.networkAvailable;
              if (typeof msg.storageUsedGb === 'number') device.storageUsedGb = msg.storageUsedGb;
              if (typeof msg.storageTotalGb === 'number') device.storageTotalGb = msg.storageTotalGb;
              if (typeof msg.storageAvailableGb === 'number') device.storageAvailableGb = msg.storageAvailableGb;
              if (typeof msg.ramTotalMb === 'number') device.ramTotalMb = Math.max(0, Math.round(msg.ramTotalMb));
              if (typeof msg.ramAvailableMb === 'number') device.ramAvailableMb = Math.max(0, Math.round(msg.ramAvailableMb));
              if (typeof msg.ramUsedMb === 'number') device.ramUsedMb = Math.max(0, Math.round(msg.ramUsedMb));
              if (typeof msg.flashlightOn === 'boolean') device.flashlightOn = msg.flashlightOn;
              if (typeof msg.volumeLevel === 'number') device.volumeLevel = Math.max(0, Math.min(100, msg.volumeLevel));
              if (typeof msg.isMuted === 'boolean') device.isMuted = msg.isMuted;
              if (typeof msg.screenLocked === 'boolean') device.screenLocked = msg.screenLocked;
              if (typeof msg.connectionType === 'string' && (msg.connectionType === 'internet' || msg.connectionType === 'wifi-local')) {
                device.connectionType = msg.connectionType;
              }
              if (typeof msg.activeForegroundApp === 'string' || msg.activeForegroundApp === null) {
                device.activeForegroundApp = msg.activeForegroundApp;
              }
              if (typeof msg.isDeviceOwner === 'boolean') device.isDeviceOwner = msg.isDeviceOwner;
              if (typeof msg.hasAccessibilityPermission === 'boolean') device.hasAccessibilityPermission = msg.hasAccessibilityPermission;
              if (typeof msg.hasOverlayPermission === 'boolean') device.hasOverlayPermission = msg.hasOverlayPermission;
              if (typeof msg.hasAdminPermission === 'boolean') device.hasAdminPermission = msg.hasAdminPermission;
              if (typeof msg.hasLocationPermission === 'boolean') device.hasLocationPermission = msg.hasLocationPermission;
              if (typeof msg.hasBackgroundLocationPermission === 'boolean') device.hasBackgroundLocationPermission = msg.hasBackgroundLocationPermission;
              if (typeof msg.gpsEnabled === 'boolean') device.gpsEnabled = msg.gpsEnabled;
              const incomingLocation = parseValidLocationPayload(msg.location, nowFrameIso);
              if (incomingLocation) {
                applyLocationAndEvaluateGeofences(device, incomingLocation, true);
              }
              if (typeof msg.appLockerActive === 'boolean') device.appLockerActive = msg.appLockerActive;
              if (typeof msg.enforcementMode === 'string') device.enforcementMode = msg.enforcementMode.slice(0, 32);
              if (typeof msg.accessibilityStatusReason === 'string' || msg.accessibilityStatusReason === null) {
                device.accessibilityStatusReason = msg.accessibilityStatusReason;
              }
              if (typeof msg.alarmActive === 'boolean') {
                device.alarmActive = msg.alarmActive;
              }
              if (msg.usageToday && typeof msg.usageToday === 'object') {
                const u = msg.usageToday as Record<string, unknown>;
                const dateStr = typeof u.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(u.date)
                  ? u.date
                  : nowFrameIso.slice(0, 10);
                const screenMinutes = Math.max(0, Math.min(1440, Math.round(Number(u.screenMinutes || 0))));
                const hourlyMinutes = Array.isArray(u.hourlyMinutes) && u.hourlyMinutes.length === 24
                  ? u.hourlyMinutes.map((x: unknown) => Math.max(0, Math.min(60, Math.round(Number(x || 0)))))
                  : Array(24).fill(0);
                const topApps = Array.isArray(u.topApps)
                  ? u.topApps
                      .filter((a: unknown): a is Record<string, unknown> => Boolean(a) && typeof a === 'object')
                      .map((a) => ({
                        packageName: String(a.packageName || '').slice(0, 120),
                        name: String(a.name || a.packageName || 'Aplikasi').slice(0, 60),
                        minutes: Math.max(0, Math.min(1440, Math.round(Number(a.minutes || 0)))),
                      }))
                      .filter((a) => a.packageName && a.minutes > 0)
                      .slice(0, 12)
                  : [];
                if (!Array.isArray(device.usageDays)) device.usageDays = [];
                const idx = device.usageDays.findIndex((d) => d.date === dateStr);
                const rec = { date: dateStr, screenMinutes, hourlyMinutes, topApps, updatedAt: nowFrameIso };
                if (idx >= 0) device.usageDays[idx] = rec;
                else device.usageDays.push(rec);
                device.usageDays = device.usageDays.sort((a, b) => a.date.localeCompare(b.date)).slice(-7);
              }
              device.lastSyncAt = nowFrameIso;

              // Detect revoked Accessibility permission while not Device Owner
              if (prevAccess && !device.hasAccessibilityPermission && !device.isDeviceOwner) {
                let downgraded = 0;
                for (const appItem of device.apps) {
                  if (appItem.desiredLocked || appItem.locked || appItem.lockStatus === 'LOCKED_CONFIRMED') {
                    appItem.locked = false;
                    appItem.lockStatus = 'LOCK_FAILED';
                    appItem.lockMode = 'NONE';
                    appItem.lockError = 'Izin Aksesibilitas dicabut di perangkat target';
                    downgraded++;
                  }
                }
                if (downgraded > 0) {
                  appendAudit({
                    actorType: 'agent',
                    actorLabel: device.name,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: 'ACCESSIBILITY_REVOKED',
                    target: `${downgraded} app(s)`,
                    status: 'denied',
                    details: `Izin Aksesibilitas dicabut di ${device.name}; ${downgraded} penguncian berstatus Gagal`,
                  }, device.ownerUserId);
                }
                broadcastToControllers({
                  type: 'device:alert',
                  deviceId: device.id,
                  deviceName: device.name,
                  alertType: 'ACCESSIBILITY_REVOKED',
                  title: 'Izin Aksesibilitas Mati',
                  message: `Izin Aksesibilitas dinonaktifkan pada ${device.name}. Penguncian aplikasi sementara tidak aktif.`,
                  timestamp: nowFrameIso,
                }, device.ownerUserId);
              }

              // Feature #5: Smart Low Battery alert (<=15%, not charging, 60-min cooldown)
              const nowAlertMs = Date.now();
              if (device.isCharging || device.batteryLevel >= 22) {
                device.lastLowBatteryAlertAt = null;
              } else if (device.batteryLevel > 0 && device.batteryLevel <= 15 && !device.isCharging) {
                const lastLow = device.lastLowBatteryAlertAt || 0;
                if (nowAlertMs - lastLow > 60 * 60_000) {
                  device.lastLowBatteryAlertAt = nowAlertMs;
                  broadcastToControllers({
                    type: 'device:alert',
                    deviceId: device.id,
                    deviceName: device.name,
                    alertType: 'LOW_BATTERY',
                    title: 'Baterai Perangkat Lemah',
                    message: `Baterai ${device.name} tinggal ${device.batteryLevel}% dan sedang tidak diisi daya.`,
                    timestamp: nowFrameIso,
                  }, device.ownerUserId);
                  appendAudit({
                    actorType: 'agent',
                    actorLabel: device.name,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: 'LOW_BATTERY_ALERT',
                    target: `${device.batteryLevel}%`,
                    status: 'denied',
                    details: `Baterai ${device.name} tersisa ${device.batteryLevel}%`,
                  }, device.ownerUserId);
                }
              }

              // Feature #5: Smart GPS Disabled alert (15-min cooldown)
              if (device.gpsEnabled) {
                device.lastGpsOffAlertAt = null;
              } else if (prevGpsEnabled && device.gpsEnabled === false) {
                const lastGps = device.lastGpsOffAlertAt || 0;
                if (nowAlertMs - lastGps > 15 * 60_000) {
                  device.lastGpsOffAlertAt = nowAlertMs;
                  broadcastToControllers({
                    type: 'device:alert',
                    deviceId: device.id,
                    deviceName: device.name,
                    alertType: 'GPS_DISABLED',
                    title: 'GPS Dimatikan',
                    message: `Layanan lokasi (GPS) pada ${device.name} baru saja dimatikan.`,
                    timestamp: nowFrameIso,
                  }, device.ownerUserId);
                  appendAudit({
                    actorType: 'agent',
                    actorLabel: device.name,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: 'GPS_DISABLED_ALERT',
                    target: device.name,
                    status: 'denied',
                    details: `GPS dimatikan pada ${device.name}`,
                  }, device.ownerUserId);
                }
              }

              // Record telemetry history ring buffer (throttle >= 4s or significant battery change)
              if (!Array.isArray(device.monitoringHistory)) device.monitoringHistory = [];
              const lastPt = device.monitoringHistory[device.monitoringHistory.length - 1];
              const lastMs = lastPt ? (typeof lastPt.timestamp === 'number' ? lastPt.timestamp : Date.parse(String(lastPt.timestamp))) : 0;
              const storagePct = device.storageTotalGb > 0
                ? Math.min(100, Math.round((device.storageUsedGb / device.storageTotalGb) * 100))
                : 0;
              const ramPct = device.ramTotalMb > 0
                ? Math.min(100, Math.round((device.ramUsedMb / device.ramTotalMb) * 100))
                : 0;
              if (!lastPt || Date.now() - lastMs >= 4000 || lastPt.batteryLevel !== device.batteryLevel || lastPt.networkType !== device.networkType) {
                device.monitoringHistory.push({
                  timestamp: Date.now(),
                  batteryLevel: device.batteryLevel,
                  isCharging: device.isCharging,
                  storageUsedGb: device.storageUsedGb,
                  storageTotalGb: device.storageTotalGb,
                  storagePercent: storagePct,
                  ramUsedMb: device.ramUsedMb,
                  ramTotalMb: device.ramTotalMb,
                  ramPercent: ramPct,
                  online: true,
                  networkType: device.networkType,
                });
                if (device.monitoringHistory.length > 60) {
                  device.monitoringHistory = device.monitoringHistory.slice(-60);
                }
              }

              saveStore(store);
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'location:update') {
              if (typeof msg.hasLocationPermission === 'boolean') device.hasLocationPermission = msg.hasLocationPermission;
              if (typeof msg.hasBackgroundLocationPermission === 'boolean') device.hasBackgroundLocationPermission = msg.hasBackgroundLocationPermission;
              if (typeof msg.gpsEnabled === 'boolean') device.gpsEnabled = msg.gpsEnabled;
              const loc = parseValidLocationPayload(msg.location, nowFrameIso);
              if (loc) {
                applyLocationAndEvaluateGeofences(device, loc, true);
              }
              device.lastSyncAt = nowFrameIso;
              saveStore(store);
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'geofence:event') {
              const fenceId = typeof msg.fenceId === 'string' ? msg.fenceId : '';
              const eventType = msg.eventType === 'ENTER' || msg.eventType === 'EXIT' ? msg.eventType : '';
              const fence = fenceId ? (device.geofences || []).find((f) => f.id === fenceId) : undefined;
              if (fence && eventType) {
                const targetStatus: 'INSIDE' | 'OUTSIDE' = eventType === 'ENTER' ? 'INSIDE' : 'OUTSIDE';
                const lat = Number(msg.latitude ?? device.location?.latitude ?? fence.latitude);
                const lng = Number(msg.longitude ?? device.location?.longitude ?? fence.longitude);
                const distMeters = Number.isFinite(Number(msg.distanceMeters))
                  ? Math.round(Number(msg.distanceMeters))
                  : Math.round(haversineMeters(lat, lng, fence.latitude, fence.longitude));
                const eventTs = typeof msg.timestamp === 'string' && msg.timestamp ? msg.timestamp : nowFrameIso;
                if (fence.lastStatus !== targetStatus) {
                  fence.lastStatus = targetStatus;
                  fence.lastTriggeredAt = eventTs;
                  saveStore(store);
                  broadcastToControllers({
                    type: 'geofence:alert',
                    deviceId: device.id,
                    deviceName: device.name,
                    fenceId: fence.id,
                    fenceName: fence.name,
                    eventType,
                    distanceMeters: distMeters,
                    latitude: lat,
                    longitude: lng,
                    timestamp: eventTs,
                  }, device.ownerUserId);
                  appendAudit({
                    actorType: 'agent',
                    actorLabel: device.name,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: eventType === 'ENTER' ? 'GEOFENCE_ENTER' : 'GEOFENCE_EXIT',
                    target: fence.name,
                    status: 'success',
                    details: `${device.name} ${eventType === 'ENTER' ? 'memasuki' : 'keluar dari'} zona "${fence.name}" (jarak ${distMeters} m)`,
                  }, device.ownerUserId);
                  broadcastToControllers({
                    type: 'device:updated',
                    device: sanitizeDeviceForClient(device),
                  }, device.ownerUserId);
                }
              }
              return;
            }

            if (msg?.type === 'app_lock:confirm') {
              const confirmed = new Set<string>(Array.isArray(msg.confirmedPackages) ? msg.confirmedPackages.map(String) : []);
              const failed = new Set<string>(Array.isArray(msg.failedPackages) ? msg.failedPackages.map(String) : []);
              const modeRaw = typeof msg.mode === 'string' ? msg.mode : 'ACCESSIBILITY_OVERLAY';
              const lockMode: AppLockMode =
                modeRaw === 'DEVICE_OWNER_SUSPEND'
                  ? 'DEVICE_OWNER_SUSPEND'
                  : modeRaw === 'ACCESSIBILITY_OVERLAY'
                  ? 'ACCESSIBILITY_OVERLAY'
                  : 'NONE';
              const errorReason = typeof msg.errorReason === 'string' && msg.errorReason.trim()
                ? msg.errorReason.trim()
                : 'Penghalang penguncian gagal diaktifkan di perangkat target';

              if (typeof msg.hasAccessibilityPermission === 'boolean') {
                device.hasAccessibilityPermission = msg.hasAccessibilityPermission;
              }
              if (typeof msg.appLockerActive === 'boolean') {
                device.appLockerActive = msg.appLockerActive;
              }

              let confirmedCount = 0;
              let failedCount = 0;
              for (const appItem of device.apps) {
                if (appItem.isSystemCritical) continue;
                if (confirmed.has(appItem.packageName)) {
                  appItem.desiredLocked = true;
                  appItem.locked = true;
                  appItem.lockStatus = 'LOCKED_CONFIRMED';
                  appItem.lockMode = lockMode;
                  appItem.lockError = null;
                  if (!appItem.lockedAt) appItem.lockedAt = nowFrameIso;
                  confirmedCount++;
                } else if (failed.has(appItem.packageName)) {
                  appItem.desiredLocked = true;
                  appItem.locked = false;
                  appItem.lockStatus = 'LOCK_FAILED';
                  appItem.lockMode = 'NONE';
                  appItem.lockError = errorReason;
                  failedCount++;
                }
              }

              if (confirmedCount > 0) {
                appendAudit({
                  actorType: 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'APPS_LOCKED_CONFIRMED',
                  target: `${confirmedCount} app(s)`,
                  status: 'success',
                  details: `Agen mengonfirmasi penghalang aktif (${lockMode}): ${Array.from(confirmed).join(', ')}`,
                });
              }
              if (failedCount > 0) {
                appendAudit({
                  actorType: 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'APPS_LOCK_FAILED',
                  target: `${failedCount} app(s)`,
                  status: 'denied',
                  details: `${errorReason} (${Array.from(failed).join(', ')})`,
                });
              }

              saveStore(store);
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'apps:sync' && Array.isArray(msg.apps)) {
              const existingLockMap = new Map(device.apps.map((a) => [a.packageName, normalizeAppItem(a)]));
              device.apps = msg.apps.slice(0, 120).map((a: Record<string, unknown>) => {
                const pkg = String(a?.packageName || '').trim();
                const prev = existingLockMap.get(pkg);
                const critical = SYSTEM_CRITICAL_PACKAGES.has(pkg);
                return {
                  packageName: pkg,
                  name: String(a?.name || pkg).slice(0, 80),
                  category: String(a?.category || 'App').slice(0, 40),
                  version: String(a?.version || '1.0').slice(0, 24),
                  isSystemCritical: critical,
                  locked: critical ? false : (prev ? prev.locked : false),
                  lockStatus: critical ? 'UNLOCKED' : (prev ? prev.lockStatus : 'UNLOCKED'),
                  lockMode: critical ? 'NONE' : (prev ? prev.lockMode : 'NONE'),
                  lockError: critical ? null : (prev ? prev.lockError : null),
                  desiredLocked: critical ? false : (prev ? prev.desiredLocked : false),
                  lockedAt: critical ? null : (prev ? prev.lockedAt : null),
                  lockedBy: critical ? null : (prev ? prev.lockedBy : null),
                  iconKey: String(a?.iconKey || 'app').slice(0, 32),
                };
              }).filter((a: TargetAppInfo) => a.packageName.length > 0);
              device.lastSyncAt = nowFrameIso;
              saveStore(store);
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'agent:offline_unlock_sync') {
              const unlocks = Array.isArray(msg.unlocks) ? msg.unlocks : [];
              const audits = Array.isArray(msg.audits) ? msg.audits : [];
              const unlockedPackages: string[] = [];

              for (const item of unlocks) {
                const pkg = typeof item?.packageName === 'string' ? item.packageName.trim() : '';
                if (!pkg || SYSTEM_CRITICAL_PACKAGES.has(pkg)) continue;
                const appItem = device.apps.find((a) => a.packageName === pkg);
                if (appItem && (appItem.desiredLocked || appItem.locked || appItem.lockStatus === 'LOCKED_CONFIRMED' || appItem.lockStatus === 'LOCK_PENDING')) {
                  appItem.desiredLocked = false;
                  appItem.locked = false;
                  appItem.lockStatus = 'UNLOCKED';
                  appItem.lockMode = 'NONE';
                  appItem.lockError = null;
                  appItem.lockedAt = null;
                  appItem.lockedBy = null;
                  unlockedPackages.push(pkg);
                }
              }

              if (unlockedPackages.length > 0) {
                appendAudit({
                  actorType: 'owner_pin',
                  actorLabel: `Device Owner (${device.name})`,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'EMERGENCY_PIN_OFFLINE_UNLOCK',
                  target: unlockedPackages.join(', '),
                  status: 'success',
                  details: `Synced ${unlockedPackages.length} offline Emergency PIN unlock(s) on Agent reconnect`,
                });
              }

              for (const rawAudit of audits.slice(0, 25)) {
                if (typeof rawAudit !== 'string' || !rawAudit.includes('|')) continue;
                const [tsRaw, actionRaw, detailsRaw] = rawAudit.split('|');
                if (actionRaw === 'EMERGENCY_PIN_FAILED') {
                  appendAudit({
                    actorType: 'owner_pin',
                    actorLabel: `Device Owner (${device.name})`,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: 'EMERGENCY_PIN_FAILED_OFFLINE',
                    target: detailsRaw || 'App Locker',
                    status: 'denied',
                    details: `Offline failed PIN recorded at ${tsRaw}`,
                  });
                }
              }

              saveStore(store);
              ws.send(JSON.stringify({
                type: 'agent:offline_unlock_ack',
                unlockedPackages,
                lockedPackages: device.apps
                  .map(normalizeAppItem)
                  .filter((a) => !a.isSystemCritical && (a.desiredLocked || a.lockStatus === 'LOCKED_CONFIRMED' || a.lockStatus === 'LOCK_PENDING'))
                  .map((a) => a.packageName),
              }));
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'custom_lock:unlocked') {
              const method = msg.method === 'emergency_pin' ? 'PIN Darurat Pemilik' : 'Password Custom';
              const hadLock = Boolean(device.customLock?.active);
              device.customLock = null;
              saveStore(store);
              if (hadLock) {
                appendAudit({
                  actorType: msg.method === 'emergency_pin' ? 'owner_pin' : 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'CUSTOM_LOCK_UNLOCKED_LOCALLY',
                  target: device.name,
                  status: 'success',
                  details: `${device.name} dibuka kuncinya langsung di HP target menggunakan ${method}`,
                }, device.ownerUserId);
              }
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'fullscreen_message:dismissed') {
              device.activeMessage = null;
              saveStore(store);
              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              return;
            }

            if (msg?.type === 'command:result') {
              if (typeof msg.activeForegroundApp === 'string') {
                device.activeForegroundApp = msg.activeForegroundApp;
              }
              if (typeof msg.flashlightOn === 'boolean') device.flashlightOn = msg.flashlightOn;
              if (typeof msg.volumeLevel === 'number') device.volumeLevel = Math.max(0, Math.min(100, msg.volumeLevel));
              if (typeof msg.isMuted === 'boolean') device.isMuted = msg.isMuted;
              if (typeof msg.screenLocked === 'boolean') device.screenLocked = msg.screenLocked;
              saveStore(store);

              if (!msg.success) {
                appendAudit({
                  actorType: 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: String(msg.action || 'COMMAND'),
                  target: device.name,
                  status: 'denied',
                  details: String(msg.message || 'Perintah ditolak atau gagal di perangkat target'),
                });
              }

              broadcastToControllers({
                type: 'device:updated',
                device: sanitizeDeviceForClient(device),
              }, device.ownerUserId);
              broadcastToControllers({
                type: 'command:result',
                deviceId: device.id,
                action: msg.action,
                success: Boolean(msg.success),
                message: String(msg.message || ''),
              }, device.ownerUserId);
              return;
            }

            if (typeof msg?.type === 'string' && msg.type.startsWith('live:')) {
              const liveId = typeof msg.sessionId === 'string' ? msg.sessionId.trim() : '';
              const live = liveId ? liveSessions.get(liveId) : undefined;
              if (!live || live.deviceId !== device.id) {
                return;
              }

              if (msg.type === 'live:approve') {
                if (live.expiresAt > 0 && Date.now() >= live.expiresAt) {
                  stopLiveSession(live.sessionId, 'Permintaan Live Screen kedaluwarsa sebelum disetujui', 'system', device.name);
                  return;
                }
                const screenApproved = msg.screenApproved === true;
                const controlApproved = screenApproved && live.requestedRemoteControl && msg.controlApproved === true;

                if (!screenApproved) {
                  live.status = 'REJECTED';
                  liveSessions.delete(live.sessionId);
                  sendToControllerSession(live.controllerSessionId, {
                    type: 'live:rejected',
                    sessionId: live.sessionId,
                    deviceId: device.id,
                    reason: typeof msg.reason === 'string' && msg.reason.trim()
                      ? msg.reason.trim()
                      : 'Permintaan Live Screen ditolak oleh pemilik perangkat target',
                  });
                  appendAudit({
                    actorType: 'agent',
                    actorLabel: device.name,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: 'LIVE_SCREEN_REJECTED',
                    target: live.actorLabel,
                    status: 'denied',
                    details: 'Pemilik perangkat target menolak permintaan Live Screen',
                  });
                  return;
                }

                const rawControlToken = controlApproved ? crypto.randomBytes(24).toString('hex') : null;
                live.screenApproved = true;
                live.controlApproved = controlApproved;
                live.controlTokenHash = rawControlToken ? sha256(rawControlToken) : null;
                live.status = 'APPROVED';
                live.lastHeartbeatAt = Date.now();

                const approvedPayload = {
                  type: 'live:approved',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  screenApproved: true,
                  controlApproved,
                  controlToken: rawControlToken,
                  expiresAt: live.expiresAt,
                  serverTimeMs: Date.now(),
                };
                sendToControllerSession(live.controllerSessionId, approvedPayload);
                ws.send(JSON.stringify(approvedPayload));

                appendAudit({
                  actorType: 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'LIVE_SCREEN_APPROVED',
                  target: live.actorLabel,
                  status: 'success',
                  details: controlApproved
                    ? 'Pemilik target menyetujui Live Screen DAN Remote Control'
                    : 'Pemilik target menyetujui Live Screen (mode lihat saja, Remote Control nonaktif)',
                });
                return;
              }

              if (msg.type === 'live:reject') {
                live.status = 'REJECTED';
                liveSessions.delete(live.sessionId);
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:rejected',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  reason: typeof msg.reason === 'string' && msg.reason.trim()
                    ? msg.reason.trim()
                    : 'Permintaan Live Screen ditolak oleh pemilik perangkat target',
                });
                appendAudit({
                  actorType: 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'LIVE_SCREEN_REJECTED',
                  target: live.actorLabel,
                  status: 'denied',
                  details: typeof msg.reason === 'string' && msg.reason.trim()
                    ? msg.reason.trim()
                    : 'Pemilik perangkat target menolak sesi Live Screen',
                });
                return;
              }

              if (msg.type === 'live:revoke_control') {
                live.controlApproved = false;
                live.controlTokenHash = null;
                const reason = typeof msg.reason === 'string' && msg.reason.trim()
                  ? msg.reason.trim()
                  : 'Izin Remote Control dicabut oleh pemilik perangkat target';
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:control_revoked',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  reason,
                });
                appendAudit({
                  actorType: 'agent',
                  actorLabel: device.name,
                  deviceId: device.id,
                  deviceName: device.name,
                  action: 'LIVE_PERMISSION_REVOKED',
                  target: live.actorLabel,
                  status: 'denied',
                  details: reason,
                });
                return;
              }

              if (msg.type === 'live:stop') {
                const reason = typeof msg.reason === 'string' && msg.reason.trim()
                  ? msg.reason.trim().slice(0, 120)
                  : 'Berbagi layar dihentikan oleh pemilik perangkat target';
                stopLiveSession(live.sessionId, reason, 'agent', device.name);
                return;
              }

              if (msg.type === 'live:offer') {
                if (!live.screenApproved) return;
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:offer',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  sdp: msg.sdp,
                });
                return;
              }

              if (msg.type === 'live:ice') {
                if (!live.screenApproved) return;
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:ice',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  candidate: msg.candidate,
                  sdpMid: msg.sdpMid,
                  sdpMLineIndex: msg.sdpMLineIndex,
                });
                return;
              }

              if (msg.type === 'live:lan_candidates') {
                if (!live.screenApproved) return;
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:lan_candidates',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  candidates: Array.isArray(msg.candidates) ? msg.candidates.slice(0, 12) : [],
                });
                return;
              }

              if (msg.type === 'live:stream_state') {
                live.lastHeartbeatAt = Date.now();
                const statusRaw = typeof msg.status === 'string' ? msg.status.toUpperCase() : 'STREAMING';
                if (statusRaw === 'STREAMING') {
                  live.status = 'STREAMING';
                  if (!live.startedAudited) {
                    live.startedAudited = true;
                    appendAudit({
                      actorType: 'agent',
                      actorLabel: device.name,
                      deviceId: device.id,
                      deviceName: device.name,
                      action: 'LIVE_SCREEN_STARTED',
                      target: live.actorLabel,
                      status: 'success',
                      details: 'MediaProjection WebRTC streaming aktif menuju Pengendali',
                    });
                  }
                } else if (statusRaw === 'RECONNECTING') {
                  live.status = 'RECONNECTING';
                }
                if (typeof msg.connectionMode === 'string') {
                  if (msg.connectionMode === 'direct-lan' || msg.connectionMode === 'direct-p2p' || msg.connectionMode === 'turn-relay' || msg.connectionMode === 'ws-relay') {
                    live.connectionMode = msg.connectionMode;
                  }
                }
                if (msg.stats && typeof msg.stats === 'object') {
                  live.lastStats = msg.stats as Record<string, unknown>;
                }
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:stream_state',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  status: live.status,
                  connectionMode: live.connectionMode,
                  stats: live.lastStats,
                });
                return;
              }

              if (msg.type === 'live:frame') {
                if (!live.screenApproved) return;
                const data = typeof msg.data === 'string' ? msg.data : '';
                if (!data || data.length > 500_000) return;
                live.lastHeartbeatAt = Date.now();
                if (live.status !== 'STREAMING') {
                  live.status = 'STREAMING';
                }
                if (live.connectionMode === 'unknown') {
                  live.connectionMode = 'ws-relay';
                }
                if (!live.startedAudited) {
                  live.startedAudited = true;
                  appendAudit({
                    actorType: 'agent',
                    actorLabel: device.name,
                    deviceId: device.id,
                    deviceName: device.name,
                    action: 'LIVE_SCREEN_STARTED',
                    target: live.actorLabel,
                    status: 'success',
                    details: 'MediaProjection streaming aktif via Relay Server menuju Pengendali',
                  });
                }
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:frame',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  width: typeof msg.width === 'number' ? msg.width : 0,
                  height: typeof msg.height === 'number' ? msg.height : 0,
                  rotation: typeof msg.rotation === 'number' ? msg.rotation : 0,
                  seq: typeof msg.seq === 'number' ? msg.seq : 0,
                  ts: typeof msg.ts === 'number' ? msg.ts : Date.now(),
                  fps: typeof msg.fps === 'number' ? msg.fps : 0,
                  bitrateKbps: typeof msg.bitrateKbps === 'number' ? msg.bitrateKbps : 0,
                  data,
                });
                return;
              }

              if (msg.type === 'live:control_ack') {
                sendToControllerSession(live.controllerSessionId, {
                  type: 'live:control_ack',
                  sessionId: live.sessionId,
                  deviceId: device.id,
                  seq: msg.seq ?? -1,
                  command: msg.command ?? '',
                  success: Boolean(msg.success),
                  message: String(msg.message || ''),
                });
              }
            }
          } catch {
            // ignore malformed WS frames
          }
        });

        ws.on('close', () => {
          if (agentSockets.get(device.id) === ws) {
            agentSockets.delete(device.id);
          }
          if (agentSockets.has(device.id)) {
            return;
          }
          const hasLive = Array.from(liveSessions.values()).some((l) => l.deviceId === device.id);
          if (hasLive) {
            const key = `agent:${device.id}`;
            const prev = liveDisconnectTimers.get(key);
            if (prev) clearTimeout(prev);
            const timer = setTimeout(() => {
              liveDisconnectTimers.delete(key);
              if (agentSockets.has(device.id)) return;
              for (const [liveId, live] of Array.from(liveSessions.entries())) {
                if (live.deviceId === device.id) {
                  stopLiveSession(
                    liveId,
                    'Koneksi GHOSTECK Agen terputus',
                    'system',
                    device.name
                  );
                }
              }
            }, LIVE_RECONNECT_GRACE_MS);
            timer.unref();
            liveDisconnectTimers.set(key, timer);
          }
          const closedAt = new Date().toISOString();
          device.lastSeenAt = closedAt;
          device.networkAvailable = false;
          if (!Array.isArray(device.monitoringHistory)) device.monitoringHistory = [];
          const storagePct = device.storageTotalGb > 0
            ? Math.min(100, Math.round((device.storageUsedGb / device.storageTotalGb) * 100))
            : 0;
          const ramPct = device.ramTotalMb > 0
            ? Math.min(100, Math.round((device.ramUsedMb / device.ramTotalMb) * 100))
            : 0;
          device.monitoringHistory.push({
            timestamp: Date.now(),
            batteryLevel: device.batteryLevel,
            isCharging: device.isCharging,
            storageUsedGb: device.storageUsedGb,
            storageTotalGb: device.storageTotalGb,
            storagePercent: storagePct,
            ramUsedMb: device.ramUsedMb,
            ramTotalMb: device.ramTotalMb,
            ramPercent: ramPct,
            online: false,
            networkType: 'Offline',
          });
          if (device.monitoringHistory.length > 60) {
            device.monitoringHistory = device.monitoringHistory.slice(-60);
          }
          saveStore(store);
          broadcastToControllers({
            type: 'device:updated',
            device: sanitizeDeviceForClient(device),
          }, device.ownerUserId);
        });
      });
      return;
    }

    socket.write('HTTP/1.1 400 Bad Request\r\n\r\n');
    socket.destroy();
  });

  setInterval(() => {
    const now = Date.now();
    for (const [liveId, live] of Array.from(liveSessions.entries())) {
      if (live.expiresAt > 0 && now >= live.expiresAt) {
        stopLiveSession(liveId, 'Batas waktu sesi Live Screen habis', 'system', 'GHOSTECK System');
      } else if (live.status === 'WAITING_APPROVAL' && now - live.createdAt > 15 * 60_000) {
        stopLiveSession(liveId, 'Permintaan Live Screen tidak ditanggapi (15 menit)', 'system', 'GHOSTECK System');
      }
    }

    // Auto-expire Focus Mode & detect extended offline devices (> 5 minutes)
    for (const dev of store.devices) {
      if (dev.revoked) continue;
      if (dev.focusMode?.active && dev.focusMode.endsAt) {
        const endMs = Date.parse(dev.focusMode.endsAt);
        if (Number.isFinite(endMs) && now >= endMs) {
          disableFocusModeForDevice(dev, 'system', 'GHOSTECK Timer', 'Durasi Mode Fokus selesai');
        }
      }
      if (dev.activeMessage?.endsAt) {
        const msgEndMs = Date.parse(dev.activeMessage.endsAt);
        if (Number.isFinite(msgEndMs) && now >= msgEndMs) {
          dev.activeMessage = null;
          saveStore(store);
          sendToAgent(dev.id, {
            type: 'command:dispatch',
            commandId: crypto.randomUUID(),
            action: 'DISMISS_FULLSCREEN_MESSAGE',
            issuedBy: 'GHOSTECK Timer',
            timestamp: new Date(now).toISOString(),
          });
          broadcastToControllers({ type: 'device:updated', device: sanitizeDeviceForClient(dev) }, dev.ownerUserId);
        }
      }
      if (!agentSockets.has(dev.id)) {
        const lastSeenMs = Date.parse(dev.lastHeartbeatAt || dev.lastSeenAt || '');
        const lastAlertMs = dev.lastOfflineAlertAt || 0;
        if (Number.isFinite(lastSeenMs) && now - lastSeenMs > 5 * 60_000 && now - lastAlertMs > 30 * 60_000) {
          dev.lastOfflineAlertAt = now;
          saveStore(store);
          broadcastToControllers({
            type: 'device:alert',
            deviceId: dev.id,
            deviceName: dev.name,
            alertType: 'DEVICE_OFFLINE',
            title: 'Perangkat Offline',
            message: `${dev.name} sudah terputus lebih dari 5 menit.`,
            timestamp: new Date(now).toISOString(),
          }, dev.ownerUserId);
        }
      }
    }
  }, 30_000).unref();

  const distDir = path.resolve(ROOT_DIR, 'dist');
  const hasViteConfig = fs.existsSync(path.resolve(ROOT_DIR, 'vite.config.ts'));

  if (process.env.NEXUS_SKIP_VITE === 'true') {
    // Headless API + WebSocket mode for automated backend integration tests
  } else if (process.env.NODE_ENV !== 'production' && hasViteConfig) {
    const viteMod = 'vite';
    const { createServer: createViteServer } = await import(/* @vite-ignore */ viteMod);
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else if (fs.existsSync(distDir)) {
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.resolve(distDir, 'index.html'));
    });
  }

  server.listen(PORT, '0.0.0.0', () => {
    console.log(`GHOSTECK SERVER (GHOSTECK Distrax) listening on http://0.0.0.0:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start GHOSTECK SERVER:', err);
  process.exit(1);
});
