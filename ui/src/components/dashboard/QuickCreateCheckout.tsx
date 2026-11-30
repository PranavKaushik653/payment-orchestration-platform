import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Copy, ExternalLink, Link2, Loader2, PlusCircle } from 'lucide-react';
import { merchantApi } from '../../api/client';
import type { SessionResponse } from '../../types/api';
import { formatCurrency, generateOrderRef } from '../../utils/format';
import { useToast } from '../ToastContext';

interface QuickCreateCheckoutProps {
  onSessionCreated: (session: SessionResponse) => void;
}

export function QuickCreateCheckout({ onSessionCreated }: QuickCreateCheckoutProps) {
  const navigate = useNavigate();
  const { addToast } = useToast();

  const [amount, setAmount] = useState('1499.00');
  const [currency, setCurrency] = useState<'INR' | 'USD'>('INR');
  const [orderReference, setOrderReference] = useState(generateOrderRef);
  const [webhookUrl, setWebhookUrl] = useState('');
  const [creating, setCreating] = useState(false);
  const [createdSession, setCreatedSession] = useState<SessionResponse | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const num = parseFloat(amount);
    if (Number.isNaN(num) || num < 0.01) {
      addToast({ variant: 'error', title: 'Invalid amount', description: 'Amount must be at least 0.01' });
      return;
    }

    setCreating(true);
    try {
      const payload = {
        amount: num,
        currency,
        orderReference: orderReference.trim() || undefined,
        webhookUrl: webhookUrl.trim() || undefined,
      };
      const session = await merchantApi.createSession(payload);
      setCreatedSession(session);
      onSessionCreated(session);
      setOrderReference(generateOrderRef());
      addToast({
        variant: 'success',
        title: 'Checkout session generated',
        description: `${formatCurrency(session.amount, session.currency)} • ${session.sessionToken.slice(0, 18)}…`,
      });
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Failed to create checkout session',
        description: err instanceof Error ? err.message : 'Check request parameters.',
      });
    } finally {
      setCreating(false);
    }
  };

  const checkoutUrl = createdSession
    ? `${window.location.origin}/checkout/${createdSession.sessionToken}`
    : '';

  const copyLink = async () => {
    if (!checkoutUrl) return;
    try {
      await navigator.clipboard.writeText(checkoutUrl);
      addToast({ variant: 'info', title: 'Checkout link copied to clipboard' });
    } catch {
      addToast({ variant: 'error', title: 'Failed to copy link' });
    }
  };

  return (
    <section className="rounded-2xl border border-slate-200/90 bg-white p-5 shadow-card">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
            <Link2 className="h-4 w-4" />
          </div>
          <div>
            <h2 className="text-sm font-semibold text-slate-900">Quick Create Checkout Session</h2>
            <p className="text-xs text-slate-500">
              Generate a scoped <code className="font-mono text-slate-700">cs_test_</code> hosted payment link.
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setAmount('499.99')}
          className="rounded-full border border-amber-200 bg-amber-50 px-2.5 py-1 font-mono text-[11px] font-medium text-amber-800 hover:bg-amber-100"
        >
          Preset: 499.99 (.99 Failover)
        </button>
      </div>

      <form onSubmit={handleSubmit} className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-12">
        <div className="lg:col-span-2">
          <label className="block text-[11px] font-medium text-slate-600">Amount</label>
          <input
            type="number"
            step="0.01"
            min="0.01"
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
            required
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
        </div>

        <div className="lg:col-span-2">
          <label className="block text-[11px] font-medium text-slate-600">Currency</label>
          <select
            value={currency}
            onChange={(e) => setCurrency(e.target.value as 'INR' | 'USD')}
            className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          >
            <option value="INR">INR (₹)</option>
            <option value="USD">USD ($)</option>
          </select>
        </div>

        <div className="lg:col-span-2">
          <label className="block text-[11px] font-medium text-slate-600">Order Reference</label>
          <input
            type="text"
            value={orderReference}
            onChange={(e) => setOrderReference(e.target.value)}
            placeholder="ORD-1024"
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
        </div>

        <div className="lg:col-span-3">
          <label className="block text-[11px] font-medium text-slate-600">
            Custom Webhook URL <span className="text-slate-400">(optional)</span>
          </label>
          <input
            type="url"
            value={webhookUrl}
            onChange={(e) => setWebhookUrl(e.target.value)}
            placeholder="Default: Built-in Sandbox Sink"
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
        </div>

        <div className="flex items-end lg:col-span-3">
          <button
            type="submit"
            disabled={creating}
            className="flex w-full items-center justify-center gap-1.5 rounded-lg bg-navy-700 px-4 py-2 text-xs font-semibold text-white shadow-sm transition-colors hover:bg-navy-800 disabled:opacity-60"
          >
            {creating ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <PlusCircle className="h-3.5 w-3.5" />}
            Generate Checkout Session
          </button>
        </div>
      </form>

      {createdSession && (
        <div className="mt-4 flex flex-col justify-between gap-3 rounded-xl border border-indigo-200 bg-indigo-50/50 p-3.5 sm:flex-row sm:items-center">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <span className="rounded bg-indigo-100 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-indigo-800">
                SESSION READY
              </span>
              <span className="text-xs font-semibold text-slate-900">
                {formatCurrency(createdSession.amount, createdSession.currency)}
              </span>
              {createdSession.orderReference && (
                <span className="font-mono text-xs text-slate-500">• {createdSession.orderReference}</span>
              )}
            </div>
            <div className="mt-1 truncate font-mono text-xs text-slate-600">{createdSession.sessionToken}</div>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <button
              type="button"
              onClick={copyLink}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <Copy className="h-3.5 w-3.5" />
              Copy Link
            </button>
            <button
              type="button"
              onClick={() => navigate(`/checkout/${createdSession.sessionToken}`)}
              className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-indigo-700"
            >
              Open Hosted Checkout
              <ExternalLink className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
