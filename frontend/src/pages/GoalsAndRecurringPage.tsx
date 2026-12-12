import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarClock, Play, Plus, SlidersHorizontal, Target, Trash2 } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { formatCurrency, formatDateShort, todayIso } from '@/lib/utils';
import { launchConfetti } from '@/lib/confetti';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AccountsSummary, Category, Goal, PaymentMethod, RecurrenceFrequency, RecurringRule } from '@/types/api';
import { Button } from '@/components/ui/Button';
import { Input, Select } from '@/components/ui/Input';
import { ModalSheet } from '@/components/ui/ModalSheet';
import { Card, CardContent } from '@/components/ui/Card';
import { Badge, EmptyState } from '@/components/ui/Feedback';

export function GoalsAndRecurringPage() {
  const user = useAuthStore((s) => s.user);
  const pushToast = useUIStore((s) => s.pushToast);
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  const [goalModal, setGoalModal] = useState(false);
  const [contributeGoal, setContributeGoal] = useState<Goal | null>(null);
  const [recModal, setRecModal] = useState(false);

  const [goalName, setGoalName] = useState('');
  const [goalTarget, setGoalTarget] = useState('5000');
  const [goalDate, setGoalDate] = useState(todayIso());
  const [goalAutoPct, setGoalAutoPct] = useState('10');
  const [goalIsEmergency, setGoalIsEmergency] = useState(false);
  const [contribAmount, setContribAmount] = useState('100');
  const [contribAccId, setContribAccId] = useState('');

  const [recTitle, setRecTitle] = useState('');
  const [recAmount, setRecAmount] = useState('15');
  const [recFreq, setRecFreq] = useState<RecurrenceFrequency>('MONTHLY');
  const [recAccountId, setRecAccountId] = useState('');
  const [recCategoryId, setRecCategoryId] = useState('');
  const [recDate, setRecDate] = useState(todayIso());

  const { data: goals } = useQuery({
    queryKey: ['goals'],
    queryFn: async () => (await api.get<Goal[]>('/goals')).data
  });

  const { data: recurring } = useQuery({
    queryKey: ['recurring'],
    queryFn: async () => (await api.get<RecurringRule[]>('/recurring')).data
  });

  const { data: accountsData } = useQuery({
    queryKey: ['accounts'],
    queryFn: async () => (await api.get<AccountsSummary>('/accounts')).data
  });

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['goals'] });
    queryClient.invalidateQueries({ queryKey: ['recurring'] });
    queryClient.invalidateQueries({ queryKey: ['accounts'] });
    queryClient.invalidateQueries({ queryKey: ['transactions'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const createGoal = useMutation({
    mutationFn: () =>
      api.post('/goals', {
        name: goalName,
        targetAmount: Number(goalTarget),
        currentAmount: 0,
        currency: user?.defaultCurrency || 'USD',
        targetDate: goalDate,
        autoAllocatePercent: Number(goalAutoPct) || 0,
        emergencyFund: goalIsEmergency
      }),
    onSuccess: () => {
      invalidate();
      setGoalModal(false);
      setGoalName('');
      pushToast({ title: 'Savings goal created', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const contribute = useMutation({
    mutationFn: async () =>
      (
        await api.post<Goal>(`/goals/${contributeGoal?.id}/contribute`, {
          amount: Number(contribAmount),
          sourceAccountId: contribAccId || null
        })
      ).data,
    onSuccess: (updated) => {
      invalidate();
      setContributeGoal(null);
      if (updated.status === 'COMPLETED') {
        launchConfetti();
        pushToast({ title: `Goal completed: ${updated.name}!`, variant: 'success' });
      } else {
        pushToast({ title: 'Contribution added!', variant: 'success' });
      }
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteGoal = useMutation({
    mutationFn: (id: string) => api.delete(`/goals/${id}`),
    onSuccess: () => {
      invalidate();
      pushToast({ title: 'Goal deleted', variant: 'success' });
    }
  });

  const createRecurring = useMutation({
    mutationFn: () =>
      api.post('/recurring', {
        accountId: recAccountId || accountsData?.accounts[0]?.id,
        categoryId: recCategoryId || categories?.[0]?.id || null,
        title: recTitle,
        type: 'EXPENSE',
        amount: Number(recAmount),
        paymentMethod: 'CARD' as PaymentMethod,
        frequency: recFreq,
        nextDueDate: recDate,
        autoCreate: true,
        active: true
      }),
    onSuccess: () => {
      invalidate();
      setRecModal(false);
      setRecTitle('');
      pushToast({ title: 'Recurring schedule saved', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const runDue = useMutation({
    mutationFn: () => api.post<{ processed: number }>('/recurring/run-due'),
    onSuccess: (res) => {
      invalidate();
      pushToast({ title: `Processed ${res.data.processed} due recurring rule(s)`, variant: 'success' });
    }
  });

  const deleteRecurring = useMutation({
    mutationFn: (id: string) => api.delete(`/recurring/${id}`),
    onSuccess: () => invalidate()
  });

  return (
    <div className="space-y-8">
      {/* Savings Goals */}
      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-2xl font-extrabold tracking-tight">Savings Goals</h1>
            <p className="text-sm text-muted-foreground">Track target milestones &amp; projected completion dates.</p>
          </div>
          <Button onClick={() => setGoalModal(true)}>
            <Plus className="h-4 w-4" /> New Goal
          </Button>
        </div>

        {!goals?.length ? (
          <EmptyState
            icon={<Target className="h-5 w-5" />}
            title="No savings goals yet"
            description="Create an emergency fund, vacation, or purchase target."
            action={<Button size="sm" onClick={() => setGoalModal(true)}>Create Goal</Button>}
          />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {goals.map((g) => (
              <Card key={g.id}>
                <CardContent className="p-5 space-y-3">
                  <div className="flex items-start justify-between">
                    <div>
                      <h3 className="font-bold">{g.name}</h3>
                      <p className="text-xs text-muted-foreground">
                        Target: {formatDateShort(g.targetDate)} · Projected: {formatDateShort(g.projectedCompletionDate)}
                      </p>
                    </div>
                    <div className="flex items-center gap-1">
                      <Badge variant={g.status === 'COMPLETED' ? 'success' : 'default'}>{g.progressPercent}%</Badge>
                      <button
                        type="button"
                        onClick={() => deleteGoal.mutate(g.id)}
                        aria-label={`Delete goal ${g.name}`}
                        className="p-1 text-muted-foreground hover:text-rose-500"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                  <div className="h-2.5 rounded-full bg-muted overflow-hidden">
                    <div
                      className="h-full rounded-full transition-all duration-500"
                      style={{ width: `${g.progressPercent}%`, backgroundColor: g.color || '#10B981' }}
                    />
                  </div>
                  <div className="flex items-center justify-between text-xs tabular-nums">
                    <span className="font-bold">
                      {formatCurrency(g.currentAmount, g.currency)} / {formatCurrency(g.targetAmount, g.currency)}
                    </span>
                    <span className="text-muted-foreground">Need {formatCurrency(g.monthlyRequired, g.currency)}/mo</span>
                  </div>
                  {g.status !== 'COMPLETED' && (
                    <div className="flex gap-2">
                      <Button size="sm" variant="secondary" className="flex-1" onClick={() => setContributeGoal(g)}>
                        + Contribute
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => navigate(`/scenarios?tab=budget_cut&goalId=${g.id}`)}
                      >
                        <SlidersHorizontal className="h-3.5 w-3.5" /> Scenario Plan
                      </Button>
                    </div>
                  )}
                </CardContent>
              </Card>
            ))}
          </div>
        )}
      </section>

      {/* Recurring Rules */}
      <section className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-xl font-extrabold tracking-tight flex items-center gap-2">
              <CalendarClock className="h-5 w-5 text-primary" /> Recurring Bills &amp; SIPs
            </h2>
            <p className="text-xs text-muted-foreground">Automated daily scheduler creates transactions &amp; reminders</p>
          </div>
          <div className="flex gap-2">
            <Button variant="outline" onClick={() => runDue.mutate()} disabled={runDue.isPending}>
              <Play className="h-4 w-4" /> Run Due Now
            </Button>
            <Button onClick={() => setRecModal(true)}>
              <Plus className="h-4 w-4" /> Add Recurring
            </Button>
          </div>
        </div>

        {!recurring?.length ? (
          <EmptyState
            icon={<CalendarClock className="h-5 w-5" />}
            title="No recurring schedules"
            description="Automate rent, subscriptions, or monthly investments."
          />
        ) : (
          <Card>
            <CardContent className="p-0 divide-y">
              {recurring.map((r) => (
                <div key={r.id} className="flex items-center justify-between gap-3 px-5 py-4">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-bold text-sm">{r.title}</span>
                      <Badge variant="outline">{r.frequency}</Badge>
                    </div>
                    <p className="text-xs text-muted-foreground mt-0.5">
                      Next due: {formatDateShort(r.nextDueDate)} · {r.accountName}
                    </p>
                  </div>
                  <div className="flex items-center gap-3">
                    <span className="font-bold text-sm tabular-nums">{formatCurrency(r.amount, r.currency)}</span>
                    <button
                      type="button"
                      onClick={() => deleteRecurring.mutate(r.id)}
                      aria-label={`Delete recurring ${r.title}`}
                      className="p-1.5 text-muted-foreground hover:text-rose-500"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              ))}
            </CardContent>
          </Card>
        )}
      </section>

      {/* Modals */}
      <ModalSheet open={goalModal} onClose={() => setGoalModal(false)} title="Create Savings Goal">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Goal Name</label>
            <Input placeholder="e.g. Emergency Fund, Home Downpayment" value={goalName} onChange={(e) => setGoalName(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Target Amount</label>
            <Input type="number" min="1" placeholder="e.g. 100000" value={goalTarget} onChange={(e) => setGoalTarget(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Target Date</label>
              <Input type="date" value={goalDate} onChange={(e) => setGoalDate(e.target.value)} className="mt-1" />
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Auto-Save % of Income</label>
              <Input type="number" min="0" max="100" value={goalAutoPct} onChange={(e) => setGoalAutoPct(e.target.value)} className="mt-1" />
            </div>
          </div>
          <label className="flex items-center gap-2 text-xs font-semibold">
            <input type="checkbox" checked={goalIsEmergency} onChange={(e) => setGoalIsEmergency(e.target.checked)} />
            Mark as 6x Emergency Fund goal
          </label>
          <Button className="w-full" disabled={!goalName.trim() || createGoal.isPending} onClick={() => createGoal.mutate()}>
            Create Goal
          </Button>
        </div>
      </ModalSheet>

      <ModalSheet
        open={Boolean(contributeGoal)}
        onClose={() => setContributeGoal(null)}
        title={`Contribute to ${contributeGoal?.name || ''}`}
      >
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Contribution Amount</label>
            <Input type="number" min="1" value={contribAmount} onChange={(e) => setContribAmount(e.target.value)} placeholder="e.g. 2500" className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Funding Account (Optional)</label>
            <Select value={contribAccId} onChange={(e) => setContribAccId(e.target.value)} className="mt-1">
              <option value="">Track contribution without debiting account</option>
              {(accountsData?.accounts ?? []).map((a) => (
                <option key={a.id} value={a.id}>Debit from: {a.name}</option>
              ))}
            </Select>
          </div>
          <Button className="w-full" disabled={contribute.isPending} onClick={() => contribute.mutate()}>
            Add Contribution
          </Button>
        </div>
      </ModalSheet>

      <ModalSheet open={recModal} onClose={() => setRecModal(false)} title="New Recurring Rule">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Schedule Title</label>
            <Input placeholder="e.g. Netflix, Apartment Rent" value={recTitle} onChange={(e) => setRecTitle(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Amount</label>
              <Input type="number" placeholder="e.g. 15000" value={recAmount} onChange={(e) => setRecAmount(e.target.value)} className="mt-1" />
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Frequency</label>
              <Select value={recFreq} onChange={(e) => setRecFreq(e.target.value as RecurrenceFrequency)} className="mt-1">
                <option value="DAILY">Daily</option>
                <option value="WEEKLY">Weekly</option>
                <option value="MONTHLY">Monthly</option>
                <option value="YEARLY">Yearly</option>
              </Select>
            </div>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Account</label>
            <Select value={recAccountId || accountsData?.accounts[0]?.id || ''} onChange={(e) => setRecAccountId(e.target.value)} className="mt-1">
              {(accountsData?.accounts ?? []).map((a) => (
                <option key={a.id} value={a.id}>{a.name}</option>
              ))}
            </Select>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Category</label>
            <Select value={recCategoryId || categories?.[0]?.id || ''} onChange={(e) => setRecCategoryId(e.target.value)} className="mt-1">
              {(categories ?? []).map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </Select>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Next Due Date</label>
            <Input type="date" value={recDate} onChange={(e) => setRecDate(e.target.value)} className="mt-1" />
          </div>
          <Button className="w-full" disabled={!recTitle.trim() || createRecurring.isPending} onClick={() => createRecurring.mutate()}>
            Save Schedule
          </Button>
        </div>
      </ModalSheet>
    </div>
  );
}
