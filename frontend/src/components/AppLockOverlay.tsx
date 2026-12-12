import { useEffect, useState } from 'react';
import { Fingerprint, Lock, ShieldCheck } from 'lucide-react';
import { api } from '@/lib/api';
import { triggerHaptic } from '@/lib/glass';
import { useAuthStore, useUIStore } from '@/store/useAppStore';
import { GlassCard, GlassButton, GlassInput } from './glass';

/**
 * Full-screen LiquidGlass App Lock overlay with PIN, WebAuthn biometrics, and inactivity auto-lock.
 */
export function AppLockOverlay() {
  const accessToken = useAuthStore((s) => s.accessToken);
  const { pushToast } = useUIStore();
  const [locked, setLocked] = useState(false);
  const [pinConfigured, setPinConfigured] = useState(false);
  const [biometricConfigured, setBiometricConfigured] = useState(false);
  const [autoLockMinutes, setAutoLockMinutes] = useState(5);
  const [pinInput, setPinInput] = useState('');
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!accessToken) {
      setLocked(false);
      return;
    }
    api
      .get<{ pinConfigured: boolean; biometricConfigured: boolean; autoLockMinutes: number }>('/security/status')
      .then((res) => {
        setPinConfigured(res.data.pinConfigured);
        setBiometricConfigured(res.data.biometricConfigured);
        setAutoLockMinutes(res.data.autoLockMinutes || 5);
      })
      .catch(() => {});
  }, [accessToken]);

  // Manual lock event listener
  useEffect(() => {
    const onLockEvent = () => {
      if (pinConfigured) setLocked(true);
    };
    window.addEventListener('fintrack:lock', onLockEvent);
    return () => window.removeEventListener('fintrack:lock', onLockEvent);
  }, [pinConfigured]);

  // Inactivity auto-lock timer
  useEffect(() => {
    if (!accessToken || !pinConfigured || locked) return;
    let timer = window.setTimeout(() => setLocked(true), autoLockMinutes * 60_000);
    const reset = () => {
      window.clearTimeout(timer);
      timer = window.setTimeout(() => setLocked(true), autoLockMinutes * 60_000);
    };
    ['mousedown', 'keydown', 'touchstart'].forEach((evt) => window.addEventListener(evt, reset, { passive: true }));
    return () => {
      window.clearTimeout(timer);
      ['mousedown', 'keydown', 'touchstart'].forEach((evt) => window.removeEventListener(evt, reset));
    };
  }, [accessToken, pinConfigured, locked, autoLockMinutes]);

  const verifyPin = async () => {
    setError(null);
    try {
      const res = await api.post<{ valid: boolean }>('/security/pin/verify', { pin: pinInput });
      if (res.data.valid) {
        triggerHaptic([10, 20]);
        setPinInput('');
        setLocked(false);
      } else {
        setError('Incorrect PIN. Please try again.');
      }
    } catch {
      setError('Could not verify PIN.');
    }
  };

  const unlockBiometric = async () => {
    if (!window.PublicKeyCredential || !navigator.credentials) {
      pushToast({ title: 'WebAuthn unavailable', variant: 'error' });
      return;
    }
    try {
      const challenge = crypto.getRandomValues(new Uint8Array(32));
      await navigator.credentials.get({
        publicKey: {
          challenge,
          timeout: 30_000,
          userVerification: 'preferred'
        }
      });
      setLocked(false);
    } catch {
      setError('Biometric verification cancelled or failed. Enter PIN instead.');
    }
  };

  if (!locked) return null;

  return (
    <div
      className="fixed inset-0 z-[80] flex items-center justify-center p-4 bg-background/80 backdrop-blur-2xl"
      role="dialog"
      aria-modal="true"
      aria-label="FinTrack App Lock"
    >
      <GlassCard variant="elevated" refract className="w-full max-w-sm p-6 text-center space-y-5">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-primary/15 text-primary">
          <Lock className="h-7 w-7" />
        </div>
        <div>
          <h2 className="text-xl font-extrabold">FinTrack Locked</h2>
          <p className="text-xs text-muted-foreground mt-1">Enter your PIN or use biometrics to continue</p>
        </div>

        <GlassInput
          type="password"
          inputMode="numeric"
          maxLength={8}
          placeholder="Enter PIN"
          value={pinInput}
          onChange={(e) => setPinInput(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && verifyPin()}
          className="text-center text-lg tracking-[0.4em]"
          aria-label="App lock PIN"
        />

        {error && <p className="text-xs text-rose-500 font-semibold">{error}</p>}

        <div className="flex flex-col gap-2">
          <GlassButton className="w-full" onClick={verifyPin} disabled={!pinInput}>
            <ShieldCheck className="h-4 w-4" /> Unlock
          </GlassButton>
          {biometricConfigured && (
            <GlassButton variant="glass" className="w-full" onClick={unlockBiometric}>
              <Fingerprint className="h-4 w-4" /> Unlock with Biometrics
            </GlassButton>
          )}
        </div>
      </GlassCard>
    </div>
  );
}
