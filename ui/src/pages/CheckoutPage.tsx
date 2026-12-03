import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowRight,
  Building2,
  CheckCircle2,
  CreditCard,
  Lock,
  QrCode,
  RefreshCw,
  Shield,
  Smartphone,
  Sparkles,
  Wallet,
  XCircle,
  Loader2,
} from 'lucide-react';
import { checkoutApi, merchantApi } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { PaymentMethod, PaymentResponse, PaymentStatus, PublicSessionResponse } from '../types/api';
import {
  detectCardBrand,
  formatCardNumber,
  formatCurrency,
  formatExpiry,
  formatTimestamp,
  generateIdempotencyKey,
  generateOrderRef,
  maskInstrument,
} from '../utils/format';
import { useToast } from '../components/ToastContext';
import { SkeletonBlock } from '../components/Skeleton';

interface CheckoutPageProps {
  onSessionActive: (token: string) => void;
}

const PAID_STATUSES: PaymentStatus[] = ['SUCCEEDED', 'REFUNDED', 'PARTIAL_REFUNDED'];

const WALLET_OPTIONS = [
  { id: 'paytm@wallet', name: 'Paytm Wallet', sub: 'Instant wallet debit', tag: 'WALLET' },
  { id: 'amazonpay@wallet', name: 'Amazon Pay', sub: '1-click wallet pay', tag: 'WALLET' },
  { id: 'hdfc_nb@wallet', name: 'HDFC NetBanking', sub: 'Simulated retail banking', tag: 'BANK' },
  { id: 'icici_nb@wallet', name: 'ICICI NetBanking', sub: 'Simulated corporate/retail', tag: 'BANK' },
  { id: 'fail@wallet', name: 'Declined Wallet (Test)', sub: 'Triggers INSUFFICIENT_FUNDS', tag: 'TEST FAIL' },
];

function SimulatedQrSvg() {
  // Deterministic crisp SVG QR pattern for sandbox preview
  const cells = [
    1,1,1,1,1,1,1,0,1,0,1,1,1,1,1,1,1,
    1,0,0,0,0,0,1,0,0,1,1,0,0,0,0,0,1,
    1,0,1,1,1,0,1,0,1,0,1,0,1,1,1,0,1,
    1,0,1,1,1,0,1,0,1,1,1,0,1,1,1,0,1,
    1,0,1,1,1,0,1,0,0,0,1,0,1,1,1,0,1,
    1,0,0,0,0,0,1,0,1,0,1,0,0,0,0,0,1,
    1,1,1,1,1,1,1,0,1,0,1,1,1,1,1,1,1,
    0,0,0,0,0,0,0,0,1,1,0,0,0,0,0,0,0,
    1,0,1,1,0,1,1,1,0,1,1,0,1,0,1,1,0,
    0,1,0,1,1,0,0,0,1,0,0,1,0,1,0,0,1,
    1,1,1,0,1,0,1,1,0,1,1,0,1,1,0,1,1,
    0,0,0,0,0,0,0,0,1,0,1,0,0,1,0,0,0,
    1,1,1,1,1,1,1,0,0,1,0,1,1,0,1,1,1,
    1,0,0,0,0,0,1,0,1,1,1,0,0,1,0,0,1,
    1,0,1,1,1,0,1,0,1,0,0,1,1,0,1,0,1,
    1,0,0,0,0,0,1,0,0,1,1,0,1,1,0,1,0,
    1,1,1,1,1,1,1,0,1,0,1,1,0,0,1,0,1,
  ];
  return (
    <svg viewBox="0 0 17 17" className="h-32 w-32 rounded-lg bg-white p-2 ring-1 ring-slate-200">
      {cells.map((v, i) =>
        v ? (
          <rect
            key={i}
            x={i % 17}
            y={Math.floor(i / 17)}
            width={1}
            height={1}
            fill="#0f172a"
          />
        ) : null,
      )}
    </svg>
  );
}

export function CheckoutPage({ onSessionActive }: CheckoutPageProps) {
  const { sessionToken } = useParams<{ sessionToken: string }>();
  const navigate = useNavigate();
  const location = useLocation();
  const { addToast } = useToast();

  const [session, setSession] = useState<PublicSessionResponse | null>(null);
  const [loadingSession, setLoadingSession] = useState(true);
  const [sessionError, setSessionError] = useState<string | null>(null);

  const [method, setMethod] = useState<PaymentMethod>('CARD');
  const [cardHolder, setCardHolder] = useState('Aarav Sharma');
  const [cardNumber, setCardNumber] = useState('4111 1111 1111 1111');
  const [cardExpiry, setCardExpiry] = useState('12/28');
  const [cardCvv, setCardCvv] = useState('123');
  const [upiId, setUpiId] = useState('success@upi');
  const [showQr, setShowQr] = useState(false);
  const [walletId, setWalletId] = useState('paytm@wallet');

  const [submitting, setSubmitting] = useState(false);
  const [payment, setPayment] = useState<PaymentResponse | null>(null);
  const [lastInstrumentLabel, setLastInstrumentLabel] = useState('');
  const [creatingFailover, setCreatingFailover] = useState(false);

  const { isAuthenticated } = useAuth();

  const idempotencyKeyRef = useRef<string>(generateIdempotencyKey('chk'));

  // Auto-create a sandbox session if user navigates to /checkout directly without a token
  useEffect(() => {
    if (sessionToken) return;
    if (!isAuthenticated) {
      setLoadingSession(false);
      setSessionError('Open the checkout link you were given, or sign in to the console to start a demo checkout.');
      return;
    }
    let cancelled = false;
    setLoadingSession(true);
    merchantApi
      .createSession({
        amount: 1499.0,
        currency: 'INR',
        orderReference: generateOrderRef(),
      })
      .then((created) => {
        if (!cancelled) {
          navigate(`/checkout/${created.sessionToken}`, { replace: true });
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setLoadingSession(false);
          setSessionError(err instanceof Error ? err.message : 'Unable to start demo checkout session.');
        }
      });
    return () => {
      cancelled = true;
    };
  }, [sessionToken, navigate, isAuthenticated]);

  // Load public session details (never sends X-API-Key)
  useEffect(() => {
    if (!sessionToken) return;
    onSessionActive(sessionToken);
    let cancelled = false;
    setLoadingSession(true);
    setSessionError(null);
    setPayment(null);
    idempotencyKeyRef.current = generateIdempotencyKey('chk');

    const navState = location.state as { preset?: string } | null;
    if (navState?.preset === 'failover') {
      setMethod('CARD');
      setCardHolder('Failover Tester');
      setCardNumber('4111 1111 1111 1111');
      setCardExpiry('12/28');
      setCardCvv('123');
    }

    checkoutApi
      .getSession(sessionToken)
      .then(async (s) => {
        if (cancelled) return;
        setSession(s);
        if (s.enabledPaymentMethods.length > 0 && !s.enabledPaymentMethods.includes(method)) {
          setMethod(s.enabledPaymentMethods[0]);
        }
        if (s.status === 'COMPLETED' || s.status === 'PROCESSING') {
          try {
            const p = await checkoutApi.getSessionPayment(sessionToken);
            if (!cancelled) {
              setPayment(p);
              setLastInstrumentLabel(p.paymentMethod);
            }
          } catch {
            // ignore if no payment yet
          }
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setSessionError(err instanceof Error ? err.message : 'Checkout session not found or expired.');
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingSession(false);
      });

    return () => {
      cancelled = true;
    };
  }, [sessionToken]);

  // Poll live when payment status is PROCESSING (e.g. pending@upi)
  useEffect(() => {
    if (!sessionToken || !payment || payment.status !== 'PROCESSING') return;
    const timer = window.setInterval(async () => {
      try {
        const updated = await checkoutApi.getSessionPayment(sessionToken);
        setPayment(updated);
        if (updated.status !== 'PROCESSING') {
          window.clearInterval(timer);
        }
      } catch {
        // retry on next tick
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [sessionToken, payment?.status]);

  const handlePaySubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!sessionToken || !session || submitting) return;

    const cleanCard = cardNumber.replace(/\s+/g, '');
    if (method === 'CARD' && cleanCard.length < 12) {
      addToast({ variant: 'error', title: 'Invalid card number', description: 'Enter a valid 16-digit sandbox card.' });
      return;
    }
    if (method === 'UPI' && (!upiId.trim() || !upiId.includes('@'))) {
      addToast({ variant: 'error', title: 'Invalid UPI ID', description: 'Enter a valid VPA like success@upi.' });
      return;
    }
    if (method === 'WALLET' && !walletId.trim()) {
      addToast({ variant: 'error', title: 'Select a wallet or bank' });
      return;
    }

    const details =
      method === 'CARD'
        ? { cardNumber: cleanCard, cardExpiry, cardCvv }
        : method === 'UPI'
          ? { upiId: upiId.trim() }
          : { walletId };

    setLastInstrumentLabel(maskInstrument(method, details));
    setSubmitting(true);

    try {
      const res = await checkoutApi.pay(sessionToken, idempotencyKeyRef.current, {
        paymentMethod: method,
        paymentDetails: details,
      });
      setPayment(res);
    } catch (err) {
      addToast({
        variant: 'error',
        title: 'Payment submission error',
        description: err instanceof Error ? err.message : 'Unable to process payment.',
      });
    } finally {
      setSubmitting(false);
    }
  };

  const applyPreset = async (
    preset: 'success_card' | 'declined_card' | 'instant_upi' | 'pending_upi' | 'failover_99',
  ) => {
    if (preset === 'success_card') {
      setMethod('CARD');
      setCardHolder('Aarav Sharma');
      setCardNumber('4111 1111 1111 1111');
      setCardExpiry('12/28');
      setCardCvv('123');
    } else if (preset === 'declined_card') {
      setMethod('CARD');
      setCardHolder('Test Declined');
      setCardNumber('4000 0000 0000 0002');
      setCardExpiry('12/28');
      setCardCvv('999');
    } else if (preset === 'instant_upi') {
      setMethod('UPI');
      setUpiId('success@upi');
    } else if (preset === 'pending_upi') {
      setMethod('UPI');
      setUpiId('pending@upi');
    } else if (preset === 'failover_99') {
      const amountStr = session ? Number(session.amount).toFixed(2) : '';
      if (amountStr.endsWith('.99')) {
        setMethod('CARD');
        setCardHolder('Failover Tester');
        setCardNumber('4111 1111 1111 1111');
        setCardExpiry('12/28');
        setCardCvv('123');
        addToast({
          variant: 'info',
          title: 'Failover .99 session ready',
          description: 'Primary PSP will timeout on attempt #1 and automatically recover on fallback.',
        });
      } else {
        setCreatingFailover(true);
        try {
          const cur = session?.currency || 'INR';
          const created = await merchantApi.createSession({
            amount: 499.99,
            currency: cur,
            orderReference: generateOrderRef(),
          });
          addToast({
            variant: 'info',
            title: `Loaded ${formatCurrency(499.99, cur)} failover session`,
            description: 'Amounts ending in .99 trigger primary PSP timeout & automatic failover.',
          });
          navigate(`/checkout/${created.sessionToken}`, { state: { preset: 'failover' } });
        } catch (err) {
          addToast({
            variant: 'error',
            title: 'Could not create .99 failover session',
            description: err instanceof Error ? err.message : 'Check backend connection.',
          });
        } finally {
          setCreatingFailover(false);
        }
      }
    }
  };

  const resetForRetry = () => {
    idempotencyKeyRef.current = generateIdempotencyKey('chk');
    setPayment(null);
  };

  if (loadingSession) {
    return (
      <main className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
        <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
          <div className="lg:col-span-5">
            <SkeletonBlock className="h-72 w-full rounded-2xl" />
          </div>
          <div className="lg:col-span-7">
            <SkeletonBlock className="h-96 w-full rounded-2xl" />
          </div>
        </div>
      </main>
    );
  }

  if (sessionError || !session) {
    return (
      <main className="mx-auto max-w-lg px-4 py-16 text-center">
        <div className="rounded-2xl border border-rose-200 bg-white p-8 shadow-card">
          <XCircle className="mx-auto h-10 w-10 text-rose-500" />
          <h1 className="mt-4 text-lg font-semibold text-slate-900">Checkout Session Unavailable</h1>
          <p className="mt-2 text-sm text-slate-600">{sessionError || 'Session expired or invalid.'}</p>
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <button
              type="button"
              onClick={() => navigate('/checkout')}
              className="rounded-xl bg-navy-700 px-4 py-2.5 text-xs font-semibold text-white hover:bg-navy-800"
            >
              Launch Fresh Demo Session
            </button>
            <Link
              to="/dashboard"
              className="rounded-xl border border-slate-200 px-4 py-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Back to Merchant Console
            </Link>
          </div>
        </div>
      </main>
    );
  }

  const cardBrand = detectCardBrand(cardNumber);

  return (
    <main className="mx-auto max-w-5xl px-4 py-8 sm:px-6 lg:py-12">
      <div className="grid grid-cols-1 items-start gap-8 lg:grid-cols-12">
        {/* Left / Top Order Summary Card */}
        <section className="lg:col-span-5">
          <div className="rounded-2xl border border-slate-200/90 bg-white p-6 shadow-card">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-3">
                <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-navy-700 text-sm font-bold text-white shadow-sm">
                  DS
                </div>
                <div>
                  <h1 className="text-base font-bold text-slate-900">Demo Store</h1>
                  <p className="text-xs text-slate-500">{session.merchantName} • Verified Checkout</p>
                </div>
              </div>
              <span className="rounded-full bg-slate-100 px-2.5 py-1 font-mono text-[10px] font-semibold text-slate-600">
                TEST
              </span>
            </div>

            <div className="mt-6 border-t border-slate-100 pt-5">
              <div className="text-xs font-medium text-slate-500">Total Payable</div>
              <div className="mt-1 flex items-baseline gap-2">
                <span className="text-3xl font-bold tracking-tight text-slate-900">
                  {formatCurrency(session.amount, session.currency)}
                </span>
                <span className="font-mono text-xs font-medium text-slate-500">{session.currency}</span>
              </div>
            </div>

            {/* Item Summary */}
            <div className="mt-6 space-y-3 rounded-xl bg-slate-50 p-4 text-xs">
              <div className="flex items-center justify-between">
                <span className="text-slate-500">Order Reference</span>
                <span className="font-mono font-semibold text-slate-800">
                  {session.orderReference || 'ORD-SANDBOX'}
                </span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-600">Digital Sandbox Order (1×)</span>
                <span className="font-mono text-slate-800">
                  {formatCurrency(session.amount, session.currency)}
                </span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-500">Processing Fee</span>
                <span className="font-mono text-emerald-700">FREE</span>
              </div>
              <div className="flex items-center justify-between border-t border-slate-200/80 pt-2.5 font-semibold text-slate-900">
                <span>Total Due</span>
                <span className="font-mono">{formatCurrency(session.amount, session.currency)}</span>
              </div>
            </div>

            <div className="mt-5 flex items-center gap-2 text-[11px] text-slate-500">
              <Lock className="h-3.5 w-3.5 text-emerald-600" />
              <span>256-bit TLS encrypted • Scoped session token</span>
            </div>
          </div>
        </section>

        {/* Right Payment / Receipt Panel */}
        <section className="lg:col-span-7">
          <div className="rounded-2xl border border-slate-200/90 bg-white p-6 shadow-card sm:p-7">
            {/* PROCESSING STATE (pending@upi live polling) */}
            {payment?.status === 'PROCESSING' ? (
              <div className="py-10 text-center">
                <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-amber-50 ring-8 ring-amber-50/60">
                  <Loader2 className="h-7 w-7 animate-spin text-amber-600" />
                </div>
                <h2 className="mt-5 text-lg font-bold text-slate-900">Confirming Your Payment…</h2>
                <p className="mx-auto mt-2 max-w-sm text-sm text-slate-600">
                  Approve the collect request in your UPI app. This page updates automatically once settled.
                </p>
                <div className="mt-6 inline-flex items-center gap-2 rounded-full border border-amber-200 bg-amber-50 px-3.5 py-1.5 font-mono text-xs text-amber-800">
                  <RefreshCw className="h-3.5 w-3.5 animate-spin" />
                  STATUS: PROCESSING • Live polling active
                </div>
                <div className="mt-6 font-mono text-xs text-slate-400">Ref: {payment.paymentId}</div>
              </div>
            ) : payment && PAID_STATUSES.includes(payment.status) ? (
              /* RECEIPT STATE (zero PSP internals exposed) */
              <div className="py-4">
                <div className="flex flex-col items-center text-center">
                  <div className="flex h-14 w-14 items-center justify-center rounded-full bg-emerald-50 ring-8 ring-emerald-50/70">
                    <CheckCircle2 className="h-8 w-8 text-emerald-600" />
                  </div>
                  <h2 className="mt-4 text-xl font-bold text-slate-900">Payment Successful</h2>
                  <p className="mt-1 text-sm text-slate-600">
                    Thank you! Your payment to <span className="font-semibold text-slate-900">Demo Store</span> is complete.
                  </p>
                </div>

                <div className="mt-6 space-y-3 rounded-xl border border-slate-200 bg-slate-50/70 p-5 text-xs">
                  <div className="flex items-center justify-between">
                    <span className="text-slate-500">Status</span>
                    <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 font-mono text-[11px] font-semibold text-emerald-700">
                      <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />
                      {payment.status}
                    </span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-slate-500">Transaction ID</span>
                    <span className="font-mono font-medium text-slate-900">{payment.paymentId}</span>
                  </div>
                  {payment.orderReference && (
                    <div className="flex items-center justify-between">
                      <span className="text-slate-500">Order Reference</span>
                      <span className="font-mono text-slate-800">{payment.orderReference}</span>
                    </div>
                  )}
                  <div className="flex items-center justify-between">
                    <span className="text-slate-500">Payment Method</span>
                    <span className="font-medium text-slate-800">
                      {lastInstrumentLabel || payment.paymentMethod}
                    </span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-slate-500">Timestamp</span>
                    <span className="font-mono text-slate-700">
                      {formatTimestamp(payment.updatedAt || payment.createdAt)}
                    </span>
                  </div>
                  {Number(payment.refundedAmount) > 0 && (
                    <div className="flex items-center justify-between">
                      <span className="text-slate-500">Refunded</span>
                      <span className="font-mono text-indigo-700">
                        {formatCurrency(payment.refundedAmount, payment.currency)}
                      </span>
                    </div>
                  )}
                  <div className="flex items-center justify-between border-t border-slate-200 pt-3 text-sm font-bold text-slate-900">
                    <span>Amount Paid</span>
                    <span className="font-mono">{formatCurrency(payment.amount, payment.currency)}</span>
                  </div>
                </div>

                <div className="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-5">
                  <button
                    type="button"
                    onClick={() => navigate('/checkout')}
                    className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    New Sandbox Checkout
                  </button>
                  <Link
                    to={`/dashboard?inspect=${payment.paymentId}`}
                    className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                  >
                    Back to Merchant Console &amp; Inspect Trace
                    <ArrowRight className="h-3.5 w-3.5" />
                  </Link>
                </div>
              </div>
            ) : payment?.status === 'FAILED' ? (
              /* ACTIONABLE RETRY SCREEN (never exposes PSP names) */
              <div className="py-4">
                <div className="flex flex-col items-center text-center">
                  <div className="flex h-14 w-14 items-center justify-center rounded-full bg-rose-50 ring-8 ring-rose-50/70">
                    <XCircle className="h-8 w-8 text-rose-600" />
                  </div>
                  <h2 className="mt-4 text-xl font-bold text-slate-900">Payment Could Not Be Completed</h2>
                  <p className="mt-1.5 max-w-md text-sm text-slate-600">
                    {payment.errorCode === 'INSUFFICIENT_FUNDS'
                      ? 'Your payment instrument was declined due to insufficient funds. Please try another card, UPI ID, or wallet.'
                      : 'We were unable to authorize this payment right now. No amount has been charged.'}
                  </p>
                </div>

                <div className="mt-6 space-y-2.5 rounded-xl border border-rose-200 bg-rose-50/50 p-4 text-xs">
                  <div className="flex items-center justify-between">
                    <span className="text-rose-700">Decline Code</span>
                    <span className="font-mono font-semibold text-rose-800">
                      {payment.errorCode || 'PAYMENT_FAILED'}
                    </span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-rose-700">Reference ID</span>
                    <span className="font-mono text-rose-900">{payment.paymentId}</span>
                  </div>
                </div>

                <div className="mt-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <button
                    type="button"
                    onClick={resetForRetry}
                    className="inline-flex items-center justify-center gap-2 rounded-xl bg-navy-700 px-5 py-2.5 text-xs font-semibold text-white hover:bg-navy-800"
                  >
                    <RefreshCw className="h-3.5 w-3.5" />
                    Retry With Another Method
                  </button>
                  <Link
                    to={`/dashboard?inspect=${payment.paymentId}`}
                    className="inline-flex items-center justify-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-700"
                  >
                    Back to Merchant Console &amp; Inspect Trace
                    <ArrowRight className="h-3.5 w-3.5" />
                  </Link>
                </div>
              </div>
            ) : (
              /* PAYMENT FORM */
              <form onSubmit={handlePaySubmit}>
                <div className="flex items-center justify-between">
                  <h2 className="text-base font-semibold text-slate-900">Select Payment Method</h2>
                  <span className="font-mono text-[11px] text-slate-400">
                    {sessionToken?.slice(0, 14)}…
                  </span>
                </div>

                {/* Payment Method Selector Tabs */}
                <div className="mt-4 grid grid-cols-3 gap-2 rounded-xl bg-slate-100 p-1">
                  {(['CARD', 'UPI', 'WALLET'] as PaymentMethod[]).map((m) => {
                    const enabled = session.enabledPaymentMethods.includes(m);
                    const active = method === m;
                    return (
                      <button
                        key={m}
                        type="button"
                        disabled={!enabled}
                        onClick={() => setMethod(m)}
                        className={`flex items-center justify-center gap-1.5 rounded-lg px-3 py-2.5 text-xs font-semibold transition-all ${
                          active
                            ? 'bg-white text-navy-700 shadow-sm ring-1 ring-slate-200/80'
                            : 'text-slate-600 hover:text-slate-900 disabled:opacity-40'
                        }`}
                      >
                        {m === 'CARD' && <CreditCard className="h-3.5 w-3.5" />}
                        {m === 'UPI' && <Smartphone className="h-3.5 w-3.5" />}
                        {m === 'WALLET' && <Wallet className="h-3.5 w-3.5" />}
                        <span>{m === 'WALLET' ? 'Wallet / Bank' : m}</span>
                      </button>
                    );
                  })}
                </div>

                {/* Method Inputs */}
                <div className="mt-5">
                  {method === 'CARD' && (
                    <div className="space-y-4">
                      <div>
                        <label className="block text-xs font-medium text-slate-700">Cardholder Name</label>
                        <input
                          type="text"
                          value={cardHolder}
                          onChange={(e) => setCardHolder(e.target.value)}
                          placeholder="Name on card"
                          required
                          className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                        />
                      </div>
                      <div>
                        <div className="flex items-center justify-between">
                          <label className="block text-xs font-medium text-slate-700">Card Number</label>
                          <span className="rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-slate-600">
                            {cardBrand}
                          </span>
                        </div>
                        <input
                          type="text"
                          inputMode="numeric"
                          value={cardNumber}
                          onChange={(e) => setCardNumber(formatCardNumber(e.target.value))}
                          placeholder="4111 1111 1111 1111"
                          required
                          className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 font-mono text-sm tracking-wider text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                        />
                      </div>
                      <div className="grid grid-cols-2 gap-4">
                        <div>
                          <label className="block text-xs font-medium text-slate-700">Expiry (MM/YY)</label>
                          <input
                            type="text"
                            inputMode="numeric"
                            value={cardExpiry}
                            onChange={(e) => setCardExpiry(formatExpiry(e.target.value))}
                            placeholder="12/28"
                            required
                            className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 font-mono text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                          />
                        </div>
                        <div>
                          <label className="block text-xs font-medium text-slate-700">CVV</label>
                          <input
                            type="password"
                            inputMode="numeric"
                            maxLength={4}
                            value={cardCvv}
                            onChange={(e) => setCardCvv(e.target.value.replace(/\D/g, '').slice(0, 4))}
                            placeholder="123"
                            required
                            className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 font-mono text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                          />
                        </div>
                      </div>
                    </div>
                  )}

                  {method === 'UPI' && (
                    <div className="space-y-4">
                      <div>
                        <div className="flex items-center justify-between">
                          <label className="block text-xs font-medium text-slate-700">UPI ID (VPA)</label>
                          <button
                            type="button"
                            onClick={() => setShowQr((prev) => !prev)}
                            className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
                          >
                            <QrCode className="h-3.5 w-3.5" />
                            {showQr ? 'Hide QR Preview' : 'Show QR Preview'}
                          </button>
                        </div>
                        <input
                          type="text"
                          value={upiId}
                          onChange={(e) => setUpiId(e.target.value)}
                          placeholder="username@upi"
                          required
                          className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 font-mono text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                        />
                        <p className="mt-1.5 text-[11px] text-slate-500">
                          Instant confirmation for <code className="font-mono text-slate-700">success@upi</code> or async webhook flow for <code className="font-mono text-slate-700">pending@upi</code>.
                        </p>
                      </div>

                      {showQr && (
                        <div className="flex flex-col items-center gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4 sm:flex-row">
                          <SimulatedQrSvg />
                          <div className="text-center sm:text-left">
                            <div className="text-xs font-semibold text-slate-900">
                              Scan &amp; Pay {formatCurrency(session.amount, session.currency)}
                            </div>
                            <p className="mt-1 text-xs text-slate-500">
                              Simulated QR payload for <span className="font-mono">{upiId || 'sandbox@upi'}</span>. Click Pay Now below to submit the sandbox UPI collect.
                            </p>
                          </div>
                        </div>
                      )}
                    </div>
                  )}

                  {method === 'WALLET' && (
                    <div className="space-y-2.5">
                      <label className="block text-xs font-medium text-slate-700">
                        Choose Sandbox Wallet or NetBanking
                      </label>
                      <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                        {WALLET_OPTIONS.map((opt) => {
                          const selected = walletId === opt.id;
                          return (
                            <button
                              key={opt.id}
                              type="button"
                              onClick={() => setWalletId(opt.id)}
                              className={`flex items-center justify-between rounded-xl border p-3 text-left transition-all ${
                                selected
                                  ? 'border-indigo-600 bg-indigo-50/50 ring-1 ring-indigo-600'
                                  : 'border-slate-200 hover:border-slate-300 hover:bg-slate-50'
                              }`}
                            >
                              <div className="flex items-center gap-2.5">
                                <Building2 className={`h-4 w-4 ${selected ? 'text-indigo-600' : 'text-slate-400'}`} />
                                <div>
                                  <div className="text-xs font-semibold text-slate-900">{opt.name}</div>
                                  <div className="text-[11px] text-slate-500">{opt.sub}</div>
                                </div>
                              </div>
                              <span
                                className={`rounded px-1.5 py-0.5 font-mono text-[9px] font-semibold ${
                                  opt.tag === 'TEST FAIL'
                                    ? 'bg-rose-100 text-rose-700'
                                    : 'bg-slate-100 text-slate-600'
                                }`}
                              >
                                {opt.tag}
                              </span>
                            </button>
                          );
                        })}
                      </div>
                    </div>
                  )}
                </div>

                {/* 1-Click Sandbox Test Helper Chips */}
                <div className="mt-6 rounded-xl border border-slate-200/80 bg-slate-50/80 p-3.5">
                  <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <Sparkles className="h-3.5 w-3.5 text-indigo-500" />
                    1-Click Sandbox Test Credentials
                  </div>
                  <div className="mt-2.5 flex flex-wrap gap-1.5">
                    <button
                      type="button"
                      onClick={() => applyPreset('success_card')}
                      className="rounded-full border border-emerald-200 bg-white px-2.5 py-1 font-mono text-[11px] font-medium text-emerald-700 transition-colors hover:bg-emerald-50"
                    >
                      Success Card (4111...1111)
                    </button>
                    <button
                      type="button"
                      onClick={() => applyPreset('declined_card')}
                      className="rounded-full border border-rose-200 bg-white px-2.5 py-1 font-mono text-[11px] font-medium text-rose-700 transition-colors hover:bg-rose-50"
                    >
                      Declined Card (4000...0002)
                    </button>
                    <button
                      type="button"
                      onClick={() => applyPreset('instant_upi')}
                      className="rounded-full border border-indigo-200 bg-white px-2.5 py-1 font-mono text-[11px] font-medium text-indigo-700 transition-colors hover:bg-indigo-50"
                    >
                      Instant UPI (success@upi)
                    </button>
                    <button
                      type="button"
                      onClick={() => applyPreset('pending_upi')}
                      className="rounded-full border border-amber-200 bg-white px-2.5 py-1 font-mono text-[11px] font-medium text-amber-700 transition-colors hover:bg-amber-50"
                    >
                      Async Delayed UPI (pending@upi)
                    </button>
                    {isAuthenticated && (
                    <button
                      type="button"
                      disabled={creatingFailover}
                      onClick={() => applyPreset('failover_99')}
                      className="inline-flex items-center gap-1 rounded-full border border-slate-300 bg-white px-2.5 py-1 font-mono text-[11px] font-medium text-slate-700 transition-colors hover:bg-slate-100 disabled:opacity-50"
                    >
                      {creatingFailover && <Loader2 className="h-3 w-3 animate-spin" />}
                      Trigger Failover (.99 Amount)
                    </button>
                    )}
                  </div>
                </div>

                {/* Submit Button */}
                <button
                  type="submit"
                  disabled={submitting}
                  className="mt-6 flex w-full items-center justify-center gap-2 rounded-xl bg-navy-700 px-5 py-3.5 text-sm font-semibold text-white shadow-sm transition-all hover:bg-navy-800 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {submitting ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      Processing Payment…
                    </>
                  ) : (
                    <>
                      <Shield className="h-4 w-4" />
                      Pay {formatCurrency(session.amount, session.currency)}
                    </>
                  )}
                </button>
              </form>
            )}
          </div>
        </section>
      </div>
    </main>
  );
}
