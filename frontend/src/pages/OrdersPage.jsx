import { useEffect, useRef, useState } from 'react';
import { customerApi, paymentApi } from '../api/endpoints';
import { extractApiError, formatINR } from '../api/client';
import { useCart } from '../context/CartContext';
import { generateIdempotencyKey } from '../utils/validation';
import { formatOrderStatus, formatPaymentStatus } from '../utils/labels';

export default function OrdersPage() {
  const { refreshCart } = useCart();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');
  const idemKeysRef = useRef({});

  const load = () => {
    setLoading(true);
    customerApi
      .listOrders()
      .then((res) => setOrders(res.data || []))
      .catch((e) => setErr(extractApiError(e)))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    load();
  }, []);

  const handleCancel = async (orderId) => {
    setErr('');
    setMsg('');
    setBusyId(orderId);
    try {
      await customerApi.cancelOrder(orderId);
      setMsg('Order cancelled.');
      load();
    } catch (e) {
      setErr(extractApiError(e));
    } finally {
      setBusyId(null);
    }
  };

  const handlePayOrRetry = async (orderId) => {
    setErr('');
    setMsg('');
    setBusyId(orderId);
    try {
      if (!idemKeysRef.current[orderId]) {
        idemKeysRef.current[orderId] = generateIdempotencyKey(orderId);
      }
      const res = await paymentApi.initiate(orderId, idemKeysRef.current[orderId]);
      setMsg(`Payment session is ready (${formatPaymentStatus(res.data.status)}). Complete payment to confirm your order.`);
      load();
    } catch (e) {
      setErr(extractApiError(e));
    } finally {
      setBusyId(null);
    }
  };

  const handleVerify = async (order) => {
    if (!order.latestPaymentId) return;
    setErr('');
    setMsg('');
    setBusyId(order.id);
    try {
      const res = await paymentApi.verify(order.latestPaymentId);
      await refreshCart();
      setMsg(`Payment status for ${order.orderNumber}: ${formatPaymentStatus(res.data.status)}`);
      load();
    } catch (e) {
      setErr(extractApiError(e));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="container section">
      <span className="eyebrow">Order History</span>
      <h1 className="section-title" style={{ marginBottom: '1.5rem' }}>My Orders</h1>
      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-error">{err}</div>}

      {loading ? (
        <div className="card empty-state">Loading orders...</div>
      ) : orders.length === 0 ? (
        <div className="card empty-state">You have not placed any orders yet.</div>
      ) : (
        <div style={{ display: 'grid', gap: '1.25rem' }}>
          {orders.map((order) => (
            <div key={order.id} className="card" style={{ padding: '1.4rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.75rem', marginBottom: '0.9rem' }}>
                <div>
                  <strong style={{ fontSize: '1.05rem' }}>{order.orderNumber}</strong>
                  <div style={{ fontSize: '0.82rem', color: 'var(--bs-ink-soft)' }}>
                    {new Date(order.createdAt).toLocaleString()}
                  </div>
                </div>
                <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center', flexWrap: 'wrap' }}>
                  <span className="badge badge-neutral">{formatOrderStatus(order.status)}</span>
                  {order.paymentStatus && <span className="badge badge-zari">{formatPaymentStatus(order.paymentStatus)}</span>}
                  <strong>{formatINR(order.totalAmount)}</strong>
                </div>
              </div>
              <div style={{ fontSize: '0.88rem', color: 'var(--bs-ink-soft)', marginBottom: '0.85rem' }}>
                {order.items.map((item) => (
                  <div key={item.id}>
                    {item.productName} &times; {item.quantity} &mdash; {formatINR(item.lineTotal)}
                  </div>
                ))}
              </div>
              <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
                {(order.status === 'PENDING_PAYMENT' || order.status === 'PAYMENT_FAILED') && (
                  <button
                    type="button"
                    className="btn btn-zari btn-sm"
                    disabled={busyId === order.id}
                    onClick={() => handlePayOrRetry(order.id)}
                  >
                    {order.latestPaymentId ? 'Retry Payment' : 'Pay Now'}
                  </button>
                )}
                {order.latestPaymentId && !['SUCCESS', 'REFUNDED', 'REVIEW_REQUIRED'].includes(order.paymentStatus) && (
                  <button
                    type="button"
                    className="btn btn-primary btn-sm"
                    disabled={busyId === order.id}
                    onClick={() => handleVerify(order)}
                  >
                    Verify Payment Status
                  </button>
                )}
                {(order.status === 'PENDING_PAYMENT' || order.status === 'PAYMENT_FAILED') && (
                  <button
                    type="button"
                    className="btn btn-outline btn-sm"
                    disabled={busyId === order.id}
                    onClick={() => handleCancel(order.id)}
                  >
                    Cancel Order
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
