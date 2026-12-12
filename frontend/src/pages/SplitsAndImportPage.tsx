import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, Check, Download, ExternalLink, FileSpreadsheet, Plus, Trash2, Upload, Users } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, formatCurrency, formatDateShort, todayIso } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AccountsSummary, CategorizationRule, Category, CsvPreviewRow, SplitExpense, SplitGroup } from '@/types/api';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Input, Select } from '@/components/ui/Input';
import { Badge, EmptyState } from '@/components/ui/Feedback';
import { ModalSheet } from '@/components/ui/ModalSheet';

interface TaxSummary {
  financialYear: number;
  currency: string;
  totalTaggedDeductions: number;
  sections: {
    sectionCode: string;
    label: string;
    claimedAmount: number;
    limitAmount: number;
    remainingHeadroom: number;
    utilizationPercent: number;
  }[];
  transactions: {
    transactionId: string;
    date: string;
    merchant: string | null;
    categoryName: string;
    taxTag: string;
    amount: number;
    currency: string;
  }[];
}

export function SplitsAndImportPage() {
  const user = useAuthStore((s) => s.user);
  const pushToast = useUIStore((s) => s.pushToast);
  const queryClient = useQueryClient();

  const [selectedGroupId, setSelectedGroupId] = useState<string>('');
  const [groupModal, setGroupModal] = useState(false);
  const [expenseModal, setExpenseModal] = useState(false);
  const [groupName, setGroupName] = useState('');
  const [membersInput, setMembersInput] = useState('Alex, Sam');
  const [expDesc, setExpDesc] = useState('');
  const [expAmount, setExpAmount] = useState('60');
  const [expPaidBy, setExpPaidBy] = useState('You');
  const [splitMode, setSplitMode] = useState<'EQUAL' | 'PERCENT' | 'EXACT'>('EQUAL');
  const [memberSplits, setMemberSplits] = useState<Record<string, string>>({});

  // CSV Import state
  const [dateCol, setDateCol] = useState('0');
  const [descCol, setDescCol] = useState('1');
  const [amountCol, setAmountCol] = useState('2');
  const [previewRows, setPreviewRows] = useState<CsvPreviewRow[]>([]);
  const [importAccountId, setImportAccountId] = useState('');
  const [ruleKeyword, setRuleKeyword] = useState('');
  const [ruleCategoryId, setRuleCategoryId] = useState('');

  const taxYear = new Date().getFullYear();

  const { data: groups } = useQuery({
    queryKey: ['split-groups'],
    queryFn: async () => (await api.get<SplitGroup[]>('/splits/groups')).data
  });

  const activeGroup = groups?.find((g) => g.id === selectedGroupId) || groups?.[0] || null;

  const { data: groupExpenses } = useQuery({
    queryKey: ['split-expenses', activeGroup?.id],
    queryFn: async () => (await api.get<SplitExpense[]>(`/splits/groups/${activeGroup?.id}/expenses`)).data,
    enabled: Boolean(activeGroup?.id)
  });

  const { data: taxSummary } = useQuery({
    queryKey: ['tax-summary', taxYear],
    queryFn: async () => (await api.get<TaxSummary>(`/tax/summary?year=${taxYear}`)).data
  });

  const { data: rules } = useQuery({
    queryKey: ['cat-rules'],
    queryFn: async () => (await api.get<CategorizationRule[]>('/import-export/rules')).data
  });

  const { data: accountsData } = useQuery({
    queryKey: ['accounts'],
    queryFn: async () => (await api.get<AccountsSummary>('/accounts')).data
  });

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data
  });

  const createGroup = useMutation({
    mutationFn: () =>
      api.post<SplitGroup>('/splits/groups', {
        name: groupName,
        currency: user?.defaultCurrency || 'USD',
        members: membersInput.split(',').map((m) => m.trim()).filter(Boolean)
      }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['split-groups'] });
      setSelectedGroupId(res.data.id);
      setGroupModal(false);
      setGroupName('');
      pushToast({ title: 'Split group created', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const addSplitExpense = useMutation({
    mutationFn: () => {
      const numericMap: Record<string, number> = {};
      if (splitMode !== 'EQUAL' && activeGroup) {
        activeGroup.members.forEach((m) => {
          numericMap[m] = Number(memberSplits[m] || 0);
        });
      }
      return api.post(`/splits/groups/${activeGroup?.id}/expenses`, {
        description: expDesc,
        totalAmount: Number(expAmount),
        paidBy: expPaidBy,
        expenseDate: todayIso(),
        splitMode,
        customSplits: splitMode === 'EXACT' ? numericMap : null,
        percentSplits: splitMode === 'PERCENT' ? numericMap : null
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['split-groups'] });
      queryClient.invalidateQueries({ queryKey: ['split-expenses'] });
      setExpenseModal(false);
      setExpDesc('');
      pushToast({ title: 'Shared expense added', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const settleExpense = useMutation({
    mutationFn: (id: string) => api.post(`/splits/expenses/${id}/settle`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['split-groups'] });
      queryClient.invalidateQueries({ queryKey: ['split-expenses'] });
      pushToast({ title: 'Marked as settled', variant: 'success' });
    }
  });

  const recordTransferSettlement = useMutation({
    mutationFn: (s: { fromMember: string; toMember: string; amount: number }) =>
      api.post(`/splits/groups/${activeGroup?.id}/settle-transfer`, s),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['split-groups'] });
      pushToast({ title: 'Settlement recorded in group history', variant: 'success' });
    }
  });

  const downloadTaxReport = async () => {
    const res = await api.get(`/tax/export?year=${taxYear}`, { responseType: 'blob' });
    const url = URL.createObjectURL(res.data);
    const a = document.createElement('a');
    a.href = url;
    a.download = `fintrack-tax-report-${taxYear}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    pushToast({ title: 'Tax report downloaded', variant: 'success' });
  };

  const createRule = useMutation({
    mutationFn: () =>
      api.post('/import-export/rules', {
        keyword: ruleKeyword,
        categoryId: ruleCategoryId || categories?.[0]?.id
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['cat-rules'] });
      setRuleKeyword('');
      pushToast({ title: 'Auto-categorization rule added', variant: 'success' });
    }
  });

  const deleteRule = useMutation({
    mutationFn: (id: string) => api.delete(`/import-export/rules/${id}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['cat-rules'] })
  });

  const handleCsvUpload = async (file: File) => {
    const fd = new FormData();
    fd.append('file', file);
    try {
      const res = await api.post<CsvPreviewRow[]>(
        `/import-export/csv/preview?dateCol=${dateCol}&descCol=${descCol}&amountCol=${amountCol}&hasHeader=true`,
        fd,
        { headers: { 'Content-Type': 'multipart/form-data' } }
      );
      setPreviewRows(res.data);
      if (!importAccountId && accountsData?.accounts?.[0]) {
        setImportAccountId(accountsData.accounts[0].id);
      }
      pushToast({ title: `Parsed ${res.data.length} CSV row(s)`, variant: 'success' });
    } catch (err) {
      pushToast({ title: 'CSV parse failed', description: getApiErrorMessage(err), variant: 'error' });
    }
  };

  const confirmImport = useMutation({
    mutationFn: () =>
      api.post<{ imported: number }>('/import-export/csv/confirm', {
        accountId: importAccountId || accountsData?.accounts[0]?.id,
        rows: previewRows.map((r) => ({
          date: r.date,
          description: r.description,
          amount: r.amount,
          type: r.type,
          categoryId: r.suggestedCategoryId
        }))
      }),
    onSuccess: (res) => {
      setPreviewRows([]);
      queryClient.invalidateQueries({ queryKey: ['transactions'] });
      queryClient.invalidateQueries({ queryKey: ['accounts'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      pushToast({ title: `Imported ${res.data.imported} transactions!`, variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Import failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  return (
    <div className="space-y-8">
      {/* Shared Expenses 2.0 Section */}
      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-2xl font-extrabold tracking-tight flex items-center gap-2">
              <Users className="h-6 w-6 text-primary" /> Shared Split Ledger 2.0
            </h1>
            <p className="text-sm text-muted-foreground">Equal, % or exact splits, minimal settle-up transfers, UPI pay links &amp; history.</p>
          </div>
          <Button onClick={() => setGroupModal(true)}>
            <Plus className="h-4 w-4" /> New Group
          </Button>
        </div>

        {!groups?.length ? (
          <EmptyState
            icon={<Users className="h-5 w-5" />}
            title="No split groups yet"
            description="Create a group with friends to split bills and settle up in minimum transfers."
            action={<Button size="sm" onClick={() => setGroupModal(true)}>Create Group</Button>}
          />
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="space-y-2">
              {groups.map((g) => (
                <button
                  key={g.id}
                  type="button"
                  onClick={() => setSelectedGroupId(g.id)}
                  className={cn(
                    'w-full text-left rounded-2xl border p-4 transition-all',
                    activeGroup?.id === g.id ? 'border-primary bg-primary/10 shadow-sm' : 'liquid-glass hover:bg-muted/40'
                  )}
                >
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-sm">{g.name}</span>
                    <span className="text-xs font-bold tabular-nums">{formatCurrency(g.totalSpent, g.currency)}</span>
                  </div>
                  <p className="text-xs text-muted-foreground mt-1">{g.members.join(', ')}</p>
                </button>
              ))}
            </div>

            {activeGroup && (
              <Card className="lg:col-span-2">
                <CardHeader className="flex flex-row items-center justify-between">
                  <div>
                    <CardTitle>{activeGroup.name} Balances &amp; Settle-Up</CardTitle>
                    <p className="text-xs text-muted-foreground">Optimized minimum transfers + UPI deep links</p>
                  </div>
                  <Button size="sm" onClick={() => setExpenseModal(true)}>
                    <Plus className="h-3.5 w-3.5" /> Add Bill
                  </Button>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                    {activeGroup.balances.map((b) => (
                      <div key={b.member} className="rounded-xl border border-border/60 bg-card/50 p-3">
                        <p className="text-xs font-semibold text-muted-foreground">{b.member}</p>
                        <p
                          className={cn(
                            'text-base font-extrabold tabular-nums mt-0.5',
                            b.netBalance > 0
                              ? 'text-emerald-600 dark:text-emerald-400'
                              : b.netBalance < 0
                              ? 'text-rose-600 dark:text-rose-400'
                              : ''
                          )}
                        >
                          {b.netBalance > 0 ? '+' : ''}
                          {formatCurrency(b.netBalance, activeGroup.currency)}
                        </p>
                      </div>
                    ))}
                  </div>

                  {/* Minimal Settle-Up Suggestions */}
                  {activeGroup.suggestions && activeGroup.suggestions.length > 0 && (
                    <div className="rounded-2xl border border-primary/30 bg-primary/5 p-3.5 space-y-2">
                      <p className="text-xs font-bold uppercase tracking-wider text-primary">
                        Minimal Settle-Up Plan ({activeGroup.suggestions.length} transfer{activeGroup.suggestions.length > 1 ? 's' : ''})
                      </p>
                      {activeGroup.suggestions.map((s, i) => (
                        <div key={i} className="flex flex-wrap items-center justify-between gap-2 text-xs">
                          <span className="font-semibold flex items-center gap-1.5">
                            {s.fromMember} <ArrowRight className="h-3 w-3" /> {s.toMember}:{' '}
                            <strong className="tabular-nums">{formatCurrency(s.amount, activeGroup.currency)}</strong>
                          </span>
                          <div className="flex gap-1.5">
                            <a
                              href={s.upiDeepLink}
                              className="inline-flex items-center gap-1 rounded-lg border border-primary/40 px-2.5 py-1 text-[11px] font-bold text-primary hover:bg-primary/10"
                            >
                              Pay via UPI <ExternalLink className="h-3 w-3" />
                            </a>
                            <Button
                              size="sm"
                              variant="secondary"
                              onClick={() => recordTransferSettlement.mutate(s)}
                            >
                              Record Paid
                            </Button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}

                  <div className="divide-y divide-border/50 border-t border-border/50 pt-2">
                    {(groupExpenses ?? []).map((exp) => (
                      <div key={exp.id} className="flex items-center justify-between gap-3 py-3">
                        <div>
                          <div className="flex items-center gap-2">
                            <span className="text-sm font-semibold">{exp.description}</span>
                            {exp.settled && <Badge variant="success">Settled</Badge>}
                          </div>
                          <p className="text-xs text-muted-foreground">
                            Paid by {exp.paidBy} · {formatDateShort(exp.expenseDate)}
                          </p>
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="font-bold text-sm tabular-nums">
                            {formatCurrency(exp.totalAmount, activeGroup.currency)}
                          </span>
                          {!exp.settled && (
                            <Button size="sm" variant="outline" onClick={() => settleExpense.mutate(exp.id)}>
                              <Check className="h-3.5 w-3.5" /> Settle
                            </Button>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>

                  {activeGroup.settlementHistory && activeGroup.settlementHistory.length > 0 && (
                    <div className="border-t border-border/50 pt-3 space-y-1">
                      <p className="text-xs font-bold uppercase text-muted-foreground">Settlement History</p>
                      {activeGroup.settlementHistory.map((h, idx) => (
                        <p key={idx} className="text-xs text-muted-foreground tabular-nums">
                          ✓ {h.fromMember} paid {h.toMember} {formatCurrency(h.amount, activeGroup.currency)} on{' '}
                          {formatDateShort(h.settledAt.slice(0, 10))}
                        </p>
                      ))}
                    </div>
                  )}
                </CardContent>
              </Card>
            )}
          </div>
        )}
      </section>

      {/* India Tax Helper Section */}
      {taxSummary && (
        <section className="space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <h2 className="text-xl font-extrabold tracking-tight flex items-center gap-2">
                <FileSpreadsheet className="h-5 w-5 text-primary" /> India Tax Helper (FY {taxSummary.financialYear})
              </h2>
              <p className="text-xs text-muted-foreground tabular-nums">
                Tag transactions as 80C / 80D / HRA / 80CCD / 24B · Total claimed:{' '}
                {formatCurrency(taxSummary.totalTaggedDeductions, taxSummary.currency)}
              </p>
            </div>
            <Button variant="outline" size="sm" onClick={downloadTaxReport}>
              <Download className="h-3.5 w-3.5" /> Export Tax CSV
            </Button>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
            {taxSummary.sections.map((sec) => (
              <Card key={sec.sectionCode}>
                <CardContent className="p-4 space-y-2">
                  <div className="flex items-center justify-between">
                    <Badge>{sec.sectionCode}</Badge>
                    <span className="text-xs font-bold tabular-nums">{sec.utilizationPercent}%</span>
                  </div>
                  <p className="text-xs font-semibold truncate">{sec.label}</p>
                  <div className="h-2 rounded-full bg-muted overflow-hidden">
                    <div className="h-full rounded-full bg-primary" style={{ width: `${sec.utilizationPercent}%` }} />
                  </div>
                  <p className="text-[11px] text-muted-foreground tabular-nums">
                    {formatCurrency(sec.claimedAmount, taxSummary.currency)} / {formatCurrency(sec.limitAmount, taxSummary.currency)}
                  </p>
                </CardContent>
              </Card>
            ))}
          </div>
        </section>
      )}

      {/* Bank CSV Import & Rules */}
      <section className="space-y-4">
        <div>
          <h2 className="text-xl font-extrabold tracking-tight flex items-center gap-2">
            <Upload className="h-5 w-5 text-primary" /> Bank Statement CSV Import &amp; Auto-Categorization
          </h2>
          <p className="text-xs text-muted-foreground">Map CSV columns, preview auto-categorized rows, and import safely.</p>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <Card className="lg:col-span-2">
            <CardContent className="p-5 space-y-4">
              <div className="grid grid-cols-3 gap-2">
                <div>
                  <label className="text-[11px] font-semibold text-muted-foreground">Date Col Index</label>
                  <Input type="number" min="0" value={dateCol} onChange={(e) => setDateCol(e.target.value)} />
                </div>
                <div>
                  <label className="text-[11px] font-semibold text-muted-foreground">Description Col</label>
                  <Input type="number" min="0" value={descCol} onChange={(e) => setDescCol(e.target.value)} />
                </div>
                <div>
                  <label className="text-[11px] font-semibold text-muted-foreground">Amount Col</label>
                  <Input type="number" min="0" value={amountCol} onChange={(e) => setAmountCol(e.target.value)} />
                </div>
              </div>

              <label className="flex flex-col items-center justify-center rounded-2xl border-2 border-dashed p-6 cursor-pointer hover:border-primary transition-colors">
                <Upload className="h-6 w-6 text-primary mb-2" />
                <span className="text-sm font-semibold">Click to upload bank CSV file</span>
                <span className="text-xs text-muted-foreground mt-0.5">Standard CSV with header row</span>
                <input
                  type="file"
                  accept=".csv,text/csv"
                  className="hidden"
                  onChange={(e) => e.target.files?.[0] && handleCsvUpload(e.target.files[0])}
                />
              </label>

              {previewRows.length > 0 && (
                <div className="space-y-3">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                    <Select value={importAccountId} onChange={(e) => setImportAccountId(e.target.value)} className="sm:w-64">
                      {(accountsData?.accounts ?? []).map((a) => (
                        <option key={a.id} value={a.id}>Import into: {a.name}</option>
                      ))}
                    </Select>
                    <Button onClick={() => confirmImport.mutate()} disabled={confirmImport.isPending}>
                      Import {previewRows.length} Rows
                    </Button>
                  </div>
                  <div className="max-h-60 overflow-y-auto divide-y rounded-xl border">
                    {previewRows.map((r, idx) => (
                      <div key={idx} className="flex items-center justify-between gap-2 px-3 py-2 text-xs">
                        <div className="min-w-0">
                          <p className="font-semibold truncate">{r.description}</p>
                          <p className="text-muted-foreground">{r.date} · {r.type}</p>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          <Select
                            value={r.suggestedCategoryId}
                            onChange={(e) => {
                              const next = [...previewRows];
                              next[idx] = { ...r, suggestedCategoryId: e.target.value };
                              setPreviewRows(next);
                            }}
                            className="w-36 min-h-[32px] text-xs"
                          >
                            {(categories ?? []).map((c) => (
                              <option key={c.id} value={c.id}>{c.name}</option>
                            ))}
                          </Select>
                          <span className="font-bold tabular-nums">{r.amount}</span>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Auto-Categorization Rules</CardTitle>
              <p className="text-xs text-muted-foreground">Match merchant keywords on CSV import</p>
            </CardHeader>
            <CardContent className="space-y-3">
              <Input placeholder="Keyword (e.g. uber, starbucks)" value={ruleKeyword} onChange={(e) => setRuleKeyword(e.target.value)} />
              <Select value={ruleCategoryId || categories?.[0]?.id || ''} onChange={(e) => setRuleCategoryId(e.target.value)}>
                {(categories ?? []).map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </Select>
              <Button size="sm" className="w-full" disabled={!ruleKeyword.trim()} onClick={() => createRule.mutate()}>
                Add Rule
              </Button>
              <div className="space-y-1.5 pt-2 border-t">
                {(rules ?? []).map((r) => (
                  <div key={r.id} className="flex items-center justify-between text-xs rounded-lg bg-muted/50 px-2.5 py-1.5">
                    <span>
                      <strong>"{r.keyword}"</strong> → {r.categoryName}
                    </span>
                    <button
                      type="button"
                      onClick={() => deleteRule.mutate(r.id)}
                      aria-label={`Delete rule ${r.keyword}`}
                      className="text-muted-foreground hover:text-rose-500"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            </CardContent>
          </Card>
        </div>
      </section>

      <ModalSheet open={groupModal} onClose={() => setGroupModal(false)} title="Create Split Group">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Group Name</label>
            <Input placeholder="e.g. Goa Trip, Flatmates" value={groupName} onChange={(e) => setGroupName(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Members (comma-separated)</label>
            <Input placeholder="e.g. Alex, Sam" value={membersInput} onChange={(e) => setMembersInput(e.target.value)} className="mt-1" />
          </div>
          <Button className="w-full" disabled={!groupName.trim()} onClick={() => createGroup.mutate()}>
            Create Group
          </Button>
        </div>
      </ModalSheet>

      <ModalSheet open={expenseModal} onClose={() => setExpenseModal(false)} title="Add Shared Bill">
        <div className="space-y-4">
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Description</label>
            <Input placeholder="e.g. Group Dinner, Utilities" value={expDesc} onChange={(e) => setExpDesc(e.target.value)} className="mt-1" />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Total Amount</label>
            <Input type="number" placeholder="e.g. 2400" value={expAmount} onChange={(e) => setExpAmount(e.target.value)} className="mt-1" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Paid By</label>
              <Select value={expPaidBy} onChange={(e) => setExpPaidBy(e.target.value)} className="mt-1">
                {(activeGroup?.members ?? ['You']).map((m) => (
                  <option key={m} value={m}>{m}</option>
                ))}
              </Select>
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Split Method</label>
              <Select value={splitMode} onChange={(e) => setSplitMode(e.target.value as 'EQUAL' | 'PERCENT' | 'EXACT')} className="mt-1">
                <option value="EQUAL">Split Equally</option>
                <option value="PERCENT">Split by %</option>
                <option value="EXACT">Split by Exact Amount</option>
              </Select>
            </div>
          </div>
          {splitMode !== 'EQUAL' && activeGroup && (
            <div className="space-y-2 rounded-xl border p-3">
              {activeGroup.members.map((m) => (
                <div key={m} className="flex items-center justify-between gap-2 text-xs">
                  <span className="font-semibold">{m}</span>
                  <Input
                    type="number"
                    placeholder={splitMode === 'PERCENT' ? '%' : 'Amount'}
                    value={memberSplits[m] || ''}
                    onChange={(e) => setMemberSplits((prev) => ({ ...prev, [m]: e.target.value }))}
                    className="w-28 min-h-[34px]"
                  />
                </div>
              ))}
            </div>
          )}
          <Button className="w-full" disabled={!expDesc.trim()} onClick={() => addSplitExpense.mutate()}>
            Save Shared Bill
          </Button>
        </div>
      </ModalSheet>
    </div>
  );
}
