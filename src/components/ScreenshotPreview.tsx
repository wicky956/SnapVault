import React, { useState } from 'react';
import {
  Calendar,
  CheckSquare,
  FileText,
  MapPin,
  Plane,
  Receipt,
  ShoppingBag,
} from 'lucide-react';
import type { ScreenshotItem } from '../types';

interface Props {
  shot: ScreenshotItem;
  size?: 'card' | 'detail' | 'thumb';
}

/**
 * Renders either the user's real uploaded screenshot image (with fallback)
 * or an authentic, crisp mobile-screen visual mockup matching the screenshot's exact OCR & fields.
 */
export const ScreenshotPreview: React.FC<Props> = ({ shot, size = 'card' }) => {
  const [imgFailed, setImgFailed] = useState(false);

  if (shot.localImageDataUrl && !imgFailed) {
    return (
      <div
        className={`relative w-full overflow-hidden bg-slate-100 ${
          size === 'detail'
            ? 'aspect-[9/14] max-h-[460px] rounded-lg border border-slate-200'
            : size === 'thumb'
              ? 'w-16 h-20 rounded-md border border-slate-200 shrink-0'
              : 'aspect-[16/11] rounded-t-xl border-b border-slate-100'
        }`}
      >
        <img
          src={shot.localImageDataUrl}
          alt={shot.title}
          referrerPolicy="no-referrer"
          onError={() => setImgFailed(true)}
          className="w-full h-full object-cover object-top"
        />
      </div>
    );
  }

  if (size === 'thumb') {
    return (
      <div className="w-16 h-20 rounded-md border border-slate-200 bg-slate-50 flex flex-col items-center justify-center p-1.5 text-center shrink-0">
        <CategoryGlyph category={shot.category} className="w-4 h-4 text-slate-600 mb-1" />
        <span className="text-[10px] font-medium text-slate-700 leading-tight line-clamp-2">
          {shot.fields.route || shot.fields.total || shot.fields.price || shot.category}
        </span>
      </div>
    );
  }

  const isDetail = size === 'detail';
  const containerClass = isDetail
    ? 'w-full rounded-xl border border-slate-200 bg-[#0F172A] p-3 text-left select-none'
    : 'w-full aspect-[16/11] rounded-t-xl border-b border-slate-200/80 bg-slate-100/90 p-3 flex items-center justify-center overflow-hidden select-none';

  return (
    <div className={containerClass}>
      <div
        className={`w-full bg-white rounded-lg border border-slate-200/90 overflow-hidden shadow-xs ${
          isDetail ? 'min-h-[340px] flex flex-col' : 'h-full flex flex-col'
        }`}
      >
        {/* Minimal smartphone status bar */}
        <div className="flex items-center justify-between px-3 py-1.5 bg-slate-50 border-b border-slate-100 text-[10px] font-mono text-slate-500">
          <span>9:41</span>
          <span className="truncate max-w-[140px] font-sans font-medium text-slate-600">
            {shot.sourceLabel}
          </span>
          <span className="tabular-nums">5G · 84%</span>
        </div>

        {/* Category-authentic mobile screen body */}
        <div className={`flex-1 p-3 flex flex-col justify-between ${isDetail ? 'gap-4 p-4' : 'gap-2'}`}>
          {shot.category === 'Flight' && (
            <>
              <div className="flex items-center justify-between">
                <span className="text-[10px] font-semibold tracking-wider uppercase text-slate-400">
                  Boarding Pass
                </span>
                <span className="font-mono text-xs font-semibold text-slate-900">
                  {shot.fields.flightNumber || 'JL001'}
                </span>
              </div>
              <div className="flex items-center justify-between py-1 border-y border-dashed border-slate-200">
                <div>
                  <div className="text-lg font-bold tracking-tight text-slate-900 font-mono">
                    {(shot.fields.route || 'SFO → HND').split(/→|->/)[0]?.trim() || 'SFO'}
                  </div>
                  <div className="text-[10px] text-slate-500">Depart {shot.fields.time || '1:20 PM'}</div>
                </div>
                <Plane className="w-4 h-4 text-sky-600 shrink-0" />
                <div className="text-right">
                  <div className="text-lg font-bold tracking-tight text-slate-900 font-mono">
                    {(shot.fields.route || 'SFO → HND').split(/→|->/)[1]?.trim() || 'HND'}
                  </div>
                  <div className="text-[10px] text-slate-500">{shot.fields.date || 'Jun 19'}</div>
                </div>
              </div>
              <div className="grid grid-cols-3 gap-2 text-[11px] font-mono">
                <div>
                  <div className="text-[9px] text-slate-400 font-sans">Gate</div>
                  <div className="font-semibold text-slate-900">{shot.fields.gate || 'G94'}</div>
                </div>
                <div>
                  <div className="text-[9px] text-slate-400 font-sans">Seat</div>
                  <div className="font-semibold text-slate-900">{shot.fields.seat || '14A'}</div>
                </div>
                <div className="text-right">
                  <div className="text-[9px] text-slate-400 font-sans">Group</div>
                  <div className="font-semibold text-slate-900">2</div>
                </div>
              </div>
              {isDetail && (
                <div className="pt-2 border-t border-slate-100 flex items-center gap-0.5 h-8 opacity-75">
                  {Array.from({ length: 34 }).map((_, i) => (
                    <div
                      key={i}
                      className="h-full bg-slate-900"
                      style={{ width: i % 3 === 0 ? '3px' : '1.5px', opacity: i % 5 === 0 ? 0.35 : 1 }}
                    />
                  ))}
                </div>
              )}
            </>
          )}

          {shot.category === 'Place' && (
            <>
              <div className="rounded-md bg-slate-100 border border-slate-200/70 p-2.5 flex items-center justify-between">
                <div className="flex items-center gap-2 min-w-0">
                  <MapPin className="w-4 h-4 text-sky-600 shrink-0" />
                  <div className="min-w-0">
                    <div className="text-xs font-semibold text-slate-900 truncate">
                      {shot.fields.name || shot.title}
                    </div>
                    <div className="text-[10px] text-slate-500 truncate">
                      {shot.fields.address || 'Saved location'}
                    </div>
                  </div>
                </div>
                <span className="font-mono text-[11px] font-semibold text-slate-700 shrink-0">
                  4.6 ★
                </span>
              </div>
              <div className="space-y-1">
                <div className="text-[11px] text-slate-600 truncate">
                  {shot.fields.hours || 'Open daily'}
                </div>
                {isDetail && (
                  <p className="text-xs text-slate-500 leading-relaxed whitespace-pre-line">
                    {shot.ocrText}
                  </p>
                )}
              </div>
            </>
          )}

          {shot.category === 'Product' && (
            <>
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <div className="text-[10px] text-slate-500">{shot.fields.shop || 'Online Store'}</div>
                  <div className="text-xs font-semibold text-slate-900 line-clamp-2 mt-0.5">
                    {shot.fields.name || shot.title}
                  </div>
                </div>
                <ShoppingBag className="w-4 h-4 text-slate-400 shrink-0" />
              </div>
              <div className="flex items-baseline justify-between pt-1.5 border-t border-slate-100">
                <span className="font-mono text-base font-bold text-slate-900 tabular-nums">
                  {shot.fields.price || '$0.00'}
                </span>
                <span className="text-[10px] font-medium text-emerald-700">In Stock</span>
              </div>
              {isDetail && (
                <p className="text-xs text-slate-500 leading-relaxed whitespace-pre-line pt-2 border-t border-slate-100">
                  {shot.ocrText}
                </p>
              )}
            </>
          )}

          {shot.category === 'Event' && (
            <>
              <div className="flex items-center justify-between text-[10px] font-medium text-sky-700">
                <span>{shot.fields.date || 'Upcoming Date'}</span>
                <span className="font-mono">{shot.fields.time || ''}</span>
              </div>
              <div>
                <div className="text-xs font-semibold text-slate-900 line-clamp-2">
                  {shot.fields.name || shot.title}
                </div>
                <div className="text-[10px] text-slate-500 mt-1 truncate">
                  {shot.fields.place || 'Venue details in screenshot'}
                </div>
              </div>
              {isDetail && (
                <p className="text-xs text-slate-500 leading-relaxed whitespace-pre-line pt-2 border-t border-slate-100">
                  {shot.ocrText}
                </p>
              )}
            </>
          )}

          {shot.category === 'Task' && (
            <>
              <div className="flex items-center justify-between text-[10px] text-slate-500">
                <span className="font-semibold text-slate-800">
                  {shot.fields.requester || 'Team Message'}
                </span>
                <span>{shot.fields.dueDate || 'Due soon'}</span>
              </div>
              <div className="bg-slate-50 border border-slate-200/80 rounded-md p-2 text-[11px] text-slate-700 leading-snug line-clamp-2">
                {shot.ocrText.split('\n').slice(1).join(' ') || shot.title}
              </div>
              {isDetail && (
                <p className="text-xs text-slate-500 leading-relaxed whitespace-pre-line">
                  {shot.ocrText}
                </p>
              )}
            </>
          )}

          {shot.category === 'Receipt' && (
            <>
              <div className="text-center border-b border-dashed border-slate-200 pb-1.5">
                <div className="text-[11px] font-semibold tracking-wide text-slate-900 truncate">
                  {shot.fields.shop || shot.title}
                </div>
                <div className="text-[10px] font-mono text-slate-500">
                  {shot.fields.date || 'Receipt'}
                </div>
              </div>
              <div className="flex items-baseline justify-between pt-1">
                <span className="text-[10px] text-slate-500">Total Paid</span>
                <span className="font-mono text-base font-bold text-slate-900 tabular-nums">
                  {shot.fields.total || shot.fields.price || '$0.00'}
                </span>
              </div>
              {isDetail && (
                <pre className="text-[11px] font-mono text-slate-600 bg-slate-50 p-2.5 rounded-md border border-slate-100 whitespace-pre-wrap leading-relaxed">
                  {shot.ocrText}
                </pre>
              )}
            </>
          )}

          {shot.category === 'Other' && (
            <>
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-slate-900 line-clamp-2">
                  {shot.title}
                </span>
                <FileText className="w-4 h-4 text-slate-400 shrink-0" />
              </div>
              <p className="text-[11px] text-slate-600 line-clamp-3 leading-snug">
                {shot.ocrText}
              </p>
            </>
          )}
        </div>
      </div>
    </div>
  );
};

export const CategoryGlyph: React.FC<{ category: ScreenshotItem['category']; className?: string }> = ({
  category,
  className = 'w-4 h-4',
}) => {
  switch (category) {
    case 'Place':
      return <MapPin className={className} />;
    case 'Product':
      return <ShoppingBag className={className} />;
    case 'Event':
      return <Calendar className={className} />;
    case 'Flight':
      return <Plane className={className} />;
    case 'Task':
      return <CheckSquare className={className} />;
    case 'Receipt':
      return <Receipt className={className} />;
    default:
      return <FileText className={className} />;
  }
};
