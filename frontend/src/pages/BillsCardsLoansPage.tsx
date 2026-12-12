import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  CalendarDays,
  Check,
  CreditCard as CardIcon,
  Landmark,
  Plus,
  Repeat,
  Trash2,
  Calculator
} from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, formatCurrency, formatDateShort, todayIso } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AccountsSummary, RecurrenceFrequency } from '@/types/api';
import { GlassCard, GlassButton, GlassInput, GlassSelect, GlassSheet } from '@/components/glass';
import { Badge, EmptyState } from '@/components/ui/Feedback';

interface BillItem {
  id: string;
  title: string;
  amount: number;
  currency: string;
  frequency: RecurrenceFrequency;
  nextDueDate: string;
  daysUntilDue: number;
  dueStatus: 'OVERDUE' | 'DUE_SOON' | 'UPCOMING' | 'PAUSED';
  accountName: string;
  categoryName: string;
  categoryColor: string;
}

interface SubSummary {
  currency: string;
  totalMonthlyCost: number;
  totalAnnualCost: number;
  activeCount: number;
  items: {
    ruleId: string | null;
    merchant: string;
    monthlyCost: number;
    annualCost: number;
    currency: string;
    frequency: string;
    nextExpectedDate: string;
    priceHiked: boolean;
    previousAmount: number | null;
    duplicateSuspected: boolean;
    active: boolean;
    status: string;
  }[];
}

interface CreditCardItem {
  id: string;
  name: string;
  lastFour: string;
  creditLimit: number;
  currentBalance: number;
  statementBalance: number;
  minimumDue: number;
  utilizationPercent: number;
  billingCycleDay: number;
  dueDay: number;
  nextDueDate: string;
  daysToDue: number;
  minDueAlert: boolean;
  currency: string;
  color: string;
}

interface LoanItem {
  id: string;
  name: string;
  lender: string | null;
  principalAmount: number;
  remainingPrincipal: number;
  annualInterestRate: number;
  tenureMonths: number;
  emiAmount: number;
  nextDueDate: string;
  currency: string;
  paidPercent: number;
  schedulePreview: {
    monthIndex: number;
    dueDate: string;
    emi: number;
    principalPaid: number;
    interestPaid: number;
    closingBalance: number;
  }[];
}

interface PrepaySim {
  baseTotalInterest: number;
  newTotalInterest: number;
  interestSaved: number;
  baseMonthsRemaining: number;
  newMonthsRemaining: number;
  monthsSaved: number;
}

export function BillsCardsLoansPage() {
  const user = useAuthStore((s) => s.user);
  const pushToast = useUIStore((s) => s.pushToast);
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  const [tab, setTab] = useState<'bills' | 'subs' | 'cards' | 'loans'>('bills');
  const [billModal, setBillModal] = useState(false);
  const [cardModal, setCardModal] = useState(false);
  const [loanModal, setLoanModal] = useState(false);

  const [billTitle, setBillTitle] = useState('');
  const [billAmount, setBillAmount] = useState('1200');
  const [billDate, setBillDate] = useState(todayIso());
  const [billAccountId, setBillAccountId] = useState('');

  const [cardName, setCardName] = useState('');
  const [cardLast4, setCardLast4] = useState('4321');
  const [cardLimit, setCardLimit] = useState('100000');
  const [cardBal, setCardBal] = useState('18500');
  const [cardDueDay, setCardDueDay] = useState('15');

  const [loanName, setLoanName] = useState('');
  const [loanPrincipal, setLoanPrincipal] = useState('500000');
  const [loanRate, setLoanRate] = useState('8.5');
  const [loanTenure, setLoanTenure] = useState('60');

  const { data: accountsData } = useQuery({
    queryKey: ['accounts'],
    queryFn: async () => (await api.get<AccountsSummary>('/accounts')).data
  });

  const { data: bills } = useQuery({
    queryKey: ['bills'],
    queryFn: async () => (await api.get<BillItem[]>('/bills')).data
  });

  const { data: subs } = useQuery({
    queryKey: ['subscriptions'],
    queryFn: async () => (await api.get<SubSummary>('/subscriptions/detect')).data
  });

  const { data: cards } = useQuery({
    queryKey: ['credit-cards'],
    queryFn: async () => (await api.get<CreditCardItem[]>('/cards-loans/cards')).data
  });

  const { data: loans } = useQuery({
    queryKey: ['loans'],
    queryFn: async () => (await api.get<LoanItem[]>('/cards-loans/loans')).data
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['bills'] });
    queryClient.invalidateQueries({ queryKey: ['subscriptions'] });
    queryClient.invalidateQueries({ queryKey: ['credit-cards'] });
    queryClient.invalidateQueries({ queryKey: ['loans'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    queryClient.invalidateQueries({ queryKey: ['safe-to-spend'] });
    queryClient.invalidateQueries({ queryKey: ['accounts'] });
  };

  const createBill = useMutation({
    mutationFn: () =>
      api.post('/bills', {
        accountId: billAccountId || accountsData?.accounts[0]?.id,
        title: billTitle,
        amount: Number(billAmount),
        frequency: 'MONTHLY',
        nextDueDate: billDate
      }),
    onSuccess: () => {
      invalidate();
      setBillModal(false);
      setBillTitle('');
      pushToast({ title: 'Bill added to calendar', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const markPaid = useMutation({
    mutationFn: (id: string) => api.post(`/bills/${id}/mark-paid`),
    onSuccess: () => {
      invalidate();
      pushToast({ title: 'Bill marked paid & transaction created', variant: 'success' });
    }
  });

  const cancelSub = useMutation({
    mutationFn: (ruleId: string) => api.post(`/subscriptions/${ruleId}/cancel`),
    onSuccess: () => {
      invalidate();
      pushToast({ title: 'Subscription marked as cancelled', variant: 'success' });
    }
  });

  const createCard = useMutation({
    mutationFn: () =>
      api.post('/cards-loans/cards', {
        name: cardName,
        lastFour: cardLast4,
        creditLimit: Number(cardLimit),
        currentBalance: Number(cardBal),
        minimumDue: Math.round(Number(cardBal) * 0.05),
        billingCycleDay: 1,
        dueDay: Number(cardDueDay),
        currency: user?.defaultCurrency || 'USD'
      }),
    onSuccess: () => {
      invalidate();
      setCardModal(false);
      setCardName('');
      pushToast({ title: 'Credit card added', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteCard = useMutation({
    mutationFn: (id: string) => api.delete(`/cards-loans/cards/${id}`),
    onSuccess: () => invalidate()
  });

  const createLoan = useMutation({
    mutationFn: () =>
      api.post('/cards-loans/loans', {
        name: loanName,
        principalAmount: Number(loanPrincipal),
        annualInterestRate: Number(loanRate),
        tenureMonths: Number(loanTenure),
        currency: user?.defaultCurrency || 'USD'
      }),
    onSuccess: () => {
      invalidate();
      setLoanModal(false);
      setLoanName('');
      pushToast({ title: 'Loan & EMI schedule created', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteLoan = useMutation({
    mutationFn: (id: string) => api.delete(`/cards-loans/loans/${id}`),
    onSuccess: () => invalidate()
  });

  // Current month calendar day map for bills
  const now = new Date();
  const daysInMonth = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate();
  const billsByDay = new Map<number, BillItem[]>();
  (bills ?? []).forEach((b) => {
    const d = new Date(b.nextDueDate + 'T00:00:00');
    if (d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()) {
      const day = d.getDate();
      billsByDay.set(day, [...(billsByDay.get(day) ?? []), b]);
    }
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">Bills, Subscriptions, Cards &amp; Loans</h1>
          <p className="text-sm text-muted-foreground">Stay ahead of due dates, recurring charges, credit utilization &amp; EMIs.</p>
        </div>
        <div className="flex flex-wrap gap-1.5 rounded-2xl bg-muted/70 p-1">
          {[
            { id: 'bills', label: 'Bills Calendar', icon: CalendarDays },
            { id: 'subs', label: 'Subscriptions', icon: Repeat },
            { id: 'cards', label: 'Credit Cards', icon: CardIcon },
            { id: 'loans', label: 'Loans & EMI', icon: Landmark }
          ].map((t) => {
            const Icon = t.icon;
            return (
              <button
                key={t.id}
                type="button"
                onClick={() => setTab(t.id as typeof tab)}
                className={cn(
                  'inline-flex items-center gap-1.5 rounded-xl px-3 py-2 text-xs font-bold transition-all min-h-[38px]',
                  tab === t.id ? 'bg-primary text-primary-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground'
                )}
              >
                <Icon className="h-3.5 w-3.5" />
                {t.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* BILLS CALENDAR TAB */}
      {tab === 'bills' && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <GlassCard className="lg:col-span-2 p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="font-bold">
                {now.toLocaleString('en-US', { month: 'long', year: 'numeric' })} Due Calendar
              </h2>
              <GlassButton size="sm" onClick={() => setBillModal(true)}>
                <Plus className="h-3.5 w-3.5" /> Add Bill
              </GlassButton>
            </div>
            <div className="grid grid-cols-7 gap-1.5">
              {Array.from({ length: daysInMonth }, (_, i) => i + 1).map((day) => {
                const dayBills = billsByDay.get(day) ?? [];
                const isToday = day === now.getDate();
                return (
                  <div
                    key={day}
                    className={cn(
                      'min-h-[60px] rounded-xl border border-border/50 p-1.5 text-xs flex flex-col justify-between',
                      isToday && 'border-primary bg-primary/10',
                      dayBills.length > 0 && 'bg-amber-500/10 border-amber-500/40'
                    )}
                  >
                    <span className="font-bold tabular-nums">{day}</span>
                    {dayBills.slice(0, 2).map((b) => (
                      <span key={b.id} className="truncate rounded bg-primary/15 px-1 text-[10px] font-semibold text-primary">
                        {b.title}
                      </span>
                    ))}
                  </div>
                );
              })}
            </div>
          </GlassCard>

          <GlassCard className="p-6 space-y-3">
            <h2 className="font-bold">Upcoming &amp; Due Bills</h2>
            {!bills?.length ? (
              <EmptyState
                icon={<CalendarDays className="h-5 w-5" />}
                title="No bills scheduled"
                description="Add rent, electricity, credit card, or insurance bills."
                action={<GlassButton size="sm" onClick={() => setBillModal(true)}>Add Bill</GlassButton>}
              />
            ) : (
              <div className="space-y-2.5">
                {bills.map((b) => (
                  <div key={b.id} className="rounded-xl border border-border/60 bg-card/50 p-3 flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <span className="font-bold text-sm truncate">{b.title}</span>
                        <Badge variant={b.dueStatus === 'OVERDUE' ? 'danger' : b.dueStatus === 'DUE_SOON' ? 'warning' : 'outline'}>
                          {b.dueStatus === 'DUE_SOON' ? `In ${b.daysUntilDue}d` : b.dueStatus}
                        </Badge>
                      </div>
                      <p className="text-xs text-muted-foreground mt-0.5 tabular-nums">
                        {formatCurrency(b.amount, b.currency)} · Due {formatDateShort(b.nextDueDate)}
                      </p>
                    </div>
                    <GlassButton size="sm" variant="secondary" onClick={() => markPaid.mutate(b.id)}>
                      <Check className="h-3.5 w-3.5" /> Paid
                    </GlassButton>
                  </div>
                ))}
              </div>
            )}
          </GlassCard>
        </div>
      )}

      {/* SUBSCRIPTION DETECTOR TAB */}
      {tab === 'subs' && (
        <div className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <GlassCard className="p-5">
              <span className="text-xs font-semibold uppercase text-muted-foreground">Monthly Subscription Burn</span>
              <p className="mt-2 text-2xl font-extrabold tabular-nums">
                {formatCurrency(subs?.totalMonthlyCost ?? 0, subs?.currency)}
              </p>
            </GlassCard>
            <GlassCard className="p-5">
              <span className="text-xs font-semibold uppercase text-muted-foreground">Annualized Cost</span>
              <p className="mt-2 text-2xl font-extrabold tabular-nums">
                {formatCurrency(subs?.totalAnnualCost ?? 0, subs?.currency)}
              </p>
            </GlassCard>
            <GlassCard className="p-5">
              <span className="text-xs font-semibold uppercase text-muted-foreground">Active Subscriptions</span>
              <p className="mt-2 text-2xl font-extrabold tabular-nums">{subs?.activeCount ?? 0}</p>
            </GlassCard>
          </div>

          <GlassCard className="p-0 divide-y divide-border/50">
            {!subs?.items?.length ? (
              <div className="p-6">
                <EmptyState
                  icon={<Repeat className="h-5 w-5" />}
                  title="No subscriptions detected yet"
                  description="Add recurring subscriptions or log 2+ monthly charges to auto-detect."
                />
              </div>
            ) : (
              subs.items.map((item, idx) => (
                <div key={idx} className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 px-5 py-4">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-bold text-sm">{item.merchant}</span>
                      <Badge variant={item.active ? 'default' : 'outline'}>{item.status}</Badge>
                      {item.priceHiked && <Badge variant="danger">Price Hike</Badge>}
                      {item.duplicateSuspected && <Badge variant="warning">Duplicate</Badge>}
                    </div>
                    <p className="text-xs text-muted-foreground mt-0.5 tabular-nums">
                      {formatCurrency(item.monthlyCost, item.currency)}/mo · {formatCurrency(item.annualCost, item.currency)}/yr
                    </p>
                  </div>
                  {item.ruleId && item.active && (
                    <GlassButton size="sm" variant="outline" onClick={() => cancelSub.mutate(item.ruleId!)}>
                      Mark as Cancelled
                    </GlassButton>
                  )}
                </div>
              ))
            )}
          </GlassCard>
        </div>
      )}

      {/* CREDIT CARDS TAB */}
      {tab === 'cards' && (
        <div className="space-y-4">
          <div className="flex justify-end">
            <GlassButton onClick={() => setCardModal(true)}>
              <Plus className="h-4 w-4" /> Add Credit Card
            </GlassButton>
          </div>
          {!cards?.length ? (
            <EmptyState
              icon={<CardIcon className="h-5 w-5" />}
              title="No credit cards tracked"
              description="Monitor utilization %, statement due dates, and minimum-due alerts."
              action={<GlassButton size="sm" onClick={() => setCardModal(true)}>Add Card</GlassButton>}
            />
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
              {cards.map((c) => (
                <GlassCard key={c.id} refract scrim className="p-6 space-y-4">
                  <div className="flex items-start justify-between">
                    <div>
                      <span className="text-xs font-bold text-muted-foreground">•••• {c.lastFour}</span>
                      <h3 className="text-lg font-extrabold">{c.name}</h3>
                    </div>
                    <button
                      type="button"
                      onClick={() => deleteCard.mutate(c.id)}
                      aria-label={`Delete card ${c.name}`}
                      className="text-muted-foreground hover:text-rose-500 p-1"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                  <div className="space-y-1.5">
                    <div className="flex justify-between text-xs">
                      <span>Utilization</span>
                      <span className="font-bold tabular-nums">{c.utilizationPercent}%</span>
                    </div>
                    <div className="h-2.5 rounded-full bg-muted overflow-hidden">
                      <div
                        className={cn(
                          'h-full rounded-full',
                          c.utilizationPercent > 70 ? 'bg-rose-500' : c.utilizationPercent > 30 ? 'bg-amber-500' : 'bg-emerald-500'
                        )}
                        style={{ width: `${Math.min(100, c.utilizationPercent)}%` }}
                      />
                    </div>
                    <p className="text-xs text-muted-foreground tabular-nums">
                      Balance: {formatCurrency(c.currentBalance, c.currency)} / {formatCurrency(c.creditLimit, c.currency)}
                    </p>
                  </div>
                  <div className="flex items-center justify-between text-xs pt-2 border-t border-border/50">
                    <span>Due {formatDateShort(c.nextDueDate)} ({c.daysToDue}d)</span>
                    {c.minDueAlert && (
                      <Badge variant="danger">
                        <AlertTriangle className="h-3 w-3 mr-1" /> Min Due
                      </Badge>
                    )}
                  </div>
                </GlassCard>
              ))}
            </div>
          )}
        </div>
      )}

      {/* LOANS & EMI TAB */}
      {tab === 'loans' && (
        <div className="space-y-4">
          <div className="flex justify-end">
            <GlassButton onClick={() => setLoanModal(true)}>
              <Plus className="h-4 w-4" /> Add Loan / EMI
            </GlassButton>
          </div>
          {!loans?.length ? (
            <EmptyState
              icon={<Landmark className="h-5 w-5" />}
              title="No active loans"
              description="Track remaining principal, amortization schedule, and prepayment interest savings."
              action={<GlassButton size="sm" onClick={() => setLoanModal(true)}>Add Loan</GlassButton>}
            />
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {loans.map((l) => (
                <GlassCard key={l.id} className="p-6 space-y-4">
                  <div className="flex items-start justify-between">
                    <div>
                      <h3 className="text-lg font-extrabold">{l.name}</h3>
                      <p className="text-xs text-muted-foreground">
                        {l.annualInterestRate}% p.a. · EMI {formatCurrency(l.emiAmount, l.currency)}/mo
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => deleteLoan.mutate(l.id)}
                      aria-label={`Delete loan ${l.name}`}
                      className="text-muted-foreground hover:text-rose-500 p-1"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                  <div className="space-y-1">
                    <div className="flex justify-between text-xs tabular-nums">
                      <span>Remaining Principal</span>
                      <span className="font-bold">{formatCurrency(l.remainingPrincipal, l.currency)}</span>
                    </div>
                    <div className="h-2.5 rounded-full bg-muted overflow-hidden">
                      <div className="h-full rounded-full bg-primary" style={{ width: `${l.paidPercent}%` }} />
                    </div>
                  </div>
                  <div className="flex justify-between items-center pt-1">
                    <span className="text-xs text-muted-foreground">Next EMI: {formatDateShort(l.nextDueDate)}</span>
                    <GlassButton
                      size="sm"
                      variant="secondary"
                      onClick={() => navigate(`/scenarios?tab=loan_prepay&loanId=${l.id}`)}
                    >
                      <Calculator className="h-3.5 w-3.5" /> Prepay Scenario
                    </GlassButton>
                  </div>
                </GlassCard>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Modals */}
      <GlassSheet open={billModal} onClose={() => setBillModal(false)} title="Add Bill">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Bill Name</label>
            <GlassInput placeholder="e.g. Electricity, Apartment Rent" value={billTitle} onChange={(e) => setBillTitle(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Bill Amount ({user?.defaultCurrency || 'USD'})</label>
            <GlassInput type="number" min="0" step="0.01" placeholder="e.g. 2500" value={billAmount} onChange={(e) => setBillAmount(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Payment Account</label>
            <GlassSelect value={billAccountId || accountsData?.accounts[0]?.id || ''} onChange={(e) => setBillAccountId(e.target.value)} className="mt-1">
              {(accountsData?.accounts ?? []).map((a) => (
                <option key={a.id} value={a.id}>{a.name}</option>
              ))}
            </GlassSelect>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Next Due Date</label>
            <GlassInput type="date" value={billDate} onChange={(e) => setBillDate(e.target.value)} className="mt-1" />
          </div>
          <GlassButton className="w-full" disabled={!billTitle.trim()} onClick={() => createBill.mutate()}>
            Save Bill
          </GlassButton>
        </div>
      </GlassSheet>

      <GlassSheet open={cardModal} onClose={() => setCardModal(false)} title="Add Credit Card">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Card Name</label>
            <GlassInput placeholder="e.g. HDFC Regalia" value={cardName} onChange={(e) => setCardName(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Last 4 Digits</label>
              <GlassInput placeholder="e.g. 4242" maxLength={4} value={cardLast4} onChange={(e) => setCardLast4(e.target.value)} className="mt-1" />
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Monthly Due Day (1-31)</label>
              <GlassInput type="number" min="1" max="31" placeholder="e.g. 15" value={cardDueDay} onChange={(e) => setCardDueDay(e.target.value)} className="mt-1" />
            </div>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Credit Limit</label>
              <GlassInput type="number" min="1" placeholder="e.g. 100000" value={cardLimit} onChange={(e) => setCardLimit(e.target.value)} className="mt-1" />
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Current Statement Balance</label>
              <GlassInput type="number" min="0" placeholder="e.g. 12000" value={cardBal} onChange={(e) => setCardBal(e.target.value)} className="mt-1" />
            </div>
          </div>
          <GlassButton className="w-full" disabled={!cardName.trim()} onClick={() => createCard.mutate()}>
            Save Card
          </GlassButton>
        </div>
      </GlassSheet>

      <GlassSheet open={loanModal} onClose={() => setLoanModal(false)} title="Add Loan / EMI">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Loan Name</label>
            <GlassInput placeholder="e.g. Home Loan, Car EMI" value={loanName} onChange={(e) => setLoanName(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Remaining Principal ({user?.defaultCurrency || 'USD'})</label>
            <GlassInput type="number" min="1" placeholder="e.g. 500000" value={loanPrincipal} onChange={(e) => setLoanPrincipal(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Annual Interest Rate (%)</label>
              <GlassInput type="number" min="0" max="60" step="0.1" placeholder="e.g. 8.5" value={loanRate} onChange={(e) => setLoanRate(e.target.value)} className="mt-1" />
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Remaining Tenure (Months)</label>
              <GlassInput type="number" min="1" max="480" placeholder="e.g. 60" value={loanTenure} onChange={(e) => setLoanTenure(e.target.value)} className="mt-1" />
            </div>
          </div>
          <GlassButton className="w-full" disabled={!loanName.trim()} onClick={() => createLoan.mutate()}>
            Save Loan
          </GlassButton>
        </div>
      </GlassSheet>
    </div>
  );
}
