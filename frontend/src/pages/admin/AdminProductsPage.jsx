import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AdminLayout from './AdminLayout';
import { adminApi } from '../../api/endpoints';
import { extractApiError, formatINR } from '../../api/client';
import { sanitizeText, validateImageFilesClient } from '../../utils/validation';
import { CATEGORY_OPTIONS, formatCategory, formatProductStatus } from '../../utils/labels';

export default function AdminProductsPage() {
  const location = useLocation();
  const [products, setProducts] = useState([]);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(null);
  const [photoProduct, setPhotoProduct] = useState(null);
  const [msg, setMsg] = useState(location.state?.notice || '');
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);

  const loadProducts = async () => {
    try {
      const res = await adminApi.listProducts({ page: 0, size: 100 });
      const list = res.data?.content || [];
      setProducts(list);
      if (photoProduct) {
        setPhotoProduct(list.find((p) => p.id === photoProduct.id) || null);
      }
    } catch (e) {
      setErr(extractApiError(e));
    }
  };

  useEffect(() => {
    loadProducts();
  }, []);

  const startEdit = (product) => {
    setErr('');
    setMsg('');
    setPhotoProduct(null);
    setEditing(product);
    setForm({
      name: product.name,
      description: product.description || '',
      category: product.category,
      price: String(product.price),
      stockQuantity: String(product.stockQuantity),
      status: product.status,
    });
  };

  const handleSaveEdit = async (e) => {
    e.preventDefault();
    if (!editing || !form) return;
    setErr('');
    setMsg('');
    setBusy(true);
    const payload = {
      name: sanitizeText(form.name),
      description: sanitizeText(form.description),
      category: form.category,
      price: Number(form.price),
      stockQuantity: Number.parseInt(form.stockQuantity, 10),
      status: form.status,
    };
    try {
      await adminApi.updateProduct(editing.id, payload);
      setMsg(`Saved changes to "${payload.name}".`);
      setEditing(null);
      setForm(null);
      await loadProducts();
    } catch (ex) {
      setErr(extractApiError(ex));
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteOrRestore = async (product, nextStatus) => {
    const isDelete = nextStatus === 'DELETED';
    const confirmed = isDelete
      ? window.confirm(`Remove "${product.name}" from the storefront?`)
      : true;
    if (!confirmed) return;

    setErr('');
    setMsg('');
    try {
      await adminApi.updateProductStatus(product.id, nextStatus);
      setMsg(isDelete ? `"${product.name}" has been removed.` : `"${product.name}" is now live on the storefront.`);
      if (editing?.id === product.id) {
        setEditing(null);
        setForm(null);
      }
      await loadProducts();
    } catch (ex) {
      setErr(extractApiError(ex));
    }
  };

  const handleUploadPhotos = async (e) => {
    e.preventDefault();
    if (!photoProduct) return;
    setErr('');
    setMsg('');
    const files = e.target.elements.images.files;
    const validationErr = await validateImageFilesClient(files);
    if (validationErr) {
      setErr(validationErr);
      return;
    }
    const fd = new FormData();
    Array.from(files).forEach((f) => fd.append('images', f));
    try {
      await adminApi.uploadImages(photoProduct.id, fd);
      setMsg(`Photos updated for "${photoProduct.name}".`);
      e.target.reset();
      await loadProducts();
    } catch (ex) {
      setErr(extractApiError(ex));
    }
  };

  const handleRemovePhoto = async (filename) => {
    setErr('');
    setMsg('');
    try {
      await adminApi.removeImage(photoProduct.id, filename);
      setMsg(`Removed photo from "${photoProduct.name}".`);
      await loadProducts();
    } catch (ex) {
      setErr(extractApiError(ex));
    }
  };

  return (
    <AdminLayout>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem', marginBottom: '1.25rem' }}>
        <h1 className="section-title" style={{ margin: 0 }}>Modify &amp; Delete Product</h1>
        <Link to="/admin/products/add" className="btn btn-primary btn-sm">+ Add Product</Link>
      </div>

      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-error">{err}</div>}

      {editing && form && (
        <div className="card" style={{ padding: '1.5rem', marginBottom: '1.6rem' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.9rem' }}>
            <h3 className="serif" style={{ fontSize: '1.5rem', margin: 0 }}>Modify &ldquo;{editing.name}&rdquo;</h3>
            <button type="button" className="btn btn-outline btn-sm" onClick={() => { setEditing(null); setForm(null); }}>
              Cancel
            </button>
          </div>
          <form className="form-grid" onSubmit={handleSaveEdit}>
            <div className="form-row-2">
              <div className="field">
                <label>Product Name</label>
                <input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
              </div>
              <div className="field">
                <label>Collection</label>
                <select value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
                  {CATEGORY_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>{opt.label}</option>
                  ))}
                </select>
              </div>
            </div>
            <div className="form-row-2">
              <div className="field">
                <label>Price (INR)</label>
                <input type="number" step="0.01" min="1" required value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} />
              </div>
              <div className="field">
                <label>Available Stock</label>
                <input type="number" min="0" required value={form.stockQuantity} onChange={(e) => setForm({ ...form, stockQuantity: e.target.value })} />
              </div>
            </div>
            <div className="field">
              <label>Visibility</label>
              <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                <option value="ACTIVE">Live on Storefront</option>
                <option value="DRAFT">Draft</option>
                <option value="DELETED">Removed</option>
              </select>
            </div>
            <div className="field">
              <label>Description</label>
              <textarea rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
            </div>
            <div style={{ display: 'flex', gap: '0.75rem' }}>
              <button type="submit" className="btn btn-primary" disabled={busy}>
                {busy ? 'Saving...' : 'Save Changes'}
              </button>
              <button type="button" className="btn btn-outline" onClick={() => { setEditing(null); setForm(null); }}>
                Cancel
              </button>
            </div>
          </form>
        </div>
      )}

      {photoProduct && (
        <div className="card" style={{ padding: '1.5rem', marginBottom: '1.6rem' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.9rem' }}>
            <h3 className="serif" style={{ margin: 0 }}>Photos for &ldquo;{photoProduct.name}&rdquo;</h3>
            <button type="button" className="btn btn-outline btn-sm" onClick={() => setPhotoProduct(null)}>Close</button>
          </div>
          <form onSubmit={handleUploadPhotos} style={{ display: 'flex', gap: '0.85rem', alignItems: 'center', flexWrap: 'wrap', marginBottom: '1rem' }}>
            <input type="file" name="images" multiple accept=".jpg,.jpeg,.png,image/jpeg,image/png" required />
            <button type="submit" className="btn btn-zari btn-sm">Add Photos</button>
          </form>
          <div style={{ display: 'flex', gap: '0.85rem', flexWrap: 'wrap' }}>
            {(photoProduct.images || []).map((fname) => (
              <div key={fname} className="card" style={{ width: '132px', padding: '0.45rem' }}>
                <img src={`/api/v1/products/images/${fname}`} alt={photoProduct.name} style={{ width: '100%', height: '96px', objectFit: 'cover', borderRadius: '6px' }} />
                <button
                  type="button"
                  className="btn btn-outline btn-sm"
                  style={{ width: '100%', marginTop: '0.4rem' }}
                  onClick={() => handleRemovePhoto(fname)}
                >
                  Remove
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {products.length === 0 ? (
        <div className="card empty-state">
          <p style={{ marginBottom: '1rem' }}>No products have been added yet.</p>
          <Link to="/admin/products/add" className="btn btn-primary btn-sm">Add Your First Product</Link>
        </div>
      ) : (
        <div className="card table-wrap">
          <table>
            <thead>
              <tr>
                <th>Photo</th>
                <th>Product</th>
                <th>Collection</th>
                <th>Price</th>
                <th>Stock</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {products.map((p) => (
                <tr key={p.id}>
                  <td style={{ width: '68px' }}>
                    {p.imageUrls?.[0] ? (
                      <img
                        src={p.imageUrls[0]}
                        alt={p.name}
                        style={{ width: '52px', height: '52px', objectFit: 'cover', borderRadius: '8px', display: 'block' }}
                      />
                    ) : (
                      <div style={{ width: '52px', height: '52px', borderRadius: '8px', background: 'var(--bs-sand)' }} />
                    )}
                  </td>
                  <td><strong>{p.name}</strong></td>
                  <td>{formatCategory(p.category)}</td>
                  <td>{formatINR(p.price)}</td>
                  <td>{p.stockQuantity}</td>
                  <td>
                    <span className={`badge ${p.status === 'ACTIVE' ? 'badge-emerald' : 'badge-neutral'}`}>
                      {formatProductStatus(p.status)}
                    </span>
                  </td>
                  <td>
                    <div style={{ display: 'flex', gap: '0.4rem', flexWrap: 'wrap' }}>
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => startEdit(p)}>
                        Modify
                      </button>
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => { setEditing(null); setForm(null); setPhotoProduct(p); }}>
                        Photos ({p.images?.length || 0})
                      </button>
                      {p.status !== 'ACTIVE' ? (
                        <button type="button" className="btn btn-outline btn-sm" onClick={() => handleDeleteOrRestore(p, 'ACTIVE')}>
                          Restore
                        </button>
                      ) : (
                        <button type="button" className="btn btn-danger btn-sm" onClick={() => handleDeleteOrRestore(p, 'DELETED')}>
                          Delete
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </AdminLayout>
  );
}
