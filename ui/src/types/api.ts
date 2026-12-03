export type PaymentMethod = 'CARD' | 'UPI' | 'WALLET';

export type PaymentStatus =
  | 'PENDING'
  | 'PROCESSING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'REFUNDED'
  | 'PARTIAL_REFUNDED';

export type ProviderName = 'RAZORPAY_SIM' | 'CASHFREE_SIM' | 'DIRECT_CARD_GATEWAY';

export type ProviderHealthStatus = 'HEALTHY' | 'DEGRADED_LATENCY' | 'DOWN';

export type AttemptStatus = 'SUCCEEDED' | 'FAILED' | 'PROCESSING' | 'TIMEOUT' | 'UNAVAILABLE';

export type SessionStatus = 'OPEN' | 'PROCESSING' | 'COMPLETED' | 'FAILED';

export type DeliveryStatus = 'PENDING' | 'DELIVERED' | 'FAILED' | 'DEAD_LETTERED';

export interface PaymentDetails {
  cardNumber?: string;
  cardExpiry?: string;
  cardCvv?: string;
  upiId?: string;
  walletId?: string;
}

export interface PaymentResponse {
  paymentId: string;
  merchantId?: string;
  idempotencyKey?: string;
  orderReference?: string;
  amount: number;
  refundedAmount: number;
  currency: string;
  paymentMethod: PaymentMethod;
  status: PaymentStatus;
  errorCode?: string;
  failureReason?: string;
  assignedProvider?: ProviderName;
  providerTransactionId?: string;
  replayed: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateSessionRequest {
  amount: number;
  currency: string;
  orderReference?: string;
  returnUrl?: string;
  webhookUrl?: string;
}

export interface SessionResponse {
  sessionId: string;
  sessionToken: string;
  status: SessionStatus;
  amount: number;
  currency: string;
  orderReference?: string;
  returnUrl?: string;
  webhookUrl?: string;
  expiresAt: string;
}

export interface PublicSessionResponse {
  merchantName: string;
  amount: number;
  currency: string;
  status: SessionStatus;
  enabledPaymentMethods: PaymentMethod[];
  orderReference?: string;
  returnUrl?: string;
  expiresAt: string;
}

export interface PayRequest {
  paymentMethod: PaymentMethod;
  paymentDetails: PaymentDetails;
}

export interface ProviderSummary {
  provider: ProviderName;
  status: ProviderHealthStatus;
  supportedMethods: PaymentMethod[];
  circuitBreaker: 'CLOSED' | 'OPEN' | 'HALF_OPEN' | string;
  totalAttempts: number;
  successRate: number | null;
  avgLatencyMs: number | null;
}

export type RoutingRulesMap = Record<PaymentMethod, ProviderName[]>;

export interface AttemptResponse {
  attemptNumber: number;
  providerName: ProviderName;
  status: AttemptStatus;
  latencyMs: number;
  errorCode?: string;
  fallbackReason?: string;
  createdAt: string;
}

export interface WebhookDeliveryResponse {
  id: string;
  eventId: string;
  eventType: string;
  paymentId: string;
  targetUrl: string;
  signature?: string;
  httpStatus?: number;
  attemptCount: number;
  status: DeliveryStatus;
  lastError?: string;
  deliveredAt?: string;
  createdAt: string;
  payload: string;
}

export interface MetricsSummary {
  successRate: number | null;
  totalPayments: number;
  totalVolumeByCurrency: Record<string, number>;
  failoverCount: number;
  p95LatencyMs: number | null;
  perPspDistribution: Record<string, number>;
  connectivity: {
    postgres: 'UP' | 'DOWN' | string;
    redis: 'UP' | 'DOWN' | string;
    kafka: 'UP' | 'DOWN' | 'DISABLED' | string;
  };
}

export interface LoginResponse {
  token: string;
  expiresAt: string;
  username: string;
  merchantId: string;
  merchantName: string;
}

export interface AccountResponse {
  merchantId: string;
  name: string;
  publicKey: string;
  apiKeyPrefix: string | null;
  webhookUrl: string | null;
  webhookSecret: string;
  allowedMethods: PaymentMethod[];
}

export interface ApiKeyIssued {
  apiKey: string;
  prefix: string;
  message: string;
}
