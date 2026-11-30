import { Activity, ArrowRightLeft, Gauge, IndianRupee, RefreshCw } from 'lucide-react';
import type { MetricsSummary } from '../../types/api';
import { formatCurrency } from '../../utils/format';
import { InfraPill } from '../StatusBadge';
import { KpiSkeletonGrid } from '../Skeleton';

interface KpiHealthHeaderProps {
  metrics: MetricsSummary | null;
  loading: boolean;
  livePolling: boolean;
  onToggleLivePolling: () => void;
  onRefresh: () => void;
}

export function KpiHealthHeader({
  metrics,
  loading,
  livePolling,
  onToggleLivePolling,
  onRefresh,
}: KpiHealthHeaderProps) {
  const volumeEntries = metrics ? Object.entries(metrics.totalVolumeByCurrency || {}) : [];
  const primaryVolume =
    volumeEntries.length === 0
      ? '₹0.00'
      : volumeEntries.map(([cur, val]) => formatCurrency(val, cur)).join(' + ');

  const authRate =
    metrics && metrics.successRate !== null && metrics.successRate !== undefined
      ? `${(metrics.successRate * 100).toFixed(1)}%`
      : '—';

  return (
    <section className="space-y-4">
      {/* Header & Infra Health Pills */}
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-slate-900">
            Orchestrator Observability Console
          </h1>
          <p className="mt-0.5 text-xs text-slate-500">
            Control plane for gateway routing, chaos injection, idempotency verification &amp; Kafka webhooks.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {metrics?.connectivity && (
            <>
              <InfraPill label="PostgreSQL" status={metrics.connectivity.postgres} />
              <InfraPill label="Redis Idempotency" status={metrics.connectivity.redis} />
              <InfraPill label="Kafka Event Bus" status={metrics.connectivity.kafka} />
            </>
          )}
          <button
            type="button"
            onClick={onToggleLivePolling}
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium transition-colors ${
              livePolling
                ? 'border-indigo-200 bg-indigo-50 text-indigo-700'
                : 'border-slate-200 bg-white text-slate-600'
            }`}
          >
            <span
              className={`h-1.5 w-1.5 rounded-full ${
                livePolling ? 'animate-pulse bg-indigo-600' : 'bg-slate-400'
              }`}
            />
            {livePolling ? 'Live 3s' : 'Paused'}
          </button>
          <button
            type="button"
            onClick={onRefresh}
            title="Refresh console data"
            className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-600 hover:bg-slate-50 hover:text-slate-900"
          >
            <RefreshCw className="h-3 w-3" />
            Refresh
          </button>
        </div>
      </div>

      {/* 4 KPI Cards */}
      {loading && !metrics ? (
        <KpiSkeletonGrid />
      ) : (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div className="rounded-xl border border-slate-200/90 bg-white p-5 shadow-card">
            <div className="flex items-center justify-between text-xs font-medium text-slate-500">
              <span>Authorization Rate</span>
              <Activity className="h-4 w-4 text-emerald-600" />
            </div>
            <div className="mt-2 font-mono text-2xl font-bold tracking-tight text-slate-900">
              {authRate}
            </div>
            <div className="mt-1 text-xs text-slate-500">
              Across {metrics?.totalPayments ?? 0} total sandbox payments
            </div>
          </div>

          <div className="rounded-xl border border-slate-200/90 bg-white p-5 shadow-card">
            <div className="flex items-center justify-between text-xs font-medium text-slate-500">
              <span>Total Sandbox Volume</span>
              <IndianRupee className="h-4 w-4 text-indigo-600" />
            </div>
            <div className="mt-2 truncate font-mono text-xl font-bold tracking-tight text-slate-900" title={primaryVolume}>
              {primaryVolume}
            </div>
            <div className="mt-1 text-xs text-slate-500">Captured &amp; settled volume</div>
          </div>

          <div className="rounded-xl border border-slate-200/90 bg-white p-5 shadow-card">
            <div className="flex items-center justify-between text-xs font-medium text-slate-500">
              <span>Failover Recoveries</span>
              <ArrowRightLeft className="h-4 w-4 text-amber-600" />
            </div>
            <div className="mt-2 font-mono text-2xl font-bold tracking-tight text-slate-900">
              {metrics?.failoverCount ?? 0}
            </div>
            <div className="mt-1 text-xs text-slate-500">Automatic secondary PSP routes</div>
          </div>

          <div className="rounded-xl border border-slate-200/90 bg-white p-5 shadow-card">
            <div className="flex items-center justify-between text-xs font-medium text-slate-500">
              <span>p95 Latency</span>
              <Gauge className="h-4 w-4 text-slate-600" />
            </div>
            <div className="mt-2 font-mono text-2xl font-bold tracking-tight text-slate-900">
              {metrics?.p95LatencyMs !== null && metrics?.p95LatencyMs !== undefined
                ? `${metrics.p95LatencyMs} ms`
                : '—'}
            </div>
            <div className="mt-1 text-xs text-slate-500">95th percentile PSP call duration</div>
          </div>
        </div>
      )}
    </section>
  );
}
