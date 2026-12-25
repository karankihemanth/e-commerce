import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { useGSAP } from '@gsap/react';
import { productApi } from '../api/endpoints';
import { useCart } from '../context/CartContext';
import ProductCard from '../components/ProductCard';
import VantaFogBackdrop from '../components/VantaFogBackdrop';

gsap.registerPlugin(useGSAP, ScrollTrigger);

export default function HomePage() {
  const pageRef = useRef(null);
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [feedback, setFeedback] = useState('');
  const { addItem } = useCart();

  useEffect(() => {
    let active = true;
    productApi
      .list({ availableOnly: true, sort: 'newest', page: 0, size: 8 })
      .then((res) => {
        if (active) setProducts(res.data?.content || []);
      })
      .catch(() => {
        if (active) setProducts([]);
      })
      .finally(() => {
        if (active) {
          setLoading(false);
          ScrollTrigger.refresh();
        }
      });
    return () => {
      active = false;
    };
  }, []);

  useGSAP(
    () => {
      const mm = gsap.matchMedia();
      mm.add(
        {
          reduceMotion: '(prefers-reduced-motion: reduce)',
          motionOk: '(prefers-reduced-motion: no-preference)',
        },
        (context) => {
          const { reduceMotion } = context.conditions;
          if (reduceMotion) return;

          gsap.from('[data-hero]', {
            autoAlpha: 0,
            y: 24,
            duration: 0.75,
            stagger: 0.09,
            ease: 'power3.out',
            clearProps: 'transform,opacity,visibility',
          });

          gsap.from('[data-reveal="section"]', {
            autoAlpha: 0,
            y: 28,
            duration: 0.7,
            ease: 'power2.out',
            clearProps: 'transform,opacity,visibility',
            scrollTrigger: {
              trigger: '.craft-section',
              start: 'top 82%',
              once: true,
            },
          });

          gsap.from('[data-reveal="tile"]', {
            autoAlpha: 0,
            y: 22,
            duration: 0.6,
            stagger: 0.1,
            ease: 'power2.out',
            clearProps: 'transform,opacity,visibility',
            scrollTrigger: {
              trigger: '.collection-strip',
              start: 'top 84%',
              once: true,
            },
          });
        }
      );
      return () => mm.revert();
    },
    { scope: pageRef }
  );

  const handleAdd = async (productId) => {
    setFeedback('');
    try {
      await addItem(productId, 1);
      setFeedback('Added handmade bangle to your bag.');
    } catch (err) {
      setFeedback(err?.response?.data?.message || 'Unable to add this design right now.');
    }
  };

  return (
    <div ref={pageRef}>
      <section className="hero-section">
        <VantaFogBackdrop />
        <div className="container hero-grid">
          <div>
            <span className="eyebrow" data-hero>Silk &amp; Zari Thread Atelier</span>
            <h1 className="hero-title" data-hero>BANGLE STORE</h1>
            <p className="hero-subtitle" data-hero>Handcrafted Threads. Timeless Beauty.</p>
            <p className="hero-copy" data-hero>
              Discover handmade thread art bangles, thoughtfully crafted to bring colour, tradition and individuality to every moment.
            </p>
            <div className="hero-ctas" data-hero>
              <Link to="/products" className="btn btn-primary">Explore Collection</Link>
              <Link to="/craft" className="btn btn-outline">Discover Our Craft</Link>
            </div>
          </div>

          <div className="hero-media-frame" data-hero>
            <img
              src="/images/hero-thread-bangles.jpg"
              alt="Handmade ruby crimson, antique zari gold, emerald, and ivory silk thread art bangles"
            />
            <div className="hero-caption">
              <span>Silk &amp; zari thread art</span>
              <span>Small-batch handcrafted</span>
            </div>
          </div>
        </div>
      </section>

      <section className="section">
        <div className="container">
          <div className="section-header">
            <div>
              <span className="eyebrow">Curated Lineup</span>
              <h2 className="section-title">Thread Art Collections</h2>
              <p className="section-lead">
                Every bangle in our boutique is exclusively a handmade thread art piece—wrapped in glossy silk, resham, and zari.
              </p>
            </div>
          </div>
          <div className="collection-strip">
            <Link to="/products?category=THREAD_ART" className="collection-tile" data-reveal="tile">
              <span className="badge badge-sindoor" style={{ alignSelf: 'flex-start' }}>Signature</span>
              <h3 className="serif" style={{ fontSize: '1.8rem', margin: 0 }}>Signature Thread Art</h3>
              <p style={{ color: 'var(--bs-ink-soft)', margin: 0, fontSize: '0.92rem' }}>
                Intricate multi-tone wrapping, stone motifs, and hand-tied zari accents.
              </p>
            </Link>
            <Link to="/products?category=PREMIUM" className="collection-tile" data-reveal="tile">
              <span className="badge badge-zari" style={{ alignSelf: 'flex-start' }}>Festive</span>
              <h3 className="serif" style={{ fontSize: '1.8rem', margin: 0 }}>Bridal &amp; Festive Sets</h3>
              <p style={{ color: 'var(--bs-ink-soft)', margin: 0, fontSize: '0.92rem' }}>
                Richly embellished ceremonial stacks crafted for weddings and festive occasions.
              </p>
            </Link>
            <Link to="/products?category=REGULAR" className="collection-tile" data-reveal="tile">
              <span className="badge badge-emerald" style={{ alignSelf: 'flex-start' }}>Everyday</span>
              <h3 className="serif" style={{ fontSize: '1.8rem', margin: 0 }}>Everyday Silk Wraps</h3>
              <p style={{ color: 'var(--bs-ink-soft)', margin: 0, fontSize: '0.92rem' }}>
                Featherlight single-tone and dual-tone silk bangles built for daily grace.
              </p>
            </Link>
          </div>
        </div>
      </section>

      <section className="section section-sand">
        <div className="container">
          <div className="section-header">
            <div>
              <span className="eyebrow">Featured Arrivals</span>
              <h2 className="section-title">From the Workbench</h2>
            </div>
            <Link to="/products" className="btn btn-outline btn-sm">View All Designs</Link>
          </div>

          {feedback && <div className="alert alert-info">{feedback}</div>}

          {loading ? (
            <div className="card empty-state">Loading available bangle designs...</div>
          ) : products.length === 0 ? (
            <div className="card empty-state">
              <h3 className="serif" style={{ fontSize: '1.7rem', marginBottom: '0.4rem' }}>
                New Designs Arriving Soon
              </h3>
              <p style={{ margin: 0 }}>
                Our artisans are preparing the next small-batch collection of handmade thread art bangles. Please check back shortly.
              </p>
            </div>
          ) : (
            <div className="product-grid">
              {products.map((product) => (
                <ProductCard key={product.id} product={product} onAdd={handleAdd} />
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="section craft-section">
        <div className="container split-grid" data-reveal="section">
          <div className="craft-image-card">
            <img
              src="/images/craft-artisan-hands.jpg"
              alt="Artisan hands wrapping gold zari and crimson silk thread around a bangle base"
            />
          </div>
          <div>
            <span className="eyebrow">The Craft</span>
            <h2 className="section-title" style={{ marginBottom: '1rem' }}>
              Wrapped by Hand, Strand by Strand
            </h2>
            <p style={{ color: 'var(--bs-ink-soft)', marginBottom: '1.25rem' }}>
              Each handmade bangle begins with a smooth, balanced core carefully wound with lustrous silk thread and finished with fine zari work and hand-set bead accents. No mass-molded plastic shortcuts—only tactile warmth and enduring craft.
            </p>
            <div className="pillars">
              <div className="pillar-card">
                <h4 className="serif" style={{ fontSize: '1.25rem', marginBottom: '0.25rem' }}>Silk &amp; Zari</h4>
                <p style={{ margin: 0, fontSize: '0.84rem', color: 'var(--bs-ink-soft)' }}>High-sheen resham threads matched to traditional palettes.</p>
              </div>
              <div className="pillar-card">
                <h4 className="serif" style={{ fontSize: '1.25rem', marginBottom: '0.25rem' }}>Small Batch</h4>
                <p style={{ margin: 0, fontSize: '0.84rem', color: 'var(--bs-ink-soft)' }}>Carefully finished in limited runs with live stock accuracy.</p>
              </div>
              <div className="pillar-card">
                <h4 className="serif" style={{ fontSize: '1.25rem', marginBottom: '0.25rem' }}>Careful Dispatch</h4>
                <p style={{ margin: 0, fontSize: '0.84rem', color: 'var(--bs-ink-soft)' }}>Cushioned keepsake packaging and safe online checkout.</p>
              </div>
            </div>
            <div style={{ marginTop: '1.8rem' }}>
              <Link to="/craft" className="btn btn-zari">Read Our Story</Link>
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}
