import { useEffect, useState } from 'react';
import {
  X,
  ArrowDown,
  Clock,
  CheckCircle2,
  AlertTriangle,
  Copy,
  RotateCcw,
  Code2,
  Loader2,
} from 'lucide-react';
import { consoleApi, merchantApi } from '../api/client';
import type { AttemptResponse, PaymentResponse } from '../types/api';
import {
  formatCurrency,
  formatTimestamp,
  PROVIDER_DISPLAY_NAMES,
  safePrettyJson,
} from '../utils/format';
import { AttemptStatusBadge, PaymentStatusBadge } from './StatusBadge';
import { useToast } from './ToastContext';
import { SkeletonBlock } from './Skeleton';

interface TraceDrawerProps {
  payment: PaymentResponse | null;
  onClose: () => void;
  onPaymentUpdated: (updated: PaymentResponse) => void;
}

export function TraceDrawer({ payment, onClose, onPaymentUpdated }: TraceDrawerProps) {
  const { addToast } = useToast();
  const [attempts, setAttempts] = useState<AttemptResponse[]>([]);
  const [loadingAttempts, setLoadingAttempts] = useState(false);
  const [refundAmount, setRefundAmount] = useState('');
  const [refunding, setRefunding] = useState(false);
  const [jsonTab, setJsonTab] = useState<'payment' | 'attempts'>('payment');

  useEffect(() => {
    if (!payment) return;
    setRefundAmount('');
    setLoadingAttempts(true);
    consoleApi
      .getPaymentAttempts(payment.paymentId)
      .then(setAttempts)
      .catch((err) => {
        addToast({
          variant: 'error',
          title: 'Failed to load attempt trace',
          description: err.message,
        });
      })
      .finally(() => setLoadingAttempts(false));
  }, [payment?.paymentId, payment?.status, addToast]);

  if (!payment) return null;

  const remainingRefundable = Math.max(0, Number(payment.amount) - Number(payment.refundedAmount || 0));
  const canRefund =
    (payment.status === 'SUCCEEDED' || payment.status === 'PARTIAL_REFUNDED') && remainingRefundable > 0;

  const handleCopy = async (text: string, label: string) => {
    try {
      await navigator.clipboard.writeText(text);
      addToast({ variant: 'info', title: `${label} copied to clipboard` });
    } catch {
      addToast({ variant: 'error', title: 'Unable to copy to clipboard' });
    }
  };

  const handleRefund = async (fullRefund: boolean) => {
    setRefunding(true);
    try {
      const parsed = fullRefund || !refundAmount.trim() ? undefined : parseFloat(refundAmount);
      if (parsed !== undefined && (Number.isNaN(parsed) || parsed <= 0 || parsed > remainingRefundable)) {
        addToast({
          variant: 'error',
          title: 'Invalid refund amount',
          description: `Enter an amount between 0.01 and ${remainingRefundable.toFixed(2)}.`,
        });
        setRefunding(false);
        return;
      }
      const updated = await merchantApi.refundPayment(payment.paymentId, parsed);
      onPaymentUpdated(updated);
      setRefundAmount('');
      addToast({
        variant: 'success',
        title: `Refund processed (${updated.status})`,
        description: `Refunded total: ${formatCurrency(updated.refundedAmount, updated.currency)}`,
      });
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Refund failed',
        description: err instanceof Error ? err.message : 'Unable to issue refund',
      });
    } finally {
      setRefunding(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-slate-900/40 backdrop-blur-[1px]">
      <div className="flex h-full w-full max-w-2xl flex-col bg-white shadow-2xl">
        {/* Drawer Header */}
        <div className="flex items-start justify-between border-b border-slate-200 px-6 py-4">
          <div className="min-w-0">
            <div className="flex items-center gap-2.5">
              <h2 className="text-base font-semibold text-slate-900">Transaction Attempt Trace</h2>
              <PaymentStatusBadge status={payment.status} />
            </div>
            <div className="mt-1.5 flex flex-wrap items-center gap-2 text-xs text-slate-500">
              <button
                type="button"
                onClick={() => handleCopy(payment.paymentId, 'Payment ID')}
                className="inline-flex items-center gap-1 rounded bg-slate-100 px-2 py-0.5 font-mono text-[11px] text-slate-700 hover:bg-slate-200"
              >
                {payment.paymentId}
                <Copy className="h-3 w-3" />
              </button>
              {payment.orderReference && (
                <span className="font-mono text-[11px] text-slate-500">• {payment.orderReference}</span>
              )}
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            aria-label="Close drawer"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Scrollable Content */}
        <div className="flex-1 space-y-6 overflow-y-auto p-6">
          {/* Summary Grid */}
          <div className="grid grid-cols-2 gap-3 rounded-xl border border-slate-200 bg-slate-50/70 p-4 sm:grid-cols-3">
            <div>
              <div className="text-[11px] font-medium uppercase tracking-wider text-slate-500">Amount</div>
              <div className="mt-1 text-base font-bold text-slate-900">
                {formatCurrency(payment.amount, payment.currency)}
              </div>
              {Number(payment.refundedAmount) > 0 && (
                <div className="mt-0.5 font-mono text-[11px] text-indigo-600">
                  Refunded: {formatCurrency(payment.refundedAmount, payment.currency)}
                </div>
              )}
            </div>
            <div>
              <div className="text-[11px] font-medium uppercase tracking-wider text-slate-500">Method / PSP</div>
              <div className="mt-1 font-mono text-xs font-semibold text-slate-800">{payment.paymentMethod}</div>
              <div className="mt-0.5 text-xs text-slate-600">
                {payment.assignedProvider ? PROVIDER_DISPLAY_NAMES[payment.assignedProvider] : 'No PSP assigned'}
              </div>
            </div>
            <div className="col-span-2 sm:col-span-1">
              <div className="text-[11px] font-medium uppercase tracking-wider text-slate-500">Created</div>
              <div className="mt-1 font-mono text-xs text-slate-700">{formatTimestamp(payment.createdAt)}</div>
              {payment.providerTransactionId && (
                <div className="mt-0.5 truncate font-mono text-[11px] text-slate-500">
                  PSP Ref: {payment.providerTransactionId}
                </div>
              )}
            </div>
            {payment.idempotencyKey && (
              <div className="col-span-2 border-t border-slate-200/80 pt-2.5 sm:col-span-3">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-[11px] font-medium uppercase tracking-wider text-slate-500">
                    Scoped Idempotency Key
                  </span>
                  <button
                    type="button"
                    onClick={() => handleCopy(payment.idempotencyKey!, 'Idempotency Key')}
                    className="inline-flex items-center gap-1 text-[11px] font-medium text-indigo-600 hover:text-indigo-700"
                  >
                    <Copy className="h-3 w-3" /> Copy
                  </button>
                </div>
                <div className="mt-1 break-all font-mono text-xs text-slate-700">{payment.idempotencyKey}</div>
              </div>
            )}
          </div>

          {payment.errorCode && (
            <div className="flex items-start gap-2.5 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
              <div>
                <span className="font-mono font-semibold">{payment.errorCode}</span>
                {payment.failureReason && <span className="ml-1.5">— {payment.failureReason}</span>}
              </div>
            </div>
          )}

          {/* Step-by-Step Attempt Timeline */}
          <div>
            <div className="mb-3 flex items-center justify-between">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Orchestrator Attempt Timeline
              </h3>
              <span className="font-mono text-[11px] text-slate-500">
                {attempts.length} {attempts.length === 1 ? 'attempt' : 'attempts'}
              </span>
            </div>

            {loadingAttempts ? (
              <div className="space-y-3">
                <SkeletonBlock className="h-20 w-full" />
                <SkeletonBlock className="h-20 w-full" />
              </div>
            ) : attempts.length === 0 ? (
              <div className="rounded-xl border border-dashed border-slate-200 p-4 text-center text-xs text-slate-500">
                No provider attempts recorded for this payment.
              </div>
            ) : (
              <div className="space-y-2">
                {attempts.map((a, idx) => {
                  const isSuccess = a.status === 'SUCCEEDED';
                  return (
                    <div key={a.attemptNumber}>
                      {idx > 0 && (
                        <div className="my-1.5 flex items-center gap-2 pl-4 text-[11px] text-amber-700">
                          <ArrowDown className="h-3.5 w-3.5 text-amber-500" />
                          <span className="rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 font-mono text-[11px]">
                            {a.fallbackReason || 'Automatic Failover'}
                          </span>
                        </div>
                      )}
                      <div
                        className={`rounded-xl border p-4 transition-colors ${
                          isSuccess
                            ? 'border-emerald-200 bg-emerald-50/30'
                            : 'border-slate-200 bg-white'
                        }`}
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div className="flex items-center gap-2.5">
                            <span className="flex h-6 w-6 items-center justify-center rounded-full bg-navy-700 font-mono text-[11px] font-semibold text-white">
                              {a.attemptNumber}
                            </span>
                            <div>
                              <div className="text-sm font-semibold text-slate-900">
                                {PROVIDER_DISPLAY_NAMES[a.providerName] || a.providerName}
                              </div>
                              <div className="font-mono text-[10px] text-slate-500">{a.providerName}</div>
                            </div>
                          </div>
                          <div className="flex items-center gap-2">
                            <AttemptStatusBadge status={a.status} />
                            <span className="inline-flex items-center gap-1 rounded bg-slate-100 px-2 py-0.5 font-mono text-[11px] font-medium text-slate-700">
                              <Clock className="h-3 w-3 text-slate-400" />
                              {a.latencyMs}ms
                            </span>
                          </div>
                        </div>
                        <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2 text-[11px] text-slate-500">
                          <span>
                            {a.errorCode ? (
                              <span className="font-mono text-rose-600">Error: {a.errorCode}</span>
                            ) : (
                              <span className="inline-flex items-center gap-1 text-emerald-700">
                                <CheckCircle2 className="h-3 w-3" /> Gateway accepted request
                              </span>
                            )}
                          </span>
                          <span className="font-mono">{formatTimestamp(a.createdAt)}</span>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Refund Action Section */}
          {canRefund && (
            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4">
              <div className="flex items-center justify-between">
                <div>
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-700">
                    Refund Execution
                  </h3>
                  <p className="mt-0.5 text-xs text-slate-500">
                    Remaining refundable balance:{' '}
                    <span className="font-mono font-semibold text-slate-900">
                      {formatCurrency(remainingRefundable, payment.currency)}
                    </span>
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setRefundAmount((remainingRefundable / 2).toFixed(2))}
                  className="rounded-md border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-medium text-slate-600 hover:bg-slate-50"
                >
                  50% Partial
                </button>
              </div>
              <div className="mt-3 flex flex-wrap items-center gap-2">
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  max={remainingRefundable}
                  value={refundAmount}
                  onChange={(e) => setRefundAmount(e.target.value)}
                  placeholder={`Partial amount (or leave blank for full ${remainingRefundable.toFixed(2)})`}
                  className="min-w-[200px] flex-1 rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-xs text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
                <button
                  type="button"
                  disabled={refunding}
                  onClick={() => handleRefund(false)}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-navy-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-navy-800 disabled:opacity-50"
                >
                  {refunding ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <RotateCcw className="h-3.5 w-3.5" />}
                  {refundAmount.trim() ? 'Issue Partial Refund' : 'Issue Full Refund'}
                </button>
              </div>
            </div>
          )}

          {/* Raw JSON Request/Response Inspector */}
          <div>
            <div className="mb-2 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Code2 className="h-4 w-4 text-slate-500" />
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  Raw JSON Inspector
                </h3>
              </div>
              <div className="flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-100 p-0.5">
                <button
                  type="button"
                  onClick={() => setJsonTab('payment')}
                  className={`rounded-md px-2.5 py-1 text-[11px] font-medium ${
                    jsonTab === 'payment' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  Payment Object
                </button>
                <button
                  type="button"
                  onClick={() => setJsonTab('attempts')}
                  className={`rounded-md px-2.5 py-1 text-[11px] font-medium ${
                    jsonTab === 'attempts' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  Attempt Trace
                </button>
              </div>
            </div>
            <div className="relative">
              <button
                type="button"
                onClick={() =>
                  handleCopy(safePrettyJson(jsonTab === 'payment' ? payment : attempts), 'JSON payload')
                }
                className="absolute right-3 top-3 rounded-md bg-slate-800 px-2 py-1 font-mono text-[10px] text-slate-200 hover:bg-slate-700"
              >
                Copy JSON
              </button>
              <pre className="max-h-72 overflow-auto rounded-xl bg-slate-900 p-4 font-mono text-[11px] leading-relaxed text-slate-100">
                {safePrettyJson(jsonTab === 'payment' ? payment : attempts)}
              </pre>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
