import { describe, it, expect } from 'vitest';
import { encryptNote, decryptNote } from '@/lib/crypto';
import { detectLiteMode } from '@/lib/glass';

describe('Phase 6 E2E Encryption & Performance Guardrails', () => {
  it('encrypts and decrypts private transaction notes via Web Crypto AES-GCM', async () => {
    const secret = 'my-strong-passphrase';
    const note = 'Private consultation receipt #42';
    const cipher = await encryptNote(note, secret);
    expect(cipher).not.toContain('Private consultation');

    const plain = await decryptNote(cipher, secret);
    expect(plain).toBe(note);
  });

  it('respects explicit Lite Mode settings', () => {
    expect(detectLiteMode('on')).toBe(true);
    expect(detectLiteMode('off')).toBe(false);
  });
});
