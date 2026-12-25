import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { productApi } from '../api/endpoints';
import { extractApiError, formatINR } from '../api/client';
import { useCart } from '../context/CartContext';
import { formatCategory } from '../utils/labels';

export default function ProductDetailPage() {
  const { id } = useParams();
  const { addItem } = useCart();
  const [product, setProduct] = useState(null);
  const [selectedUrl, setSelectedUrl] = useState(null);
  const [quantity, setQuantity] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [addedMsg, setAddedMsg] = useState('');

  useEffect(() => {
    let active = true;
    setLoading(true);
    productApi
      .get(id)
      .then((res) => {
        if (!active) return;
        setProduct(res.data);
        setSelectedUrl(res.data?.imageUrls?.[0] || null);
      })
      .catch((err) => {
        if (active) setError(extractApiError(err, 'Bangle design not found.'));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [id]);

  const handleAdd = async () => {
    setError('');
    setAddedMsg('');
    try {
      await addItem(product.id, quantity);
      setAddedMsg(`Added ${quantity} unit(s) to your shopping bag.`);
    } catch (err) {
      setError(extractApiError(err));
    }
  };

  if (loading) return <div className="container section"><div className="card empty-state">Loading design details...</div></div>;
  if (!product) {
    return (
      <div className="container section">
        <div className="alert alert-error">{error || 'Product not found.'}</div>
        <Link to="/products" className="btn btn-outline">Back to Collection</Link>
      </div>
    );
  }

  return (
    <div className="container section">
      <div style={{ marginBottom: '1.5rem' }}>
        <Link to="/products" style={{ color: 'var(--bs-zari-dark)', fontSize: '0.88rem', fontWeight: 600 }}>
          &larr; Back to Collection
        </Link>
      </div>

      <div className="split-grid" style={{ alignItems: 'start' }}>
        <div>
          <div className="card" style={{ background: 'var(--bs-sand)' }}>
            {selectedUrl ? (
              <img src={selectedUrl} alt={product.name} style={{ width: '100%', aspectRatio: '4 / 3', objectFit: 'cover' }} />
            ) : (
              <div style={{ aspectRatio: '4 / 3', display: 'grid', placeItems: 'center' }}>
                <svg width="140" height="140" viewBox="0 0 140 140" aria-hidden="true">
                  <circle cx="70" cy="70" r="48" fill="none" stroke="#B8893A" strokeWidth="10" />
                  <circle cx="70" cy="70" r="33" fill="none" stroke="#8E2F3E" strokeWidth="4" strokeDasharray="5 4" />
                </svg>
              </div>
            )}
          </div>
          {(product.imageUrls || []).length > 1 && (
            <div style={{ display: 'flex', gap: '0.65rem', marginTop: '0.85rem', flexWrap: 'wrap' }}>
              {product.imageUrls.map((url) => (
                <button
                  key={url}
                  type="button"
                  onClick={() => setSelectedUrl(url)}
                  style={{
                    padding: 0,
                    width: '74px',
                    height: '74px',
                    borderRadius: '10px',
                    overflow: 'hidden',
                    cursor: 'pointer',
                    border: selectedUrl === url ? '2px solid var(--bs-zari)' : '1px solid var(--bs-border-strong)',
                  }}
                >
                  <img src={url} alt={product.name} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                </button>
              ))}
            </div>
          )}
        </div>

        <div>
          <span className="badge badge-sindoor" style={{ marginBottom: '0.85rem' }}>{formatCategory(product.category)}</span>
          <h1 className="section-title" style={{ marginBottom: '0.5rem' }}>{product.name}</h1>
          <div style={{ fontSize: '1.65rem', fontWeight: 700, marginBottom: '1rem' }}>
            {formatINR(product.price)}
          </div>
          <p style={{ color: 'var(--bs-ink-soft)', whiteSpace: 'pre-line', marginBottom: '1.4rem' }}>
            {product.description || 'Handmade thread art bangle finished carefully in our workshop.'}
          </p>
          <p className={product.available ? 'stock-ok' : 'stock-out'} style={{ marginBottom: '1.4rem' }}>
            {product.available ? `${product.stockQuantity} pieces available to reserve` : 'Currently out of stock'}
          </p>

          {error && <div className="alert alert-error">{error}</div>}
          {addedMsg && <div className="alert alert-success">{addedMsg}</div>}

          <div style={{ display: 'flex', gap: '0.85rem', alignItems: 'center', marginBottom: '1.5rem' }}>
            <input
              type="number"
              className="input"
              min={1}
              max={Math.min(20, Math.max(1, product.stockQuantity))}
              value={quantity}
              onChange={(e) => setQuantity(Math.max(1, Math.min(20, Number(e.target.value) || 1)))}
              style={{ width: '88px' }}
              aria-label="Quantity"
            />
            <button type="button" className="btn btn-primary" disabled={!product.available} onClick={handleAdd}>
              Add to Shopping Bag
            </button>
          </div>

          <div className="card" style={{ padding: '1.1rem', fontSize: '0.86rem', color: 'var(--bs-ink-soft)' }}>
            Handmade in small batches &middot; Delivered carefully packed in a keepsake box.
          </div>
        </div>
      </div>
    </div>
  );
}
