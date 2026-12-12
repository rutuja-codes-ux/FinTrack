import { render, screen, fireEvent } from '@testing-library/react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { LiquidGlassSettingsPanel } from '@/components/LiquidGlassSettingsPanel';
import { usePreferencesStore } from '@/store/usePreferencesStore';

describe('LiquidGlassSettingsPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    usePreferencesStore.getState().resetDefaults();
  });

  it('renders live preview and updates preset & sliders directly onto CSS variables', () => {
    render(<LiquidGlassSettingsPanel />);

    expect(screen.getByText(/Live Appearance Preview/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Crystal' }));
    expect(usePreferencesStore.getState().prefs.preset).toBe('crystal');
    expect(document.documentElement.style.getPropertyValue('--glass-blur')).toBe('36px');

    const toggle = screen.getByLabelText('Enable Liquid Glass') as HTMLInputElement;
    fireEvent.click(toggle);
    expect(usePreferencesStore.getState().prefs.liquidGlassEnabled).toBe(false);
    expect(document.documentElement.classList.contains('glass-off')).toBe(true);
  });

  it('switches light source to fixed angle and toggles accessibility / report options', () => {
    render(<LiquidGlassSettingsPanel />);

    fireEvent.change(screen.getByDisplayValue('Follow Pointer'), { target: { value: 'fixed' } });
    expect(screen.getByText('Angle Dial')).toBeInTheDocument();

    fireEvent.click(screen.getByText(/Larger Readable Text Scale/i));
    expect(usePreferencesStore.getState().prefs.largerText).toBe(true);
    expect(document.documentElement.classList.contains('larger-text')).toBe(true);

    fireEvent.click(screen.getByText(/Apply Glass to Reports/i));
    expect(usePreferencesStore.getState().prefs.applyToReports).toBe(true);
  });
});
