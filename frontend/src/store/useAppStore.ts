import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import type { AccentColor, ThemePreference, UserProfile } from '@/types/api';
import type { BudgetMood, LiteModeSetting } from '@/lib/glass';

interface AuthState {
  accessToken: string | null;
  refreshToken: string | null;
  user: UserProfile | null;
  setSession: (accessToken: string, refreshToken: string, user: UserProfile) => void;
  setUser: (user: UserProfile) => void;
  clearSession: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      accessToken: null,
      refreshToken: null,
      user: null,
      setSession: (accessToken, refreshToken, user) => set({ accessToken, refreshToken, user }),
      setUser: (user) => set({ user }),
      clearSession: () => set({ accessToken: null, refreshToken: null, user: null })
    }),
    { name: 'fintrack-auth-v1' }
  )
);

export interface ToastMessage {
  id: string;
  title: string;
  description?: string;
  variant?: 'default' | 'success' | 'error';
  actionLabel?: string;
  onAction?: () => void;
}

interface UIState {
  theme: ThemePreference;
  accent: AccentColor;
  reduceTransparency: boolean;
  liteMode: LiteModeSetting;
  budgetMood: BudgetMood;
  hideBalances: boolean;
  sidebarCollapsed: boolean;
  commandOpen: boolean;
  quickAddOpen: boolean;
  toasts: ToastMessage[];
  setTheme: (theme: ThemePreference) => void;
  setAccent: (accent: AccentColor) => void;
  setReduceTransparency: (val: boolean) => void;
  setLiteMode: (mode: LiteModeSetting) => void;
  setBudgetMood: (mood: BudgetMood) => void;
  toggleHideBalances: () => void;
  toggleSidebar: () => void;
  setCommandOpen: (open: boolean) => void;
  setQuickAddOpen: (open: boolean) => void;
  pushToast: (toast: Omit<ToastMessage, 'id'>) => void;
  dismissToast: (id: string) => void;
}

export const useUIStore = create<UIState>()(
  persist(
    (set) => ({
      theme: 'system',
      accent: 'indigo',
      reduceTransparency: false,
      liteMode: 'auto',
      budgetMood: 'calm',
      hideBalances: false,
      sidebarCollapsed: false,
      commandOpen: false,
      quickAddOpen: false,
      toasts: [],
      setTheme: (theme) => set({ theme }),
      setAccent: (accent) => set({ accent }),
      setReduceTransparency: (reduceTransparency) => set({ reduceTransparency }),
      setLiteMode: (liteMode) => set({ liteMode }),
      setBudgetMood: (budgetMood) => set({ budgetMood }),
      toggleHideBalances: () => set((s) => ({ hideBalances: !s.hideBalances })),
      toggleSidebar: () => set((s) => ({ sidebarCollapsed: !s.sidebarCollapsed })),
      setCommandOpen: (commandOpen) => set({ commandOpen }),
      setQuickAddOpen: (quickAddOpen) => set({ quickAddOpen }),
      pushToast: (toast) => {
        const id = Math.random().toString(36).slice(2, 10);
        set((s) => ({ toasts: [...s.toasts, { ...toast, id }] }));
        setTimeout(() => {
          set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) }));
        }, 5000);
      },
      dismissToast: (id) => set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) }))
    }),
    {
      name: 'fintrack-ui-v1',
      partialize: (state) => ({
        theme: state.theme,
        accent: state.accent,
        reduceTransparency: state.reduceTransparency,
        liteMode: state.liteMode,
        hideBalances: state.hideBalances,
        sidebarCollapsed: state.sidebarCollapsed
      })
    }
  )
);
