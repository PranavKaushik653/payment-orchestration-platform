import { useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Loader2, LockKeyhole, ShieldCheck } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';

type Mode = 'login' | 'signup';

export function LoginPage() {
  const { isAuthenticated, login, signup } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from || '/dashboard';

  const [mode, setMode] = useState<Mode>('login');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [businessName, setBusinessName] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  if (isAuthenticated) return <Navigate to={from} replace />;

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      if (mode === 'login') await login(username.trim(), password);
      else await signup(username.trim(), password, businessName.trim());
      navigate(from, { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  };

  const input =
    'mt-1 w-full rounded-lg border border-slate-300 px-3 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20';

  return (
    <main className="mx-auto flex max-w-md flex-col px-4 py-12 sm:py-16">
      <div className="mb-6 flex items-center gap-3">
        <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-navy-700 text-white shadow-sm">
          <ShieldCheck className="h-5 w-5" />
        </div>
        <div>
          <h1 className="text-lg font-bold tracking-tight text-slate-900">PayOrchestra</h1>
          <p className="text-xs text-slate-500">Payment gateway &amp; aggregator sandbox</p>
        </div>
      </div>

      <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-card">
        <div className="mb-5 grid grid-cols-2 gap-1 rounded-xl bg-slate-100 p-1">
          {(['login', 'signup'] as Mode[]).map((m) => (
            <button
              key={m}
              type="button"
              onClick={() => {
                setMode(m);
                setError(null);
              }}
              className={`rounded-lg py-2 text-xs font-semibold transition-all ${
                mode === m ? 'bg-white text-navy-700 shadow-sm ring-1 ring-slate-200/70' : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              {m === 'login' ? 'Sign in' : 'Create account'}
            </button>
          ))}
        </div>

        <form onSubmit={submit} className="space-y-4" autoComplete="on">
          {mode === 'signup' && (
            <div>
              <label className="block text-xs font-medium text-slate-700" htmlFor="business">
                Business name
              </label>
              <input id="business" className={input} value={businessName} maxLength={100} required
                onChange={(e) => setBusinessName(e.target.value)} placeholder="Acme Stores" />
            </div>
          )}
          <div>
            <label className="block text-xs font-medium text-slate-700" htmlFor="username">
              Email or username
            </label>
            <input id="username" className={input} value={username} required minLength={3} maxLength={64}
              autoComplete="username" onChange={(e) => setUsername(e.target.value)} placeholder="you@company.com" />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700" htmlFor="password">
              Password
            </label>
            <input id="password" type="password" className={input} value={password} required maxLength={128}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              onChange={(e) => setPassword(e.target.value)} />
            {mode === 'signup' && (
              <p className="mt-1 text-[11px] text-slate-500">At least 10 characters, with a letter and a digit.</p>
            )}
          </div>

          {error && (
            <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
              {error}
            </div>
          )}

          <button
            type="submit"
            disabled={busy}
            className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-navy-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-navy-800 disabled:opacity-60"
          >
            {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : <LockKeyhole className="h-4 w-4" />}
            {mode === 'login' ? 'Sign in' : 'Create account'}
          </button>
        </form>

        {import.meta.env.DEV && mode === 'login' && (
          <p className="mt-4 rounded-lg bg-slate-50 px-3 py-2 text-[11px] text-slate-500">
            Local demo profile: <span className="font-mono text-slate-700">demo</span> /{' '}
            <span className="font-mono text-slate-700">demo-pass-1234</span>
          </p>
        )}
      </div>

      <p className="mt-4 text-center text-[11px] text-slate-500">
        Each account is a private sandbox: you only ever see your own payments, webhooks and settings.
      </p>
    </main>
  );
}
