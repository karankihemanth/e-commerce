import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { extractApiError } from '../api/client';
import { sanitizeEmail, sanitizeText } from '../utils/validation';

export default function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [step, setStep] = useState('email');
  const [email, setEmail] = useState('');
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const handleRequest = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const res = await authApi.forgotPassword({ email: sanitizeEmail(email) });
      setNotice(res.message);
      setStep('reset');
    } catch (err) {
      setError(extractApiError(err));
    } finally {
      setBusy(false);
    }
  };

  const handleReset = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await authApi.resetPassword({
        email: sanitizeEmail(email),
        otp: sanitizeText(otp),
        newPassword,
      });
      navigate('/login', { replace: true, state: { notice: 'Password updated. Please sign in with your new password.' } });
    } catch (err) {
      setError(extractApiError(err));
    } finally {
      setBusy(false);
    }
  };

  const handleResend = async () => {
    setError('');
    setNotice('');
    try {
      const res = await authApi.resendOtp({ email: sanitizeEmail(email), purpose: 'PASSWORD_RESET' });
      setNotice(res.message);
    } catch (err) {
      setError(extractApiError(err));
    }
  };

  return (
    <div className="container auth-wrap">
      <div className="card auth-card">
        <span className="eyebrow">Account Recovery</span>
        <h1 className="section-title" style={{ marginBottom: '1rem' }}>Reset Password</h1>
        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-success">{notice}</div>}

        {step === 'email' ? (
          <form className="form-grid" onSubmit={handleRequest}>
            <div className="field">
              <label htmlFor="fp-email">Registered Email</label>
              <input id="fp-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Sending...' : 'Send Reset OTP'}
            </button>
          </form>
        ) : (
          <form className="form-grid" onSubmit={handleReset}>
            <div className="field">
              <label htmlFor="fp-otp">6-Digit OTP</label>
              <input id="fp-otp" inputMode="numeric" maxLength={6} required value={otp} onChange={(e) => setOtp(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="fp-password">New Password</label>
              <input
                id="fp-password"
                type="password"
                required
                placeholder="Min 10 chars, upper, lower, digit, symbol"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Updating...' : 'Update Password'}
            </button>
            <button type="button" className="btn btn-outline btn-sm" onClick={handleResend}>
              Resend OTP (60s cooldown)
            </button>
          </form>
        )}
        <div style={{ textAlign: 'center', marginTop: '1.25rem', fontSize: '0.86rem' }}>
          <Link to="/login" style={{ color: 'var(--bs-zari-dark)', fontWeight: 600 }}>Back to Sign In</Link>
        </div>
      </div>
    </div>
  );
}
