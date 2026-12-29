import React, { createContext, useContext, useEffect, useState } from 'react';

export type WebBackgroundStyle =
  | 'MANGA_KERTAS_KOMIK'
  | 'KACA_GELAP_ANIME'
  | 'KACA_BENING'
  | 'KACA_CAIR_BENING'
  | 'KACA_BIRU_ROBOT'
  | 'DETEKTIF_CONAN_KOMIK'
  | 'SAITAMA_KOMIK'
  | 'PUTRI_PITA_MERAH';

export interface WebThemeOption {
  id: WebBackgroundStyle;
  label: string;
  subtitle: string;
  badge: string;
}

export const WEB_THEME_OPTIONS: WebThemeOption[] = [
  {
    id: 'MANGA_KERTAS_KOMIK',
    label: 'Manga Kertas Komik',
    subtitle: 'Kertas manga krem vintage, bingkai tinta hitam tebal, bayangan komik solid, titik halftone & tombol tinta hitam',
    badge: 'Manga Paper',
  },
  {
    id: 'KACA_GELAP_ANIME',
    label: 'Kaca Gelap Anime',
    subtitle: 'Panel obsidian asap bersudut tajam, aksen garis miring /// putih & tombol putih kristal',
    badge: 'Anime Dark',
  },
  {
    id: 'KACA_BENING',
    label: 'Kaca Bening',
    subtitle: 'Obsidian murni dengan pantulan kristal perak diagonal, sudut halus & kaca bening netral tanpa warna',
    badge: 'Pure Crystal',
  },
  {
    id: 'KACA_CAIR_BENING',
    label: 'Kaca Cair Bening',
    subtitle: 'Panel kaca cair biru kobalt-safir berkilau, tetesan air optik & pendar neon biru elektrik',
    badge: 'Cobalt Liquid',
  },
  {
    id: 'KACA_BIRU_ROBOT',
    label: 'Kaca Biru',
    subtitle: 'Kaca cair biru menyala dengan maskot robot GHOSTECK mengambang & tepi kaca bersinar',
    badge: 'Robot Glass',
  },
  {
    id: 'DETEKTIF_CONAN_KOMIK',
    label: 'Detektif Conan Komik',
    subtitle: 'Panel arsip detektif sepia-noir berbingkai ganda emas, titik halftone & aksen dasi kupu-kupu merah',
    badge: 'Comic Case',
  },
  {
    id: 'SAITAMA_KOMIK',
    label: 'Saitama Komik',
    subtitle: 'Panel aksi manga gelap berbingkai kuning pahlawan, bayangan komik tegas, garis /// & Chibi Saitama',
    badge: 'One Punch',
  },
  {
    id: 'PUTRI_PITA_MERAH',
    label: 'Putri Pita Merah',
    subtitle: 'Panel sutra beludru merah delima bersudut lembut dengan bingkai kaca cair rubi-mutiara',
    badge: 'Crimson Silk',
  },
];

export interface NexusGlassWebConfig {
  glassTransparency: number; // 0.15..0.95
  blurIntensity: number; // 0..36 px
  borderOpacity: number; // 0.08..0.68
  glowIntensity: number; // 0..1
  animationSpeed: number; // 0.4..2.0
  reducedAnimation: boolean;
  glassRadius: number; // 12..32 px
  backgroundStyle: WebBackgroundStyle;
  themeHueShift: number; // 0..360 deg
  dynamicLightEffects: boolean;
  monitoringRetentionCap: number; // 15 | 30 | 60
  autoRefreshEnabled: boolean;
  autoRefreshIntervalSec: number; // 10 | 20 | 30
}

export const DEFAULT_GLASS_CONFIG: NexusGlassWebConfig = {
  glassTransparency: 0.85,
  blurIntensity: 30,
  borderOpacity: 0.40,
  glowIntensity: 0.65,
  animationSpeed: 1.0,
  reducedAnimation: false,
  glassRadius: 24,
  backgroundStyle: 'KACA_BENING',
  themeHueShift: 0,
  dynamicLightEffects: true,
  monitoringRetentionCap: 60,
  autoRefreshEnabled: true,
  autoRefreshIntervalSec: 20,
};

const STORAGE_KEY = 'nexus_liquid_glass_config_v3';
const LEGACY_STORAGE_KEYS = ['nexus_liquid_glass_config_v2', 'nexus_liquid_glass_config_v1'];

interface ThemePaletteVars {
  bg: string;
  glow1: string;
  glow2: string;
  glow3: string;
}

const BACKGROUND_VARS: Record<WebBackgroundStyle, ThemePaletteVars> = {
  MANGA_KERTAS_KOMIK: {
    bg: '#F3E9D8',
    glow1: 'rgba(204, 178, 138, 0.28)',
    glow2: 'rgba(17, 17, 17, 0.05)',
    glow3: 'rgba(182, 152, 110, 0.24)',
  },
  KACA_GELAP_ANIME: {
    bg: '#050507',
    glow1: 'rgba(255, 255, 255, 0.13)',
    glow2: 'rgba(228, 228, 231, 0.09)',
    glow3: 'rgba(161, 161, 170, 0.07)',
  },
  KACA_BENING: {
    bg: '#020203',
    glow1: 'rgba(255, 255, 255, 0.11)',
    glow2: 'rgba(212, 212, 216, 0.08)',
    glow3: 'rgba(161, 161, 170, 0.06)',
  },
  KACA_CAIR_BENING: {
    bg: '#020718',
    glow1: 'rgba(59, 130, 246, 0.24)',
    glow2: 'rgba(56, 189, 248, 0.18)',
    glow3: 'rgba(29, 78, 216, 0.20)',
  },
  KACA_BIRU_ROBOT: {
    bg: '#02091E',
    glow1: 'rgba(56, 189, 248, 0.30)',
    glow2: 'rgba(96, 165, 250, 0.24)',
    glow3: 'rgba(37, 99, 235, 0.24)',
  },
  DETEKTIF_CONAN_KOMIK: {
    bg: '#070504',
    glow1: 'rgba(251, 191, 36, 0.22)',
    glow2: 'rgba(239, 68, 68, 0.16)',
    glow3: 'rgba(180, 120, 32, 0.15)',
  },
  SAITAMA_KOMIK: {
    bg: '#050507',
    glow1: 'rgba(250, 204, 21, 0.22)',
    glow2: 'rgba(239, 68, 68, 0.17)',
    glow3: 'rgba(255, 255, 255, 0.10)',
  },
  PUTRI_PITA_MERAH: {
    bg: '#050103',
    glow1: 'rgba(244, 63, 94, 0.24)',
    glow2: 'rgba(225, 29, 72, 0.18)',
    glow3: 'rgba(255, 255, 255, 0.08)',
  },
};

function migrateBackgroundStyle(rawStyle: unknown): WebBackgroundStyle {
  if (
    rawStyle === 'MANGA_KERTAS_KOMIK' ||
    rawStyle === 'KACA_GELAP_ANIME' ||
    rawStyle === 'KACA_BENING' ||
    rawStyle === 'KACA_CAIR_BENING' ||
    rawStyle === 'KACA_BIRU_ROBOT' ||
    rawStyle === 'DETEKTIF_CONAN_KOMIK' ||
    rawStyle === 'SAITAMA_KOMIK' ||
    rawStyle === 'PUTRI_PITA_MERAH'
  ) {
    return rawStyle;
  }
  if (rawStyle === 'AURORA_BIRU' || rawStyle === 'SIAN_ELEKTRIK') {
    return 'KACA_CAIR_BENING';
  }
  return 'KACA_BENING';
}

function clamp(val: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, val));
}

function normalizeHue(deg: unknown): number {
  if (typeof deg !== 'number' || !Number.isFinite(deg)) return 0;
  let h = deg % 360;
  if (h < 0) h += 360;
  return h;
}

function rotateRgbHue(r: number, g: number, b: number, deg: number): [number, number, number] {
  const norm = normalizeHue(deg);
  if (norm < 0.5 || norm > 359.5) return [r, g, b];
  const rad = (norm * Math.PI) / 180;
  const cosA = Math.cos(rad);
  const sinA = Math.sin(rad);
  const nr =
    r * (0.213 + cosA * 0.787 - sinA * 0.213) +
    g * (0.715 - cosA * 0.715 - sinA * 0.715) +
    b * (0.072 - cosA * 0.072 + sinA * 0.928);
  const ng =
    r * (0.213 - cosA * 0.213 + sinA * 0.143) +
    g * (0.715 + cosA * 0.285 + sinA * 0.14) +
    b * (0.072 - cosA * 0.072 - sinA * 0.283);
  const nb =
    r * (0.213 - cosA * 0.213 - sinA * 0.787) +
    g * (0.715 - cosA * 0.715 + sinA * 0.715) +
    b * (0.072 + cosA * 0.928 + sinA * 0.072);
  return [
    clamp(Math.round(nr), 0, 255),
    clamp(Math.round(ng), 0, 255),
    clamp(Math.round(nb), 0, 255),
  ];
}

export function shiftCssColorHue(color: string, deg: number): string {
  const norm = normalizeHue(deg);
  if (norm < 0.5 || norm > 359.5) return color;
  const rgbaMatch = color.match(/rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)(?:\s*,\s*([\d.]+))?\s*\)/i);
  if (rgbaMatch) {
    const [nr, ng, nb] = rotateRgbHue(Number(rgbaMatch[1]), Number(rgbaMatch[2]), Number(rgbaMatch[3]), norm);
    const a = rgbaMatch[4];
    return a !== undefined ? `rgba(${nr}, ${ng}, ${nb}, ${a})` : `rgb(${nr}, ${ng}, ${nb})`;
  }
  const hexMatch = color.match(/^#([0-9a-f]{6})$/i);
  if (hexMatch) {
    const hex = hexMatch[1];
    const r = parseInt(hex.slice(0, 2), 16);
    const g = parseInt(hex.slice(2, 4), 16);
    const b = parseInt(hex.slice(4, 6), 16);
    const [nr, ng, nb] = rotateRgbHue(r, g, b, norm);
    return `rgb(${nr}, ${ng}, ${nb})`;
  }
  return color;
}

function loadConfig(): NexusGlassWebConfig {
  try {
    let raw = localStorage.getItem(STORAGE_KEY) || localStorage.getItem('nexus_liquid_glass_config_backup');
    if (!raw) {
      for (const oldKey of LEGACY_STORAGE_KEYS) {
        const legacy = localStorage.getItem(oldKey);
        if (legacy) {
          raw = legacy;
          break;
        }
      }
    }
    if (!raw) return DEFAULT_GLASS_CONFIG;
    const parsed = JSON.parse(raw) as Partial<NexusGlassWebConfig> & { backgroundStyle?: unknown };
    return {
      ...DEFAULT_GLASS_CONFIG,
      ...parsed,
      glassTransparency: clamp(
        typeof parsed.glassTransparency === 'number' ? parsed.glassTransparency : DEFAULT_GLASS_CONFIG.glassTransparency,
        0.15,
        0.95
      ),
      blurIntensity: clamp(
        typeof parsed.blurIntensity === 'number' ? parsed.blurIntensity : DEFAULT_GLASS_CONFIG.blurIntensity,
        0,
        36
      ),
      borderOpacity: clamp(
        typeof parsed.borderOpacity === 'number' ? parsed.borderOpacity : DEFAULT_GLASS_CONFIG.borderOpacity,
        0.08,
        0.68
      ),
      glowIntensity: clamp(
        typeof parsed.glowIntensity === 'number' ? parsed.glowIntensity : DEFAULT_GLASS_CONFIG.glowIntensity,
        0,
        1
      ),
      glassRadius: clamp(
        typeof parsed.glassRadius === 'number' ? parsed.glassRadius : DEFAULT_GLASS_CONFIG.glassRadius,
        12,
        32
      ),
      backgroundStyle: migrateBackgroundStyle(parsed.backgroundStyle),
      themeHueShift: normalizeHue(parsed.themeHueShift),
    };
  } catch {
    return DEFAULT_GLASS_CONFIG;
  }
}

export function getThemeLabel(style: WebBackgroundStyle): string {
  return WEB_THEME_OPTIONS.find((opt) => opt.id === style)?.label ?? 'Kaca Bening';
}

interface GlassThemeContextValue {
  config: NexusGlassWebConfig;
  updateConfig: (patch: Partial<NexusGlassWebConfig>) => void;
  resetConfig: () => void;
}

const GlassThemeContext = createContext<GlassThemeContextValue>({
  config: DEFAULT_GLASS_CONFIG,
  updateConfig: () => {},
  resetConfig: () => {},
});

export const GlassThemeProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [config, setConfig] = useState<NexusGlassWebConfig>(() => loadConfig());

  useEffect(() => {
    try {
      const serialized = JSON.stringify(config);
      localStorage.setItem(STORAGE_KEY, serialized);
      localStorage.setItem('nexus_liquid_glass_config_backup', serialized);
    } catch {
      // ignore storage quota errors
    }

    const root = document.documentElement;
    // Mirror cobalt CSS rules automatically for KACA_BIRU_ROBOT while keeping distinct data attribute
    root.setAttribute('data-nexus-theme', config.backgroundStyle === 'KACA_BIRU_ROBOT' ? 'KACA_CAIR_BENING' : config.backgroundStyle);
    root.setAttribute('data-nexus-variant', config.backgroundStyle);

    // 1.0 - transparency mirrors Android GlassSettingsStore opacity factor (0.05..0.85)
    const opacityFactor = clamp(1 - config.glassTransparency, 0.05, 0.85);
    const bgSpec = BACKGROUND_VARS[config.backgroundStyle];
    const hue = normalizeHue(config.themeHueShift);
    const sc = (c: string) => (config.backgroundStyle === 'MANGA_KERTAS_KOMIK' ? c : shiftCssColorHue(c, hue));

    if (config.backgroundStyle === 'MANGA_KERTAS_KOMIK') {
      root.style.setProperty('--nexus-glass-top', 'rgba(251, 246, 236, 0.96)');
      root.style.setProperty('--nexus-glass-mid', 'rgba(245, 235, 216, 0.94)');
      root.style.setProperty('--nexus-glass-bottom', 'rgba(236, 222, 196, 0.96)');
      root.style.setProperty('--nexus-border-color', '#111111');
      root.style.setProperty('--nexus-radius', '6px');
    } else if (config.backgroundStyle === 'KACA_CAIR_BENING' || config.backgroundStyle === 'KACA_BIRU_ROBOT') {
      const isRobot = config.backgroundStyle === 'KACA_BIRU_ROBOT';
      const topA = clamp((isRobot ? 0.14 : 0.11) + opacityFactor * 0.24, 0.11, 0.40);
      const midA = clamp((isRobot ? 0.10 : 0.08) + opacityFactor * 0.26, 0.08, 0.38);
      const botA = clamp((isRobot ? 0.18 : 0.16) + opacityFactor * 0.36, 0.16, 0.58);
      root.style.setProperty('--nexus-glass-top', sc(`rgba(59, 130, 246, ${topA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-mid', sc(`rgba(21, 56, 136, ${midA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-bottom', sc(`rgba(4, 14, 46, ${botA.toFixed(3)})`));
      root.style.setProperty(
        '--nexus-border-color',
        sc(`rgba(${isRobot ? '96, 197, 255' : '147, 197, 253'}, ${clamp(config.borderOpacity + (isRobot ? 0.24 : 0.12), 0.2, 0.92).toFixed(3)})`)
      );
      root.style.setProperty('--nexus-radius', `${clamp(config.glassRadius, 20, 30)}px`);
    } else if (config.backgroundStyle === 'KACA_GELAP_ANIME') {
      // Smoked dark obsidian glass with sharper manga beveled geometry
      const topA = clamp(0.18 + opacityFactor * 0.42, 0.18, 0.68);
      const midA = clamp(0.28 + opacityFactor * 0.46, 0.28, 0.78);
      const botA = clamp(0.40 + opacityFactor * 0.48, 0.40, 0.88);
      root.style.setProperty('--nexus-glass-top', `rgba(28, 30, 36, ${topA.toFixed(3)})`);
      root.style.setProperty('--nexus-glass-mid', `rgba(12, 13, 17, ${midA.toFixed(3)})`);
      root.style.setProperty('--nexus-glass-bottom', `rgba(5, 6, 8, ${botA.toFixed(3)})`);
      root.style.setProperty('--nexus-border-color', `rgba(244, 244, 245, ${clamp(config.borderOpacity + 0.16, 0.24, 0.88).toFixed(3)})`);
      root.style.setProperty('--nexus-radius', `${clamp(config.glassRadius - 6, 12, 22)}px`);
    } else if (config.backgroundStyle === 'DETEKTIF_CONAN_KOMIK') {
      // Smoked warm sepia-noir detective dossier panels + brass/gold comic rim
      const topA = clamp(0.22 + opacityFactor * 0.42, 0.22, 0.72);
      const midA = clamp(0.32 + opacityFactor * 0.46, 0.32, 0.82);
      const botA = clamp(0.46 + opacityFactor * 0.46, 0.46, 0.90);
      root.style.setProperty('--nexus-glass-top', sc(`rgba(38, 27, 18, ${topA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-mid', sc(`rgba(18, 12, 8, ${midA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-bottom', sc(`rgba(7, 5, 4, ${botA.toFixed(3)})`));
      root.style.setProperty('--nexus-border-color', sc(`rgba(251, 191, 36, ${clamp(config.borderOpacity + 0.22, 0.35, 0.92).toFixed(3)})`));
      root.style.setProperty('--nexus-radius', '12px');
    } else if (config.backgroundStyle === 'SAITAMA_KOMIK') {
      // High-contrast charcoal action-manga ink panels + hero yellow rim
      const topA = clamp(0.24 + opacityFactor * 0.42, 0.24, 0.74);
      const midA = clamp(0.34 + opacityFactor * 0.46, 0.34, 0.84);
      const botA = clamp(0.48 + opacityFactor * 0.44, 0.48, 0.92);
      root.style.setProperty('--nexus-glass-top', sc(`rgba(28, 28, 34, ${topA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-mid', sc(`rgba(12, 12, 16, ${midA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-bottom', sc(`rgba(6, 6, 8, ${botA.toFixed(3)})`));
      root.style.setProperty('--nexus-border-color', sc(`rgba(250, 204, 21, ${clamp(config.borderOpacity + 0.28, 0.48, 0.96).toFixed(3)})`));
      root.style.setProperty('--nexus-radius', '10px');
    } else if (config.backgroundStyle === 'PUTRI_PITA_MERAH') {
      // Deep velvet ruby-obsidian couture silk glass + soft rounded corners
      const topA = clamp(0.18 + opacityFactor * 0.40, 0.18, 0.66);
      const midA = clamp(0.28 + opacityFactor * 0.44, 0.28, 0.76);
      const botA = clamp(0.42 + opacityFactor * 0.46, 0.42, 0.88);
      root.style.setProperty('--nexus-glass-top', sc(`rgba(56, 9, 23, ${topA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-mid', sc(`rgba(24, 4, 11, ${midA.toFixed(3)})`));
      root.style.setProperty('--nexus-glass-bottom', sc(`rgba(9, 2, 5, ${botA.toFixed(3)})`));
      root.style.setProperty('--nexus-border-color', sc(`rgba(244, 63, 94, ${clamp(config.borderOpacity + 0.16, 0.26, 0.88).toFixed(3)})`));
      root.style.setProperty('--nexus-radius', `${clamp(config.glassRadius + 4, 24, 34)}px`);
    } else {
      // Pure neutral clear crystal glass matching photo 2 (zero color tint)
      const topA = clamp(0.06 + opacityFactor * 0.14, 0.06, 0.22);
      const midA = clamp(0.03 + opacityFactor * 0.11, 0.03, 0.15);
      const botA = clamp(0.05 + opacityFactor * 0.28, 0.05, 0.36);
      root.style.setProperty('--nexus-glass-top', `rgba(255, 255, 255, ${topA.toFixed(3)})`);
      root.style.setProperty('--nexus-glass-mid', `rgba(255, 255, 255, ${midA.toFixed(3)})`);
      root.style.setProperty('--nexus-glass-bottom', `rgba(12, 13, 16, ${botA.toFixed(3)})`);
      root.style.setProperty('--nexus-border-color', `rgba(255, 255, 255, ${clamp(config.borderOpacity, 0.14, 0.76).toFixed(3)})`);
      root.style.setProperty('--nexus-radius', `${config.glassRadius}px`);
    }

    root.style.setProperty('--nexus-hue-shift', `${hue}deg`);
    root.style.setProperty('--nexus-blur', config.backgroundStyle === 'MANGA_KERTAS_KOMIK' ? '0px' : `${config.blurIntensity}px`);
    root.style.setProperty('--nexus-border-alpha', `${config.borderOpacity}`);
    root.style.setProperty('--nexus-glow-opacity', `${config.glowIntensity}`);
    root.style.setProperty(
      '--nexus-anim-ms',
      config.reducedAnimation ? '0ms' : `${Math.round(220 / config.animationSpeed)}ms`
    );
    root.style.setProperty(
      '--nexus-spec-alpha',
      config.dynamicLightEffects ? `${(0.32 + config.glowIntensity * 0.36).toFixed(3)}` : '0.22'
    );
    root.style.setProperty(
      '--nexus-caustic-alpha',
      config.dynamicLightEffects ? `${(0.14 + config.glowIntensity * 0.20).toFixed(3)}` : '0.08'
    );
    root.style.setProperty('--nexus-bg-base', sc(bgSpec.bg));
    root.style.setProperty('--nexus-glow-1', sc(bgSpec.glow1));
    root.style.setProperty('--nexus-glow-2', sc(bgSpec.glow2));
    root.style.setProperty('--nexus-glow-3', sc(bgSpec.glow3));

    // Semantic hue-shifted surface/accent tokens so ALL dashboard CSS chrome harmonizes cleanly
    const isCobaltTheme = config.backgroundStyle === 'KACA_CAIR_BENING' || config.backgroundStyle === 'KACA_BIRU_ROBOT';
    const isConanTheme = config.backgroundStyle === 'DETEKTIF_CONAN_KOMIK';
    const isSaitamaTheme = config.backgroundStyle === 'SAITAMA_KOMIK';
    const isCrimsonTheme = config.backgroundStyle === 'PUTRI_PITA_MERAH';
    if (isCobaltTheme || isConanTheme || isSaitamaTheme || isCrimsonTheme) {
      const base = isCobaltTheme
        ? {
            a1: 'rgba(147, 197, 253, 1)',
            a2: 'rgba(59, 130, 246, 1)',
            a3: 'rgba(29, 78, 216, 1)',
            a4: 'rgba(56, 189, 248, 1)',
            dark1: 'rgba(37, 99, 235, 0.24)',
            dark2: 'rgba(15, 42, 108, 0.34)',
            dark3: 'rgba(3, 10, 36, 0.72)',
            shadow: 'rgba(2, 6, 23, 0.94)',
            glow: 'rgba(59, 130, 246, 0.34)',
            glowStrong: 'rgba(59, 130, 246, 0.45)',
            rim1: 'rgba(255, 255, 255, 0.88)',
            rim2: 'rgba(96, 165, 250, 0.68)',
            rim3: 'rgba(56, 189, 248, 0.48)',
            rim4: 'rgba(191, 219, 254, 0.65)',
            rim5: 'rgba(59, 130, 246, 0.76)',
            cta1: 'rgba(147, 197, 253, 0.78)',
            cta2: 'rgba(59, 130, 246, 0.82)',
            cta3: 'rgba(29, 78, 216, 0.90)',
            ctaHover1: 'rgba(191, 219, 254, 0.88)',
            ctaHover2: 'rgba(59, 130, 246, 0.92)',
            ctaHover3: 'rgba(37, 99, 235, 0.95)',
            ctaBorder: 'rgba(219, 234, 254, 0.86)',
            sq1: 'rgba(96, 165, 250, 0.42)',
            sq2: 'rgba(29, 78, 216, 0.48)',
            pill1: 'rgba(96, 165, 250, 0.36)',
            pill2: 'rgba(37, 99, 235, 0.28)',
            pill3: 'rgba(15, 42, 108, 0.42)',
            int1: 'rgba(59, 130, 246, 0.20)',
            int2: 'rgba(15, 42, 108, 0.28)',
            intH1: 'rgba(96, 165, 250, 0.30)',
            intH2: 'rgba(29, 78, 216, 0.36)',
            inp1: 'rgba(30, 64, 175, 0.24)',
            inp2: 'rgba(4, 12, 36, 0.55)',
            hard: 'rgba(37, 99, 235, 0.55)',
            solid: '#60A5FA',
          }
        : isConanTheme
          ? {
              a1: 'rgba(253, 230, 138, 1)',
              a2: 'rgba(251, 191, 36, 1)',
              a3: 'rgba(239, 68, 68, 1)',
              a4: 'rgba(245, 158, 11, 1)',
              dark1: 'rgba(38, 27, 18, 0.42)',
              dark2: 'rgba(18, 12, 8, 0.56)',
              dark3: 'rgba(7, 5, 4, 0.84)',
              shadow: 'rgba(7, 5, 4, 0.96)',
              glow: 'rgba(251, 191, 36, 0.26)',
              glowStrong: 'rgba(251, 191, 36, 0.42)',
              rim1: 'rgba(253, 230, 138, 0.92)',
              rim2: 'rgba(251, 191, 36, 0.74)',
              rim3: 'rgba(239, 68, 68, 0.58)',
              rim4: 'rgba(255, 255, 255, 0.66)',
              rim5: 'rgba(245, 158, 11, 0.78)',
              cta1: '#FDE68A',
              cta2: '#FBBF24',
              cta3: '#F59E0B',
              ctaHover1: '#FEF3C7',
              ctaHover2: '#FBBF24',
              ctaHover3: '#F59E0B',
              ctaBorder: 'rgba(254, 243, 199, 0.95)',
              sq1: 'rgba(251, 191, 36, 0.34)',
              sq2: 'rgba(146, 64, 14, 0.42)',
              pill1: 'rgba(251, 191, 36, 0.34)',
              pill2: 'rgba(217, 119, 6, 0.28)',
              pill3: 'rgba(69, 26, 3, 0.45)',
              int1: 'rgba(251, 191, 36, 0.16)',
              int2: 'rgba(38, 27, 18, 0.36)',
              intH1: 'rgba(251, 191, 36, 0.28)',
              intH2: 'rgba(180, 83, 9, 0.34)',
              inp1: 'rgba(120, 53, 15, 0.24)',
              inp2: 'rgba(14, 9, 5, 0.62)',
              hard: 'rgba(185, 28, 28, 0.85)',
              solid: '#FBBF24',
            }
          : isSaitamaTheme
            ? {
                a1: 'rgba(254, 240, 138, 1)',
                a2: 'rgba(250, 204, 21, 1)',
                a3: 'rgba(239, 68, 68, 1)',
                a4: 'rgba(234, 179, 8, 1)',
                dark1: 'rgba(28, 28, 34, 0.42)',
                dark2: 'rgba(12, 12, 16, 0.56)',
                dark3: 'rgba(6, 6, 8, 0.84)',
                shadow: 'rgba(5, 5, 7, 0.96)',
                glow: 'rgba(250, 204, 21, 0.26)',
                glowStrong: 'rgba(250, 204, 21, 0.44)',
                rim1: 'rgba(255, 255, 255, 0.92)',
                rim2: 'rgba(250, 204, 21, 0.86)',
                rim3: 'rgba(239, 68, 68, 0.66)',
                rim4: 'rgba(254, 240, 138, 0.78)',
                rim5: 'rgba(250, 204, 21, 0.78)',
                cta1: '#FEF08A',
                cta2: '#FACC15',
                cta3: '#EAB308',
                ctaHover1: '#FEF9C3',
                ctaHover2: '#FACC15',
                ctaHover3: '#EAB308',
                ctaBorder: 'rgba(255, 255, 255, 0.94)',
                sq1: 'rgba(250, 204, 21, 0.34)',
                sq2: 'rgba(161, 98, 7, 0.40)',
                pill1: 'rgba(250, 204, 21, 0.36)',
                pill2: 'rgba(234, 179, 8, 0.26)',
                pill3: 'rgba(28, 28, 34, 0.48)',
                int1: 'rgba(250, 204, 21, 0.16)',
                int2: 'rgba(28, 28, 34, 0.38)',
                intH1: 'rgba(250, 204, 21, 0.28)',
                intH2: 'rgba(161, 98, 7, 0.32)',
                inp1: 'rgba(39, 39, 42, 0.32)',
                inp2: 'rgba(7, 7, 10, 0.64)',
                hard: 'rgba(239, 68, 68, 0.85)',
                solid: '#FACC15',
              }
            : {
                a1: 'rgba(253, 164, 175, 1)',
                a2: 'rgba(244, 63, 94, 1)',
                a3: 'rgba(225, 29, 72, 1)',
                a4: 'rgba(159, 18, 57, 1)',
                dark1: 'rgba(56, 9, 23, 0.44)',
                dark2: 'rgba(24, 4, 11, 0.58)',
                dark3: 'rgba(9, 2, 5, 0.84)',
                shadow: 'rgba(8, 1, 4, 0.96)',
                glow: 'rgba(244, 63, 94, 0.32)',
                glowStrong: 'rgba(244, 63, 94, 0.48)',
                rim1: 'rgba(255, 255, 255, 0.92)',
                rim2: 'rgba(253, 164, 175, 0.74)',
                rim3: 'rgba(244, 63, 94, 0.66)',
                rim4: 'rgba(225, 29, 72, 0.72)',
                rim5: 'rgba(255, 228, 230, 0.62)',
                cta1: 'rgba(251, 113, 133, 0.86)',
                cta2: 'rgba(225, 29, 72, 0.90)',
                cta3: 'rgba(159, 18, 57, 0.95)',
                ctaHover1: 'rgba(253, 164, 175, 0.92)',
                ctaHover2: 'rgba(244, 63, 94, 0.94)',
                ctaHover3: 'rgba(190, 18, 60, 0.96)',
                ctaBorder: 'rgba(255, 228, 230, 0.88)',
                sq1: 'rgba(244, 63, 94, 0.42)',
                sq2: 'rgba(159, 18, 57, 0.48)',
                pill1: 'rgba(244, 63, 94, 0.36)',
                pill2: 'rgba(225, 29, 72, 0.28)',
                pill3: 'rgba(56, 9, 23, 0.46)',
                int1: 'rgba(244, 63, 94, 0.20)',
                int2: 'rgba(56, 9, 23, 0.36)',
                intH1: 'rgba(244, 63, 94, 0.32)',
                intH2: 'rgba(159, 18, 57, 0.40)',
                inp1: 'rgba(136, 19, 55, 0.28)',
                inp2: 'rgba(14, 3, 7, 0.62)',
                hard: 'rgba(225, 29, 72, 0.62)',
                solid: '#F43F5E',
              };
      root.style.setProperty('--nexus-t-shadow', sc(base.shadow));
      root.style.setProperty('--nexus-t-glow', sc(base.glow));
      root.style.setProperty('--nexus-t-glow-strong', sc(base.glowStrong));
      root.style.setProperty('--nexus-t-rim-1', sc(base.rim1));
      root.style.setProperty('--nexus-t-rim-2', sc(base.rim2));
      root.style.setProperty('--nexus-t-rim-3', sc(base.rim3));
      root.style.setProperty('--nexus-t-rim-4', sc(base.rim4));
      root.style.setProperty('--nexus-t-rim-5', sc(base.rim5));
      root.style.setProperty('--nexus-t-dock-1', sc(base.dark1));
      root.style.setProperty('--nexus-t-dock-2', sc(base.dark2));
      root.style.setProperty('--nexus-t-dock-3', sc(base.dark3));
      root.style.setProperty('--nexus-t-cta-1', sc(base.cta1));
      root.style.setProperty('--nexus-t-cta-2', sc(base.cta2));
      root.style.setProperty('--nexus-t-cta-3', sc(base.cta3));
      root.style.setProperty('--nexus-t-cta-h1', sc(base.ctaHover1));
      root.style.setProperty('--nexus-t-cta-h2', sc(base.ctaHover2));
      root.style.setProperty('--nexus-t-cta-h3', sc(base.ctaHover3));
      root.style.setProperty('--nexus-t-cta-border', sc(base.ctaBorder));
      root.style.setProperty('--nexus-t-sq-1', sc(base.sq1));
      root.style.setProperty('--nexus-t-sq-2', sc(base.sq2));
      root.style.setProperty('--nexus-t-pill-1', sc(base.pill1));
      root.style.setProperty('--nexus-t-pill-2', sc(base.pill2));
      root.style.setProperty('--nexus-t-pill-3', sc(base.pill3));
      root.style.setProperty('--nexus-t-int-1', sc(base.int1));
      root.style.setProperty('--nexus-t-int-2', sc(base.int2));
      root.style.setProperty('--nexus-t-int-h1', sc(base.intH1));
      root.style.setProperty('--nexus-t-int-h2', sc(base.intH2));
      root.style.setProperty('--nexus-t-inp-1', sc(base.inp1));
      root.style.setProperty('--nexus-t-inp-2', sc(base.inp2));
      root.style.setProperty('--nexus-t-hard', sc(base.hard));
      root.style.setProperty('--nexus-t-solid', sc(base.solid));
      root.style.setProperty('--nexus-t-a1', sc(base.a1));
      root.style.setProperty('--nexus-t-a2', sc(base.a2));
      root.style.setProperty('--nexus-t-a3', sc(base.a3));
      root.style.setProperty('--nexus-t-a4', sc(base.a4));
    }
  }, [config]);

  const updateConfig = (patch: Partial<NexusGlassWebConfig>) => {
    setConfig((prev) => ({ ...prev, ...patch }));
  };

  const resetConfig = () => setConfig(DEFAULT_GLASS_CONFIG);

  return (
    <GlassThemeContext.Provider value={{ config, updateConfig, resetConfig }}>
      {children}
    </GlassThemeContext.Provider>
  );
};

export function useGlassTheme() {
  return useContext(GlassThemeContext);
}
