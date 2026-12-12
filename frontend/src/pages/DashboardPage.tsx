import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  XAxis,
  YAxis,
  Tooltip,
  PieChart,
  Pie,
  Cell,
  CartesianGrid
} from 'recharts';
import {
  ArrowDownLeft,
  ArrowUpRight,
  Plus,
  RefreshCw,
  Sparkles,
  TrendingUp,
  Wallet,
  ChevronRight,
  GripVertical,
  ArrowUp,
  ArrowDown
} from 'lucide-react';
import { api } from '@/lib/api';
import { cn, formatCurrency, formatDateShort } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { DashboardSummary } from '@/types/api';
import { GlassCard, GlassButton, GlassSkeleton } from '@/components/glass';
import { Badge, EmptyState } from '@/components/ui/Feedback';
import { AnimatedCurrency } from '@/components/ui/AnimatedCurrency';
import { OnboardingWizard } from '@/components/OnboardingWizard';
import { SafeToSpendHeroCard } from '@/components/SafeToSpendHeroCard';

type WidgetKey = 'charts' | 'insights_recent';

const DEFAULT_WIDGETS: WidgetKey[] = ['charts', 'insights_recent'];

export function DashboardPage() {
  const user = useAuthStore((s) => s.user);
  const { setQuickAddOpen, setBudgetMood, hideBalances } = useUIStore();
  const now = new Date();
  const [month, setMonth] = useState(now.getMonth() + 1);
  const [year, setYear] = useState(now.getFullYear());
  const [widgetOrder, setWidgetOrder] = useState<WidgetKey[]>(() => {
    try {
      const saved = localStorage.getItem('fintrack-dashboard-widgets');
      return saved ? (JSON.parse(saved) as WidgetKey[]) : DEFAULT_WIDGETS;
    } catch {
      return DEFAULT_WIDGETS;
    }
  });
  const [draggingWidget, setDraggingWidget] = useState<WidgetKey | null>(null);

  const { data, isLoading, isError, isFetching, refetch } = useQuery({
    queryKey: ['dashboard', month, year],
    queryFn: async () => (await api.get<DashboardSummary>(`/analytics/dashboard?month=${month}&year=${year}`)).data
  });

  // Dynamically shift backdrop gradient mood based on budget utilization
  useEffect(() => {
    if (!data?.budgetStatus?.length) {
      setBudgetMood('calm');
      return;
    }
    if (data.budgetStatus.some((b) => b.status === 'EXCEEDED')) {
      setBudgetMood('danger');
    } else if (data.budgetStatus.some((b) => b.status === 'WARNING')) {
      setBudgetMood('warning');
    } else {
      setBudgetMood('calm');
    }
  }, [data, setBudgetMood]);

  const moveWidget = (key: WidgetKey, dir: -1 | 1) => {
    const idx = widgetOrder.indexOf(key);
    const nextIdx = idx + dir;
    if (idx < 0 || nextIdx < 0 || nextIdx >= widgetOrder.length) return;
    const next = [...widgetOrder];
    [next[idx], next[nextIdx]] = [next[nextIdx], next[idx]];
    setWidgetOrder(next);
    localStorage.setItem('fintrack-dashboard-widgets', JSON.stringify(next));
  };

  const handleDropWidget = (target: WidgetKey) => {
    if (!draggingWidget || draggingWidget === target) return;
    const next = [...widgetOrder];
    const from = next.indexOf(draggingWidget);
    const to = next.indexOf(target);
    next.splice(from, 1);
    next.splice(to, 0, draggingWidget);
    setWidgetOrder(next);
    localStorage.setItem('fintrack-dashboard-widgets', JSON.stringify(next));
    setDraggingWidget(null);
  };

  const currency = data?.currency || user?.defaultCurrency || 'USD';
  const blurClass = hideBalances ? 'blur-md select-none transition-all' : 'transition-all';

  return (
    <motion.div
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.25 }}
      className="space-y-6"
    >
      <OnboardingWizard open={Boolean(user && !user.onboardingCompleted)} />

      {/* Header + Period Controls */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight">
            Hello, {user?.fullName?.split(' ')[0] || 'there'}
          </h1>
          <p className="text-sm text-muted-foreground">Here is your financial overview for this month.</p>
        </div>
        <div className="flex items-center gap-2">
          <select
            aria-label="Select month"
            value={month}
            onChange={(e) => setMonth(Number(e.target.value))}
            className="min-h-[40px] rounded-xl border border-border/70 bg-card/65 backdrop-blur-md px-3 text-xs font-semibold"
          >
            {Array.from({ length: 12 }, (_, i) => (
              <option key={i + 1} value={i + 1}>
                {new Date(2026, i, 1).toLocaleString('en-US', { month: 'long' })}
              </option>
            ))}
          </select>
          <select
            aria-label="Select year"
            value={year}
            onChange={(e) => setYear(Number(e.target.value))}
            className="min-h-[40px] rounded-xl border border-border/70 bg-card/65 backdrop-blur-md px-3 text-xs font-semibold"
          >
            {[year - 1, year, year + 1].map((y) => (
              <option key={y} value={y}>{y}</option>
            ))}
          </select>
          <GlassButton variant="glass" size="icon" onClick={() => refetch()} aria-label="Refresh dashboard">
            <RefreshCw className={cn('h-4 w-4', isFetching && 'animate-spin')} />
          </GlassButton>
        </div>
      </div>

      <SafeToSpendHeroCard />

      {/* Error Fallback */}
      {isError && (
        <GlassCard className="p-6 flex flex-col sm:flex-row items-center justify-between gap-4 border-rose-500/30 bg-rose-500/5">
          <div>
            <h2 className="text-sm font-bold">Could not load your financial overview</h2>
            <p className="text-xs text-muted-foreground">Please check your connection and try again.</p>
          </div>
          <GlassButton size="sm" onClick={() => refetch()}>Retry</GlassButton>
        </GlassCard>
      )}

      {/* First-Run Empty Guidance when user has no transactions yet */}
      {data && data.recentTransactions.length === 0 && (
        <GlassCard className="p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-primary/30 bg-primary/5">
          <div>
            <h2 className="text-base font-extrabold">Add your first transaction</h2>
            <p className="text-xs text-muted-foreground mt-0.5">
              Log an expense, income, or bank transfer to unlock cash flow trends, daily spend limits, and reports.
            </p>
          </div>
          <GlassButton onClick={() => setQuickAddOpen(true)}>
            <Plus className="h-4 w-4" /> Add First Transaction
          </GlassButton>
        </GlassCard>
      )}

      {/* Hero + KPI Grid */}
      {isLoading || !data ? (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
          <GlassSkeleton className="h-36 md:col-span-2 lg:col-span-1" />
          <GlassSkeleton className="h-36" />
          <GlassSkeleton className="h-36" />
          <GlassSkeleton className="h-36" />
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
          {/* High-Contrast LiquidGlass Hero Wallet Card */}
          <GlassCard
            refract
            interactive
            className="hero-wallet-card p-6 text-white border-white/25"
            style={{
              boxShadow: '0 18px 40px -12px rgba(55, 48, 163, 0.45)'
            }}
          >
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wider text-white/85">Total Net Balance</span>
              <Wallet className="h-5 w-5 text-white/85" />
            </div>
            <div className={cn('mt-3 text-3xl font-extrabold tracking-tight', blurClass)}>
              <AnimatedCurrency value={data.netBalance} currency={currency} />
            </div>
            <div className="mt-4 flex items-center gap-2">
              <button
                type="button"
                onClick={() => setQuickAddOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-xl bg-white/25 hover:bg-white/35 px-3 py-1.5 text-xs font-bold backdrop-blur-md transition-colors"
              >
                <Plus className="h-3.5 w-3.5" /> Add Entry
              </button>
              <Link
                to="/budgets"
                className="inline-flex items-center gap-1 rounded-xl bg-black/20 hover:bg-black/30 px-3 py-1.5 text-xs font-semibold backdrop-blur-md transition-colors"
              >
                Wallets
              </Link>
            </div>
          </GlassCard>

          <GlassCard interactive className="p-6">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Monthly Income</span>
              <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-emerald-500/20 text-emerald-500">
                <ArrowDownLeft className="h-4 w-4" />
              </span>
            </div>
            <div className={cn('mt-3 text-2xl font-extrabold text-emerald-600 dark:text-emerald-400', blurClass)}>
              <AnimatedCurrency value={data.monthlyIncome} currency={currency} />
            </div>
            <p className="mt-2 text-xs text-muted-foreground">All verified inflows this period</p>
          </GlassCard>

          <GlassCard interactive className="p-6">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Monthly Expense</span>
              <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-rose-500/20 text-rose-500">
                <ArrowUpRight className="h-4 w-4" />
              </span>
            </div>
            <div className={cn('mt-3 text-2xl font-extrabold text-rose-600 dark:text-rose-400', blurClass)}>
              <AnimatedCurrency value={data.monthlyExpense} currency={currency} />
            </div>
            <p className="mt-2 text-xs text-muted-foreground">
              Top category: {data.categoryBreakdown[0]?.categoryName || '—'}
            </p>
          </GlassCard>

          <GlassCard interactive className="p-6">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Savings Rate</span>
              <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-primary/20 text-primary">
                <TrendingUp className="h-4 w-4" />
              </span>
            </div>
            <div className="mt-3 flex items-baseline gap-2">
              <span className="text-2xl font-extrabold tabular-nums">{data.savingsRate}%</span>
              <Badge variant={data.savingsRate >= 20 ? 'success' : data.savingsRate >= 0 ? 'warning' : 'danger'}>
                {data.savingsRate >= 20 ? 'Healthy' : data.savingsRate >= 0 ? 'Fair' : 'Deficit'}
              </Badge>
            </div>
            <p className={cn('mt-2 text-xs text-muted-foreground tabular-nums', blurClass)}>
              Net saved: {formatCurrency(data.monthlySavings, currency)}
            </p>
          </GlassCard>
        </div>
      )}

      {/* Draggable / Reorderable Multi-Pane Dashboard Sections */}
      {data &&
        widgetOrder.map((widgetKey, idx) => (
          <div
            key={widgetKey}
            draggable
            onDragStart={() => setDraggingWidget(widgetKey)}
            onDragOver={(e) => e.preventDefault()}
            onDrop={() => handleDropWidget(widgetKey)}
            className="space-y-2"
          >
            <div className="hidden md:flex items-center justify-end gap-1 text-[11px] text-muted-foreground">
              <GripVertical className="h-3.5 w-3.5" />
              <span>Drag or reorder pane</span>
              <button
                type="button"
                aria-label="Move section up"
                disabled={idx === 0}
                onClick={() => moveWidget(widgetKey, -1)}
                className="rounded p-1 hover:bg-muted/60 disabled:opacity-30"
              >
                <ArrowUp className="h-3 w-3" />
              </button>
              <button
                type="button"
                aria-label="Move section down"
                disabled={idx === widgetOrder.length - 1}
                onClick={() => moveWidget(widgetKey, 1)}
                className="rounded p-1 hover:bg-muted/60 disabled:opacity-30"
              >
                <ArrowDown className="h-3 w-3" />
              </button>
            </div>

            {widgetKey === 'charts' ? (
              <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
                <GlassCard className="lg:col-span-2 p-6">
                  <div className="flex items-center justify-between mb-4">
                    <div>
                      <h2 className="text-base font-bold tracking-tight">6-Month Cashflow Trend</h2>
                      <p className="text-xs text-muted-foreground">Income vs Expense over time</p>
                    </div>
                    <Link to="/analytics" className="text-xs font-semibold text-primary hover:underline flex items-center gap-1">
                      Deep Analytics <ChevronRight className="h-3.5 w-3.5" />
                    </Link>
                  </div>
                  <div className="h-72">
                    <ResponsiveContainer width="100%" height="100%">
                      <AreaChart data={data.monthlyTrend}>
                        <defs>
                          <linearGradient id="incGrad" x1="0" y1="0" x2="0" y2="1">
                            <stop offset="5%" stopColor="#10B981" stopOpacity={0.42} />
                            <stop offset="95%" stopColor="#10B981" stopOpacity={0} />
                          </linearGradient>
                          <linearGradient id="expGrad" x1="0" y1="0" x2="0" y2="1">
                            <stop offset="5%" stopColor="#F43F5E" stopOpacity={0.36} />
                            <stop offset="95%" stopColor="#F43F5E" stopOpacity={0} />
                          </linearGradient>
                        </defs>
                        <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border) / 0.6)" vertical={false} />
                        <XAxis dataKey="label" tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                        <YAxis tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                        <Tooltip
                          contentStyle={{
                            backgroundColor: 'var(--glass-bg-elevated)',
                            backdropFilter: 'blur(20px)',
                            borderColor: 'hsl(var(--border))',
                            borderRadius: '14px',
                            fontSize: '12px'
                          }}
                          formatter={(val: number) => (hideBalances ? '••••' : formatCurrency(val, currency))}
                        />
                        <Area type="monotone" dataKey="income" name="Income" stroke="#10B981" strokeWidth={2.5} fill="url(#incGrad)" />
                        <Area type="monotone" dataKey="expense" name="Expense" stroke="#F43F5E" strokeWidth={2.5} fill="url(#expGrad)" />
                      </AreaChart>
                    </ResponsiveContainer>
                  </div>
                </GlassCard>

                <GlassCard className="p-6">
                  <div className="mb-3">
                    <h2 className="text-base font-bold tracking-tight">Spending by Category</h2>
                    <p className="text-xs text-muted-foreground">Top expense drivers</p>
                  </div>
                  {data.categoryBreakdown.length === 0 ? (
                    <EmptyState
                      icon={<Plus className="h-5 w-5" />}
                      title="No expenses yet"
                      description="Add your first expense to unlock category breakdown charts."
                      action={<GlassButton size="sm" onClick={() => setQuickAddOpen(true)}>Add Expense</GlassButton>}
                    />
                  ) : (
                    <>
                      <div className="h-48">
                        <ResponsiveContainer width="100%" height="100%">
                          <PieChart>
                            <Pie
                              data={data.categoryBreakdown}
                              dataKey="amount"
                              nameKey="categoryName"
                              innerRadius={52}
                              outerRadius={78}
                              paddingAngle={3}
                            >
                              {data.categoryBreakdown.map((item) => (
                                <Cell key={item.categoryId} fill={item.color} />
                              ))}
                            </Pie>
                            <Tooltip
                              contentStyle={{
                                backgroundColor: 'var(--glass-bg-elevated)',
                                backdropFilter: 'blur(20px)',
                                borderRadius: '14px',
                                fontSize: '12px'
                              }}
                              formatter={(val: number) => (hideBalances ? '••••' : formatCurrency(val, currency))}
                            />
                          </PieChart>
                        </ResponsiveContainer>
                      </div>
                      <div className="space-y-2 mt-2">
                        {data.categoryBreakdown.slice(0, 5).map((item) => (
                          <div key={item.categoryId} className="flex items-center justify-between text-xs">
                            <span className="flex items-center gap-2 font-medium truncate">
                              <span className="h-2.5 w-2.5 rounded-full shrink-0" style={{ backgroundColor: item.color }} />
                              <span className="truncate">{item.categoryName}</span>
                            </span>
                            <span className={cn('font-bold tabular-nums', blurClass)}>
                              {formatCurrency(item.amount, currency)} ({item.percentage}%)
                            </span>
                          </div>
                        ))}
                      </div>
                    </>
                  )}
                </GlassCard>
              </div>
            ) : (
              <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
                <GlassCard className="p-6 space-y-3">
                  <h2 className="text-base font-bold tracking-tight flex items-center gap-2">
                    <Sparkles className="h-4 w-4 text-primary" />
                    Smart Insights
                  </h2>
                  {data.insights.length === 0 ? (
                    <p className="text-xs text-muted-foreground">Log a few transactions to generate personalized insights.</p>
                  ) : (
                    data.insights.map((ins) => (
                      <div key={ins.id} className="rounded-xl border border-border/60 bg-card/45 p-3.5 space-y-1">
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-bold">{ins.title}</span>
                          <Badge
                            variant={
                              ins.severity === 'positive'
                                ? 'success'
                                : ins.severity === 'danger'
                                ? 'danger'
                                : 'warning'
                            }
                          >
                            {ins.metric}
                          </Badge>
                        </div>
                        <p className="text-xs text-muted-foreground">{ins.description}</p>
                      </div>
                    ))
                  )}

                  <div className="pt-2 border-t border-border/50 space-y-3">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold uppercase tracking-wider text-muted-foreground">Budget Health</span>
                      <Link to="/budgets" className="text-xs font-semibold text-primary hover:underline">Manage</Link>
                    </div>
                    {data.budgetStatus.length === 0 ? (
                      <p className="text-xs text-muted-foreground">No budgets set for this month.</p>
                    ) : (
                      data.budgetStatus.slice(0, 4).map((b) => (
                        <div key={b.id} className="space-y-1">
                          <div className="flex justify-between text-xs">
                            <span className="font-semibold truncate">{b.categoryName}</span>
                            <span className={cn('tabular-nums text-muted-foreground', blurClass)}>
                              {formatCurrency(b.spentAmount, currency)} / {formatCurrency(b.amountLimit, currency)}
                            </span>
                          </div>
                          <div className="h-2 rounded-full bg-muted/80 overflow-hidden">
                            <div
                              className={cn(
                                'h-full rounded-full transition-all duration-500',
                                b.status === 'EXCEEDED'
                                  ? 'bg-rose-500'
                                  : b.status === 'WARNING'
                                  ? 'bg-amber-500'
                                  : 'bg-emerald-500'
                              )}
                              style={{ width: `${Math.min(100, b.utilizationPercent)}%` }}
                            />
                          </div>
                        </div>
                      ))
                    )}
                  </div>
                </GlassCard>

                <GlassCard className="lg:col-span-2 p-6">
                  <div className="flex items-center justify-between mb-3">
                    <div>
                      <h2 className="text-base font-bold tracking-tight">Recent Transactions</h2>
                      <p className="text-xs text-muted-foreground">Latest activity across all wallets</p>
                    </div>
                    <Link to="/transactions" className="text-xs font-semibold text-primary hover:underline flex items-center gap-1">
                      View All <ChevronRight className="h-3.5 w-3.5" />
                    </Link>
                  </div>
                  {data.recentTransactions.length === 0 ? (
                    <EmptyState
                      icon={<ArrowUpRight className="h-5 w-5" />}
                      title="No transactions yet"
                      description="Tap Quick Add to record your first income or expense."
                      action={<GlassButton size="sm" onClick={() => setQuickAddOpen(true)}>Quick Add</GlassButton>}
                    />
                  ) : (
                    <div className="divide-y divide-border/50">
                      {data.recentTransactions.map((tx) => (
                        <div key={tx.id} className="flex items-center justify-between gap-3 py-3">
                          <div className="flex items-center gap-3 min-w-0">
                            <div
                              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white shadow-sm"
                              style={{ backgroundColor: tx.categoryColor || '#6366F1' }}
                            >
                              {(tx.categoryName || tx.type).slice(0, 2).toUpperCase()}
                            </div>
                            <div className="min-w-0">
                              <p className="truncate text-sm font-semibold">
                                {tx.merchant || tx.categoryName || 'Transfer'}
                              </p>
                              <p className="truncate text-xs text-muted-foreground">
                                {tx.accountName} · {formatDateShort(tx.transactionDate)}
                              </p>
                            </div>
                          </div>
                          <span
                            className={cn(
                              'text-sm font-bold tabular-nums shrink-0',
                              blurClass,
                              tx.type === 'INCOME'
                                ? 'text-emerald-600 dark:text-emerald-400'
                                : tx.type === 'EXPENSE'
                                ? 'text-foreground'
                                : 'text-primary'
                            )}
                          >
                            {tx.type === 'INCOME' ? '+' : tx.type === 'EXPENSE' ? '-' : ''}
                            {formatCurrency(tx.amount, tx.currency)}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </GlassCard>
              </div>
            )}
          </div>
        ))}
    </motion.div>
  );
}
