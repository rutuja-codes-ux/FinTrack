import { render, screen, fireEvent } from '@testing-library/react';
import { describe, it, expect, beforeEach } from 'vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { AuthPage } from '@/pages/AuthPage';
import { QuickAddSheet } from '@/components/QuickAddSheet';
import { CommandPalette } from '@/components/CommandPalette';
import { ThemeManager } from '@/components/ThemeManager';
import { AppShell } from '@/components/AppShell';
import { formatCurrency } from '@/lib/utils';
import { useAuthStore, useUIStore } from '@/store/useAppStore';

describe('FinTrack Frontend Key Components & Accessibility', () => {
  beforeEach(() => {
    useAuthStore.getState().clearSession();
    useUIStore.getState().setQuickAddOpen(false);
    useUIStore.getState().setCommandOpen(false);
    useUIStore.getState().setTheme('light');
    useUIStore.getState().setAccent('indigo');
  });

  it('formats multi-currency values cleanly', () => {
    expect(formatCurrency(1234.5, 'USD')).toContain('1,234.50');
    expect(formatCurrency(500, 'EUR')).toContain('500.00');
  });

  it('renders AuthPage login and switches to register mode', () => {
    render(
      <MemoryRouter>
        <AuthPage />
      </MemoryRouter>
    );

    expect(screen.getByText(/Welcome back/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Create free account/i }));
    expect(screen.getByText(/Create your FinTrack account/i)).toBeInTheDocument();
  });

  it('renders QuickAddSheet keypad, type tabs and date shortcuts with accessible dialog role', () => {
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    useUIStore.getState().setQuickAddOpen(true);

    render(
      <QueryClientProvider client={qc}>
        <QuickAddSheet />
      </QueryClientProvider>
    );

    expect(screen.getByRole('dialog', { name: /Quick Add/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Today' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Yesterday' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '+50' }));
    expect(screen.getByLabelText('Transaction amount')).toHaveValue(50);
  });

  it('opens CommandPalette on Ctrl+K and filters commands', () => {
    render(
      <MemoryRouter>
        <CommandPalette />
      </MemoryRouter>
    );

    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    expect(screen.getByRole('dialog', { name: /Command palette/i })).toBeInTheDocument();

    const input = screen.getByLabelText('Command search');
    fireEvent.change(input, { target: { value: 'Analytics' } });
    expect(screen.getByText(/Go to Spending Analytics/i)).toBeInTheDocument();
  });

  it('applies dark theme and accent attribute to document root', () => {
    useUIStore.getState().setTheme('dark');
    useUIStore.getState().setAccent('emerald');
    render(<ThemeManager />);
    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(document.documentElement.getAttribute('data-accent')).toBe('emerald');
  });

  it('opens Notifications panel safely and dismisses it via Close button or Escape', () => {
    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    useAuthStore.setState({
      accessToken: 'tok',
      refreshToken: 'ref',
      user: {
        id: 'u1',
        fullName: 'Rutuja',
        email: 'rutuja@fintrack.io',
        defaultCurrency: 'INR',
        themePreference: 'light',
        accentColor: 'indigo',
        onboardingCompleted: true,
        monthlyBudgetLimit: 50000,
        createdAt: '2026-01-01T00:00:00Z',
        isGuest: false
      }
    });

    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <AppShell />
        </MemoryRouter>
      </QueryClientProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Notifications' }));
    expect(screen.getByRole('dialog', { name: 'Notifications panel' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Close notifications' }));
    expect(screen.queryByRole('dialog', { name: 'Notifications panel' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Notifications' }));
    expect(screen.getByRole('dialog', { name: 'Notifications panel' })).toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(screen.queryByRole('dialog', { name: 'Notifications panel' })).not.toBeInTheDocument();
  });
});
