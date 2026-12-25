import { useEffect, useState } from 'react';
import { customerApi } from '../api/endpoints';
import { extractApiError } from '../api/client';
import { sanitizeText } from '../utils/validation';

export default function ProfilePage() {
  const [form, setForm] = useState(null);
  const [msg, setMsg] = useState('');
  const [err, setErr] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    customerApi
      .getProfile()
      .then((res) => {
        const d = res.data;
        setForm({
          email: d.email,
          name: d.name,
          phone: d.phone,
          phoneVerified: d.phoneVerified,
          addressLine: d.addressLine,
          addressLine2: d.addressLine2 || '',
          city: d.city,
          state: d.state,
          postalCode: d.postalCode,
          countryCode: d.countryCode || 'IN',
        });
      })
      .catch((e) => setErr(extractApiError(e)));
  }, []);

  const update = (k) => (e) => setForm((prev) => ({ ...prev, [k]: e.target.value }));

  const handleSave = async (e) => {
    e.preventDefault();
    setErr('');
    setMsg('');
    setSaving(true);
    try {
      await customerApi.updateProfile({
        name: sanitizeText(form.name),
        phone: sanitizeText(form.phone),
        addressLine: sanitizeText(form.addressLine),
        addressLine2: sanitizeText(form.addressLine2) || undefined,
        city: sanitizeText(form.city),
        state: sanitizeText(form.state),
        postalCode: sanitizeText(form.postalCode),
        countryCode: sanitizeText(form.countryCode).toUpperCase(),
      });
      setMsg('Profile and delivery address updated.');
    } catch (ex) {
      setErr(extractApiError(ex));
    } finally {
      setSaving(false);
    }
  };

  if (!form) return <div className="container section"><div className="card empty-state">{err || 'Loading profile...'}</div></div>;

  return (
    <div className="container section" style={{ maxWidth: '720px' }}>
      <span className="eyebrow">My Account</span>
      <h1 className="section-title" style={{ marginBottom: '1.5rem' }}>Profile &amp; Delivery Address</h1>
      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-error">{err}</div>}

      <div className="card" style={{ padding: '2rem' }}>
        <form className="form-grid" onSubmit={handleSave}>
          <div className="field">
            <label>Email</label>
            <input value={form.email} disabled />
          </div>
          <div className="form-row-2">
            <div className="field">
              <label>Full Name</label>
              <input required value={form.name} onChange={update('name')} />
            </div>
            <div className="field">
              <label>Mobile Number</label>
              <input required value={form.phone} onChange={update('phone')} />
            </div>
          </div>
          <div className="field">
            <label>Address Line</label>
            <input required value={form.addressLine} onChange={update('addressLine')} />
          </div>
          <div className="field">
            <label>Address Line 2</label>
            <input value={form.addressLine2} onChange={update('addressLine2')} />
          </div>
          <div className="form-row-2">
            <div className="field">
              <label>City</label>
              <input required value={form.city} onChange={update('city')} />
            </div>
            <div className="field">
              <label>State</label>
              <input required value={form.state} onChange={update('state')} />
            </div>
          </div>
          <div className="form-row-2">
            <div className="field">
              <label>Postal Code</label>
              <input required value={form.postalCode} onChange={update('postalCode')} />
            </div>
            <div className="field">
              <label>Country Code</label>
              <input maxLength={2} required value={form.countryCode} onChange={update('countryCode')} />
            </div>
          </div>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? 'Saving...' : 'Save Changes'}
          </button>
        </form>
      </div>
    </div>
  );
}
