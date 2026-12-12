import { render, screen, fireEvent } from '@testing-library/react';
import { describe, it, expect, beforeEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { GlassCard, GlassButton, GlassInput, GlassModal, GlassSheet, GlassTabBar } from '@/components/glass';
import { ThemeManager } from '@/components/ThemeManager';
import { useUIStore } from '@/store/useAppStore';
import { LayoutDashboard, Wallet } from 'lucide-react';

describe('LiquidGlass Design System', () => {
  beforeEach(() => {
    useUIStore.getState().setTheme('light');
    useUIStore.getState().setReduceTransparency(false);
    useUIStore.getState().setLiteMode('auto');
    useUIStore.getState().setBudgetMood('calm');
  });

  it('renders GlassCard, GlassButton, and GlassInput with liquid-glass material classes', () => {
    render(
      <GlassCard data-testid="glass-card" refract scrim>
        <GlassInput placeholder="Type amount" />
        <GlassButton>Save</GlassButton>
      </GlassCard>
    );

    expect(screen.getByTestId('glass-card').className).toContain('liquid-glass');
    expect(screen.getByPlaceholderText('Type amount')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Save' })).toBeInTheDocument();
  });

  it('renders GlassModal and GlassSheet with accessible dialog roles and Escape close', () => {
    let modalClosed = false;
    render(
      <>
        <GlassModal open onClose={() => { modalClosed = true; }} title="Glass Dialog">
          <p>Inside dialog</p>
        </GlassModal>
        <GlassSheet open onClose={() => {}} title="Glass Bottom Sheet">
          <p>Inside sheet</p>
        </GlassSheet>
      </>
    );

    expect(screen.getByRole('dialog', { name: 'Glass Dialog' })).toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Glass Bottom Sheet' })).toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(modalClosed).toBe(true);
  });

  it('renders GlassTabBar with active route pill', () => {
    render(
      <MemoryRouter initialEntries={['/']}>
        <GlassTabBar
          items={[
            { to: '/', label: 'Home', icon: LayoutDashboard },
            { to: '/budgets', label: 'Wallets', icon: Wallet }
          ]}
        />
      </MemoryRouter>
    );

    expect(screen.getByRole('navigation', { name: /Mobile bottom navigation/i })).toBeInTheDocument();
    expect(screen.getByText('Home')).toBeInTheDocument();
  });

  it('applies AMOLED black and reduce-transparency accessibility classes', () => {
    useUIStore.getState().setTheme('amoled');
    useUIStore.getState().setReduceTransparency(true);
    render(<ThemeManager />);
    expect(document.documentElement.classList.contains('amoled')).toBe(true);
    expect(document.documentElement.classList.contains('reduce-transparency')).toBe(true);
  });

  it('updates dynamic budget mood state cleanly in UI store', () => {
    useUIStore.getState().setBudgetMood('warning');
    expect(useUIStore.getState().budgetMood).toBe('warning');
  });
});
