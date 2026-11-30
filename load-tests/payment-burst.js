import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const SK = __ENV.API_KEY || 'sk_test_demo_secret';

export const options = {
    scenarios: {
        burst: {
            executor: 'ramping-arrival-rate',
            startRate: 5,
            timeUnit: '1s',
            preAllocatedVUs: 50,
            maxVUs: 300,
            stages: [
                { target: 30, duration: '20s' },
                { target: 80, duration: '30s' },
                { target: 0, duration: '10s' },
            ],
        },
    },
    thresholds: {
        http_req_failed: ['rate<0.02'],
        http_req_duration: ['p(95)<2000'],
        checks: ['rate>0.98'],
    },
};

// [method, paymentDetails, weight]  (all deterministic sandbox triggers)
const SCENARIOS = [
    ['CARD', { cardNumber: '4111111111111111' }, 40],   // success
    ['CARD', { cardNumber: '4000000000000002' }, 10],   // decline
    ['UPI',  { upiId: 'success@upi' }, 30],             // success
    ['UPI',  { upiId: 'fail@upi' }, 10],                // decline
    ['UPI',  { upiId: 'pending@upi' }, 10],             // async PROCESSING
];

function pick() {
    let r = Math.random() * 100;
    for (const s of SCENARIOS) { if ((r -= s[2]) < 0) return s; }
    return SCENARIOS[0];
}

function uuid() {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
        const r = (Math.random() * 16) | 0;
        return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
    });
}

export default function () {
    const json = { 'Content-Type': 'application/json' };

    // 1) merchant creates a session
    const session = http.post(`${BASE}/api/v1/checkout/sessions`, JSON.stringify({
        amount: (Math.floor(Math.random() * 90000) / 100 + 1).toFixed(2),   // never ends in .99 unless chance; fine
        currency: 'INR',
        orderReference: `ord_${uuid().slice(0, 8)}`,
        returnUrl: 'https://example.com/return',
    }), { headers: { ...json, 'X-API-Key': SK }, tags: { name: 'create_session' } });

    const ok = check(session, { 'session 201': (r) => r.status === 201 });
    if (!ok) return;
    const token = session.json('sessionToken');

    // 2) customer pays with the scoped token
    const [method, details] = pick();
    const pay = http.post(`${BASE}/api/v1/checkout/sessions/${token}/pay`,
        JSON.stringify({ paymentMethod: method, paymentDetails: details }),
        { headers: { ...json, 'Idempotency-Key': uuid() }, tags: { name: 'pay' } });

    check(pay, {
        'pay 201': (r) => r.status === 201,
        'status is terminal/processing': (r) => ['SUCCEEDED', 'FAILED', 'PROCESSING'].includes(r.json('status')),
    });
}