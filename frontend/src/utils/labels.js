export const CATEGORY_OPTIONS = [
  { value: 'THREAD_ART', label: 'Thread Art' },
  { value: 'PREMIUM', label: 'Bridal & Festive' },
  { value: 'REGULAR', label: 'Everyday Silk' },
];

export const CATEGORY_LABELS = {
  THREAD_ART: 'Thread Art',
  PREMIUM: 'Bridal & Festive',
  REGULAR: 'Everyday Silk',
};

export const PRODUCT_STATUS_LABELS = {
  ACTIVE: 'Live',
  DRAFT: 'Draft',
  DELETED: 'Removed',
};

export const ORDER_STATUS_LABELS = {
  PENDING_PAYMENT: 'Awaiting Payment',
  PAID: 'Paid',
  PROCESSING: 'Preparing',
  PACKED: 'Packed',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
  PAYMENT_FAILED: 'Payment Failed',
  REFUND_PENDING: 'Refund In Progress',
  REFUNDED: 'Refunded',
  EXPIRED: 'Expired',
};

export const PAYMENT_STATUS_LABELS = {
  CREATED: 'Started',
  PENDING: 'Pending',
  SUCCESS: 'Paid',
  FAILED: 'Failed',
  EXPIRED: 'Expired',
  REFUND_PENDING: 'Refunding',
  REFUNDED: 'Refunded',
  REVIEW_REQUIRED: 'Under Review',
};

export function formatCategory(value) {
  return CATEGORY_LABELS[value] || 'Thread Art';
}

export function formatProductStatus(value) {
  return PRODUCT_STATUS_LABELS[value] || value || '-';
}

export function formatOrderStatus(value) {
  return ORDER_STATUS_LABELS[value] || value || '-';
}

export function formatPaymentStatus(value) {
  return PAYMENT_STATUS_LABELS[value] || value || '-';
}
