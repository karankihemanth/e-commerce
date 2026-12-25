import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { ReactLenis, useLenis } from 'lenis/react';

gsap.registerPlugin(ScrollTrigger);

function ScrollSync() {
  const { pathname } = useLocation();
  const lenis = useLenis(ScrollTrigger.update);

  useEffect(() => {
    if (!lenis) return undefined;
    const onPopState = () => {
      lenis.reset();
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, [lenis]);

  useEffect(() => {
    if (!lenis) return;
    lenis.reset();
    window.scrollTo(0, 0);
    ScrollTrigger.refresh();
  }, [pathname, lenis]);

  return null;
}

export default function SmoothScroll({ children }) {
  return (
    <ReactLenis root options={{ autoRaf: true, stopInertiaOnNavigate: true, anchors: true }}>
      <ScrollSync />
      {children}
    </ReactLenis>
  );
}
