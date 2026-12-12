import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import {
  Search,
  Trash2,
  RotateCcw,
  Edit3,
  Download,
  Filter,
  CheckSquare,
  Square,
  Paperclip,
  Plus
} from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, formatCurrency, formatDateShort } from '@/lib/utils';
import { useUIStore } from '@/store/useAppStore';
import type { AccountsSummary, Category, PageResponse, Transaction, TransactionType } from '@/types/api';
import { Card, CardContent } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Input, Select } from '@/components/ui/Input';
import { Badge, EmptyState, Skeleton } from '@/components/ui/Feedback';
import { QuickAddSheet } from '@/components/QuickAddSheet';

export function TransactionsPage() {
  const { setQuickAddOpen, pushToast } = useUIStore();
  const queryClient = useQueryClient();

  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState<string>('');
  const [categoryId, setCategoryId] = useState<string>('');
  const [accountId, setAccountId] = useState<string>('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [includeDeleted, setIncludeDeleted] = useState(false);
  const [sortBy, setSortBy] = useState<'transactionDate' | 'amount'>('transactionDate');
  const [direction, setDirection] = useState<'DESC' | 'ASC'>('DESC');
  const [page, setPage] = useState(0);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [editingTx, setEditingTx] = useState<Transaction | null>(null);
  const [showFilters, setShowFilters] = useState(false);

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data
  });

  const { data: accountsData } = useQuery({
    queryKey: ['accounts'],
    queryFn: async () => (await api.get<AccountsSummary>('/accounts')).data
  });

  const { data, isLoading } = useQuery({
    queryKey: ['transactions', search, typeFilter, categoryId, accountId, startDate, endDate, includeDeleted, sortBy, direction, page],
    queryFn: async () => {
      const params = new URLSearchParams({
        page: String(page),
        size: '15',
        sortBy,
        direction,
        includeDeleted: String(includeDeleted)
      });
      if (search.trim()) params.set('search', search.trim());
      if (typeFilter) params.set('type', typeFilter);
      if (categoryId) params.set('categoryId', categoryId);
      if (accountId) params.set('accountId', accountId);
      if (startDate) params.set('startDate', startDate);
      if (endDate) params.set('endDate', endDate);
      return (await api.get<PageResponse<Transaction>>(`/transactions?${params.toString()}`)).data;
    }
  });

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['transactions'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    queryClient.invalidateQueries({ queryKey: ['accounts'] });
    queryClient.invalidateQueries({ queryKey: ['budgets'] });
    queryClient.invalidateQueries({ queryKey: ['analytics'] });
  };

  const restoreMutation = useMutation({
    mutationFn: (id: string) => api.post(`/transactions/${id}/restore`),
    onSuccess: () => {
      invalidateAll();
      pushToast({ title: 'Transaction restored', variant: 'success' });
    }
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => api.delete(`/transactions/${id}`),
    onSuccess: (_res, deletedId) => {
      invalidateAll();
      pushToast({
        title: 'Transaction deleted',
        description: 'Account balance adjusted.',
        actionLabel: 'Undo',
        onAction: () => restoreMutation.mutate(deletedId)
      });
    },
    onError: (err) => pushToast({ title: 'Delete failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const bulkMutation = useMutation({
    mutationFn: (payload: { transactionIds: string[]; action: 'DELETE' | 'RESTORE' }) =>
      api.post('/transactions/bulk', payload),
    onSuccess: (_res, vars) => {
      setSelectedIds([]);
      invalidateAll();
      pushToast({
        title: vars.action === 'DELETE' ? 'Selected transactions deleted' : 'Selected transactions restored',
        variant: 'success'
      });
    }
  });

  const downloadExport = async (format: 'csv' | 'excel' | 'pdf') => {
    const ext = format === 'excel' ? 'xlsx' : format;
    const res = await api.get(`/import-export/export/${format}`, { responseType: 'blob' });
    const url = URL.createObjectURL(res.data);
    const a = document.createElement('a');
    a.href = url;
    a.download = `fintrack-report.${ext}`;
    a.click();
    URL.revokeObjectURL(url);
    pushToast({ title: `Exported ${format.toUpperCase()} report`, variant: 'success' });
  };

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight">Transactions</h1>
          <p className="text-sm text-muted-foreground">Search, filter, bulk-edit, or swipe mobile rows to edit/delete.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" size="sm" onClick={() => downloadExport('csv')}>
            <Download className="h-3.5 w-3.5" /> CSV
          </Button>
          <Button variant="outline" size="sm" onClick={() => downloadExport('excel')}>
            <Download className="h-3.5 w-3.5" /> Excel
          </Button>
          <Button variant="outline" size="sm" onClick={() => downloadExport('pdf')}>
            <Download className="h-3.5 w-3.5" /> PDF
          </Button>
          <Button onClick={() => setQuickAddOpen(true)}>
            <Plus className="h-4 w-4" /> Add
          </Button>
        </div>
      </div>

      {/* Search & Filters */}
      <Card>
        <CardContent className="p-4 space-y-3">
          <div className="flex flex-col sm:flex-row gap-2">
            <div className="relative flex-1">
              <Search className="h-4 w-4 text-muted-foreground absolute left-3.5 top-3" />
              <Input
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setPage(0);
                }}
                placeholder="Search merchant, notes, tags, or category..."
                className="pl-10"
              />
            </div>
            <div className="flex gap-2">
              <Select
                value={typeFilter}
                onChange={(e) => {
                  setTypeFilter(e.target.value as TransactionType | '');
                  setPage(0);
                }}
                className="w-36"
                aria-label="Filter by type"
              >
                <option value="">All Types</option>
                <option value="EXPENSE">Expenses</option>
                <option value="INCOME">Income</option>
                <option value="TRANSFER">Transfers</option>
              </Select>
              <Button variant="outline" onClick={() => setShowFilters((s) => !s)}>
                <Filter className="h-4 w-4" />
                Filters
              </Button>
            </div>
          </div>

          {showFilters && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 pt-2 border-t">
              <Select value={categoryId} onChange={(e) => setCategoryId(e.target.value)} aria-label="Filter category">
                <option value="">All Categories</option>
                {(categories ?? []).map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </Select>
              <Select value={accountId} onChange={(e) => setAccountId(e.target.value)} aria-label="Filter account">
                <option value="">All Accounts</option>
                {(accountsData?.accounts ?? []).map((a) => (
                  <option key={a.id} value={a.id}>{a.name}</option>
                ))}
              </Select>
              <Input type="date" aria-label="Start date" value={startDate} onChange={(e) => setStartDate(e.target.value)} />
              <Input type="date" aria-label="End date" value={endDate} onChange={(e) => setEndDate(e.target.value)} />
              <div className="flex items-center justify-between gap-2">
                <Select
                  value={`${sortBy}:${direction}`}
                  onChange={(e) => {
                    const [s, d] = e.target.value.split(':');
                    setSortBy(s as 'transactionDate' | 'amount');
                    setDirection(d as 'DESC' | 'ASC');
                  }}
                  aria-label="Sort order"
                >
                  <option value="transactionDate:DESC">Newest First</option>
                  <option value="transactionDate:ASC">Oldest First</option>
                  <option value="amount:DESC">Highest Amount</option>
                  <option value="amount:ASC">Lowest Amount</option>
                </Select>
              </div>
              <label className="flex items-center gap-2 text-xs font-semibold text-muted-foreground sm:col-span-2">
                <input
                  type="checkbox"
                  checked={includeDeleted}
                  onChange={(e) => setIncludeDeleted(e.target.checked)}
                  className="rounded"
                />
                Show soft-deleted transactions (Trash)
              </label>
            </div>
          )}
        </CardContent>
      </Card>

      {/* Bulk Action Bar */}
      {selectedIds.length > 0 && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-primary/30 bg-primary/10 px-4 py-3">
          <span className="text-sm font-bold">{selectedIds.length} selected</span>
          <div className="flex gap-2">
            <Button
              size="sm"
              variant="destructive"
              onClick={() => bulkMutation.mutate({ transactionIds: selectedIds, action: 'DELETE' })}
            >
              <Trash2 className="h-3.5 w-3.5" /> Delete Selected
            </Button>
            {includeDeleted && (
              <Button
                size="sm"
                variant="secondary"
                onClick={() => bulkMutation.mutate({ transactionIds: selectedIds, action: 'RESTORE' })}
              >
                <RotateCcw className="h-3.5 w-3.5" /> Restore Selected
              </Button>
            )}
            <Button size="sm" variant="ghost" onClick={() => setSelectedIds([])}>Clear</Button>
          </div>
        </div>
      )}

      {/* Transactions List */}
      <Card>
        <CardContent className="p-0">
          {isLoading ? (
            <div className="p-4 space-y-3">
              {Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} className="h-14" />)}
            </div>
          ) : !data?.content?.length ? (
            <div className="p-6">
              <EmptyState
                icon={<Search className="h-5 w-5" />}
                title="No transactions match"
                description="Try clearing filters or add a new transaction."
                action={<Button size="sm" onClick={() => setQuickAddOpen(true)}>Add Transaction</Button>}
              />
            </div>
          ) : (
            <div className="divide-y overflow-x-hidden">
              {data.content.map((tx) => {
                const selected = selectedIds.includes(tx.id);
                return (
                  <motion.div
                    key={tx.id}
                    drag="x"
                    dragConstraints={{ left: -80, right: 80 }}
                    dragElastic={0.15}
                    onDragEnd={(_e, info) => {
                      if (info.offset.x < -70 && !tx.deleted) deleteMutation.mutate(tx.id);
                      if (info.offset.x > 70 && !tx.deleted) setEditingTx(tx);
                    }}
                    className={cn(
                      'flex items-center justify-between gap-3 px-4 py-3.5 hover:bg-muted/40 transition-colors',
                      tx.deleted && 'opacity-60'
                    )}
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <button
                        type="button"
                        onClick={() => toggleSelect(tx.id)}
                        aria-label={`Select transaction ${tx.merchant || tx.id}`}
                        className="text-muted-foreground hover:text-primary p-1"
                      >
                        {selected ? <CheckSquare className="h-4 w-4 text-primary" /> : <Square className="h-4 w-4" />}
                      </button>
                      <div
                        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white"
                        style={{ backgroundColor: tx.categoryColor || '#6366F1' }}
                      >
                        {(tx.categoryName || tx.type).slice(0, 2).toUpperCase()}
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <p className="truncate text-sm font-semibold">
                            {tx.merchant || tx.categoryName || 'Transfer'}
                          </p>
                          {tx.deleted && <Badge variant="danger">Deleted</Badge>}
                          {tx.receiptUrl && <Paperclip className="h-3.5 w-3.5 text-muted-foreground shrink-0" />}
                        </div>
                        <p className="truncate text-xs text-muted-foreground">
                          {tx.categoryName || 'Transfer'} · {tx.accountName} · {formatDateShort(tx.transactionDate)}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <span
                        className={cn(
                          'text-sm font-bold tabular-nums',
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

                      {tx.deleted ? (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => restoreMutation.mutate(tx.id)}
                          aria-label="Restore transaction"
                        >
                          <RotateCcw className="h-3.5 w-3.5" /> Undo
                        </Button>
                      ) : (
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            onClick={() => setEditingTx(tx)}
                            aria-label="Edit transaction"
                            className="flex h-9 w-9 items-center justify-center rounded-lg text-muted-foreground hover:bg-muted hover:text-foreground"
                          >
                            <Edit3 className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => deleteMutation.mutate(tx.id)}
                            aria-label="Delete transaction"
                            className="flex h-9 w-9 items-center justify-center rounded-lg text-muted-foreground hover:bg-rose-500/10 hover:text-rose-600"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>
                      )}
                    </div>
                  </motion.div>
                );
              })}
            </div>
          )}

          {/* Pagination */}
          {data && data.totalPages > 1 && (
            <div className="flex items-center justify-between border-t px-4 py-3">
              <span className="text-xs text-muted-foreground">
                Page {data.page + 1} of {data.totalPages} ({data.totalElements} items)
              </span>
              <div className="flex gap-2">
                <Button size="sm" variant="outline" disabled={data.first} onClick={() => setPage((p) => p - 1)}>
                  Previous
                </Button>
                <Button size="sm" variant="outline" disabled={data.last} onClick={() => setPage((p) => p + 1)}>
                  Next
                </Button>
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      <QuickAddSheet editingTx={editingTx} onCloseOverride={() => setEditingTx(null)} />
    </div>
  );
}
