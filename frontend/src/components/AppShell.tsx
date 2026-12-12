import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import {
  LayoutDashboard,
  ArrowLeftRight,
  PieChart,
  BarChart3,
  Target,
  Users,
  Settings,
  Bell,
  Search,
  Plus,
  PanelLeftClose,
  PanelLeftOpen,
  Sun,
  Moon,
  LogOut,
  CheckCheck,
  WifiOff,
  Sparkles,
  Eye,
  EyeOff,
  CalendarDays,
  HeartPulse,
  FileBarChart2,
  SlidersHorizontal,
  X
} from 'lucide-react';
import { api, getApiErrorMessage, syncOfflineQueue } from '@/lib/api';
import { cn } from '@/lib/utils';
import { supportsSvgBackdropFilter, triggerHaptic } from '@/lib/glass';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AppNotification, AuthResponse } from '@/types/api';
import {
  GlassButton,
  GlassInput,
  GlassModal,
  GlassNav,
  GlassTabBar,
  GlassToastRegion,
  type GlassTabItem
} from './glass';
import { CommandPalette } from './CommandPalette';
import { QuickAddSheet } from './QuickAddSheet';

const NAV_ITEMS = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/transactions', label: 'Transactions', icon: ArrowLeftRight },
  { to: '/budgets', label: 'Budgets & Wallets', icon: PieChart },
  { to: '/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/goals', label: 'Goals & Recurring', icon: Target },
  { to: '/bills', label: 'Bills, Cards & Loans', icon: CalendarDays },
  { to: '/wealth', label: 'Net Worth & Health', icon: HeartPulse },
  { to: '/scenarios', label: 'Scenario Planner', icon: SlidersHorizontal },
  { to: '/reports', label: 'Reports Center', icon: FileBarChart2 },
  { to: '/splits', label: 'Splits & CSV', icon: Users },
  { to: '/settings', label: 'Settings', icon: Settings }
];

const MOBILE_TABS: GlassTabItem[] = [
  { to: '/', label: 'Home', icon: LayoutDashboard },
  { to: '/transactions', label: 'Activity', icon: ArrowLeftRight },
  { to: '/budgets', label: 'Budgets', icon: PieChart },
  { to: '/analytics', label: 'Insights', icon: BarChart3 },
  { to: '/settings', label: 'More', icon: Settings }
];

export function AppShell() {
  const { user, refreshToken, setSession, clearSession } = useAuthStore();
  const {
    sidebarCollapsed,
    toggleSidebar,
    setCommandOpen,
    setQuickAddOpen,
    quickAddOpen,
    theme,
    setTheme,
    hideBalances,
    toggleHideBalances,
    pushToast
  } = useUIStore();
  const [notifOpen, setNotifOpen] = useState(false);
  const [offline, setOffline] = useState(!navigator.onLine);
  const [upgradeOpen, setUpgradeOpen] = useState(false);
  const [upName, setUpName] = useState('');
  const [upEmail, setUpEmail] = useState('');
  const [upPassword, setUpPassword] = useState('');
  const [upError, setUpError] = useState<string | null>(null);
  const [upgrading, setUpgrading] = useState(false);
  const location = useLocation();
  const queryClient = useQueryClient();

  useEffect(() => {
    const onOffline = () => setOffline(true);
    const onOnline = async () => {
      setOffline(false);
      const res = await syncOfflineQueue();
      if (res.synced > 0) {
        queryClient.invalidateQueries();
        pushToast({
          title: `Synced ${res.synced} offline transaction(s)`,
          description: res.conflicts > 0 ? `${res.conflicts} conflict(s) flagged.` : undefined,
          variant: 'success'
        });
      }
    };
    window.addEventListener('offline', onOffline);
    window.addEventListener('online', onOnline);
    return () => {
      window.removeEventListener('offline', onOffline);
      window.removeEventListener('online', onOnline);
    };
  }, [queryClient, pushToast]);

  useEffect(() => {
    if (!notifOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setNotifOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [notifOpen]);

  const { data: notifCenter } = useQuery({
    queryKey: ['notifications'],
    queryFn: async () =>
      (await api.get<{ notifications: AppNotification[]; unreadCount: number }>('/notifications')).data,
    refetchInterval: 45_000
  });

  const markAllReadMutation = useMutation({
    mutationFn: () => api.post('/notifications/read-all'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['notifications'] })
  });

  const markOneReadMutation = useMutation({
    mutationFn: (id: string) => api.patch(`/notifications/${id}/read`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['notifications'] })
  });

  const handleLogout = async () => {
    try {
      await api.post('/auth/logout', { refreshToken });
    } catch {
      // ignore errors during signout
    } finally {
      clearSession();
      queryClient.clear();
    }
  };

  const unreadCount = notifCenter?.unreadCount ?? 0;
  const pageTitle = NAV_ITEMS.find((n) => (n.to === '/' ? location.pathname === '/' : location.pathname.startsWith(n.to)))?.label || 'FinTrack';

  useEffect(() => {
    if (!notifOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setNotifOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [notifOpen]);

  return (
    <div className="min-h-screen flex text-foreground">
      {/* Floating LiquidGlass Desktop Sidebar */}
      <aside
        aria-label="Primary sidebar navigation"
        className={cn(
          'hidden md:flex flex-col m-3 mr-0 rounded-3xl liquid-glass liquid-noise transition-all duration-200 sticky top-3 h-[calc(100vh-1.5rem)] z-30 shrink-0',
          sidebarCollapsed ? 'w-[78px]' : 'w-64'
        )}
      >
        <div className="flex h-16 items-center justify-between px-4 border-b border-border/50">
          <div className="flex items-center gap-2.5 overflow-hidden">
            <img src="/favicon.svg" alt="FinTrack" className="h-9 w-9 shrink-0 rounded-xl shadow-sm" />
            {!sidebarCollapsed && (
              <div className="leading-tight">
                <span className="text-base font-extrabold tracking-tight">FinTrack</span>
                <span className="block text-[10px] font-bold uppercase tracking-widest text-primary">
                  Personal Finance
                </span>
              </div>
            )}
          </div>
          <button
            type="button"
            onClick={toggleSidebar}
            aria-label={sidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            className="flex h-9 w-9 items-center justify-center rounded-xl text-muted-foreground hover:bg-muted/60 hover:text-foreground"
          >
            {sidebarCollapsed ? <PanelLeftOpen className="h-4 w-4" /> : <PanelLeftClose className="h-4 w-4" />}
          </button>
        </div>

        <nav className="flex-1 space-y-1 p-3 overflow-y-auto">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = item.to === '/' ? location.pathname === '/' : location.pathname.startsWith(item.to);
            useEffect(() => {
    if (!notifOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setNotifOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [notifOpen]);

  return (
              <NavLink
                key={item.to}
                to={item.to}
                title={sidebarCollapsed ? item.label : undefined}
                onClick={() => triggerHaptic(5)}
                className={cn(
                  'relative flex items-center gap-3 rounded-2xl px-3 py-2.5 text-sm font-semibold transition-colors min-h-[42px]',
                  active ? 'text-primary-foreground' : 'text-muted-foreground hover:bg-muted/50 hover:text-foreground'
                )}
              >
                {active && (
                  <motion.span
                    layoutId="desktop-sidebar-pill"
                    transition={{ type: 'spring', stiffness: 450, damping: 34 }}
                    className="absolute inset-0 -z-10 rounded-2xl bg-primary shadow-glow"
                  />
                )}
                <Icon className="h-4 w-4 shrink-0" />
                {!sidebarCollapsed && <span className="truncate">{item.label}</span>}
              </NavLink>
            );
          })}
        </nav>

        <div className="border-t border-border/50 p-3 space-y-2">
          <div className={cn('flex items-center gap-3 rounded-2xl bg-card/50 border border-border/50 p-2.5', sidebarCollapsed && 'justify-center')}>
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary/15 text-xs font-extrabold text-primary">
              {user?.fullName?.slice(0, 2).toUpperCase() || 'FT'}
            </div>
            {!sidebarCollapsed && (
              <div className="min-w-0 flex-1">
                <p className="truncate text-xs font-bold">{user?.fullName}</p>
                <p className="truncate text-[11px] text-muted-foreground">{user?.defaultCurrency} · {user?.email}</p>
              </div>
            )}
          </div>
          <button
            type="button"
            onClick={handleLogout}
            aria-label="Sign out"
            className={cn(
              'flex w-full items-center gap-3 rounded-xl px-3 py-2 text-xs font-semibold text-muted-foreground hover:bg-rose-500/15 hover:text-rose-500 transition-colors min-h-[38px]',
              sidebarCollapsed && 'justify-center'
            )}
          >
            <LogOut className="h-4 w-4 shrink-0" />
            {!sidebarCollapsed && <span>Sign out</span>}
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {offline && (
          <div className="flex items-center justify-center gap-2 bg-amber-500/20 backdrop-blur-md px-4 py-1.5 text-xs font-bold text-amber-800 dark:text-amber-200">
            <WifiOff className="h-3.5 w-3.5" />
            Offline mode — changes will queue and sync automatically
          </div>
        )}

        <GlassNav
          collapsedTitle={pageTitle}
          left={
            <>
              <img src="/favicon.svg" alt="FinTrack" className="h-8 w-8 rounded-xl md:hidden" />
              <button
                type="button"
                onClick={() => setCommandOpen(true)}
                aria-label="Open command palette search"
                className="flex items-center gap-2 rounded-xl border border-border/60 bg-card/50 px-3 py-1.5 text-xs text-muted-foreground hover:border-primary/50 hover:text-foreground transition-colors sm:w-64 min-h-[38px]"
              >
                <Search className="h-3.5 w-3.5 shrink-0" />
                <span className="flex-1 text-left truncate">Search or jump...</span>
                <kbd className="hidden sm:inline rounded bg-muted/80 px-1.5 py-0.5 text-[10px] font-bold">⌘K</kbd>
              </button>

              {user?.isGuest && (
                <div className="liquid-glass-subtle inline-flex items-center gap-2 rounded-full border border-primary/35 px-2.5 py-1 text-xs">
                  <span className="hidden sm:inline font-semibold text-muted-foreground">Guest session</span>
                  <button
                    type="button"
                    onClick={() => setUpgradeOpen(true)}
                    className="rounded-full bg-primary px-2.5 py-0.5 text-[11px] font-bold text-primary-foreground hover:brightness-110 whitespace-nowrap"
                  >
                    Create account
                  </button>
                </div>
              )}
            </>
          }
          right={
            <>
              <button
                type="button"
                onClick={() => {
                  triggerHaptic(6);
                  toggleHideBalances();
                }}
                aria-label={hideBalances ? 'Show balances' : 'Hide balances'}
                title={hideBalances ? 'Show balances' : 'Hide balances'}
                className="flex h-10 w-10 items-center justify-center rounded-xl border border-border/60 bg-card/50 text-muted-foreground hover:text-foreground transition-colors"
              >
                {hideBalances ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>

              <button
                type="button"
                onClick={() => {
                  triggerHaptic(6);
                  setTheme(theme === 'dark' || theme === 'amoled' ? 'light' : 'dark');
                }}
                aria-label="Toggle color theme"
                className="flex h-10 w-10 items-center justify-center rounded-xl border border-border/60 bg-card/50 text-muted-foreground hover:text-foreground transition-colors"
              >
                {theme === 'dark' || theme === 'amoled' ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
              </button>

              <div className="relative">
                <button
                  type="button"
                  onClick={() => setNotifOpen((o) => !o)}
                  aria-label="Notifications"
                  aria-expanded={notifOpen}
                  className="relative flex h-10 w-10 items-center justify-center rounded-xl border border-border/60 bg-card/50 text-muted-foreground hover:text-foreground transition-colors"
                >
                  <Bell className="h-4 w-4" />
                  {unreadCount > 0 && (
                    <span className="absolute -right-1 -top-1 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-bold text-white">
                      {unreadCount > 9 ? '9+' : unreadCount}
                    </span>
                  )}
                </button>
              </div>

              <GlassButton onClick={() => setQuickAddOpen(true)} className="hidden sm:inline-flex">
                <Plus className="h-4 w-4" />
                Quick Add
              </GlassButton>
            </>
          }
        />

        {notifOpen && (
          <>
            <div
              className="fixed inset-0 z-40 bg-black/15 backdrop-blur-[1px]"
              onClick={() => setNotifOpen(false)}
              aria-hidden="true"
            />
            <div
              role="dialog"
              aria-label="Notifications panel"
              className="fixed top-[4.5rem] right-3 left-3 sm:left-auto sm:right-6 z-50 sm:w-96 rounded-2xl border border-border/80 bg-card/95 backdrop-blur-xl p-4 shadow-2xl"
            >
              <div className="flex items-center justify-between gap-2 pb-2.5 border-b border-border/50">
                <span className="text-sm font-bold">Notifications</span>
                <div className="flex items-center gap-2">
                  {unreadCount > 0 && (
                    <button
                      type="button"
                      onClick={() => markAllReadMutation.mutate()}
                      className="inline-flex items-center gap-1 text-xs font-semibold text-primary hover:underline"
                    >
                      <CheckCheck className="h-3.5 w-3.5" />
                      Mark all read
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => setNotifOpen(false)}
                    aria-label="Close notifications"
                    className="flex h-7 w-7 items-center justify-center rounded-lg border border-border/60 text-muted-foreground hover:bg-muted/70 hover:text-foreground transition-colors"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
              <div className="max-h-72 overflow-y-auto divide-y divide-border/40 mt-1.5 pr-1">
                {!notifCenter?.notifications?.length ? (
                  <p className="py-6 text-center text-xs text-muted-foreground">You are all caught up.</p>
                ) : (
                  notifCenter.notifications.slice(0, 12).map((n) => (
                    <button
                      key={n.id}
                      type="button"
                      onClick={() => !n.read && markOneReadMutation.mutate(n.id)}
                      className={cn(
                        'w-full text-left py-2.5 px-2.5 rounded-xl transition-colors hover:bg-muted/50',
                        !n.read && 'bg-primary/10'
                      )}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-bold">{n.title}</span>
                        {!n.read && <span className="h-2 w-2 rounded-full bg-primary shrink-0" />}
                      </div>
                      <p className="text-xs text-muted-foreground mt-0.5">{n.message}</p>
                    </button>
                  ))
                )}
              </div>
            </div>
          </>
        )}

        {/* Page Content */}
        <main className="flex-1 px-4 py-4 sm:px-6 sm:py-5 pb-32 md:pb-8 max-w-[1440px] w-full mx-auto">
          <Outlet />
        </main>
      </div>

      {/* Morphing LiquidGlass Mobile Quick-Add FAB */}
      {!quickAddOpen && (
        <motion.button
          layoutId="quick-add-fab"
          type="button"
          whileTap={{ scale: 0.9 }}
          onClick={() => {
            triggerHaptic(12);
            setQuickAddOpen(true);
          }}
          aria-label="Quick add transaction"
          className={cn(
            'md:hidden fixed bottom-24 right-4 z-30 flex h-14 w-14 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-glow',
            supportsSvgBackdropFilter() && 'ring-2 ring-white/40'
          )}
        >
          <Plus className="h-6 w-6" />
        </motion.button>
      )}

      <GlassTabBar items={MOBILE_TABS} />
      <CommandPalette />
      <QuickAddSheet />
      <GlassToastRegion />

      {/* Guest-to-Account In-Place Upgrade Modal */}
      <GlassModal
        open={upgradeOpen}
        onClose={() => setUpgradeOpen(false)}
        title="Save Your Guest Account"
        subtitle="You're using a guest session. Create an account to save your data."
      >
        <div className="space-y-4">
          {upError && (
            <div role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 px-3 py-2 text-xs text-rose-600 dark:text-rose-400">
              {upError}
            </div>
          )}
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Full Name</label>
            <GlassInput
              placeholder="e.g. Samira Patel"
              value={upName}
              onChange={(e) => setUpName(e.target.value)}
              className="mt-1"
            />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Email Address</label>
            <GlassInput
              type="email"
              placeholder="you@example.com"
              value={upEmail}
              onChange={(e) => setUpEmail(e.target.value)}
              className="mt-1"
            />
          </div>
          <div>
            <label className="text-xs font-semibold text-muted-foreground">Password (min 8 chars)</label>
            <GlassInput
              type="password"
              placeholder="Minimum 8 characters"
              value={upPassword}
              onChange={(e) => setUpPassword(e.target.value)}
              className="mt-1"
            />
          </div>
          <div className="flex justify-end gap-2 pt-1">
            <GlassButton variant="outline" onClick={() => setUpgradeOpen(false)}>
              Cancel
            </GlassButton>
            <GlassButton
              disabled={!upEmail.trim() || upPassword.length < 8 || upgrading}
              onClick={async () => {
                setUpgrading(true);
                setUpError(null);
                try {
                  const res = await api.post<AuthResponse>('/auth/guest/upgrade', {
                    fullName: upName.trim() || undefined,
                    email: upEmail.trim(),
                    password: upPassword
                  });
                  setSession(res.data.accessToken, res.data.refreshToken, res.data.user);
                  queryClient.invalidateQueries();
                  setUpgradeOpen(false);
                  pushToast({
                    title: 'Account saved!',
                    description: 'All your budgets, goals, and transactions have been preserved.',
                    variant: 'success'
                  });
                } catch (err) {
                  setUpError(getApiErrorMessage(err));
                } finally {
                  setUpgrading(false);
                }
              }}
            >
              {upgrading ? 'Saving...' : 'Save My Account'}
            </GlassButton>
          </div>
        </div>
      </GlassModal>
    </div>
  );
}
