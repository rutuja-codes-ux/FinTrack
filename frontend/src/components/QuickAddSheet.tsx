import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Camera, Check, Delete, MessageSquareText, Mic, MicOff, Paperclip, Sparkles } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { cn, daysAgoIso, todayIso } from '@/lib/utils';
import { scanReceiptImage } from '@/lib/receiptOcr';
import { encryptNote } from '@/lib/crypto';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type {
  AccountsSummary,
  Category,
  ParsedTransactionDraft,
  PaymentMethod,
  Transaction,
  TransactionType
} from '@/types/api';
import { GlassSheet, GlassButton, GlassInput, GlassSelect } from './glass';
import { Badge } from './ui/Feedback';

const KEYPAD_KEYS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '.', '0', 'BACK'];

/**
 * Mobile-first Quick-Add sheet with 3-tap keypad, NL/voice quick add, UPI/bank SMS parser, and Receipt OCR.
 */
export function QuickAddSheet({
  editingTx,
  onCloseOverride
}: {
  editingTx?: Transaction | null;
  onCloseOverride?: () => void;
}) {
  const { quickAddOpen, setQuickAddOpen, pushToast } = useUIStore();
  const user = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const isOpen = editingTx !== undefined ? Boolean(editingTx) : quickAddOpen;

  const [type, setType] = useState<TransactionType>('EXPENSE');
  const [amountStr, setAmountStr] = useState('0');
  const [categoryId, setCategoryId] = useState<string>('');
  const [accountId, setAccountId] = useState<string>('');
  const [destinationAccountId, setDestinationAccountId] = useState<string>('');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('UPI');
  const [transactionDate, setTransactionDate] = useState(todayIso());
  const [merchant, setMerchant] = useState('');
  const [notes, setNotes] = useState('');
  const [tagsInput, setTagsInput] = useState('');
  const [taxTag, setTaxTag] = useState('');
  const [encryptEnabled, setEncryptEnabled] = useState(false);
  const [encryptPassphrase, setEncryptPassphrase] = useState('');
  const [receiptFile, setReceiptFile] = useState<File | null>(null);
  const [showDetails, setShowDetails] = useState(false);

  // Smart modes: Natural-language / Voice, SMS Paste, Receipt OCR
  const [smartMode, setSmartMode] = useState<'none' | 'nl' | 'sms'>('none');
  const [smartInput, setSmartInput] = useState('');
  const [parsedDraft, setParsedDraft] = useState<ParsedTransactionDraft | null>(null);
  const [listening, setListening] = useState(false);
  const [scanningOcr, setScanningOcr] = useState(false);

  const { data: accountsData } = useQuery({
    queryKey: ['accounts'],
    queryFn: async () => (await api.get<AccountsSummary>('/accounts')).data,
    enabled: isOpen
  });

  const { data: categories } = useQuery({
    queryKey: ['categories'],
    queryFn: async () => (await api.get<Category[]>('/categories')).data,
    enabled: isOpen
  });

  useEffect(() => {
    if (editingTx) {
      setType(editingTx.type);
      setAmountStr(String(editingTx.amount));
      setCategoryId(editingTx.categoryId || '');
      setAccountId(editingTx.accountId);
      setDestinationAccountId(editingTx.destinationAccountId || '');
      setPaymentMethod(editingTx.paymentMethod);
      setTransactionDate(editingTx.transactionDate);
      setMerchant(editingTx.merchant || '');
      setNotes(editingTx.notes || '');
      setTagsInput(editingTx.tags?.join(', ') || '');
      setTaxTag(editingTx.taxTag || '');
      setShowDetails(true);
      setSmartMode('none');
      setParsedDraft(null);
    } else if (quickAddOpen) {
      setType('EXPENSE');
      setAmountStr('0');
      setTransactionDate(todayIso());
      setMerchant('');
      setNotes('');
      setTagsInput('');
      setTaxTag('');
      setReceiptFile(null);
      setShowDetails(false);
      setSmartMode('none');
      setSmartInput('');
      setParsedDraft(null);
    }
  }, [editingTx, quickAddOpen]);

  useEffect(() => {
    if (accountsData?.accounts?.length && !accountId) {
      setAccountId(accountsData.accounts[0].id);
      if (accountsData.accounts.length > 1) {
        setDestinationAccountId(accountsData.accounts[1].id);
      }
    }
  }, [accountsData, accountId]);

  const filteredCategories = (categories ?? []).filter((c) => c.type === (type === 'INCOME' ? 'INCOME' : 'EXPENSE'));

  useEffect(() => {
    if (type !== 'TRANSFER' && filteredCategories.length > 0) {
      const valid = filteredCategories.some((c) => c.id === categoryId);
      if (!valid) setCategoryId(filteredCategories[0].id);
    }
  }, [type, filteredCategories, categoryId]);

  const close = () => {
    if (onCloseOverride) onCloseOverride();
    else setQuickAddOpen(false);
  };

  const applyDraft = (draft: ParsedTransactionDraft) => {
    setType(draft.type);
    if (draft.amount > 0) setAmountStr(String(draft.amount));
    if (draft.categoryId) setCategoryId(draft.categoryId);
    if (draft.accountId) setAccountId(draft.accountId);
    if (draft.paymentMethod) setPaymentMethod(draft.paymentMethod);
    if (draft.transactionDate) setTransactionDate(draft.transactionDate);
    if (draft.merchant) setMerchant(draft.merchant);
    if (draft.notes) setNotes(draft.notes);
    setParsedDraft(draft);
    setShowDetails(true);
  };

  const handleSmartParse = async (endpoint: '/smart/parse-text' | '/smart/parse-sms', textToParse = smartInput) => {
    if (!textToParse.trim()) return;
    try {
      const res = await api.post<ParsedTransactionDraft>(endpoint, { text: textToParse });
      applyDraft(res.data);
    } catch (err) {
      pushToast({ title: 'Could not parse input', description: getApiErrorMessage(err), variant: 'error' });
    }
  };

  const startVoiceInput = () => {
    const SpeechRec =
      (window as unknown as { SpeechRecognition?: new () => any; webkitSpeechRecognition?: new () => any })
        .SpeechRecognition ||
      (window as unknown as { webkitSpeechRecognition?: new () => any }).webkitSpeechRecognition;

    if (!SpeechRec) {
      pushToast({
        title: 'Voice input unavailable in this browser',
        description: 'Type naturally instead (e.g. "chai 40 upi").',
        variant: 'error'
      });
      return;
    }
    const recognition = new SpeechRec();
    recognition.lang = 'en-IN';
    recognition.interimResults = false;
    recognition.maxAlternatives = 1;
    setListening(true);
    recognition.onresult = (event: any) => {
      const transcript = event.results?.[0]?.[0]?.transcript || '';
      setSmartMode('nl');
      setSmartInput(transcript);
      handleSmartParse('/smart/parse-text', transcript);
    };
    recognition.onerror = () => setListening(false);
    recognition.onend = () => setListening(false);
    recognition.start();
  };

  const handleReceiptScan = async (file: File) => {
    setReceiptFile(file);
    setScanningOcr(true);
    try {
      const result = await scanReceiptImage(file);
      if (result.amount) setAmountStr(String(result.amount));
      if (result.merchant) setMerchant(result.merchant);
      if (result.date) setTransactionDate(result.date);
      setShowDetails(true);
      pushToast({
        title: 'Receipt scanned via OCR',
        description: result.amount ? `Detected ${result.amount}${result.merchant ? ` at ${result.merchant}` : ''}` : 'Image attached; verify details below.',
        variant: 'success'
      });
    } catch {
      pushToast({ title: 'Receipt attached', description: 'OCR could not read text cleanly; please enter amount.', variant: 'default' });
    } finally {
      setScanningOcr(false);
    }
  };

  const mutation = useMutation({
    mutationFn: async () => {
      const numericAmount = parseFloat(amountStr);
      if (!numericAmount || numericAmount <= 0) {
        throw new Error('Please enter an amount greater than 0');
      }
      let encryptedCipher: string | null = null;
      if (encryptEnabled && notes.trim() && encryptPassphrase.trim()) {
        encryptedCipher = await encryptNote(notes.trim(), encryptPassphrase.trim());
      }
      const payload = {
        accountId,
        destinationAccountId: type === 'TRANSFER' ? destinationAccountId : null,
        categoryId: type === 'TRANSFER' ? null : categoryId,
        type,
        amount: numericAmount,
        currency: accountsData?.accounts.find((a) => a.id === accountId)?.currency || user?.defaultCurrency || 'USD',
        paymentMethod,
        transactionDate,
        merchant: merchant.trim() || null,
        notes: encryptEnabled ? null : (notes.trim() || null),
        tags: tagsInput
          .split(',')
          .map((t) => t.trim())
          .filter(Boolean),
        taxTag: taxTag || null,
        encrypted: encryptEnabled && Boolean(encryptedCipher),
        encryptedNote: encryptedCipher
      };

      const res = editingTx
        ? await api.put<Transaction>(`/transactions/${editingTx.id}`, payload)
        : await api.post<Transaction>('/transactions', payload);

      if (receiptFile) {
        const fd = new FormData();
        fd.append('file', receiptFile);
        await api.post(`/transactions/${res.data.id}/receipt`, fd, {
          headers: { 'Content-Type': 'multipart/form-data' }
        });
      }
      return res.data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['transactions'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['safe-to-spend'] });
      queryClient.invalidateQueries({ queryKey: ['accounts'] });
      queryClient.invalidateQueries({ queryKey: ['budgets'] });
      queryClient.invalidateQueries({ queryKey: ['analytics'] });
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
      pushToast({
        title: editingTx ? 'Transaction updated' : 'Transaction saved',
        variant: 'success'
      });
      close();
    },
    onError: (err) => {
      pushToast({
        title: 'Could not save transaction',
        description: err instanceof Error && !('isAxiosError' in err) ? err.message : getApiErrorMessage(err),
        variant: 'error'
      });
    }
  });

  const handleKeyPress = (key: string) => {
    if (key === 'BACK') {
      setAmountStr((prev) => (prev.length <= 1 ? '0' : prev.slice(0, -1)));
      return;
    }
    if (key === '.' && amountStr.includes('.')) return;
    if (amountStr.includes('.') && amountStr.split('.')[1].length >= 2) return;
    setAmountStr((prev) => (prev === '0' && key !== '.' ? key : prev + key));
  };

  return (
    <GlassSheet
      open={isOpen}
      onClose={close}
      title={editingTx ? 'Edit Transaction' : 'Quick Add'}
      subtitle="Keypad, voice, natural language, UPI SMS, or receipt scan"
    >
      <div className="space-y-4">
        {/* Smart Entry Toolbar */}
        {!editingTx && (
          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => setSmartMode(smartMode === 'nl' ? 'none' : 'nl')}
              className={cn(
                'inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-bold transition-colors',
                smartMode === 'nl' ? 'border-primary bg-primary/15 text-primary' : 'bg-card/60 hover:bg-muted/60'
              )}
            >
              <Sparkles className="h-3.5 w-3.5" /> Type Naturally
            </button>
            <button
              type="button"
              onClick={startVoiceInput}
              className={cn(
                'inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-bold transition-colors',
                listening ? 'border-rose-500 bg-rose-500/15 text-rose-500 animate-pulse' : 'bg-card/60 hover:bg-muted/60'
              )}
            >
              {listening ? <MicOff className="h-3.5 w-3.5" /> : <Mic className="h-3.5 w-3.5" />}
              {listening ? 'Listening...' : 'Voice'}
            </button>
            <button
              type="button"
              onClick={() => setSmartMode(smartMode === 'sms' ? 'none' : 'sms')}
              className={cn(
                'inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-bold transition-colors',
                smartMode === 'sms' ? 'border-primary bg-primary/15 text-primary' : 'bg-card/60 hover:bg-muted/60'
              )}
            >
              <MessageSquareText className="h-3.5 w-3.5" /> Paste UPI/SMS
            </button>
            <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-full border bg-card/60 px-3 py-1.5 text-xs font-bold hover:bg-muted/60">
              <Camera className="h-3.5 w-3.5" />
              {scanningOcr ? 'Scanning OCR...' : 'Scan Receipt'}
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp"
                capture="environment"
                className="hidden"
                onChange={(e) => e.target.files?.[0] && handleReceiptScan(e.target.files[0])}
              />
            </label>
          </div>
        )}

        {/* NL / SMS Input Box + Confirm Chip */}
        {smartMode !== 'none' && (
          <div className="rounded-2xl border border-primary/30 bg-primary/5 p-3 space-y-2.5">
            <div className="flex gap-2">
              <GlassInput
                value={smartInput}
                onChange={(e) => setSmartInput(e.target.value)}
                placeholder={
                  smartMode === 'nl'
                    ? 'e.g. "chai 40 upi" or "paid Rahul 500 for dinner"'
                    : 'Paste HDFC/ICICI/SBI/UPI SMS alert...'
                }
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    handleSmartParse(smartMode === 'nl' ? '/smart/parse-text' : '/smart/parse-sms');
                  }
                }}
              />
              <GlassButton
                type="button"
                size="sm"
                onClick={() => handleSmartParse(smartMode === 'nl' ? '/smart/parse-text' : '/smart/parse-sms')}
              >
                Parse
              </GlassButton>
            </div>
            {parsedDraft && (
              <div className="flex flex-wrap items-center gap-1.5 text-xs">
                <Badge variant="success">
                  <Check className="h-3 w-3 mr-1" />
                  {parsedDraft.type} {parsedDraft.amount}
                </Badge>
                {parsedDraft.categoryName && <Badge>{parsedDraft.categoryName}</Badge>}
                {parsedDraft.accountName && <Badge variant="outline">{parsedDraft.accountName}</Badge>}
                {parsedDraft.person && <Badge variant="warning">Person: {parsedDraft.person}</Badge>}
                <Badge variant="outline">{parsedDraft.transactionDate}</Badge>
              </div>
            )}
          </div>
        )}

        {/* Type switcher */}
        <div className="grid grid-cols-3 gap-1.5 rounded-2xl bg-muted/70 p-1">
          {(['EXPENSE', 'INCOME', 'TRANSFER'] as TransactionType[]).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setType(t)}
              className={cn(
                'min-h-[40px] rounded-xl text-xs font-bold transition-all',
                type === t ? 'bg-card text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground'
              )}
            >
              {t === 'EXPENSE' ? 'Expense' : t === 'INCOME' ? 'Income' : 'Transfer'}
            </button>
          ))}
        </div>

        {/* Amount display */}
        <div className="rounded-2xl border border-border/60 bg-card/50 p-4 text-center">
          <div className="flex items-center justify-center gap-1">
            <span className="text-xl font-bold text-muted-foreground">
              {accountsData?.accounts.find((a) => a.id === accountId)?.currency || user?.defaultCurrency || 'USD'}
            </span>
            <input
              type="number"
              step="0.01"
              inputMode="decimal"
              aria-label="Transaction amount"
              value={amountStr}
              onChange={(e) => setAmountStr(e.target.value)}
              className="w-40 bg-transparent text-center text-3xl font-extrabold tabular-nums outline-none"
            />
          </div>
          <div className="mt-2 flex flex-wrap justify-center gap-1.5">
            {['10', '25', '50', '100', '500'].map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => setAmountStr(preset)}
                className="rounded-full border border-border/60 bg-card/70 px-2.5 py-1 text-xs font-semibold hover:border-primary hover:text-primary transition-colors"
              >
                +{preset}
              </button>
            ))}
          </div>
        </div>

        {/* Mobile-friendly numeric keypad */}
        {!showDetails && smartMode === 'none' && (
          <div className="grid grid-cols-3 gap-1.5 sm:hidden" aria-label="Amount keypad">
            {KEYPAD_KEYS.map((k) => (
              <button
                key={k}
                type="button"
                onClick={() => handleKeyPress(k)}
                className="flex h-12 items-center justify-center rounded-xl border border-border/60 bg-card/65 text-base font-bold active:bg-muted"
              >
                {k === 'BACK' ? <Delete className="h-5 w-5" /> : k}
              </button>
            ))}
          </div>
        )}

        {/* Category chips */}
        {type !== 'TRANSFER' && (
          <div>
            <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground">Category</p>
            <div className="flex gap-2 overflow-x-auto pb-1">
              {filteredCategories.map((cat) => {
                const selected = cat.id === categoryId;
                return (
                  <button
                    key={cat.id}
                    type="button"
                    onClick={() => setCategoryId(cat.id)}
                    className={cn(
                      'flex shrink-0 items-center gap-2 rounded-full border px-3.5 py-2 text-xs font-semibold transition-all min-h-[40px]',
                      selected
                        ? 'border-primary bg-primary text-primary-foreground shadow-sm'
                        : 'bg-card/65 hover:bg-muted/70'
                    )}
                  >
                    <span
                      className="h-2.5 w-2.5 rounded-full"
                      style={{ backgroundColor: selected ? '#fff' : cat.color }}
                    />
                    {cat.name}
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {/* Date shortcuts + Account */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <p className="mb-1.5 text-xs font-semibold uppercase tracking-wider text-muted-foreground">Date</p>
            <div className="flex gap-1.5">
              <button
                type="button"
                onClick={() => setTransactionDate(todayIso())}
                className={cn(
                  'rounded-lg border px-2.5 py-2 text-xs font-semibold min-h-[40px]',
                  transactionDate === todayIso() ? 'border-primary bg-primary/10 text-primary' : 'bg-card/65'
                )}
              >
                Today
              </button>
              <button
                type="button"
                onClick={() => setTransactionDate(daysAgoIso(1))}
                className={cn(
                  'rounded-lg border px-2.5 py-2 text-xs font-semibold min-h-[40px]',
                  transactionDate === daysAgoIso(1) ? 'border-primary bg-primary/10 text-primary' : 'bg-card/65'
                )}
              >
                Yesterday
              </button>
              <GlassInput
                type="date"
                aria-label="Transaction date"
                value={transactionDate}
                onChange={(e) => setTransactionDate(e.target.value)}
                className="flex-1 min-w-0"
              />
            </div>
          </div>

          <div>
            <p className="mb-1.5 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              {type === 'TRANSFER' ? 'From Account' : 'Account'}
            </p>
            <GlassSelect value={accountId} onChange={(e) => setAccountId(e.target.value)} aria-label="Account">
              {(accountsData?.accounts ?? []).map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name} ({a.currency})
                </option>
              ))}
            </GlassSelect>
          </div>
        </div>

        {type === 'TRANSFER' && (
          <div>
            <p className="mb-1.5 text-xs font-semibold uppercase tracking-wider text-muted-foreground">To Account</p>
            <GlassSelect
              value={destinationAccountId}
              onChange={(e) => setDestinationAccountId(e.target.value)}
              aria-label="Destination account"
            >
              {(accountsData?.accounts ?? [])
                .filter((a) => a.id !== accountId)
                .map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.name} ({a.currency})
                  </option>
                ))}
            </GlassSelect>
          </div>
        )}

        <button
          type="button"
          onClick={() => setShowDetails((s) => !s)}
          className="text-xs font-semibold text-primary hover:underline"
        >
          {showDetails ? 'Hide extra details' : '+ Add merchant, tax tag, payment method or receipt'}
        </button>

        {showDetails && (
          <div className="space-y-3 pt-1">
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <GlassInput
                placeholder="Merchant / Person"
                value={merchant}
                onChange={(e) => setMerchant(e.target.value)}
              />
              <GlassSelect
                value={paymentMethod}
                onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                aria-label="Payment method"
              >
                <option value="UPI">UPI / Instant Pay</option>
                <option value="CARD">Card</option>
                <option value="BANK_TRANSFER">Bank Transfer</option>
                <option value="CASH">Cash</option>
                <option value="OTHER">Other</option>
              </GlassSelect>
              <GlassSelect value={taxTag} onChange={(e) => setTaxTag(e.target.value)} aria-label="Tax deduction tag">
                <option value="">No Tax Tag</option>
                <option value="80C">Section 80C</option>
                <option value="80D">Section 80D (Health)</option>
                <option value="HRA">HRA (Rent)</option>
                <option value="80CCD">80CCD (NPS)</option>
                <option value="24B">Section 24(b) Home Loan</option>
              </GlassSelect>
            </div>
            <GlassInput placeholder="Notes (optional)" value={notes} onChange={(e) => setNotes(e.target.value)} />
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <label className="flex items-center gap-1.5 font-semibold cursor-pointer">
                <input
                  type="checkbox"
                  checked={encryptEnabled}
                  onChange={(e) => setEncryptEnabled(e.target.checked)}
                />
                E2E Encrypt Note
              </label>
              {encryptEnabled && (
                <GlassInput
                  type="password"
                  placeholder="Encryption passphrase"
                  value={encryptPassphrase}
                  onChange={(e) => setEncryptPassphrase(e.target.value)}
                  className="flex-1 min-h-[36px] text-xs"
                />
              )}
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 items-center">
              <GlassInput
                placeholder="Tags (comma-separated: food, work)"
                value={tagsInput}
                onChange={(e) => setTagsInput(e.target.value)}
              />
              <label className="flex min-h-[40px] cursor-pointer items-center gap-2 rounded-xl border border-dashed px-3 text-xs font-medium text-muted-foreground hover:border-primary hover:text-primary">
                <Paperclip className="h-4 w-4 shrink-0" />
                <span className="truncate">{receiptFile ? receiptFile.name : 'Attach receipt (PNG/JPG/PDF)'}</span>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp,application/pdf"
                  className="hidden"
                  onChange={(e) => setReceiptFile(e.target.files?.[0] || null)}
                />
              </label>
            </div>
          </div>
        )}

        <GlassButton
          type="button"
          size="lg"
          className="w-full"
          disabled={mutation.isPending}
          onClick={() => mutation.mutate()}
        >
          {mutation.isPending ? 'Saving...' : editingTx ? 'Update Transaction' : 'Save Transaction'}
        </GlassButton>
      </div>
    </GlassSheet>
  );
}
