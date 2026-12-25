import { useEffect, useState } from 'react';
import AdminLayout from './AdminLayout';
import { adminApi } from '../../api/endpoints';
import { extractApiError } from '../../api/client';

const STATUS_LABELS = {
  ACTIVE: 'Active',
  LOCKED: 'Locked',
  DELETED: 'Removed',
};

export default function AdminCustomersPage() {
  const [customers, setCustomers] = useState([]);
  const [err, setErr] = useState('');

  useEffect(() => {
    adminApi
      .listCustomers({ page: 0, size: 50 })
      .then((res) => setCustomers(res.data?.content || []))
      .catch((e) => setErr(extractApiError(e)));
  }, []);

  return (
    <AdminLayout>
      <h1 className="section-title" style={{ marginBottom: '1.2rem' }}>Customers</h1>
      {err && <div className="alert alert-error">{err}</div>}
      <div className="card table-wrap">
        <table>
          <thead>
            <tr>
              <th>Name</th>
              <th>Email</th>
              <th>Phone</th>
              <th>City</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {customers.length === 0 ? (
              <tr><td colSpan={5} style={{ textAlign: 'center', color: 'var(--bs-ink-soft)' }}>No customers yet.</td></tr>
            ) : customers.map((c) => (
              <tr key={c.id}>
                <td><strong>{c.name}</strong></td>
                <td>{c.email}</td>
                <td>{c.phone}</td>
                <td>{c.city}, {c.state}</td>
                <td><span className="badge badge-emerald">{STATUS_LABELS[c.status] || c.status}</span></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </AdminLayout>
  );
}
