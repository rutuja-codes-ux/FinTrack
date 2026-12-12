import * as React from 'react';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '@/lib/utils';

const buttonVariants = cva(
  'inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-xl text-sm font-semibold transition-all duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 active:scale-[0.98] min-h-[44px] sm:min-h-[40px]',
  {
    variants: {
      variant: {
        default: 'bg-primary text-primary-foreground shadow-glow hover:brightness-110',
        secondary: 'bg-secondary/80 backdrop-blur-md text-secondary-foreground hover:bg-secondary border border-border/60',
        outline: 'border border-border/75 bg-card/55 backdrop-blur-md hover:bg-muted/70 text-foreground',
        ghost: 'hover:bg-muted/60 text-foreground',
        destructive: 'bg-destructive text-destructive-foreground hover:brightness-110'
      },
      size: {
        default: 'px-4 py-2',
        sm: 'min-h-[36px] rounded-lg px-3 text-xs',
        lg: 'min-h-[48px] px-6 text-base',
        icon: 'w-11 h-11 sm:w-10 sm:h-10 p-0'
      }
    },
    defaultVariants: {
      variant: 'default',
      size: 'default'
    }
  }
);

export interface ButtonProps
  extends React.ButtonHTMLAttributes<HTMLButtonElement>,
    VariantProps<typeof buttonVariants> {}

export const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
  ({ className, variant, size, ...props }, ref) => (
    <button ref={ref} className={cn(buttonVariants({ variant, size, className }))} {...props} />
  )
);
Button.displayName = 'Button';
