import { useRef, useState } from 'react';
import {
  Sparkles,
  Sun,
  RotateCcw,
  Download,
  Upload,
  Check,
  Smartphone,
  Info,
  Compass,
  Volume2,
  Eye,
  FileSpreadsheet
} from 'lucide-react';
import { supportsSvgBackdropFilter } from '@/lib/glass';
import { useUIStore } from '@/store/useAppStore';
import { resolveEffectivePreferences, usePreferencesStore } from '@/store/usePreferencesStore';
import type {
  AccentColor,
  DynamicBgMode,
  GlassCornerRadius,
  GlassLightSource,
  GlassPreset,
  MotionMode,
  PerformanceMode,
  ThemePreference,
  WallpaperId
} from '@/types/api';
import { GlassCard, GlassButton, GlassSelect } from './glass';
import { cn } from '@/lib/utils';

const ACCENTS: { id: AccentColor; label: string; color: string }[] = [
  { id: 'indigo', label: 'Indigo', color: '#4F46E5' },
  { id: 'emerald', label: 'Emerald', color: '#10B981' },
  { id: 'rose', label: 'Rose', color: '#E11D48' },
  { id: 'amber', label: 'Amber', color: '#D97706' },
  { id: 'cyan', label: 'Cyan', color: '#0891B2' },
  { id: 'violet', label: 'Violet', color: '#7C3AED' }
];

const WALLPAPERS: { id: WallpaperId; label: string; gradient: string }[] = [
  { id: 'aurora', label: 'Aurora', gradient: 'from-cyan-400 via-teal-400 to-indigo-500' },
  { id: 'sunset', label: 'Sunset', gradient: 'from-rose-400 via-amber-400 to-violet-500' },
  { id: 'ocean', label: 'Ocean', gradient: 'from-sky-400 via-cyan-500 to-blue-600' },
  { id: 'forest', label: 'Forest', gradient: 'from-emerald-400 via-teal-500 to-lime-500' },
  { id: 'midnight', label: 'Midnight', gradient: 'from-indigo-700 via-violet-600 to-slate-800' },
  { id: 'prism', label: 'Prism', gradient: 'from-fuchsia-400 via-amber-300 to-cyan-400' }
];

const PRESETS: { id: Exclude<GlassPreset, 'custom'>; label: string }[] = [
  { id: 'subtle', label: 'Subtle' },
  { id: 'balanced', label: 'Balanced' },
  { id: 'crystal', label: 'Crystal' },
  { id: 'frosted', label: 'Frosted' }
];

export function LiquidGlassSettingsPanel({ searchQuery = '' }: { searchQuery?: string }) {
  const pushToast = useUIStore((s) => s.pushToast);
  const {
    prefs,
    deviceOverrideEnabled,
    deviceOverride,
    syncing,
    updatePrefs,
    applyPreset,
    setDeviceOverride,
    resetDefaults,
    exportJson,
    importJson,
    saveToServer
  } = usePreferencesStore();

  const eff = resolveEffectivePreferences(prefs, deviceOverrideEnabled, deviceOverride);
  const svgSupported = supportsSvgBackdropFilter();
  const fileRef = useRef<HTMLInputElement>(null);
  const [importText, setImportText] = useState('');
  const [showImportBox, setShowImportBox] = useState(false);

  const q = searchQuery.trim().toLowerCase();
  const match = (...keywords: string[]) =>
    !q || keywords.some((k) => k.toLowerCase().includes(q));

  const handleExport = () => {
    const json = exportJson();
    const blob = new Blob([json], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `fintrack-liquidglass-${eff.preset}.json`;
    a.click();
    URL.revokeObjectURL(url);
    pushToast({ title: 'Liquid Glass theme exported', variant: 'success' });
  };

  const handleSaveCloud = async () => {
    await saveToServer();
    pushToast({ title: 'Preferences saved to your account', variant: 'success' });
  };

  const activeWallpaper = WALLPAPERS.find((w) => w.id === eff.wallpaper) || WALLPAPERS[0];

  return (
    <div className="space-y-5">
      {/* Live Sticky Preview Card */}
      <div className="sticky top-16 z-20 rounded-2xl overflow-hidden border border-border/60 shadow-lg">
        <div
          className={cn(
            'relative p-4 sm:p-5 transition-all',
            eff.dynamicBgMode === 'off'
              ? 'bg-muted'
              : `bg-gradient-to-br ${activeWallpaper.gradient}`
          )}
        >
          <GlassCard refract interactive={false} className="p-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <span className="inline-flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-primary">
                  <Sparkles className="h-3.5 w-3.5" /> Live Appearance Preview ({eff.preset})
                </span>
                <p className="mt-1 text-xl font-extrabold tabular-nums">₹1,42,850.00</p>
                <p className="text-xs text-muted-foreground">
                  Blur {eff.blurIntensity}px · Opacity {Math.round(eff.opacity * 100)}% · Radius {eff.cornerRadius}
                </p>
              </div>
              <GlassButton size="sm" variant="primary" onClick={handleSaveCloud} disabled={syncing}>
                <Check className="h-3.5 w-3.5" /> {syncing ? 'Saving...' : 'Sync Cloud'}
              </GlassButton>
            </div>
          </GlassCard>
        </div>
      </div>

      {/* Capability Diagnostics Banner */}
      <div className="flex items-start gap-2.5 rounded-xl bg-muted/55 px-3.5 py-2.5 text-xs">
        <Info className="h-4 w-4 text-primary shrink-0 mt-0.5" />
        <div className="space-y-0.5">
          <p className="font-semibold">
            {svgSupported
              ? 'Optical edge refraction enabled for this browser.'
              : 'Standard glass blur active for Safari and Firefox.'}
          </p>
          <p className="text-muted-foreground">
            Your visual theme, contrast, and performance settings apply smoothly across FinTrack.
          </p>
        </div>
      </div>

      {/* Master Toggle & Presets */}
      {match('master', 'preset', 'liquid glass', 'subtle', 'balanced', 'crystal', 'frosted') && (
        <div className="space-y-3 rounded-2xl border border-border/50 bg-card/40 p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-sm font-bold">Liquid Glass Surface Material</p>
              <p className="text-xs text-muted-foreground">Turn off for flat, opaque solid cards everywhere</p>
            </div>
            <label className="inline-flex items-center gap-2 cursor-pointer font-bold text-sm">
              <input
                type="checkbox"
                aria-label="Enable Liquid Glass"
                checked={eff.liquidGlassEnabled}
                onChange={(e) => updatePrefs({ liquidGlassEnabled: e.target.checked }, false)}
                className="h-5 w-5 accent-primary"
              />
              {eff.liquidGlassEnabled ? 'On' : 'Off'}
            </label>
          </div>

          <div>
            <p className="text-xs font-semibold text-muted-foreground mb-2">Presets</p>
            <div className="grid grid-cols-2 sm:grid-cols-5 gap-2">
              {PRESETS.map((p) => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => applyPreset(p.id)}
                  className={cn(
                    'min-h-[44px] rounded-xl px-3 text-xs font-bold border transition-all',
                    eff.preset === p.id
                      ? 'bg-primary text-primary-foreground border-primary shadow-sm'
                      : 'bg-card/60 border-border/60 hover:bg-muted/60'
                  )}
                >
                  {p.label}
                </button>
              ))}
              <div
                className={cn(
                  'min-h-[44px] flex items-center justify-center rounded-xl px-3 text-xs font-bold border',
                  eff.preset === 'custom'
                    ? 'bg-primary/15 text-primary border-primary/50'
                    : 'bg-muted/30 text-muted-foreground border-border/40'
                )}
              >
                Custom
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Sliders: Blur, Opacity, Refraction, Saturation, Brightness, Specular */}
      {match('blur', 'opacity', 'transparency', 'refraction', 'saturation', 'brightness', 'specular', 'edge') && (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 rounded-2xl border border-border/50 bg-card/40 p-4">
          <SliderControl
            label="Blur Intensity"
            valueText={`${eff.blurIntensity}px`}
            min={0}
            max={60}
            step={1}
            value={eff.blurIntensity}
            disabled={!eff.liquidGlassEnabled}
            onChange={(v) => updatePrefs({ blurIntensity: v })}
          />
          <SliderControl
            label="Glass Opacity"
            valueText={`${Math.round(eff.opacity * 100)}%`}
            min={0.1}
            max={0.95}
            step={0.02}
            value={eff.opacity}
            disabled={!eff.liquidGlassEnabled}
            onChange={(v) => updatePrefs({ opacity: v })}
          />
          <div>
            <SliderControl
              label="Refraction Strength"
              valueText={svgSupported ? `${eff.refractionStrength}` : 'Unsupported'}
              min={0}
              max={45}
              step={1}
              value={eff.refractionStrength}
              disabled={!eff.liquidGlassEnabled || !svgSupported}
              onChange={(v) => updatePrefs({ refractionStrength: v })}
            />
            {!svgSupported && (
              <p className="mt-1 text-[11px] text-amber-600 dark:text-amber-400">
                SVG backdrop refraction requires Chromium; Safari/Firefox fall back to blur.
              </p>
            )}
          </div>
          <SliderControl
            label="Color Saturation"
            valueText={`${eff.saturation}%`}
            min={100}
            max={240}
            step={5}
            value={eff.saturation}
            disabled={!eff.liquidGlassEnabled}
            onChange={(v) => updatePrefs({ saturation: v })}
          />
          <SliderControl
            label="Brightness Boost"
            valueText={`${eff.brightness.toFixed(2)}x`}
            min={0.8}
            max={1.3}
            step={0.02}
            value={eff.brightness}
            disabled={!eff.liquidGlassEnabled}
            onChange={(v) => updatePrefs({ brightness: v })}
          />
          <SliderControl
            label="Edge Specular Highlight"
            valueText={`${Math.round(eff.specularIntensity * 100)}%`}
            min={0}
            max={1}
            step={0.05}
            value={eff.specularIntensity}
            disabled={!eff.liquidGlassEnabled}
            onChange={(v) => updatePrefs({ specularIntensity: v })}
          />
        </div>
      )}

      {/* Light Source & Noise & Dynamic Background & Wallpaper */}
      {match('light', 'angle', 'noise', 'wallpaper', 'background', 'accent', 'theme', 'radius', 'corner') && (
        <div className="space-y-4 rounded-2xl border border-border/50 bg-card/40 p-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="text-xs font-semibold text-muted-foreground flex items-center gap-1">
                <Compass className="h-3.5 w-3.5" /> Light Source
              </label>
              <GlassSelect
                value={eff.lightSourceMode}
                onChange={(e) => updatePrefs({ lightSourceMode: e.target.value as GlassLightSource }, false)}
                className="mt-1"
              >
                <option value="pointer">Follow Pointer</option>
                <option value="tilt">Follow Device Tilt</option>
                <option value="fixed">Fixed Angle Dial</option>
              </GlassSelect>
            </div>

            {eff.lightSourceMode === 'fixed' && (
              <div className="flex items-center gap-3">
                <div
                  aria-hidden="true"
                  className="relative h-12 w-12 shrink-0 rounded-full border-2 border-primary/50 bg-card/70"
                >
                  <div
                    className="absolute inset-0 flex items-start justify-center"
                    style={{ transform: `rotate(${eff.fixedLightAngle}deg)` }}
                  >
                    <span className="mt-1 h-2.5 w-2.5 rounded-full bg-primary" />
                  </div>
                </div>
                <SliderControl
                  label="Angle Dial"
                  valueText={`${eff.fixedLightAngle}°`}
                  min={0}
                  max={360}
                  step={5}
                  value={eff.fixedLightAngle}
                  onChange={(v) => updatePrefs({ fixedLightAngle: v }, false)}
                />
              </div>
            )}

            <div>
              <label className="text-xs font-semibold text-muted-foreground flex items-center gap-1">
                <Sun className="h-3.5 w-3.5" /> Theme
              </label>
              <GlassSelect
                value={eff.theme}
                onChange={(e) => updatePrefs({ theme: e.target.value as ThemePreference }, false)}
                className="mt-1"
              >
                <option value="system">System Aware</option>
                <option value="light">Light Glass</option>
                <option value="dark">Dark Glass</option>
                <option value="amoled">AMOLED Black</option>
              </GlassSelect>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Dynamic Background</label>
              <GlassSelect
                value={eff.dynamicBgMode}
                onChange={(e) => updatePrefs({ dynamicBgMode: e.target.value as DynamicBgMode }, false)}
                className="mt-1"
              >
                <option value="budget_reactive">Reacts to Budget Status</option>
                <option value="animated">Animated Mesh</option>
                <option value="static">Static Gradient</option>
                <option value="off">Off (Plain Surface)</option>
              </GlassSelect>
            </div>

            <div>
              <label className="text-xs font-semibold text-muted-foreground">Corner Radius</label>
              <div className="mt-1 grid grid-cols-3 gap-1.5">
                {(['sharp', 'rounded', 'pill'] as GlassCornerRadius[]).map((r) => (
                  <button
                    key={r}
                    type="button"
                    onClick={() => updatePrefs({ cornerRadius: r }, false)}
                    className={cn(
                      'min-h-[42px] rounded-xl border text-xs font-bold capitalize',
                      eff.cornerRadius === r ? 'bg-primary text-primary-foreground border-primary' : 'bg-card/60 border-border/60'
                    )}
                  >
                    {r}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <label className="text-xs font-semibold text-muted-foreground">Accent Color</label>
              <div className="mt-2 flex flex-wrap gap-2">
                {ACCENTS.map((a) => (
                  <button
                    key={a.id}
                    type="button"
                    aria-label={`Accent ${a.label}`}
                    onClick={() => updatePrefs({ accentColor: a.id }, false)}
                    className={cn(
                      'h-8 w-8 rounded-full border-2 transition-transform',
                      eff.accentColor === a.id ? 'scale-110 border-foreground' : 'border-transparent'
                    )}
                    style={{ backgroundColor: a.color }}
                  />
                ))}
              </div>
            </div>
          </div>

          <div>
            <p className="text-xs font-semibold text-muted-foreground mb-2">Wallpaper Palette</p>
            <div className="grid grid-cols-3 sm:grid-cols-6 gap-2">
              {WALLPAPERS.map((w) => (
                <button
                  key={w.id}
                  type="button"
                  onClick={() => updatePrefs({ wallpaper: w.id }, false)}
                  className={cn(
                    'min-h-[44px] rounded-xl p-1.5 border text-left transition-all',
                    eff.wallpaper === w.id ? 'border-foreground ring-2 ring-primary/40' : 'border-border/50'
                  )}
                >
                  <div className={cn('h-5 w-full rounded-md bg-gradient-to-r', w.gradient)} />
                  <span className="mt-1 block text-[11px] font-bold">{w.label}</span>
                </button>
              ))}
            </div>
          </div>

          <label className="inline-flex items-center gap-2 text-xs font-semibold cursor-pointer min-h-[40px]">
            <input
              type="checkbox"
              checked={eff.noiseEnabled}
              onChange={(e) => updatePrefs({ noiseEnabled: e.target.checked })}
              className="h-4 w-4 accent-primary"
            />
            Optical glass grain noise texture
          </label>
        </div>
      )}

      {/* Motion, Performance, Haptics, Accessibility & Reports */}
      {match('motion', 'performance', 'lite', 'haptic', 'accessibility', 'contrast', 'larger text', 'report', 'device') && (
        <div className="space-y-4 rounded-2xl border border-border/50 bg-card/40 p-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Motion Level</label>
              <GlassSelect
                value={eff.motionMode}
                onChange={(e) => updatePrefs({ motionMode: e.target.value as MotionMode }, false)}
                className="mt-1"
              >
                <option value="full">Full Spring Physics</option>
                <option value="reduced">Reduced Motion</option>
                <option value="off">Motion Off</option>
              </GlassSelect>
            </div>
            <div>
              <label className="text-xs font-semibold text-muted-foreground">Performance Mode</label>
              <GlassSelect
                value={eff.performanceMode}
                onChange={(e) => updatePrefs({ performanceMode: e.target.value as PerformanceMode }, false)}
                className="mt-1"
              >
                <option value="auto">Auto (Device-Aware)</option>
                <option value="high">High Quality (Full Refraction)</option>
                <option value="lite">Lite (Low-End 60fps)</option>
              </GlassSelect>
            </div>
            <div className="flex flex-col justify-end gap-2">
              <label className="inline-flex items-center gap-2 text-xs font-semibold cursor-pointer min-h-[40px]">
                <input
                  type="checkbox"
                  checked={eff.hapticsEnabled}
                  onChange={(e) => updatePrefs({ hapticsEnabled: e.target.checked }, false)}
                  className="h-4 w-4 accent-primary"
                />
                <Volume2 className="h-3.5 w-3.5 text-primary" /> Mobile Haptics
              </label>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-1">
            <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer min-h-[40px]">
              <input
                type="checkbox"
                checked={eff.reduceTransparency}
                onChange={(e) => updatePrefs({ reduceTransparency: e.target.checked }, false)}
                className="h-4 w-4 accent-primary"
              />
              <Eye className="h-3.5 w-3.5 text-primary" /> Reduce Transparency (Solid Surfaces)
            </label>
            <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer min-h-[40px]">
              <input
                type="checkbox"
                checked={eff.highContrast}
                onChange={(e) => updatePrefs({ highContrast: e.target.checked }, false)}
                className="h-4 w-4 accent-primary"
              />
              Increase Border &amp; Text Contrast
            </label>
            <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer min-h-[40px]">
              <input
                type="checkbox"
                checked={eff.largerText}
                onChange={(e) => updatePrefs({ largerText: e.target.checked }, false)}
                className="h-4 w-4 accent-primary"
              />
              Larger Readable Text Scale
            </label>
            <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer min-h-[40px]">
              <input
                type="checkbox"
                checked={eff.applyToReports}
                onChange={(e) => updatePrefs({ applyToReports: e.target.checked }, false)}
                className="h-4 w-4 accent-primary"
              />
              <FileSpreadsheet className="h-3.5 w-3.5 text-primary" /> Apply Glass to Reports (off = Paper View)
            </label>
          </div>

          <div className="rounded-xl bg-muted/40 p-3 flex flex-wrap items-center justify-between gap-2">
            <label className="flex items-center gap-2 text-xs font-bold cursor-pointer">
              <input
                type="checkbox"
                checked={deviceOverrideEnabled}
                onChange={(e) => setDeviceOverride(e.target.checked)}
                className="h-4 w-4 accent-primary"
              />
              <Smartphone className="h-3.5 w-3.5 text-primary" /> Per-Device Override (local to this browser/device)
            </label>
            {deviceOverrideEnabled && (
              <span className="text-[11px] font-semibold text-primary">Device-local changes won&apos;t overwrite cloud defaults</span>
            )}
          </div>
        </div>
      )}

      {/* Footer Actions: Reset, Export JSON, Import JSON, Save */}
      <div className="flex flex-wrap items-center gap-2.5">
        <GlassButton size="sm" onClick={handleSaveCloud} disabled={syncing}>
          <Check className="h-3.5 w-3.5" /> Save Preferences
        </GlassButton>
        <GlassButton
          size="sm"
          variant="outline"
          onClick={() => {
            resetDefaults();
            pushToast({ title: 'Reset Liquid Glass to Balanced defaults', variant: 'default' });
          }}
        >
          <RotateCcw className="h-3.5 w-3.5" /> Reset Default
        </GlassButton>
        <GlassButton size="sm" variant="outline" onClick={handleExport}>
          <Download className="h-3.5 w-3.5" /> Export Theme JSON
        </GlassButton>
        <GlassButton size="sm" variant="outline" onClick={() => setShowImportBox((v) => !v)}>
          <Upload className="h-3.5 w-3.5" /> Import Theme JSON
        </GlassButton>
        <input
          ref={fileRef}
          type="file"
          accept=".json,application/json"
          className="hidden"
          onChange={async (e) => {
            const f = e.target.files?.[0];
            if (!f) return;
            const txt = await f.text();
            if (importJson(txt)) {
              pushToast({ title: 'Imported Liquid Glass theme!', variant: 'success' });
            } else {
              pushToast({ title: 'Invalid theme JSON file', variant: 'error' });
            }
          }}
        />
      </div>

      {showImportBox && (
        <div className="rounded-2xl border border-border/60 bg-card/50 p-3 space-y-2">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold">Paste theme JSON or pick a file</span>
            <GlassButton size="sm" variant="secondary" onClick={() => fileRef.current?.click()}>
              Choose .json file
            </GlassButton>
          </div>
          <textarea
            rows={3}
            value={importText}
            onChange={(e) => setImportText(e.target.value)}
            placeholder='{"preset":"crystal","blurIntensity":36,...}'
            className="w-full rounded-xl border border-border/60 bg-background/60 p-2.5 text-xs font-mono"
          />
          <GlassButton
            size="sm"
            onClick={() => {
              if (importJson(importText)) {
                setShowImportBox(false);
                setImportText('');
                pushToast({ title: 'Applied imported theme JSON', variant: 'success' });
              } else {
                pushToast({ title: 'Invalid JSON payload', variant: 'error' });
              }
            }}
          >
            Apply JSON
          </GlassButton>
        </div>
      )}
    </div>
  );
}

function SliderControl({
  label,
  valueText,
  min,
  max,
  step,
  value,
  disabled = false,
  onChange
}: {
  label: string;
  valueText: string;
  min: number;
  max: number;
  step: number;
  value: number;
  disabled?: boolean;
  onChange: (v: number) => void;
}) {
  return (
    <label className={cn('block space-y-1.5', disabled && 'opacity-55')}>
      <div className="flex items-center justify-between text-xs">
        <span className="font-semibold text-foreground">{label}</span>
        <span className="font-bold tabular-nums text-primary">{valueText}</span>
      </div>
      <input
        type="range"
        min={min}
        max={max}
        step={step}
        value={value}
        disabled={disabled}
        onChange={(e) => onChange(Number(e.target.value))}
        className="w-full h-8 accent-primary cursor-pointer touch-pan-y"
      />
    </label>
  );
}
