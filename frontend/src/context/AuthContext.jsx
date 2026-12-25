import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { setAccessToken, setGuestCartToken, setUnauthorizedHandler } from '../api/client';
import { authApi, cartApi } from '../api/endpoints';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);

  const logout = useCallback(() => {
    setAccessToken(null);
    setUser(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(logout);
  }, [logout]);

  const establishSession = useCallback(async (tokenPayload) => {
    setAccessToken(tokenPayload.accessToken);
    const sessionUser = {
      id: tokenPayload.userId,
      name: tokenPayload.name,
      type: tokenPayload.type,
    };
    // Merge guest cart BEFORE setting user so CartContext fetches the merged cart instead of racing.
    if (tokenPayload.type === 'CUSTOMER') {
      try {
        await cartApi.merge();
        setGuestCartToken(null);
      } catch {
        // non-fatal if guest cart is empty
      }
    }
    setUser(sessionUser);
    return sessionUser;
  }, []);

  const loginCustomer = useCallback(
    async (credentials) => {
      const res = await authApi.loginCustomer(credentials);
      return establishSession(res.data);
    },
    [establishSession]
  );

  const verifyAdminOtp = useCallback(
    async (payload) => {
      const res = await authApi.verifyAdminOtp(payload);
      return establishSession(res.data);
    },
    [establishSession]
  );

  return (
    <AuthContext.Provider
      value={{
        user,
        isCustomer: user?.type === 'CUSTOMER',
        isAdmin: user?.type === 'ADMIN',
        loginCustomer,
        verifyAdminOtp,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
