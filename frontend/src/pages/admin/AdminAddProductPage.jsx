import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AdminLayout from './AdminLayout';
import { adminApi } from '../../api/endpoints';
import { extractApiError } from '../../api/client';
import { sanitizeText, validateImageFilesClient } from '../../utils/validation';
import { CATEGORY_OPTIONS } from '../../utils/labels';

const INITIAL_FORM = {
  name: '',
  description: '',
  category: 'THREAD_ART',
  price: '',
  stockQuantity: '10',
  status: 'ACTIVE',
};

export default function AdminAddProductPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState(INITIAL_FORM);
  const [files, setFiles] = useState([]);
  const [previews, setPreviews] = useState([]);
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const urls = files.map((file) => URL.createObjectURL(file));
    setPreviews(urls);
    return () => {
      urls.forEach((url) => URL.revokeObjectURL(url));
    };
  }, [files]);

  const handleFileChange = async (e) => {
    setErr('');
    const selected = Array.from(e.target.files || []);
    if (selected.length === 0) {
      setFiles([]);
      return;
    }
    const validationErr = await validateImageFilesClient(selected);
    if (validationErr) {
      setErr(validationErr);
      e.target.value = '';
      setFiles([]);
      return;
    }
    setFiles(selected);
  };

  const removeSelectedFile = (index) => {
    setFiles((prev) => prev.filter((_, i) => i !== index));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErr('');

    if (files.length === 0) {
      setErr('Please add at least one product photo (JPG or PNG).');
      return;
    }
    const imgErr = await validateImageFilesClient(files);
    if (imgErr) {
      setErr(imgErr);
      return;
    }

    const payload = {
      name: sanitizeText(form.name),
      description: sanitizeText(form.description),
      category: form.category,
      price: Number(form.price),
      stockQuantity: Number.parseInt(form.stockQuantity, 10),
      status: form.status,
    };

    const fd = new FormData();
    fd.append('product', new Blob([JSON.stringify(payload)], { type: 'application/json' }));
    files.forEach((f) => fd.append('images', f));

    setBusy(true);
    try {
      await adminApi.createProduct(fd);
      navigate('/admin/products', {
        state: { notice: `"${payload.name}" has been added to your store.` },
      });
    } catch (ex) {
      setErr(extractApiError(ex, 'Unable to add this product right now.'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <AdminLayout>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem', marginBottom: '1.25rem' }}>
        <h1 className="section-title" style={{ margin: 0 }}>Add Product</h1>
        <Link to="/admin/products" className="btn btn-outline btn-sm">Modify &amp; Delete Products</Link>
      </div>

      {err && <div className="alert alert-error">{err}</div>}

      <div className="card" style={{ padding: '1.75rem', maxWidth: '820px' }}>
        <form className="form-grid" onSubmit={handleSubmit}>
          <div className="form-row-2">
            <div className="field">
              <label htmlFor="prod-name">Product Name</label>
              <input
                id="prod-name"
                required
                placeholder="e.g. Sindoor Silk Thread Kada"
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="prod-category">Collection</label>
              <select
                id="prod-category"
                value={form.category}
                onChange={(e) => setForm({ ...form, category: e.target.value })}
              >
                {CATEGORY_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>{opt.label}</option>
                ))}
              </select>
            </div>
          </div>

          <div className="form-row-2">
            <div className="field">
              <label htmlFor="prod-price">Price (INR)</label>
              <input
                id="prod-price"
                type="number"
                step="0.01"
                min="1"
                required
                placeholder="899"
                value={form.price}
                onChange={(e) => setForm({ ...form, price: e.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="prod-stock">Available Stock</label>
              <input
                id="prod-stock"
                type="number"
                min="0"
                required
                value={form.stockQuantity}
                onChange={(e) => setForm({ ...form, stockQuantity: e.target.value })}
              />
            </div>
          </div>

          <div className="field">
            <label htmlFor="prod-status">Visibility</label>
            <select
              id="prod-status"
              value={form.status}
              onChange={(e) => setForm({ ...form, status: e.target.value })}
            >
              <option value="ACTIVE">Live on Storefront</option>
              <option value="DRAFT">Save as Draft</option>
            </select>
          </div>

          <div className="field">
            <label htmlFor="prod-desc">Description</label>
            <textarea
              id="prod-desc"
              rows={3}
              placeholder="Describe the silk thread colours, zari finish, and styling notes."
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
            />
          </div>

          <div className="field">
            <label htmlFor="prod-images">Product Photos (Required &mdash; JPG or PNG, at least 1, up to 10)</label>
            <input
              id="prod-images"
              type="file"
              multiple
              required={files.length === 0}
              accept=".jpg,.jpeg,.png,image/jpeg,image/png"
              onChange={handleFileChange}
            />
            {previews.length > 0 && (
              <div style={{ display: 'flex', gap: '0.75rem', flexWrap: 'wrap', marginTop: '0.75rem' }}>
                {previews.map((url, idx) => (
                  <div key={url} className="card" style={{ width: '112px', padding: '0.35rem' }}>
                    <img
                      src={url}
                      alt={files[idx]?.name || 'Preview'}
                      style={{ width: '100%', height: '84px', objectFit: 'cover', borderRadius: '6px' }}
                    />
                    <button
                      type="button"
                      className="btn btn-outline btn-sm"
                      style={{ width: '100%', marginTop: '0.3rem', padding: '0.2rem 0.4rem', fontSize: '0.75rem' }}
                      onClick={() => removeSelectedFile(idx)}
                    >
                      Remove
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div style={{ display: 'flex', gap: '0.75rem', paddingTop: '0.25rem' }}>
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Adding Product...' : 'Add Product'}
            </button>
            <Link to="/admin/products" className="btn btn-outline">Cancel</Link>
          </div>
        </form>
      </div>
    </AdminLayout>
  );
}
