import * as React from 'react';
import { motion, type HTMLMotionProps } from 'framer-motion';
import { cn } from '@/lib/utils';
import { detectLiteMode, supportsSvgBackdropFilter } from '@/lib/glass';
import { resolveEffectivePreferences, usePreferencesStore } from '@/store/usePreferencesStore';

export interface GlassCardProps extends Omit<HTMLMotionProps<'div'>, 'children'> {
  children: React.ReactNode;
  variant?: 'default' | 'elevated' | 'subtle';
  refract?: boolean;
  specular?: boolean;
  interactive?: boolean;
  scrim?: boolean;
}

/**
 * Core LiquidGlass surface with layered blur, 1px gradient rim, subtle grain,
 * optional Chromium SVG lens refraction, and pointer/tilt specular highlights.
 */
export const GlassCard = React.forwardRef<HTMLDivElement, GlassCardProps>(
  (
    {
      children,
      className,
      variant = 'default',
      refract = false,
      specular = true,
      interactive = false,
      scrim = false,
      ...props
    },
    ref
  ) => {
    const { prefs, deviceOverrideEnabled, deviceOverride } = usePreferencesStore();
    const eff = resolveEffectivePreferences(prefs, deviceOverrideEnabled, deviceOverride);
    const liteSetting = eff.performanceMode === 'lite' ? 'on' : eff.performanceMode === 'high' ? 'off' : 'auto';
    const isLite = detectLiteMode(liteSetting) || eff.reduceTransparency || !eff.liquidGlassEnabled;
    const canRefract = refract && !isLite && eff.refractionStrength > 0 && supportsSvgBackdropFilter();

    const angleRad = ((eff.fixedLightAngle - 90) * Math.PI) / 180;
    const fixedX = 50 + 35 * Math.cos(angleRad);
    const fixedY = 50 + 35 * Math.sin(angleRad);

    const [spot, setSpot] = React.useState({ x: fixedX, y: fixedY, active: false });
    const localRef = React.useRef<HTMLDivElement | null>(null);

    React.useEffect(() => {
      if (eff.lightSourceMode === 'fixed') {
        setSpot({ x: fixedX, y: fixedY, active: true });
        return;
      }
      if (!specular || isLite || eff.lightSourceMode !== 'tilt' || typeof window === 'undefined') return;
      const onOrient = (e: DeviceOrientationEvent) => {
        if (e.gamma == null || e.beta == null) return;
        const x = Math.max(5, Math.min(95, 50 + e.gamma * 1.2));
        const y = Math.max(5, Math.min(95, 35 + (e.beta - 45) * 0.8));
        setSpot({ x, y, active: true });
      };
      window.addEventListener('deviceorientation', onOrient, { passive: true });
      return () => window.removeEventListener('deviceorientation', onOrient);
    }, [specular, isLite, eff.lightSourceMode, fixedX, fixedY]);

    const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
      if (!specular || isLite || eff.lightSourceMode !== 'pointer' || !localRef.current) return;
      const rect = localRef.current.getBoundingClientRect();
      const x = ((e.clientX - rect.left) / Math.max(1, rect.width)) * 100;
      const y = ((e.clientY - rect.top) / Math.max(1, rect.height)) * 100;
      setSpot({ x, y, active: true });
      props.onPointerMove?.(e);
    };

    const handlePointerLeave = (e: React.PointerEvent<HTMLDivElement>) => {
      setSpot((prev) => ({ ...prev, active: false }));
      props.onPointerLeave?.(e);
    };

    return (
      <motion.div
        ref={(node) => {
          localRef.current = node;
          if (typeof ref === 'function') ref(node);
          else if (ref) ref.current = node;
        }}
        whileHover={interactive && !isLite ? { y: -2 } : undefined}
        whileTap={interactive && !isLite ? { scale: 0.985 } : undefined}
        transition={{ type: 'spring', stiffness: 420, damping: 30 }}
        onPointerMove={handlePointerMove}
        onPointerLeave={handlePointerLeave}
        className={cn(
          'liquid-glass liquid-noise rounded-2xl overflow-hidden transition-shadow duration-200',
          variant === 'elevated' && 'liquid-glass-elevated',
          variant === 'subtle' && 'liquid-glass-subtle',
          canRefract && 'liquid-refract-active',
          interactive && 'cursor-pointer hover:shadow-glow/40',
          className
        )}
        {...props}
      >
        {/* Specular highlight layer */}
        {specular && !isLite && eff.specularIntensity > 0 && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 transition-opacity duration-300"
            style={{
              opacity: (spot.active ? 0.95 : 0.45) * eff.specularIntensity,
              background: `radial-gradient(280px circle at ${eff.lightSourceMode === 'fixed' ? fixedX : spot.x}% ${eff.lightSourceMode === 'fixed' ? fixedY : spot.y}%, var(--glass-specular), transparent 70%)`
            }}
          />
        )}

        {/* Adaptive WCAG AA contrast scrim behind text when requested */}
        {scrim && <div aria-hidden="true" className="pointer-events-none absolute inset-0 glass-scrim" />}

        <div className="relative z-10 h-full">{children}</div>
      </motion.div>
    );
  }
);
GlassCard.displayName = 'GlassCard';
