import { Link, useSearchParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export default function CheckoutResultPage() {
  const [searchParams] = useSearchParams();
  const { isCustomer } = useAuth();
  const rawOrderId = searchParams.get('order_id') || '';
  const safeOrderRef = /^[A-Za-z0-9_-]{1,64}$/.test(rawOrderId) ? rawOrderId : '';

  return (
    <div className="container section">
      <div className="card" style={{ maxWidth: '640px', margin: '0 auto', padding: '2rem', textAlign: 'center' }}>
        <span className="eyebrow">Payment Return</span>
        <h1 className="section-title" style={{ marginBottom: '0.75rem' }}>
          Confirming Your Payment
        </h1>
        {safeOrderRef && (
          <p style={{ color: 'var(--bs-ink-soft)', marginBottom: '0.75rem' }}>
            Order Reference: <strong>{safeOrderRef}</strong>
          </p>
        )}
        <p style={{ color: 'var(--bs-ink-soft)', marginBottom: '1.5rem' }}>
          Thank you for shopping with BANGLE STORE. Please check My Orders for your latest payment and delivery status.
        </p>
        <div style={{ display: 'flex', gap: '0.75rem', justifyContent: 'center', flexWrap: 'wrap' }}>
          {isCustomer ? (
            <Link to="/orders" className="btn btn-primary">Check My Orders</Link>
          ) : (
            <Link to="/login" className="btn btn-primary">Sign In to Check Order Status</Link>
          )}
          <Link to="/products" className="btn btn-outline">Continue Browsing</Link>
        </div>
      </div>
    </div>
  );
}
