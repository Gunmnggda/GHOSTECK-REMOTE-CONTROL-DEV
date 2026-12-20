import React, { useEffect, useRef, useState } from 'react';
import { Volume2, VolumeX } from 'lucide-react';

interface EyeIntroOverlayProps {
  onFinished: () => void;
}

const EYE_VIDEO_SRC = '/media/nexus_eye_intro.mp4';

export const EyeIntroOverlay: React.FC<EyeIntroOverlayProps> = ({ onFinished }) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const doneRef = useRef(false);
  const userMutedRef = useRef(false);
  const [fadingOut, setFadingOut] = useState(false);
  const [isMuted, setIsMuted] = useState(false);
  const [showTapHint, setShowTapHint] = useState(false);
  const [videoFailed, setVideoFailed] = useState(false);

  const silenceAndPause = () => {
    const vid = videoRef.current;
    if (!vid) return;
    vid.muted = true;
    vid.pause();
  };

  const resumeIfActive = () => {
    if (doneRef.current || document.hidden || !document.hasFocus()) return;
    const vid = videoRef.current;
    if (!vid) return;
    vid.volume = 1;
    vid.muted = userMutedRef.current;
    const p = vid.play();
    if (p && typeof p.then === 'function') {
      p.then(() => {
        setIsMuted(vid.muted);
      }).catch(() => {
        vid.muted = true;
        setIsMuted(true);
        vid.play().catch(() => {
          // ignore playback rejection
        });
      });
    }
  };

  const finish = () => {
    if (doneRef.current) return;
    doneRef.current = true;
    silenceAndPause();
    setFadingOut(true);
    window.setTimeout(() => {
      onFinished();
    }, 360);
  };

  useEffect(() => {
    const hintTimer = window.setTimeout(() => setShowTapHint(true), 450);
    const vid = videoRef.current;

    if (vid && !document.hidden) {
      vid.volume = 1;
      vid.loop = true;
      vid.muted = false;
      const playPromise = vid.play();
      if (playPromise && typeof playPromise.then === 'function') {
        playPromise
          .then(() => {
            if (document.hidden || doneRef.current) {
              silenceAndPause();
            } else {
              setIsMuted(false);
            }
          })
          .catch(() => {
            // Browser blocked unmuted autoplay — start immediately muted so the eye plays right away
            vid.muted = true;
            setIsMuted(true);
            if (!document.hidden && !doneRef.current) {
              vid.play().catch(() => {
                // Keep screen visible; tapping still enters cleanly
              });
            }
          });
      }
    }

    const handleVisibilityChange = () => {
      if (document.hidden) {
        silenceAndPause();
      } else {
        resumeIfActive();
      }
    };

    const handleBlur = () => {
      silenceAndPause();
    };

    const handleFocus = () => {
      resumeIfActive();
    };

    const handlePageHide = () => {
      silenceAndPause();
    };

    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('blur', handleBlur);
    window.addEventListener('focus', handleFocus);
    window.addEventListener('pagehide', handlePageHide);
    window.addEventListener('beforeunload', handlePageHide);

    return () => {
      window.clearTimeout(hintTimer);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.removeEventListener('blur', handleBlur);
      window.removeEventListener('focus', handleFocus);
      window.removeEventListener('pagehide', handlePageHide);
      window.removeEventListener('beforeunload', handlePageHide);
      silenceAndPause();
    };
  }, []);

  const handleToggleSound = (e: React.MouseEvent) => {
    e.stopPropagation();
    const vid = videoRef.current;
    if (!vid) return;
    const nextMuted = !vid.muted;
    userMutedRef.current = nextMuted;
    vid.muted = nextMuted;
    vid.volume = 1;
    setIsMuted(nextMuted);
    if (vid.paused && !document.hidden && !doneRef.current) {
      vid.play().catch(() => {
        // ignore playback rejection
      });
    }
  };

  return (
    <div
      onClick={finish}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          finish();
        }
      }}
      role="button"
      tabIndex={0}
      aria-label="Halaman pembuka animasi mata NEXUS. Ketuk layar untuk masuk."
      className={`fixed inset-0 z-[999] bg-black flex items-center justify-center cursor-pointer select-none overflow-hidden transition-opacity duration-350 ${
        fadingOut ? 'opacity-0 pointer-events-none' : 'opacity-100'
      }`}
    >
      {!videoFailed ? (
        <video
          ref={videoRef}
          src={EYE_VIDEO_SRC}
          autoPlay
          loop
          playsInline
          preload="auto"
          onError={() => setVideoFailed(true)}
          className="w-full h-full max-w-[100vw] max-h-[100vh] object-contain pointer-events-none"
        />
      ) : (
        <div className="flex flex-col items-center justify-center gap-3 px-6 text-center pointer-events-none">
          <div className="w-3 h-3 rounded-full bg-red-500 animate-pulse shadow-[0_0_24px_rgba(239,68,68,0.85)]" />
          <span className="font-mono text-sm tracking-[0.28em] text-red-200 uppercase">
            NEXUS REMOTE
          </span>
        </div>
      )}

      {/* Vignette tipis agar menyatu mulus ke layar penuh */}
      <div
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            'linear-gradient(180deg, rgba(0,0,0,0.42) 0%, transparent 18%, transparent 80%, rgba(0,0,0,0.68) 100%)',
        }}
      />

      {/* Tombol ikon suara kecil di pojok atas kanan agar suara asli bisa diaktifkan tanpa menutup mata */}
      {!videoFailed && (
        <button
          type="button"
          onClick={handleToggleSound}
          aria-label={isMuted ? 'Aktifkan suara asli video' : 'Bisukan suara'}
          className="absolute top-5 right-5 p-2.5 rounded-full bg-black/55 border border-red-500/35 text-red-200/85 hover:text-white hover:border-red-400/70 transition-colors cursor-pointer"
        >
          {isMuted ? <VolumeX className="w-4 h-4" /> : <Volume2 className="w-4 h-4" />}
        </button>
      )}

      {/* Petunjuk tipis di bagian bawah tanpa tombol lewati */}
      <div
        className={`pointer-events-none absolute bottom-8 inset-x-0 flex justify-center transition-opacity duration-700 ${
          showTapHint && !fadingOut ? 'opacity-100' : 'opacity-0'
        }`}
      >
        <span className="font-mono text-[11px] tracking-[0.24em] text-red-100/75 uppercase animate-pulse">
          Ketuk layar untuk masuk
        </span>
      </div>
    </div>
  );
};
