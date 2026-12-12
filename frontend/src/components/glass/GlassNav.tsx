import * as React from 'react';
import { cn } from '@/lib/utils';
import { detectLiteMode, supportsSvgBackdropFilter } from '@/lib/glass';
import { useUIStore } from '@/store/useAppStore';

/**
 * Floating scroll-reactive LiquidGlass top header with optional collapsing large title.
 */
export function GlassNav({
  left,
  right,
  collapsedTitle,
  className
}: {
  left: React.ReactNode;
  right: React.ReactNode;
  collapsedTitle?: string;
  className?: string;
}) {
  const [scrolled, setScrolled] = React.useState(false);
  const { liteMode, reduceTransparency } = useUIStore();
  const canRefract = !detectLiteMode(liteMode) && !reduceTransparency && supportsSvgBackdropFilter();

  React.useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 24);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  return (
    <header
      className={cn(
        'sticky top-0 z-20 px-3 sm:px-6 pt-2.5 pb-2 transition-all duration-200',
        className
      )}
    >
      <div
        className={cn(
          'mx-auto flex h-14 max-w-[1440px] items-center justify-between gap-3 rounded-2xl px-3.5 sm:px-4 transition-all duration-200',
          scrolled
            ? cn('liquid-glass liquid-glass-elevated', canRefract && 'liquid-refract-active')
            : 'liquid-glass-subtle rounded-2xl border border-border/40'
        )}
      >
        <div className="flex items-center gap-2.5 min-w-0">
          {left}
          {collapsedTitle && (
            <span
              className={cn(
                'text-sm font-extrabold tracking-tight truncate transition-all duration-200 md:hidden',
                scrolled ? 'opacity-100 translate-y-0' : 'opacity-0 translate-y-1 pointer-events-none w-0'
              )}
            >
              {collapsedTitle}
            </span>
          )}
        </div>
        <div className="flex items-center gap-2 shrink-0">{right}</div>
      </div>
    </header>
  );
}
