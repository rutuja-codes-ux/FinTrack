import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ScenarioPlannerPage } from '@/pages/ScenarioPlannerPage';
import { useAuthStore, useUIStore } from '@/store/useAppStore';

const mockGet = vi.fn();
const mockPost = vi.fn();
const mockDelete = vi.fn();

vi.mock('@/lib/api', () => ({
  api: {
    get: (...args: unknown[]) => mockGet(...args),
    post: (...args: unknown[]) => mockPost(...args),
    delete: (...args: unknown[]) => mockDelete(...args)
  },
  getApiErrorMessage: () => 'Request failed'
}));

function renderScenarioPlanner(initialPath = '/scenarios') {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[initialPath]}>
        <ScenarioPlannerPage />
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('ScenarioPlannerPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useUIStore.setState({ toasts: [] });
    useAuthStore.setState({
      accessToken: 'tok',
      refreshToken: 'ref',
      user: {
        id: 'u1',
        fullName: 'Rohan',
        email: 'rohan@fintrack.io',
        defaultCurrency: 'INR',
        themePreference: 'light',
        accentColor: 'indigo',
        onboardingCompleted: true,
        monthlyBudgetLimit: 50000,
        createdAt: '2026-01-01T00:00:00Z',
        isGuest: false
      }
    });
  });

  it('renders insufficient-data empty state cleanly instead of fake numbers when user has no history', async () => {
    mockGet.mockImplementation((url: string) => {
      if (url === '/categories') return Promise.resolve({ data: [] });
      if (url === '/goals') return Promise.resolve({ data: [] });
      if (url === '/cards-loans/loans') return Promise.resolve({ data: [] });
      if (url === '/scenarios') return Promise.resolve({ data: [] });
      return Promise.resolve({ data: [] });
    });

    mockPost.mockResolvedValue({
      data: {
        scenarioType: 'BUDGET_CUT',
        currency: 'INR',
        insufficientData: true,
        historyDays: 0,
        missingDataMessage: 'Log at least 2 weeks of transactions to simulate realistic savings and budget projections.',
        isProjection: true,
        assumptions: 'Projection unavailable without transaction history.',
        beforeMonthlyValue: 0,
        afterMonthlyValue: 0,
        monthlyImpact: 0,
        annualImpact: 0,
        beforeMonths: null,
        afterMonths: null,
        monthsSaved: null,
        totalInterestSaved: null,
        plainEnglishSummary: 'Add transactions first.',
        targetCategoryId: null,
        suggestedCategoryBudgetLimit: null,
        targetGoalId: null
      }
    });

    renderScenarioPlanner();
    expect(await screen.findByText(/not enough history to project yet/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /add transactions/i })).toBeInTheDocument();
  });

  it('displays real projection, assumptions line, and saved scenario action buttons', async () => {
    mockGet.mockImplementation((url: string) => {
      if (url === '/categories') return Promise.resolve({ data: [{ id: 'c1', name: 'Food', type: 'EXPENSE' }] });
      if (url === '/goals') return Promise.resolve({ data: [] });
      if (url === '/cards-loans/loans') return Promise.resolve({ data: [] });
      if (url === '/scenarios') {
        return Promise.resolve({
          data: [
            {
              id: 's1',
              name: 'Food 20% Plan',
              scenarioType: 'BUDGET_CUT',
              config: { scenarioType: 'BUDGET_CUT', cutPercent: 20 },
              result: {
                scenarioType: 'BUDGET_CUT',
                currency: 'INR',
                insufficientData: false,
                historyDays: 60,
                missingDataMessage: null,
                isProjection: true,
                assumptions: 'Projection · Based on your last 2 month(s) of real Food spending.',
                beforeMonthlyValue: 12000,
                afterMonthlyValue: 9600,
                monthlyImpact: 2400,
                annualImpact: 28800,
                beforeMonths: 10,
                afterMonths: 7,
                monthsSaved: 3,
                totalInterestSaved: null,
                plainEnglishSummary: 'Cutting Food by 20% saves INR 2400/month and gets you there 3 month(s) sooner.',
                targetCategoryId: 'c1',
                suggestedCategoryBudgetLimit: 9600,
                targetGoalId: null
              },
              updatedAt: new Date().toISOString()
            }
          ]
        });
      }
      return Promise.resolve({ data: [] });
    });

    mockPost.mockResolvedValue({
      data: {
        scenarioType: 'BUDGET_CUT',
        currency: 'INR',
        insufficientData: false,
        historyDays: 60,
        missingDataMessage: null,
        isProjection: true,
        assumptions: 'Projection · Based on your last 2 month(s) of real spending.',
        beforeMonthlyValue: 12000,
        afterMonthlyValue: 9600,
        monthlyImpact: 2400,
        annualImpact: 28800,
        beforeMonths: 10,
        afterMonths: 7,
        monthsSaved: 3,
        totalInterestSaved: null,
        plainEnglishSummary: 'Cutting Food by 20% saves INR 2400/month and reaches your goal 3 month(s) sooner.',
        targetCategoryId: 'c1',
        suggestedCategoryBudgetLimit: 9600,
        targetGoalId: null
      }
    });

    renderScenarioPlanner();
    expect(await screen.findByText('Projection')).toBeInTheDocument();
    expect(screen.getByText(/reaches your goal 3 month\(s\) sooner/i)).toBeInTheDocument();
    expect(screen.getByText(/Assumptions:/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /apply to budget/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /create goal/i })).toBeInTheDocument();
  });
});
