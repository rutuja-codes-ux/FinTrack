import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuthStore } from '@/store/useAppStore';

const ROUTE_TITLES: Record<string, string> = {
  '/login': 'Sign In · FinTrack',
  '/register': 'Create Account · FinTrack',
  '/privacy': 'Privacy Policy · FinTrack',
  '/terms': 'Terms of Service · FinTrack',
  '/help': 'Help & FAQ · FinTrack',
  '/contact': 'Contact & Feedback · FinTrack',
  '/transactions': 'Transactions · FinTrack',
  '/budgets': 'Budgets & Wallets · FinTrack',
  '/analytics': 'Analytics · FinTrack',
  '/goals': 'Goals & Recurring · FinTrack',
  '/bills': 'Bills, Cards & Loans · FinTrack',
  '/wealth': 'Net Worth & Health · FinTrack',
  '/scenarios': 'Scenario Planner · FinTrack',
  '/reports': 'Reports Center · FinTrack',
  '/splits': 'Split Ledger & Tax · FinTrack',
  '/settings': 'Settings · FinTrack'
};

export function RouteTitleManager() {
  const { pathname } = useLocation();
  const accessToken = useAuthStore((s) => s.accessToken);

  useEffect(() => {
    if (pathname.startsWith('/reports/shared/')) {
      document.title = 'Shared Financial Statement · FinTrack';
      return;
    }
    if (pathname === '/') {
      document.title = accessToken
        ? 'Dashboard · FinTrack'
        : 'FinTrack — Personal Finance & Expense Tracker';
      return;
    }
    document.title = ROUTE_TITLES[pathname] ?? 'FinTrack — Personal Finance & Expense Tracker';
  }, [pathname, accessToken]);

  return null;
}
