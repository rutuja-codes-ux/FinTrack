import { describe, it, expect } from 'vitest';
import { parseReceiptText } from '@/lib/receiptOcr';

describe('Phase 3 Smart Receipt OCR Parser', () => {
  it('extracts merchant, grand total amount, and ISO/slash date from receipt text', () => {
    const sample = `
      THIRD WAVE COFFEE ROASTERS
      Indiranagar, Bengaluru
      Date: 10/12/2026
      Cold Brew        220.00
      Croissant        180.00
      Grand Total: ₹400.00
    `;
    const parsed = parseReceiptText(sample);
    expect(parsed.merchant).toContain('THIRD WAVE COFFEE');
    expect(parsed.amount).toBe(400);
    expect(parsed.date).toBe('2026-12-10');
  });
});
