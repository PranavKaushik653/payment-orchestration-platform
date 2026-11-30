import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ShieldCheck, Terminal, CreditCard, Settings, X } from 'lucide-react';
import { getApiBaseUrl, getMerchantApiKey, setApiConfig } from '../api/client';
import { useToast } from './ToastContext';

interface TopBannerProps {
  activeSessionToken: string | null;
}

export function TopBanner({ activeSessionToken }: TopBannerProps) {
  const location = useLocation();
  const navigate = useNavigate();
  const { addToast } = useToast();

  const isCheckout = location.pathname.startsWith('/checkout');
  const [configOpen, setConfigOpen] = useState(false);
  const [baseUrl, setBaseUrl] = useState(getApiBaseUrl);
  const [apiKey, setApiKey] = useState(getMerchantApiKey);

  const goDashboard = () => navigate('/dashboard');
  const goCheckout = () => {
    if (activeSessionToken) {
      navigate(`/checkout/${activeSessionToken}`);
    } else {
      navigate('/checkout');
    }
  };

  const saveConfig = (e: React.FormEvent) => {
    e.preventDefault();
    setApiConfig(baseUrl, apiKey);
    setConfigOpen(false);
    addToast({
      variant: 'success',
      title: 'Sandbox API settings updated',
      description: `Connected to ${getApiBaseUrl()}`,
    });
    window.location.reload();
  };

  return (
    <>
      <header className="sticky top-0 z-40 border-b border-slate-200/90 bg-white/95 backdrop-blur-md">
        {/* Subtle top sandbox stripe */}
        <div className="bg-navy-900 px-4 py-1.5 text-white">
          <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-2 text-[11px]">
            <div className="flex items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-400/15 px-2.5 py-0.5 font-mono text-[10px] font-semibold tracking-wider text-amber-300 ring-1 ring-inset ring-amber-400/30">
                <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-amber-400" />
                SANDBOX / TEST MODE
              </span>
              <span className="hidden text-slate-300 sm:inline">
                Simulated payment rails • No real money or live card networks are charged
              </span>
            </div>
            <div className="flex items-center gap-3 font-mono text-[10px] text-slate-400">
              {!isCheckout && (
                <span className="hidden md:inline">
                  API: <span className="text-slate-200">{getApiBaseUrl()}</span>
                </span>
              )}
              <span>v1.0 MVP</span>
            </div>
          </div>
        </div>

        {/* Navigation & Role Switcher */}
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-3 px-4 py-2.5 sm:px-6">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-navy-700 text-white shadow-sm">
              <ShieldCheck className="h-4 w-4" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <span className="text-sm font-bold tracking-tight text-slate-900">PayOrchestra</span>
                <span className="hidden rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[10px] font-medium text-slate-600 sm:inline">
                  {isCheckout ? 'HOSTED CHECKOUT' : 'OBSERVABILITY CONSOLE'}
                </span>
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {/* Quick Role / View Switcher */}
            <nav
              aria-label="Workspace view switcher"
              className="inline-flex rounded-xl border border-slate-200 bg-slate-100/90 p-1"
            >
              <button
                type="button"
                onClick={goDashboard}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  !isCheckout
                    ? 'bg-white text-navy-700 shadow-sm ring-1 ring-slate-200/70'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                <Terminal className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Merchant &amp; Orchestrator Console</span>
                <span className="sm:hidden">Console</span>
              </button>
              <button
                type="button"
                onClick={goCheckout}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium transition-all ${
                  isCheckout
                    ? 'bg-white text-navy-700 shadow-sm ring-1 ring-slate-200/70'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                <CreditCard className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Hosted Customer Checkout</span>
                <span className="sm:hidden">Checkout</span>
              </button>
            </nav>

            {!isCheckout && (
              <button
                type="button"
                onClick={() => setConfigOpen(true)}
                title="API & Merchant Key Settings"
                className="inline-flex h-9 w-9 items-center justify-center rounded-xl border border-slate-200 bg-white text-slate-600 transition-colors hover:bg-slate-50 hover:text-slate-900"
              >
                <Settings className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>
      </header>

      {/* API Settings Modal (Console only) */}
      {configOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4 backdrop-blur-xs">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-elevated">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-semibold text-slate-900">Sandbox Connection Settings</h2>
              <button
                type="button"
                onClick={() => setConfigOpen(false)}
                className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <p className="mt-1 text-xs text-slate-500">
              Defaults to <code className="font-mono text-slate-700">VITE_API_BASE_URL</code> and the seeded demo merchant key.
            </p>
            <form onSubmit={saveConfig} className="mt-4 space-y-4">
              <div>
                <label className="block text-xs font-medium text-slate-700">Backend Base URL</label>
                <input
                  type="url"
                  value={baseUrl}
                  onChange={(e) => setBaseUrl(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  placeholder="http://localhost:8080"
                  required
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700">Merchant / Admin API Key</label>
                <input
                  type="text"
                  value={apiKey}
                  onChange={(e) => setApiKey(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  placeholder="sk_test_demo_secret"
                  required
                />
              </div>
              <div className="flex items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => {
                    setApiConfig('', '');
                    window.location.reload();
                  }}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-medium text-slate-600 hover:bg-slate-50"
                >
                  Reset Defaults
                </button>
                <button
                  type="submit"
                  className="rounded-lg bg-navy-700 px-4 py-2 text-xs font-semibold text-white hover:bg-navy-800"
                >
                  Save &amp; Reconnect
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}
