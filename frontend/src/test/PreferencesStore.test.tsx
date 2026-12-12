import { describe, it, expect, beforeEach, vi } from 'vitest';
import {
  DEFAULT_GLASS_PREFERENCES,
  applyPreferencesToDom,
  usePreferencesStore
} from '@/store/usePreferencesStore';
import { api } from '@/lib/api';

describe('LiquidGlass Preferences Store & CSS Custom Properties', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    usePreferencesStore.getState().resetDefaults();
  });

  it('applies presets and switches to custom when individual sliders change', () => {
    const store = usePreferencesStore.getState();

    store.applyPreset('crystal');
    expect(usePreferencesStore.getState().prefs.preset).toBe('crystal');
    expect(usePreferencesStore.getState().prefs.blurIntensity).toBe(36);
    expect(document.documentElement.style.getPropertyValue('--glass-blur')).toBe('36px');

    store.updatePrefs({ blurIntensity: 42 });
    expect(usePreferencesStore.getState().prefs.preset).toBe('custom');
    expect(usePreferencesStore.getState().prefs.blurIntensity).toBe(42);
    expect(document.documentElement.style.getPropertyValue('--glass-blur')).toBe('42px');
  });

  it('writes CSS variables and accessibility classes for fallbacks', () => {
    applyPreferencesToDom({
      ...DEFAULT_GLASS_PREFERENCES,
      liquidGlassEnabled: false,
      cornerRadius: 'pill',
      fixedLightAngle: 220,
      largerText: true,
      highContrast: true,
      motionMode: 'off',
      hapticsEnabled: false
    });

    const root = document.documentElement;
    expect(root.classList.contains('glass-off')).toBe(true);
    expect(root.classList.contains('reduce-transparency')).toBe(true);
    expect(root.classList.contains('larger-text')).toBe(true);
    expect(root.classList.contains('high-contrast')).toBe(true);
    expect(root.classList.contains('motion-off')).toBe(true);
    expect(root.dataset.haptics).toBe('off');
    expect(root.style.getPropertyValue('--glass-radius')).toBe('1.85rem');
    expect(root.style.getPropertyValue('--glass-light-angle')).toBe('220deg');
  });

  it('supports per-device overrides without mutating synced profile defaults', () => {
    const store = usePreferencesStore.getState();
    store.applyPreset('crystal');
    store.setDeviceOverride(true, { performanceMode: 'lite', blurIntensity: 10 });

    const effective = usePreferencesStore.getState().getEffective();
    expect(effective.performanceMode).toBe('lite');
    expect(effective.blurIntensity).toBe(10);
    expect(usePreferencesStore.getState().prefs.blurIntensity).toBe(36);
  });

  it('exports/imports JSON themes and syncs with backend API', async () => {
    const store = usePreferencesStore.getState();
    store.applyPreset('frosted');
    const json = store.exportJson();

    store.resetDefaults();
    expect(usePreferencesStore.getState().prefs.preset).toBe('balanced');

    const ok = store.importJson(json);
    expect(ok).toBe(true);
    expect(usePreferencesStore.getState().prefs.preset).toBe('frosted');
    expect(store.importJson('{bad json')).toBe(false);

    const putSpy = vi.spyOn(api, 'put').mockResolvedValue({
      data: { ...DEFAULT_GLASS_PREFERENCES, preset: 'frosted' }
    } as any);
    await store.saveToServer();
    expect(putSpy).toHaveBeenCalledWith('/users/me/preferences', expect.objectContaining({ preset: 'frosted' }));
  });
});
