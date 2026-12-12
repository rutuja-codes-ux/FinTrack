import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { ErrorBoundary } from '@/components/ErrorBoundary';
import { RouteTitleManager } from '@/components/RouteTitleManager';
import {
  ContactPage,
  HelpFaqPage,
  LandingPage,
  NotFoundPage,
  PrivacyPage,
  TermsPage
} from '@/pages/PublicPages';

vi.mock('@/lib/api', () => ({
  api: { post: vi.fn() },
  getApiErrorMessage: () => 'Request failed'
}));

describe('Public & Error Product Pages', () => {
  it('renders LandingPage with primary CTA and Continue as Guest action', () => {
    render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>
    );
    expect(screen.getByRole('heading', { name: /daily cash flow, budgets, and net worth/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Create Free Account/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Continue as Guest/i })).toBeInTheDocument();
  });

  it('renders Privacy, Terms, Help/FAQ, Contact, and 404 NotFound pages', () => {
    const { rerender } = render(
      <MemoryRouter>
        <PrivacyPage />
      </MemoryRouter>
    );
    expect(screen.getByRole('heading', { name: /Privacy Policy/i })).toBeInTheDocument();

    rerender(
      <MemoryRouter>
        <TermsPage />
      </MemoryRouter>
    );
    expect(screen.getByRole('heading', { name: /Terms of Service/i })).toBeInTheDocument();

    rerender(
      <MemoryRouter>
        <HelpFaqPage />
      </MemoryRouter>
    );
    expect(screen.getByRole('heading', { name: /Help & Frequently Asked Questions/i })).toBeInTheDocument();

    rerender(
      <MemoryRouter>
        <NotFoundPage />
      </MemoryRouter>
    );
    expect(screen.getByText('404 Not Found')).toBeInTheDocument();

    rerender(
      <MemoryRouter>
        <ContactPage />
      </MemoryRouter>
    );
    fireEvent.change(screen.getByLabelText(/Your Name/i), { target: { value: 'Priya' } });
    fireEvent.change(screen.getByLabelText(/Email Address/i), { target: { value: 'priya@domain.com' } });
    fireEvent.change(screen.getByLabelText(/Message/i), { target: { value: 'Great budgeting app!' } });
    fireEvent.submit(screen.getByRole('button', { name: /Send Message/i }));
    expect(screen.getByText(/Thank you for reaching out!/i)).toBeInTheDocument();
  });

  it('sets per-route document titles and catches unexpected errors in ErrorBoundary (500)', () => {
    render(
      <MemoryRouter initialEntries={['/scenarios']}>
        <RouteTitleManager />
      </MemoryRouter>
    );
    expect(document.title).toBe('Scenario Planner · FinTrack');

    const Bomb = () => {
      throw new Error('boom');
    };
    const spy = vi.spyOn(console, 'error').mockImplementation(() => {});
    render(
      <ErrorBoundary>
        <Bomb />
      </ErrorBoundary>
    );
    expect(screen.getByText('Error 500')).toBeInTheDocument();
    expect(screen.getByText('Something went wrong')).toBeInTheDocument();
    spy.mockRestore();
  });
});
