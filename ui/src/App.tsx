import { useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ToastProvider } from './components/ToastContext';
import { TopBanner } from './components/TopBanner';
import { DashboardPage } from './pages/DashboardPage';
import { CheckoutPage } from './pages/CheckoutPage';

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
        <div className="min-h-screen bg-slate-50 text-slate-900">
          <TopBanner activeSessionToken={activeSessionToken} />
          <Routes>
            <Route path="/" element={<Navigate to="/dashboard" replace />} />
            <Route
              path="/dashboard"
              element={<DashboardPage onSessionCreated={handleSessionActive} />}
            />
            <Route
              path="/checkout"
              element={<CheckoutPage onSessionActive={handleSessionActive} />}
            />
            <Route
              path="/checkout/:sessionToken"
              element={<CheckoutPage onSessionActive={handleSessionActive} />}
            />
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Routes>
        </div>
      </ToastProvider>
    </BrowserRouter>
  );
}

export default App;
