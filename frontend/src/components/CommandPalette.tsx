import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Search,
  LayoutDashboard,
  ArrowLeftRight,
  PieChart,
  BarChart3,
  Target,
  Users,
  Settings,
  Plus,
  Moon,
  Sun,
  Download,
  Sparkles,
  EyeOff,
  CalendarDays,
  HeartPulse,
  FileBarChart2,
  SlidersHorizontal
} from 'lucide-react';
import { useUIStore } from '@/store/useAppStore';
import { api } from '@/lib/api';

export function CommandPalette() {
  const {
    commandOpen,
    setCommandOpen,
    setQuickAddOpen,
    theme,
    setTheme,
    toggleHideBalances,
    pushToast
  } = useUIStore();
  const [query, setQuery] = useState('');
  const navigate = useNavigate();

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCommandOpen(!commandOpen);
      } else if (e.key === 'Escape' && commandOpen) {
        setCommandOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [commandOpen, setCommandOpen]);

  const commands = useMemo(
    () => [
      { id: 'add-tx', label: 'Quick Add Transaction', hint: 'Expense or Income', icon: Plus, run: () => setQuickAddOpen(true) },
      { id: 'nav-dash', label: 'Go to Dashboard', hint: 'Overview & net balance', icon: LayoutDashboard, run: () => navigate('/') },
      { id: 'nav-tx', label: 'Go to Transactions', hint: 'Search, filter & bulk edit', icon: ArrowLeftRight, run: () => navigate('/transactions') },
      { id: 'nav-budgets', label: 'Go to Budgets & Wallets', hint: 'Limits & wallets', icon: PieChart, run: () => navigate('/budgets') },
      { id: 'nav-analytics', label: 'Go to Spending Analytics', hint: 'Heatmaps & forecasts', icon: BarChart3, run: () => navigate('/analytics') },
      { id: 'nav-goals', label: 'Go to Goals & Recurring', hint: 'Targets & subscriptions', icon: Target, run: () => navigate('/goals') },
      { id: 'nav-bills', label: 'Go to Bills, Cards & Loans', hint: 'Calendar, subscriptions & EMI', icon: CalendarDays, run: () => navigate('/bills') },
      { id: 'nav-wealth', label: 'Go to Net Worth & Health', hint: 'Assets, health score & digest', icon: HeartPulse, run: () => navigate('/wealth') },
      { id: 'nav-scenarios', label: 'Go to Scenario Planner', hint: 'Budget cut, income & loan projections', icon: SlidersHorizontal, run: () => navigate('/scenarios') },
      { id: 'nav-reports', label: 'Go to Reports Center', hint: 'Statements, PDF/Excel & Paper view', icon: FileBarChart2, run: () => navigate('/reports') },
      { id: 'nav-splits', label: 'Go to Split Ledger & Tax', hint: 'Friends, UPI settle-up & 80C/80D', icon: Users, run: () => navigate('/splits') },
      { id: 'nav-settings', label: 'Go to Settings', hint: 'Currency, theme & backup', icon: Settings, run: () => navigate('/settings') },
      { id: 'toggle-privacy', label: 'Toggle Hide Balances (Privacy Blur)', hint: 'Security', icon: EyeOff, run: () => toggleHideBalances() },
      {
        id: 'toggle-theme',
        label: `Switch to ${theme === 'dark' || theme === 'amoled' ? 'Light' : 'Dark'} Mode`,
        hint: 'Appearance',
        icon: theme === 'dark' || theme === 'amoled' ? Sun : Moon,
        run: () => setTheme(theme === 'dark' || theme === 'amoled' ? 'light' : 'dark')
      },
      {
        id: 'export-pdf',
        label: 'Download PDF Statement',
        hint: 'Export report',
        icon: Download,
        run: async () => {
          const res = await api.get('/import-export/export/pdf', { responseType: 'blob' });
          const url = URL.createObjectURL(res.data);
          const a = document.createElement('a');
          a.href = url;
          a.download = 'fintrack-statement.pdf';
          a.click();
          URL.revokeObjectURL(url);
          pushToast({ title: 'PDF statement downloaded', variant: 'success' });
        }
      }
    ],
    [navigate, setQuickAddOpen, theme, setTheme, toggleHideBalances, pushToast]
  );

  const filtered = commands.filter((c) => c.label.toLowerCase().includes(query.toLowerCase()));

  return (
    <AnimatePresence>
      {commandOpen && (
        <div
          className="fixed inset-0 z-50 flex items-start justify-center pt-[14vh] px-4"
          role="dialog"
          aria-modal="true"
          aria-label="Command palette"
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setCommandOpen(false)}
            className="fixed inset-0 bg-black/50 backdrop-blur-sm"
          />
          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: -12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: -12 }}
            className="liquid-glass liquid-glass-elevated liquid-noise relative z-10 w-full max-w-lg overflow-hidden rounded-3xl"
          >
            <div className="flex items-center gap-3 border-b border-border/50 px-4 py-3.5">
              <Search className="h-4 w-4 text-primary" />
              <input
                autoFocus
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Type a command or search pages..."
                className="w-full bg-transparent text-sm outline-none placeholder:text-muted-foreground"
                aria-label="Command search"
              />
              <kbd className="rounded-md border bg-muted/70 px-1.5 py-0.5 text-[10px] font-semibold text-muted-foreground">
                ESC
              </kbd>
            </div>
            <div className="max-h-80 overflow-y-auto p-2">
              {filtered.length === 0 ? (
                <p className="p-6 text-center text-sm text-muted-foreground">No matching commands</p>
              ) : (
                filtered.map((item) => {
                  const Icon = item.icon;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => {
                        setCommandOpen(false);
                        setQuery('');
                        item.run();
                      }}
                      className="flex w-full items-center justify-between rounded-xl px-3 py-2.5 text-left text-sm hover:bg-primary/10 transition-colors min-h-[44px]"
                    >
                      <span className="flex items-center gap-3 font-medium">
                        <Icon className="h-4 w-4 text-primary" />
                        {item.label}
                      </span>
                      <span className="text-xs text-muted-foreground">{item.hint}</span>
                    </button>
                  );
                })
              )}
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
