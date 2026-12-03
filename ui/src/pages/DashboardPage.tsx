import { useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AlertCircle } from 'lucide-react';
import { consoleApi, merchantApi } from '../api/client';
import type {
  MetricsSummary,
  PaymentResponse,
  ProviderSummary,
  RoutingRulesMap,
  SessionResponse,
  WebhookDeliveryResponse,
} from '../types/api';
import { KpiHealthHeader } from '../components/dashboard/KpiHealthHeader';
import { QuickCreateCheckout } from '../components/dashboard/QuickCreateCheckout';
import { PspChaosStrip } from '../components/dashboard/PspChaosStrip';
import { TransactionExplorer } from '../components/dashboard/TransactionExplorer';
import { WebhookFeed } from '../components/dashboard/WebhookFeed';
import { TraceDrawer } from '../components/TraceDrawer';
import { useToast } from '../components/ToastContext';

interface DashboardPageProps {
  onSessionCreated: (token: string) => void;
}

export function DashboardPage({ onSessionCreated }: DashboardPageProps) {
  const [searchParams, setSearchParams] = useSearchParams();
  const { addToast } = useToast();

  const [metrics, setMetrics] = useState<MetricsSummary | null>(null);
  const [providers, setProviders] = useState<ProviderSummary[]>([]);
  const [routingRules, setRoutingRules] = useState<RoutingRulesMap | null>(null);
  const [payments, setPayments] = useState<PaymentResponse[]>([]);
  const [webhooks, setWebhooks] = useState<WebhookDeliveryResponse[]>([]);

  const [loading, setLoading] = useState(true);
  const [connectionError, setConnectionError] = useState<string | null>(null);
  const [livePolling, setLivePolling] = useState(true);

  const [statusFilter, setStatusFilter] = useState('ALL');
  const [methodFilter, setMethodFilter] = useState('ALL');
  const [providerFilter, setProviderFilter] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');

  const [selectedPayment, setSelectedPayment] = useState<PaymentResponse | null>(null);

  const seenWebhookIdsRef = useRef<Set<string> | null>(null);

  const fetchAll = useCallback(
    async (silent = false) => {
      if (!silent) setLoading(true);
      try {
        const [m, p, r, txns, wh] = await Promise.all([
          consoleApi.getMetricsSummary(),
          consoleApi.getProviders(),
          consoleApi.getRoutingRules(),
          merchantApi.listPayments({
            status: statusFilter,
            paymentMethod: methodFilter,
            provider: providerFilter,
            q: debouncedQuery,
          }),
          consoleApi.getWebhooks(),
        ]);

        setMetrics(m);
        setProviders(p);
        setRoutingRules(r);
        setPayments(txns);
        setWebhooks(wh);
        setConnectionError(null);

        // Keep open drawer payment in sync with latest server state
        setSelectedPayment((prev) => {
          if (!prev) return null;
          return txns.find((t) => t.paymentId === prev.paymentId) || prev;
        });

        // Notify user via toast when a new webhook arrives after initial load
        if (seenWebhookIdsRef.current === null) {
          seenWebhookIdsRef.current = new Set(wh.map((w) => w.id));
        } else {
          const seen = seenWebhookIdsRef.current;
          const newlyArrived = wh.filter((w) => !seen.has(w.id));
          newlyArrived.forEach((w) => seen.add(w.id));
          if (newlyArrived.length > 0) {
            const latest = newlyArrived[0];
            addToast({
              variant: 'webhook',
              title: `Webhook arrived: ${latest.eventType}`,
              description: `${latest.status} (${latest.httpStatus ?? 'pending'}) → ${latest.targetUrl}`,
            });
          }
        }
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Unable to reach backend API.';
        setConnectionError(msg);
      } finally {
        if (!silent) setLoading(false);
      }
    },
    [statusFilter, methodFilter, providerFilter, debouncedQuery, addToast],
  );

  // Debounce the search box (300 ms) so typing doesn't fire a request per keystroke
  useEffect(() => {
    const t = window.setTimeout(() => setDebouncedQuery(searchQuery), 300);
    return () => window.clearTimeout(t);
  }, [searchQuery]);

  // Initial + filter-driven fetch
  useEffect(() => {
    fetchAll(false);
  }, [fetchAll]);

  // Auto-refresh polling every 5s
  useEffect(() => {
    if (!livePolling) return;
    const timer = window.setInterval(() => {
      fetchAll(true);
    }, 5000);
    return () => window.clearInterval(timer);
  }, [livePolling, fetchAll]);

  // Handle ?inspect=<paymentId> deep link from Hosted Checkout
  useEffect(() => {
    const inspectId = searchParams.get('inspect');
    if (!inspectId) return;

    const existing = payments.find((p) => p.paymentId === inspectId);
    if (existing) {
      setSelectedPayment(existing);
    } else {
      merchantApi
        .getPayment(inspectId)
        .then((p) => setSelectedPayment(p))
        .catch(() => {
          // ignore if not found
        });
    }
  }, [searchParams, payments]);

  const handleCloseDrawer = () => {
    setSelectedPayment(null);
    if (searchParams.has('inspect')) {
      const next = new URLSearchParams(searchParams);
      next.delete('inspect');
      setSearchParams(next, { replace: true });
    }
  };

  const handleSessionCreated = (session: SessionResponse) => {
    onSessionCreated(session.sessionToken);
  };

  const handlePaymentUpdated = (updated: PaymentResponse) => {
    setSelectedPayment(updated);
    setPayments((prev) => prev.map((p) => (p.paymentId === updated.paymentId ? updated : p)));
    fetchAll(true);
  };

  const handleDeliveryReplayed = (updated: WebhookDeliveryResponse) => {
    setWebhooks((prev) => prev.map((w) => (w.id === updated.id ? updated : w)));
  };

  return (
    <main className="mx-auto max-w-7xl space-y-6 px-4 py-6 sm:px-6">
      {connectionError && (
        <div className="flex items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-xs text-rose-800">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
          <div className="flex-1">
            <div className="font-semibold">Backend Connection Warning</div>
            <div className="mt-0.5">{connectionError}</div>
          </div>
          <button
            type="button"
            onClick={() => fetchAll(false)}
            className="rounded-lg border border-rose-200 bg-white px-3 py-1 font-medium text-rose-700 hover:bg-rose-100"
          >
            Retry
          </button>
        </div>
      )}

      {/* 3. KPI & System Health Header */}
      <KpiHealthHeader
        metrics={metrics}
        loading={loading}
        livePolling={livePolling}
        onToggleLivePolling={() => setLivePolling((p) => !p)}
        onRefresh={() => fetchAll(false)}
      />

      {/* 1. Quick Create Checkout Bar */}
      <QuickCreateCheckout onSessionCreated={handleSessionCreated} />

      {/* 2. PSP Health, Routing & Chaos Control Strip */}
      <PspChaosStrip
        providers={providers}
        routingRules={routingRules}
        loading={loading}
        onProvidersChanged={setProviders}
        onRoutingChanged={setRoutingRules}
      />

      {/* 4. Live Transaction Explorer */}
      <TransactionExplorer
        payments={payments}
        loading={loading}
        statusFilter={statusFilter}
        methodFilter={methodFilter}
        providerFilter={providerFilter}
        searchQuery={searchQuery}
        onStatusFilterChange={setStatusFilter}
        onMethodFilterChange={setMethodFilter}
        onProviderFilterChange={setProviderFilter}
        onSearchQueryChange={setSearchQuery}
        onSelectPayment={(p) => setSelectedPayment(p)}
      />

      {/* 5. Live Webhook Notification Feed */}
      <WebhookFeed
        deliveries={webhooks}
        loading={loading}
        onDeliveryReplayed={handleDeliveryReplayed}
      />

      {/* Slide-Over Attempt Trace Drawer */}
      <TraceDrawer
        payment={selectedPayment}
        onClose={handleCloseDrawer}
        onPaymentUpdated={handlePaymentUpdated}
      />
    </main>
  );
}
