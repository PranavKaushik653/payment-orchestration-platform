import React from 'react';
import type {
  AttemptStatus,
  DeliveryStatus,
  PaymentStatus,
  ProviderHealthStatus,
} from '../types/api';

const PAYMENT_STATUS_STYLES: Record<PaymentStatus, string> = {
  SUCCEEDED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  PROCESSING: 'bg-amber-50 text-amber-700 border-amber-200',
  PENDING: 'bg-slate-100 text-slate-700 border-slate-200',
  FAILED: 'bg-rose-50 text-rose-700 border-rose-200',
  REFUNDED: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  PARTIAL_REFUNDED: 'bg-indigo-50 text-indigo-700 border-indigo-200',
};

const PROVIDER_HEALTH_STYLES: Record<ProviderHealthStatus, string> = {
  HEALTHY: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  DEGRADED_LATENCY: 'bg-amber-50 text-amber-700 border-amber-200',
  DOWN: 'bg-rose-50 text-rose-700 border-rose-200',
};

const ATTEMPT_STYLES: Record<AttemptStatus, string> = {
  SUCCEEDED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  PROCESSING: 'bg-amber-50 text-amber-700 border-amber-200',
  TIMEOUT: 'bg-amber-50 text-amber-700 border-amber-200',
  UNAVAILABLE: 'bg-rose-50 text-rose-700 border-rose-200',
  FAILED: 'bg-rose-50 text-rose-700 border-rose-200',
};

const DELIVERY_STYLES: Record<DeliveryStatus, string> = {
  DELIVERED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  PENDING: 'bg-amber-50 text-amber-700 border-amber-200',
  FAILED: 'bg-rose-50 text-rose-700 border-rose-200',
  DEAD_LETTERED: 'bg-rose-100 text-rose-800 border-rose-300',
};

export function PaymentStatusBadge({ status }: { status: PaymentStatus }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 font-mono text-[11px] font-medium ${PAYMENT_STATUS_STYLES[status]}`}
    >
      <span
        className={`h-1.5 w-1.5 rounded-full ${
          status === 'SUCCEEDED'
            ? 'bg-emerald-500'
            : status === 'PROCESSING'
              ? 'animate-pulse bg-amber-500'
              : status === 'FAILED'
                ? 'bg-rose-500'
                : status === 'REFUNDED' || status === 'PARTIAL_REFUNDED'
                  ? 'bg-indigo-500'
                  : 'bg-slate-400'
        }`}
      />
      {status}
    </span>
  );
}

export function ProviderHealthBadge({ status }: { status: ProviderHealthStatus }) {
  const label = status === 'DEGRADED_LATENCY' ? 'DEGRADED' : status;
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 font-mono text-[11px] font-medium ${PROVIDER_HEALTH_STYLES[status]}`}
    >
      <span
        className={`h-1.5 w-1.5 rounded-full ${
          status === 'HEALTHY'
            ? 'bg-emerald-500'
            : status === 'DEGRADED_LATENCY'
              ? 'bg-amber-500'
              : 'bg-rose-500'
        }`}
      />
      {label}
    </span>
  );
}

export function AttemptStatusBadge({ status }: { status: AttemptStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-md border px-2 py-0.5 font-mono text-[11px] font-medium ${ATTEMPT_STYLES[status]}`}
    >
      {status}
    </span>
  );
}

export function DeliveryStatusBadge({
  status,
  httpStatus,
}: {
  status: DeliveryStatus;
  httpStatus?: number;
}) {
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 font-mono text-[11px] font-medium ${DELIVERY_STYLES[status]}`}
    >
      {httpStatus ? `${httpStatus} ${httpStatus >= 200 && httpStatus < 300 ? 'OK' : 'ERR'}` : status}
    </span>
  );
}

export function InfraPill({ label, status }: { label: string; status: string }) {
  const isUp = status === 'UP';
  const isDisabled = status === 'DISABLED';
  return (
    <div
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${
        isUp
          ? 'border-emerald-200 bg-emerald-50/70 text-emerald-800'
          : isDisabled
            ? 'border-amber-200 bg-amber-50/70 text-amber-800'
            : 'border-rose-200 bg-rose-50/70 text-rose-800'
      }`}
    >
      <span
        className={`h-1.5 w-1.5 rounded-full ${
          isUp ? 'bg-emerald-500' : isDisabled ? 'bg-amber-500' : 'bg-rose-500'
        }`}
      />
      <span className="text-slate-700">{label}</span>
      <span className="font-mono text-[10px] font-semibold">{status}</span>
    </div>
  );
}

export function CircuitBreakerBadge({ state }: { state: string }) {
  const style =
    state === 'CLOSED'
      ? 'border-slate-200 bg-slate-50 text-slate-600'
      : state === 'HALF_OPEN'
        ? 'border-amber-200 bg-amber-50 text-amber-700'
        : 'border-rose-200 bg-rose-50 text-rose-700';
  return (
    <span className={`inline-flex items-center rounded border px-1.5 py-0.5 font-mono text-[10px] font-medium ${style}`}>
      CB: {state}
    </span>
  );
}

export const BadgeSpacer: React.FC = () => null;
