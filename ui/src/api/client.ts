import type {
  AccountResponse,
  ApiKeyIssued,
  AttemptResponse,
  CreateSessionRequest,
  LoginResponse,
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
  'http://localhost:8085';

// The console token lives in sessionStorage: it is cleared when the tab closes and is never sent to the checkout realm.
const STORAGE_TOKEN = 'payorchestra.console_token';
export const UNAUTHORIZED_EVENT = 'payorchestra:unauthorized';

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
  return DEFAULT_BASE.replace(/\/+$/, '');
}

export function getAuthToken(): string | null {
  return typeof window === 'undefined' ? null : sessionStorage.getItem(STORAGE_TOKEN);
}

export function setAuthToken(token: string | null): void {
  if (typeof window === 'undefined') return;
  if (token) sessionStorage.setItem(STORAGE_TOKEN, token);
  else sessionStorage.removeItem(STORAGE_TOKEN);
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
    const token = getAuthToken();
    if (token) headers.set('Authorization', `Bearer ${token}`);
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
    if (res.status === 401 && merchantAuth) {
      // session expired or revoked: drop it and let the app send the user to the login page
      setAuthToken(null);
      window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
    }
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

// ─── Customer Checkout Realm (cs_test_ token in path, never sends the console token) ───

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

// ─── Authentication (public endpoints) ───

export const authApi = {
  login(username: string, password: string): Promise<LoginResponse> {
    return request<LoginResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    });
  },

  signup(username: string, password: string, businessName: string): Promise<LoginResponse> {
    return request<LoginResponse>('/api/v1/auth/signup', {
      method: 'POST',
      body: JSON.stringify({ username, password, businessName }),
    });
  },

  logout(): Promise<void> {
    return request<void>('/api/v1/auth/logout', { method: 'POST', merchantAuth: true });
  },
};

// ─── Signed-in merchant account (console token authenticated) ───

export const accountApi = {
  get(): Promise<AccountResponse> {
    return request<AccountResponse>('/api/v1/console/account', { merchantAuth: true });
  },

  setWebhookUrl(webhookUrl: string | null): Promise<AccountResponse> {
    return request<AccountResponse>('/api/v1/console/account/webhook-url', {
      method: 'PUT',
      merchantAuth: true,
      body: JSON.stringify({ webhookUrl }),
    });
  },

  rotateApiKey(): Promise<ApiKeyIssued> {
    return request<ApiKeyIssued>('/api/v1/console/account/api-key/rotate', { method: 'POST', merchantAuth: true });
  },
};

// ─── Merchant console realm (every call is scoped to the signed-in merchant) ───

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

export const consoleApi = {
  getProviders(): Promise<ProviderSummary[]> {
    return request<ProviderSummary[]>('/api/v1/console/providers', { merchantAuth: true });
  },

  setProviderStatus(provider: ProviderName, status: ProviderHealthStatus): Promise<ProviderSummary> {
    return request<ProviderSummary>(`/api/v1/console/providers/${provider}/status`, {
      method: 'PATCH',
      merchantAuth: true,
      body: JSON.stringify({ status }),
    });
  },

  getRoutingRules(): Promise<RoutingRulesMap> {
    return request<RoutingRulesMap>('/api/v1/console/routing-rules', { merchantAuth: true });
  },

  updateRoutingRule(method: PaymentMethod, providers: ProviderName[]): Promise<RoutingRulesMap> {
    return request<RoutingRulesMap>(`/api/v1/console/routing-rules/${method}`, {
      method: 'PUT',
      merchantAuth: true,
      body: JSON.stringify({ providers }),
    });
  },

  getPaymentAttempts(paymentId: string): Promise<AttemptResponse[]> {
    return request<AttemptResponse[]>(`/api/v1/console/payments/${encodeURIComponent(paymentId)}/attempts`, {
      merchantAuth: true,
    });
  },

  getWebhooks(): Promise<WebhookDeliveryResponse[]> {
    return request<WebhookDeliveryResponse[]>('/api/v1/console/webhooks', { merchantAuth: true });
  },

  replayWebhook(deliveryId: string): Promise<WebhookDeliveryResponse> {
    return request<WebhookDeliveryResponse>(`/api/v1/console/webhooks/${encodeURIComponent(deliveryId)}/replay`, {
      method: 'POST',
      merchantAuth: true,
    });
  },

  getMetricsSummary(): Promise<MetricsSummary> {
    return request<MetricsSummary>('/api/v1/console/metrics/summary', { merchantAuth: true });
  },
};
