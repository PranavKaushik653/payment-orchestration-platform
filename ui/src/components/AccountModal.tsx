import { useEffect, useState } from 'react';
import { Check, Copy, Eye, EyeOff, KeyRound, Loader2, RefreshCw, X } from 'lucide-react';
import { accountApi } from '../api/client';
import type { AccountResponse } from '../types/api';
import { useToast } from './ToastContext';

export function AccountModal({ onClose }: { onClose: () => void }) {
  const { addToast } = useToast();
  const [account, setAccount] = useState<AccountResponse | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [newKey, setNewKey] = useState<string | null>(null);
  const [rotating, setRotating] = useState(false);
  const [webhookUrl, setWebhookUrl] = useState('');
  const [savingUrl, setSavingUrl] = useState(false);
  const [showSecret, setShowSecret] = useState(false);
  const [copied, setCopied] = useState<string | null>(null);

  useEffect(() => {
    accountApi
      .get()
      .then((a) => {
        setAccount(a);
        setWebhookUrl(a.webhookUrl ?? '');
      })
      .catch((e) => setLoadError(e instanceof Error ? e.message : 'Could not load your account.'));
  }, []);

  const copy = async (label: string, value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(label);
      window.setTimeout(() => setCopied(null), 1500);
    } catch {
      addToast({ variant: 'error', title: 'Copy failed', description: 'Select the value and copy it manually.' });
    }
  };

  const rotate = async () => {
    const hadKey = Boolean(account?.apiKeyPrefix);
    if (hadKey && !window.confirm('Generate a new API key? The current key stops working immediately.')) return;
    setRotating(true);
    try {
      const issued = await accountApi.rotateApiKey();
      setNewKey(issued.apiKey);
      setAccount((a) => (a ? { ...a, apiKeyPrefix: issued.prefix } : a));
    } catch (e) {
      addToast({ variant: 'error', title: 'Could not generate a key', description: e instanceof Error ? e.message : '' });
    } finally {
      setRotating(false);
    }
  };

  const saveUrl = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingUrl(true);
    try {
      const updated = await accountApi.setWebhookUrl(webhookUrl.trim() ? webhookUrl.trim() : null);
      setAccount(updated);
      setWebhookUrl(updated.webhookUrl ?? '');
      addToast({
        variant: 'success',
        title: updated.webhookUrl ? 'Webhook URL saved' : 'Webhook URL cleared',
        description: updated.webhookUrl ? 'Events are now delivered to your endpoint.' : 'Events go to the built-in sandbox inbox.',
      });
    } catch (e2) {
      addToast({ variant: 'error', title: 'Webhook URL rejected', description: e2 instanceof Error ? e2.message : '' });
    } finally {
      setSavingUrl(false);
    }
  };

  const mono = 'rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 font-mono text-[11px] text-slate-800 break-all';

  const CopyBtn = ({ label, value }: { label: string; value: string }) => (
    <button type="button" onClick={() => copy(label, value)} title="Copy"
      className="rounded-lg border border-slate-200 p-2 text-slate-500 hover:bg-slate-50 hover:text-slate-800">
      {copied === label ? <Check className="h-3.5 w-3.5 text-emerald-600" /> : <Copy className="h-3.5 w-3.5" />}
    </button>
  );

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4 backdrop-blur-[1px]">
      <div className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-slate-200 bg-white p-6 shadow-elevated">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold text-slate-900">Account &amp; API keys</h2>
          <button type="button" onClick={onClose} className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700">
            <X className="h-4 w-4" />
          </button>
        </div>

        {loadError && <p className="mt-4 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">{loadError}</p>}
        {!account && !loadError && <div className="mt-6 flex justify-center"><Loader2 className="h-5 w-5 animate-spin text-slate-400" /></div>}

        {account && (
          <div className="mt-4 space-y-5 text-xs">
            <div>
              <div className="text-slate-500">Merchant</div>
              <div className="mt-1 font-semibold text-slate-900">{account.name}</div>
              <div className="font-mono text-[11px] text-slate-500">{account.merchantId}</div>
            </div>

            <div>
              <div className="flex items-center justify-between">
                <span className="font-medium text-slate-700">Secret API key (server-to-server)</span>
                <button type="button" onClick={rotate} disabled={rotating}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-navy-700 px-3 py-1.5 text-[11px] font-semibold text-white hover:bg-navy-800 disabled:opacity-60">
                  {rotating ? <Loader2 className="h-3 w-3 animate-spin" /> : account.apiKeyPrefix ? <RefreshCw className="h-3 w-3" /> : <KeyRound className="h-3 w-3" />}
                  {account.apiKeyPrefix ? 'Rotate key' : 'Generate key'}
                </button>
              </div>
              <p className="mt-1 text-slate-500">
                Send it as <span className="font-mono">X-API-Key</span> from your backend. Only a hash is stored, so a key can be shown once.
              </p>
              {newKey ? (
                <div className="mt-2 rounded-lg border border-amber-200 bg-amber-50 p-3">
                  <div className="font-semibold text-amber-800">Copy this key now. It will not be shown again.</div>
                  <div className="mt-2 flex items-start gap-2">
                    <div className={`${mono} flex-1 bg-white`}>{newKey}</div>
                    <CopyBtn label="newkey" value={newKey} />
                  </div>
                </div>
              ) : (
                <div className={`mt-2 ${mono}`}>{account.apiKeyPrefix ? `${account.apiKeyPrefix}…` : 'No key generated yet'}</div>
              )}
            </div>

            <div>
              <div className="font-medium text-slate-700">Public key</div>
              <div className="mt-1 flex items-start gap-2">
                <div className={`${mono} flex-1`}>{account.publicKey}</div>
                <CopyBtn label="pk" value={account.publicKey} />
              </div>
            </div>

            <form onSubmit={saveUrl}>
              <label className="font-medium text-slate-700" htmlFor="wh">Webhook endpoint (https only)</label>
              <div className="mt-1 flex gap-2">
                <input id="wh" value={webhookUrl} onChange={(e) => setWebhookUrl(e.target.value)} maxLength={1024}
                  placeholder="https://your-server.example.com/webhooks"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-[11px] focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20" />
                <button type="submit" disabled={savingUrl}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-[11px] font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60">
                  {savingUrl ? 'Saving…' : 'Save'}
                </button>
              </div>
              <p className="mt-1 text-slate-500">Leave empty to use the built-in sandbox inbox. Private and internal addresses are blocked.</p>
            </form>

            <div>
              <div className="font-medium text-slate-700">Webhook signing secret</div>
              <p className="text-slate-500">Verify the <span className="font-mono">X-Webhook-Signature</span> header (HMAC-SHA256) with this.</p>
              <div className="mt-1 flex items-start gap-2">
                <div className={`${mono} flex-1`}>{showSecret ? account.webhookSecret : '•'.repeat(28)}</div>
                <button type="button" onClick={() => setShowSecret((v) => !v)} title={showSecret ? 'Hide' : 'Reveal'}
                  className="rounded-lg border border-slate-200 p-2 text-slate-500 hover:bg-slate-50">
                  {showSecret ? <EyeOff className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
                </button>
                <CopyBtn label="secret" value={account.webhookSecret} />
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
