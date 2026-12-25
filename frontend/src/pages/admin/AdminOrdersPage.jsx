import { useEffect, useState } from 'react';
import AdminLayout from './AdminLayout';
import { adminApi } from '../../api/endpoints';
import { extractApiError, formatINR } from '../../api/client';
import { formatOrderStatus, formatPaymentStatus } from '../../utils/labels';

export default function AdminOrdersPage() {
  const [orders, setOrders] = useState([]);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');

  const load = () => {
    adminApi
      .listOrders({ page: 0, size: 50 })
      .then((res) => setOrders(res.data?.content || []))
      .catch((e) => setErr(extractApiError(e)));
  };

  useEffect(() => {
    load();
  }, []);

  const handleTransition = async (order, status) => {
    if (status === 'CANCELLED' && !window.confirm(`Cancel order ${order.orderNumber}?`)) {
      return;
    }
    setErr('');
    setMsg('');
    try {
      await adminApi.updateOrderStatus(order.id, status);
      setMsg(`Order ${order.orderNumber} updated to ${formatOrderStatus(status)}.`);
      load();
    } catch (e) {
      setErr(extractApiError(e));
    }
  };

  const handleRefund = async (order) => {
    if (!window.confirm(`Issue a full refund for order ${order.orderNumber}?`)) {
      return;
    }
    setErr('');
    setMsg('');
    try {
      await adminApi.refundOrder(order.id, 'Store refund');
      setMsg(`Refund completed for order ${order.orderNumber}.`);
      load();
    } catch (e) {
      setErr(extractApiError(e));
    }
  };

  return (
    <AdminLayout>
      <h1 className="section-title" style={{ marginBottom: '1.2rem' }}>Orders</h1>
      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-error">{err}</div>}
      <div className="card table-wrap">
        <table>
          <thead>
            <tr>
              <th>Order #</th>
              <th>Customer</th>
              <th>Total</th>
              <th>Status</th>
              <th>Payment</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {orders.length === 0 ? (
              <tr><td colSpan={6} style={{ textAlign: 'center', color: 'var(--bs-ink-soft)' }}>No orders yet.</td></tr>
            ) : orders.map((o) => (
              <tr key={o.id}>
                <td>{o.orderNumber}</td>
                <td>{o.deliveryName}<div style={{ fontSize: '0.78rem', color: 'var(--bs-ink-soft)' }}>{o.deliveryCity}</div></td>
                <td>{formatINR(o.totalAmount)}</td>
                <td><span className="badge badge-neutral">{formatOrderStatus(o.status)}</span></td>
                <td>{o.paymentStatus ? formatPaymentStatus(o.paymentStatus) : '-'}</td>
                <td>
                  <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                    {o.status === 'PENDING_PAYMENT' && (
                      <button type="button" className="btn btn-danger btn-sm" onClick={() => handleTransition(o, 'CANCELLED')}>Cancel</button>
                    )}
                    {o.status === 'PAID' && (
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => handleTransition(o, 'PROCESSING')}>Prepare</button>
                    )}
                    {(o.status === 'PROCESSING' || o.status === 'PAID') && (
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => handleTransition(o, 'PACKED')}>Pack</button>
                    )}
                    {o.status === 'PACKED' && (
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => handleTransition(o, 'SHIPPED')}>Ship</button>
                    )}
                    {o.status === 'SHIPPED' && (
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => handleTransition(o, 'DELIVERED')}>Deliver</button>
                    )}
                    {['PAID', 'PROCESSING', 'PACKED', 'DELIVERED'].includes(o.status) && (
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => handleTransition(o, 'REFUND_PENDING')}>Flag Refund</button>
                    )}
                    {(o.paymentStatus === 'SUCCESS' || o.paymentStatus === 'REVIEW_REQUIRED') && (
                      <button type="button" className="btn btn-danger btn-sm" onClick={() => handleRefund(o)}>Refund</button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </AdminLayout>
  );
}
