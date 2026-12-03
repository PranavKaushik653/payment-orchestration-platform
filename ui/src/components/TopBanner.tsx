import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ShieldCheck, Terminal, CreditCard, LogOut, UserRound } from 'lucide-react';
import { getApiBaseUrl } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { AccountModal } from './AccountModal';

interface TopBannerProps {
  activeSessionToken: string | null;
}

export function TopBanner({ activeSessionToken }: TopBannerProps) {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, isAuthenticated, logout } = useAuth();

  const isCheckout = location.pathname.startsWith('/checkout');
  const isLogin = location.pathname === '/login';
  const [accountOpen, setAccountOpen] = useState(false);

  const goDashboard = () => navigate('/dashboard');
  const goCheckout = () => {
    if (activeSessionToken) {
      navigate(`/checkout/${activeSessionToken}`);
    } else {
      navigate('/checkout');
    }
  };

  const signOut = async () => {
    await logout();
    navigate('/login', { replace: true });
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
            {/* Quick Role / View Switcher (signed-in merchants only) */}
            {isAuthenticated && !isLogin && (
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
            )}

            {isAuthenticated && (
              <>
                <button
                  type="button"
                  onClick={() => setAccountOpen(true)}
                  title="Account & API keys"
                  className="inline-flex h-9 items-center gap-2 rounded-xl border border-slate-200 bg-white px-3 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50"
                >
                  <UserRound className="h-4 w-4" />
                  <span className="hidden max-w-[10rem] truncate md:inline">{user?.merchantName || user?.username}</span>
                </button>
                <button
                  type="button"
                  onClick={signOut}
                  title="Sign out"
                  className="inline-flex h-9 w-9 items-center justify-center rounded-xl border border-slate-200 bg-white text-slate-600 transition-colors hover:bg-slate-50 hover:text-slate-900"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </>
            )}
          </div>
        </div>
      </header>

      {accountOpen && <AccountModal onClose={() => setAccountOpen(false)} />}
    </>
  );
}
