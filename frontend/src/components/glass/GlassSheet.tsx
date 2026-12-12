import * as React from 'react';
import { AnimatePresence, motion, type PanInfo } from 'framer-motion';
import { X } from 'lucide-react';
import { cn } from '@/lib/utils';
import { triggerHaptic } from '@/lib/glass';

export interface GlassSheetProps {
  open: boolean;
  onClose: () => void;
  title: string;
  subtitle?: string;
  children: React.ReactNode;
  className?: string;
  initialSnap?: 'half' | 'full';
}

/**
 * LiquidGlass bottom sheet with drag handle, snap points (half/full) on mobile,
 * and centered glass dialog on desktop.
 */
export function GlassSheet({
  open,
  onClose,
  title,
  subtitle,
  children,
  className,
  initialSnap = 'half'
}: GlassSheetProps) {
  const [snap, setSnap] = React.useState<'half' | 'full'>(initialSnap);

  React.useEffect(() => {
    if (open) setSnap(initialSnap);
  }, [open, initialSnap]);

  React.useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);

  const handleDragEnd = (_: MouseEvent | TouchEvent | PointerEvent, info: PanInfo) => {
    if (info.offset.y > 110 || info.velocity.y > 500) {
      triggerHaptic(6);
      onClose();
    } else if (info.offset.y < -60) {
      setSnap('full');
    }
  };

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-label={title}
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={onClose}
            className="fixed inset-0 bg-black/45 backdrop-blur-sm"
          />

          <motion.div
            initial={{ y: 56, opacity: 0, scale: 0.98 }}
            animate={{ y: 0, opacity: 1, scale: 1 }}
            exit={{ y: 56, opacity: 0, scale: 0.98 }}
            transition={{ type: 'spring', damping: 30, stiffness: 360 }}
            drag="y"
            dragConstraints={{ top: 0, bottom: 260 }}
            dragElastic={{ top: 0.05, bottom: 0.4 }}
            onDragEnd={handleDragEnd}
            className={cn(
              'liquid-glass liquid-glass-elevated liquid-noise relative z-10 w-full sm:max-w-lg overflow-y-auto rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 pb-safe',
              snap === 'full' ? 'max-h-[94vh]' : 'max-h-[82vh] sm:max-h-[90vh]',
              className
            )}
          >
            {/* Mobile drag handle + snap toggle */}
            <button
              type="button"
              onClick={() => setSnap((s) => (s === 'half' ? 'full' : 'half'))}
              aria-label="Toggle sheet height"
              className="mx-auto mb-3 block h-1.5 w-12 rounded-full bg-foreground/25 sm:hidden"
            />

            <div className="flex items-start justify-between gap-4 mb-4">
              <div>
                <h2 className="text-lg font-extrabold tracking-tight">{title}</h2>
                {subtitle && <p className="text-xs text-muted-foreground mt-0.5">{subtitle}</p>}
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close modal"
                className="flex h-10 w-10 items-center justify-center rounded-xl text-muted-foreground hover:bg-muted/70 hover:text-foreground transition-colors"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {children}
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
