import { Link } from 'react-router-dom';
import { formatINR } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { formatCategory } from '../utils/labels';

export default function CartPage() {
  const { cart, updateQuantity, removeItem } = useCart();
  const { isCustomer } = useAuth();

  return (
    <div className="container section">
      <span className="eyebrow">Your Bag</span>
      <h1 className="section-title" style={{ marginBottom: '2rem' }}>Shopping Bag</h1>

      {(cart.items || []).length === 0 ? (
        <div className="card empty-state">
          <h3 className="serif" style={{ fontSize: '1.7rem', marginBottom: '0.5rem' }}>Your bag is empty</h3>
          <p style={{ marginBottom: '1.4rem' }}>Browse our handmade thread art bangles to begin your order.</p>
          <Link to="/products" className="btn btn-primary">Explore Collection</Link>
        </div>
      ) : (
        <div className="split-grid" style={{ gridTemplateColumns: '1.6fr 0.9fr', alignItems: 'start' }}>
          <div className="card table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Design</th>
                  <th>Unit Price</th>
                  <th>Quantity</th>
                  <th>Total</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {cart.items.map((item) => (
                  <tr key={item.id}>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '0.8rem' }}>
                        <div style={{ width: '54px', height: '54px', borderRadius: '8px', overflow: 'hidden', background: 'var(--bs-sand)', flexShrink: 0 }}>
                          {item.primaryImageUrl && (
                            <img src={item.primaryImageUrl} alt={item.productName} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                          )}
                        </div>
                        <div>
                          <Link to={`/products/${encodeURIComponent(item.productId)}`} style={{ fontWeight: 600 }}>
                            {item.productName}
                          </Link>
                          <div style={{ fontSize: '0.78rem', color: 'var(--bs-ink-soft)' }}>{formatCategory(item.category)}</div>
                        </div>
                      </div>
                    </td>
                    <td>{formatINR(item.unitPrice)}</td>
                    <td>
                      <div style={{ display: 'inline-flex', alignItems: 'center', gap: '0.45rem' }}>
                        <button
                          type="button"
                          className="btn btn-outline btn-sm"
                          disabled={item.quantity <= 1}
                          onClick={() => updateQuantity(item.id, item.quantity - 1)}
                        >
                          &minus;
                        </button>
                        <span>{item.quantity}</span>
                        <button
                          type="button"
                          className="btn btn-outline btn-sm"
                          disabled={item.quantity >= Math.min(20, item.availableStock)}
                          onClick={() => updateQuantity(item.id, item.quantity + 1)}
                        >
                          +
                        </button>
                      </div>
                    </td>
                    <td style={{ fontWeight: 700 }}>{formatINR(item.lineTotal)}</td>
                    <td>
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => removeItem(item.id)}>
                        Remove
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="card" style={{ padding: '1.6rem' }}>
            <h3 className="serif" style={{ fontSize: '1.65rem', marginBottom: '1rem' }}>Order Summary</h3>
            <div style={{ display: 'grid', gap: '0.6rem', fontSize: '0.92rem', marginBottom: '1.2rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span>Subtotal</span>
                <span>{formatINR(cart.subtotal)}</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span>Delivery</span>
                <span>{Number(cart.deliveryFee) === 0 ? 'Complimentary' : formatINR(cart.deliveryFee)}</span>
              </div>
              <hr style={{ border: 'none', borderTop: '1px solid var(--bs-border)', margin: '0.35rem 0' }} />
              <div style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 700, fontSize: '1.12rem' }}>
                <span>Total</span>
                <span>{formatINR(cart.totalAmount)}</span>
              </div>
            </div>
            <Link to={isCustomer ? '/checkout' : '/login'} state={{ from: '/checkout' }} className="btn btn-primary" style={{ width: '100%' }}>
              {isCustomer ? 'Proceed to Checkout' : 'Sign In to Checkout'}
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}
