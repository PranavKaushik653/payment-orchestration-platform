import type {
  AttemptResponse,
  CreateSessionRequest,
  MetricsSummary,
  PaymentMethod,
  PaymentResponse,
  PayRequest,
  ProviderHealthStatus,
  ProviderName,
  ProviderSummary,
  PublicSessionResponse,
  RoutingRulesMap,
  SessionResponse,
  WebhookDeliveryResponse,
} from '../types/api';

const DEFAULT_BASE =
  import.meta.env.VITE_API_BASE_URL ||
  import.meta.env.NEXT_PUBLIC_API_BASE_URL ||
  'http://localhost:8080';

const DEFAULT_API_KEY = import.meta.env.VITE_MERCHANT_API_KEY || 'sk_test_demo_secret';
const STORAGE_API_KEY = 'payorchestra.merchant_api_key';
const STORAGE_BASE_URL = 'payorchestra.api_base_url';

export class ApiError extends Error {
  status: number;
  error: string;
  details?: Record<string, string>;

  constructor(status: number, error: string, message: string, details?: Record<string, string>) {
    super(message);
    this.status = status;
    this.error = error;
    this.details = details;
  }
}

export function getApiBaseUrl(): string {
  const override = typeof window !== 'undefined' ? localStorage.getItem(STORAGE_BASE_URL) : null;
  const raw = (override && override.trim()) || DEFAULT_BASE;
  return raw.replace(/\/+$/, '');
}

export function getMerchantApiKey(): string {
  const override = typeof window !== 'undefined' ? localStorage.getItem(STORAGE_API_KEY) : null;
  return (override && override.trim()) || DEFAULT_API_KEY;
}

export function setApiConfig(baseUrl: string, apiKey: string): void {
  if (typeof window === 'undefined') return;
  if (baseUrl.trim()) localStorage.setItem(STORAGE_BASE_URL, baseUrl.trim().replace(/\/+$/, ''));
  else localStorage.removeItem(STORAGE_BASE_URL);

  if (apiKey.trim()) localStorage.setItem(STORAGE_API_KEY, apiKey.trim());
  else localStorage.removeItem(STORAGE_API_KEY);
}

async function request<T>(
  path: string,
  options: RequestInit & { merchantAuth?: boolean } = {},
): Promise<T> {
  const { merchantAuth = false, headers: customHeaders, ...rest } = options;
  const headers = new Headers(customHeaders);

  if (rest.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (merchantAuth) {
    headers.set('X-API-Key', getMerchantApiKey());
  }

  let res: Response;
  try {
    res = await fetch(`${getApiBaseUrl()}${path}`, {
      ...rest,
      headers,
    });
  } catch (err) {
    throw new ApiError(
      0,
      'Network Error',
      `Unable to reach backend at ${getApiBaseUrl()}. Verify the Spring Boot server is running.`,
    );
  }

  const text = await res.text();
  let parsed: unknown = null;
  if (text) {
    try {
      parsed = JSON.parse(text);
    } catch {
      parsed = text;
    }
  }

  if (!res.ok) {
    const obj = (parsed && typeof parsed === 'object' ? parsed : {}) as Record<string, unknown>;
    const message =
      (typeof obj.message === 'string' && obj.message) ||
      (typeof parsed === 'string' && parsed) ||
      `Request failed with HTTP ${res.status}`;
    const error = (typeof obj.error === 'string' && obj.error) || res.statusText || 'Error';
    const details =
      obj.details && typeof obj.details === 'object'
        ? (obj.details as Record<string, string>)
        : undefined;
    throw new ApiError(res.status, error, message, details);
  }

  return parsed as T;
}

// ─── Customer Checkout Realm (cs_test_ token in path, NEVER sends X-API-Key) ───

export const checkoutApi = {
  getSession(sessionToken: string): Promise<PublicSessionResponse> {
    return request<PublicSessionResponse>(`/api/v1/checkout/sessions/${encodeURIComponent(sessionToken)}`);
  },

  getSessionPayment(sessionToken: string): Promise<PaymentResponse> {
    return request<PaymentResponse>(`/api/v1/checkout/sessions/${encodeURIComponent(sessionToken)}/payment`);
  },

  pay(sessionToken: string, idempotencyKey: string, payload: PayRequest): Promise<PaymentResponse> {
    return request<PaymentResponse>(`/api/v1/checkout/sessions/${encodeURIComponent(sessionToken)}/pay`, {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify(payload),
    });
  },
};

// ─── Merchant & Operator Console Realm (X-API-Key authenticated) ───

export const merchantApi = {
  createSession(payload: CreateSessionRequest): Promise<SessionResponse> {
    return request<SessionResponse>('/api/v1/checkout/sessions', {
      method: 'POST',
      merchantAuth: true,
      body: JSON.stringify(payload),
    });
  },

  listPayments(filters?: {
    status?: string;
    paymentMethod?: string;
    provider?: string;
    q?: string;
  }): Promise<PaymentResponse[]> {
    const params = new URLSearchParams();
    if (filters?.status && filters.status !== 'ALL') params.set('status', filters.status);
    if (filters?.paymentMethod && filters.paymentMethod !== 'ALL') {
      params.set('paymentMethod', filters.paymentMethod);
    }
    if (filters?.provider && filters.provider !== 'ALL') params.set('provider', filters.provider);
    if (filters?.q && filters.q.trim()) params.set('q', filters.q.trim());
    const qs = params.toString();
    return request<PaymentResponse[]>(`/api/v1/payments${qs ? `?${qs}` : ''}`, { merchantAuth: true });
  },

  getPayment(paymentId: string): Promise<PaymentResponse> {
    return request<PaymentResponse>(`/api/v1/payments/${encodeURIComponent(paymentId)}`, {
      merchantAuth: true,
    });
  },

  chargeWithIdempotencyKey(
    idempotencyKey: string,
    payload: {
      amount: number;
      currency: string;
      paymentMethod: PaymentMethod;
      paymentDetails: Record<string, string>;
      orderReference?: string;
    },
  ): Promise<PaymentResponse> {
    return request<PaymentResponse>('/api/v1/payments', {
      method: 'POST',
      merchantAuth: true,
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify(payload),
    });
  },

  refundPayment(paymentId: string, amount?: number): Promise<PaymentResponse> {
    return request<PaymentResponse>(`/api/v1/payments/${encodeURIComponent(paymentId)}/refund`, {
      method: 'POST',
      merchantAuth: true,
      body: JSON.stringify(amount !== undefined ? { amount } : {}),
    });
  },
};

export const adminApi = {
  getProviders(): Promise<ProviderSummary[]> {
    return request<ProviderSummary[]>('/api/v1/admin/providers', { merchantAuth: true });
  },

  setProviderStatus(provider: ProviderName, status: ProviderHealthStatus): Promise<ProviderSummary> {
    return request<ProviderSummary>(`/api/v1/admin/providers/${provider}/status`, {
      method: 'PATCH',
      merchantAuth: true,
      body: JSON.stringify({ status }),
    });
  },

  getRoutingRules(): Promise<RoutingRulesMap> {
    return request<RoutingRulesMap>('/api/v1/admin/routing-rules', { merchantAuth: true });
  },

  updateRoutingRule(method: PaymentMethod, providers: ProviderName[]): Promise<RoutingRulesMap> {
    return request<RoutingRulesMap>(`/api/v1/admin/routing-rules/${method}`, {
      method: 'PUT',
      merchantAuth: true,
      body: JSON.stringify({ providers }),
    });
  },

  getPaymentAttempts(paymentId: string): Promise<AttemptResponse[]> {
    return request<AttemptResponse[]>(`/api/v1/admin/payments/${encodeURIComponent(paymentId)}/attempts`, {
      merchantAuth: true,
    });
  },

  getWebhooks(): Promise<WebhookDeliveryResponse[]> {
    return request<WebhookDeliveryResponse[]>('/api/v1/admin/webhooks', { merchantAuth: true });
  },

  replayWebhook(deliveryId: string): Promise<WebhookDeliveryResponse> {
    return request<WebhookDeliveryResponse>(`/api/v1/admin/webhooks/${encodeURIComponent(deliveryId)}/replay`, {
      method: 'POST',
      merchantAuth: true,
    });
  },

  getMetricsSummary(): Promise<MetricsSummary> {
    return request<MetricsSummary>('/api/v1/admin/metrics/summary', { merchantAuth: true });
  },
};
