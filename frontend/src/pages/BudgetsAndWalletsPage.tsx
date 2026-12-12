import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeftRight, Plus, Trash2, Wallet, PieChart, Tag } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, formatCurrency, todayIso } from '@/lib/utils';
import { useUIStore } from '@/store/useAppStore';
import type { AccountsSummary, AccountType, Budget, Category, CategoryType } from '@/types/api';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Input, Select } from '@/components/ui/Input';
import { Badge, EmptyState } from '@/components/ui/Feedback';
import { ModalSheet } from '@/components/ui/ModalSheet';

export function BudgetsAndWalletsPage() {
  const pushToast = useUIStore((s) => s.pushToast);
  const queryClient = useQueryClient();
  const now = new Date();
  const month = now.getMonth() + 1;
  const year = now.getFullYear();

  const [accountModal, setAccountModal] = useState(false);
  const [transferModal, setTransferModal] = useState(false);
  const [budgetModal, setBudgetModal] = useState(false);
  const [categoryModal, setCategoryModal] = useState(false);

  const [accName, setAccName] = useState('');
  const [accType, setAccType] = useState<AccountType>('BANK');
  const [accBalance, setAccBalance] = useState('0');
  const [accCurrency, setAccCurrency] = useState('USD');

  const [fromId, setFromId] = useState('');
  const [toId, setToId] = useState('');
  const [transferAmount, setTransferAmount] = useState('100');

  const [budgetCategoryId, setBudgetCategoryId] = useState('');
  const [budgetLimit, setBudgetLimit] = useState('500');

  const [catName, setCatName] = useState('');
  const [catType, setCatType] = useState<CategoryType>('EXPENSE');
  const [catColor, setCatColor] = useState('#6366F1');

  const { data: accountsData } = useQuery({
    queryKey: ['accounts'],
    queryFn: async () => (await api.get<AccountsSummary>('/accounts')).data
  });

  const { data: budgets } = useQuery({
    queryKey: ['budgets', month, year],
    queryFn: async () => (await api.get<Budget[]>(`/budgets?month=${month}&year=${year}`)).data
  });

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['accounts'] });
    queryClient.invalidateQueries({ queryKey: ['budgets'] });
    queryClient.invalidateQueries({ queryKey: ['categories'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const createAccount = useMutation({
    mutationFn: () =>
      api.post('/accounts', {
        name: accName,
        type: accType,
        balance: Number(accBalance),
        currency: accCurrency,
        color: '#6366F1',
        icon: 'wallet'
      }),
    onSuccess: () => {
      invalidate();
      setAccountModal(false);
      setAccName('');
      pushToast({ title: 'Account added', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const archiveAccount = useMutation({
    mutationFn: (id: string) => api.delete(`/accounts/${id}`),
    onSuccess: () => {
      invalidate();
      pushToast({ title: 'Account archived', variant: 'success' });
    }
  });

  const transferFunds = useMutation({
    mutationFn: () =>
      api.post('/accounts/transfer', {
        fromAccountId: fromId || accountsData?.accounts[0]?.id,
        toAccountId: toId || accountsData?.accounts[1]?.id,
        amount: Number(transferAmount),
        transactionDate: todayIso(),
        notes: 'Account transfer'
      }),
    onSuccess: () => {
      invalidate();
      setTransferModal(false);
      pushToast({ title: 'Transfer completed', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Transfer failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const saveBudget = useMutation({
    mutationFn: () =>
      api.post('/budgets', {
        categoryId: budgetCategoryId || null,
        month,
        year,
        amountLimit: Number(budgetLimit)
      }),
    onSuccess: () => {
      invalidate();
      setBudgetModal(false);
      pushToast({ title: 'Budget saved', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteBudget = useMutation({
    mutationFn: (id: string) => api.delete(`/budgets/${id}`),
    onSuccess: () => {
      invalidate();
      pushToast({ title: 'Budget removed', variant: 'success' });
    }
  });

  const createCategory = useMutation({
    mutationFn: () =>
      api.post('/categories', {
        name: catName,
        type: catType,
        color: catColor,
        icon: 'tag'
      }),
    onSuccess: () => {
      invalidate();
      setCategoryModal(false);
      setCatName('');
      pushToast({ title: 'Category created', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteCategory = useMutation({
    mutationFn: (id: string) => api.delete(`/categories/${id}`),
    onSuccess: () => {
      invalidate();
      pushToast({ title: 'Category deleted', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Cannot delete', description: getApiErrorMessage(err), variant: 'error' })
  });

  const expenseCategories = (categories ?? []).filter((c) => c.type === 'EXPENSE');

  return (
    <div className="space-y-8">
      {/* Wallets / Accounts */}
      <section className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h1 className="text-2xl font-extrabold tracking-tight">Wallets &amp; Budgets</h1>
            <p className="text-sm text-muted-foreground">
              Total Net Balance:{' '}
              <span className="font-bold text-foreground tabular-nums">
                {formatCurrency(accountsData?.totalBalance ?? 0, accountsData?.currency)}
              </span>
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            {(accountsData?.accounts?.length ?? 0) >= 2 && (
              <Button variant="outline" onClick={() => setTransferModal(true)}>
                <ArrowLeftRight className="h-4 w-4" /> Transfer
              </Button>
            )}
            <Button onClick={() => setAccountModal(true)}>
              <Plus className="h-4 w-4" /> Add Wallet
            </Button>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {(accountsData?.accounts ?? []).map((acc) => (
            <Card key={acc.id} className="relative overflow-hidden">
              <div className="h-1.5 w-full" style={{ backgroundColor: acc.color }} />
              <CardContent className="p-5">
                <div className="flex items-start justify-between">
                  <div>
                    <Badge variant="outline">{acc.type}</Badge>
                    <h3 className="mt-2 font-bold">{acc.name}</h3>
                  </div>
                  <button
                    type="button"
                    onClick={() => archiveAccount.mutate(acc.id)}
                    aria-label={`Archive ${acc.name}`}
                    className="p-1.5 text-muted-foreground hover:text-rose-500 rounded-lg"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
                <p className="mt-4 text-2xl font-extrabold tabular-nums">
                  {formatCurrency(acc.balance, acc.currency)}
                </p>
                {acc.currency !== accountsData?.currency && (
                  <p className="text-xs text-muted-foreground mt-0.5 tabular-nums">
                    ≈ {formatCurrency(acc.convertedBalance, accountsData?.currency)}
                  </p>
                )}
              </CardContent>
            </Card>
          ))}
        </div>
      </section>

      {/* Monthly Budgets */}
      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-xl font-extrabold tracking-tight flex items-center gap-2">
              <PieChart className="h-5 w-5 text-primary" /> Monthly Budgets
            </h2>
            <p className="text-xs text-muted-foreground">Automatic alerts trigger at 80% and 100% utilization</p>
          </div>
          <Button onClick={() => setBudgetModal(true)}>
            <Plus className="h-4 w-4" /> Set Budget
          </Button>
        </div>

        {!budgets?.length ? (
          <EmptyState
            icon={<PieChart className="h-5 w-5" />}
            title="No budgets configured this month"
            description="Set an overall monthly limit or category budgets to stay on track."
            action={<Button size="sm" onClick={() => setBudgetModal(true)}>Create Budget</Button>}
          />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {budgets.map((b) => (
              <Card key={b.id}>
                <CardContent className="p-5 space-y-3">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="h-3 w-3 rounded-full" style={{ backgroundColor: b.categoryColor }} />
                        <h3 className="font-bold text-sm">{b.categoryName}</h3>
                      </div>
                      <p className="text-xs text-muted-foreground mt-1 tabular-nums">
                        {formatCurrency(b.spentAmount, accountsData?.currency)} spent of{' '}
                        {formatCurrency(b.amountLimit, accountsData?.currency)}
                      </p>
                    </div>
                    <div className="flex items-center gap-1">
                      <Badge variant={b.status === 'EXCEEDED' ? 'danger' : b.status === 'WARNING' ? 'warning' : 'success'}>
                        {b.utilizationPercent}%
                      </Badge>
                      <button
                        type="button"
                        onClick={() => deleteBudget.mutate(b.id)}
                        aria-label={`Delete budget ${b.categoryName}`}
                        className="p-1.5 text-muted-foreground hover:text-rose-500"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                  <div className="h-2.5 rounded-full bg-muted overflow-hidden">
                    <div
                      className={cn(
                        'h-full rounded-full transition-all duration-500',
                        b.status === 'EXCEEDED' ? 'bg-rose-500' : b.status === 'WARNING' ? 'bg-amber-500' : 'bg-emerald-500'
                      )}
                      style={{ width: `${Math.min(100, b.utilizationPercent)}%` }}
                    />
                  </div>
                  <p className="text-xs text-muted-foreground tabular-nums">
                    {b.remainingAmount >= 0
                      ? `${formatCurrency(b.remainingAmount, accountsData?.currency)} remaining`
                      : `${formatCurrency(Math.abs(b.remainingAmount), accountsData?.currency)} over limit`}
                  </p>
                </CardContent>
              </Card>
            ))}
          </div>
        )}
      </section>

      {/* Categories */}
      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-xl font-extrabold tracking-tight flex items-center gap-2">
            <Tag className="h-5 w-5 text-primary" /> Categories
          </h2>
          <Button variant="outline" onClick={() => setCategoryModal(true)}>
            <Plus className="h-4 w-4" /> Custom Category
          </Button>
        </div>
        <div className="flex flex-wrap gap-2">
          {(categories ?? []).map((cat) => (
            <div key={cat.id} className="inline-flex items-center gap-2 rounded-full border bg-card px-3.5 py-2 text-xs font-semibold">
              <span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: cat.color }} />
              <span>{cat.name}</span>
              <span className="text-[10px] text-muted-foreground uppercase">{cat.type}</span>
              {!cat.isDefault && (
                <button
                  type="button"
                  onClick={() => deleteCategory.mutate(cat.id)}
                  aria-label={`Delete ${cat.name}`}
                  className="ml-1 text-muted-foreground hover:text-rose-500"
                >
                  ×
                </button>
              )}
            </div>
          ))}
        </div>
      </section>

      {/* Modals */}
      <ModalSheet open={accountModal} onClose={() => setAccountModal(false)} title="New Wallet / Account">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Account Name</label>
            <Input placeholder="e.g. Main Bank Account" value={accName} onChange={(e) => setAccName(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Account Type</label>
              <Select value={accType} onChange={(e) => setAccType(e.target.value as AccountType)} className="mt-1">
                <option value="BANK">Bank Account</option>
                <option value="CARD">Credit / Debit Card</option>
                <option value="UPI">UPI / Digital Wallet</option>
                <option value="CASH">Cash</option>
              </Select>
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Currency</label>
              <Select value={accCurrency} onChange={(e) => setAccCurrency(e.target.value)} className="mt-1">
                <option value="USD">USD</option>
                <option value="INR">INR</option>
                <option value="EUR">EUR</option>
                <option value="GBP">GBP</option>
              </Select>
            </div>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Opening Balance</label>
            <Input type="number" placeholder="e.g. 5000" value={accBalance} onChange={(e) => setAccBalance(e.target.value)} className="mt-1" />
          </div>
          <Button className="w-full" disabled={!accName.trim() || createAccount.isPending} onClick={() => createAccount.mutate()}>
            Create Account
          </Button>
        </div>
      </ModalSheet>

      <ModalSheet open={transferModal} onClose={() => setTransferModal(false)} title="Transfer Between Accounts">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Source Account</label>
            <Select value={fromId || accountsData?.accounts[0]?.id || ''} onChange={(e) => setFromId(e.target.value)} className="mt-1">
              {(accountsData?.accounts ?? []).map((a) => (
                <option key={a.id} value={a.id}>From: {a.name} ({formatCurrency(a.balance, a.currency)})</option>
              ))}
            </Select>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Destination Account</label>
            <Select value={toId || accountsData?.accounts[1]?.id || ''} onChange={(e) => setToId(e.target.value)} className="mt-1">
              {(accountsData?.accounts ?? []).map((a) => (
                <option key={a.id} value={a.id}>To: {a.name} ({formatCurrency(a.balance, a.currency)})</option>
              ))}
            </Select>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Transfer Amount</label>
            <Input type="number" value={transferAmount} onChange={(e) => setTransferAmount(e.target.value)} placeholder="e.g. 1000" className="mt-1" />
          </div>
          <Button className="w-full" disabled={transferFunds.isPending} onClick={() => transferFunds.mutate()}>
            Complete Transfer
          </Button>
        </div>
      </ModalSheet>

      <ModalSheet open={budgetModal} onClose={() => setBudgetModal(false)} title="Set Monthly Budget">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Budget Category</label>
            <Select value={budgetCategoryId} onChange={(e) => setBudgetCategoryId(e.target.value)} className="mt-1">
              <option value="">Overall Monthly Budget (All Categories)</option>
              {expenseCategories.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </Select>
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Monthly Spending Limit</label>
            <Input type="number" value={budgetLimit} onChange={(e) => setBudgetLimit(e.target.value)} placeholder="e.g. 15000" className="mt-1" />
          </div>
          <Button className="w-full" disabled={saveBudget.isPending} onClick={() => saveBudget.mutate()}>
            Save Budget
          </Button>
        </div>
      </ModalSheet>

      <ModalSheet open={categoryModal} onClose={() => setCategoryModal(false)} title="Create Custom Category">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Category Name</label>
            <Input placeholder="e.g. Fitness, Pet Care" value={catName} onChange={(e) => setCatName(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Type</label>
              <Select value={catType} onChange={(e) => setCatType(e.target.value as CategoryType)} className="mt-1">
                <option value="EXPENSE">Expense</option>
                <option value="INCOME">Income</option>
              </Select>
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Badge Color</label>
              <Input type="color" value={catColor} onChange={(e) => setCatColor(e.target.value)} aria-label="Category color" className="mt-1" />
            </div>
          </div>
          <Button className="w-full" disabled={!catName.trim() || createCategory.isPending} onClick={() => createCategory.mutate()}>
            Save Category
          </Button>
        </div>
      </ModalSheet>
    </div>
  );
}
