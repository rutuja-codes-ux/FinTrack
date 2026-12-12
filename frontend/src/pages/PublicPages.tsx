import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  BarChart3,
  CheckCircle2,
  FileBarChart2,
  HelpCircle,
  Lock,
  Mail,
  PieChart,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  TrendingUp,
  UserCheck,
  Wallet
} from 'lucide-react';
import { api, getApiErrorMessage } from '@/lib/api';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import type { AuthResponse } from '@/types/api';
import { GlassButton, GlassCard, GlassInput } from '@/components/glass';

function PublicHeader() {
  return (
    <header className="sticky top-0 z-30 border-b border-border/50 bg-background/80 backdrop-blur-xl">
      <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3 sm:px-6">
        <Link to="/" className="flex items-center gap-2.5">
          <img src="/favicon.svg" alt="FinTrack" className="h-9 w-9 shrink-0 rounded-xl shadow-sm" />
          <div className="leading-tight">
            <span className="text-base font-extrabold tracking-tight">FinTrack</span>
            <span className="block text-[10px] font-bold uppercase tracking-widest text-primary">
              Personal Finance
            </span>
          </div>
        </Link>
        <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-muted-foreground">
          <Link to="/help" className="hover:text-foreground transition">Help &amp; FAQ</Link>
          <Link to="/privacy" className="hover:text-foreground transition">Privacy</Link>
          <Link to="/terms" className="hover:text-foreground transition">Terms</Link>
          <Link to="/contact" className="hover:text-foreground transition">Contact</Link>
        </nav>
        <div className="flex items-center gap-2">
          <Link to="/login">
            <GlassButton variant="outline" size="sm">Sign in</GlassButton>
          </Link>
          <Link to="/register">
            <GlassButton size="sm">Get Started</GlassButton>
          </Link>
        </div>
      </div>
    </header>
  );
}

function PublicFooter() {
  return (
    <footer className="border-t border-border/50 mt-16 py-8 px-4 sm:px-6">
      <div className="mx-auto max-w-6xl flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-muted-foreground">
        <p>© {new Date().getFullYear()} FinTrack. Personal Finance &amp; Expense Management.</p>
        <div className="flex flex-wrap items-center gap-4">
          <Link to="/privacy" className="hover:text-foreground">Privacy Policy</Link>
          <Link to="/terms" className="hover:text-foreground">Terms of Service</Link>
          <Link to="/help" className="hover:text-foreground">Help &amp; FAQ</Link>
          <Link to="/contact" className="hover:text-foreground">Contact</Link>
        </div>
      </div>
    </footer>
  );
}

export function LandingPage() {
  const navigate = useNavigate();
  const setSession = useAuthStore((s) => s.setSession);
  const pushToast = useUIStore((s) => s.pushToast);
  const [guestLoading, setGuestLoading] = useState(false);

  const startGuest = async () => {
    setGuestLoading(true);
    try {
      const res = await api.post<AuthResponse>('/auth/guest?currency=INR');
      setSession(res.data.accessToken, res.data.refreshToken, res.data.user);
      pushToast({ title: 'Guest session active', variant: 'success' });
      navigate('/');
    } catch (err) {
      pushToast({ title: getApiErrorMessage(err), variant: 'error' });
    } finally {
      setGuestLoading(false);
    }
  };

  const features = [
    {
      icon: Wallet,
      title: 'Safe-to-Spend & Wallets',
      desc: 'Know your exact daily spendable amount after upcoming bills, EMI dues, and savings goals.'
    },
    {
      icon: BarChart3,
      title: 'Spending Analytics & Budgets',
      desc: 'Track monthly limits by category, spot spending spikes early, and forecast month-end cash flow.'
    },
    {
      icon: SlidersHorizontal,
      title: 'Scenario Planner',
      desc: 'Simulate budget cuts, income boosts, or loan prepayments using your real history before committing.'
    },
    {
      icon: FileBarChart2,
      title: 'Financial Statements & Exports',
      desc: 'Generate executive statements, tax summaries (80C/80D/HRA), and formatted PDF or Excel reports.'
    },
    {
      icon: PieChart,
      title: 'Bills, Cards & Loans',
      desc: 'Keep due dates, credit utilization, subscription alerts, and EMI amortization schedules in one place.'
    },
    {
      icon: Lock,
      title: 'Privacy & Biometric App Lock',
      desc: 'Protect balances with one-tap privacy blur, PIN or WebAuthn lock, and per-user isolated storage.'
    }
  ];

  return (
    <div className="min-h-screen flex flex-col">
      <PublicHeader />
      <main className="flex-1 mx-auto w-full max-w-6xl px-4 py-12 sm:px-6 sm:py-16 space-y-16">
        {/* Hero */}
        <section className="text-center max-w-3xl mx-auto space-y-6">
          <div className="inline-flex items-center gap-2 rounded-full border border-primary/30 bg-primary/10 px-3.5 py-1 text-xs font-semibold text-primary">
            <Sparkles className="h-3.5 w-3.5" /> Built for clarity across desktop and mobile PWA
          </div>
          <h1 className="text-4xl sm:text-5xl font-extrabold tracking-tight leading-tight">
            Take complete command of your daily cash flow, budgets, and net worth.
          </h1>
          <p className="text-base sm:text-lg text-muted-foreground">
            FinTrack brings wallets, recurring bills, credit cards, scenario projections, split expenses, and financial statements together in one calm workspace.
          </p>
          <div className="flex flex-wrap items-center justify-center gap-3 pt-2">
            <Link to="/register">
              <GlassButton size="lg">
                Create Free Account <ArrowRight className="h-4 w-4" />
              </GlassButton>
            </Link>
            <GlassButton variant="outline" size="lg" disabled={guestLoading} onClick={startGuest}>
              <UserCheck className="h-4 w-4" /> {guestLoading ? 'Preparing...' : 'Continue as Guest'}
            </GlassButton>
          </div>
        </section>

        {/* Preview Stat Strip */}
        <section className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <GlassCard className="p-5 space-y-1.5">
            <div className="flex items-center gap-2 text-xs font-semibold text-emerald-600 dark:text-emerald-400">
              <TrendingUp className="h-4 w-4" /> Daily Discipline
            </div>
            <p className="text-xl font-extrabold">Safe-to-Spend Engine</p>
            <p className="text-xs text-muted-foreground">Automatically reserves fixed bills and target savings before showing today&apos;s spendable limit.</p>
          </GlassCard>
          <GlassCard className="p-5 space-y-1.5">
            <div className="flex items-center gap-2 text-xs font-semibold text-primary">
              <ShieldCheck className="h-4 w-4" /> Zero Guesswork
            </div>
            <p className="text-xl font-extrabold">Real-History Scenarios</p>
            <p className="text-xs text-muted-foreground">Project loan interest saved and goal timelines from your actual 90-day spending baseline.</p>
          </GlassCard>
          <GlassCard className="p-5 space-y-1.5">
            <div className="flex items-center gap-2 text-xs font-semibold text-amber-600 dark:text-amber-400">
              <CheckCircle2 className="h-4 w-4" /> Ready Anytime
            </div>
            <p className="text-xl font-extrabold">Installable Offline PWA</p>
            <p className="text-xs text-muted-foreground">Log transactions offline on mobile and sync cleanly with conflict protection once online.</p>
          </GlassCard>
        </section>

        {/* Feature Grid */}
        <section className="space-y-6">
          <div className="text-center">
            <h2 className="text-2xl font-extrabold tracking-tight">Everything required for serious personal finance</h2>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {features.map((f) => (
              <GlassCard key={f.title} className="p-5 space-y-2">
                <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  <f.icon className="h-5 w-5" />
                </div>
                <h3 className="font-bold text-base">{f.title}</h3>
                <p className="text-xs leading-relaxed text-muted-foreground">{f.desc}</p>
              </GlassCard>
            ))}
          </div>
        </section>
      </main>
      <PublicFooter />
    </div>
  );
}

export function PrivacyPage() {
  return (
    <div className="min-h-screen flex flex-col">
      <PublicHeader />
      <main className="flex-1 mx-auto w-full max-w-3xl px-4 py-10 sm:px-6 space-y-6">
        <GlassCard className="p-6 sm:p-8 space-y-4">
          <h1 className="text-3xl font-extrabold tracking-tight">Privacy Policy</h1>
          <p className="text-sm text-muted-foreground">
            Your financial records belong strictly to you. Every account, transaction, budget, and report in FinTrack is isolated per authenticated user on the backend.
          </p>
          <h2 className="text-lg font-bold pt-2">1. Data Collection &amp; Isolation</h2>
          <p className="text-sm text-muted-foreground">
            Registered accounts store your profile email, encrypted credentials (BCrypt), and the financial ledger entries you add or import. All API queries require a valid signed token and enforce user ownership.
          </p>
          <h2 className="text-lg font-bold pt-2">2. Guest Sessions</h2>
          <p className="text-sm text-muted-foreground">
            Guest sessions operate in an isolated workspace with automatic cleanup after 24 hours unless you upgrade the session into a permanent account with your email and password.
          </p>
          <h2 className="text-lg font-bold pt-2">3. Export &amp; Permanent Deletion</h2>
          <p className="text-sm text-muted-foreground">
            You can download a complete JSON archive of your data or permanently delete your account and all linked records anytime from Settings.
          </p>
        </GlassCard>
      </main>
      <PublicFooter />
    </div>
  );
}

export function TermsPage() {
  return (
    <div className="min-h-screen flex flex-col">
      <PublicHeader />
      <main className="flex-1 mx-auto w-full max-w-3xl px-4 py-10 sm:px-6 space-y-6">
        <GlassCard className="p-6 sm:p-8 space-y-4">
          <h1 className="text-3xl font-extrabold tracking-tight">Terms of Service</h1>
          <p className="text-sm text-muted-foreground">
            FinTrack is a personal finance tracking, budgeting, and scenario estimation tool provided for informational and organizational purposes.
          </p>
          <h2 className="text-lg font-bold pt-2">1. Financial Projections</h2>
          <p className="text-sm text-muted-foreground">
            Metrics inside Scenario Planner, Cash Flow forecasts, and Tax Summaries are projections derived from the data you enter and do not constitute regulated investment, tax, or legal advice.
          </p>
          <h2 className="text-lg font-bold pt-2">2. Account Responsibility</h2>
          <p className="text-sm text-muted-foreground">
            You are responsible for safeguarding your login credentials, app PIN, and shared read-only report links you choose to generate.
          </p>
        </GlassCard>
      </main>
      <PublicFooter />
    </div>
  );
}

export function HelpFaqPage() {
  const faqs = [
    {
      q: 'How is Safe-to-Spend calculated?',
      a: 'FinTrack takes your monthly income, subtracts upcoming recurring bills, allocated savings goal contributions, and spending already recorded this month, then divides by the days remaining in the month.'
    },
    {
      q: 'Can I keep my guest workspace permanently?',
      a: 'Yes. Click Create account in the top Guest session bar anytime before the 24-hour expiry to attach your email and password without losing a single wallet or transaction.'
    },
    {
      q: 'How accurate are Scenario Planner results?',
      a: 'Every projection computes averages directly from your last 90 days of real transactions (or your active loan schedule). If you have zero history yet, FinTrack prompts you to add entries first.'
    },
    {
      q: 'How do I import bank statements or parse UPI SMS alerts?',
      a: 'Go to Splits & CSV to import mapped CSV statements, or use Quick Add -> Paste SMS to extract merchant, account, and amount directly.'
    }
  ];

  return (
    <div className="min-h-screen flex flex-col">
      <PublicHeader />
      <main className="flex-1 mx-auto w-full max-w-3xl px-4 py-10 sm:px-6 space-y-6">
        <div className="flex items-center gap-2">
          <HelpCircle className="h-6 w-6 text-primary" />
          <h1 className="text-3xl font-extrabold tracking-tight">Help &amp; Frequently Asked Questions</h1>
        </div>
        <div className="space-y-3">
          {faqs.map((item) => (
            <GlassCard key={item.q} className="p-5 space-y-1.5">
              <h2 className="font-bold text-base">{item.q}</h2>
              <p className="text-sm text-muted-foreground">{item.a}</p>
            </GlassCard>
          ))}
        </div>
      </main>
      <PublicFooter />
    </div>
  );
}

export function ContactPage() {
  const pushToast = useUIStore((s) => s.pushToast);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [message, setMessage] = useState('');
  const [submitted, setSubmitted] = useState(false);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !email.trim() || !message.trim()) return;
    setSubmitted(true);
    pushToast({ title: 'Message received. Thank you for the feedback!', variant: 'success' });
  };

  return (
    <div className="min-h-screen flex flex-col">
      <PublicHeader />
      <main className="flex-1 mx-auto w-full max-w-xl px-4 py-10 sm:px-6">
        <GlassCard className="p-6 sm:p-8 space-y-5">
          <div className="flex items-center gap-2">
            <Mail className="h-5 w-5 text-primary" />
            <h1 className="text-2xl font-extrabold tracking-tight">Contact &amp; Feedback</h1>
          </div>
          {submitted ? (
            <div className="rounded-2xl border border-emerald-500/30 bg-emerald-500/10 p-5 space-y-2">
              <p className="font-bold text-emerald-600 dark:text-emerald-400">Thank you for reaching out!</p>
              <p className="text-sm text-muted-foreground">
                Your note has been recorded. For urgent support requests, please include your registered account email.
              </p>
              <GlassButton size="sm" variant="outline" onClick={() => { setSubmitted(false); setMessage(''); }}>
                Send Another Message
              </GlassButton>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label htmlFor="contact-name" className="text-xs font-semibold text-muted-foreground">Your Name</label>
                <GlassInput id="contact-name" required value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Ananya Sharma" className="mt-1" />
              </div>
              <div>
                <label htmlFor="contact-email" className="text-xs font-semibold text-muted-foreground">Email Address</label>
                <GlassInput id="contact-email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@domain.com" className="mt-1" />
              </div>
              <div>
                <label htmlFor="contact-msg" className="text-xs font-semibold text-muted-foreground">Message</label>
                <textarea
                  id="contact-msg"
                  required
                  rows={4}
                  value={message}
                  onChange={(e) => setMessage(e.target.value)}
                  placeholder="Share product feedback, bug reports, or questions..."
                  className="mt-1 w-full rounded-xl border border-input bg-background/80 px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-ring"
                />
              </div>
              <GlassButton type="submit" className="w-full">Send Message</GlassButton>
            </form>
          )}
        </GlassCard>
      </main>
      <PublicFooter />
    </div>
  );
}

export function NotFoundPage() {
  return (
    <div className="min-h-screen flex items-center justify-center p-4">
      <GlassCard className="max-w-md w-full p-8 text-center space-y-4">
        <p className="text-xs font-bold uppercase tracking-widest text-primary">404 Not Found</p>
        <h1 className="text-3xl font-extrabold tracking-tight">Page not found</h1>
        <p className="text-sm text-muted-foreground">
          The page you requested does not exist or may have moved.
        </p>
        <div className="flex justify-center pt-2">
          <Link to="/">
            <GlassButton>Back to Home</GlassButton>
          </Link>
        </div>
      </GlassCard>
    </div>
  );
}
