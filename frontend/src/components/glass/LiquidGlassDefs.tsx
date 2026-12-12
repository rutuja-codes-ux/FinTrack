import { resolveEffectivePreferences, usePreferencesStore } from '@/store/usePreferencesStore';
import { useUIStore } from '@/store/useAppStore';
import { detectLiteMode } from '@/lib/glass';
import { cn } from '@/lib/utils';
import type { WallpaperId } from '@/types/api';

const WALLPAPER_PALETTES: Record<WallpaperId, { blob1: string; blob2: string; blob3: string }> = {
  aurora: {
    blob1: 'from-cyan-400/28 via-teal-400/18 to-indigo-500/25',
    blob2: 'from-emerald-400/22 via-indigo-400/20 to-sky-500/20',
    blob3: 'from-indigo-500/20 via-violet-400/15 to-cyan-400/20'
  },
  sunset: {
    blob1: 'from-rose-400/30 via-amber-400/22 to-violet-500/22',
    blob2: 'from-orange-400/24 via-pink-400/20 to-rose-500/20',
    blob3: 'from-amber-400/20 via-rose-400/15 to-purple-500/18'
  },
  ocean: {
    blob1: 'from-sky-400/30 via-cyan-400/22 to-blue-600/25',
    blob2: 'from-teal-400/24 via-sky-500/18 to-indigo-500/20',
    blob3: 'from-blue-500/22 via-cyan-400/16 to-teal-400/20'
  },
  forest: {
    blob1: 'from-emerald-400/28 via-teal-400/20 to-lime-500/20',
    blob2: 'from-green-400/24 via-emerald-500/18 to-cyan-500/18',
    blob3: 'from-teal-500/20 via-emerald-400/15 to-sky-400/16'
  },
  midnight: {
    blob1: 'from-indigo-600/32 via-violet-500/22 to-slate-600/22',
    blob2: 'from-blue-600/25 via-indigo-500/18 to-purple-600/20',
    blob3: 'from-violet-600/22 via-slate-500/18 to-indigo-500/18'
  },
  prism: {
    blob1: 'from-fuchsia-400/28 via-indigo-400/22 to-cyan-400/25',
    blob2: 'from-amber-300/22 via-rose-400/20 to-violet-500/22',
    blob3: 'from-cyan-400/22 via-emerald-400/18 to-fuchsia-400/18'
  }
};

/**
 * Global SVG displacement filter for Chromium optical glass edge refraction, bound to preference strength.
 */
export function LiquidGlassDefs() {
  const { prefs, deviceOverrideEnabled, deviceOverride } = usePreferencesStore();
  const effective = resolveEffectivePreferences(prefs, deviceOverrideEnabled, deviceOverride);
  const scale = effective.liquidGlassEnabled && effective.performanceMode !== 'lite' ? effective.refractionStrength : 0;

  return (
    <svg aria-hidden="true" className="pointer-events-none fixed h-0 w-0 opacity-0">
      <defs>
        <filter id="liquid-glass-refract" x="-10%" y="-10%" width="120%" height="120%">
          <feTurbulence
            type="fractalNoise"
            baseFrequency="0.014 0.018"
            numOctaves="2"
            seed="7"
            result="noise"
          />
          <feDisplacementMap
            in="SourceGraphic"
            in2="noise"
            scale={scale}
            xChannelSelector="R"
            yChannelSelector="G"
          />
        </filter>
      </defs>
    </svg>
  );
}

/**
 * Dynamic ambient mesh gradient behind LiquidGlass layers that reacts to dynamicBgMode, wallpaper, and budget mood.
 */
export function DynamicMeshBackdrop() {
  const { budgetMood } = useUIStore();
  const { prefs, deviceOverrideEnabled, deviceOverride } = usePreferencesStore();
  const eff = resolveEffectivePreferences(prefs, deviceOverrideEnabled, deviceOverride);

  const isLite =
    eff.performanceMode === 'lite' ||
    (eff.performanceMode === 'auto' && detectLiteMode('auto')) ||
    eff.reduceTransparency ||
    !eff.liquidGlassEnabled;

  if (eff.dynamicBgMode === 'off') {
    return (
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 -z-10 overflow-hidden bg-background transition-colors duration-500"
      />
    );
  }

  const moodPalettes = {
    calm: WALLPAPER_PALETTES[eff.wallpaper] || WALLPAPER_PALETTES.aurora,
    warning: {
      blob1: 'from-amber-400/30 via-orange-400/22 to-yellow-500/20',
      blob2: 'from-orange-400/24 via-amber-300/18 to-rose-400/18',
      blob3: 'from-yellow-400/20 via-amber-500/18 to-indigo-400/15'
    },
    danger: {
      blob1: 'from-rose-500/32 via-red-400/24 to-orange-500/20',
      blob2: 'from-pink-500/24 via-rose-500/20 to-amber-500/18',
      blob3: 'from-red-500/22 via-rose-400/18 to-violet-500/15'
    }
  };

  const palette =
    eff.dynamicBgMode === 'budget_reactive'
      ? moodPalettes[budgetMood]
      : WALLPAPER_PALETTES[eff.wallpaper] || WALLPAPER_PALETTES.aurora;

  const shouldAnimate =
    !isLite &&
    eff.motionMode === 'full' &&
    (eff.dynamicBgMode === 'animated' || eff.dynamicBgMode === 'budget_reactive');

  return (
    <div
      aria-hidden="true"
      className="pointer-events-none fixed inset-0 -z-10 overflow-hidden bg-background transition-colors duration-700"
    >
      <div
        className={cn(
          'absolute -left-[12%] -top-[14%] h-[52vh] w-[52vw] rounded-full bg-gradient-to-br blur-3xl transition-colors duration-1000',
          palette.blob1,
          shouldAnimate && 'animate-mesh-a'
        )}
      />
      <div
        className={cn(
          'absolute -right-[10%] top-[18%] h-[48vh] w-[48vw] rounded-full bg-gradient-to-tr blur-3xl transition-colors duration-1000',
          palette.blob2,
          shouldAnimate && 'animate-mesh-b'
        )}
      />
      <div
        className={cn(
          'absolute bottom-[-15%] left-[20%] h-[44vh] w-[55vw] rounded-full bg-gradient-to-r blur-3xl transition-colors duration-1000',
          palette.blob3
        )}
      />
    </div>
  );
}
