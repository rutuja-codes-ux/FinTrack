import { NavLink, useLocation } from 'react-router-dom';
import { motion } from 'framer-motion';
import type { LucideIcon } from 'lucide-react';
import { cn } from '@/lib/utils';
import { detectLiteMode, supportsSvgBackdropFilter, triggerHaptic } from '@/lib/glass';
import { useUIStore } from '@/store/useAppStore';

export interface GlassTabItem {
  to: string;
  label: string;
  icon: LucideIcon;
}

/**
 * Floating detached LiquidGlass mobile tab bar with morphing spring pill indicator.
 */
export function GlassTabBar({
  items,
  layoutGroupId = 'mobile-glass-tab'
}: {
  items: GlassTabItem[];
  layoutGroupId?: string;
}) {
  const location = useLocation();
  const { liteMode, reduceTransparency } = useUIStore();
  const isLite = detectLiteMode(liteMode) || reduceTransparency;
  const canRefract = !isLite && supportsSvgBackdropFilter();

  return (
    <nav
      aria-label="Mobile bottom navigation"
      className="md:hidden fixed bottom-3 left-3 right-3 z-30 pb-safe pointer-events-none"
    >
      <div
        className={cn(
          'pointer-events-auto mx-auto grid max-w-md rounded-full p-1.5 liquid-glass liquid-glass-elevated liquid-noise',
          canRefract && 'liquid-refract-active'
        )}
        style={{ gridTemplateColumns: `repeat(${items.length}, minmax(0, 1fr))` }}
      >
        {items.map((tab) => {
          const Icon = tab.icon;
          const active = tab.to === '/' ? location.pathname === '/' : location.pathname.startsWith(tab.to);
          return (
            <NavLink
              key={tab.to}
              to={tab.to}
              onClick={() => triggerHaptic(6)}
              className={cn(
                'relative flex flex-col items-center justify-center py-1.5 min-h-[48px] rounded-full text-[11px] font-bold transition-colors z-10',
                active ? 'text-primary-foreground' : 'text-muted-foreground hover:text-foreground'
              )}
            >
              {active && (
                <motion.span
                  layoutId={layoutGroupId}
                  transition={{ type: 'spring', stiffness: 460, damping: 34 }}
                  className="absolute inset-0 -z-10 rounded-full bg-primary shadow-glow"
                />
              )}
              <Icon className="h-4 w-4 mb-0.5" />
              <span className="truncate max-w-full px-1">{tab.label}</span>
            </NavLink>
          );
        })}
      </div>
    </nav>
  );
}
