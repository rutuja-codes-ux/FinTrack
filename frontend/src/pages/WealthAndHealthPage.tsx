import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid
} from 'recharts';
import { Activity, Award, Mail, Plus, ShieldAlert, Sparkles, Trash2, TrendingUp } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, formatCurrency } from '@/lib/utils';
import { useUIStore } from '@/store/useAppStore';
import { GlassCard, GlassButton, GlassInput, GlassSelect, GlassSheet } from '@/components/glass';
import { Badge, EmptyState } from '@/components/ui/Feedback';
import { AnimatedCurrency } from '@/components/ui/AnimatedCurrency';

interface NetWorthSummary {
  currency: string;
  accountsTotal: number;
  assetsTotal: number;
  totalAssets: number;
  cardsDebt: number;
  loansDebt: number;
  totalLiabilities: number;
  netWorth: number;
  assets: { id: string; name: string; assetType: string; currentValue: number; convertedValue: number; currency: string }[];
  timeline: { label: string; totalAssets: number; totalLiabilities: number; netWorth: number }[];
}

interface HealthScore {
  score: number;
  grade: string;
  emergencyMonthsCovered: number;
  recommendedEmergencyFund: number;
  factors: { name: string; score: number; maxScore: number; status: string; tip: string }[];
}

interface Digest {
  period: string;
  currency: string;
  totalIncome: number;
  totalExpense: number;
  netSaved: number;
  wins: string[];
  warnings: string[];
  upcomingBills: { id: string; title: string; amount: number; currency: string; nextDueDate: string }[];
}

export function WealthAndHealthPage() {
  const { pushToast, hideBalances } = useUIStore();
  const queryClient = useQueryClient();
  const [assetModal, setAssetModal] = useState(false);
  const [assetName, setAssetName] = useState('');
  const [assetType, setAssetType] = useState('INVESTMENT');
  const [assetVal, setAssetVal] = useState('100000');
  const [digestPeriod, setDigestPeriod] = useState<'weekly' | 'monthly'>('weekly');

  const { data: nw } = useQuery({
    queryKey: ['net-worth'],
    queryFn: async () => (await api.get<NetWorthSummary>('/wealth/net-worth')).data
  });

  const { data: health } = useQuery({
    queryKey: ['health-score'],
    queryFn: async () => (await api.get<HealthScore>('/wealth/health-score')).data
  });

  const { data: digest } = useQuery({
    queryKey: ['digest', digestPeriod],
    queryFn: async () => (await api.get<Digest>(`/wealth/digest?period=${digestPeriod}`)).data
  });

  const addAsset = useMutation({
    mutationFn: () =>
      api.post('/wealth/assets', {
        name: assetName,
        assetType,
        currentValue: Number(assetVal),
        currency: nw?.currency || 'USD'
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['net-worth'] });
      queryClient.invalidateQueries({ queryKey: ['health-score'] });
      setAssetModal(false);
      setAssetName('');
      pushToast({ title: 'Asset added to net worth', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteAsset = useMutation({
    mutationFn: (id: string) => api.delete(`/wealth/assets/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['net-worth'] });
      queryClient.invalidateQueries({ queryKey: ['health-score'] });
    }
  });

  const deliverDigest = useMutation({
    mutationFn: () => api.post(`/wealth/digest/deliver?period=${digestPeriod}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
      pushToast({ title: 'Digest sent to Notification Center & Email', variant: 'success' });
    }
  });

  const blur = hideBalances ? 'blur-md select-none' : '';

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">Net Worth, Health Score &amp; Digest</h1>
          <p className="text-sm text-muted-foreground">Track assets minus liabilities, financial wellness (0–100), and smart digests.</p>
        </div>
        <GlassButton onClick={() => setAssetModal(true)}>
          <Plus className="h-4 w-4" /> Add Asset
        </GlassButton>
      </div>

      {/* Net Worth Hero + Timeline */}
      {nw && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <GlassCard refract scrim className="p-6 space-y-4">
            <span className="text-xs font-bold uppercase tracking-wider text-primary flex items-center gap-1.5">
              <TrendingUp className="h-4 w-4" /> Total Net Worth
            </span>
            <div className={cn('text-3xl font-extrabold tracking-tight', blur)}>
              <AnimatedCurrency value={nw.netWorth} currency={nw.currency} />
            </div>
            <div className={cn('grid grid-cols-2 gap-3 pt-2 border-t border-border/50 text-xs', blur)}>
              <div>
                <span className="text-muted-foreground block">Total Assets</span>
                <strong className="text-emerald-600 dark:text-emerald-400 tabular-nums">
                  {formatCurrency(nw.totalAssets, nw.currency)}
                </strong>
              </div>
              <div>
                <span className="text-muted-foreground block">Total Liabilities</span>
                <strong className="text-rose-600 dark:text-rose-400 tabular-nums">
                  {formatCurrency(nw.totalLiabilities, nw.currency)}
                </strong>
              </div>
            </div>
            <div className="space-y-1.5 pt-2">
              {nw.assets.map((a) => (
                <div key={a.id} className="flex items-center justify-between text-xs rounded-xl bg-card/50 px-3 py-2">
                  <span>
                    <strong>{a.name}</strong> · {a.assetType}
                  </span>
                  <div className="flex items-center gap-2">
                    <span className={cn('font-bold tabular-nums', blur)}>
                      {formatCurrency(a.convertedValue, nw.currency)}
                    </span>
                    <button
                      type="button"
                      onClick={() => deleteAsset.mutate(a.id)}
                      aria-label={`Delete asset ${a.name}`}
                      className="text-muted-foreground hover:text-rose-500"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </GlassCard>

          <GlassCard className="lg:col-span-2 p-6">
            <h2 className="font-bold mb-1">Net Worth Timeline</h2>
            <p className="text-xs text-muted-foreground mb-4">Assets vs Liabilities progression</p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={nw.timeline}>
                  <defs>
                    <linearGradient id="nwGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#4F46E5" stopOpacity={0.4} />
                      <stop offset="95%" stopColor="#4F46E5" stopOpacity={0} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border) / 0.6)" vertical={false} />
                  <XAxis dataKey="label" tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                  <YAxis tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                  <Tooltip formatter={(v: number) => (hideBalances ? '••••' : formatCurrency(v, nw.currency))} />
                  <Area type="monotone" dataKey="netWorth" name="Net Worth" stroke="#4F46E5" strokeWidth={2.5} fill="url(#nwGrad)" />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          </GlassCard>
        </div>
      )}

      {/* Financial Health Score */}
      {health && (
        <GlassCard className="p-6 space-y-5">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-center gap-4">
              <div className="flex h-20 w-20 items-center justify-center rounded-3xl bg-primary/15 border border-primary/30 text-center">
                <div>
                  <span className="text-2xl font-extrabold text-primary tabular-nums">{health.score}</span>
                  <span className="block text-[10px] font-bold uppercase text-muted-foreground">/ 100</span>
                </div>
              </div>
              <div>
                <h2 className="text-lg font-extrabold flex items-center gap-2">
                  <Activity className="h-5 w-5 text-primary" /> Financial Health: {health.grade}
                </h2>
                <p className="text-xs text-muted-foreground mt-0.5 tabular-nums">
                  Emergency Buffer: {health.emergencyMonthsCovered} months · Recommended 6x Target:{' '}
                  {formatCurrency(health.recommendedEmergencyFund, nw?.currency || 'USD')}
                </p>
              </div>
            </div>
            <Badge variant={health.score >= 70 ? 'success' : 'warning'}>{health.grade}</Badge>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-5 gap-3">
            {health.factors.map((f) => (
              <div key={f.name} className="rounded-2xl border border-border/60 bg-card/45 p-3.5 space-y-2">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-bold">{f.name}</span>
                  <span className="text-xs font-extrabold tabular-nums text-primary">
                    {f.score}/{f.maxScore}
                  </span>
                </div>
                <div className="h-1.5 rounded-full bg-muted overflow-hidden">
                  <div
                    className={cn('h-full rounded-full', f.status === 'GOOD' ? 'bg-emerald-500' : 'bg-amber-500')}
                    style={{ width: `${(f.score / f.maxScore) * 100}%` }}
                  />
                </div>
                <p className="text-[11px] text-muted-foreground">{f.tip}</p>
              </div>
            ))}
          </div>
        </GlassCard>
      )}

      {/* Weekly & Monthly Digest */}
      {digest && (
        <GlassCard className="p-6 space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <h2 className="text-lg font-extrabold flex items-center gap-2">
                <Sparkles className="h-5 w-5 text-primary" /> Smart Financial Digest
              </h2>
              <p className="text-xs text-muted-foreground">Wins, warnings &amp; upcoming bills summary</p>
            </div>
            <div className="flex items-center gap-2">
              <GlassSelect
                value={digestPeriod}
                onChange={(e) => setDigestPeriod(e.target.value as 'weekly' | 'monthly')}
                className="w-32 min-h-[38px]"
              >
                <option value="weekly">Weekly</option>
                <option value="monthly">Monthly</option>
              </GlassSelect>
              <GlassButton size="sm" onClick={() => deliverDigest.mutate()} disabled={deliverDigest.isPending}>
                <Mail className="h-3.5 w-3.5" /> Send Digest
              </GlassButton>
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-xs">
            <div className="rounded-2xl border border-emerald-500/30 bg-emerald-500/10 p-4 space-y-2">
              <span className="font-bold text-emerald-600 dark:text-emerald-400 flex items-center gap-1.5">
                <Award className="h-4 w-4" /> Wins
              </span>
              {digest.wins.length === 0 ? (
                <p className="text-muted-foreground">Log transactions to unlock period wins.</p>
              ) : (
                digest.wins.map((w, i) => <p key={i}>• {w}</p>)
              )}
            </div>
            <div className="rounded-2xl border border-amber-500/30 bg-amber-500/10 p-4 space-y-2">
              <span className="font-bold text-amber-600 dark:text-amber-400 flex items-center gap-1.5">
                <ShieldAlert className="h-4 w-4" /> Warnings
              </span>
              {digest.warnings.length === 0 ? (
                <p className="text-muted-foreground">No budget warnings this period.</p>
              ) : (
                digest.warnings.map((w, i) => <p key={i}>• {w}</p>)
              )}
            </div>
            <div className="rounded-2xl border border-border/60 bg-card/45 p-4 space-y-2">
              <span className="font-bold">Next 7 Days Upcoming Bills</span>
              {digest.upcomingBills.length === 0 ? (
                <p className="text-muted-foreground">No bills due in the next 7 days.</p>
              ) : (
                digest.upcomingBills.map((b) => (
                  <p key={b.id} className="tabular-nums">
                    • {b.title}: {formatCurrency(b.amount, b.currency)} ({b.nextDueDate})
                  </p>
                ))
              )}
            </div>
          </div>
        </GlassCard>
      )}

      <GlassSheet open={assetModal} onClose={() => setAssetModal(false)} title="Add Wealth Asset">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Asset Name</label>
            <GlassInput placeholder="e.g. Mutual Funds, Sovereign Gold" value={assetName} onChange={(e) => setAssetName(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Asset Category</label>
            <GlassSelect value={assetType} onChange={(e) => setAssetType(e.target.value)} className="mt-1">
              <option value="INVESTMENT">Investments / Stocks / Mutual Funds</option>
              <option value="GOLD">Gold</option>
              <option value="PROPERTY">Property / Real Estate</option>
              <option value="BANK">Fixed Deposit / Bank</option>
              <option value="CASH">Cash</option>
              <option value="OTHER">Other Asset</option>
            </GlassSelect>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Current Market Value</label>
            <GlassInput type="number" min="0" placeholder="e.g. 250000" value={assetVal} onChange={(e) => setAssetVal(e.target.value)} className="mt-1" />
          </div>
          <GlassButton className="w-full" disabled={!assetName.trim()} onClick={() => addAsset.mutate()}>
            Save Asset
          </GlassButton>
        </div>
      </GlassSheet>
    </div>
  );
}
