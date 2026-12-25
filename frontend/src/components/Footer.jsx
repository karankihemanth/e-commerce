import { Link } from 'react-router-dom';

export default function Footer() {
  return (
    <footer className="site-footer">
      <div className="container">
        <div className="footer-grid">
          <div>
            <div className="brand-title" style={{ color: '#fbf7f1' }}>BANGLE STORE</div>
            <p style={{ color: 'rgba(251,247,241,0.72)', fontSize: '0.9rem', marginTop: '0.75rem', maxWidth: '320px' }}>
              Dedicated exclusively to handmade silk, resham, and zari thread art bangles—wrapped by hand for colour, culture, and timeless individuality.
            </p>
          </div>
          <div>
            <h4 className="serif" style={{ color: '#e2bd7c', marginBottom: '0.85rem' }}>Shop</h4>
            <div style={{ display: 'grid', gap: '0.45rem', fontSize: '0.88rem', color: 'rgba(251,247,241,0.76)' }}>
              <Link to="/products">All Thread Bangles</Link>
              <Link to="/products?category=THREAD_ART">Thread Art Originals</Link>
              <Link to="/products?category=PREMIUM">Heirloom Sets</Link>
              <Link to="/cart">Shopping Bag</Link>
            </div>
          </div>
          <div>
            <h4 className="serif" style={{ color: '#e2bd7c', marginBottom: '0.85rem' }}>Atelier</h4>
            <div style={{ display: 'grid', gap: '0.45rem', fontSize: '0.88rem', color: 'rgba(251,247,241,0.76)' }}>
              <Link to="/craft">Discover Our Craft</Link>
              <Link to="/register">Create Account</Link>
              <Link to="/login">Customer Sign In</Link>
            </div>
          </div>
          <div>
            <h4 className="serif" style={{ color: '#e2bd7c', marginBottom: '0.85rem' }}>Administration</h4>
            <div style={{ display: 'grid', gap: '0.45rem', fontSize: '0.88rem', color: 'rgba(251,247,241,0.76)' }}>
              <Link to="/admin/login">Admin Sign In</Link>
            </div>
          </div>
        </div>
        <div className="footer-bottom">
          <span>BANGLE STORE &mdash; Handmade Thread Art Bangles</span>
          <span>Handcrafted with care &middot; Secure checkout</span>
        </div>
      </div>
    </footer>
  );
}
