import { useEffect, useState } from 'react';
import AdminLayout from './AdminLayout';
import { adminApi } from '../../api/endpoints';
import { extractApiError, formatINR } from '../../api/client';
import { formatPaymentStatus } from '../../utils/labels';

export default function AdminPaymentsPage() {
  const [payments, setPayments] = useState([]);
  const [err, setErr] = useState('');

  useEffect(() => {
    adminApi
      .listPayments({ page: 0, size: 50 })
      .then((res) => setPayments(res.data?.content || []))
      .catch((e) => setErr(extractApiError(e)));
  }, []);

  return (
    <AdminLayout>
      <h1 className="section-title" style={{ marginBottom: '1.2rem' }}>Payments</h1>
      {err && <div className="alert alert-error">{err}</div>}
      <div className="card table-wrap">
        <table>
          <thead>
            <tr>
              <th>Order #</th>
              <th>Amount</th>
              <th>Status</th>
              <th>Paid On</th>
            </tr>
          </thead>
          <tbody>
            {payments.length === 0 ? (
              <tr><td colSpan={4} style={{ textAlign: 'center', color: 'var(--bs-ink-soft)' }}>No payments yet.</td></tr>
            ) : payments.map((p) => (
              <tr key={p.id}>
                <td><strong>{p.orderNumber}</strong></td>
                <td>{formatINR(p.amount)}</td>
                <td><span className="badge badge-zari">{formatPaymentStatus(p.status)}</span></td>
                <td>{p.paidAt ? new Date(p.paidAt).toLocaleString() : 'Pending'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </AdminLayout>
  );
}
