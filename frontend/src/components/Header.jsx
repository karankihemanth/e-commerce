import { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';

export default function Header() {
  const { user, isCustomer, isAdmin, logout } = useAuth();
  const { cart } = useCart();
  const [menuOpen, setMenuOpen] = useState(false);
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    setMenuOpen(false);
    navigate('/');
  };

  return (
    <>
      <div className="announcement-bar">
        Exclusively Handmade Thread Art Bangles &nbsp;&middot;&nbsp; Complimentary Shipping Over ₹1,999
      </div>
      <header className="site-header">
        <div className="container header-inner">
          <Link to="/" className="brand-mark" onClick={() => setMenuOpen(false)}>
            <svg width="34" height="34" viewBox="0 0 36 36" aria-hidden="true">
              <circle cx="18" cy="18" r="14" fill="none" stroke="#B8893A" strokeWidth="2.8" />
              <circle cx="18" cy="18" r="10.2" fill="none" stroke="#8E2F3E" strokeWidth="1.4" strokeDasharray="3 2" />
              <circle cx="18" cy="4" r="2.2" fill="#231815" />
            </svg>
            <div>
              <span className="brand-title">BANGLE STORE</span>
              <span className="brand-subtitle">Handmade Thread Art</span>
            </div>
          </Link>

          <nav className={`nav-links ${menuOpen ? 'open' : ''}`} aria-label="Primary navigation">
            <NavLink to="/" end onClick={() => setMenuOpen(false)}>Home</NavLink>
            <NavLink to="/products" onClick={() => setMenuOpen(false)}>Collection</NavLink>
            <NavLink to="/craft" onClick={() => setMenuOpen(false)}>Our Craft</NavLink>
            {isCustomer && <NavLink to="/orders" onClick={() => setMenuOpen(false)}>My Orders</NavLink>}
            {isCustomer && <NavLink to="/profile" onClick={() => setMenuOpen(false)}>Profile</NavLink>}
            {isAdmin && <NavLink to="/admin" onClick={() => setMenuOpen(false)}>Admin</NavLink>}
          </nav>

          <div className="header-actions">
            {!isAdmin && (
              <Link to="/cart" className="btn btn-outline btn-sm" aria-label="Shopping bag">
                Bag {cart.totalItems > 0 && <span className="pill-count">{cart.totalItems}</span>}
              </Link>
            )}

            {!user && (
              <Link to="/login" className="btn btn-primary btn-sm">Sign In</Link>
            )}

            {user && (
              <button type="button" className="btn btn-outline btn-sm" onClick={handleLogout}>
                Logout
              </button>
            )}

            <button
              type="button"
              className="menu-toggle"
              aria-label="Toggle menu"
              aria-expanded={menuOpen}
              onClick={() => setMenuOpen((o) => !o)}
            >
              {menuOpen ? 'Close' : 'Menu'}
            </button>
          </div>
        </div>
      </header>
    </>
  );
}
