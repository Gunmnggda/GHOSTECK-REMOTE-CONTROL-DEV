import React, { useEffect, useRef, useState } from 'react';
import { Volume2 } from 'lucide-react';

interface EyeIntroOverlayProps {
  onFinished: () => void;
}

const EYE_VIDEO_SRC = '/assets/aistudio/Video_tanpa_kursor__1___1__604898a9.mp4';

export const EyeIntroOverlay: React.FC<EyeIntroOverlayProps> = ({ onFinished }) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const doneRef = useRef(false);
  const [needsGesture, setNeedsGesture] = useState(false);
  const [fadingOut, setFadingOut] = useState(false);
  const [showSkip, setShowSkip] = useState(false);

  const finish = () => {
    if (doneRef.current) return;
    doneRef.current = true;
    const vid = videoRef.current;
    if (vid) {
      vid.pause();
    }
    setFadingOut(true);
    window.setTimeout(() => {
      onFinished();
    }, 360);
  };

  useEffect(() => {
    const skipTimer = window.setTimeout(() => setShowSkip(true), 1200);
    const safetyTimer = window.setTimeout(() => {
      // Only auto-dismiss if video is actually playing (not waiting for user gesture)
      const vid = videoRef.current;
      if (vid && !vid.paused) finish();
    }, 16500);

    const vid = videoRef.current;
    if (vid) {
      vid.volume = 1;
      vid.muted = false;
      const playPromise = vid.play();
      if (playPromise && typeof playPromise.then === 'function') {
        playPromise.catch(() => {
          // Browser blocked unmuted autoplay; require one tap to play with original audio
          setNeedsGesture(true);
        });
      }
    }

    return () => {
      window.clearTimeout(skipTimer);
      window.clearTimeout(safetyTimer);
    };
  }, []);

  const handleStartWithSound = () => {
    const vid = videoRef.current;
    if (!vid) {
      finish();
      return;
    }
    setNeedsGesture(false);
    vid.currentTime = 0;
    vid.muted = false;
    vid.volume = 1;
    vid.play().catch(() => {
      finish();
    });
  };

  return (
    <div
      className={`fixed inset-0 z-[100] bg-black flex items-center justify-center transition-opacity duration-350 ${
        fadingOut ? 'opacity-0 pointer-events-none' : 'opacity-100'
      }`}
      role="dialog"
      aria-label="Animasi masuk mata NEXUS"
    >
      <video
        ref={videoRef}
        src={EYE_VIDEO_SRC}
        playsInline
        preload="auto"
        onEnded={finish}
        onError={finish}
        className="w-full h-full max-w-[100vw] max-h-[100vh] object-contain select-none"
      />

      {/* Vignette tipis agar menyatu mulus ke layar penuh */}
      <div
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            'linear-gradient(180deg, rgba(0,0,0,0.45) 0%, transparent 18%, transparent 82%, rgba(0,0,0,0.6) 100%)',
        }}
      />

      {/* Fallback gestur browser agar suara asli video tetap diputar 100% */}
      {needsGesture && (
        <button
          type="button"
          onClick={handleStartWithSound}
          className="absolute inset-0 flex flex-col items-center justify-center gap-4 bg-black/45 cursor-pointer group"
        >
          <div className="px-6 py-3 rounded-full bg-[#120306]/85 border border-red-500/75 shadow-[0_0_32px_rgba(239,68,68,0.45)] flex items-center gap-2.5 text-red-100 font-mono text-xs sm:text-sm tracking-[0.18em] uppercase transition-transform group-hover:scale-105">
            <Volume2 className="w-4 h-4 text-red-400" />
            <span>Ketuk untuk Masuk (Dengan Audio)</span>
          </div>
          <span className="text-[11px] font-mono tracking-widest text-red-200/75 uppercase">
            NEXUS REMOTE
          </span>
        </button>
      )}

      {(showSkip || needsGesture) && (
        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            finish();
          }}
          className="absolute bottom-7 right-6 px-4 py-2 rounded-full bg-[#0b0204]/80 hover:bg-[#1a0509] border border-red-500/65 text-red-100 font-mono text-[11px] font-bold tracking-[0.16em] uppercase cursor-pointer transition-colors"
        >
          Lewati ›
        </button>
      )}
    </div>
  );
};
