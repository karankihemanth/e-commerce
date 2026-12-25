import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { customerApi, paymentApi } from '../api/endpoints';
import { extractApiError, formatINR } from '../api/client';
import { useCart } from '../context/CartContext';
import { generateIdempotencyKey, sanitizeText } from '../utils/validation';
import { formatOrderStatus, formatPaymentStatus } from '../utils/labels';

export default function CheckoutPage() {
  const { cart, refreshCart } = useCart();
  const [address, setAddress] = useState({
    deliveryName: '',
    deliveryPhone: '',
    deliveryAddressLine: '',
    deliveryAddressLine2: '',
    deliveryCity: '',
    deliveryState: '',
    deliveryPostalCode: '',
    deliveryCountryCode: 'IN',
  });
  const [createdOrder, setCreatedOrder] = useState(null);
  const [paymentInfo, setPaymentInfo] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const idempotencyKeyRef = useRef({ orderId: null, key: null });

  useEffect(() => {
    customerApi
      .getProfile()
      .then((res) => {
        const d = res.data;
        setAddress({
          deliveryName: d.name || '',
          deliveryPhone: d.phone || '',
          deliveryAddressLine: d.addressLine || '',
          deliveryAddressLine2: d.addressLine2 || '',
          deliveryCity: d.city || '',
          deliveryState: d.state || '',
          deliveryPostalCode: d.postalCode || '',
          deliveryCountryCode: d.countryCode || 'IN',
        });
      })
      .catch(() => {});
  }, []);

  const update = (k) => (e) => setAddress((prev) => ({ ...prev, [k]: e.target.value }));

  const handleCreateOrder = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const payload = {
        deliveryName: sanitizeText(address.deliveryName),
        deliveryPhone: sanitizeText(address.deliveryPhone),
        deliveryAddressLine: sanitizeText(address.deliveryAddressLine),
        deliveryAddressLine2: sanitizeText(address.deliveryAddressLine2) || undefined,
        deliveryCity: sanitizeText(address.deliveryCity),
        deliveryState: sanitizeText(address.deliveryState),
        deliveryPostalCode: sanitizeText(address.deliveryPostalCode),
        deliveryCountryCode: sanitizeText(address.deliveryCountryCode).toUpperCase() || 'IN',
      };
      const res = await customerApi.createOrder(payload);
      setCreatedOrder(res.data);
      setNotice(`Order ${res.data.orderNumber} created. Proceed to initiate payment.`);
    } catch (err) {
      setError(extractApiError(err));
    } finally {
      setBusy(false);
    }
  };

  const handleInitiatePayment = async () => {
    if (!createdOrder) return;
    setError('');
    setNotice('');
    setBusy(true);
    try {
      if (idempotencyKeyRef.current.orderId !== createdOrder.id || !idempotencyKeyRef.current.key) {
        idempotencyKeyRef.current = {
          orderId: createdOrder.id,
          key: generateIdempotencyKey(createdOrder.id),
        };
      }
      const res = await paymentApi.initiate(createdOrder.id, idempotencyKeyRef.current.key);
      setPaymentInfo(res.data);
      setNotice('Your order is ready for payment. Complete payment below to confirm your order.');
    } catch (err) {
      setError(extractApiError(err));
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyPayment = async () => {
    if (!paymentInfo) return;
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const res = await paymentApi.verify(paymentInfo.id);
      setPaymentInfo(res.data);
      await refreshCart();
      setNotice(`Payment status: ${formatPaymentStatus(res.data.status)}`);
    } catch (err) {
      setError(extractApiError(err));
    } finally {
      setBusy(false);
    }
  };

  if (!createdOrder && (cart.items || []).length === 0) {
    return (
      <div className="container section">
        <div className="card empty-state">
          <h3 className="serif" style={{ fontSize: '1.7rem', marginBottom: '0.4rem' }}>Your bag is empty</h3>
          <Link to="/products" className="btn btn-primary">Explore Collection</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="container section">
      <span className="eyebrow">Secure Checkout</span>
      <h1 className="section-title" style={{ marginBottom: '1.5rem' }}>Review &amp; Pay</h1>
      {error && <div className="alert alert-error">{error}</div>}
      {notice && <div className="alert alert-info">{notice}</div>}

      <div className="split-grid" style={{ gridTemplateColumns: '1.45fr 0.95fr', alignItems: 'start' }}>
        <div className="card" style={{ padding: '1.9rem' }}>
          {!createdOrder ? (
            <form className="form-grid" onSubmit={handleCreateOrder}>
              <h3 className="serif" style={{ fontSize: '1.6rem', marginBottom: '0.4rem' }}>Delivery Address Snapshot</h3>
              <div className="form-row-2">
                <div className="field">
                  <label>Recipient Name</label>
                  <input required value={address.deliveryName} onChange={update('deliveryName')} />
                </div>
                <div className="field">
                  <label>Mobile Number</label>
                  <input required value={address.deliveryPhone} onChange={update('deliveryPhone')} />
                </div>
              </div>
              <div className="field">
                <label>Address Line</label>
                <input required value={address.deliveryAddressLine} onChange={update('deliveryAddressLine')} />
              </div>
              <div className="field">
                <label>Address Line 2 (Optional)</label>
                <input value={address.deliveryAddressLine2} onChange={update('deliveryAddressLine2')} />
              </div>
              <div className="form-row-2">
                <div className="field">
                  <label>City</label>
                  <input required value={address.deliveryCity} onChange={update('deliveryCity')} />
                </div>
                <div className="field">
                  <label>State</label>
                  <input required value={address.deliveryState} onChange={update('deliveryState')} />
                </div>
              </div>
              <div className="form-row-2">
                <div className="field">
                  <label>Postal Code</label>
                  <input required value={address.deliveryPostalCode} onChange={update('deliveryPostalCode')} />
                </div>
                <div className="field">
                  <label>Country Code</label>
                  <input maxLength={2} required value={address.deliveryCountryCode} onChange={update('deliveryCountryCode')} />
                </div>
              </div>
              <button type="submit" className="btn btn-primary" disabled={busy}>
                {busy ? 'Creating Order...' : 'Create Order'}
              </button>
            </form>
          ) : (
            <div style={{ display: 'grid', gap: '1rem' }}>
              <h3 className="serif" style={{ fontSize: '1.7rem', margin: 0 }}>Order {createdOrder.orderNumber}</h3>
              <p style={{ margin: 0, color: 'var(--bs-ink-soft)', fontSize: '0.9rem' }}>
                Status: <strong>{formatOrderStatus(createdOrder.status)}</strong> &middot; Total: <strong>{formatINR(createdOrder.totalAmount)}</strong>
              </p>

              {!paymentInfo ? (
                <button type="button" className="btn btn-zari" disabled={busy} onClick={handleInitiatePayment}>
                  {busy ? 'Preparing Payment...' : 'Continue to Payment'}
                </button>
              ) : (
                <div className="alert alert-info" style={{ marginBottom: 0 }}>
                  <div><strong>Payment Status:</strong> {formatPaymentStatus(paymentInfo.status)}</div>
                  <div style={{ display: 'flex', gap: '0.65rem', marginTop: '0.9rem', flexWrap: 'wrap' }}>
                    <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={handleVerifyPayment}>
                      Check Payment Status
                    </button>
                    <Link to="/orders" className="btn btn-outline btn-sm">View My Orders</Link>
                  </div>
                </div>
              )}
              <p style={{ fontSize: '0.8rem', color: 'var(--bs-ink-soft)', margin: 0 }}>
                Your order is confirmed as soon as your payment is completed.
              </p>
            </div>
          )}
        </div>

        <div className="card" style={{ padding: '1.6rem' }}>
          <h3 className="serif" style={{ fontSize: '1.55rem', marginBottom: '0.9rem' }}>Amount Summary</h3>
          <div style={{ display: 'grid', gap: '0.55rem', fontSize: '0.92rem' }}>
            {(createdOrder ? createdOrder.items : cart.items).map((item) => (
              <div key={item.id} style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span>{item.productName} &times; {item.quantity}</span>
                <span>{formatINR(item.lineTotal)}</span>
              </div>
            ))}
            <hr style={{ border: 'none', borderTop: '1px solid var(--bs-border)', margin: '0.45rem 0' }} />
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Subtotal</span>
              <span>{formatINR(createdOrder ? createdOrder.subtotal : cart.subtotal)}</span>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Delivery</span>
              <span>{formatINR(createdOrder ? createdOrder.deliveryFee : cart.deliveryFee)}</span>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 700, fontSize: '1.12rem', marginTop: '0.35rem' }}>
              <span>Total</span>
              <span>{formatINR(createdOrder ? createdOrder.totalAmount : cart.totalAmount)}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
