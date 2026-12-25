import api from './client';

export const authApi = {
  requestRegisterOtp: (payload) => api.post('/auth/register/request-otp', payload).then((r) => r.data),
  verifyRegisterOtp: (payload) => api.post('/auth/register/verify-otp', payload).then((r) => r.data),
  loginCustomer: (payload) => api.post('/auth/login', payload).then((r) => r.data),
  resendOtp: (payload) => api.post('/auth/otp/resend', payload).then((r) => r.data),
  forgotPassword: (payload) => api.post('/auth/forgot-password', payload).then((r) => r.data),
  resetPassword: (payload) => api.post('/auth/reset-password', payload).then((r) => r.data),
  adminLogin: (payload) => api.post('/auth/admin/login', payload).then((r) => r.data),
  verifyAdminOtp: (payload) => api.post('/auth/admin/verify-otp', payload).then((r) => r.data),
};

export const productApi = {
  list: (params = {}) => api.get('/products', { params }).then((r) => r.data),
  get: (id) => api.get(`/products/${encodeURIComponent(id)}`).then((r) => r.data),
};

export const cartApi = {
  get: () => api.get('/cart').then((r) => r.data),
  addItem: (productId, quantity) => api.post('/cart/items', { productId, quantity }).then((r) => r.data),
  updateQuantity: (itemId, quantity) =>
    api.put(`/cart/items/${encodeURIComponent(itemId)}`, { quantity }).then((r) => r.data),
  removeItem: (itemId) => api.delete(`/cart/items/${encodeURIComponent(itemId)}`).then((r) => r.data),
  merge: () => api.post('/cart/merge').then((r) => r.data),
};

export const customerApi = {
  getProfile: () => api.get('/customer/me').then((r) => r.data),
  updateProfile: (payload) => api.put('/customer/me', payload).then((r) => r.data),
  createOrder: (payload) => api.post('/orders', payload).then((r) => r.data),
  listOrders: () => api.get('/orders').then((r) => r.data),
  getOrder: (orderId) => api.get(`/orders/${encodeURIComponent(orderId)}`).then((r) => r.data),
  cancelOrder: (orderId) => api.post(`/orders/${encodeURIComponent(orderId)}/cancel`).then((r) => r.data),
};

export const paymentApi = {
  initiate: (orderId, idempotencyKey) =>
    api
      .post('/payments/initiate', { orderId }, { headers: { 'Idempotency-Key': idempotencyKey } })
      .then((r) => r.data),
  verify: (paymentId) => api.post(`/payments/${encodeURIComponent(paymentId)}/verify`).then((r) => r.data),
};

export const adminApi = {
  dashboard: () => api.get('/admin/dashboard').then((r) => r.data),
  listProducts: (params = {}) => api.get('/admin/products', { params }).then((r) => r.data),
  createProduct: (formData) => api.post('/admin/products', formData).then((r) => r.data),
  updateProduct: (id, payload) => api.put(`/admin/products/${encodeURIComponent(id)}`, payload).then((r) => r.data),
  updateProductStatus: (id, status) =>
    api.patch(`/admin/products/${encodeURIComponent(id)}/status`, null, { params: { status } }).then((r) => r.data),
  uploadImages: (id, formData) =>
    api.post(`/admin/products/${encodeURIComponent(id)}/images`, formData).then((r) => r.data),
  removeImage: (id, filename) =>
    api.delete(`/admin/products/${encodeURIComponent(id)}/images/${encodeURIComponent(filename)}`).then((r) => r.data),
  listCustomers: (params = {}) => api.get('/admin/customers', { params }).then((r) => r.data),
  listOrders: (params = {}) => api.get('/admin/orders', { params }).then((r) => r.data),
  updateOrderStatus: (id, status) =>
    api.patch(`/admin/orders/${encodeURIComponent(id)}/status`, { status }).then((r) => r.data),
  listPayments: (params = {}) => api.get('/admin/payments', { params }).then((r) => r.data),
  refundOrder: (id, reason) =>
    api.post(`/admin/orders/${encodeURIComponent(id)}/refund`, null, { params: { reason } }).then((r) => r.data),
};
