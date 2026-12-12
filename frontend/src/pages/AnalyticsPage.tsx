import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
  LineChart,
  Line,
  Legend
} from 'recharts';
import { Flame, Sparkles, TrendingDown, TrendingUp } from 'lucide-react';
import { api } from '@/lib/api';
import { cn, formatCurrency } from '@/lib/utils';
import type { SpendingAnalytics } from '@/types/api';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge, Skeleton } from '@/components/ui/Feedback';

export function AnalyticsPage() {
  const now = new Date();
  const [month, setMonth] = useState(now.getMonth() + 1);
  const [year, setYear] = useState(now.getFullYear());

  const { data, isLoading } = useQuery({
    queryKey: ['analytics', month, year],
    queryFn: async () => (await api.get<SpendingAnalytics>(`/analytics/spending?month=${month}&year=${year}`)).data
  });

  if (isLoading || !data) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-12 w-64" />
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <Skeleton className="h-32" />
          <Skeleton className="h-32" />
          <Skeleton className="h-32" />
        </div>
        <Skeleton className="h-80" />
      </div>
    );
  }

  const maxDaily = Math.max(1, ...data.dailyHeatmap.map((d) => d.amount));

  // Reshape category trends into Recharts rows: [{ label: 'Jul', 'Food': 120, ... }]
  const trendLabels = data.categoryTrends[0]?.points.map((p) => p.label) ?? [];
  const multiLineData = trendLabels.map((label, idx) => {
    const row: Record<string, string | number> = { label };
    data.categoryTrends.forEach((series) => {
      row[series.categoryName] = series.points[idx]?.amount ?? 0;
    });
    return row;
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">Spending Analytics</h1>
          <p className="text-sm text-muted-foreground">Month-over-month deltas, daily heatmaps, category trends &amp; forecast.</p>
        </div>
        <div className="flex gap-2">
          <select
            aria-label="Analytics month"
            value={month}
            onChange={(e) => setMonth(Number(e.target.value))}
            className="min-h-[40px] rounded-xl border bg-card px-3 text-xs font-semibold"
          >
            {Array.from({ length: 12 }, (_, i) => (
              <option key={i + 1} value={i + 1}>
                {new Date(2026, i, 1).toLocaleString('en-US', { month: 'long' })}
              </option>
            ))}
          </select>
          <select
            aria-label="Analytics year"
            value={year}
            onChange={(e) => setYear(Number(e.target.value))}
            className="min-h-[40px] rounded-xl border bg-card px-3 text-xs font-semibold"
          >
            {[year - 1, year, year + 1].map((y) => (
              <option key={y} value={y}>{y}</option>
            ))}
          </select>
        </div>
      </div>

      {/* MoM & Forecast Row */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <Card>
          <CardContent className="p-6">
            <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Expense vs Last Month
            </span>
            <div className="mt-2 flex items-baseline gap-2">
              <span className="text-2xl font-extrabold tabular-nums">
                {formatCurrency(data.monthOverMonth.currentExpense, data.currency)}
              </span>
              <Badge variant={data.monthOverMonth.expenseChangePercent <= 0 ? 'success' : 'warning'}>
                {data.monthOverMonth.expenseChangePercent > 0 ? '+' : ''}
                {data.monthOverMonth.expenseChangePercent}%
              </Badge>
            </div>
            <p className="mt-1 text-xs text-muted-foreground tabular-nums">
              Previous month: {formatCurrency(data.monthOverMonth.previousExpense, data.currency)}
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="p-6">
            <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Income vs Last Month
            </span>
            <div className="mt-2 flex items-baseline gap-2">
              <span className="text-2xl font-extrabold tabular-nums text-emerald-600 dark:text-emerald-400">
                {formatCurrency(data.monthOverMonth.currentIncome, data.currency)}
              </span>
              <Badge variant={data.monthOverMonth.incomeChangePercent >= 0 ? 'success' : 'danger'}>
                {data.monthOverMonth.incomeChangePercent > 0 ? '+' : ''}
                {data.monthOverMonth.incomeChangePercent}%
              </Badge>
            </div>
            <p className="mt-1 text-xs text-muted-foreground tabular-nums">
              Previous month: {formatCurrency(data.monthOverMonth.previousIncome, data.currency)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-primary/30 bg-primary/5">
          <CardContent className="p-6">
            <span className="text-xs font-semibold uppercase tracking-wider text-primary flex items-center gap-1.5">
              <Flame className="h-3.5 w-3.5" /> Month-End Spend Forecast
            </span>
            <div className="mt-2 text-2xl font-extrabold tabular-nums">
              {formatCurrency(data.monthEndForecast.projectedMonthEndSpend, data.currency)}
            </div>
            <p className="mt-1 text-xs text-muted-foreground tabular-nums">
              Daily avg {formatCurrency(data.monthEndForecast.dailyAverage, data.currency)} ({data.monthEndForecast.daysElapsed}/{data.monthEndForecast.daysInMonth} days)
            </p>
          </CardContent>
        </Card>
      </div>

      {/* Heatmap + Weekday Chart */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <Card>
          <CardHeader>
            <CardTitle>Daily Spending Heatmap</CardTitle>
            <p className="text-xs text-muted-foreground">Intensity reflects total daily expense</p>
          </CardHeader>
          <CardContent>
            <div className="grid grid-cols-7 gap-2">
              {data.dailyHeatmap.map((pt) => {
                const ratio = pt.amount / maxDaily;
                const intensity =
                  pt.amount === 0
                    ? 'bg-muted text-muted-foreground'
                    : ratio > 0.7
                    ? 'bg-rose-500 text-white'
                    : ratio > 0.4
                    ? 'bg-amber-500/80 text-white'
                    : ratio > 0.15
                    ? 'bg-primary/60 text-white'
                    : 'bg-primary/25 text-foreground';
                const dayNum = Number(pt.date.split('-')[2]);
                return (
                  <div
                    key={pt.date}
                    title={`${pt.date}: ${formatCurrency(pt.amount, data.currency)} (${pt.transactionCount} tx)`}
                    className={cn(
                      'flex flex-col items-center justify-center rounded-xl py-2.5 text-xs font-bold tabular-nums transition-transform hover:scale-105',
                      intensity
                    )}
                  >
                    <span>{dayNum}</span>
                  </div>
                );
              })}
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Spending by Day of Week</CardTitle>
            <p className="text-xs text-muted-foreground">Identify your highest-spend weekdays</p>
          </CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data.weekdayBreakdown}>
                <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border))" vertical={false} />
                <XAxis dataKey="day" tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                <YAxis tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                <Tooltip formatter={(v: number) => formatCurrency(v, data.currency)} />
                <Bar dataKey="amount" fill="hsl(var(--primary))" radius={[8, 8, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>
      </div>

      {/* Category Trends + Insights */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <Card className="lg:col-span-2">
          <CardHeader>
            <CardTitle>Top Category Trends (6 Months)</CardTitle>
          </CardHeader>
          <CardContent className="h-72">
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={multiLineData}>
                <CartesianGrid strokeDasharray="3 3" stroke="hsl(var(--border))" vertical={false} />
                <XAxis dataKey="label" tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                <YAxis tick={{ fontSize: 12 }} stroke="hsl(var(--muted-foreground))" />
                <Tooltip formatter={(v: number) => formatCurrency(v, data.currency)} />
                <Legend />
                {data.categoryTrends.map((series) => (
                  <Line
                    key={series.categoryName}
                    type="monotone"
                    dataKey={series.categoryName}
                    stroke={series.color}
                    strokeWidth={2.5}
                    dot={{ r: 3 }}
                  />
                ))}
              </LineChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-primary" /> Category MoM Breakdown
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-3 max-h-72 overflow-y-auto">
            {data.categoryComparisons.map((c) => (
              <div key={c.categoryName} className="flex items-center justify-between text-xs border-b pb-2">
                <div className="flex items-center gap-2 min-w-0">
                  <span className="h-2.5 w-2.5 rounded-full shrink-0" style={{ backgroundColor: c.color }} />
                  <span className="font-semibold truncate">{c.categoryName}</span>
                </div>
                <div className="flex items-center gap-2 shrink-0 tabular-nums">
                  <span className="font-bold">{formatCurrency(c.currentAmount, data.currency)}</span>
                  <span className={cn('inline-flex items-center font-semibold', c.changePercent > 0 ? 'text-rose-500' : 'text-emerald-500')}>
                    {c.changePercent > 0 ? <TrendingUp className="h-3 w-3 mr-0.5" /> : <TrendingDown className="h-3 w-3 mr-0.5" />}
                    {Math.abs(c.changePercent)}%
                  </span>
                </div>
              </div>
            ))}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
