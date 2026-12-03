import { useState } from 'react';
import { ChevronDown, ChevronRight, Copy, Loader2, RefreshCw, Webhook } from 'lucide-react';
import { consoleApi } from '../../api/client';
import type { WebhookDeliveryResponse } from '../../types/api';
import { formatRelativeTime, safePrettyJson } from '../../utils/format';
import { DeliveryStatusBadge } from '../StatusBadge';
import { useToast } from '../ToastContext';
import { TableSkeleton } from '../Skeleton';

interface WebhookFeedProps {
  deliveries: WebhookDeliveryResponse[];
  loading: boolean;
  onDeliveryReplayed: (updated: WebhookDeliveryResponse) => void;
}

export function WebhookFeed({ deliveries, loading, onDeliveryReplayed }: WebhookFeedProps) {
  const { addToast } = useToast();
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [replayingId, setReplayingId] = useState<string | null>(null);

  const handleReplay = async (d: WebhookDeliveryResponse) => {
    setReplayingId(d.id);
    try {
      const updated = await consoleApi.replayWebhook(d.id);
      onDeliveryReplayed(updated);
      addToast({
        variant: updated.status === 'DELIVERED' ? 'success' : 'error',
        title: `Webhook replayed (${updated.eventType})`,
        description: `Attempt #${updated.attemptCount} → HTTP ${updated.httpStatus ?? 'ERR'}`,
      });
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Webhook replay failed',
        description: err instanceof Error ? err.message : 'Unable to replay webhook.',
      });
    } finally {
      setReplayingId(null);
    }
  };

  const copySignature = async (sig: string) => {
    try {
      await navigator.clipboard.writeText(sig);
      addToast({ variant: 'info', title: 'X-Webhook-Signature copied' });
    } catch {
      // ignore
    }
  };

  return (
    <section className="rounded-2xl border border-slate-200/90 bg-white shadow-card">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200/80 p-5">
        <div className="flex items-center gap-2">
          <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
            <Webhook className="h-4 w-4" />
          </div>
          <div>
            <h2 className="text-sm font-semibold text-slate-900">
              Live Webhook Notification Feed <span className="font-normal text-slate-500">(Kafka Consumer Log)</span>
            </h2>
            <p className="text-xs text-slate-500">
              Signed HMAC-SHA256 outbound events delivered to merchant sinks or custom endpoints.
            </p>
          </div>
        </div>
        <span className="font-mono text-xs text-slate-500">{deliveries.length} events</span>
      </div>

      {loading && deliveries.length === 0 ? (
        <TableSkeleton rows={4} />
      ) : deliveries.length === 0 ? (
        <div className="p-8 text-center text-xs text-slate-500">
          No webhook deliveries yet. Execute a checkout payment to see live signed Kafka webhook events here.
        </div>
      ) : (
        <div className="divide-y divide-slate-100">
          {deliveries.map((d) => {
            const expanded = expandedId === d.id;
            const replaying = replayingId === d.id;

            return (
              <div key={d.id} className="p-4 transition-colors hover:bg-slate-50/60">
                <div className="flex flex-col justify-between gap-3 lg:flex-row lg:items-center">
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        onClick={() => setExpandedId(expanded ? null : d.id)}
                        className="inline-flex items-center gap-1 rounded bg-slate-100 px-1.5 py-0.5 text-slate-600 hover:bg-slate-200"
                      >
                        {expanded ? <ChevronDown className="h-3.5 w-3.5" /> : <ChevronRight className="h-3.5 w-3.5" />}
                        <span className="font-mono text-[10px] font-medium">JSON</span>
                      </button>

                      <span
                        className={`rounded-md px-2 py-0.5 font-mono text-[11px] font-semibold ${
                          d.eventType.includes('succeeded')
                            ? 'bg-emerald-50 text-emerald-700 ring-1 ring-inset ring-emerald-200'
                            : d.eventType.includes('failed')
                              ? 'bg-rose-50 text-rose-700 ring-1 ring-inset ring-rose-200'
                              : d.eventType.includes('processing')
                                ? 'bg-amber-50 text-amber-700 ring-1 ring-inset ring-amber-200'
                                : 'bg-indigo-50 text-indigo-700 ring-1 ring-inset ring-indigo-200'
                        }`}
                      >
                        {d.eventType}
                      </span>

                      <DeliveryStatusBadge status={d.status} httpStatus={d.httpStatus} />

                      <span className="font-mono text-[11px] text-slate-500">
                        attempts: {d.attemptCount}
                      </span>

                      <span className="font-mono text-[11px] text-slate-400">
                        • {formatRelativeTime(d.deliveredAt || d.createdAt)}
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-[11px] text-slate-600">
                      <span className="truncate font-mono">
                        <span className="text-slate-400">URL:</span> {d.targetUrl}
                      </span>
                      {d.signature && (
                        <button
                          type="button"
                          onClick={() => copySignature(d.signature!)}
                          className="inline-flex items-center gap-1 font-mono text-slate-600 hover:text-indigo-600"
                          title="Copy X-Webhook-Signature"
                        >
                          <span className="text-slate-400">X-Webhook-Signature:</span>
                          <span>{d.signature.slice(0, 22)}…</span>
                          <Copy className="h-3 w-3" />
                        </button>
                      )}
                    </div>

                    {d.lastError && (
                      <div className="font-mono text-[11px] text-rose-600">Error: {d.lastError}</div>
                    )}
                  </div>

                  <div className="flex shrink-0 items-center gap-2">
                    <button
                      type="button"
                      disabled={replaying}
                      onClick={() => handleReplay(d)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                    >
                      {replaying ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <RefreshCw className="h-3.5 w-3.5" />
                      )}
                      Replay Webhook
                    </button>
                  </div>
                </div>

                {expanded && (
                  <div className="mt-3">
                    {d.signature && (
                      <div className="mb-1.5 break-all rounded-lg bg-slate-100 px-3 py-1.5 font-mono text-[11px] text-slate-700">
                        <span className="font-semibold text-slate-900">X-Webhook-Signature:</span> {d.signature}
                      </div>
                    )}
                    <pre className="max-h-60 overflow-auto rounded-xl bg-slate-900 p-3.5 font-mono text-[11px] leading-relaxed text-slate-100">
                      {safePrettyJson(d.payload)}
                    </pre>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
