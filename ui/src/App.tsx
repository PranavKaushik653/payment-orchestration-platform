import { useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, RequireAuth } from './auth/AuthContext';
import { ToastProvider } from './components/ToastContext';
import { TopBanner } from './components/TopBanner';
import { DashboardPage } from './pages/DashboardPage';
import { CheckoutPage } from './pages/CheckoutPage';
import { LoginPage } from './pages/LoginPage';

const SESSION_STORAGE_KEY = 'payorchestra.active_session_token';

export function App() {
  const [activeSessionToken, setActiveSessionToken] = useState<string | null>(() => {
    if (typeof window === 'undefined') return null;
    return sessionStorage.getItem(SESSION_STORAGE_KEY);
  });

  const handleSessionActive = (token: string) => {
    setActiveSessionToken(token);
    if (typeof window !== 'undefined') {
      sessionStorage.setItem(SESSION_STORAGE_KEY, token);
    }
  };

  return (
    <BrowserRouter>
      <ToastProvider>
        <AuthProvider>
          <div className="min-h-screen bg-slate-50 text-slate-900">
            <TopBanner activeSessionToken={activeSessionToken} />
            <Routes>
              <Route path="/" element={<Navigate to="/dashboard" replace />} />
              <Route path="/login" element={<LoginPage />} />
              <Route
                path="/dashboard"
                element={
                  <RequireAuth>
                    <DashboardPage onSessionCreated={handleSessionActive} />
                  </RequireAuth>
                }
              />
              {/* /checkout without a token creates a demo session, which needs a signed-in merchant */}
              <Route
                path="/checkout"
                element={
                  <RequireAuth>
                    <CheckoutPage onSessionActive={handleSessionActive} />
                  </RequireAuth>
                }
              />
              {/* A customer only needs the scoped checkout token in the link */}
              <Route
                path="/checkout/:sessionToken"
                element={<CheckoutPage onSessionActive={handleSessionActive} />}
              />
              <Route path="*" element={<Navigate to="/dashboard" replace />} />
            </Routes>
          </div>
        </AuthProvider>
      </ToastProvider>
    </BrowserRouter>
  );
}

export default App;
