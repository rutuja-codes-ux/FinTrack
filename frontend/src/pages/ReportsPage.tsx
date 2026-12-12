import { Component, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  ArrowDownRight,
  ArrowUpRight,
  Calendar,
  Copy,
  Download,
  FileBarChart2,
  Mail,
  Printer,
  RefreshCw,
  Share2,
  SlidersHorizontal,
  Sparkles,
  Star
} from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, formatCurrency } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import { resolveEffectivePreferences, usePreferencesStore } from '@/store/usePreferencesStore';
import type { Category, ReportChartPoint, ReportResponse } from '@/types/api';
import {
  GlassButton,
  GlassCard,
  GlassInput,
  GlassModal,
  GlassSelect,
  GlassSkeleton
} from '@/components/glass';
import { EmptyState } from '@/components/ui/Feedback';
import { ReportChartRenderer } from '@/components/ReportChartRenderer';

const REPORT_TABS = [
  { type: 'MONTHLY_STATEMENT', label: 'Monthly' },
  { type: 'CATEGORY_DEEP_DIVE', label: 'Categories' },
  { type: 'CASH_FLOW', label: 'Cash Flow' },
  { type: 'BUDGET_PERFORMANCE', label: 'Budgets' },
  { type: 'NET_WORTH', label: 'Net Worth' },
  { type: 'DEBT_CREDIT', label: 'Debt & Loans' },
  { type: 'SUBSCRIPTIONS_BILLS', label: 'Subscriptions' },
  { type: 'TAX_INDIA', label: 'India Tax' },
  { type: 'SHARED_EXPENSES', label: 'Splits' },
  { type: 'ANNUAL_SUMMARY', label: 'Annual' }
] as const;

type PeriodPreset = 'this_month' | 'last_month' | 'quarter' | 'fy' | 'custom';

function computeDates(preset: PeriodPreset, customStart: string, customEnd: string) {
  const now = new Date();
  const iso = (d: Date) => d.toISOString().slice(0, 10);
  if (preset === 'last_month') {
    return {
      startDate: iso(new Date(now.getFullYear(), now.getMonth() - 1, 1)),
      endDate: iso(new Date(now.getFullYear(), now.getMonth(), 0))
    };
  }
  if (preset === 'quarter') {
    const qStartMonth = Math.floor(now.getMonth() / 3) * 3;
    return { startDate: iso(new Date(now.getFullYear(), qStartMonth, 1)), endDate: iso(now) };
  }
  if (preset === 'fy') {
    return { startDate: iso(new Date(now.getFullYear(), 0, 1)), endDate: iso(now) };
  }
  if (preset === 'custom') {
    return { startDate: customStart, endDate: customEnd };
  }
  return { startDate: iso(new Date(now.getFullYear(), now.getMonth(), 1)), endDate: iso(now) };
}

class ChartSafeBoundary extends Component<{ title: string; children: ReactNode }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() {
    return { failed: true };
  }
  render() {
    if (this.state.failed) {
      return (
        <div className="rounded-2xl border border-dashed border-border/60 p-6 text-center text-xs text-muted-foreground">
          Unable to display chart "{this.props.title}" on this screen size. Tables and exports below contain all figures.
        </div>
      );
    }
    return this.props.children;
  }
}

export function ReportsPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const pushToast = useUIStore((s) => s.pushToast);
  const { prefs, deviceOverrideEnabled, deviceOverride } = usePreferencesStore();
  const effPrefs = resolveEffectivePreferences(prefs, deviceOverrideEnabled, deviceOverride);

  const [selectedType, setSelectedType] = useState<string>('MONTHLY_STATEMENT');
  const [paperView, setPaperView] = useState<boolean>(() => !effPrefs.applyToReports);
  const [periodPreset, setPeriodPreset] = useState<PeriodPreset>('this_month');

  const todayIso = new Date().toISOString().slice(0, 10);
  const monthStartIso = todayIso.slice(0, 8) + '01';
  const [customStart, setCustomStart] = useState(monthStartIso);
  const [customEnd, setCustomEnd] = useState(todayIso);
  const [selectedCategoryId, setSelectedCategoryId] = useState<string>('');
  const [exportProgress, setExportProgress] = useState<string | null>(null);
  const [shareUrl, setShareUrl] = useState<string | null>(null);
  const [drillModal, setDrillModal] = useState<ReportChartPoint | null>(null);

  // Compact optional drawer for share/email/schedule
  const [actionsModalOpen, setActionsModalOpen] = useState(false);
  const [schedFreq, setSchedFreq] = useState<'WEEKLY' | 'MONTHLY'>('MONTHLY');
  const [schedFormat, setSchedFormat] = useState<'pdf' | 'xlsx' | 'csv'>('pdf');
  const [schedEmail, setSchedEmail] = useState(user?.email || '');

  useEffect(() => {
    setPaperView(!effPrefs.applyToReports);
  }, [effPrefs.applyToReports]);

  const { startDate, endDate } = useMemo(
    () => computeDates(periodPreset, customStart, customEnd),
    [periodPreset, customStart, customEnd]
  );

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data
  });

  const {
    data: activeReport,
    isLoading,
    isError,
    refetch
  } = useQuery({
    queryKey: ['report-view', selectedType, startDate, endDate, selectedCategoryId],
    queryFn: async () => {
      const params = new URLSearchParams({
        startDate,
        endDate,
        comparePrevious: 'true'
      });
      if (selectedType === 'CATEGORY_DEEP_DIVE' && selectedCategoryId) {
        params.set('categoryId', selectedCategoryId);
      }
      return (await api.get<ReportResponse>(`/reports/${selectedType}?${params.toString()}`)).data;
    }
  });

  const handleExport = async (format: 'pdf' | 'xlsx' | 'csv') => {
    setExportProgress(`Preparing ${format.toUpperCase()}...`);
    try {
      const res = await api.get(`/reports/${selectedType}/export`, {
        params: { format, startDate, endDate, categoryId: selectedCategoryId || undefined },
        responseType: 'blob'
      });
      const blobUrl = URL.createObjectURL(res.data);
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = `fintrack-${selectedType.toLowerCase()}-${endDate}.${format}`;
      a.click();
      URL.revokeObjectURL(blobUrl);
      pushToast({ title: `${format.toUpperCase()} report downloaded`, variant: 'success' });
    } catch (err) {
      pushToast({ title: 'Export unavailable', description: getApiErrorMessage(err), variant: 'error' });
    } finally {
      setExportProgress(null);
    }
  };

  const handleEmailSelf = async () => {
    try {
      await api.post(`/reports/${selectedType}/email`, null, {
        params: { startDate, endDate, format: 'pdf' }
      });
      pushToast({ title: 'Report emailed to your inbox', variant: 'success' });
    } catch (err) {
      pushToast({ title: 'Email dispatch failed', description: getApiErrorMessage(err), variant: 'error' });
    }
  };

  const handleCreateShareLink = async () => {
    try {
      const res = await api.post<{ token: string }>('/reports/share', null, {
        params: { type: selectedType, startDate, endDate, expiryHours: 48 }
      });
      const url = `${window.location.origin}/reports/shared/${res.data.token}`;
      setShareUrl(url);
      await navigator.clipboard?.writeText(url).catch(() => {});
      pushToast({ title: 'Read-only share link copied (48h expiry)', variant: 'success' });
    } catch (err) {
      pushToast({ title: 'Could not create share link', description: getApiErrorMessage(err), variant: 'error' });
    }
  };

  const createSchedule = useMutation({
    mutationFn: () =>
      api.post('/reports/schedules', {
        title: `${activeReport?.metadata?.title || selectedType} (${schedFreq})`,
        reportType: selectedType,
        frequency: schedFreq,
        exportFormat: schedFormat,
        recipientEmail: schedEmail || user?.email
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['report-schedules-list'] });
      setActionsModalOpen(false);
      pushToast({ title: `${schedFreq} email delivery scheduled`, variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Schedule failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const kpis = Array.isArray(activeReport?.kpis) ? activeReport.kpis : [];
  const insights = Array.isArray(activeReport?.plainEnglishInsights) ? activeReport.plainEnglishInsights : [];
  const charts = Array.isArray(activeReport?.charts) ? activeReport.charts : [];
  const tables = Array.isArray(activeReport?.tables) ? activeReport.tables : [];
  const topTxs = Array.isArray(activeReport?.topTransactions) ? activeReport.topTransactions : [];
  const tips = Array.isArray(activeReport?.observations) ? activeReport.observations : [];
  const currency = activeReport?.metadata?.currency || user?.defaultCurrency || 'INR';

  return (
    <div className="space-y-5 pb-10">
      {/* Simple Clear Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 print:hidden">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight flex items-center gap-2">
            <FileBarChart2 className="h-6 w-6 text-primary" /> Financial Reports
          </h1>
          <p className="text-sm text-muted-foreground">
            Clear monthly statements, category summaries, tax totals, and instant PDF or Excel exports.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <GlassButton size="sm" variant="outline" onClick={() => handleExport('pdf')} disabled={Boolean(exportProgress)}>
            <Download className="h-3.5 w-3.5" /> PDF
          </GlassButton>
          <GlassButton size="sm" variant="outline" onClick={() => handleExport('xlsx')} disabled={Boolean(exportProgress)}>
            Excel
          </GlassButton>
          <GlassButton size="sm" variant="outline" onClick={() => handleExport('csv')} disabled={Boolean(exportProgress)}>
            CSV
          </GlassButton>
          <button
            type="button"
            onClick={() => setPaperView((v) => !v)}
            className={cn(
              'min-h-[38px] inline-flex items-center gap-1.5 rounded-xl border px-3 text-xs font-bold transition-colors',
              paperView
                ? 'bg-slate-900 text-white border-slate-900'
                : 'liquid-glass border-border/60 hover:bg-muted/50'
            )}
          >
            <Printer className="h-3.5 w-3.5" /> {paperView ? 'Paper View: ON' : 'Paper View'}
          </button>
          <GlassButton size="sm" variant="outline" onClick={() => setActionsModalOpen(true)}>
            <SlidersHorizontal className="h-3.5 w-3.5" /> Share &amp; Schedule
          </GlassButton>
        </div>
      </div>

      {/* Simple Report Type Tabs + Period Selector */}
      <GlassCard className="p-3.5 space-y-3 print:hidden">
        <div className="flex gap-1.5 overflow-x-auto pb-1">
          {REPORT_TABS.map((tab) => {
            const active = selectedType === tab.type;
            return (
              <button
                key={tab.type}
                type="button"
                onClick={() => setSelectedType(tab.type)}
                className={cn(
                  'min-h-[38px] rounded-xl px-3.5 text-xs font-bold whitespace-nowrap transition-colors',
                  active
                    ? 'bg-primary text-primary-foreground shadow-sm'
                    : 'bg-card/60 text-muted-foreground hover:text-foreground border border-border/50'
                )}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        <div className="flex flex-wrap items-center gap-3 pt-1 border-t border-border/40">
          <div className="flex items-center gap-2">
            <label htmlFor="report-period" className="text-xs font-semibold text-muted-foreground">
              Period
            </label>
            <GlassSelect
              id="report-period"
              value={periodPreset}
              onChange={(e) => setPeriodPreset(e.target.value as PeriodPreset)}
              className="w-40"
            >
              <option value="this_month">This Month</option>
              <option value="last_month">Last Month</option>
              <option value="quarter">This Quarter</option>
              <option value="fy">Full Year</option>
              <option value="custom">Custom Dates</option>
            </GlassSelect>
          </div>

          {periodPreset === 'custom' && (
            <div className="flex flex-wrap items-center gap-2">
              <GlassInput
                aria-label="Report start date"
                type="date"
                value={customStart}
                onChange={(e) => setCustomStart(e.target.value)}
                className="w-36 text-xs"
              />
              <span className="text-xs text-muted-foreground">to</span>
              <GlassInput
                aria-label="Report end date"
                type="date"
                value={customEnd}
                onChange={(e) => setCustomEnd(e.target.value)}
                className="w-36 text-xs"
              />
            </div>
          )}

          {selectedType === 'CATEGORY_DEEP_DIVE' && Array.isArray(categories) && categories.length > 0 && (
            <div className="flex items-center gap-2">
              <label htmlFor="report-category" className="text-xs font-semibold text-muted-foreground">
                Category
              </label>
              <GlassSelect
                id="report-category"
                value={selectedCategoryId}
                onChange={(e) => setSelectedCategoryId(e.target.value)}
                className="w-44"
              >
                <option value="">Top Spend Category</option>
                {categories
                  .filter((c) => c.type === 'EXPENSE')
                  .map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
              </GlassSelect>
            </div>
          )}
        </div>
      </GlassCard>

      {exportProgress && (
        <div className="rounded-xl bg-primary/15 px-4 py-2 text-xs font-bold text-primary">{exportProgress}</div>
      )}

      {shareUrl && (
        <div className="rounded-xl bg-emerald-500/15 px-4 py-2.5 text-xs flex items-center justify-between gap-2">
          <span className="truncate font-semibold">Read-only share link (48h): {shareUrl}</span>
          <button
            type="button"
            onClick={() => navigator.clipboard?.writeText(shareUrl)}
            className="inline-flex items-center gap-1 font-bold text-emerald-700 dark:text-emerald-300 shrink-0"
          >
            <Copy className="h-3.5 w-3.5" /> Copy
          </button>
        </div>
      )}

      {/* Statement Content */}
      {isError ? (
        <GlassCard className="p-6">
          <EmptyState
            icon={<AlertCircle className="h-6 w-6 text-rose-500" />}
            title="Could not load report"
            description="Please verify your connection and retry generating this financial statement."
            action={
              <GlassButton onClick={() => refetch()}>
                <RefreshCw className="h-4 w-4" /> Retry Report
              </GlassButton>
            }
          />
        </GlassCard>
      ) : isLoading || !activeReport ? (
        <div className="space-y-4">
          <GlassSkeleton className="h-28 w-full" />
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <GlassSkeleton className="h-24" />
            <GlassSkeleton className="h-24" />
            <GlassSkeleton className="h-24" />
          </div>
          <GlassSkeleton className="h-60 w-full" />
        </div>
      ) : (
        <div
          className={cn(
            'space-y-6 transition-all',
            paperView
              ? 'rounded-2xl bg-white text-slate-900 p-5 sm:p-8 shadow-xl border border-slate-200 print:shadow-none print:border-none'
              : 'liquid-glass p-5 sm:p-7'
          )}
        >
          {/* Statement Title Strip */}
          <div
            className={cn(
              'border-b pb-4 flex flex-col sm:flex-row sm:items-end justify-between gap-3',
              paperView ? 'border-slate-200' : 'border-border/50'
            )}
          >
            <div>
              <span className="text-[11px] font-extrabold uppercase tracking-widest text-primary">
                FinTrack Statement · {currency}
              </span>
              <h2 className="mt-1 text-xl sm:text-2xl font-extrabold tracking-tight">
                {activeReport.metadata?.title || 'Financial Statement'}
              </h2>
              {activeReport.metadata?.subtitle && (
                <p className={cn('text-sm', paperView ? 'text-slate-600' : 'text-muted-foreground')}>
                  {activeReport.metadata.subtitle}
                </p>
              )}
            </div>
            <div className={cn('text-xs space-y-0.5 sm:text-right', paperView ? 'text-slate-600' : 'text-muted-foreground')}>
              <p className="font-bold">{activeReport.metadata?.userName || user?.fullName || 'Account Holder'}</p>
              <p>Period: {activeReport.metadata?.periodLabel || `${startDate} to ${endDate}`}</p>
            </div>
          </div>

          {/* Key Summary Metrics */}
          {kpis.length > 0 && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5">
              {kpis.map((k) => (
                <div
                  key={k.id}
                  className={cn(
                    'rounded-2xl p-4 border',
                    paperView ? 'border-slate-200 bg-slate-50/70' : 'border-border/50 bg-card/55'
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span
                      className={cn(
                        'text-[11px] font-bold uppercase tracking-wider',
                        paperView ? 'text-slate-500' : 'text-muted-foreground'
                      )}
                    >
                      {k.label}
                    </span>
                    {k.deltaPercent != null && (
                      <span
                        className={cn(
                          'inline-flex items-center gap-0.5 rounded-full px-2 py-0.5 text-[11px] font-bold',
                          k.favorable
                            ? 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-400'
                            : 'bg-rose-500/15 text-rose-700 dark:text-rose-400'
                        )}
                      >
                        {k.deltaDirection === 'UP' ? (
                          <ArrowUpRight className="h-3 w-3" />
                        ) : (
                          <ArrowDownRight className="h-3 w-3" />
                        )}
                        {Math.abs(k.deltaPercent)}%
                      </span>
                    )}
                  </div>
                  <p className="mt-1.5 text-xl font-extrabold tabular-nums">{k.formattedValue}</p>
                  <p className={cn('mt-1 text-[11px]', paperView ? 'text-slate-500' : 'text-muted-foreground')}>
                    {k.subtitle}
                  </p>
                </div>
              ))}
            </div>
          )}

          {/* Plain-English Highlights */}
          {insights.length > 0 && (
            <div
              className={cn(
                'rounded-2xl p-4 space-y-1.5 border',
                paperView ? 'border-indigo-200 bg-indigo-50/60' : 'border-primary/25 bg-primary/10'
              )}
            >
              <h3 className="text-xs font-extrabold uppercase tracking-wider text-primary flex items-center gap-1.5">
                <Sparkles className="h-3.5 w-3.5" /> Key Highlights
              </h3>
              <ul className="space-y-1 text-xs sm:text-sm leading-relaxed">
                {insights.map((ins, idx) => (
                  <li key={idx}>• {ins}</li>
                ))}
              </ul>
            </div>
          )}

          {/* Visual Charts (2 per row, error-isolated) */}
          {charts.length > 0 && (
            <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
              {charts.slice(0, 4).map((ch) => (
                <ChartSafeBoundary key={ch.id} title={ch.title}>
                  <ReportChartRenderer
                    chart={ch}
                    currency={currency}
                    paperView={paperView}
                    onDrillDown={(pt) => setDrillModal(pt)}
                  />
                </ChartSafeBoundary>
              ))}
            </div>
          )}

          {/* Tables */}
          {tables.map((tbl) => (
            <div
              key={tbl.id}
              className={cn('rounded-2xl border overflow-hidden', paperView ? 'border-slate-200' : 'border-border/50')}
            >
              <div className="px-4 py-3 border-b border-border/40">
                <h4 className="text-sm font-bold">{tbl.title}</h4>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-xs text-left">
                  <thead className={paperView ? 'bg-slate-100 text-slate-700' : 'bg-muted/45 text-muted-foreground'}>
                    <tr>
                      {(tbl.columns ?? []).map((col, idx) => (
                        <th key={col + idx} className="px-3.5 py-2.5 font-bold whitespace-nowrap">
                          {col}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border/40">
                    {(tbl.rows ?? []).map((r, rIdx) => (
                      <tr key={rIdx} className={r.subtotalRow ? 'font-extrabold bg-muted/25' : 'hover:bg-muted/20'}>
                        {(r.cells ?? []).map((cell, cIdx) => (
                          <td key={cIdx} className="px-3.5 py-2.5 whitespace-nowrap tabular-nums">
                            {cell}
                          </td>
                        ))}
                      </tr>
                    ))}
                    {Array.isArray(tbl.totals) && (
                      <tr className={paperView ? 'bg-slate-100 font-extrabold' : 'bg-primary/10 font-extrabold'}>
                        {tbl.totals.map((tot, i) => (
                          <td key={i} className="px-3.5 py-2.5 whitespace-nowrap tabular-nums">
                            {tot}
                          </td>
                        ))}
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          ))}

          {/* Top Transactions */}
          {topTxs.length > 0 && (
            <div className={cn('rounded-2xl border overflow-hidden', paperView ? 'border-slate-200' : 'border-border/50')}>
              <div className="px-4 py-3 border-b border-border/40">
                <h4 className="text-sm font-bold">Top Transactions</h4>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-xs text-left">
                  <thead className={paperView ? 'bg-slate-100' : 'bg-muted/45'}>
                    <tr>
                      <th className="px-3.5 py-2">Merchant</th>
                      <th className="px-3.5 py-2">Category</th>
                      <th className="px-3.5 py-2">Date</th>
                      <th className="px-3.5 py-2 text-right">Amount</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border/40">
                    {topTxs.map((tx) => (
                      <tr key={tx.id}>
                        <td className="px-3.5 py-2 font-semibold">{tx.merchant}</td>
                        <td className="px-3.5 py-2">{tx.categoryName}</td>
                        <td className="px-3.5 py-2 tabular-nums">{tx.date}</td>
                        <td className="px-3.5 py-2 text-right font-bold tabular-nums">
                          {formatCurrency(tx.amount, tx.currency || currency)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {/* Actionable Takeaways */}
          {tips.length > 0 && (
            <div
              className={cn(
                'rounded-2xl p-4 border space-y-1.5',
                paperView ? 'border-emerald-200 bg-emerald-50/50' : 'border-emerald-500/30 bg-emerald-500/10'
              )}
            >
              <h4 className="text-xs font-extrabold uppercase tracking-wider text-emerald-700 dark:text-emerald-400">
                Recommendations
              </h4>
              <ul className="space-y-1 text-xs sm:text-sm">
                {tips.map((tip, i) => (
                  <li key={i}>• {tip}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}

      {/* Drill-down modal */}
      <GlassModal
        open={Boolean(drillModal)}
        onClose={() => setDrillModal(null)}
        title={drillModal ? `Details: ${drillModal.label}` : 'Details'}
      >
        {drillModal && (
          <div className="space-y-4 text-sm">
            <p>
              Amount: <strong>{formatCurrency(Number(drillModal.value) || 0, currency)}</strong>
            </p>
            <div className="flex justify-end gap-2">
              <GlassButton variant="outline" onClick={() => setDrillModal(null)}>
                Close
              </GlassButton>
              <GlassButton
                onClick={() => {
                  const cat = drillModal.categoryId;
                  setDrillModal(null);
                  navigate(cat ? `/transactions?categoryId=${cat}` : '/transactions');
                }}
              >
                View Transactions
              </GlassButton>
            </div>
          </div>
        )}
      </GlassModal>

      {/* Share & Schedule Modal */}
      <GlassModal
        open={actionsModalOpen}
        onClose={() => setActionsModalOpen(false)}
        title="Share, Email & Schedule"
      >
        <div className="space-y-4">
          <div className="flex flex-wrap gap-2">
            <GlassButton size="sm" variant="outline" onClick={handleEmailSelf}>
              <Mail className="h-3.5 w-3.5" /> Email PDF Now
            </GlassButton>
            <GlassButton size="sm" variant="outline" onClick={handleCreateShareLink}>
              <Share2 className="h-3.5 w-3.5" /> Copy 48h Share Link
            </GlassButton>
          </div>

          <div className="border-t border-border/50 pt-3 space-y-3">
            <p className="text-xs font-bold uppercase text-muted-foreground flex items-center gap-1.5">
              <Calendar className="h-3.5 w-3.5 text-primary" /> Schedule Recurring Delivery
            </p>
            <div className="grid grid-cols-2 gap-2">
              {(['WEEKLY', 'MONTHLY'] as const).map((f) => (
                <GlassButton
                  key={f}
                  size="sm"
                  variant={schedFreq === f ? 'primary' : 'outline'}
                  onClick={() => setSchedFreq(f)}
                >
                  {f}
                </GlassButton>
              ))}
            </div>
            <div className="grid grid-cols-3 gap-2">
              {(['pdf', 'xlsx', 'csv'] as const).map((fmt) => (
                <GlassButton
                  key={fmt}
                  size="sm"
                  variant={schedFormat === fmt ? 'primary' : 'outline'}
                  onClick={() => setSchedFormat(fmt)}
                >
                  {fmt.toUpperCase()}
                </GlassButton>
              ))}
            </div>
            <div>
              <label htmlFor="sched-email" className="text-xs font-semibold text-muted-foreground">
                Recipient Email
              </label>
              <GlassInput
                id="sched-email"
                value={schedEmail}
                onChange={(e) => setSchedEmail(e.target.value)}
                placeholder="you@domain.com"
                className="mt-1"
              />
            </div>
            <div className="flex justify-end gap-2">
              <GlassButton variant="outline" onClick={() => setActionsModalOpen(false)}>
                Close
              </GlassButton>
              <GlassButton onClick={() => createSchedule.mutate()} disabled={createSchedule.isPending}>
                <Star className="h-3.5 w-3.5" /> Activate Schedule
              </GlassButton>
            </div>
          </div>
        </div>
      </GlassModal>
    </div>
  );
}
