import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { extractApiError } from '../api/client';
import { sanitizeEmail, sanitizeText } from '../utils/validation';

export default function RegisterPage() {
  const navigate = useNavigate();
  const [step, setStep] = useState('details');
  const [form, setForm] = useState({
    name: '',
    email: '',
    phone: '',
    password: '',
    addressLine: '',
    addressLine2: '',
    city: '',
    state: '',
    postalCode: '',
    countryCode: 'IN',
  });
  const [otp, setOtp] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);

  const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));

  const handleRequestOtp = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const payload = {
        ...form,
        name: sanitizeText(form.name),
        email: sanitizeEmail(form.email),
        phone: sanitizeText(form.phone),
        addressLine: sanitizeText(form.addressLine),
        addressLine2: sanitizeText(form.addressLine2) || undefined,
        city: sanitizeText(form.city),
        state: sanitizeText(form.state),
        postalCode: sanitizeText(form.postalCode),
        countryCode: sanitizeText(form.countryCode).toUpperCase() || 'IN',
      };
      const res = await authApi.requestRegisterOtp(payload);
      setNotice(res.message);
      setStep('otp');
    } catch (err) {
      setError(extractApiError(err));
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await authApi.verifyRegisterOtp({ email: sanitizeEmail(form.email), otp: sanitizeText(otp) });
      navigate('/login', { replace: true, state: { notice: 'Account verified and created. Please sign in.' } });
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
      const res = await authApi.resendOtp({ email: sanitizeEmail(form.email), purpose: 'CUSTOMER_REGISTRATION' });
      setNotice(res.message);
    } catch (err) {
      setError(extractApiError(err));
    }
  };

  return (
    <div className="container auth-wrap">
      <div className="card auth-card">
        <span className="eyebrow">Join Bangle Store</span>
        <h1 className="section-title" style={{ marginBottom: '0.4rem' }}>Create Account</h1>
        <p style={{ color: 'var(--bs-ink-soft)', fontSize: '0.9rem', marginBottom: '1.5rem' }}>
          Your account is created only after email OTP verification.
        </p>

        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-success">{notice}</div>}

        {step === 'details' ? (
          <form className="form-grid" onSubmit={handleRequestOtp}>
            <div className="form-row-2">
              <div className="field">
                <label htmlFor="reg-name">Full Name</label>
                <input id="reg-name" required value={form.name} onChange={update('name')} />
              </div>
              <div className="field">
                <label htmlFor="reg-phone">Mobile Number</label>
                <input id="reg-phone" type="tel" required placeholder="+919876543210" value={form.phone} onChange={update('phone')} />
              </div>
            </div>
            <div className="field">
              <label htmlFor="reg-email">Email Address</label>
              <input id="reg-email" type="email" required value={form.email} onChange={update('email')} />
            </div>
            <div className="field">
              <label htmlFor="reg-password">Password</label>
              <input
                id="reg-password"
                type="password"
                required
                placeholder="Min 10 chars, upper, lower, digit, symbol"
                value={form.password}
                onChange={update('password')}
              />
            </div>
            <div className="field">
              <label htmlFor="reg-addr1">Address Line</label>
              <input id="reg-addr1" required value={form.addressLine} onChange={update('addressLine')} />
            </div>
            <div className="field">
              <label htmlFor="reg-addr2">Address Line 2 (Optional)</label>
              <input id="reg-addr2" value={form.addressLine2} onChange={update('addressLine2')} />
            </div>
            <div className="form-row-2">
              <div className="field">
                <label htmlFor="reg-city">City</label>
                <input id="reg-city" required value={form.city} onChange={update('city')} />
              </div>
              <div className="field">
                <label htmlFor="reg-state">State</label>
                <input id="reg-state" required value={form.state} onChange={update('state')} />
              </div>
            </div>
            <div className="form-row-2">
              <div className="field">
                <label htmlFor="reg-postal">Postal Code</label>
                <input id="reg-postal" required value={form.postalCode} onChange={update('postalCode')} />
              </div>
              <div className="field">
                <label htmlFor="reg-country">Country Code</label>
                <input id="reg-country" maxLength={2} required value={form.countryCode} onChange={update('countryCode')} />
              </div>
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Sending Code...' : 'Send Email Verification OTP'}
            </button>
          </form>
        ) : (
          <form className="form-grid" onSubmit={handleVerifyOtp}>
            <div className="field">
              <label htmlFor="reg-otp">6-Digit Email OTP</label>
              <input
                id="reg-otp"
                inputMode="numeric"
                maxLength={6}
                required
                placeholder="Enter 6-digit code"
                value={otp}
                onChange={(e) => setOtp(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Verifying...' : 'Verify OTP & Create Account'}
            </button>
            <button type="button" className="btn btn-outline btn-sm" onClick={handleResend}>
              Resend OTP (60s cooldown)
            </button>
          </form>
        )}

        <div style={{ textAlign: 'center', marginTop: '1.35rem', fontSize: '0.86rem' }}>
          Already registered? <Link to="/login" style={{ color: 'var(--bs-zari-dark)', fontWeight: 600 }}>Sign In</Link>
        </div>
      </div>
    </div>
  );
}
