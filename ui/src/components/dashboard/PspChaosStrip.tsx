import { useState } from 'react';
import { ArrowDown, ArrowUp, GitBranch, ServerCrash, SlidersHorizontal, X } from 'lucide-react';
import { consoleApi } from '../../api/client';
import type {
  PaymentMethod,
  ProviderHealthStatus,
  ProviderName,
  ProviderSummary,
  RoutingRulesMap,
} from '../../types/api';
import { PROVIDER_DISPLAY_NAMES, PROVIDER_SUBTITLES } from '../../utils/format';
import { CircuitBreakerBadge, ProviderHealthBadge } from '../StatusBadge';
import { useToast } from '../ToastContext';
import { SkeletonBlock } from '../Skeleton';

interface PspChaosStripProps {
  providers: ProviderSummary[];
  routingRules: RoutingRulesMap | null;
  loading: boolean;
  onProvidersChanged: (providers: ProviderSummary[]) => void;
  onRoutingChanged: (rules: RoutingRulesMap) => void;
}

const STATUS_OPTIONS: { value: ProviderHealthStatus; label: string }[] = [
  { value: 'HEALTHY', label: 'HEALTHY' },
  { value: 'DEGRADED_LATENCY', label: 'DEGRADED' },
  { value: 'DOWN', label: 'DOWN' },
];

export function PspChaosStrip({
  providers,
  routingRules,
  loading,
  onProvidersChanged,
  onRoutingChanged,
}: PspChaosStripProps) {
  const { addToast } = useToast();
  const [updatingProvider, setUpdatingProvider] = useState<ProviderName | null>(null);
  const [rulesModalOpen, setRulesModalOpen] = useState(false);
  const [savingMethod, setSavingMethod] = useState<PaymentMethod | null>(null);

  const handleStatusChange = async (provider: ProviderName, status: ProviderHealthStatus) => {
    setUpdatingProvider(provider);
    try {
      const updated = await consoleApi.setProviderStatus(provider, status);
      onProvidersChanged(providers.map((p) => (p.provider === provider ? updated : p)));
      addToast({
        variant: status === 'DOWN' ? 'info' : 'success',
        title: `${PROVIDER_DISPLAY_NAMES[provider]} → ${status}`,
        description:
          status === 'DOWN'
            ? 'Chaos injected. Subsequent payments will automatically fail over to secondary PSP.'
            : status === 'DEGRADED_LATENCY'
              ? 'Simulated latency degradation enabled.'
              : 'Gateway restored to healthy state and circuit breaker reset.',
      });
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Failed to update provider status',
        description: err instanceof Error ? err.message : 'Unable to reach admin API.',
      });
    } finally {
      setUpdatingProvider(null);
    }
  };

  const saveRule = async (method: PaymentMethod, list: ProviderName[]) => {
    setSavingMethod(method);
    try {
      const updated = await consoleApi.updateRoutingRule(method, list);
      onRoutingChanged(updated);
      addToast({
        variant: 'success',
        title: `${method} routing priority updated`,
        description: list.map((p) => PROVIDER_DISPLAY_NAMES[p]).join(' → '),
      });
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Failed to update routing rule',
        description: err instanceof Error ? err.message : 'Unable to save rule.',
      });
    } finally {
      setSavingMethod(null);
    }
  };

  const moveProviderInRule = async (method: PaymentMethod, index: number, direction: -1 | 1) => {
    if (!routingRules) return;
    const list = [...routingRules[method]];
    const target = index + direction;
    if (target < 0 || target >= list.length) return;
    [list[index], list[target]] = [list[target], list[index]];
    await saveRule(method, list);
  };

  const removeProviderFromRule = async (method: PaymentMethod, provider: ProviderName) => {
    if (!routingRules || routingRules[method].length <= 1) return;
    await saveRule(method, routingRules[method].filter((p) => p !== provider));
  };

  const addProviderToRule = async (method: PaymentMethod, provider: ProviderName) => {
    if (!routingRules || routingRules[method].includes(provider)) return;
    await saveRule(method, [...routingRules[method], provider]);
  };

  /** PSPs that support this payment method and are not yet in its routing chain. */
  const addableProviders = (method: PaymentMethod): ProviderName[] =>
    providers
      .filter((p) => p.supportedMethods.includes(method) && !(routingRules?.[method] ?? []).includes(p.provider))
      .map((p) => p.provider);

  const getPriorityBadges = (provider: ProviderName): { method: PaymentMethod; rank: number }[] => {
    if (!routingRules) return [];
    const out: { method: PaymentMethod; rank: number }[] = [];
    (['CARD', 'UPI', 'WALLET'] as PaymentMethod[]).forEach((m) => {
      const idx = routingRules[m]?.indexOf(provider) ?? -1;
      if (idx >= 0) out.push({ method: m, rank: idx + 1 });
    });
    return out;
  };

  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <ServerCrash className="h-4 w-4 text-navy-600" />
          <h2 className="text-sm font-semibold text-slate-900">
            PSP Health, Routing &amp; Chaos Control
          </h2>
        </div>
        {routingRules && (
          <button
            type="button"
            onClick={() => setRulesModalOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            <SlidersHorizontal className="h-3.5 w-3.5 text-indigo-600" />
            Manage Routing Rules
          </button>
        )}
      </div>

      {loading && providers.length === 0 ? (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <SkeletonBlock className="h-44 rounded-2xl" />
          <SkeletonBlock className="h-44 rounded-2xl" />
          <SkeletonBlock className="h-44 rounded-2xl" />
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          {providers.map((p) => {
            const priorities = getPriorityBadges(p.provider);
            const busy = updatingProvider === p.provider;
            return (
              <div
                key={p.provider}
                className={`flex flex-col justify-between rounded-2xl border bg-white p-5 shadow-card transition-all ${
                  p.status === 'DOWN'
                    ? 'border-rose-200 bg-rose-50/15'
                    : p.status === 'DEGRADED_LATENCY'
                      ? 'border-amber-200 bg-amber-50/15'
                      : 'border-slate-200/90'
                }`}
              >
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-bold text-slate-900">
                        {PROVIDER_DISPLAY_NAMES[p.provider] || p.provider}
                      </h3>
                      <p className="mt-0.5 text-[11px] text-slate-500">
                        {PROVIDER_SUBTITLES[p.provider]}
                      </p>
                    </div>
                    <ProviderHealthBadge status={p.status} />
                  </div>

                  {/* Routing Priority & Circuit Breaker */}
                  <div className="mt-3 flex flex-wrap items-center gap-1.5">
                    {priorities.map((pr) => (
                      <span
                        key={pr.method}
                        className={`rounded-md border px-2 py-0.5 font-mono text-[10px] font-semibold ${
                          pr.rank === 1
                            ? 'border-indigo-200 bg-indigo-50 text-indigo-700'
                            : 'border-slate-200 bg-slate-50 text-slate-600'
                        }`}
                      >
                        {pr.method} #{pr.rank}
                      </span>
                    ))}
                    <CircuitBreakerBadge state={p.circuitBreaker} />
                  </div>

                  {/* Live Provider Telemetry */}
                  <div className="mt-4 grid grid-cols-3 gap-2 rounded-xl bg-slate-50 px-3 py-2 text-center">
                    <div>
                      <div className="text-[10px] text-slate-500">Avg Latency</div>
                      <div className="font-mono text-xs font-semibold text-slate-800">
                        {p.avgLatencyMs !== null ? `${p.avgLatencyMs}ms` : '—'}
                      </div>
                    </div>
                    <div>
                      <div className="text-[10px] text-slate-500">Success Rate</div>
                      <div className="font-mono text-xs font-semibold text-slate-800">
                        {p.successRate !== null ? `${(p.successRate * 100).toFixed(0)}%` : '—'}
                      </div>
                    </div>
                    <div>
                      <div className="text-[10px] text-slate-500">Attempts</div>
                      <div className="font-mono text-xs font-semibold text-slate-800">{p.totalAttempts}</div>
                    </div>
                  </div>
                </div>

                {/* Chaos Status Selector */}
                <div className="mt-4">
                  <div className="grid grid-cols-3 gap-1 rounded-xl bg-slate-100 p-1">
                    {STATUS_OPTIONS.map((opt) => {
                      const active = p.status === opt.value;
                      return (
                        <button
                          key={opt.value}
                          type="button"
                          disabled={busy}
                          onClick={() => handleStatusChange(p.provider, opt.value)}
                          className={`rounded-lg py-1.5 font-mono text-[10px] font-semibold transition-all ${
                            active
                              ? opt.value === 'HEALTHY'
                                ? 'bg-emerald-600 text-white shadow-sm'
                                : opt.value === 'DEGRADED_LATENCY'
                                  ? 'bg-amber-500 text-white shadow-sm'
                                  : 'bg-rose-600 text-white shadow-sm'
                              : 'text-slate-600 hover:bg-white/70 hover:text-slate-900'
                          }`}
                        >
                          {opt.label}
                        </button>
                      );
                    })}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Routing Rules Editor Modal */}
      {rulesModalOpen && routingRules && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4 backdrop-blur-[1px]">
          <div className="w-full max-w-lg rounded-2xl border border-slate-200 bg-white p-6 shadow-elevated">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <GitBranch className="h-4 w-4 text-indigo-600" />
                <h3 className="text-sm font-semibold text-slate-900">Dynamic Routing Priority Rules</h3>
              </div>
              <button
                type="button"
                onClick={() => setRulesModalOpen(false)}
                className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <p className="mt-1 text-xs text-slate-500">
              First gateway is primary; the rest are automatic failover targets, tried in order. Add or remove PSPs per payment method. Rules are saved to Redis and apply only to your account.
            </p>

            <div className="mt-5 space-y-4">
              {(['CARD', 'UPI', 'WALLET'] as PaymentMethod[]).map((method) => (
                <div key={method} className="rounded-xl border border-slate-200 bg-slate-50/60 p-3.5">
                  <div className="mb-2 flex items-center justify-between">
                    <span className="font-mono text-xs font-bold text-slate-800">{method}</span>
                    {savingMethod === method && (
                      <span className="font-mono text-[10px] text-indigo-600">Saving…</span>
                    )}
                  </div>
                  <div className="space-y-1.5">
                    {(routingRules[method] || []).map((prov, idx) => (
                      <div
                        key={prov}
                        className="flex items-center justify-between rounded-lg border border-slate-200 bg-white px-3 py-2"
                      >
                        <div className="flex items-center gap-2.5">
                          <span
                            className={`rounded px-1.5 py-0.5 font-mono text-[10px] font-bold ${
                              idx === 0
                                ? 'bg-indigo-100 text-indigo-700'
                                : 'bg-slate-100 text-slate-600'
                            }`}
                          >
                            {idx === 0 ? 'PRIMARY' : `FALLBACK ${idx}`}
                          </span>
                          <span className="text-xs font-semibold text-slate-900">
                            {PROVIDER_DISPLAY_NAMES[prov]}
                          </span>
                        </div>
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            disabled={idx === 0 || savingMethod !== null}
                            onClick={() => moveProviderInRule(method, idx, -1)}
                            className="rounded p-1 text-slate-500 hover:bg-slate-100 disabled:opacity-30"
                            title="Move up"
                          >
                            <ArrowUp className="h-3.5 w-3.5" />
                          </button>
                          <button
                            type="button"
                            disabled={idx === routingRules[method].length - 1 || savingMethod !== null}
                            onClick={() => moveProviderInRule(method, idx, 1)}
                            className="rounded p-1 text-slate-500 hover:bg-slate-100 disabled:opacity-30"
                            title="Move down"
                          >
                            <ArrowDown className="h-3.5 w-3.5" />
                          </button>
                          <button
                            type="button"
                            disabled={routingRules[method].length <= 1 || savingMethod !== null}
                            onClick={() => removeProviderFromRule(method, prov)}
                            className="rounded p-1 text-rose-500 hover:bg-rose-50 disabled:opacity-30"
                            title="Remove from this chain"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                  {addableProviders(method).length > 0 && (
                    <div className="mt-2 flex flex-wrap items-center gap-1.5">
                      <span className="text-[11px] text-slate-500">Add PSP:</span>
                      {addableProviders(method).map((prov) => (
                        <button
                          key={prov}
                          type="button"
                          disabled={savingMethod !== null}
                          onClick={() => addProviderToRule(method, prov)}
                          className="rounded-full border border-dashed border-indigo-300 bg-white px-2.5 py-1 text-[11px] font-semibold text-indigo-700 hover:bg-indigo-50 disabled:opacity-40"
                        >
                          + {PROVIDER_DISPLAY_NAMES[prov]}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
