import { NavLink } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export default function AdminLayout({ children }) {
  const { user } = useAuth();
  return (
    <div className="admin-shell">
      <aside className="admin-sidebar">
        <div style={{ padding: '0.5rem 0.9rem 1rem', borderBottom: '1px solid rgba(251,247,241,0.12)', marginBottom: '0.6rem' }}>
          <div style={{ fontSize: '0.7rem', letterSpacing: '0.16em', textTransform: 'uppercase', color: '#e2bd7c' }}>
            Store Manager
          </div>
          <div style={{ fontWeight: 600 }}>{user?.name}</div>
        </div>
        <NavLink to="/admin" end>Overview</NavLink>
        <NavLink to="/admin/products/add">Add Product</NavLink>
        <NavLink to="/admin/products" end>Modify &amp; Delete Product</NavLink>
        <NavLink to="/admin/orders">Orders</NavLink>
        <NavLink to="/admin/customers">Customers</NavLink>
        <NavLink to="/admin/payments">Payments</NavLink>
      </aside>
      <div className="admin-main">{children}</div>
    </div>
  );
}
