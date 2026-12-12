import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ChevronDown, ChevronUp, ShieldCheck } from 'lucide-react';
import { api } from '@/lib/api';
import { cn, formatCurrency } from '@/lib/utils';
import { useUIStore } from '@/store/useAppStore';
import type { SafeToSpend } from '@/types/api';
import { GlassCard, GlassSkeleton } from './glass';
import { AnimatedCurrency } from './ui/AnimatedCurrency';

/**
 * Hero Safe-to-Spend widget showing today's remaining spendable allowance with an animated progress ring.
 */
export function SafeToSpendHeroCard() {
  const [showBreakdown, setShowBreakdown] = useState(false);
  const hideBalances = useUIStore((s) => s.hideBalances);

  const { data, isLoading, isError } = useQuery({
    queryKey: ['safe-to-spend'],
    queryFn: async () => (await api.get<SafeToSpend>('/analytics/safe-to-spend')).data,
    retry: 1
  });

  if (isError) {
    return null;
  }

  if (isLoading || !data) {
    return (
      <GlassCard className="p-4 sm:p-5 flex items-center gap-4">
        <GlassSkeleton className="h-16 w-16 rounded-full shrink-0" />
        <div className="space-y-2 flex-1">
          <GlassSkeleton className="h-3 w-32" />
          <GlassSkeleton className="h-6 w-64 max-w-full" />
        </div>
      </GlassCard>
    );
  }

  const ratio = Math.min(100, Math.max(0, data.todaySpendRatio));
  const radius = 42;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference - (ratio / 100) * circumference;

  const ringColor =
    data.status === 'EXCEEDED'
      ? '#F43F5E'
      : data.status === 'WARNING'
      ? '#F59E0B'
      : '#10B981';

  const blurClass = hideBalances ? 'blur-md select-none' : '';
  const remainingToday = Math.max(0, data.dailyRemainingToday);

  return (
    <GlassCard refract scrim interactive className="p-5 sm:p-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-center gap-5">
          {/* Circular Ring */}
          <div className="relative h-24 w-24 shrink-0 flex items-center justify-center">
            <svg className="h-24 w-24 -rotate-90" viewBox="0 0 100 100" aria-hidden="true">
              <circle
                cx="50"
                cy="50"
                r={radius}
                fill="none"
                stroke="currentColor"
                className="text-muted/60"
                strokeWidth="9"
              />
              <circle
                cx="50"
                cy="50"
                r={radius}
                fill="none"
                stroke={ringColor}
                strokeWidth="9"
                strokeLinecap="round"
                strokeDasharray={circumference}
                strokeDashoffset={dashOffset}
                style={{ transition: 'stroke-dashoffset 0.6s ease' }}
              />
            </svg>
            <span className="absolute text-xs font-extrabold tabular-nums">{Math.round(ratio)}%</span>
          </div>

          <div>
            <span className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-primary">
              <ShieldCheck className="h-3.5 w-3.5" /> Safe-to-Spend Today
            </span>
            <h2 className={cn('mt-1 text-2xl sm:text-3xl font-extrabold tracking-tight', blurClass)}>
              You can spend <AnimatedCurrency value={remainingToday} currency={data.currency} /> today
            </h2>
            <p className={cn('mt-1 text-xs text-muted-foreground tabular-nums', blurClass)}>
              Daily allowance: {formatCurrency(data.dailySafeToSpend, data.currency)} · Spent today:{' '}
              {formatCurrency(data.spentToday, data.currency)} · {data.daysLeftInMonth} day(s) left
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={() => setShowBreakdown((v) => !v)}
          className="inline-flex items-center gap-1 self-start sm:self-center rounded-xl border border-border/60 bg-card/50 px-3 py-2 text-xs font-semibold hover:bg-muted/60 transition-colors"
        >
          Formula {showBreakdown ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
        </button>
      </div>

      {showBreakdown && (
        <div className={cn('mt-4 grid grid-cols-2 sm:grid-cols-4 gap-2 pt-3 border-t border-border/50 text-xs', blurClass)}>
          <div className="rounded-xl bg-card/45 p-2.5">
            <span className="text-muted-foreground block">Monthly Income</span>
            <strong className="tabular-nums">{formatCurrency(data.monthlyIncome, data.currency)}</strong>
          </div>
          <div className="rounded-xl bg-card/45 p-2.5">
            <span className="text-muted-foreground block">Upcoming Fixed Bills</span>
            <strong className="tabular-nums">{formatCurrency(data.fixedBillsRemaining, data.currency)}</strong>
          </div>
          <div className="rounded-xl bg-card/45 p-2.5">
            <span className="text-muted-foreground block">Goal Savings</span>
            <strong className="tabular-nums">{formatCurrency(data.savingsAllocation, data.currency)}</strong>
          </div>
          <div className="rounded-xl bg-card/45 p-2.5">
            <span className="text-muted-foreground block">Spent This Month</span>
            <strong className="tabular-nums">{formatCurrency(data.spentThisMonth, data.currency)}</strong>
          </div>
        </div>
      )}
    </GlassCard>
  );
}
