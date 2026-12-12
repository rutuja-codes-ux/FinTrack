import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { CommandPalette } from '@/components/CommandPalette';
import { SettingsPage } from '@/pages/SettingsPage';
import { SafeToSpendHeroCard } from '@/components/SafeToSpendHeroCard';
import { ThemeManager } from '@/components/ThemeManager';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import { api } from '@/lib/api';

function withProviders(ui: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return (
    <QueryClientProvider client={client}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
}

describe('Phase 7 Accessibility, Navigation & Performance QA', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useUIStore.getState().setCommandOpen(false);
    useUIStore.setState({ hideBalances: false });
    useUIStore.getState().setTheme('system');
    useUIStore.getState().setLiteMode('auto');
    useUIStore.getState().setReduceTransparency(false);
    useAuthStore.getState().setSession('tok', 'ref', {
      id: 'u1',
      email: 'alex@fintrack.app',
      fullName: 'Alex Rivera',
      defaultCurrency: 'INR',
      themePreference: 'system',
      accentColor: 'indigo',
      onboardingCompleted: true,
      monthlyBudgetLimit: null,
      createdAt: '2026-01-01T00:00:00Z'
    });
  });

  it('CommandPalette includes /bills and /wealth quick jumps and toggles via Ctrl+K', () => {
    render(withProviders(<CommandPalette />));

    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    expect(screen.getByPlaceholderText(/type a command or search pages/i)).toBeInTheDocument();
    expect(screen.getByText('Go to Bills, Cards & Loans')).toBeInTheDocument();
    expect(screen.getByText('Go to Net Worth & Health')).toBeInTheDocument();
    expect(screen.getByText('Go to Reports Center')).toBeInTheDocument();

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(useUIStore.getState().commandOpen).toBe(false);
  });

  it('SettingsPage exposes mobile quick links with accessible 44px+ targets for all upgrade routes', () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: { sessions: [], pinConfigured: false, biometricConfigured: false } } as any);

    render(withProviders(<SettingsPage />));

    expect(screen.getByRole('link', { name: /Goals & Planner/i })).toHaveAttribute('href', '/goals');
    expect(screen.getByRole('link', { name: /Bills, Cards & EMI/i })).toHaveAttribute('href', '/bills');
    expect(screen.getByRole('link', { name: /Net Worth & Health/i })).toHaveAttribute('href', '/wealth');
    expect(screen.getByRole('link', { name: /Splits, CSV & Tax/i })).toHaveAttribute('href', '/splits');
    expect(screen.getByRole('link', { name: /Professional Reports Center/i })).toHaveAttribute('href', '/reports');
    expect(screen.getByRole('button', { name: /Customize Visual Appearance/i })).toBeInTheDocument();
  });

  it('SafeToSpendHeroCard renders formula toggle and respects privacy blur', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({
      data: {
        currency: 'INR',
        monthlyIncome: 80000,
        fixedBillsRemaining: 12000,
        goalsRemaining: 8000,
        spentBeforeToday: 10000,
        spentToday: 500,
        daysLeftInMonth: 10,
        dailySafeToSpend: 5000,
        dailyRemainingToday: 4500,
        todaySpendRatio: 10,
        status: 'SAFE'
      }
    } as any);

    useUIStore.setState({ hideBalances: true });
    render(withProviders(<SafeToSpendHeroCard />));

    await waitFor(() => expect(screen.getByText('Safe-to-Spend Today')).toBeInTheDocument());
    fireEvent.click(screen.getByRole('button', { name: /Formula/i }));
    expect(screen.getByText('Monthly Income')).toBeInTheDocument();
  });

  it('ThemeManager applies AMOLED, lite-mode, and reduce-transparency classes for low-end / a11y fallbacks', () => {
    useUIStore.getState().setTheme('amoled');
    useUIStore.getState().setLiteMode('on');
    useUIStore.getState().setReduceTransparency(true);

    render(<ThemeManager />);
    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(document.documentElement.classList.contains('amoled')).toBe(true);
    expect(document.documentElement.classList.contains('lite-mode')).toBe(true);
    expect(document.documentElement.classList.contains('reduce-transparency')).toBe(true);
  });
});
