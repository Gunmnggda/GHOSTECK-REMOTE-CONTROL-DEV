import React from 'react';
import { Check, Palette, RotateCcw, Shield, Sparkles } from 'lucide-react';
import {
  useGlassTheme,
  WEB_THEME_OPTIONS,
  getThemeLabel,
  type WebBackgroundStyle,
} from '../context/GlassThemeContext';
import animeWallpaperUrl from '../assets/images/theme_anime_dark_glass_1797520795222.jpg';
import cobaltLiquidWallpaperUrl from '../assets/images/theme_cobalt_liquid_glass_1797520794735.jpg';
import conanMangaUrl from '../assets/images/nexus_theme_conan_manga.jpg';
import conanGlassUrl from '../assets/images/nexus_theme_conan_glass.jpg';
import crimsonLadyUrl from '../assets/images/nexus_theme_crimson_lady.jpg';
import saitamaSuitUrl from '../assets/images/nexus_theme_saitama_suit.jpg';
import saitamaChibiUrl from '../assets/images/nexus_theme_saitama_chibi.jpg';
import saitamaMangaUrl from '../assets/images/nexus_theme_saitama_manga.jpg';
import robotMascotUrl from '../assets/images/nexus_theme_robot_mascot.png';
import robotAvatarUrl from '../assets/images/nexus_theme_robot_avatar.png';

const TRANSPARENCY_PRESETS = [
  { label: '15%', value: 0.15 },
  { label: '50%', value: 0.50 },
  { label: '75%', value: 0.75 },
  { label: '90%', value: 0.90 },
];

const HUE_PRESETS = [
  { label: 'Asli', deg: 0, color: '#38BDF8' },
  { label: 'Ungu', deg: 30, color: '#818CF8' },
  { label: 'Magenta', deg: 85, color: '#E879F9' },
  { label: 'Mawar', deg: 145, color: '#FB7185' },
  { label: 'Oranye', deg: 195, color: '#FB923C' },
  { label: 'Emas', deg: 230, color: '#FACC15' },
  { label: 'Zamrud', deg: 295, color: '#34D399' },
  { label: 'Toska', deg: 335, color: '#2DD4BF' },
];

export const ThemeSettingsView: React.FC = () => {
  const { config, updateConfig, resetConfig } = useGlassTheme();
  const activeStyle = config.backgroundStyle;
  const transparencyPct = Math.round(config.glassTransparency * 100);
  const borderPct = Math.round(config.borderOpacity * 100);
  const glowPct = Math.round(config.glowIntensity * 100);

  const renderSwatchPreview = (style: WebBackgroundStyle) => {
    if (style === 'MANGA_KERTAS_KOMIK') {
      return (
        <div
          className="relative h-24 rounded-md overflow-hidden border-2 border-[#111111] shadow-[3px_3px_0_#111111]"
          style={{ background: 'linear-gradient(155deg, #FCF8EF 0%, #EFE2C8 100%)' }}
        >
          <img
            src={saitamaSuitUrl}
            alt="Manga Kertas Komik"
            className="absolute right-0 top-0 h-full w-24 object-cover object-top sepia contrast-125 brightness-105 opacity-95"
            style={{
              maskImage: 'linear-gradient(to left, #000 62%, transparent 100%)',
              WebkitMaskImage: 'linear-gradient(to left, #000 62%, transparent 100%)',
            }}
          />
          <div className="relative z-10 p-2.5 flex flex-col justify-between h-full">
            <span className="text-[10px] font-black italic tracking-wide text-[#111111]">
              GHOSTECK COMIC
            </span>
            <div className="flex items-center justify-between">
              <span className="text-[9px] font-mono font-bold text-[#3D342A]">#1 INK</span>
              <span className="px-2 py-0.5 rounded bg-[#111111] text-[#FCF8EF] text-[9px] font-bold">
                Tombol
              </span>
            </div>
          </div>
        </div>
      );
    }
    if (style === 'KACA_GELAP_ANIME') {
      return (
        <div className="relative h-24 rounded-2xl overflow-hidden border border-white/40 bg-zinc-950">
          <img
            src={animeWallpaperUrl}
            alt="Kaca Gelap Anime"
            className="w-full h-full object-cover object-top"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-black/85 via-black/25 to-transparent" />
          <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
            <span className="text-[10px] font-mono tracking-widest text-white/95 font-bold">/// ANIME</span>
            <span className="px-2 py-0.5 rounded-full bg-white text-zinc-950 text-[9px] font-bold">Tombol</span>
          </div>
        </div>
      );
    }
    if (style === 'KACA_CAIR_BENING') {
      return (
        <div
          className="relative h-24 rounded-2xl overflow-hidden border border-blue-300/60 bg-[#020718]"
          style={
            activeStyle === style && config.themeHueShift
              ? { filter: `hue-rotate(${config.themeHueShift}deg)` }
              : undefined
          }
        >
          <img
            src={cobaltLiquidWallpaperUrl}
            alt="Kaca Cair Bening"
            className="w-full h-full object-cover object-center"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-[#020718]/80 via-transparent to-transparent" />
          <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
            <span className="text-[10px] font-mono tracking-widest text-blue-200 font-bold">| KOBALT</span>
            <span className="px-2 py-0.5 rounded-full bg-blue-500 border border-blue-200/70 text-white text-[9px] font-bold">
              Tombol
            </span>
          </div>
        </div>
      );
    }
    if (style === 'KACA_BIRU_ROBOT') {
      return (
        <div
          className="relative h-24 rounded-2xl overflow-hidden border border-sky-300/75 bg-[#02091E]"
          style={
            activeStyle === style && config.themeHueShift
              ? { filter: `hue-rotate(${config.themeHueShift}deg)` }
              : undefined
          }
        >
          <img
            src={cobaltLiquidWallpaperUrl}
            alt="Kaca Biru"
            className="w-full h-full object-cover object-center"
          />
          <img
            src={robotMascotUrl}
            alt="Maskot Robot GHOSTECK"
            className="absolute right-0 -top-1 h-24 w-28 object-contain opacity-95"
          />
          <img
            src={robotAvatarUrl}
            alt="Ikon Robot"
            className="absolute top-2 left-2.5 w-7 h-7 rounded-full border border-sky-300/80 shadow-md"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-[#02091E]/80 via-transparent to-transparent" />
          <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
            <span className="text-[10px] font-mono tracking-widest text-sky-200 font-bold">| KACA BIRU</span>
            <span className="px-2 py-0.5 rounded-full bg-sky-500 border border-sky-200/80 text-white text-[9px] font-bold">
              Tombol
            </span>
          </div>
        </div>
      );
    }
    if (style === 'DETEKTIF_CONAN_KOMIK') {
      return (
        <div className="relative h-24 rounded-2xl overflow-hidden border border-amber-400/65 bg-[#070504]">
          <img
            src={conanMangaUrl}
            alt="Panel Manga Conan"
            className="absolute inset-0 w-full h-full object-cover opacity-35"
          />
          <img
            src={conanGlassUrl}
            alt="Detektif Conan Komik"
            className="w-full h-full object-cover object-center opacity-90"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-[#070504]/85 via-black/20 to-transparent" />
          <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
            <span className="text-[10px] font-mono tracking-widest text-amber-300 font-bold">CASE #1412</span>
            <span className="px-2 py-0.5 rounded-full bg-amber-400 text-zinc-950 text-[9px] font-bold">Tombol</span>
          </div>
        </div>
      );
    }
    if (style === 'SAITAMA_KOMIK') {
      return (
        <div className="relative h-24 rounded-2xl overflow-hidden border border-yellow-400/70 bg-[#050507]">
          <img
            src={saitamaMangaUrl}
            alt="Manga Saitama"
            className="absolute inset-0 w-full h-full object-cover opacity-35"
          />
          <img
            src={saitamaSuitUrl}
            alt="Saitama Komik"
            className="w-full h-full object-cover object-top opacity-90"
          />
          <img
            src={saitamaChibiUrl}
            alt="Saitama Chibi"
            className="absolute top-1.5 right-2 w-8 h-8 rounded-full object-cover object-top border-2 border-yellow-400 shadow-md"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-[#050507]/85 via-black/20 to-transparent" />
          <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
            <span className="text-[10px] font-mono tracking-widest text-yellow-300 font-bold">/// ONE PUNCH</span>
            <span className="px-2 py-0.5 rounded-full bg-yellow-400 text-zinc-950 text-[9px] font-bold">Tombol</span>
          </div>
        </div>
      );
    }
    if (style === 'PUTRI_PITA_MERAH') {
      return (
        <div className="relative h-24 rounded-2xl overflow-hidden border border-rose-500/70 bg-[#050103]">
          <img
            src={crimsonLadyUrl}
            alt="Putri Pita Merah"
            className="w-full h-full object-cover object-top"
          />
          <div className="absolute inset-0 bg-gradient-to-t from-[#050103]/85 via-black/15 to-transparent" />
          <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
            <span className="text-[10px] font-mono tracking-widest text-rose-300 font-bold">| CRIMSON</span>
            <span className="px-2 py-0.5 rounded-full bg-rose-600 border border-rose-200/70 text-white text-[9px] font-bold">
              Tombol
            </span>
          </div>
        </div>
      );
    }
    return (
      <div
        className="relative h-24 rounded-2xl overflow-hidden border border-white/45"
        style={{
          background: 'linear-gradient(135deg, #020203 0%, #141519 48%, #030304 100%)',
        }}
      >
        <div
          className="absolute -inset-x-6 top-7 h-8 -rotate-12 opacity-65"
          style={{
            background: 'linear-gradient(90deg, transparent, rgba(255,255,255,0.28), transparent)',
            filter: 'blur(6px)',
          }}
        />
        <div className="absolute bottom-2 left-2.5 right-2.5 flex items-center justify-between">
          <span className="text-[10px] font-mono tracking-widest text-zinc-200 font-bold">| KRISTAL</span>
          <span className="px-2 py-0.5 rounded-full bg-white/18 border border-white/50 text-white text-[9px] font-semibold">
            Tombol
          </span>
        </div>
      </div>
    );
  };

  return (
    <div className="space-y-6">
      {/* Live Preview Banner matching Controller APK */}
      <section className="glass-panel p-5 sm:p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3.5">
            <div className="w-11 h-11 rounded-2xl nexus-squircle-icon flex items-center justify-center shrink-0">
              <Palette className="w-5 h-5 text-white" />
            </div>
            <div>
              <h2 className="text-base sm:text-lg font-semibold text-white">
                Pilihan Tema & Liquid Glass
              </h2>
              <p className="text-xs text-zinc-300/85">
                Tema aktif: <strong className="text-white">{getThemeLabel(activeStyle)}</strong> · Transparansi{' '}
                <span className="tabular-nums font-mono">{transparencyPct}%</span> · Blur{' '}
                <span className="tabular-nums font-mono">{config.blurIntensity}px</span>
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={resetConfig}
            className="px-4 py-2 rounded-full glass-interactive text-xs font-medium text-zinc-100 hover:text-white inline-flex items-center gap-2 cursor-pointer whitespace-nowrap"
          >
            <RotateCcw className="w-3.5 h-3.5" />
            <span>Reset ke Bawaan</span>
          </button>
        </div>

        {/* Miniature Live Sample Card mirroring Mobile Dashboard */}
        <div className="rounded-2xl border border-white/20 bg-black/25 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl nexus-squircle-icon flex items-center justify-center shrink-0">
              <Shield className="w-4 h-4 text-white" />
            </div>
            <div>
              <div className="text-xs text-zinc-300 flex items-center gap-2">
                <span>Pratinjau Panel Dasbor</span>
                <span className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded-full bg-white/10 border border-white/28 text-[10px] font-medium text-white">
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      activeStyle === 'KACA_BENING' ? 'bg-white' : 'bg-emerald-400'
                    }`}
                  />
                  Langsung
                </span>
              </div>
              <div className="text-sm font-semibold text-white mt-0.5">
                GHOSTECK SERVER · {getThemeLabel(activeStyle)}
              </div>
            </div>
          </div>

          <button
            type="button"
            className="px-4 py-2 rounded-full nexus-cta-primary text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-default whitespace-nowrap shrink-0"
          >
            <Sparkles className="w-3.5 h-3.5" />
            <span>Contoh Tombol Utama</span>
          </button>
        </div>
      </section>

      {/* 1. Theme Selection Cards (8 Official Themes) */}
      <section className="glass-panel p-5 sm:p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          {activeStyle === 'KACA_GELAP_ANIME' ? (
            <span className="font-mono text-xs font-bold tracking-widest text-white">///</span>
          ) : activeStyle === 'SAITAMA_KOMIK' ? (
            <span className="font-mono text-xs font-bold tracking-widest text-yellow-400">///</span>
          ) : activeStyle === 'MANGA_KERTAS_KOMIK' ? (
            <span className="font-mono text-xs font-black tracking-widest text-[#111111]">///</span>
          ) : (
            <span
              className={`w-1 h-4 rounded-full ${
                activeStyle === 'KACA_CAIR_BENING' || activeStyle === 'KACA_BIRU_ROBOT'
                  ? 'bg-sky-400'
                  : activeStyle === 'DETEKTIF_CONAN_KOMIK'
                    ? 'bg-amber-400'
                    : activeStyle === 'PUTRI_PITA_MERAH'
                      ? 'bg-rose-500'
                      : 'bg-white'
              }`}
            />
          )}
          <div>
            <h3 className="text-sm font-semibold text-white">1. Pilihan Tema Tampilan</h3>
            <p className="text-xs text-zinc-300/80">
              Ketuk salah satu dari 8 tema resmi — seluruh tampilan dasbor, bentuk panel, tombol & warna ikut berubah otomatis
            </p>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {WEB_THEME_OPTIONS.map((option) => {
            const selected = activeStyle === option.id;
            const selectedClass =
              option.id === 'MANGA_KERTAS_KOMIK'
                ? 'bg-[#EFE1C6] border-2 border-[#111111] rounded-md shadow-[4px_4px_0_#111111]'
                : option.id === 'KACA_CAIR_BENING' || option.id === 'KACA_BIRU_ROBOT'
                  ? 'bg-sky-500/20 border-sky-300/85 shadow-[0_0_24px_-6px_rgba(56,189,248,0.55)]'
                  : option.id === 'DETEKTIF_CONAN_KOMIK'
                    ? 'bg-amber-500/18 border-amber-400/85 shadow-[0_0_24px_-6px_rgba(251,191,36,0.48)]'
                    : option.id === 'SAITAMA_KOMIK'
                      ? 'bg-yellow-500/18 border-yellow-400/85 shadow-[4px_4px_0_rgba(239,68,68,0.65)] rounded-lg'
                      : option.id === 'PUTRI_PITA_MERAH'
                        ? 'bg-rose-500/20 border-rose-400/85 shadow-[0_0_24px_-6px_rgba(244,63,94,0.55)]'
                        : 'bg-white/14 border-white/80 shadow-[0_0_24px_-8px_rgba(255,255,255,0.35)]';
            const checkClass =
              option.id === 'MANGA_KERTAS_KOMIK'
                ? 'bg-[#111111] border-[#111111] text-[#FCF8EF]'
                : option.id === 'KACA_CAIR_BENING' || option.id === 'KACA_BIRU_ROBOT'
                  ? 'bg-sky-500 border-sky-200 text-white'
                  : option.id === 'DETEKTIF_CONAN_KOMIK'
                    ? 'bg-amber-400 border-amber-200 text-zinc-950'
                    : option.id === 'SAITAMA_KOMIK'
                      ? 'bg-yellow-400 border-yellow-200 text-zinc-950'
                      : option.id === 'PUTRI_PITA_MERAH'
                        ? 'bg-rose-600 border-rose-200 text-white'
                        : 'bg-white border-white text-zinc-950';
            return (
              <button
                key={option.id}
                type="button"
                onClick={() => updateConfig({ backgroundStyle: option.id })}
                className={`text-left rounded-3xl p-3.5 border transition-all cursor-pointer flex flex-col gap-3 ${
                  selected
                    ? selectedClass
                    : 'bg-white/[0.04] border-white/18 hover:border-white/45 hover:bg-white/[0.08]'
                }`}
              >
                {renderSwatchPreview(option.id)}

                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="text-sm font-semibold text-white">{option.label}</div>
                    <div className="text-[11px] text-zinc-300/85 mt-1 leading-relaxed">
                      {option.subtitle}
                    </div>
                  </div>
                  <div
                    className={`w-6 h-6 rounded-full flex items-center justify-center shrink-0 border ${
                      selected ? checkClass : 'border-white/25 text-transparent'
                    }`}
                  >
                    <Check className="w-3.5 h-3.5" />
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      </section>

      {/* 1b. Warna Tema (Gambar Tetap Sama) */}
      <section className="glass-panel p-5 sm:p-6 space-y-4">
        <div className="flex items-center justify-between gap-3">
          <div>
            <h3 className="text-sm font-semibold text-white">Warna Tema (Gambar Tetap Sama)</h3>
            <p className="text-xs text-zinc-300/80 mt-0.5">
              Hanya warna wallpaper, pendar & bingkai kaca yang berubah. Gambar tema tetap sama.
            </p>
          </div>
          <span className="text-xs font-mono font-semibold text-white tabular-nums">
            {Math.round(config.themeHueShift)}°
          </span>
        </div>

        <div className="flex flex-wrap gap-2">
          {HUE_PRESETS.map((preset) => {
            const active = Math.abs(config.themeHueShift - preset.deg) < 10;
            return (
              <button
                key={preset.label}
                type="button"
                onClick={() => updateConfig({ themeHueShift: preset.deg })}
                className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-xl border text-xs font-medium transition-all cursor-pointer ${
                  active
                    ? 'border-white/85 bg-white/15 text-white font-semibold'
                    : 'border-white/18 bg-white/[0.04] text-zinc-200 hover:border-white/45'
                }`}
              >
                <span
                  className="w-2.5 h-2.5 rounded-full shrink-0"
                  style={{ backgroundColor: preset.color }}
                />
                <span>{preset.label}</span>
              </button>
            );
          })}
        </div>

        <input
          type="range"
          min={0}
          max={360}
          step={1}
          value={Math.round(config.themeHueShift)}
          onChange={(e) => updateConfig({ themeHueShift: Number(e.target.value) })}
          className="w-full accent-white cursor-pointer"
          aria-label="Geser warna tema"
        />
      </section>

      {/* 2. Transparency & Optical Glass Sliders */}
      <section className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="glass-panel p-5 sm:p-6 space-y-5">
          <div>
            <h3 className="text-sm font-semibold text-white">2. Tingkat Transparansi & Kejernihan</h3>
            <p className="text-xs text-zinc-300/80 mt-0.5">
              Atur kebeningan panel kaca cair agar latar wallpaper tetap terlihat jernih
            </p>
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between text-xs tabular-nums">
              <span className="text-zinc-200 font-medium">Transparansi Kaca</span>
              <span className="font-mono font-semibold text-white">{transparencyPct}%</span>
            </div>
            <input
              type="range"
              min={15}
              max={95}
              step={1}
              value={transparencyPct}
              onChange={(e) => updateConfig({ glassTransparency: Number(e.target.value) / 100 })}
              className="w-full accent-white cursor-pointer"
              aria-label="Tingkat transparansi kaca"
            />
            <div className="grid grid-cols-4 gap-2 pt-1">
              {TRANSPARENCY_PRESETS.map((preset) => {
                const isActive = Math.abs(config.glassTransparency - preset.value) < 0.03;
                return (
                  <button
                    key={preset.label}
                    type="button"
                    onClick={() => updateConfig({ glassTransparency: preset.value })}
                    className={`py-1.5 rounded-full text-xs font-mono font-semibold cursor-pointer tabular-nums ${
                      isActive ? 'nexus-cta-primary' : 'glass-interactive text-zinc-200 hover:text-white'
                    }`}
                  >
                    {preset.label}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="space-y-2 pt-2 border-t border-white/12">
            <div className="flex items-center justify-between text-xs tabular-nums">
              <span className="text-zinc-200 font-medium">Efek Blur Latar (Backdrop Blur)</span>
              <span className="font-mono font-semibold text-white">{config.blurIntensity} px</span>
            </div>
            <input
              type="range"
              min={0}
              max={36}
              step={1}
              value={config.blurIntensity}
              onChange={(e) => updateConfig({ blurIntensity: Number(e.target.value) })}
              className="w-full accent-white cursor-pointer"
              aria-label="Intensitas blur kaca"
            />
          </div>

          <div className="space-y-2 pt-2 border-t border-white/12">
            <div className="flex items-center justify-between text-xs tabular-nums">
              <span className="text-zinc-200 font-medium">Opasitas Garis Tepi Kristal</span>
              <span className="font-mono font-semibold text-white">{borderPct}%</span>
            </div>
            <input
              type="range"
              min={8}
              max={68}
              step={1}
              value={borderPct}
              onChange={(e) => updateConfig({ borderOpacity: Number(e.target.value) / 100 })}
              className="w-full accent-white cursor-pointer"
              aria-label="Opasitas garis tepi kristal"
            />
          </div>
        </div>

        <div className="glass-panel p-5 sm:p-6 space-y-5">
          <div>
            <h3 className="text-sm font-semibold text-white">3. Kilau Optik, Sudut & Animasi</h3>
            <p className="text-xs text-zinc-300/80 mt-0.5">
              Sesuaikan pantulan cahaya, kelengkungan sudut panel, dan transisi gerak
            </p>
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between text-xs tabular-nums">
              <span className="text-zinc-200 font-medium">Kilau & Refleksi Cahaya</span>
              <span className="font-mono font-semibold text-white">{glowPct}%</span>
            </div>
            <input
              type="range"
              min={0}
              max={100}
              step={1}
              value={glowPct}
              onChange={(e) => updateConfig({ glowIntensity: Number(e.target.value) / 100 })}
              className="w-full accent-white cursor-pointer"
              aria-label="Kilau cahaya kaca"
            />
          </div>

          <div className="space-y-2 pt-2 border-t border-white/12">
            <div className="flex items-center justify-between text-xs tabular-nums">
              <span className="text-zinc-200 font-medium">Radius Sudut Panel</span>
              <span className="font-mono font-semibold text-white">{config.glassRadius} px</span>
            </div>
            <input
              type="range"
              min={12}
              max={32}
              step={1}
              value={config.glassRadius}
              onChange={(e) => updateConfig({ glassRadius: Number(e.target.value) })}
              className="w-full accent-white cursor-pointer"
              aria-label="Radius sudut panel"
            />
          </div>

          <div className="space-y-2 pt-2 border-t border-white/12">
            <div className="flex items-center justify-between text-xs tabular-nums">
              <span className="text-zinc-200 font-medium">Kecepatan Animasi</span>
              <span className="font-mono font-semibold text-white">{config.animationSpeed.toFixed(1)}x</span>
            </div>
            <input
              type="range"
              min={0.4}
              max={2.0}
              step={0.1}
              value={config.animationSpeed}
              onChange={(e) => updateConfig({ animationSpeed: Number(e.target.value) })}
              className="w-full accent-white cursor-pointer"
              aria-label="Kecepatan animasi"
            />
          </div>

          <div className="space-y-3 pt-2 border-t border-white/12">
            <label className="flex items-center justify-between gap-3 cursor-pointer">
              <div>
                <div className="text-xs font-medium text-white">Efek Cahaya Kaustik Dinamis</div>
                <div className="text-[11px] text-zinc-400">Menampilkan kilau spekular di sisi atas & bawah panel</div>
              </div>
              <input
                type="checkbox"
                checked={config.dynamicLightEffects}
                onChange={(e) => updateConfig({ dynamicLightEffects: e.target.checked })}
                className="w-4 h-4 accent-white cursor-pointer"
              />
            </label>

            <label className="flex items-center justify-between gap-3 cursor-pointer">
              <div>
                <div className="text-xs font-medium text-white">Kurangi Animasi (Reduced Motion)</div>
                <div className="text-[11px] text-zinc-400">Mempercepat pergantian tema & transisi antarmuka</div>
              </div>
              <input
                type="checkbox"
                checked={config.reducedAnimation}
                onChange={(e) => updateConfig({ reducedAnimation: e.target.checked })}
                className="w-4 h-4 accent-white cursor-pointer"
              />
            </label>
          </div>
        </div>
      </section>
    </div>
  );
};
