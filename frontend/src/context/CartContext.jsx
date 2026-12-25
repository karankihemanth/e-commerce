import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { getGuestCartToken } from '../api/client';
import { cartApi } from '../api/endpoints';
import { useAuth } from './AuthContext';

const CartContext = createContext(null);

const EMPTY = {
  cartId: null,
  items: [],
  totalItems: 0,
  subtotal: 0,
  deliveryFee: 0,
  discountAmount: 0,
  totalAmount: 0,
};

export function CartProvider({ children }) {
  const { user } = useAuth();
  const [cart, setCart] = useState(EMPTY);

  const refreshCart = useCallback(async () => {
    try {
      const res = await cartApi.get();
      setCart(res.data || EMPTY);
    } catch {
      setCart(EMPTY);
    }
  }, []);

  useEffect(() => {
    if (user?.type === 'ADMIN') {
      return;
    }
    if (!user && !getGuestCartToken()) {
      setCart(EMPTY);
      return;
    }
    refreshCart();
  }, [user?.id, user?.type, refreshCart]);

  const addItem = useCallback(async (productId, quantity = 1) => {
    const res = await cartApi.addItem(productId, quantity);
    setCart(res.data);
    return res.data;
  }, []);

  const updateQuantity = useCallback(async (itemId, quantity) => {
    const res = await cartApi.updateQuantity(itemId, quantity);
    setCart(res.data);
    return res.data;
  }, []);

  const removeItem = useCallback(async (itemId) => {
    const res = await cartApi.removeItem(itemId);
    setCart(res.data);
    return res.data;
  }, []);

  return (
    <CartContext.Provider value={{ cart, refreshCart, addItem, updateQuantity, removeItem }}>
      {children}
    </CartContext.Provider>
  );
}

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error('useCart must be used inside CartProvider');
  return ctx;
}
