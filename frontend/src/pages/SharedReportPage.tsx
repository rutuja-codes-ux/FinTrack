import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Printer, ArrowLeft } from 'lucide-react';
import { api } from '@/lib/api';
import type { ReportResponse } from '@/types/api';
import { GlassSkeleton } from '@/components/glass';
import { ReportChartRenderer } from '@/components/ReportChartRenderer';
import { formatCurrency } from '@/lib/utils';

export function SharedReportPage() {
  const { token } = useParams<{ token: string }>();

  const { data, isLoading, isError } = useQuery({
    queryKey: ['shared-report', token],
    enabled: Boolean(token),
    queryFn: async () => (await api.get<ReportResponse>(`/reports/shared/${token}`)).data
  });

  if (isLoading) {
    return (
      <div className="max-w-4xl mx-auto p-6 space-y-4">
        <GlassSkeleton className="h-28 w-full" />
        <GlassSkeleton className="h-64 w-full" />
      </div>
    );
  }

  if (isError || !data) {
    return (
      <div className="max-w-xl mx-auto p-8 text-center space-y-3">
        <h1 className="text-xl font-extrabold">Shared Report Unavailable</h1>
        <p className="text-sm text-muted-foreground">This shareable read-only link has expired or does not exist.</p>
        <Link to="/" className="inline-flex items-center gap-1 text-xs font-bold text-primary hover:underline">
          <ArrowLeft className="h-3.5 w-3.5" /> Return to FinTrack
        </Link>
      </div>
    );
  }

  return (
    <div className="max-w-5xl mx-auto p-4 sm:p-8 space-y-6">
      <div className="flex justify-between items-center print:hidden">
        <span className="text-xs font-bold uppercase tracking-wider text-muted-foreground">
          Read-Only Shared Snapshot
        </span>
        <button
          type="button"
          onClick={() => window.print()}
          className="inline-flex items-center gap-1.5 rounded-xl bg-slate-900 text-white px-3 py-1.5 text-xs font-bold"
        >
          <Printer className="h-3.5 w-3.5" /> Print A4
        </button>
      </div>

      <div className="rounded-2xl bg-white text-slate-900 p-6 sm:p-10 shadow-xl border border-slate-200 space-y-6">
        <div className="border-b border-slate-200 pb-4 flex flex-col sm:flex-row sm:items-end justify-between gap-3">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-widest text-indigo-600">
              FinTrack Statement · {data.metadata.currency}
            </p>
            <h1 className="text-2xl font-extrabold">{data.metadata.title}</h1>
            <p className="text-sm text-slate-600">{data.metadata.subtitle}</p>
          </div>
          <div className="text-xs text-slate-600 sm:text-right">
            <p className="font-bold">{data.metadata.userName}</p>
            <p>{data.metadata.periodLabel}</p>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          {data.kpis.map((k) => (
            <div key={k.id} className="rounded-xl border border-slate-200 bg-slate-50 p-3.5">
              <p className="text-[11px] font-bold uppercase text-slate-500">{k.label}</p>
              <p className="mt-1 text-lg font-extrabold tabular-nums">{k.formattedValue}</p>
            </div>
          ))}
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {data.charts.map((c) => (
            <ReportChartRenderer key={c.id} chart={c} currency={data.metadata.currency} paperView />
          ))}
        </div>

        {data.topTransactions.length > 0 && (
          <div className="overflow-x-auto rounded-xl border border-slate-200">
            <table className="w-full text-xs text-left">
              <thead className="bg-slate-100">
                <tr>
                  <th className="px-3 py-2">Merchant</th>
                  <th className="px-3 py-2">Category</th>
                  <th className="px-3 py-2">Date</th>
                  <th className="px-3 py-2 text-right">Amount</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {data.topTransactions.map((tx) => (
                  <tr key={tx.id}>
                    <td className="px-3 py-2 font-semibold">{tx.merchant}</td>
                    <td className="px-3 py-2">{tx.categoryName}</td>
                    <td className="px-3 py-2">{tx.date}</td>
                    <td className="px-3 py-2 text-right font-bold tabular-nums">{formatCurrency(tx.amount, tx.currency)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
