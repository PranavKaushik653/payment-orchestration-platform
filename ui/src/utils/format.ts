import type { PaymentMethod, ProviderName } from '../types/api';

export const PROVIDER_DISPLAY_NAMES: Record<ProviderName, string> = {
  RAZORPAY_SIM: 'Razorpay-Sim',
  CASHFREE_SIM: 'Cashfree-Sim',
  DIRECT_CARD_GATEWAY: 'Direct-Card-Gateway',
};

export const PROVIDER_SUBTITLES: Record<ProviderName, string> = {
  RAZORPAY_SIM: 'Multi-rail UPI, Card & Wallet Aggregator',
  CASHFREE_SIM: 'High-throughput UPI & Wallet Switch',
  DIRECT_CARD_GATEWAY: 'Direct Acquiring Card Processor',
};

export function formatCurrency(amount: number | string | undefined | null, currency = 'INR'): string {
  const num = typeof amount === 'string' ? parseFloat(amount) : amount ?? 0;
  if (Number.isNaN(num)) return `0.00 ${currency}`;
  const code = currency.toUpperCase();
  try {
    return new Intl.NumberFormat(code === 'INR' ? 'en-IN' : 'en-US', {
      style: 'currency',
      currency: code,
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(num);
  } catch {
    return `${num.toFixed(2)} ${code}`;
  }
}

export function formatTimestamp(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  });
}

export function formatRelativeTime(iso?: string | null): string {
  if (!iso) return '—';
  const diffMs = Date.now() - new Date(iso).getTime();
  if (Number.isNaN(diffMs)) return '—';
  const sec = Math.max(0, Math.floor(diffMs / 1000));
  if (sec < 5) return 'just now';
  if (sec < 60) return `${sec}s ago`;
  const min = Math.floor(sec / 60);
  if (min < 60) return `${min}m ago`;
  const hr = Math.floor(min / 60);
  if (hr < 24) return `${hr}h ago`;
  return `${Math.floor(hr / 24)}d ago`;
}

export function formatCardNumber(raw: string): string {
  const digits = raw.replace(/\D/g, '').slice(0, 16);
  return digits.replace(/(\d{4})(?=\d)/g, '$1 ');
}

export function formatExpiry(raw: string): string {
  const digits = raw.replace(/\D/g, '').slice(0, 4);
  if (digits.length <= 2) return digits;
  return `${digits.slice(0, 2)}/${digits.slice(2)}`;
}

export function detectCardBrand(cardNumber: string): 'VISA' | 'MASTERCARD' | 'RUPAY' | 'CARD' {
  const d = cardNumber.replace(/\D/g, '');
  if (d.startsWith('4')) return 'VISA';
  if (/^5[1-5]/.test(d) || /^2[2-7]/.test(d)) return 'MASTERCARD';
  if (/^(60|65|81|82)/.test(d)) return 'RUPAY';
  return 'CARD';
}

export function maskInstrument(method: PaymentMethod, details: { cardNumber?: string; upiId?: string; walletId?: string }): string {
  if (method === 'CARD') {
    const d = (details.cardNumber || '').replace(/\D/g, '');
    const last4 = d.slice(-4) || '1111';
    const brand = detectCardBrand(d);
    const label = brand === 'CARD' ? 'Card' : brand === 'VISA' ? 'Visa' : brand === 'MASTERCARD' ? 'Mastercard' : 'RuPay';
    return `${label} •••• ${last4}`;
  }
  if (method === 'UPI') {
    return details.upiId || 'UPI ID';
  }
  return details.walletId || 'Wallet / NetBanking';
}

export function extractMerchantRawIdempotencyKey(storedKey?: string, merchantId = 'merch_demo_01'): string {
  if (!storedKey) return '';
  const prefix = `${merchantId}:`;
  return storedKey.startsWith(prefix) ? storedKey.slice(prefix.length) : storedKey;
}

export function safePrettyJson(raw: string | object): string {
  if (typeof raw !== 'string') return JSON.stringify(raw, null, 2);
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}

export function generateOrderRef(): string {
  const rand = Math.random().toString(36).slice(2, 8).toUpperCase();
  return `ORD-${rand}`;
}

export function generateIdempotencyKey(prefix = 'idem'): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return `${prefix}_${crypto.randomUUID()}`;
  }
  return `${prefix}_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
}
