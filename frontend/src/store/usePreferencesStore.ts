import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import { api } from '@/lib/api';
import {
  detectLiteMode,
  prefersHighContrast,
  prefersReducedMotion,
  prefersReducedTransparency
} from '@/lib/glass';
import { useUIStore } from '@/store/useAppStore';
import type { GlassPreset, LiquidGlassPreferences } from '@/types/api';

export const DEFAULT_GLASS_PREFERENCES: LiquidGlassPreferences = {
  liquidGlassEnabled: true,
  preset: 'balanced',
  blurIntensity: 24,
  opacity: 0.56,
  refractionStrength: 18,
  saturation: 175,
  brightness: 1.04,
  specularIntensity: 0.65,
  lightSourceMode: 'pointer',
  fixedLightAngle: 135,
  noiseEnabled: true,
  dynamicBgMode: 'budget_reactive',
  wallpaper: 'aurora',
  accentColor: 'indigo',
  cornerRadius: 'rounded',
  theme: 'system',
  motionMode: 'full',
  hapticsEnabled: true,
  performanceMode: 'auto',
  reduceTransparency: false,
  highContrast: false,
  largerText: false,
  applyToReports: false
};

export const GLASS_PRESETS: Record<Exclude<GlassPreset, 'custom'>, Partial<LiquidGlassPreferences>> = {
  subtle: {
    preset: 'subtle',
    liquidGlassEnabled: true,
    blurIntensity: 14,
    opacity: 0.76,
    refractionStrength: 6,
    saturation: 135,
    brightness: 1.02,
    specularIntensity: 0.35,
    noiseEnabled: false
  },
  balanced: {
    preset: 'balanced',
    liquidGlassEnabled: true,
    blurIntensity: 24,
    opacity: 0.56,
    refractionStrength: 18,
    saturation: 175,
    brightness: 1.04,
    specularIntensity: 0.65,
    noiseEnabled: true
  },
  crystal: {
    preset: 'crystal',
    liquidGlassEnabled: true,
    blurIntensity: 36,
    opacity: 0.34,
    refractionStrength: 28,
    saturation: 205,
    brightness: 1.08,
    specularIntensity: 0.88,
    noiseEnabled: true
  },
  frosted: {
    preset: 'frosted',
    liquidGlassEnabled: true,
    blurIntensity: 48,
    opacity: 0.68,
    refractionStrength: 12,
    saturation: 155,
    brightness: 1.05,
    specularIntensity: 0.5,
    noiseEnabled: true
  }
};

export function resolveEffectivePreferences(
  base: LiquidGlassPreferences,
  deviceOverrideEnabled: boolean,
  deviceOverride: Partial<LiquidGlassPreferences>
): LiquidGlassPreferences {
  if (!deviceOverrideEnabled) return base;
  return { ...base, ...deviceOverride };
}

/**
 * Writes every LiquidGlass parameter directly onto :root CSS custom properties and accessibility classes
 * so every Glass component reacts instantaneously with zero component re-render storms.
 */
export function applyPreferencesToDom(prefs: LiquidGlassPreferences): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  const isLite =
    prefs.performanceMode === 'lite' ||
    (prefs.performanceMode === 'auto' && detectLiteMode('auto'));

  const prefersDark = Boolean(window.matchMedia?.('(prefers-color-scheme: dark)')?.matches);
  const isAmoled = prefs.theme === 'amoled';
  const isDark = isAmoled || prefs.theme === 'dark' || (prefs.theme === 'system' && prefersDark);

  root.classList.toggle('dark', isDark);
  root.classList.toggle('amoled', isAmoled);
  root.setAttribute('data-accent', prefs.accentColor);

  const reducedTransp = prefs.reduceTransparency || prefersReducedTransparency() || !prefs.liquidGlassEnabled;
  const motionReduced =
    prefs.motionMode === 'reduced' || prefs.motionMode === 'off' || prefersReducedMotion() || isLite;
  const highContrast = prefs.highContrast || prefersHighContrast();

  root.classList.toggle('glass-off', !prefs.liquidGlassEnabled);
  root.classList.toggle('reduce-transparency', reducedTransp);
  root.classList.toggle('lite-mode', isLite);
  root.classList.toggle('high-contrast', highContrast);
  root.classList.toggle('reduced-motion', motionReduced);
  root.classList.toggle('motion-off', prefs.motionMode === 'off');
  root.classList.toggle('larger-text', prefs.largerText);
  root.classList.toggle('no-noise', !prefs.noiseEnabled || isLite);
  root.dataset.haptics = prefs.hapticsEnabled ? 'on' : 'off';

  const effectiveBlur = isLite ? Math.min(prefs.blurIntensity, 14) : prefs.blurIntensity;
  const effectiveOpacity = Math.max(0.1, Math.min(0.98, prefs.opacity));
  const elevatedOpacity = Math.min(0.98, effectiveOpacity + 0.18);
  const subtleOpacity = Math.max(0.08, effectiveOpacity - 0.14);

  root.style.setProperty('--glass-blur', `${effectiveBlur}px`);
  root.style.setProperty('--glass-opacity', `${effectiveOpacity}`);
  root.style.setProperty('--glass-refraction', `${isLite ? 0 : prefs.refractionStrength}`);
  root.style.setProperty('--glass-saturation', `${prefs.saturation}%`);
  root.style.setProperty('--glass-brightness', `${prefs.brightness}`);
  root.style.setProperty('--glass-specular-intensity', `${prefs.specularIntensity}`);
  root.style.setProperty('--glass-light-angle', `${prefs.fixedLightAngle}deg`);

  const radiusPx = prefs.cornerRadius === 'sharp' ? '0.45rem' : prefs.cornerRadius === 'pill' ? '1.85rem' : '1.15rem';
  root.style.setProperty('--glass-radius', radiusPx);
  root.style.setProperty('--radius', radiusPx);

  if (isAmoled) {
    root.style.setProperty('--glass-bg', `rgba(10, 10, 14, ${Math.max(effectiveOpacity, 0.45).toFixed(2)})`);
    root.style.setProperty('--glass-bg-elevated', `rgba(14, 14, 20, ${Math.max(elevatedOpacity, 0.72).toFixed(2)})`);
    root.style.setProperty('--glass-bg-subtle', `rgba(8, 8, 12, ${subtleOpacity.toFixed(2)})`);
  } else if (isDark) {
    root.style.setProperty('--glass-bg', `rgba(18, 22, 38, ${effectiveOpacity.toFixed(2)})`);
    root.style.setProperty('--glass-bg-elevated', `rgba(22, 27, 46, ${elevatedOpacity.toFixed(2)})`);
    root.style.setProperty('--glass-bg-subtle', `rgba(18, 22, 38, ${subtleOpacity.toFixed(2)})`);
  } else {
    root.style.setProperty('--glass-bg', `rgba(255, 255, 255, ${effectiveOpacity.toFixed(2)})`);
    root.style.setProperty('--glass-bg-elevated', `rgba(255, 255, 255, ${elevatedOpacity.toFixed(2)})`);
    root.style.setProperty('--glass-bg-subtle', `rgba(255, 255, 255, ${subtleOpacity.toFixed(2)})`);
  }
}

function syncUIStoreCompat(prefs: LiquidGlassPreferences) {
  const ui = useUIStore.getState();
  ui.setTheme(prefs.theme);
  ui.setAccent(prefs.accentColor);
  ui.setReduceTransparency(prefs.reduceTransparency);
  ui.setLiteMode(prefs.performanceMode === 'lite' ? 'on' : prefs.performanceMode === 'high' ? 'off' : 'auto');
}

interface PreferencesState {
  prefs: LiquidGlassPreferences;
  deviceOverrideEnabled: boolean;
  deviceOverride: Partial<LiquidGlassPreferences>;
  syncing: boolean;
  lastSyncedAt: string | null;
  getEffective: () => LiquidGlassPreferences;
  updatePrefs: (partial: Partial<LiquidGlassPreferences>, markCustom?: boolean) => void;
  applyPreset: (preset: Exclude<GlassPreset, 'custom'>) => void;
  setDeviceOverride: (enabled: boolean, partial?: Partial<LiquidGlassPreferences>) => void;
  resetDefaults: () => void;
  exportJson: () => string;
  importJson: (raw: string) => boolean;
  syncFromServer: () => Promise<void>;
  saveToServer: () => Promise<void>;
}

export const usePreferencesStore = create<PreferencesState>()(
  persist(
    (set, get) => ({
      prefs: DEFAULT_GLASS_PREFERENCES,
      deviceOverrideEnabled: false,
      deviceOverride: {},
      syncing: false,
      lastSyncedAt: null,

      getEffective: () => {
        const s = get();
        return resolveEffectivePreferences(s.prefs, s.deviceOverrideEnabled, s.deviceOverride);
      },

      updatePrefs: (partial, markCustom = true) => {
        const state = get();
        const isPresetSwitch = 'preset' in partial && partial.preset !== 'custom';
        const hasAppearanceField =
          'blurIntensity' in partial ||
          'opacity' in partial ||
          'refractionStrength' in partial ||
          'saturation' in partial ||
          'brightness' in partial ||
          'specularIntensity' in partial ||
          'noiseEnabled' in partial;

        if (state.deviceOverrideEnabled) {
          const nextDevice = { ...state.deviceOverride, ...partial };
          const nextEff = resolveEffectivePreferences(state.prefs, true, nextDevice);
          set({ deviceOverride: nextDevice });
          applyPreferencesToDom(nextEff);
          syncUIStoreCompat(nextEff);
          return;
        }

        const nextPrefs: LiquidGlassPreferences = {
          ...state.prefs,
          ...partial,
          preset: isPresetSwitch
            ? (partial.preset as GlassPreset)
            : markCustom && hasAppearanceField
            ? 'custom'
            : state.prefs.preset
        };
        set({ prefs: nextPrefs });
        applyPreferencesToDom(nextPrefs);
        syncUIStoreCompat(nextPrefs);
      },

      applyPreset: (preset) => {
        const presetValues = GLASS_PRESETS[preset];
        const state = get();
        if (state.deviceOverrideEnabled) {
          const nextDevice = { ...state.deviceOverride, ...presetValues };
          const eff = resolveEffectivePreferences(state.prefs, true, nextDevice);
          set({ deviceOverride: nextDevice });
          applyPreferencesToDom(eff);
          syncUIStoreCompat(eff);
          return;
        }
        const nextPrefs = { ...state.prefs, ...presetValues };
        set({ prefs: nextPrefs });
        applyPreferencesToDom(nextPrefs);
        syncUIStoreCompat(nextPrefs);
      },

      setDeviceOverride: (enabled, partial) => {
        const state = get();
        const nextOverride = partial !== undefined ? { ...state.deviceOverride, ...partial } : state.deviceOverride;
        const eff = resolveEffectivePreferences(state.prefs, enabled, nextOverride);
        set({ deviceOverrideEnabled: enabled, deviceOverride: nextOverride });
        applyPreferencesToDom(eff);
        syncUIStoreCompat(eff);
      },

      resetDefaults: () => {
        set({
          prefs: DEFAULT_GLASS_PREFERENCES,
          deviceOverrideEnabled: false,
          deviceOverride: {}
        });
        applyPreferencesToDom(DEFAULT_GLASS_PREFERENCES);
        syncUIStoreCompat(DEFAULT_GLASS_PREFERENCES);
      },

      exportJson: () => JSON.stringify(get().getEffective(), null, 2),

      importJson: (raw) => {
        try {
          const parsed = JSON.parse(raw) as Partial<LiquidGlassPreferences>;
          if (typeof parsed !== 'object' || parsed === null) return false;
          const merged: LiquidGlassPreferences = { ...DEFAULT_GLASS_PREFERENCES, ...parsed };
          set({ prefs: merged, deviceOverrideEnabled: false, deviceOverride: {} });
          applyPreferencesToDom(merged);
          syncUIStoreCompat(merged);
          return true;
        } catch {
          return false;
        }
      },

      syncFromServer: async () => {
        set({ syncing: true });
        try {
          const res = await api.get<LiquidGlassPreferences>('/users/me/preferences');
          const merged = { ...DEFAULT_GLASS_PREFERENCES, ...res.data };
          set({ prefs: merged, syncing: false, lastSyncedAt: new Date().toISOString() });
          const eff = get().getEffective();
          applyPreferencesToDom(eff);
          syncUIStoreCompat(eff);
        } catch {
          set({ syncing: false });
        }
      },

      saveToServer: async () => {
        const state = get();
        set({ syncing: true });
        try {
          const res = await api.put<LiquidGlassPreferences>('/users/me/preferences', state.prefs);
          set({ prefs: res.data, syncing: false, lastSyncedAt: new Date().toISOString() });
        } catch {
          set({ syncing: false });
        }
      }
    }),
    { name: 'fintrack-glass-prefs-v1' }
  )
);
