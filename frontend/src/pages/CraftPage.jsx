import { Link } from 'react-router-dom';

export default function CraftPage() {
  return (
    <div className="container section">
      <span className="eyebrow">Atelier Story</span>
      <h1 className="section-title" style={{ marginBottom: '1.5rem' }}>
        The Art of Handmade Thread Bangles
      </h1>

      <div className="split-grid" style={{ marginBottom: '3.5rem' }}>
        <div className="craft-image-card">
          <img
            src="/images/craft-artisan-hands.jpg"
            alt="Artisan wrapping silk and gold zari thread around a bangle"
          />
        </div>
        <div>
          <h2 className="serif" style={{ fontSize: '2rem', marginBottom: '0.75rem' }}>
            Patience in Every Coil
          </h2>
          <p style={{ color: 'var(--bs-ink-soft)' }}>
            Every BANGLE STORE piece is wrapped exclusively by hand using rich silk, resham, and zari threads selected for sheen and colourfastness. We make no other jewellery or accessories—every tool, spool, and inspection step is devoted solely to thread art bangles.
          </p>
          <p style={{ color: 'var(--bs-ink-soft)' }}>
            Because every set is made in small batches, availability stays limited to what is freshly finished on our workbench and ready to ship.
          </p>
          <Link to="/products" className="btn btn-primary" style={{ marginTop: '0.75rem' }}>
            Explore Current Designs
          </Link>
        </div>
      </div>

      <div className="pillars">
        <div className="pillar-card">
          <h3 className="serif" style={{ fontSize: '1.45rem', marginBottom: '0.4rem' }}>01 &middot; Thread Wrapping</h3>
          <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--bs-ink-soft)' }}>
            Silk strands are pulled taut with uniform tension so the finish glows smoothly under daylight and warm festive lamps.
          </p>
        </div>
        <div className="pillar-card">
          <h3 className="serif" style={{ fontSize: '1.45rem', marginBottom: '0.4rem' }}>02 &middot; Zari &amp; Beadwork</h3>
          <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--bs-ink-soft)' }}>
            Accents are placed individually to keep edges comfortable against the wrist without snagging sarees or festive weaves.
          </p>
        </div>
        <div className="pillar-card">
          <h3 className="serif" style={{ fontSize: '1.45rem', marginBottom: '0.4rem' }}>03 &middot; Safe Dispatch</h3>
          <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--bs-ink-soft)' }}>
            Each pair is inspected by hand and tucked into cushioned packaging so your bangles arrive smooth, bright, and ready to wear.
          </p>
        </div>
      </div>
    </div>
  );
}
