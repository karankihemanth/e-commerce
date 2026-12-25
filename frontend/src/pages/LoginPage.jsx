import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { extractApiError } from '../api/client';
import { sanitizeEmail } from '../utils/validation';

export default function LoginPage() {
  const { loginCustomer } = useAuth();
  const { refreshCart } = useCart();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await loginCustomer({ email: sanitizeEmail(email), password });
      await refreshCart();
      navigate(location.state?.from || '/', { replace: true });
    } catch (err) {
      setError(extractApiError(err, 'Invalid email or password.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="container auth-wrap">
      <div className="card auth-card">
        <span className="eyebrow">Welcome Back</span>
        <h1 className="section-title" style={{ marginBottom: '0.4rem' }}>Customer Sign In</h1>
        <p style={{ color: 'var(--bs-ink-soft)', fontSize: '0.9rem', marginBottom: '1.6rem' }}>
          Sign in to complete checkout, track orders, and manage your delivery address.
        </p>

        {location.state?.notice && <div className="alert alert-success">{location.state.notice}</div>}
        {error && <div className="alert alert-error">{error}</div>}

        <form className="form-grid" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="cust-email">Email Address</label>
            <input
              id="cust-email"
              type="email"
              autoComplete="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="cust-password">Password</label>
            <input
              id="cust-password"
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Signing In...' : 'Sign In'}
          </button>
        </form>

        <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: '1.35rem', fontSize: '0.86rem' }}>
          <Link to="/forgot-password" style={{ color: 'var(--bs-zari-dark)', fontWeight: 600 }}>Forgot password?</Link>
          <Link to="/register" style={{ color: 'var(--bs-ink)', fontWeight: 600 }}>Create account</Link>
        </div>
      </div>
    </div>
  );
}
