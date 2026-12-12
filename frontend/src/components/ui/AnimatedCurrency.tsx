import { useEffect, useState } from 'react';
import { formatCurrency } from '@/lib/utils';

/**
 * Smoothly counts up to the target currency value on mount or value changes.
 */
export function AnimatedCurrency({
  value,
  currency = 'USD',
  className
}: {
  value: number;
  currency?: string;
  className?: string;
}) {
  const [display, setDisplay] = useState(value);

  useEffect(() => {
    const start = display;
    const diff = value - start;
    if (Math.abs(diff) < 0.01) {
      setDisplay(value);
      return;
    }
    const duration = 450;
    const t0 = performance.now();
    let raf = 0;

    const step = (now: number) => {
      const elapsed = Math.min(1, (now - t0) / duration);
      const eased = 1 - Math.pow(1 - elapsed, 3);
      setDisplay(start + diff * eased);
      if (elapsed < 1) {
        raf = requestAnimationFrame(step);
      }
    };
    raf = requestAnimationFrame(step);
    return () => cancelAnimationFrame(raf);
  }, [value]);

  return <span className={`tabular-nums ${className ?? ''}`}>{formatCurrency(display, currency)}</span>;
}
