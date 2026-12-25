import { Link } from 'react-router-dom';
import { formatINR } from '../api/client';

const CATEGORY_LABELS = {
  THREAD_ART: 'Thread Art',
  PREMIUM: 'Heirloom Finish',
  REGULAR: 'Everyday Silk',
};

export default function ProductCard({ product, onAdd }) {
  const firstImage = product.imageUrls?.[0] || null;
  const badgeClass =
    product.category === 'PREMIUM'
      ? 'badge-zari'
      : product.category === 'THREAD_ART'
      ? 'badge-sindoor'
      : 'badge-emerald';

  return (
    <article className="card product-card" data-reveal="card">
      <Link to={`/products/${encodeURIComponent(product.id)}`} className="product-media">
        {firstImage ? (
          <img src={firstImage} alt={product.name} loading="lazy" />
        ) : (
          <svg width="88" height="88" viewBox="0 0 96 96" aria-hidden="true">
            <circle cx="48" cy="48" r="32" fill="none" stroke="#B8893A" strokeWidth="6.5" />
            <circle cx="48" cy="48" r="22" fill="none" stroke="#8E2F3E" strokeWidth="2.8" strokeDasharray="4 3" />
          </svg>
        )}
        <span className={`badge ${badgeClass} product-badge-pos`}>
          {CATEGORY_LABELS[product.category] || 'Thread Art'}
        </span>
      </Link>
      <div className="product-body">
        <Link to={`/products/${encodeURIComponent(product.id)}`} className="product-name">
          {product.name}
        </Link>
        <p className="product-desc">
          {product.description
            ? product.description.length > 88
              ? `${product.description.slice(0, 88)}...`
              : product.description
            : 'Handcrafted silk thread bangle wrapped with care.'}
        </p>
        <div className="product-meta">
          <span className="price">{formatINR(product.price)}</span>
          <span className={product.available ? 'stock-ok' : 'stock-out'}>
            {product.available ? `${product.stockQuantity} available` : 'Sold out'}
          </span>
        </div>
        <div style={{ display: 'flex', gap: '0.55rem' }}>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            style={{ flex: 1 }}
            disabled={!product.available}
            onClick={() => onAdd?.(product.id)}
          >
            Add to Bag
          </button>
          <Link to={`/products/${encodeURIComponent(product.id)}`} className="btn btn-outline btn-sm">
            View
          </Link>
        </div>
      </div>
    </article>
  );
}
