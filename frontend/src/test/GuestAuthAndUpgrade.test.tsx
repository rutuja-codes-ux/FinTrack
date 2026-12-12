import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthPage } from '@/pages/AuthPage';
import { AppShell } from '@/components/AppShell';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import { api } from '@/lib/api';

describe('Guest Login & In-Place Upgrade UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.getState().clearSession();
    useUIStore.setState({ toasts: [] });
  });

  it('starts a guest session cleanly from the Login screen button', async () => {
    const postSpy = vi.spyOn(api, 'post').mockResolvedValue({
      data: {
        accessToken: 'guest-tok',
        refreshToken: 'guest-ref',
        user: {
          id: 'g1',
          email: null,
          fullName: 'Guest User',
          defaultCurrency: 'USD',
          themePreference: 'system',
          accentColor: 'indigo',
          onboardingCompleted: true,
          monthlyBudgetLimit: null,
          isGuest: true,
          createdAt: '2026-12-10T00:00:00Z'
        }
      }
    } as any);

    render(
      <MemoryRouter>
        <AuthPage />
      </MemoryRouter>
    );

    const guestBtn = screen.getByRole('button', { name: /Continue as Guest/i });
    fireEvent.click(guestBtn);

    await waitFor(() => expect(postSpy).toHaveBeenCalledWith(expect.stringMatching(/^\/auth\/guest/)));
    expect(useAuthStore.getState().user?.isGuest).toBe(true);
  });

  it('shows Guest session chip and converts guest account in place', async () => {
    useAuthStore.getState().setSession('guest-tok', 'guest-ref', {
      id: 'g1',
      email: null as unknown as string,
      fullName: 'Guest User',
      defaultCurrency: 'USD',
      themePreference: 'system',
      accentColor: 'indigo',
      onboardingCompleted: true,
      monthlyBudgetLimit: null,
      isGuest: true,
      createdAt: '2026-12-10T00:00:00Z'
    });

    vi.spyOn(api, 'get').mockResolvedValue({ data: { notifications: [], unreadCount: 0 } } as any);
    const upgradeSpy = vi.spyOn(api, 'post').mockResolvedValue({
      data: {
        accessToken: 'real-tok',
        refreshToken: 'real-ref',
        user: {
          id: 'g1',
          email: 'samira@fintrack.app',
          fullName: 'Samira',
          defaultCurrency: 'USD',
          themePreference: 'system',
          accentColor: 'indigo',
          onboardingCompleted: true,
          monthlyBudgetLimit: null,
          isGuest: false,
          createdAt: '2026-12-10T00:00:00Z'
        }
      }
    } as any);

    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <AppShell />
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(screen.getByText('Guest session')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^Create account$/i }));

    expect(screen.getByText("You're using a guest session. Create an account to save your data.")).toBeInTheDocument();

    fireEvent.change(screen.getByPlaceholderText('e.g. Samira Patel'), { target: { value: 'Samira' } });
    fireEvent.change(screen.getByPlaceholderText('you@example.com'), { target: { value: 'samira@fintrack.app' } });
    fireEvent.change(screen.getByPlaceholderText('Minimum 8 characters'), { target: { value: 'StrongPass123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Save My Account/i }));

    await waitFor(() =>
      expect(upgradeSpy).toHaveBeenCalledWith('/auth/guest/upgrade', {
        fullName: 'Samira',
        email: 'samira@fintrack.app',
        password: 'StrongPass123!'
      })
    );
    expect(useAuthStore.getState().user?.isGuest).toBe(false);
    expect(useAuthStore.getState().user?.email).toBe('samira@fintrack.app');
  });
});
