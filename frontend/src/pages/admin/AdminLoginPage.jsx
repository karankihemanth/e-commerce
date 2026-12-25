import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { authApi } from '../../api/endpoints';
import { extractApiError } from '../../api/client';
import { useAuth } from '../../context/AuthContext';
import { sanitizeEmail, sanitizeText } from '../../utils/validation';

export default function AdminLoginPage() {
  const { verifyAdminOtp } = useAuth();
  const navigate = useNavigate();
  const [step, setStep] = useState('credentials');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [otp, setOtp] = useState('');
  const [maskedEmail, setMaskedEmail] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const handleStep1 = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const res = await authApi.adminLogin({ email: sanitizeEmail(email), password });
      setMaskedEmail(res.data.email);
      setStep('otp');
    } catch (err) {
      setError(extractApiError(err, 'Invalid administrator credentials.'));
    } finally {
      setBusy(false);
    }
  };

  const handleStep2 = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await verifyAdminOtp({ email: sanitizeEmail(email), otp: sanitizeText(otp) });
      navigate('/admin', { replace: true });
    } catch (err) {
      setError(extractApiError(err, 'Invalid verification code.'));
    } finally {
      setBusy(false);
    }
  };

  const handleResend = async () => {
    setError('');
    try {
      await authApi.resendOtp({ email: sanitizeEmail(email), purpose: 'ADMIN_LOGIN' });
    } catch (err) {
      setError(extractApiError(err));
    }
  };

  return (
    <div className="container auth-wrap">
      <div className="card auth-card">
        <span className="eyebrow">Store Management</span>
        <h1 className="section-title" style={{ marginBottom: '0.4rem' }}>Admin Sign In</h1>
        <p style={{ color: 'var(--bs-ink-soft)', fontSize: '0.88rem', marginBottom: '1.5rem' }}>
          Enter your email and password to receive a verification code.
        </p>

        {error && <div className="alert alert-error">{error}</div>}

        {step === 'credentials' ? (
          <form className="form-grid" onSubmit={handleStep1}>
            <div className="field">
              <label htmlFor="adm-email">Administrator Email</label>
              <input id="adm-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="adm-password">Password</label>
              <input id="adm-password" type="password" required value={password} onChange={(e) => setPassword(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Checking...' : 'Continue'}
            </button>
          </form>
        ) : (
          <form className="form-grid" onSubmit={handleStep2}>
            <div className="alert alert-info">
              Enter the 6-digit code sent to <strong>{maskedEmail}</strong>.
            </div>
            <div className="field">
              <label htmlFor="adm-otp">Email OTP</label>
              <input id="adm-otp" inputMode="numeric" maxLength={6} required value={otp} onChange={(e) => setOtp(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Signing In...' : 'Sign In'}
            </button>
            <button type="button" className="btn btn-outline btn-sm" onClick={handleResend}>
              Resend Code
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
