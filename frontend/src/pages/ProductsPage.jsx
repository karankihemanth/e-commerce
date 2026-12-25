import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { productApi } from '../api/endpoints';
import { useCart } from '../context/CartContext';
import ProductCard from '../components/ProductCard';
import { sanitizeText } from '../utils/validation';

export default function ProductsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const urlQuery = searchParams.get('q') || '';
  const urlCategory = searchParams.get('category') || '';
  const urlSort = searchParams.get('sort') || 'newest';
  const urlAvailableOnly = searchParams.get('availableOnly') === 'true';
  const urlPage = Number.parseInt(searchParams.get('page') || '0', 10) || 0;

  const [queryInput, setQueryInput] = useState(urlQuery);
  const [pageData, setPageData] = useState({ content: [], totalPages: 0, number: 0 });
  const [loading, setLoading] = useState(true);
  const [notice, setNotice] = useState('');
  const { addItem } = useCart();

  // Keep search input synchronized when URL params change via header/footer navigation.
  useEffect(() => {
    setQueryInput(urlQuery);
  }, [urlQuery]);

  const updateParams = (overrides) => {
    const next = {
      q: overrides.q !== undefined ? overrides.q : urlQuery,
      category: overrides.category !== undefined ? overrides.category : urlCategory,
      sort: overrides.sort !== undefined ? overrides.sort : urlSort,
      availableOnly: overrides.availableOnly !== undefined ? overrides.availableOnly : urlAvailableOnly,
      page: overrides.page !== undefined ? overrides.page : 0,
    };
    const params = {};
    if (next.q) params.q = next.q;
    if (next.category) params.category = next.category;
    if (next.sort && next.sort !== 'newest') params.sort = next.sort;
    if (next.availableOnly) params.availableOnly = 'true';
    if (next.page > 0) params.page = String(next.page);
    setSearchParams(params);
  };

  useEffect(() => {
    let active = true;
    setLoading(true);
    productApi
      .list({
        category: urlCategory || undefined,
        q: sanitizeText(urlQuery) || undefined,
        availableOnly: urlAvailableOnly,
        sort: urlSort,
        page: urlPage,
        size: 12,
      })
      .then((res) => {
        if (active) setPageData(res.data || { content: [], totalPages: 0, number: 0 });
      })
      .catch(() => {
        if (active) setNotice('Unable to load products right now.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [urlCategory, urlQuery, urlSort, urlAvailableOnly, urlPage]);

  const handleAdd = async (productId) => {
    setNotice('');
    try {
      await addItem(productId, 1);
      setNotice('Added bangle design to your shopping bag.');
    } catch (err) {
      setNotice(err?.response?.data?.message || 'Could not add item.');
    }
  };

  return (
    <div className="container section">
      <div className="section-header">
        <div>
          <span className="eyebrow">Exclusively Handmade Thread Art</span>
          <h1 className="section-title">The Bangle Collection</h1>
        </div>
      </div>

      <div className="card filter-bar">
        <input
          className="input"
          type="search"
          placeholder="Search thread art bangles..."
          value={queryInput}
          maxLength={100}
          onChange={(e) => {
            setQueryInput(e.target.value);
            updateParams({ q: e.target.value, page: 0 });
          }}
        />
        <select
          className="input"
          value={urlCategory}
          aria-label="Filter by collection"
          onChange={(e) => updateParams({ category: e.target.value, page: 0 })}
        >
          <option value="">All Collections</option>
          <option value="THREAD_ART">Thread Art</option>
          <option value="PREMIUM">Premium Sets</option>
          <option value="REGULAR">Everyday Silk</option>
        </select>
        <select
          className="input"
          value={urlSort}
          aria-label="Sort bangles"
          onChange={(e) => updateParams({ sort: e.target.value, page: 0 })}
        >
          <option value="newest">Newest</option>
          <option value="price_asc">Price: Low to High</option>
          <option value="price_desc">Price: High to Low</option>
          <option value="name_asc">Name: A to Z</option>
        </select>
        <label style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', fontSize: '0.86rem', whiteSpace: 'nowrap' }}>
          <input
            type="checkbox"
            checked={urlAvailableOnly}
            onChange={(e) => updateParams({ availableOnly: e.target.checked, page: 0 })}
          />
          In stock only
        </label>
      </div>

      {notice && <div className="alert alert-info">{notice}</div>}

      {loading ? (
        <div className="card empty-state">Loading bangle collection...</div>
      ) : (pageData.content || []).length === 0 ? (
        <div className="card empty-state">No handmade thread art bangles matched your filters.</div>
      ) : (
        <>
          <div className="product-grid">
            {pageData.content.map((product) => (
              <ProductCard key={product.id} product={product} onAdd={handleAdd} />
            ))}
          </div>
          {pageData.totalPages > 1 && (
            <div style={{ display: 'flex', justifyContent: 'center', gap: '0.75rem', marginTop: '2.5rem' }}>
              <button
                type="button"
                className="btn btn-outline btn-sm"
                disabled={pageData.number <= 0}
                onClick={() => updateParams({ page: pageData.number - 1 })}
              >
                Previous
              </button>
              <span style={{ alignSelf: 'center', fontSize: '0.88rem', color: 'var(--bs-ink-soft)' }}>
                Page {pageData.number + 1} of {pageData.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-outline btn-sm"
                disabled={pageData.number + 1 >= pageData.totalPages}
                onClick={() => updateParams({ page: pageData.number + 1 })}
              >
                Next
              </button>
            </div>
          )}
        </>
      )}
    </div>
  );
}
