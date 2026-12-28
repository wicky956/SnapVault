import React, { useMemo, useState } from 'react';
import {
  AlertCircle,
  ArrowRight,
  Loader2,
  Lock,
  Search as SearchIcon,
  Sparkles,
} from 'lucide-react';
import type { PlainWordSearchResult, ScreenshotItem, UserPlanState } from '../../types';
import { searchScreenshotsLocally } from '../../utils/screenshotLogic';
import { ScreenshotPreview } from '../ScreenshotPreview';

interface Props {
  screenshots: ScreenshotItem[];
  planState: UserPlanState;
  onSelectShot: (shot: ScreenshotItem) => void;
  onUsePlainWordSearch: () => void;
  onOpenUpgrade: () => void;
}

const SUGGESTIONS = [
  'Tokyo',
  'receipt',
  'What is my flight gate and seat?',
  'How much did I spend on receipts?',
  'What tasks are due this week?',
];

export const SearchView: React.FC<Props> = ({
  screenshots,
  planState,
  onSelectShot,
  onUsePlainWordSearch,
  onOpenUpgrade,
}) => {
  const [mode, setMode] = useState<'keyword' | 'natural'>('keyword');
  const [queryText, setQueryText] = useState('');
  const [aiLoading, setAiLoading] = useState(false);
  const [aiError, setAiError] = useState('');
  const [aiResult, setAiResult] = useState<PlainWordSearchResult | null>(null);

  const activeShots = useMemo(() => screenshots.filter((s) => !s.isTrashed), [screenshots]);
  const isPro = planState.plan === 'pro';
  const remainingPlainSearches = Math.max(0, 50 - planState.plainWordSearchesUsed);

  const localMatches = useMemo(
    () => searchScreenshotsLocally(activeShots, queryText),
    [activeShots, queryText],
  );

  const runNaturalSearch = async (overrideQuery?: string) => {
    const q = (overrideQuery ?? queryText).trim();
    if (!q) return;
    if (!isPro) {
      onOpenUpgrade();
      return;
    }
    if (remainingPlainSearches <= 0) {
      setAiError('Monthly plain-word search limit (50) reached.');
      return;
    }

    setAiLoading(true);
    setAiError('');
    try {
      const resp = await fetch('/api/search', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          query: q,
          items: activeShots.map((s) => ({
            id: s.id,
            title: s.title,
            category: s.category,
            fields: s.fields,
            ocrText: s.ocrText,
          })),
        }),
      });
      const data = await resp.json();
      if (!resp.ok) {
        throw new Error(data.error || 'Plain-word search failed.');
      }
      setAiResult({
        answer: data.answer,
        matches: data.matches || [],
      });
      onUsePlainWordSearch();
    } catch (err) {
      setAiError(err instanceof Error ? err.message : 'Unable to complete search.');
    } finally {
      setAiLoading(false);
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (mode === 'natural') {
      void runNaturalSearch();
    }
  };

  return (
    <div className="space-y-6">
      <div className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Search Your Screenshots</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Instant local OCR keyword search is unlimited. Ask questions in plain words with Pro.
            </p>
          </div>

          <div className="inline-flex items-center gap-1 p-1 bg-slate-100 rounded-lg self-start">
            <button
              type="button"
              onClick={() => {
                setMode('keyword');
                setAiError('');
              }}
              className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                mode === 'keyword'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              Keyword OCR (Free)
            </button>
            <button
              type="button"
              onClick={() => setMode('natural')}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                mode === 'natural'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              {!isPro && <Lock className="w-3 h-3 text-slate-400" />}
              Plain-Word AI
              {isPro && (
                <span className="font-mono tabular-nums text-[11px] text-slate-500">
                  ({remainingPlainSearches})
                </span>
              )}
            </button>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-col sm:flex-row gap-2.5">
          <div className="relative flex-1">
            <SearchIcon className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="search"
              aria-label="Search screenshots"
              value={queryText}
              onChange={(e) => setQueryText(e.target.value)}
              placeholder={
                mode === 'natural'
                  ? 'Ask in plain words, e.g. "How much did I spend on receipts?"'
                  : 'Type words found in any screenshot (e.g. ramen, JL001, $348)...'
              }
              className="w-full pl-10 pr-4 py-2.5 text-sm text-slate-900 bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:bg-white focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
            />
          </div>
          {mode === 'natural' && (
            <button
              type="submit"
              disabled={aiLoading || !queryText.trim()}
              className="inline-flex items-center justify-center gap-2 px-5 py-2.5 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 disabled:opacity-50 rounded-lg transition-colors whitespace-nowrap"
            >
              {aiLoading ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <Sparkles className="w-3.5 h-3.5" />
              )}
              {isPro ? 'Ask AI' : 'Unlock Pro Search'}
            </button>
          )}
        </form>

        {/* Suggestions */}
        <div className="flex flex-wrap items-center gap-2 pt-1">
          <span className="text-xs text-slate-500">Try:</span>
          {SUGGESTIONS.map((item) => (
            <button
              key={item}
              type="button"
              onClick={() => {
                setQueryText(item);
                const looksLikeQuestion = item.includes('?');
                if (looksLikeQuestion) {
                  setMode('natural');
                  if (isPro) void runNaturalSearch(item);
                } else {
                  setMode('keyword');
                }
              }}
              className="px-2.5 py-1 text-xs text-slate-700 bg-slate-50 hover:bg-slate-100 border border-slate-200 rounded-md transition-colors"
            >
              {item}
            </button>
          ))}
        </div>
      </div>

      {/* Pro gate notice when user picks Plain-Word on Free plan */}
      {mode === 'natural' && !isPro && (
        <div className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="space-y-1">
            <h3 className="text-sm font-semibold text-slate-900">
              Natural Language Search is a Pro feature
            </h3>
            <p className="text-xs text-slate-600 max-w-xl">
              Ask questions across dates, prices, flights, and notes (50 plain-word searches/month).
              Start your free 7-day trial to test it immediately on your library.
            </p>
          </div>
          <button
            type="button"
            onClick={onOpenUpgrade}
            className="px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors whitespace-nowrap self-start sm:self-center"
          >
            Start Free Pro Trial
          </button>
        </div>
      )}

      {aiError && (
        <div className="p-4 rounded-xl bg-red-50 border border-red-200 text-xs text-red-700 flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{aiError}</span>
        </div>
      )}

      {/* Results area */}
      {mode === 'natural' && isPro ? (
        aiResult ? (
          <div className="space-y-4">
            <div className="bg-white border border-slate-200 rounded-xl p-5">
              <div className="text-xs font-medium text-sky-700 mb-1">Answer from your library</div>
              <p className="text-sm text-slate-900 leading-relaxed">{aiResult.answer}</p>
            </div>

            {aiResult.matches.length > 0 && (
              <div className="bg-white border border-slate-200 rounded-xl divide-y divide-slate-100">
                {aiResult.matches.map((match) => {
                  const shot = activeShots.find((s) => s.id === match.screenshotId);
                  if (!shot) return null;
                  return (
                    <button
                      key={shot.id}
                      type="button"
                      onClick={() => onSelectShot(shot)}
                      className="w-full p-4 text-left flex items-center gap-4 hover:bg-slate-50 transition-colors"
                    >
                      <ScreenshotPreview shot={shot} size="thumb" />
                      <div className="min-w-0 flex-1">
                        <div className="text-xs text-slate-500">
                          {shot.category} · {shot.sourceLabel}
                        </div>
                        <div className="text-sm font-semibold text-slate-900 truncate mt-0.5">
                          {shot.title}
                        </div>
                        <p className="text-xs text-slate-600 mt-1">{match.reason}</p>
                      </div>
                      <ArrowRight className="w-4 h-4 text-slate-400 shrink-0" />
                    </button>
                  );
                })}
              </div>
            )}
          </div>
        ) : (
          <div className="bg-white border border-slate-200 rounded-xl p-10 text-center text-xs text-slate-500">
            Enter a natural-language question above and click Ask AI to search across extracted
            dates, prices, flights, places, and receipts.
          </div>
        )
      ) : (
        <div className="space-y-3">
          <div className="text-xs text-slate-500">
            Showing <span className="font-mono tabular-nums font-medium text-slate-800">{localMatches.length}</span>{' '}
            {localMatches.length === 1 ? 'screenshot' : 'screenshots'}
            {queryText.trim() ? ` matching "${queryText.trim()}"` : ''}
          </div>

          {localMatches.length === 0 ? (
            <div className="bg-white border border-slate-200 rounded-xl p-10 text-center space-y-3">
              <p className="text-sm font-medium text-slate-900">
                No exact word matches for &ldquo;{queryText}&rdquo;
              </p>
              <p className="text-xs text-slate-500">
                Try fewer words, clear the filter, or ask a broader question with Plain-Word AI
                search.
              </p>
              <div className="flex items-center justify-center gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => setQueryText('')}
                  className="px-3.5 py-2 text-xs font-medium text-slate-700 border border-slate-200 rounded-lg hover:bg-slate-50"
                >
                  Clear Search
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setMode('natural');
                    if (isPro) void runNaturalSearch();
                  }}
                  className="px-3.5 py-2 text-xs font-medium text-white bg-slate-900 rounded-lg hover:bg-slate-800"
                >
                  Try Plain-Word Search
                </button>
              </div>
            </div>
          ) : (
            <div className="bg-white border border-slate-200 rounded-xl divide-y divide-slate-100">
              {localMatches.map((shot) => (
                <button
                  key={shot.id}
                  type="button"
                  onClick={() => onSelectShot(shot)}
                  className="w-full p-4 text-left flex items-center gap-4 hover:bg-slate-50 transition-colors"
                >
                  <ScreenshotPreview shot={shot} size="thumb" />
                  <div className="min-w-0 flex-1">
                    <div className="text-xs text-slate-500">
                      {shot.category} · {shot.sourceLabel}
                    </div>
                    <div className="text-sm font-semibold text-slate-900 truncate mt-0.5">
                      {shot.title}
                    </div>
                    <p className="text-xs text-slate-600 line-clamp-1 mt-1 font-mono">
                      {shot.ocrText.replace(/\n/g, ' · ')}
                    </p>
                  </div>
                  <ArrowRight className="w-4 h-4 text-slate-400 shrink-0" />
                </button>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
