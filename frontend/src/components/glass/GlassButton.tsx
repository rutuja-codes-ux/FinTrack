import * as React from 'react';
import { motion } from 'framer-motion';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '@/lib/utils';
import { triggerHaptic } from '@/lib/glass';

const glassButtonVariants = cva(
  'relative inline-flex items-center justify-center gap-2 overflow-hidden whitespace-nowrap rounded-xl text-sm font-semibold transition-all duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 min-h-[44px] sm:min-h-[40px]',
  {
    variants: {
      variant: {
        primary:
          'bg-primary text-primary-foreground shadow-glow hover:brightness-110 before:absolute before:inset-x-0 before:top-0 before:h-px before:bg-white/40',
        glass:
          'liquid-glass text-foreground hover:brightness-105',
        secondary:
          'bg-secondary/80 backdrop-blur-md text-secondary-foreground border border-border/70 hover:bg-secondary',
        outline:
          'border border-border/80 bg-card/50 backdrop-blur-md hover:bg-muted/70 text-foreground',
        ghost:
          'hover:bg-muted/60 text-foreground',
        danger:
          'bg-destructive text-destructive-foreground shadow-sm hover:brightness-110'
      },
      size: {
        default: 'px-4 py-2',
        sm: 'min-h-[38px] rounded-lg px-3 text-xs',
        lg: 'min-h-[48px] px-6 text-base rounded-2xl',
        icon: 'w-11 h-11 sm:w-10 sm:h-10 p-0'
      }
    },
    defaultVariants: {
      variant: 'primary',
      size: 'default'
    }
  }
);

export interface GlassButtonProps
  extends React.ButtonHTMLAttributes<HTMLButtonElement>,
    VariantProps<typeof glassButtonVariants> {
  haptic?: boolean;
}

export const GlassButton = React.forwardRef<HTMLButtonElement, GlassButtonProps>(
  ({ className, variant, size, haptic = true, onClick, children, ...props }, ref) => {
    return (
      <motion.button
        ref={ref as React.Ref<HTMLButtonElement>}
        whileTap={{ scale: 0.96 }}
        whileHover={{ scale: 1.01 }}
        transition={{ type: 'spring', stiffness: 500, damping: 32 }}
        onClick={(e) => {
          if (haptic) triggerHaptic(8);
          onClick?.(e);
        }}
        className={cn(glassButtonVariants({ variant, size, className }))}
        {...(props as Record<string, unknown>)}
      >
        {children}
      </motion.button>
    );
  }
);
GlassButton.displayName = 'GlassButton';
