import * as React from 'react';
import { cn } from '@/lib/utils';

export const GlassInput = React.forwardRef<HTMLInputElement, React.InputHTMLAttributes<HTMLInputElement>>(
  ({ className, ...props }, ref) => (
    <input
      ref={ref}
      className={cn(
        'flex min-h-[44px] sm:min-h-[40px] w-full rounded-xl border border-border/70 bg-card/65 backdrop-blur-md px-3.5 py-2 text-sm shadow-inner ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:bg-card/85 disabled:cursor-not-allowed disabled:opacity-50 transition-all',
        className
      )}
      {...props}
    />
  )
);
GlassInput.displayName = 'GlassInput';

export const GlassSelect = React.forwardRef<HTMLSelectElement, React.SelectHTMLAttributes<HTMLSelectElement>>(
  ({ className, ...props }, ref) => (
    <select
      ref={ref}
      className={cn(
        'flex min-h-[44px] sm:min-h-[40px] w-full rounded-xl border border-border/70 bg-card/65 backdrop-blur-md px-3 py-2 text-sm shadow-inner ring-offset-background focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:bg-card/85 disabled:cursor-not-allowed disabled:opacity-50 transition-all',
        className
      )}
      {...props}
    />
  )
);
GlassSelect.displayName = 'GlassSelect';
