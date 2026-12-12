import { Component, type ErrorInfo, type ReactNode } from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';
import { GlassButton, GlassCard } from '@/components/glass';

interface Props {
  children: ReactNode;
  resetKey?: string;
}

interface State {
  hasError: boolean;
}

export class ErrorBoundary extends Component<Props, State> {
  state: State = { hasError: false };

  static getDerivedStateFromError(): State {
    return { hasError: true };
  }

  componentDidUpdate(prevProps: Props) {
    if (this.state.hasError && prevProps.resetKey !== this.props.resetKey) {
      this.setState({ hasError: false });
    }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    if (import.meta.env.DEV) {
      console.error('FinTrack unexpected UI error:', error, info);
    }
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="min-h-screen flex items-center justify-center p-4 bg-background">
          <GlassCard className="max-w-md w-full p-8 text-center space-y-4">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-rose-500/15 text-rose-500">
              <AlertTriangle className="h-7 w-7" />
            </div>
            <p className="text-xs font-bold uppercase tracking-widest text-rose-500">Error 500</p>
            <h1 className="text-2xl font-extrabold tracking-tight">Something went wrong</h1>
            <p className="text-sm text-muted-foreground">
              FinTrack hit an unexpected display issue. Your financial data stays safe and encrypted.
            </p>
            <div className="flex justify-center gap-3 pt-2">
              <GlassButton onClick={() => this.setState({ hasError: false })}>
                Try Again
              </GlassButton>
              <GlassButton variant="outline" onClick={() => window.location.assign('/')}>
                <RefreshCw className="h-4 w-4" /> Return Home
              </GlassButton>
            </div>
          </GlassCard>
        </div>
      );
    }
    return this.props.children;
  }
}
