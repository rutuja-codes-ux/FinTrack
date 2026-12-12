import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowRight,
  BookmarkPlus,
  Calculator,
  CheckCircle2,
  Info,
  Landmark,
  PieChart,
  SlidersHorizontal,
  Sparkles,
  Target,
  Trash2,
  TrendingUp
} from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { formatCurrency } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type {
  Category,
  Goal,
  SavedScenarioItem,
  ScenarioSimulationResult,
  ScenarioType,
  SimulateScenarioRequest
} from '@/types/api';
import { GlassButton, GlassCard, GlassInput, GlassSelect, GlassSheet } from '@/components/glass';
import { Badge, EmptyState } from '@/components/ui/Feedback';

interface LoanSummaryItem {
  id: string;
  name: string;
  remainingPrincipal: number;
  emiAmount: number;
  annualInterestRate: number;
  remainingMonths: number;
  currency: string;
}

export function ScenarioPlannerPage() {
  const user = useAuthStore((s) => s.user);
  const pushToast = useUIStore((s) => s.pushToast);
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  const initialTabParam = searchParams.get('tab')?.toUpperCase();
  const initialTab: ScenarioType =
    initialTabParam === 'LOAN_PREPAY'
      ? 'LOAN_PREPAY'
      : initialTabParam === 'INCOME_BOOST'
        ? 'INCOME_BOOST'
        : 'BUDGET_CUT';

  const [scenarioType, setScenarioType] = useState<ScenarioType>(initialTab);
  const [categoryId, setCategoryId] = useState<string>('');
  const [goalId, setGoalId] = useState<string>(searchParams.get('goalId') ?? '');
  const [loanId, setLoanId] = useState<string>(searchParams.get('loanId') ?? '');
  const [cutPercent, setCutPercent] = useState<number>(20);
  const [extraMonthly, setExtraMonthly] = useState<number>(5000);
  const [lumpSum, setLumpSum] = useState<number>(0);
  const [scenarioName, setScenarioName] = useState<string>('');
  const [compareIds, setCompareIds] = useState<string[]>([]);
  const [mobileCompareOpen, setMobileCompareOpen] = useState(false);
  const [result, setResult] = useState<ScenarioSimulationResult | null>(null);

  const currency = user?.defaultCurrency || 'INR';

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data
  });

  const { data: goals } = useQuery({
    queryKey: ['goals'],
    queryFn: async () => (await api.get<Goal[]>('/goals')).data
  });

  const { data: loans } = useQuery({
    queryKey: ['loans'],
    queryFn: async () => (await api.get<LoanSummaryItem[]>('/cards-loans/loans')).data
  });

  const { data: savedScenarios } = useQuery({
    queryKey: ['scenarios'],
    queryFn: async () => (await api.get<SavedScenarioItem[]>('/scenarios')).data
  });

  const expenseCategories = (categories ?? []).filter((c) => c.type === 'EXPENSE');

  const buildPayload = (): SimulateScenarioRequest => ({
    scenarioType,
    categoryId: scenarioType === 'BUDGET_CUT' && categoryId ? categoryId : null,
    goalId: scenarioType !== 'LOAN_PREPAY' && goalId ? goalId : null,
    loanId: scenarioType === 'LOAN_PREPAY' && (loanId || loans?.[0]?.id) ? loanId || loans?.[0]?.id || null : null,
    cutPercent: scenarioType === 'BUDGET_CUT' ? Math.max(0, Math.min(95, Number(cutPercent) || 0)) : 0,
    extraMonthlyAmount:
      scenarioType === 'INCOME_BOOST' || scenarioType === 'LOAN_PREPAY'
        ? Math.max(0, Number(extraMonthly) || 0)
        : 0,
    lumpSumAmount: scenarioType === 'LOAN_PREPAY' ? Math.max(0, Number(lumpSum) || 0) : 0
  });

  const runSimulation = useMutation({
    mutationFn: async (payload: SimulateScenarioRequest) =>
      (await api.post<ScenarioSimulationResult>('/scenarios/simulate', payload)).data,
    onSuccess: (data) => setResult(data),
    onError: (err) => pushToast({ title: getApiErrorMessage(err), variant: 'error' })
  });

  useEffect(() => {
    const timer = window.setTimeout(() => {
      runSimulation.mutate(buildPayload());
    }, 180);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scenarioType, categoryId, goalId, loanId, cutPercent, extraMonthly, lumpSum, loans?.length]);

  const saveScenario = useMutation({
    mutationFn: async () => {
      const autoName =
        scenarioName.trim() ||
        (scenarioType === 'BUDGET_CUT'
          ? `Cut ${expenseCategories.find((c) => c.id === categoryId)?.name ?? 'Overall'} ${cutPercent}%`
          : scenarioType === 'INCOME_BOOST'
            ? `Extra Income +${formatCurrency(extraMonthly, currency)}/mo`
            : `Prepay ${loans?.find((l) => l.id === (loanId || loans?.[0]?.id))?.name ?? 'Loan'}`);
      return (await api.post<SavedScenarioItem>('/scenarios', { name: autoName, config: buildPayload() })).data;
    },
    onSuccess: (saved) => {
      queryClient.invalidateQueries({ queryKey: ['scenarios'] });
      setScenarioName('');
      setCompareIds((prev) => Array.from(new Set([...prev, saved.id])).slice(-3));
      pushToast({ title: `Saved "${saved.name}"`, variant: 'success' });
    },
    onError: (err) => pushToast({ title: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteScenario = useMutation({
    mutationFn: async (id: string) => api.delete(`/scenarios/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scenarios'] });
      pushToast({ title: 'Scenario removed', variant: 'default' });
    }
  });

  const applyBudget = useMutation({
    mutationFn: async (id: string) => api.post(`/scenarios/${id}/apply-budget`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['budgets'] });
      pushToast({ title: 'Monthly budget updated from scenario', variant: 'success' });
    },
    onError: (err) => pushToast({ title: getApiErrorMessage(err), variant: 'error' })
  });

  const createGoal = useMutation({
    mutationFn: async (id: string) => api.post(`/scenarios/${id}/create-goal`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['goals'] });
      pushToast({ title: 'Savings goal created from scenario', variant: 'success' });
    },
    onError: (err) => pushToast({ title: getApiErrorMessage(err), variant: 'error' })
  });

  const toggleCompare = (id: string) => {
    setCompareIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : prev.length >= 3 ? [...prev.slice(1), id] : [...prev, id]
    );
  };

  const comparedItems = (savedScenarios ?? []).filter((s) => compareIds.includes(s.id));

  return (
    <div className="space-y-6 pb-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight flex items-center gap-2">
            <SlidersHorizontal className="h-6 w-6 text-primary" /> Scenario Planner
          </h1>
          <p className="text-sm text-muted-foreground">
            Test budget cuts, extra income, or loan prepayments against your real financial history before committing.
          </p>
        </div>
        {(savedScenarios?.length ?? 0) > 0 && (
          <GlassButton variant="outline" size="sm" onClick={() => setMobileCompareOpen(true)} className="lg:hidden">
            Saved &amp; Compare ({savedScenarios?.length ?? 0})
          </GlassButton>
        )}
      </div>

      <div role="tablist" aria-label="Scenario planning mode" className="inline-flex flex-wrap gap-2 rounded-2xl border border-border/50 bg-card/60 p-1.5 backdrop-blur-md">
        {[
          { id: 'BUDGET_CUT' as ScenarioType, label: 'Budget Cut', icon: PieChart },
          { id: 'INCOME_BOOST' as ScenarioType, label: 'Income Boost', icon: TrendingUp },
          { id: 'LOAN_PREPAY' as ScenarioType, label: 'Loan Prepayment', icon: Landmark }
        ].map(({ id, label, icon: Icon }) => {
          const active = scenarioType === id;
          return (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setScenarioType(id)}
              className={`flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold transition ${
                active ? 'bg-primary text-primary-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground'
              }`}
            >
              <Icon className="h-4 w-4" />
              {label}
            </button>
          );
        })}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* Controls Panel */}
        <GlassCard className="lg:col-span-5 p-5 space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="font-bold text-base">Configure Scenario</h2>
            <Badge variant="default">Real History Model</Badge>
          </div>

          {scenarioType === 'BUDGET_CUT' && (
            <>
              <div>
                <label htmlFor="sc-category" className="text-xs font-semibold text-muted-foreground">
                  Spending Category
                </label>
                <GlassSelect
                  id="sc-category"
                  value={categoryId}
                  onChange={(e) => setCategoryId(e.target.value)}
                  className="mt-1"
                >
                  <option value="">Overall Monthly Spending</option>
                  {expenseCategories.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </GlassSelect>
              </div>

              <div>
                <div className="flex items-center justify-between">
                  <label htmlFor="sc-cut-pct" className="text-xs font-semibold text-muted-foreground">
                    Spending Reduction (%)
                  </label>
                  <span className="text-sm font-extrabold text-primary tabular-nums">{cutPercent}%</span>
                </div>
                <input
                  id="sc-cut-slider"
                  aria-label="Spending Reduction Percentage Slider"
                  type="range"
                  min={5}
                  max={80}
                  step={5}
                  value={cutPercent}
                  onChange={(e) => setCutPercent(Number(e.target.value))}
                  className="mt-2 w-full accent-primary cursor-pointer"
                />
                <GlassInput
                  id="sc-cut-pct"
                  type="number"
                  min={0}
                  max={95}
                  value={cutPercent}
                  onChange={(e) => setCutPercent(Math.max(0, Math.min(95, Number(e.target.value) || 0)))}
                  className="mt-2"
                />
              </div>
            </>
          )}

          {scenarioType === 'INCOME_BOOST' && (
            <div>
              <div className="flex items-center justify-between">
                <label htmlFor="sc-extra-income" className="text-xs font-semibold text-muted-foreground">
                  Extra Monthly Income ({currency})
                </label>
                <span className="text-sm font-extrabold text-emerald-600 dark:text-emerald-400 tabular-nums">
                  +{formatCurrency(extraMonthly, currency)}/mo
                </span>
              </div>
              <input
                aria-label="Extra Monthly Income Slider"
                type="range"
                min={500}
                max={100000}
                step={500}
                value={Math.min(100000, extraMonthly)}
                onChange={(e) => setExtraMonthly(Number(e.target.value))}
                className="mt-2 w-full accent-primary cursor-pointer"
              />
              <GlassInput
                id="sc-extra-income"
                type="number"
                min={0}
                max={100000000}
                value={extraMonthly}
                onChange={(e) => setExtraMonthly(Math.max(0, Number(e.target.value) || 0))}
                className="mt-2"
              />
            </div>
          )}

          {scenarioType === 'LOAN_PREPAY' && (
            <>
              <div>
                <label htmlFor="sc-loan" className="text-xs font-semibold text-muted-foreground">
                  Select Active Loan / EMI
                </label>
                <GlassSelect
                  id="sc-loan"
                  value={loanId || loans?.[0]?.id || ''}
                  onChange={(e) => setLoanId(e.target.value)}
                  className="mt-1"
                >
                  {(loans ?? []).length === 0 && <option value="">No active loans found</option>}
                  {(loans ?? []).map((l) => (
                    <option key={l.id} value={l.id}>
                      {l.name} ({formatCurrency(l.remainingPrincipal, l.currency)} left)
                    </option>
                  ))}
                </GlassSelect>
              </div>
              <div>
                <label htmlFor="sc-loan-extra" className="text-xs font-semibold text-muted-foreground">
                  Extra Monthly Prepayment ({currency})
                </label>
                <GlassInput
                  id="sc-loan-extra"
                  type="number"
                  min={0}
                  value={extraMonthly}
                  onChange={(e) => setExtraMonthly(Math.max(0, Number(e.target.value) || 0))}
                  className="mt-1"
                />
              </div>
              <div>
                <label htmlFor="sc-loan-lump" className="text-xs font-semibold text-muted-foreground">
                  One-Time Lump Sum Payment ({currency})
                </label>
                <GlassInput
                  id="sc-loan-lump"
                  type="number"
                  min={0}
                  value={lumpSum}
                  onChange={(e) => setLumpSum(Math.max(0, Number(e.target.value) || 0))}
                  className="mt-1"
                />
              </div>
            </>
          )}

          {scenarioType !== 'LOAN_PREPAY' && (
            <div>
              <label htmlFor="sc-goal" className="text-xs font-semibold text-muted-foreground">
                Link Savings Goal (Optional)
              </label>
              <GlassSelect id="sc-goal" value={goalId} onChange={(e) => setGoalId(e.target.value)} className="mt-1">
                <option value="">Nearest active goal</option>
                {(goals ?? []).map((g) => (
                  <option key={g.id} value={g.id}>
                    {g.name} ({formatCurrency(g.targetAmount - g.currentAmount, g.currency)} left)
                  </option>
                ))}
              </GlassSelect>
            </div>
          )}

          <div className="border-t border-border/50 pt-3 space-y-2">
            <label htmlFor="sc-save-name" className="text-xs font-semibold text-muted-foreground">
              Save Scenario for Comparison (Optional Name)
            </label>
            <div className="flex gap-2">
              <GlassInput
                id="sc-save-name"
                placeholder="e.g. Dining Trim Plan"
                value={scenarioName}
                onChange={(e) => setScenarioName(e.target.value)}
              />
              <GlassButton
                variant="secondary"
                disabled={saveScenario.isPending || Boolean(result?.insufficientData)}
                onClick={() => saveScenario.mutate()}
              >
                <BookmarkPlus className="h-4 w-4" /> Save
              </GlassButton>
            </div>
          </div>
        </GlassCard>

        {/* Live Projection Output */}
        <div className="lg:col-span-7 space-y-4">
          {result?.insufficientData && result.historyDays === 0 ? (
            <GlassCard className="p-6">
              <EmptyState
                icon={<Calculator className="h-6 w-6" />}
                title="Not enough history to project yet"
                description={
                  result.missingDataMessage ||
                  'Add at least 2 weeks of income and expenses (or an active loan) to compute real scenario projections.'
                }
                action={
                  <GlassButton onClick={() => navigate(scenarioType === 'LOAN_PREPAY' ? '/bills' : '/transactions')}>
                    {scenarioType === 'LOAN_PREPAY' ? 'Add a Loan / EMI' : 'Add Transactions'}
                  </GlassButton>
                }
              />
            </GlassCard>
          ) : (
            result && (
              <GlassCard className="p-5 sm:p-6 space-y-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Sparkles className="h-5 w-5 text-primary" />
                    <h2 className="font-bold text-lg">Projected Outcome</h2>
                  </div>
                  <Badge variant="warning">Projection</Badge>
                </div>

                {result.insufficientData && result.missingDataMessage && (
                  <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 px-3.5 py-2.5 text-xs text-amber-800 dark:text-amber-300 flex items-center gap-2">
                    <Info className="h-4 w-4 shrink-0" />
                    <span>{result.missingDataMessage}</span>
                  </div>
                )}

                <div className="rounded-2xl border border-emerald-500/25 bg-emerald-500/10 p-4">
                  <p className="text-base font-bold text-emerald-700 dark:text-emerald-300">{result.plainEnglishSummary}</p>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  <div className="rounded-xl border border-border/60 bg-card/50 p-3.5">
                    <p className="text-[11px] font-bold uppercase text-muted-foreground">Before (Monthly)</p>
                    <p className="text-lg font-extrabold mt-1 tabular-nums">
                      {formatCurrency(result.beforeMonthlyValue, result.currency)}
                    </p>
                  </div>
                  <div className="rounded-xl border border-border/60 bg-card/50 p-3.5">
                    <p className="text-[11px] font-bold uppercase text-muted-foreground flex items-center gap-1">
                      After <ArrowRight className="h-3 w-3" />
                    </p>
                    <p className="text-lg font-extrabold mt-1 text-primary tabular-nums">
                      {formatCurrency(result.afterMonthlyValue, result.currency)}
                    </p>
                  </div>
                  <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/5 p-3.5">
                    <p className="text-[11px] font-bold uppercase text-muted-foreground">Annual Impact</p>
                    <p className="text-lg font-extrabold mt-1 text-emerald-600 dark:text-emerald-400 tabular-nums">
                      +{formatCurrency(result.annualImpact, result.currency)}/yr
                    </p>
                  </div>
                </div>

                {(result.monthsSaved !== null || result.totalInterestSaved !== null) && (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    {result.beforeMonths !== null && result.afterMonths !== null && (
                      <div className="rounded-xl border border-border/60 bg-card/40 p-3.5 flex items-center justify-between">
                        <div>
                          <p className="text-xs text-muted-foreground">Timeline Comparison</p>
                          <p className="text-sm font-bold tabular-nums">
                            {result.beforeMonths} mos → {result.afterMonths} mos
                          </p>
                        </div>
                        <Badge variant="success">{result.monthsSaved ?? 0} mo faster</Badge>
                      </div>
                    )}
                    {result.totalInterestSaved !== null && (
                      <div className="rounded-xl border border-border/60 bg-card/40 p-3.5 flex items-center justify-between">
                        <div>
                          <p className="text-xs text-muted-foreground">Projected Interest Saved</p>
                          <p className="text-sm font-bold text-emerald-600 dark:text-emerald-400 tabular-nums">
                            {formatCurrency(result.totalInterestSaved, result.currency)}
                          </p>
                        </div>
                        <CheckCircle2 className="h-5 w-5 text-emerald-500" />
                      </div>
                    )}
                  </div>
                )}

                <p className="text-xs text-muted-foreground border-t border-border/50 pt-3">
                  <strong className="text-foreground">Assumptions:</strong> {result.assumptions} Figures are estimates and
                  not guarantees.
                </p>
              </GlassCard>
            )
          )}
        </div>
      </div>

      {/* Saved Scenarios & Side-by-Side Comparison */}
      <GlassCard className="p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="font-bold text-base">Saved Scenarios</h2>
            <p className="text-xs text-muted-foreground">
              Select up to 3 scenarios to compare side-by-side or convert directly into a monthly budget or savings goal.
            </p>
          </div>
          <Badge variant="outline">{savedScenarios?.length ?? 0} saved</Badge>
        </div>

        {(savedScenarios ?? []).length === 0 ? (
          <EmptyState
            icon={<Target className="h-6 w-6" />}
            title="No saved scenarios yet"
            description="Adjust the sliders above and click Save to benchmark multiple financial plans side-by-side."
          />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
            {(savedScenarios ?? []).map((s) => {
              const selected = compareIds.includes(s.id);
              return (
                <div
                  key={s.id}
                  className={`rounded-2xl border p-4 space-y-3 transition ${
                    selected ? 'border-primary bg-primary/5' : 'border-border/60 bg-card/50'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-bold text-sm">{s.name}</p>
                      <Badge variant="outline" className="mt-1">
                        {s.scenarioType.replace('_', ' ')}
                      </Badge>
                    </div>
                    <button
                      type="button"
                      onClick={() => deleteScenario.mutate(s.id)}
                      aria-label={`Delete scenario ${s.name}`}
                      className="text-muted-foreground hover:text-rose-500 p-1"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>

                  <p className="text-xs text-muted-foreground">{s.result.plainEnglishSummary}</p>

                  <div className="flex flex-wrap gap-2 pt-1">
                    <GlassButton size="sm" variant={selected ? 'primary' : 'outline'} onClick={() => toggleCompare(s.id)}>
                      {selected ? 'Comparing' : 'Compare'}
                    </GlassButton>
                    {s.result.suggestedCategoryBudgetLimit && s.result.suggestedCategoryBudgetLimit > 0 && (
                      <GlassButton
                        size="sm"
                        variant="secondary"
                        disabled={applyBudget.isPending}
                        onClick={() => applyBudget.mutate(s.id)}
                      >
                        Apply to Budget
                      </GlassButton>
                    )}
                    <GlassButton
                      size="sm"
                      variant="secondary"
                      disabled={createGoal.isPending}
                      onClick={() => createGoal.mutate(s.id)}
                    >
                      Create Goal
                    </GlassButton>
                  </div>
                </div>
              );
            })}
          </div>
        )}

        {comparedItems.length > 0 && (
          <div className="hidden lg:block overflow-x-auto border-t border-border/50 pt-4">
            <h3 className="text-sm font-bold mb-2">Side-by-Side Comparison (Projection)</h3>
            <table className="w-full text-xs text-left">
              <thead>
                <tr className="border-b border-border/50 text-muted-foreground">
                  <th className="py-2 pr-4">Scenario</th>
                  <th className="py-2 pr-4">Monthly Impact</th>
                  <th className="py-2 pr-4">Annual Impact</th>
                  <th className="py-2 pr-4">Time Saved</th>
                  <th className="py-2">Assumptions</th>
                </tr>
              </thead>
              <tbody>
                {comparedItems.map((c) => (
                  <tr key={c.id} className="border-b border-border/30">
                    <td className="py-2.5 pr-4 font-bold">{c.name}</td>
                    <td className="py-2.5 pr-4 tabular-nums text-emerald-600 dark:text-emerald-400">
                      +{formatCurrency(c.result.monthlyImpact, c.result.currency)}
                    </td>
                    <td className="py-2.5 pr-4 tabular-nums">
                      +{formatCurrency(c.result.annualImpact, c.result.currency)}
                    </td>
                    <td className="py-2.5 pr-4 tabular-nums">{c.result.monthsSaved ?? 0} mo</td>
                    <td className="py-2.5 text-muted-foreground">{c.result.assumptions}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </GlassCard>

      {/* Mobile Bottom Sheet Comparison */}
      <GlassSheet
        open={mobileCompareOpen}
        onClose={() => setMobileCompareOpen(false)}
        title="Compare Saved Scenarios"
        subtitle="Projections from your real history"
      >
        <div className="space-y-3">
          {comparedItems.length === 0 ? (
            <p className="text-sm text-muted-foreground">Tap Compare on any saved scenario card to view metrics here.</p>
          ) : (
            comparedItems.map((c) => (
              <div key={c.id} className="rounded-xl border border-border/60 p-3 space-y-1">
                <p className="font-bold text-sm">{c.name}</p>
                <p className="text-xs text-emerald-600 dark:text-emerald-400 font-semibold tabular-nums">
                  +{formatCurrency(c.result.monthlyImpact, c.result.currency)}/mo · {c.result.monthsSaved ?? 0} mo faster
                </p>
                <p className="text-[11px] text-muted-foreground">{c.result.assumptions}</p>
              </div>
            ))
          )}
        </div>
      </GlassSheet>
    </div>
  );
}
