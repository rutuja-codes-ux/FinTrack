import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MotionConfig } from 'framer-motion';
import { useAuthStore } from '@/store/useAppStore';
import { resolveEffectivePreferences, usePreferencesStore } from '@/store/usePreferencesStore';
import { ThemeManager } from '@/components/ThemeManager';
import { DynamicMeshBackdrop, LiquidGlassDefs } from '@/components/glass';
import { AppLockOverlay } from '@/components/AppLockOverlay';
import { AppShell } from '@/components/AppShell';
import { ErrorBoundary } from '@/components/ErrorBoundary';
import { RouteTitleManager } from '@/components/RouteTitleManager';
import { AuthPage } from '@/pages/AuthPage';
import { DashboardPage } from '@/pages/DashboardPage';
import { TransactionsPage } from '@/pages/TransactionsPage';
import { BudgetsAndWalletsPage } from '@/pages/BudgetsAndWalletsPage';
import { AnalyticsPage } from '@/pages/AnalyticsPage';
import { GoalsAndRecurringPage } from '@/pages/GoalsAndRecurringPage';
import { SplitsAndImportPage } from '@/pages/SplitsAndImportPage';
import { SettingsPage } from '@/pages/SettingsPage';
import { BillsCardsLoansPage } from '@/pages/BillsCardsLoansPage';
import { WealthAndHealthPage } from '@/pages/WealthAndHealthPage';
import { ReportsPage } from '@/pages/ReportsPage';
import { SharedReportPage } from '@/pages/SharedReportPage';
import { ScenarioPlannerPage } from '@/pages/ScenarioPlannerPage';
import {
  ContactPage,
  HelpFaqPage,
  LandingPage,
  NotFoundPage,
  PrivacyPage,
  TermsPage
} from '@/pages/PublicPages';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: 1
    }
  }
});

function RouteScopedBoundary({ children }: { children: React.ReactNode }) {
  const { pathname } = useLocation();
  return <ErrorBoundary resetKey={pathname}>{children}</ErrorBoundary>;
}

export function App() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const { prefs, deviceOverrideEnabled, deviceOverride } = usePreferencesStore();
  const eff = resolveEffectivePreferences(prefs, deviceOverrideEnabled, deviceOverride);
  const motionSetting =
    eff.motionMode === 'off' || eff.motionMode === 'reduced' || eff.performanceMode === 'lite'
      ? 'always'
      : 'user';

  return (
    <ErrorBoundary>
      <QueryClientProvider client={queryClient}>
        <MotionConfig reducedMotion={motionSetting}>
          <ThemeManager />
          <LiquidGlassDefs />
          <DynamicMeshBackdrop />
          <AppLockOverlay />
          <BrowserRouter>
            <RouteTitleManager />
            <RouteScopedBoundary>
            {!accessToken ? (
              <Routes>
                <Route path="/" element={<LandingPage />} />
                <Route path="/login" element={<AuthPage initialMode="login" />} />
                <Route path="/register" element={<AuthPage initialMode="register" />} />
                <Route path="/privacy" element={<PrivacyPage />} />
                <Route path="/terms" element={<TermsPage />} />
                <Route path="/help" element={<HelpFaqPage />} />
                <Route path="/contact" element={<ContactPage />} />
                <Route path="/reports/shared/:token" element={<SharedReportPage />} />
                <Route path="*" element={<NotFoundPage />} />
              </Routes>
            ) : (
              <Routes>
                <Route path="/reports/shared/:token" element={<SharedReportPage />} />
                <Route path="/privacy" element={<PrivacyPage />} />
                <Route path="/terms" element={<TermsPage />} />
                <Route path="/help" element={<HelpFaqPage />} />
                <Route path="/contact" element={<ContactPage />} />
                <Route path="/login" element={<Navigate to="/" replace />} />
                <Route path="/register" element={<Navigate to="/" replace />} />
                <Route element={<AppShell />}>
                  <Route path="/" element={<DashboardPage />} />
                  <Route path="/transactions" element={<TransactionsPage />} />
                  <Route path="/budgets" element={<BudgetsAndWalletsPage />} />
                  <Route path="/analytics" element={<AnalyticsPage />} />
                  <Route path="/goals" element={<GoalsAndRecurringPage />} />
                  <Route path="/bills" element={<BillsCardsLoansPage />} />
                  <Route path="/wealth" element={<WealthAndHealthPage />} />
                  <Route path="/scenarios" element={<ScenarioPlannerPage />} />
                  <Route path="/reports" element={<ReportsPage />} />
                  <Route path="/splits" element={<SplitsAndImportPage />} />
                  <Route path="/settings" element={<SettingsPage />} />
                </Route>
                <Route path="*" element={<NotFoundPage />} />
              </Routes>
            )}
            </RouteScopedBoundary>
          </BrowserRouter>
        </MotionConfig>
      </QueryClientProvider>
    </ErrorBoundary>
  );
}

export default App;
