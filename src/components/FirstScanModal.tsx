import React, { useEffect, useState } from 'react';
import { ArrowRight, CheckCircle2, ShieldCheck, X } from 'lucide-react';
import type { ScreenshotItem } from '../types';

interface Props {
  open: boolean;
  screenshots: ScreenshotItem[];
  onClose: () => void;
  onOpenShot: (shot: ScreenshotItem) => void;
}

export const FirstScanModal: React.FC<Props> = ({ open, screenshots, onClose, onOpenShot }) => {
  const [scannedCount, setScannedCount] = useState(0);
  const activeShots = screenshots.filter((s) => !s.isTrashed);
  const total = activeShots.length;

  useEffect(() => {
    if (!open) return;
    setScannedCount(0);
    if (total === 0) return;

    const interval = setInterval(() => {
      setScannedCount((prev) => {
        if (prev >= total) {
          clearInterval(interval);
          return total;
        }
        return prev + 1;
      });
    }, 110);

    return () => clearInterval(interval);
  }, [open, total]);

  if (!open) return null;

  const done = scannedCount >= total;
  const visibleFound = activeShots.slice(0, Math.min(4, scannedCount));

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/45 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label="First Screenshot Scan"
    >
      <div className="w-full max-w-lg bg-white rounded-xl border border-slate-200 overflow-hidden shadow-xl">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
          <div>
            <h2 className="text-base font-semibold text-slate-900">
              {done ? 'First Scan Complete' : 'Scanning Screenshots Folder…'}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Reads only screenshots — never your camera roll photos.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close first scan"
            className="p-1.5 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-6 space-y-5">
          <div className="space-y-2">
            <div className="flex items-center justify-between text-xs">
              <span className="font-medium text-slate-700">
                {done ? 'Structured items ready for action' : 'Reading text & categorizing on-device'}
              </span>
              <span className="font-mono tabular-nums font-semibold text-slate-900">
                {scannedCount} / {total}
              </span>
            </div>
            <div className="w-full h-2 bg-slate-100 rounded-full overflow-hidden">
              <div
                className="h-full bg-slate-900 transition-all duration-150"
                style={{ width: `${total > 0 ? Math.round((scannedCount / total) * 100) : 100}%` }}
              />
            </div>
          </div>

          <div className="divide-y divide-slate-100 border border-slate-200 rounded-lg">
            {visibleFound.map((shot) => (
              <button
                key={shot.id}
                type="button"
                onClick={() => {
                  onClose();
                  onOpenShot(shot);
                }}
                className="w-full px-4 py-3 text-left flex items-center justify-between gap-3 hover:bg-slate-50 transition-colors"
              >
                <div className="min-w-0">
                  <div className="text-xs font-medium text-slate-900 truncate">{shot.title}</div>
                  <div className="text-[11px] text-slate-500 mt-0.5">
                    {shot.category} ·{' '}
                    {shot.fields.route ||
                      shot.fields.price ||
                      shot.fields.total ||
                      shot.fields.date ||
                      shot.fields.address ||
                      shot.sourceLabel}
                  </div>
                </div>
                <ArrowRight className="w-4 h-4 text-slate-400 shrink-0" />
              </button>
            ))}
          </div>

          <div className="flex items-center gap-2 text-xs text-slate-600">
            <ShieldCheck className="w-4 h-4 text-emerald-600 shrink-0" />
            <span>Card numbers, passwords, and OTP codes are scrubbed locally before AI steps.</span>
          </div>

          <div className="flex items-center justify-end gap-2 pt-1">
            <button
              type="button"
              onClick={onClose}
              className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors"
            >
              <CheckCircle2 className="w-3.5 h-3.5" />
              Explore Library
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
