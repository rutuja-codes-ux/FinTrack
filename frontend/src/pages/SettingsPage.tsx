import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Download,
  KeyRound,
  Palette,
  Sparkles,
  Trash2,
  Users,
  Target,
  Lock,
  Fingerprint,
  Laptop,
  RefreshCw,
  CalendarDays,
  HeartPulse,
  Search,
  ChevronDown,
  ChevronUp,
  UserCheck,
  Sliders,
  SlidersHorizontal,
  FileBarChart2
} from 'lucide-react';
import { api, getApiErrorMessage, syncOfflineQueue } from '@/lib/api';
import { listQueuedMutations } from '@/lib/offlineDb';
import { formatDateShort } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import { usePreferencesStore } from '@/store/usePreferencesStore';
import type { UserProfile } from '@/types/api';
import { GlassCard, GlassButton, GlassInput, GlassSelect, GlassModal, GlassSheet } from '@/components/glass';
import { LiquidGlassSettingsPanel } from '@/components/LiquidGlassSettingsPanel';

type AccordionKey = 'appearance' | 'profile' | 'security' | 'data';

export function SettingsPage() {
  const { user, setUser, clearSession } = useAuthStore();
  const { theme, accent, pushToast } = useUIStore();
  const saveToServer = usePreferencesStore((s) => s.saveToServer);
  const queryClient = useQueryClient();

  const [searchQuery, setSearchQuery] = useState('');
  const [mobileGlassSheetOpen, setMobileGlassSheetOpen] = useState(false);
  const [openSections, setOpenSections] = useState<Record<AccordionKey, boolean>>({
    appearance: true,
    profile: true,
    security: false,
    data: false
  });

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [defaultCurrency, setDefaultCurrency] = useState(user?.defaultCurrency || 'USD');
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [deleteDialogOpen, setDeleteDialogOpen] = useState(false);
  const [deletePassword, setDeletePassword] = useState('');
  const [appPin, setAppPin] = useState('');
  const [autoLockMins, setAutoLockMins] = useState('5');

  const { data: sessions, refetch: refetchSessions } = useQuery({
    queryKey: ['security-sessions'],
    queryFn: async () =>
      (
        await api.get<
          { id: string; deviceLabel: string; ipAddress: string; createdAt: string; lastUsedAt: string }[]
        >('/security/sessions')
      ).data
  });

  const { data: offlineQueue, refetch: refetchQueue } = useQuery({
    queryKey: ['offline-queue'],
    queryFn: () => listQueuedMutations()
  });

  const savePin = useMutation({
    mutationFn: () => api.post('/security/pin', { pin: appPin, autoLockMinutes: Number(autoLockMins) || 5 }),
    onSuccess: () => {
      setAppPin('');
      pushToast({ title: 'App lock PIN updated', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Invalid PIN', description: getApiErrorMessage(err), variant: 'error' })
  });

  const revokeSession = useMutation({
    mutationFn: (id: string) => api.delete(`/security/sessions/${id}`),
    onSuccess: () => {
      refetchSessions();
      pushToast({ title: 'Device session revoked', variant: 'success' });
    }
  });

  const enrollBiometrics = async () => {
    if (!window.PublicKeyCredential || !navigator.credentials) {
      pushToast({ title: 'WebAuthn unavailable in this browser', variant: 'error' });
      return;
    }
    try {
      const challenge = crypto.getRandomValues(new Uint8Array(32));
      const userIdBytes = new TextEncoder().encode(user?.id || 'fintrack');
      const cred = (await navigator.credentials.create({
        publicKey: {
          challenge,
          rp: { name: 'FinTrack' },
          user: { id: userIdBytes, name: user?.email || 'user', displayName: user?.fullName || 'FinTrack User' },
          pubKeyCredParams: [{ alg: -7, type: 'public-key' }],
          timeout: 30_000
        }
      })) as PublicKeyCredential | null;

      if (cred) {
        await api.post('/security/webauthn/register', {
          credentialId: cred.id,
          publicKey: btoa(cred.id)
        });
        pushToast({ title: 'Biometric unlock enrolled!', variant: 'success' });
      }
    } catch {
      pushToast({ title: 'Biometric enrollment cancelled', variant: 'error' });
    }
  };

  const saveProfile = useMutation({
    mutationFn: async () => {
      const res = await api.patch<UserProfile>('/users/me', {
        fullName,
        defaultCurrency,
        themePreference: theme,
        accentColor: accent
      });
      await saveToServer();
      return res;
    },
    onSuccess: (res) => {
      setUser(res.data);
      queryClient.invalidateQueries();
      pushToast({ title: 'Profile & visual preferences saved', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Update failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const changePassword = useMutation({
    mutationFn: () => api.post('/auth/change-password', { currentPassword, newPassword }),
    onSuccess: () => {
      setCurrentPassword('');
      setNewPassword('');
      pushToast({ title: 'Password updated', variant: 'success' });
    },
    onError: (err) => pushToast({ title: 'Failed', description: getApiErrorMessage(err), variant: 'error' })
  });

  const deleteAccount = useMutation({
    mutationFn: () => api.delete('/users/me', { data: { password: deletePassword } }),
    onSuccess: () => {
      clearSession();
      queryClient.clear();
    },
    onError: (err) => pushToast({ title: 'Could not delete account', description: getApiErrorMessage(err), variant: 'error' })
  });

  const downloadBackup = async () => {
    const res = await api.get('/import-export/backup', { responseType: 'blob' });
    const url = URL.createObjectURL(res.data);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'fintrack-backup.json';
    a.click();
    URL.revokeObjectURL(url);
    pushToast({ title: 'Full JSON backup downloaded', variant: 'success' });
  };

  const q = searchQuery.trim().toLowerCase();
  const isExpanded = (key: AccordionKey, keywords: string[]) => {
    if (q) {
      return keywords.some((k) => k.toLowerCase().includes(q));
    }
    return openSections[key];
  };

  const toggleSection = (key: AccordionKey) =>
    setOpenSections((prev) => ({ ...prev, [key]: !prev[key] }));

  return (
    <div className="space-y-5 max-w-4xl pb-6">
      {/* Sticky Header + Settings Search */}
      <div className="sticky top-0 z-30 -mx-2 px-2 py-2.5 backdrop-blur-xl rounded-2xl border border-border/40 bg-background/70">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h1 className="text-xl sm:text-2xl font-extrabold tracking-tight">Settings &amp; Preferences</h1>
            <p className="text-xs text-muted-foreground">Appearance, Currency, Security &amp; Data</p>
          </div>
          <div className="flex items-center gap-2">
            <div className="relative flex-1 sm:w-56">
              <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-muted-foreground" />
              <GlassInput
                aria-label="Filter settings"
                placeholder="Search settings..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="pl-8 min-h-[40px]"
              />
            </div>
            <GlassButton size="sm" onClick={() => saveProfile.mutate()} disabled={saveProfile.isPending}>
              Save All
            </GlassButton>
          </div>
        </div>
      </div>

      {/* Quick Mobile Shortcuts for All Advanced Routes (touch targets >= 44px) */}
      <div className="grid grid-cols-2 gap-2.5 md:hidden">
        <Link to="/goals" className="liquid-glass flex min-h-[48px] items-center gap-2 rounded-2xl p-3.5 text-xs font-bold">
          <Target className="h-4 w-4 text-primary shrink-0" /> Goals &amp; Planner
        </Link>
        <Link to="/bills" className="liquid-glass flex min-h-[48px] items-center gap-2 rounded-2xl p-3.5 text-xs font-bold">
          <CalendarDays className="h-4 w-4 text-primary shrink-0" /> Bills, Cards &amp; EMI
        </Link>
        <Link to="/wealth" className="liquid-glass flex min-h-[48px] items-center gap-2 rounded-2xl p-3.5 text-xs font-bold">
          <HeartPulse className="h-4 w-4 text-primary shrink-0" /> Net Worth &amp; Health
        </Link>
        <Link to="/splits" className="liquid-glass flex min-h-[48px] items-center gap-2 rounded-2xl p-3.5 text-xs font-bold">
          <Users className="h-4 w-4 text-primary shrink-0" /> Splits, CSV &amp; Tax
        </Link>
        <Link to="/scenarios" className="liquid-glass col-span-2 flex min-h-[48px] items-center justify-center gap-2 rounded-2xl p-3 text-xs font-bold">
          <SlidersHorizontal className="h-4 w-4 text-primary shrink-0" /> Scenario Planner (What-If Projections)
        </Link>
        <Link to="/reports" className="liquid-glass col-span-2 flex min-h-[48px] items-center justify-center gap-2 rounded-2xl p-3 text-xs font-bold">
          <FileBarChart2 className="h-4 w-4 text-primary shrink-0" /> Professional Reports Center
        </Link>
        <button
          type="button"
          onClick={() => setMobileGlassSheetOpen(true)}
          className="liquid-glass col-span-2 flex min-h-[48px] items-center justify-center gap-2 rounded-2xl p-3 text-xs font-bold text-primary"
        >
          <Sliders className="h-4 w-4" /> Customize Visual Appearance
        </button>
      </div>

      {/* Accordion 1: Appearance > Visual Style */}
      <GlassCard className="p-5 sm:p-6">
        <button
          type="button"
          onClick={() => toggleSection('appearance')}
          aria-expanded={isExpanded('appearance', ['appearance', 'liquid glass', 'blur', 'opacity', 'preset', 'theme', 'accent', 'refraction', 'motion', 'contrast', 'larger text', 'wallpaper'])}
          className="flex w-full items-center justify-between text-left"
        >
          <span className="text-base font-bold flex items-center gap-2">
            <Palette className="h-4 w-4 text-primary" /> Appearance &amp; Theme
          </span>
          {isExpanded('appearance', ['appearance', 'liquid glass', 'blur', 'opacity', 'preset', 'theme', 'accent', 'refraction', 'motion', 'contrast', 'larger text', 'wallpaper']) ? (
            <ChevronUp className="h-4 w-4 text-muted-foreground" />
          ) : (
            <ChevronDown className="h-4 w-4 text-muted-foreground" />
          )}
        </button>

        {isExpanded('appearance', ['appearance', 'liquid glass', 'blur', 'opacity', 'preset', 'theme', 'accent', 'refraction', 'motion', 'contrast', 'larger text', 'wallpaper']) && (
          <div className="mt-4">
            <LiquidGlassSettingsPanel searchQuery={searchQuery} />
          </div>
        )}
      </GlassCard>

      {/* Accordion 2: Profile, Currency & Password */}
      <GlassCard className="p-5 sm:p-6">
        <button
          type="button"
          onClick={() => toggleSection('profile')}
          aria-expanded={isExpanded('profile', ['profile', 'name', 'currency', 'password'])}
          className="flex w-full items-center justify-between text-left"
        >
          <span className="text-base font-bold flex items-center gap-2">
            <UserCheck className="h-4 w-4 text-primary" /> Profile, Currency &amp; Password
          </span>
          {isExpanded('profile', ['profile', 'name', 'currency', 'password']) ? (
            <ChevronUp className="h-4 w-4 text-muted-foreground" />
          ) : (
            <ChevronDown className="h-4 w-4 text-muted-foreground" />
          )}
        </button>

        {isExpanded('profile', ['profile', 'name', 'currency', 'password']) && (
          <div className="mt-4 space-y-5">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="text-xs font-semibold text-muted-foreground">Full Name</label>
                <GlassInput value={fullName} onChange={(e) => setFullName(e.target.value)} className="mt-1" />
              </div>
              <div>
                <label className="text-xs font-semibold text-muted-foreground">Default Currency</label>
                <GlassSelect value={defaultCurrency} onChange={(e) => setDefaultCurrency(e.target.value)} className="mt-1">
                  <option value="USD">USD ($)</option>
                  <option value="INR">INR (₹)</option>
                  <option value="EUR">EUR (€)</option>
                  <option value="GBP">GBP (£)</option>
                  <option value="JPY">JPY (¥)</option>
                  <option value="CAD">CAD (C$)</option>
                  <option value="AUD">AUD (A$)</option>
                  <option value="SGD">SGD (S$)</option>
                </GlassSelect>
              </div>
            </div>
            <GlassButton onClick={() => saveProfile.mutate()} disabled={saveProfile.isPending}>
              Save Profile &amp; Preferences
            </GlassButton>

            <div className="border-t border-border/50 pt-4 space-y-3">
              <h3 className="text-sm font-bold flex items-center gap-2">
                <KeyRound className="h-4 w-4 text-primary" /> Change Password
              </h3>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <GlassInput
                  type="password"
                  placeholder="Current password"
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                />
                <GlassInput
                  type="password"
                  placeholder="New password (min 8 chars)"
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                />
              </div>
              <GlassButton
                variant="secondary"
                disabled={!currentPassword || newPassword.length < 8 || changePassword.isPending}
                onClick={() => changePassword.mutate()}
              >
                Update Password
              </GlassButton>
            </div>
          </div>
        )}
      </GlassCard>

      {/* Accordion 3: App Lock, Biometrics & Active Devices */}
      <GlassCard className="p-5 sm:p-6">
        <button
          type="button"
          onClick={() => toggleSection('security')}
          aria-expanded={isExpanded('security', ['pin', 'lock', 'biometric', 'webauthn', 'session', 'device', 'offline', 'sync'])}
          className="flex w-full items-center justify-between text-left"
        >
          <span className="text-base font-bold flex items-center gap-2">
            <Lock className="h-4 w-4 text-primary" /> Privacy, App Lock &amp; Active Devices
          </span>
          {isExpanded('security', ['pin', 'lock', 'biometric', 'webauthn', 'session', 'device', 'offline', 'sync']) ? (
            <ChevronUp className="h-4 w-4 text-muted-foreground" />
          ) : (
            <ChevronDown className="h-4 w-4 text-muted-foreground" />
          )}
        </button>

        {isExpanded('security', ['pin', 'lock', 'biometric', 'webauthn', 'session', 'device', 'offline', 'sync']) && (
          <div className="mt-4 space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <GlassInput
                type="password"
                inputMode="numeric"
                maxLength={8}
                placeholder="Set 4-8 digit PIN"
                value={appPin}
                onChange={(e) => setAppPin(e.target.value)}
              />
              <GlassSelect value={autoLockMins} onChange={(e) => setAutoLockMins(e.target.value)}>
                <option value="1">Auto-lock after 1 min</option>
                <option value="5">Auto-lock after 5 mins</option>
                <option value="15">Auto-lock after 15 mins</option>
                <option value="30">Auto-lock after 30 mins</option>
              </GlassSelect>
              <div className="flex gap-2">
                <GlassButton size="sm" disabled={appPin.length < 4 || savePin.isPending} onClick={() => savePin.mutate()}>
                  Save PIN
                </GlassButton>
                <GlassButton size="sm" variant="glass" onClick={enrollBiometrics}>
                  <Fingerprint className="h-4 w-4" /> Biometrics
                </GlassButton>
              </div>
            </div>

            <div className="flex flex-wrap gap-2">
              <GlassButton size="sm" variant="outline" onClick={() => window.dispatchEvent(new Event('fintrack:lock'))}>
                <Lock className="h-3.5 w-3.5" /> Lock App Now
              </GlassButton>
              <GlassButton
                size="sm"
                variant="outline"
                onClick={async () => {
                  const res = await syncOfflineQueue();
                  refetchQueue();
                  pushToast({ title: `Offline sync: ${res.synced} synced, ${res.conflicts} conflicts`, variant: 'success' });
                }}
              >
                <RefreshCw className="h-3.5 w-3.5" /> Sync Offline Queue ({offlineQueue?.length ?? 0})
              </GlassButton>
            </div>

            {sessions && sessions.length > 0 && (
              <div className="border-t border-border/50 pt-3 space-y-2">
                <p className="text-xs font-bold uppercase text-muted-foreground flex items-center gap-1.5">
                  <Laptop className="h-3.5 w-3.5" /> Active Sessions ({sessions.length})
                </p>
                {sessions.map((s) => (
                  <div key={s.id} className="flex items-center justify-between gap-2 rounded-xl bg-card/50 px-3 py-2 text-xs">
                    <div className="min-w-0">
                      <p className="truncate font-semibold">{s.deviceLabel}</p>
                      <p className="text-muted-foreground">
                        IP: {s.ipAddress} · Started {formatDateShort(s.createdAt.slice(0, 10))}
                      </p>
                    </div>
                    <GlassButton size="sm" variant="outline" onClick={() => revokeSession.mutate(s.id)}>
                      Revoke
                    </GlassButton>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </GlassCard>

      {/* Accordion 4: Data Backup & Account */}
      <GlassCard className="p-5 sm:p-6">
        <button
          type="button"
          onClick={() => toggleSection('data')}
          aria-expanded={isExpanded('data', ['backup', 'export', 'delete', 'account'])}
          className="flex w-full items-center justify-between text-left"
        >
          <span className="text-base font-bold flex items-center gap-2">
            <Download className="h-4 w-4 text-primary" /> Data Backup &amp; Account
          </span>
          {isExpanded('data', ['backup', 'export', 'delete', 'account']) ? (
            <ChevronUp className="h-4 w-4 text-muted-foreground" />
          ) : (
            <ChevronDown className="h-4 w-4 text-muted-foreground" />
          )}
        </button>

        {isExpanded('data', ['backup', 'export', 'delete', 'account']) && (
          <div className="mt-4 flex flex-wrap gap-3">
            <GlassButton variant="outline" onClick={downloadBackup}>
              <Download className="h-4 w-4" /> Export Full JSON Backup
            </GlassButton>
            <GlassButton variant="danger" onClick={() => setDeleteDialogOpen(true)}>
              <Trash2 className="h-4 w-4" /> Delete Account
            </GlassButton>
          </div>
        )}
      </GlassCard>

      {/* Mobile Full-Screen Sheet for Appearance Controls */}
      <GlassSheet
        open={mobileGlassSheetOpen}
        onClose={() => setMobileGlassSheetOpen(false)}
        title="Appearance &amp; Theme"
        subtitle="Customize backdrop, contrast, motion &amp; presets"
      >
        <LiquidGlassSettingsPanel searchQuery={searchQuery} />
      </GlassSheet>

      <GlassModal
        open={deleteDialogOpen}
        onClose={() => setDeleteDialogOpen(false)}
        title="Delete Account Permanently?"
        subtitle="This erases all transactions, budgets, goals, and split groups."
      >
        <div className="space-y-4">
          <GlassInput
            type="password"
            placeholder="Enter your password to confirm"
            value={deletePassword}
            onChange={(e) => setDeletePassword(e.target.value)}
          />
          <div className="flex justify-end gap-3">
            <GlassButton variant="outline" onClick={() => setDeleteDialogOpen(false)}>
              Cancel
            </GlassButton>
            <GlassButton
              variant="danger"
              disabled={!deletePassword || deleteAccount.isPending}
              onClick={() => deleteAccount.mutate()}
            >
              Delete Forever
            </GlassButton>
          </div>
        </div>
      </GlassModal>
    </div>
  );
}
