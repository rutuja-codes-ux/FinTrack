/**
 * LiquidGlass capability detection, performance guardrails, and haptic helpers.
 */

export type BudgetMood = 'calm' | 'warning' | 'danger';
export type LiteModeSetting = 'auto' | 'on' | 'off';

let cachedSvgBackdropSupport: boolean | null = null;

/**
 * Chromium supports SVG url(#filter) inside CSS backdrop-filter; Safari and Firefox do not.
 */
export function supportsSvgBackdropFilter(): boolean {
  if (cachedSvgBackdropSupport !== null) return cachedSvgBackdropSupport;
  if (typeof window === 'undefined' || typeof CSS === 'undefined') {
    cachedSvgBackdropSupport = false;
    return false;
  }
  try {
    const ua = navigator.userAgent;
    const isChromium = /Chrome|Chromium|Edg\//.test(ua) && !/OPR\//.test(ua);
    const supportsFn = CSS.supports('backdrop-filter', 'blur(20px)');
    cachedSvgBackdropSupport = isChromium && supportsFn;
  } catch {
    cachedSvgBackdropSupport = false;
  }
  return cachedSvgBackdropSupport;
}

/**
 * Auto-detects constrained devices or OS reduced-transparency/motion preferences.
 */
export function detectLiteMode(setting: LiteModeSetting): boolean {
  if (setting === 'on') return true;
  if (setting === 'off') return false;
  if (typeof window === 'undefined') return false;

  const reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches;
  const reducedTransparency = window.matchMedia?.('(prefers-reduced-transparency: reduce)')?.matches;
  if (reducedMotion || reducedTransparency) return true;

  const cores = navigator.hardwareConcurrency ?? 8;
  const memory = (navigator as unknown as { deviceMemory?: number }).deviceMemory ?? 8;
  return cores <= 4 || memory <= 2;
}

export function prefersReducedMotion(): boolean {
  if (typeof window === 'undefined') return false;
  return Boolean(window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches);
}

export function prefersReducedTransparency(): boolean {
  if (typeof window === 'undefined') return false;
  return Boolean(window.matchMedia?.('(prefers-reduced-transparency: reduce)')?.matches);
}

export function prefersHighContrast(): boolean {
  if (typeof window === 'undefined') return false;
  return Boolean(window.matchMedia?.('(prefers-contrast: more)')?.matches);
}

export function triggerHaptic(pattern: number | number[] = 8): void {
  if (typeof document !== 'undefined' && document.documentElement.dataset.haptics === 'off') {
    return;
  }
  if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
    try {
      navigator.vibrate(pattern);
    } catch {
      // ignore on unsupported browsers
    }
  }
}
