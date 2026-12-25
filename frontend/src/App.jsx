import { BrowserRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { CartProvider } from './context/CartContext';
import SmoothScroll from './components/SmoothScroll';
import Header from './components/Header';
import Footer from './components/Footer';
import ProtectedRoute from './components/ProtectedRoute';

import HomePage from './pages/HomePage';
import ProductsPage from './pages/ProductsPage';
import ProductDetailPage from './pages/ProductDetailPage';
import CraftPage from './pages/CraftPage';
import CartPage from './pages/CartPage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import ForgotPasswordPage from './pages/ForgotPasswordPage';
import ProfilePage from './pages/ProfilePage';
import CheckoutPage from './pages/CheckoutPage';
import CheckoutResultPage from './pages/CheckoutResultPage';
import OrdersPage from './pages/OrdersPage';

import AdminLoginPage from './pages/admin/AdminLoginPage';
import AdminDashboardPage from './pages/admin/AdminDashboardPage';
import AdminAddProductPage from './pages/admin/AdminAddProductPage';
import AdminProductsPage from './pages/admin/AdminProductsPage';
import AdminOrdersPage from './pages/admin/AdminOrdersPage';
import AdminCustomersPage from './pages/admin/AdminCustomersPage';
import AdminPaymentsPage from './pages/admin/AdminPaymentsPage';

export default function App() {
  return (
    <BrowserRouter>
      <SmoothScroll>
        <AuthProvider>
          <CartProvider>
            <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column' }}>
              <Header />
              <main style={{ flex: 1 }}>
                <Routes>
                  <Route path="/" element={<HomePage />} />
                  <Route path="/products" element={<ProductsPage />} />
                  <Route path="/products/:id" element={<ProductDetailPage />} />
                  <Route path="/craft" element={<CraftPage />} />
                  <Route path="/cart" element={<CartPage />} />
                  <Route path="/login" element={<LoginPage />} />
                  <Route path="/register" element={<RegisterPage />} />
                  <Route path="/forgot-password" element={<ForgotPasswordPage />} />

                  <Route path="/profile" element={<ProtectedRoute role="CUSTOMER"><ProfilePage /></ProtectedRoute>} />
                  <Route path="/checkout" element={<ProtectedRoute role="CUSTOMER"><CheckoutPage /></ProtectedRoute>} />
                  <Route path="/checkout/result" element={<CheckoutResultPage />} />
                  <Route path="/orders" element={<ProtectedRoute role="CUSTOMER"><OrdersPage /></ProtectedRoute>} />

                  <Route path="/admin/login" element={<AdminLoginPage />} />
                  <Route path="/admin" element={<ProtectedRoute role="ADMIN"><AdminDashboardPage /></ProtectedRoute>} />
                  <Route path="/admin/products/add" element={<ProtectedRoute role="ADMIN"><AdminAddProductPage /></ProtectedRoute>} />
                  <Route path="/admin/products" element={<ProtectedRoute role="ADMIN"><AdminProductsPage /></ProtectedRoute>} />
                  <Route path="/admin/orders" element={<ProtectedRoute role="ADMIN"><AdminOrdersPage /></ProtectedRoute>} />
                  <Route path="/admin/customers" element={<ProtectedRoute role="ADMIN"><AdminCustomersPage /></ProtectedRoute>} />
                  <Route path="/admin/payments" element={<ProtectedRoute role="ADMIN"><AdminPaymentsPage /></ProtectedRoute>} />
                </Routes>
              </main>
              <Footer />
            </div>
          </CartProvider>
        </AuthProvider>
      </SmoothScroll>
    </BrowserRouter>
  );
}
