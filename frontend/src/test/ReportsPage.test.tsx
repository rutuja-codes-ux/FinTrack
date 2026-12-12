import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ReportsPage } from '@/pages/ReportsPage';
import { api } from '@/lib/api';

describe('Financial Reports Page', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('loads Monthly Financial Statement directly, handles Paper View, and switches report tabs cleanly', async () => {
    vi.spyOn(api, 'get').mockImplementation(async (url: string) => {
      if (url.startsWith('/reports/MONTHLY_STATEMENT')) {
        return {
          data: {
            metadata: {
              reportId: 'r1',
              reportType: 'MONTHLY_STATEMENT',
              title: 'Monthly Financial Statement',
              subtitle: 'Income, expense and net savings summary',
              userName: 'Priya Menon',
              currency: 'INR',
              periodLabel: '2026-12-01 to 2026-12-10',
              startDate: '2026-12-01',
              endDate: '2026-12-10',
              generatedAt: '2026-12-10T13:00:00Z',
              methodology: 'Computed in INR.'
            },
            kpis: [
              {
                id: 'income',
                label: 'Total Income',
                numericValue: 100000,
                formattedValue: 'INR 100000.00',
                deltaPercent: 12.5,
                deltaDirection: 'UP',
                favorable: true,
                subtitle: 'vs prev period'
              }
            ],
            plainEnglishInsights: ['Savings rate stayed above 70%.'],
            sections: [],
            charts: [
              {
                id: 'weekday-heat',
                title: 'Day-of-Week Spend Intensity',
                chartType: 'HEATMAP',
                points: [{ label: 'Mon', value: 500, secondaryValue: null, targetValue: null, color: '#4F46E5', categoryId: null, drillFilter: 'MON' }]
              }
            ],
            tables: [
              {
                id: 'cat-summary',
                title: 'Category Breakdown',
                columns: ['Category', 'Amount'],
                rows: [{ cells: ['Food & Dining', 'INR 25000.00'], subtotalRow: false, drillFilter: null }],
                totals: ['Total Expenses', 'INR 25000.00']
              }
            ],
            observations: ['Trim weekend dining by 10%.'],
            topTransactions: [],
            topMerchants: []
          }
        } as any;
      }
      if (url.startsWith('/reports/CASH_FLOW')) {
        return {
          data: {
            metadata: {
              reportId: 'r2',
              reportType: 'CASH_FLOW',
              title: 'Cash Flow & Runway Forecast',
              subtitle: 'Inflows vs outflows',
              userName: 'Priya Menon',
              currency: 'INR',
              periodLabel: '2026-12-01 to 2026-12-10',
              startDate: '2026-12-01',
              endDate: '2026-12-10',
              generatedAt: '2026-12-10T13:00:00Z',
              methodology: 'Computed in INR.'
            },
            kpis: [],
            plainEnglishInsights: ['Positive net cash flow projected.'],
            sections: [],
            charts: [],
            tables: [],
            observations: [],
            topTransactions: [],
            topMerchants: []
          }
        } as any;
      }
      return { data: [] } as any;
    });

    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    // Ensure pre-cached /accounts summary object never clashes with Reports
    client.setQueryData(['accounts'], { accounts: [{ id: 'a1', name: 'Checking' }], totalBalance: 5000 });

    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <ReportsPage />
        </MemoryRouter>
      </QueryClientProvider>
    );

    expect(screen.getByText('Financial Reports')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText('Monthly Financial Statement')).toBeInTheDocument());
    expect(screen.getByText(/Savings rate stayed above 70%/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Paper View/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Paper View/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Cash Flow' }));
    await waitFor(() => expect(screen.getByText('Cash Flow & Runway Forecast')).toBeInTheDocument());
  });
});
