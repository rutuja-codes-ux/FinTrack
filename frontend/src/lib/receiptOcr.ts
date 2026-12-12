export interface ReceiptScanResult {
  rawText: string;
  amount: number | null;
  merchant: string | null;
  date: string | null;
}

/**
 * Extracts total amount, merchant name, and date from receipt text using deterministic heuristics.
 */
export function parseReceiptText(rawText: string): ReceiptScanResult {
  const lines = rawText
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l.length > 1);

  const merchant =
    lines.find((l) => /[A-Za-z]{3,}/.test(l) && !/receipt|invoice|tax|gst|date|total/i.test(l)) || null;

  let amount: number | null = null;
  const totalMatch = rawText.match(/(?:grand\s*total|total|net\s*amount|amount\s*due|payable)[:\s₹$€£]*([0-9][0-9,]*\.[0-9]{1,2})/i);
  if (totalMatch) {
    amount = parseFloat(totalMatch[1].replace(/,/g, ''));
  } else {
    const allNums = [...rawText.matchAll(/(?:₹|rs\.?|inr|\$|€|£)?\s*([0-9][0-9,]*\.[0-9]{2})/gi)]
      .map((m) => parseFloat(m[1].replace(/,/g, '')))
      .filter((n) => Number.isFinite(n) && n > 0 && n < 10_000_000);
    if (allNums.length > 0) {
      amount = Math.max(...allNums);
    }
  }

  let date: string | null = null;
  const isoMatch = rawText.match(/(\d{4}-\d{2}-\d{2})/);
  const dmyMatch = rawText.match(/(\d{2})[/-](\d{2})[/-](\d{2,4})/);
  if (isoMatch) {
    date = isoMatch[1];
  } else if (dmyMatch) {
    const day = dmyMatch[1];
    const month = dmyMatch[2];
    const year = dmyMatch[3].length === 2 ? `20${dmyMatch[3]}` : dmyMatch[3];
    if (Number(month) <= 12 && Number(day) <= 31) {
      date = `${year}-${month}-${day}`;
    }
  }

  return { rawText, amount, merchant, date };
}

/**
 * Lazy-loads Tesseract.js client-side OCR to scan a receipt image in the browser.
 */
export async function scanReceiptImage(file: File): Promise<ReceiptScanResult> {
  const { createWorker } = await import('tesseract.js');
  const worker = await createWorker('eng');
  try {
    const { data } = await worker.recognize(file);
    return parseReceiptText(data.text || '');
  } finally {
    await worker.terminate();
  }
}
