import { useEffect, useRef } from 'react';

export default function VantaFogBackdrop() {
  const containerRef = useRef(null);

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return undefined;

    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const isDesktop = window.matchMedia('(min-width: 768px)').matches;
    if (reducedMotion || !isDesktop) {
      return undefined;
    }

    let effect = null;
    let cancelled = false;

    Promise.all([import('three'), import('vanta/dist/vanta.fog.min')])
      .then(([THREE, fogModule]) => {
        if (cancelled || !containerRef.current) return;
        const initFog = fogModule.default;
        if (typeof initFog !== 'function') return;
        window.THREE = THREE;
        effect = initFog({
          el: containerRef.current,
          THREE,
          mouseControls: false,
          touchControls: false,
          gyroControls: false,
          minHeight: 240,
          minWidth: 320,
          highlightColor: 0xf7e7c6,
          midtoneColor: 0xdfb98d,
          lowlightColor: 0xca8f98,
          baseColor: 0xf6eee2,
          blurFactor: 0.72,
          speed: 0.75,
          zoom: 1.0,
        });
      })
      .catch(() => {
        // Gracefully fall back to the CSS linen gradient if WebGL is unavailable.
      });

    return () => {
      cancelled = true;
      if (effect && typeof effect.destroy === 'function') {
        effect.destroy();
      }
    };
  }, []);

  return <div ref={containerRef} className="hero-vanta-layer" aria-hidden="true" />;
}
