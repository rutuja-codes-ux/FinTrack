import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Check, ArrowRight } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AccentColor, UserProfile } from '@/types/api';
import { GlassModal, GlassButton, GlassInput, GlassSelect } from './glass';

const ACCENTS: { id: AccentColor; label: string; swatch: string }[] = [
  { id: 'indigo', label: 'Indigo', swatch: '#4F46E5' },
  { id: 'emerald', label: 'Emerald', swatch: '#10B981' },
  { id: 'rose', label: 'Rose', swatch: '#E11D48' },
  { id: 'amber', label: 'Amber', swatch: '#D97706' },
  { id: 'cyan', label: 'Cyan', swatch: '#0891B2' },
  { id: 'violet', label: 'Violet', swatch: '#7C3AED' }
];

export function OnboardingWizard({ open }: { open: boolean }) {
  const { user, setUser } = useAuthStore();
  const { accent, setAccent, pushToast } = useUIStore();
  const queryClient = useQueryClient();

  const [step, setStep] = useState(1);
  const [currency, setCurrency] = useState(user?.defaultCurrency || 'USD');
  const [bankBalance, setBankBalance] = useState('2500');
  const [monthlyBudget, setMonthlyBudget] = useState('1500');

  const completeMutation = useMutation({
    mutationFn: async () => {
      const now = new Date();
      if (parseFloat(bankBalance) > 0) {
        await api.post('/accounts', {
          name: 'Checking Balance',
          type: 'BANK',
          balance: parseFloat(bankBalance),
          currency,
          color: '#4F46E5',
          icon: 'landmark',
          isDefault: true
        });
      }
      if (parseFloat(monthlyBudget) > 0) {
        await api.post('/budgets', {
          categoryId: null,
          month: now.getMonth() + 1,
          year: now.getFullYear(),
          amountLimit: parseFloat(monthlyBudget)
        });
      }
      const res = await api.patch<UserProfile>('/users/me', {
        defaultCurrency: currency,
        accentColor: accent,
        monthlyBudgetLimit: parseFloat(monthlyBudget) || null,
        onboardingCompleted: true
      });
      return res.data;
    },
    onSuccess: (updated) => {
      setUser(updated);
      queryClient.invalidateQueries();
      pushToast({ title: 'Workspace configured!', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Setup error', description: getApiErrorMessage(err), variant: 'error' })
  });

  return (
    <GlassModal
      open={open}
      onClose={() => completeMutation.mutate()}
      title="Welcome to FinTrack"
      subtitle={`Step ${step} of 3 — Personalize your workspace`}
    >
      <div className="space-y-5">
        {step === 1 && (
          <div className="space-y-4">
            <div>
              <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Default Currency</label>
              <GlassSelect value={currency} onChange={(e) => setCurrency(e.target.value)} className="mt-1.5">
                <option value="USD">USD ($) — US Dollar</option>
                <option value="INR">INR (₹) — Indian Rupee</option>
                <option value="EUR">EUR (€) — Euro</option>
                <option value="GBP">GBP (£) — British Pound</option>
                <option value="CAD">CAD (C$) — Canadian Dollar</option>
                <option value="AUD">AUD (A$) — Australian Dollar</option>
              </GlassSelect>
            </div>
            <div>
              <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Accent Theme</label>
              <div className="mt-2 grid grid-cols-3 gap-2">
                {ACCENTS.map((a) => (
                  <button
                    key={a.id}
                    type="button"
                    onClick={() => setAccent(a.id)}
                    className={`flex items-center gap-2 rounded-xl border p-2.5 text-xs font-semibold ${
                      accent === a.id ? 'border-primary bg-primary/10' : 'hover:bg-muted/60'
                    }`}
                  >
                    <span className="h-4 w-4 rounded-full" style={{ backgroundColor: a.swatch }} />
                    {a.label}
                  </button>
                ))}
              </div>
            </div>
            <GlassButton className="w-full" onClick={() => setStep(2)}>
              Next: Starting Balance <ArrowRight className="h-4 w-4" />
            </GlassButton>
          </div>
        )}

        {step === 2 && (
          <div className="space-y-4">
            <div>
              <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Starting Bank Balance ({currency})
              </label>
              <GlassInput
                type="number"
                value={bankBalance}
                onChange={(e) => setBankBalance(e.target.value)}
                className="mt-1.5"
              />
              <p className="mt-1 text-xs text-muted-foreground">You can add Cash, UPI, and Credit Cards anytime.</p>
            </div>
            <div className="flex gap-2">
              <GlassButton variant="outline" className="flex-1" onClick={() => setStep(1)}>Back</GlassButton>
              <GlassButton className="flex-1" onClick={() => setStep(3)}>
                Next: Monthly Budget <ArrowRight className="h-4 w-4" />
              </GlassButton>
            </div>
          </div>
        )}

        {step === 3 && (
          <div className="space-y-4">
            <div>
              <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Overall Monthly Budget ({currency})
              </label>
              <GlassInput
                type="number"
                value={monthlyBudget}
                onChange={(e) => setMonthlyBudget(e.target.value)}
                className="mt-1.5"
              />
              <p className="mt-1 text-xs text-muted-foreground">We will alert you automatically at 80% and 100%.</p>
            </div>
            <div className="flex gap-2">
              <GlassButton variant="outline" className="flex-1" onClick={() => setStep(2)}>Back</GlassButton>
              <GlassButton
                className="flex-1"
                disabled={completeMutation.isPending}
                onClick={() => completeMutation.mutate()}
              >
                <Check className="h-4 w-4" />
                {completeMutation.isPending ? 'Finishing...' : 'Finish Setup'}
              </GlassButton>
            </div>
          </div>
        )}
      </div>
    </GlassModal>
  );
}
