import { useState } from 'react';
import { Copy, Repeat, Search, ShieldCheck, ChevronRight, Loader2 } from 'lucide-react';
import { merchantApi } from '../../api/client';
import type { PaymentMethod, PaymentResponse } from '../../types/api';
import {
  extractMerchantRawIdempotencyKey,
  formatCurrency,
  formatRelativeTime,
  PROVIDER_DISPLAY_NAMES,
} from '../../utils/format';
import { PaymentStatusBadge } from '../StatusBadge';
import { TableSkeleton } from '../Skeleton';
import { useToast } from '../ToastContext';

interface TransactionExplorerProps {
  payments: PaymentResponse[];
  loading: boolean;
  statusFilter: string;
  methodFilter: string;
  providerFilter: string;
  searchQuery: string;
  onStatusFilterChange: (v: string) => void;
  onMethodFilterChange: (v: string) => void;
  onProviderFilterChange: (v: string) => void;
  onSearchQueryChange: (v: string) => void;
  onSelectPayment: (p: PaymentResponse) => void;
}

function defaultReplayDetails(method: PaymentMethod): Record<string, string> {
  if (method === 'CARD') return { cardNumber: '4111111111111111' };
  if (method === 'UPI') return { upiId: 'success@upi' };
  return { walletId: 'paytm@wallet' };
}

export function TransactionExplorer({
  payments,
  loading,
  statusFilter,
  methodFilter,
  providerFilter,
  searchQuery,
  onStatusFilterChange,
  onMethodFilterChange,
  onProviderFilterChange,
  onSearchQueryChange,
  onSelectPayment,
}: TransactionExplorerProps) {
  const { addToast } = useToast();
  const [replayingId, setReplayingId] = useState<string | null>(null);
  const [replayedIds, setReplayedIds] = useState<Record<string, boolean>>({});

  const handleIdempotencyReplay = async (e: React.MouseEvent, p: PaymentResponse) => {
    e.stopPropagation();
    const rawKey = extractMerchantRawIdempotencyKey(p.idempotencyKey, p.merchantId || 'merch_demo_01');
    if (!rawKey) {
      addToast({ variant: 'error', title: 'No Idempotency-Key available on this record' });
      return;
    }

    setReplayingId(p.paymentId);
    try {
      const res = await merchantApi.chargeWithIdempotencyKey(rawKey, {
        amount: Number(p.amount),
        currency: p.currency,
        paymentMethod: p.paymentMethod,
        paymentDetails: defaultReplayDetails(p.paymentMethod),
        orderReference: p.orderReference,
      });

      if (res.replayed && res.paymentId === p.paymentId) {
        setReplayedIds((prev) => ({ ...prev, [p.paymentId]: true }));
        addToast({
          variant: 'success',
          title: 'IDEMPOTENT_REPLAY Verified',
          description: `Duplicate charge prevented! Returned existing paymentId ${res.paymentId.slice(0, 8)}… without invoking any PSP.`,
        });
      } else {
        addToast({
          variant: 'info',
          title: 'Idempotency check response',
          description: `Returned payment ${res.paymentId} (replayed: ${String(res.replayed)})`,
        });
      }
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Idempotency replay test failed',
        description: err instanceof Error ? err.message : 'Unable to replay request.',
      });
    } finally {
      setReplayingId(null);
    }
  };

  const copyId = async (e: React.MouseEvent, text: string) => {
    e.stopPropagation();
    try {
      await navigator.clipboard.writeText(text);
      addToast({ variant: 'info', title: 'Payment ID copied' });
    } catch {
      // ignore
    }
  };

  return (
    <section className="rounded-2xl border border-slate-200/90 bg-white shadow-card">
      <div className="border-b border-slate-200/80 p-5">
        <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
          <div>
            <h2 className="text-sm font-semibold text-slate-900">Live Transaction Explorer</h2>
            <p className="mt-0.5 text-xs text-slate-500">
              Click any row to inspect multi-attempt PSP trace, issue refunds, or verify Redis idempotency replay.
            </p>
          </div>
          <span className="font-mono text-xs text-slate-500">{payments.length} transactions</span>
        </div>

        {/* Filters */}
        <div className="mt-4 grid grid-cols-1 gap-2.5 sm:grid-cols-2 lg:grid-cols-12">
          <div className="relative lg:col-span-6">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-3.5 w-3.5 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => onSearchQueryChange(e.target.value)}
              placeholder="Search by Payment ID, Idempotency Key, or Order Ref…"
              className="w-full rounded-lg border border-slate-300 py-2 pl-8 pr-3 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
          </div>

          <div className="lg:col-span-2">
            <select
              value={statusFilter}
              onChange={(e) => onStatusFilterChange(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-800 focus:border-indigo-500 focus:outline-none"
            >
              <option value="ALL">All Statuses</option>
              <option value="SUCCEEDED">SUCCEEDED</option>
              <option value="PROCESSING">PROCESSING</option>
              <option value="FAILED">FAILED</option>
              <option value="PARTIAL_REFUNDED">PARTIAL_REFUNDED</option>
              <option value="REFUNDED">REFUNDED</option>
            </select>
          </div>

          <div className="lg:col-span-2">
            <select
              value={methodFilter}
              onChange={(e) => onMethodFilterChange(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-800 focus:border-indigo-500 focus:outline-none"
            >
              <option value="ALL">All Methods</option>
              <option value="CARD">CARD</option>
              <option value="UPI">UPI</option>
              <option value="WALLET">WALLET</option>
            </select>
          </div>

          <div className="lg:col-span-2">
            <select
              value={providerFilter}
              onChange={(e) => onProviderFilterChange(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-800 focus:border-indigo-500 focus:outline-none"
            >
              <option value="ALL">All Providers</option>
              <option value="DIRECT_CARD_GATEWAY">Direct-Card-Gateway</option>
              <option value="RAZORPAY_SIM">Razorpay-Sim</option>
              <option value="CASHFREE_SIM">Cashfree-Sim</option>
            </select>
          </div>
        </div>
      </div>

      {/* Table */}
      {loading && payments.length === 0 ? (
        <TableSkeleton rows={5} />
      ) : payments.length === 0 ? (
        <div className="p-10 text-center">
          <p className="text-sm font-medium text-slate-700">No transactions match your filters</p>
          <p className="mt-1 text-xs text-slate-500">
            Generate a checkout session above and complete a payment to inspect live execution traces.
          </p>
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50/70 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <th className="px-4 py-3">Payment / Order</th>
                <th className="px-4 py-3">Amount</th>
                <th className="px-4 py-3">Method</th>
                <th className="px-4 py-3">Provider</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Idempotency Test</th>
                <th className="px-4 py-3 text-right">Created</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {payments.map((p) => {
                const isCompleted = p.status !== 'PENDING' && p.status !== 'PROCESSING';
                const hasReplayBadge = replayedIds[p.paymentId] || p.replayed;
                const isReplaying = replayingId === p.paymentId;

                return (
                  <tr
                    key={p.paymentId}
                    onClick={() => onSelectPayment(p)}
                    className="group cursor-pointer transition-colors hover:bg-slate-50/90"
                  >
                    <td className="px-4 py-3.5">
                      <div className="flex items-center gap-1.5">
                        <span className="font-mono font-medium text-slate-900">
                          {p.paymentId.slice(0, 8)}…
                        </span>
                        <button
                          type="button"
                          onClick={(e) => copyId(e, p.paymentId)}
                          title="Copy full Payment ID"
                          className="rounded p-0.5 text-slate-400 opacity-0 transition-opacity hover:bg-slate-200 hover:text-slate-700 group-hover:opacity-100"
                        >
                          <Copy className="h-3 w-3" />
                        </button>
                      </div>
                      <div className="mt-0.5 font-mono text-[11px] text-slate-500">
                        {p.orderReference || '—'}
                      </div>
                    </td>

                    <td className="px-4 py-3.5">
                      <div className="font-mono font-semibold text-slate-900">
                        {formatCurrency(p.amount, p.currency)}
                      </div>
                      {Number(p.refundedAmount) > 0 && (
                        <div className="font-mono text-[10px] text-indigo-600">
                          -{formatCurrency(p.refundedAmount, p.currency)}
                        </div>
                      )}
                    </td>

                    <td className="px-4 py-3.5">
                      <span className="rounded-md bg-slate-100 px-2 py-0.5 font-mono text-[11px] font-medium text-slate-700">
                        {p.paymentMethod}
                      </span>
                    </td>

                    <td className="px-4 py-3.5 text-slate-700">
                      {p.assignedProvider ? (
                        <span className="font-medium">{PROVIDER_DISPLAY_NAMES[p.assignedProvider]}</span>
                      ) : (
                        <span className="text-slate-400">—</span>
                      )}
                    </td>

                    <td className="px-4 py-3.5">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <PaymentStatusBadge status={p.status} />
                        {hasReplayBadge && (
                          <span className="inline-flex items-center gap-1 rounded-full border border-emerald-300 bg-emerald-50 px-2 py-0.5 font-mono text-[10px] font-semibold text-emerald-700">
                            <ShieldCheck className="h-3 w-3" />
                            IDEMPOTENT_REPLAY
                          </span>
                        )}
                      </div>
                    </td>

                    <td className="px-4 py-3.5">
                      {isCompleted && p.idempotencyKey ? (
                        <button
                          type="button"
                          disabled={isReplaying}
                          onClick={(e) => handleIdempotencyReplay(e, p)}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-medium text-slate-700 shadow-2xs transition-colors hover:border-indigo-300 hover:bg-indigo-50 hover:text-indigo-700 disabled:opacity-50"
                        >
                          {isReplaying ? (
                            <Loader2 className="h-3 w-3 animate-spin" />
                          ) : (
                            <Repeat className="h-3 w-3" />
                          )}
                          Test Idempotency Replay
                        </button>
                      ) : (
                        <span className="text-[11px] text-slate-400">—</span>
                      )}
                    </td>

                    <td className="px-4 py-3.5 text-right">
                      <div className="inline-flex items-center gap-1 font-mono text-[11px] text-slate-500">
                        {formatRelativeTime(p.createdAt)}
                        <ChevronRight className="h-3.5 w-3.5 text-slate-300 group-hover:text-slate-600" />
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
