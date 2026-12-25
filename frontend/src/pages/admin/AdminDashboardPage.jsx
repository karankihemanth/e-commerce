import { useEffect, useState } from 'react';
import AdminLayout from './AdminLayout';
import { adminApi } from '../../api/endpoints';
import { extractApiError, formatINR } from '../../api/client';
import { formatOrderStatus, formatPaymentStatus } from '../../utils/labels';

export default function AdminDashboardPage() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    adminApi
      .dashboard()
      .then((res) => setData(res.data))
      .catch((err) => setError(extractApiError(err)));
  }, []);

  return (
    <AdminLayout>
      <h1 className="section-title" style={{ marginBottom: '1.5rem' }}>Store Overview</h1>
      {error && <div className="alert alert-error">{error}</div>}
      {!data ? (
        <div className="card empty-state">Loading overview...</div>
      ) : (
        <>
          <div className="kpi-grid">
            <div className="card kpi-card">
              <div className="kpi-label">Live Products</div>
              <div className="kpi-value">{data.totalActiveProducts}</div>
            </div>
            <div className="card kpi-card">
              <div className="kpi-label">Low Stock</div>
              <div className="kpi-value">{data.lowStockProducts}</div>
            </div>
            <div className="card kpi-card">
              <div className="kpi-label">Customers</div>
              <div className="kpi-value">{data.totalActiveCustomers}</div>
            </div>
            <div className="card kpi-card">
              <div className="kpi-label">Total Orders</div>
              <div className="kpi-value">{data.totalOrders}</div>
            </div>
            <div className="card kpi-card">
              <div className="kpi-label">Open Orders</div>
              <div className="kpi-value">{data.pendingOrders}</div>
            </div>
            <div className="card kpi-card">
              <div className="kpi-label">Confirmed Revenue</div>
              <div className="kpi-value" style={{ fontSize: '1.55rem' }}>{formatINR(data.confirmedRevenue)}</div>
            </div>
          </div>

          <div className="card table-wrap" style={{ padding: '1rem' }}>
            <h3 className="serif" style={{ fontSize: '1.5rem', marginBottom: '0.75rem' }}>Recent Orders</h3>
            {(data.recentOrders || []).length === 0 ? (
              <p style={{ color: 'var(--bs-ink-soft)', margin: 0 }}>No orders yet.</p>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Order #</th>
                    <th>Customer</th>
                    <th>Status</th>
                    <th>Payment</th>
                    <th>Total</th>
                  </tr>
                </thead>
                <tbody>
                  {data.recentOrders.map((o) => (
                    <tr key={o.id}>
                      <td>{o.orderNumber}</td>
                      <td>{o.deliveryName}</td>
                      <td><span className="badge badge-neutral">{formatOrderStatus(o.status)}</span></td>
                      <td>{o.paymentStatus ? formatPaymentStatus(o.paymentStatus) : '-'}</td>
                      <td>{formatINR(o.totalAmount)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </>
      )}
    </AdminLayout>
  );
}
