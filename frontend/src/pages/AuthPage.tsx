import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { motion } from 'framer-motion';
import { ShieldCheck, Sparkles, TrendingUp, Wallet, ArrowRight, UserCheck } from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AuthResponse } from '@/types/api';
import { GlassCard, GlassButton, GlassInput, GlassSelect } from '@/components/glass';

const loginSchema = z.object({
  email: z.string().email('Enter a valid email address'),
  password: z.string().min(1, 'Password is required')
});

const registerSchema = z.object({
  fullName: z.string().min(2, 'Full name must be at least 2 characters'),
  email: z.string().email('Enter a valid email address'),
  password: z.string().min(8, 'Password must be at least 8 characters'),
  defaultCurrency: z.string().length(3)
});

const forgotSchema = z.object({
  email: z.string().email('Enter a valid email address')
});

const resetSchema = z.object({
  token: z.string().min(6, 'Reset token is required'),
  newPassword: z.string().min(8, 'Password must be at least 8 characters')
});

type AuthMode = 'login' | 'register' | 'forgot' | 'reset';

export function AuthPage({ initialMode = 'login' }: { initialMode?: AuthMode }) {
  const [mode, setMode] = useState<AuthMode>(initialMode);
  const [serverError, setServerError] = useState<string | null>(null);
  const [infoMessage, setInfoMessage] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const setSession = useAuthStore((s) => s.setSession);
  const pushToast = useUIStore((s) => s.pushToast);

  const loginForm = useForm<z.infer<typeof loginSchema>>({ resolver: zodResolver(loginSchema) });
  const registerForm = useForm<z.infer<typeof registerSchema>>({
    resolver: zodResolver(registerSchema),
    defaultValues: { defaultCurrency: 'USD' }
  });
  const forgotForm = useForm<z.infer<typeof forgotSchema>>({ resolver: zodResolver(forgotSchema) });
  const resetForm = useForm<z.infer<typeof resetSchema>>({ resolver: zodResolver(resetSchema) });

  const switchMode = (next: AuthMode) => {
    setMode(next);
    setServerError(null);
    setInfoMessage(null);
  };

  const onLogin = async (values: z.infer<typeof loginSchema>) => {
    setSubmitting(true);
    setServerError(null);
    try {
      const res = await api.post<AuthResponse>('/auth/login', values);
      setSession(res.data.accessToken, res.data.refreshToken, res.data.user);
      pushToast({ title: `Welcome back, ${res.data.user.fullName}`, variant: 'success' });
    } catch (err) {
      setServerError(getApiErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const onRegister = async (values: z.infer<typeof registerSchema>) => {
    setSubmitting(true);
    setServerError(null);
    try {
      const res = await api.post<AuthResponse>('/auth/register', values);
      setSession(res.data.accessToken, res.data.refreshToken, res.data.user);
      pushToast({ title: 'Account created!', description: 'Let’s finish your quick workspace setup.', variant: 'success' });
    } catch (err) {
      setServerError(getApiErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const onForgot = async (values: z.infer<typeof forgotSchema>) => {
    setSubmitting(true);
    setServerError(null);
    try {
      await api.post('/auth/forgot-password', values);
      setInfoMessage('If an account exists for that email, a reset token has been issued.');
      setMode('reset');
    } catch (err) {
      setServerError(getApiErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const onReset = async (values: z.infer<typeof resetSchema>) => {
    setSubmitting(true);
    setServerError(null);
    try {
      await api.post('/auth/reset-password', values);
      setInfoMessage('Password updated. You can sign in now.');
      setMode('login');
    } catch (err) {
      setServerError(getApiErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const onContinueAsGuest = async () => {
    setSubmitting(true);
    setServerError(null);
    try {
      const tzCurrency = Intl.DateTimeFormat().resolvedOptions().timeZone?.includes('Calcutta') ? 'INR' : 'USD';
      const res = await api.post<AuthResponse>(`/auth/guest?currency=${tzCurrency}`);
      setSession(res.data.accessToken, res.data.refreshToken, res.data.user);
      pushToast({
        title: 'Guest session started',
        description: "You're using a guest session. Create an account to save your data.",
        variant: 'success'
      });
    } catch (err) {
      setServerError(getApiErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen grid lg:grid-cols-2">
      {/* Fintech Brand Showcase Panel */}
      <div className="hidden lg:flex flex-col justify-between p-12 text-white relative overflow-hidden bg-gradient-to-br from-indigo-600 via-violet-600 to-cyan-600">
        <div className="absolute inset-0 bg-[radial-gradient(circle_at_top_right,rgba(255,255,255,0.18),transparent_45%)]" />
        <div className="relative z-10 flex items-center gap-3">
          <img src="/favicon.svg" alt="FinTrack logo" className="h-10 w-10 rounded-xl shadow-lg" />
          <span className="text-xl font-extrabold tracking-tight">FinTrack</span>
        </div>

        <div className="relative z-10 max-w-md space-y-6">
          <div className="inline-flex items-center gap-2 rounded-full bg-white/15 px-3 py-1 text-xs font-semibold backdrop-blur-md">
            <Sparkles className="h-3.5 w-3.5" />
            Personal Finance Command Center
          </div>
          <h1 className="text-4xl font-extrabold leading-tight tracking-tight">
            Master every dollar, wallet, and savings goal.
          </h1>
          <p className="text-indigo-100 text-base leading-relaxed">
            Real-time multi-account balances, smart budget alerts, spending forecasts, recurring bills, and shared expense ledgers—built for desktop and installable mobile PWA.
          </p>
          <div className="grid grid-cols-3 gap-3 pt-2">
            {[
              { icon: Wallet, label: 'Multi-Wallet', desc: 'Cash, Bank, UPI, Card' },
              { icon: TrendingUp, label: 'Smart Insights', desc: 'Forecasts & anomalies' },
              { icon: ShieldCheck, label: 'Bank-Grade', desc: 'JWT rotation & isolation' }
            ].map((item) => {
              const Icon = item.icon;
              return (
                <div key={item.label} className="rounded-2xl bg-white/10 p-3.5 backdrop-blur-md border border-white/15">
                  <Icon className="h-5 w-5 mb-2 text-emerald-300" />
                  <p className="text-xs font-bold">{item.label}</p>
                  <p className="text-[11px] text-indigo-100/90 mt-0.5">{item.desc}</p>
                </div>
              );
            })}
          </div>
        </div>

        <p className="relative z-10 text-xs text-indigo-100/80">
          Installable PWA · Offline Cache · CSV / Excel / PDF Reports
        </p>
      </div>

      {/* Form Panel */}
      <div className="flex items-center justify-center p-4 sm:p-10">
        <GlassCard
          variant="elevated"
          refract
          initial={{ opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          className="w-full max-w-md p-6 sm:p-8"
        >
        <div className="space-y-6">
          <div className="flex items-center gap-3 lg:hidden">
            <img src="/favicon.svg" alt="FinTrack" className="h-10 w-10 rounded-xl" />
            <div>
              <h1 className="text-xl font-extrabold">FinTrack</h1>
              <p className="text-xs text-muted-foreground">Personal Finance Tracker</p>
            </div>
          </div>

          <div>
            <h2 className="text-2xl font-extrabold tracking-tight">
              {mode === 'login' && 'Welcome back'}
              {mode === 'register' && 'Create your FinTrack account'}
              {mode === 'forgot' && 'Reset your password'}
              {mode === 'reset' && 'Enter reset token'}
            </h2>
            <p className="text-sm text-muted-foreground mt-1">
              {mode === 'login' && 'Sign in to view your balances, budgets, and insights.'}
              {mode === 'register' && 'Start tracking expenses in under 60 seconds.'}
              {mode === 'forgot' && 'We will generate a secure 30-minute reset token.'}
              {mode === 'reset' && 'Paste your reset token and choose a new password.'}
            </p>
          </div>

          {serverError && (
            <div role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-600 dark:text-rose-400">
              {serverError}
            </div>
          )}

          {infoMessage && (
            <div role="status" className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-600 dark:text-emerald-400">
              {infoMessage}
            </div>
          )}

          {mode === 'login' && (
            <form onSubmit={loginForm.handleSubmit(onLogin)} className="space-y-4">
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Email</label>
                <GlassInput type="email" placeholder="you@example.com" className="mt-1" {...loginForm.register('email')} />
                {loginForm.formState.errors.email && (
                  <p className="mt-1 text-xs text-rose-500">{loginForm.formState.errors.email.message}</p>
                )}
              </div>
              <div>
                <div className="flex items-center justify-between">
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Password</label>
                  <button
                    type="button"
                    onClick={() => switchMode('forgot')}
                    className="text-xs font-semibold text-primary hover:underline"
                  >
                    Forgot password?
                  </button>
                </div>
                <GlassInput type="password" placeholder="••••••••" className="mt-1" {...loginForm.register('password')} />
                {loginForm.formState.errors.password && (
                  <p className="mt-1 text-xs text-rose-500">{loginForm.formState.errors.password.message}</p>
                )}
              </div>
              <GlassButton type="submit" size="lg" className="w-full" disabled={submitting}>
                {submitting ? 'Signing in...' : 'Sign in'}
                <ArrowRight className="h-4 w-4" />
              </GlassButton>
            </form>
          )}

          {mode === 'register' && (
            <form onSubmit={registerForm.handleSubmit(onRegister)} className="space-y-4">
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Full Name</label>
                <GlassInput placeholder="Alex Morgan" className="mt-1" {...registerForm.register('fullName')} />
                {registerForm.formState.errors.fullName && (
                  <p className="mt-1 text-xs text-rose-500">{registerForm.formState.errors.fullName.message}</p>
                )}
              </div>
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Email</label>
                <GlassInput type="email" placeholder="alex@example.com" className="mt-1" {...registerForm.register('email')} />
                {registerForm.formState.errors.email && (
                  <p className="mt-1 text-xs text-rose-500">{registerForm.formState.errors.email.message}</p>
                )}
              </div>
              <div className="grid grid-cols-3 gap-3">
                <div className="col-span-2">
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Password</label>
                  <GlassInput type="password" placeholder="Min. 8 characters" className="mt-1" {...registerForm.register('password')} />
                </div>
                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Currency</label>
                  <GlassSelect className="mt-1" {...registerForm.register('defaultCurrency')}>
                    <option value="USD">USD ($)</option>
                    <option value="INR">INR (₹)</option>
                    <option value="EUR">EUR (€)</option>
                    <option value="GBP">GBP (£)</option>
                    <option value="CAD">CAD (C$)</option>
                    <option value="AUD">AUD (A$)</option>
                  </GlassSelect>
                </div>
              </div>
              {registerForm.formState.errors.password && (
                <p className="text-xs text-rose-500">{registerForm.formState.errors.password.message}</p>
              )}
              <GlassButton type="submit" size="lg" className="w-full" disabled={submitting}>
                {submitting ? 'Creating account...' : 'Create account'}
                <ArrowRight className="h-4 w-4" />
              </GlassButton>
            </form>
          )}

          {mode === 'forgot' && (
            <form onSubmit={forgotForm.handleSubmit(onForgot)} className="space-y-4">
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Account Email</label>
                <GlassInput type="email" placeholder="you@example.com" className="mt-1" {...forgotForm.register('email')} />
              </div>
              <GlassButton type="submit" size="lg" className="w-full" disabled={submitting}>
                {submitting ? 'Sending...' : 'Request Reset Token'}
              </GlassButton>
            </form>
          )}

          {mode === 'reset' && (
            <form onSubmit={resetForm.handleSubmit(onReset)} className="space-y-4">
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">Reset Token</label>
                <GlassInput placeholder="Paste token" className="mt-1" {...resetForm.register('token')} />
              </div>
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">New Password</label>
                <GlassInput type="password" placeholder="Min. 8 characters" className="mt-1" {...resetForm.register('newPassword')} />
              </div>
              <GlassButton type="submit" size="lg" className="w-full" disabled={submitting}>
                {submitting ? 'Updating...' : 'Reset Password'}
              </GlassButton>
            </form>
          )}

          <div className="text-center text-sm text-muted-foreground">
            {mode === 'login' ? (
              <>
                New to FinTrack?{' '}
                <button type="button" onClick={() => switchMode('register')} className="font-bold text-primary hover:underline">
                  Create free account
                </button>
              </>
            ) : (
              <>
                Already have an account?{' '}
                <button type="button" onClick={() => switchMode('login')} className="font-bold text-primary hover:underline">
                  Sign in
                </button>
              </>
            )}
          </div>

          {(mode === 'login' || mode === 'register') && (
            <div className="space-y-3 pt-1">
              <div className="relative flex items-center justify-center">
                <div className="h-px w-full bg-border/70" />
                <span className="bg-card/80 px-3 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                  or
                </span>
              </div>
              <GlassButton
                type="button"
                variant="glass"
                size="lg"
                className="w-full"
                disabled={submitting}
                onClick={onContinueAsGuest}
              >
                <UserCheck className="h-4 w-4 text-primary" /> Continue as Guest
              </GlassButton>
            </div>
          )}
        </div>
        </GlassCard>
      </div>
    </div>
  );
}
