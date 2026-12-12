import { useRef } from 'react';
import {
  ResponsiveContainer,
  PieChart,
  Pie,
  Cell,
  Tooltip,
  AreaChart,
  Area,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Legend
} from 'recharts';
import { Camera } from 'lucide-react';
import type { ReportChartPoint, ReportChartSeries } from '@/types/api';
import { formatCurrency } from '@/lib/utils';

/**
 * Exports the nearest Recharts SVG inside containerRef to a crisp PNG download.
 */
export function exportChartSvgToPng(container: HTMLElement | null, filename: string): boolean {
  if (!container) return false;
  const svg = container.querySelector('svg');
  if (!svg) return false;

  const serializer = new XMLSerializer();
  const svgStr = serializer.serializeToString(svg);
  const blob = new Blob([svgStr], { type: 'image/svg+xml;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const img = new Image();
  const rect = svg.getBoundingClientRect();
  const width = Math.max(640, Math.round(rect.width * 2));
  const height = Math.max(360, Math.round(rect.height * 2));

  img.onload = () => {
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (ctx) {
      ctx.fillStyle = '#ffffff';
      ctx.fillRect(0, 0, width, height);
      ctx.drawImage(img, 0, 0, width, height);
      const pngUrl = canvas.toDataURL('image/png');
      const a = document.createElement('a');
      a.href = pngUrl;
      a.download = `${filename}.png`;
      a.click();
    }
    URL.revokeObjectURL(url);
  };
  img.src = url;
  return true;
}

export function ReportChartRenderer({
  chart,
  currency,
  paperView,
  onDrillDown
}: {
  chart: ReportChartSeries;
  currency: string;
  paperView: boolean;
  onDrillDown?: (point: ReportChartPoint) => void;
}) {
  const containerRef = useRef<HTMLDivElement>(null);
  const tooltipStyle = paperView
    ? { backgroundColor: '#ffffff', border: '1px solid #e2e8f0', borderRadius: 10, color: '#0f172a', fontSize: 12 }
    : {
        backgroundColor: 'var(--glass-bg-elevated)',
        backdropFilter: 'blur(20px)',
        border: '1px solid var(--glass-rim-top)',
        borderRadius: 12,
        fontSize: 12
      };

  const axisColor = paperView ? '#475569' : 'hsl(var(--muted-foreground))';
  const gridColor = paperView ? '#e2e8f0' : 'hsl(var(--border) / 0.45)';

  if (!chart.points || chart.points.length === 0) {
    const safePoints = chart.points.map((p) => ({
    ...p,
    value: Number(p.value) || 0,
    secondaryValue: p.secondaryValue != null ? Number(p.secondaryValue) || 0 : null,
    targetValue: p.targetValue != null ? Number(p.targetValue) || 0 : null
  }));

  return (
      <div className="rounded-2xl border border-dashed border-border/60 p-6 text-center text-xs text-muted-foreground">
        No data points available for {chart.title}.
      </div>
    );
  }

  const safePoints = chart.points.map((p) => ({
    ...p,
    value: Number(p.value) || 0,
    secondaryValue: p.secondaryValue != null ? Number(p.secondaryValue) || 0 : null,
    targetValue: p.targetValue != null ? Number(p.targetValue) || 0 : null
  }));

  return (
    <div
      ref={containerRef}
      className={
        paperView
          ? 'rounded-xl border border-slate-200 bg-white p-4 text-slate-900'
          : 'rounded-2xl border border-border/50 bg-card/45 p-4'
      }
    >
      <div className="mb-3 flex items-center justify-between gap-2">
        <h4 className="text-sm font-bold">{chart.title}</h4>
        <button
          type="button"
          title="Export chart as PNG"
          onClick={() => exportChartSvgToPng(containerRef.current, chart.id)}
          className="inline-flex items-center gap-1 rounded-lg border border-border/60 px-2.5 py-1 text-[11px] font-semibold hover:bg-muted/50 print:hidden"
        >
          <Camera className="h-3.5 w-3.5" /> PNG
        </button>
      </div>

      {chart.chartType === 'GAUGE' ? (
        <div className="space-y-3 py-1">
          {chart.points.map((pt) => {
            const limit = Number(pt.targetValue || pt.secondaryValue || 1);
            const pct = limit > 0 ? Math.min(100, Math.round((Number(pt.value) / limit) * 100)) : 0;
            const safePoints = chart.points.map((p) => ({
    ...p,
    value: Number(p.value) || 0,
    secondaryValue: p.secondaryValue != null ? Number(p.secondaryValue) || 0 : null,
    targetValue: p.targetValue != null ? Number(p.targetValue) || 0 : null
  }));

  return (
              <button
                key={pt.label}
                type="button"
                onClick={() => onDrillDown?.(pt)}
                className="w-full text-left space-y-1 hover:opacity-90 transition-opacity"
              >
                <div className="flex justify-between text-xs font-semibold">
                  <span>{pt.label}</span>
                  <span className="tabular-nums">
                    {formatCurrency(Number(pt.value), currency)} / {formatCurrency(limit, currency)} ({pct}%)
                  </span>
                </div>
                <div className="h-3 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full rounded-full transition-all"
                    style={{ width: `${pct}%`, backgroundColor: pt.color || '#4F46E5' }}
                  />
                </div>
              </button>
            );
          })}
        </div>
      ) : chart.chartType === 'HEATMAP' ? (
        <div className="grid grid-cols-7 gap-2 py-2">
          {chart.points.map((pt) => {
            const max = Math.max(1, ...chart.points.map((p) => Number(p.value)));
            const intensity = Math.min(1, Number(pt.value) / max);
            const safePoints = chart.points.map((p) => ({
    ...p,
    value: Number(p.value) || 0,
    secondaryValue: p.secondaryValue != null ? Number(p.secondaryValue) || 0 : null,
    targetValue: p.targetValue != null ? Number(p.targetValue) || 0 : null
  }));

  return (
              <button
                key={pt.label}
                type="button"
                onClick={() => onDrillDown?.(pt)}
                className="rounded-xl p-2 text-center border border-border/40 transition-transform hover:scale-[1.03]"
                style={{
                  backgroundColor: `rgba(79, 70, 229, ${(0.12 + intensity * 0.72).toFixed(2)})`,
                  color: intensity > 0.55 ? '#ffffff' : 'inherit'
                }}
              >
                <span className="block text-[11px] font-bold">{pt.label}</span>
                <span className="block text-[10px] font-semibold tabular-nums mt-0.5">
                  {formatCurrency(Number(pt.value), currency)}
                </span>
              </button>
            );
          })}
        </div>
      ) : chart.chartType === 'DONUT' ? (
        <div className="w-full" style={{ height: 240 }}>
          <ResponsiveContainer width="100%" height={240}>
            <PieChart>
              <Pie
                data={safePoints}
                dataKey="value"
                nameKey="label"
                innerRadius={56}
                outerRadius={88}
                paddingAngle={3}
                onClick={(entry) => onDrillDown?.(entry as ReportChartPoint)}
              >
                {safePoints.map((pt, i) => (
                  <Cell key={pt.label + i} fill={pt.color || ['#4F46E5', '#10B981', '#F59E0B', '#F43F5E', '#0EA5E9'][i % 5]} />
                ))}
              </Pie>
              <Tooltip contentStyle={tooltipStyle} formatter={(v: number) => formatCurrency(Number(v) || 0, currency)} />
              <Legend wrapperStyle={{ fontSize: 11 }} />
            </PieChart>
          </ResponsiveContainer>
        </div>
      ) : chart.chartType === 'AREA' ? (
        <div className="w-full" style={{ height: 240 }}>
          <ResponsiveContainer width="100%" height={240}>
            <AreaChart data={safePoints}>
              <CartesianGrid strokeDasharray="3 3" stroke={gridColor} />
              <XAxis dataKey="label" stroke={axisColor} fontSize={11} />
              <YAxis stroke={axisColor} fontSize={11} />
              <Tooltip contentStyle={tooltipStyle} formatter={(v: number) => formatCurrency(Number(v) || 0, currency)} />
              <Area type="monotone" dataKey="value" name="Primary / Income" stroke="#10B981" fill="#10B981" fillOpacity={0.22} strokeWidth={2.5} />
              {safePoints.some((p) => p.secondaryValue != null) && (
                <Area type="monotone" dataKey="secondaryValue" name="Expense / Assets" stroke="#F43F5E" fill="#F43F5E" fillOpacity={0.18} strokeWidth={2} />
              )}
            </AreaChart>
          </ResponsiveContainer>
        </div>
      ) : (
        <div className="w-full" style={{ height: 240 }}>
          <ResponsiveContainer width="100%" height={240}>
            <BarChart data={safePoints} onClick={(e) => {
              const payload = (e as { activePayload?: { payload: ReportChartPoint }[] })?.activePayload?.[0]?.payload;
              if (payload) onDrillDown?.(payload);
            }}>
              <CartesianGrid strokeDasharray="3 3" stroke={gridColor} />
              <XAxis dataKey="label" stroke={axisColor} fontSize={11} />
              <YAxis stroke={axisColor} fontSize={11} />
              <Tooltip contentStyle={tooltipStyle} formatter={(v: number) => formatCurrency(Number(v) || 0, currency)} />
              <Bar dataKey="value" name="Actual / Amount" radius={[6, 6, 0, 0]}>
                {safePoints.map((pt, i) => (
                  <Cell key={pt.label + i} fill={pt.color || '#4F46E5'} />
                ))}
              </Bar>
              {safePoints.some((p) => p.secondaryValue != null) && (
                <Bar dataKey="secondaryValue" name="Comparison / Target" fill="#10B981" radius={[6, 6, 0, 0]} />
              )}
            </BarChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  );
}
