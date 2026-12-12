import { useEffect } from 'react';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import { applyPreferencesToDom, resolveEffectivePreferences, usePreferencesStore } from '@/store/usePreferencesStore';

/**
 * Keeps DOM root CSS custom properties (--glass-*), accessibility classes, and server preferences synchronized.
 */
export function ThemeManager() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const { theme, accent, reduceTransparency, liteMode } = useUIStore();
  const { prefs, deviceOverrideEnabled, deviceOverride, syncFromServer } = usePreferencesStore();

  useEffect(() => {
    if (accessToken) {
      syncFromServer();
    }
  }, [accessToken, syncFromServer]);

  useEffect(() => {
    const sync = () => {
      const merged = resolveEffectivePreferences(
        {
          ...prefs,
          theme: theme || prefs.theme,
          accentColor: accent || prefs.accentColor,
          reduceTransparency: reduceTransparency || prefs.reduceTransparency,
          performanceMode:
            liteMode === 'on' ? 'lite' : liteMode === 'off' ? 'high' : prefs.performanceMode
        },
        deviceOverrideEnabled,
        deviceOverride
      );
      applyPreferencesToDom(merged);
    };

    sync();
    const darkMq = window.matchMedia?.('(prefers-color-scheme: dark)');
    const motionMq = window.matchMedia?.('(prefers-reduced-motion: reduce)');
    const transpMq = window.matchMedia?.('(prefers-reduced-transparency: reduce)');
    const contrastMq = window.matchMedia?.('(prefers-contrast: more)');

    darkMq?.addEventListener?.('change', sync);
    motionMq?.addEventListener?.('change', sync);
    transpMq?.addEventListener?.('change', sync);
    contrastMq?.addEventListener?.('change', sync);

    return () => {
      darkMq?.removeEventListener?.('change', sync);
      motionMq?.removeEventListener?.('change', sync);
      transpMq?.removeEventListener?.('change', sync);
      contrastMq?.removeEventListener?.('change', sync);
    };
  }, [prefs, deviceOverrideEnabled, deviceOverride, theme, accent, reduceTransparency, liteMode]);

  return null;
}
