import React, { useMemo, useState } from 'react';
import {
  AlertCircle,
  CheckSquare,
  FolderInput,
  ScanLine,
  ShieldCheck,
  Square,
  Trash2,
  Upload,
} from 'lucide-react';
import {
  SCREENSHOT_CATEGORIES,
  type FolderItem,
  type ScreenshotCategory,
  type ScreenshotItem,
  type UserPlanState,
} from '../../types';
import {
  computeFinancialTotals,
  getPrimaryActionLabel,
} from '../../utils/screenshotLogic';
import { ScreenshotPreview } from '../ScreenshotPreview';

interface Props {
  screenshots: ScreenshotItem[];
  folders: FolderItem[];
  planState: UserPlanState;
  duplicateCount: number;
  activeFolderFilter: string | null;
  onClearFolderFilter: () => void;
  onSelectShot: (shot: ScreenshotItem) => void;
  onPrimaryAction: (shot: ScreenshotItem) => void;
  onBulkTrash: (ids: string[]) => void;
  onBulkAssignFolder: (ids: string[], folderId: string) => void;
  onOpenImport: () => void;
  onOpenUpgrade: () => void;
  onOpenFirstScan: () => void;
}

function getKeyFact(shot: ScreenshotItem): string {
  switch (shot.category) {
    case 'Flight':
      return [shot.fields.route, shot.fields.date, shot.fields.gate ? `Gate ${shot.fields.gate}` : '']
        .filter(Boolean)
        .join(' · ');
    case 'Place':
      return shot.fields.address || shot.fields.hours || shot.sourceLabel;
    case 'Product':
      return [shot.fields.price, shot.fields.shop].filter(Boolean).join(' · ');
    case 'Event':
      return [shot.fields.date, shot.fields.time, shot.fields.place].filter(Boolean).join(' · ');
    case 'Task':
      return [shot.fields.dueDate ? `Due ${shot.fields.dueDate}` : '', shot.fields.requester]
        .filter(Boolean)
        .join(' · ');
    case 'Receipt':
      return [shot.fields.total, shot.fields.shop, shot.fields.date].filter(Boolean).join(' · ');
    default:
      return shot.fields.email || shot.fields.phone || shot.fields.links || shot.sourceLabel;
  }
}

export const LibraryView: React.FC<Props> = ({
  screenshots,
  folders,
  planState,
  duplicateCount,
  activeFolderFilter,
  onClearFolderFilter,
  onSelectShot,
  onPrimaryAction,
  onBulkTrash,
  onBulkAssignFolder,
  onOpenImport,
  onOpenUpgrade,
  onOpenFirstScan,
}) => {
  const [categoryFilter, setCategoryFilter] = useState<ScreenshotCategory | 'All'>('All');
  const [selectMode, setSelectMode] = useState(false);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [bulkFolderId, setBulkFolderId] = useState(folders[0]?.id || '');

  const activeShots = useMemo(
    () =>
      screenshots
        .filter((s) => !s.isTrashed)
        .filter((s) => (!activeFolderFilter ? true : s.folderIds.includes(activeFolderFilter)))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt)),
    [screenshots, activeFolderFilter],
  );

  const categoryCounts = useMemo(() => {
    const counts: Record<string, number> = { All: activeShots.length };
    for (const c of SCREENSHOT_CATEGORIES) counts[c] = 0;
    for (const s of activeShots) counts[s.category] = (counts[s.category] || 0) + 1;
    return counts;
  }, [activeShots]);

  const filteredShots = useMemo(() => {
    if (categoryFilter === 'All') return activeShots;
    return activeShots.filter((s) => s.category === categoryFilter);
  }, [activeShots, categoryFilter]);

  const financials = useMemo(() => computeFinancialTotals(activeShots), [activeShots]);
  const activeFolderObj = folders.find((f) => f.id === activeFolderFilter) || null;

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  return (
    <div className="space-y-6">
      {/* Compact quantitative overview row (single-elevation, zero nested boxes) */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-px bg-slate-200 border border-slate-200 rounded-xl overflow-hidden">
        <div className="bg-white px-4 py-3.5 sm:px-5 sm:py-4">
          <div className="text-xs text-slate-500">Indexed screenshots</div>
          <div className="mt-1 text-xl sm:text-2xl font-semibold font-mono tabular-nums text-slate-900">
            {activeShots.length}
          </div>
        </div>
        <div className="bg-white px-4 py-3.5 sm:px-5 sm:py-4">
          <div className="text-xs text-slate-500">Receipt total ({financials.receiptCount})</div>
          <div className="mt-1 text-xl sm:text-2xl font-semibold font-mono tabular-nums text-slate-900">
            ${financials.receiptsTotal.toFixed(2)}
          </div>
        </div>
        <div className="bg-white px-4 py-3.5 sm:px-5 sm:py-4">
          <div className="text-xs text-slate-500">Shopping list ({financials.shoppingCount})</div>
          <div className="mt-1 text-xl sm:text-2xl font-semibold font-mono tabular-nums text-slate-900">
            ${financials.shoppingTotal.toFixed(2)}
          </div>
        </div>
        <div className="bg-white px-4 py-3.5 sm:px-5 sm:py-4">
          <div className="text-xs text-slate-500">Detected duplicates</div>
          <div className="mt-1 text-xl sm:text-2xl font-semibold font-mono tabular-nums text-slate-900">
            {duplicateCount}
          </div>
        </div>
      </div>

      {/* Active folder filter breadcrumb banner */}
      {activeFolderObj && (
        <div className="flex items-center justify-between px-4 py-2.5 bg-white border border-slate-200 rounded-lg text-xs">
          <span className="text-slate-700">
            Viewing folder: <strong className="text-slate-900">{activeFolderObj.name}</strong> (
            <span className="font-mono tabular-nums">{activeShots.length}</span>)
          </span>
          <button
            type="button"
            onClick={onClearFolderFilter}
            className="font-medium text-sky-700 hover:text-sky-900 underline"
          >
            Show all screenshots
          </button>
        </div>
      )}

      {/* Filter tabs & selection toolbar */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
        <div
          className="flex items-center gap-1 p-1 bg-slate-100 rounded-lg overflow-x-auto"
          role="tablist"
          aria-label="Filter screenshots by category"
        >
          {(['All', ...SCREENSHOT_CATEGORIES] as const).map((cat) => {
            const active = categoryFilter === cat;
            return (
              <button
                key={cat}
                type="button"
                role="tab"
                aria-selected={active}
                onClick={() => setCategoryFilter(cat)}
                className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  active
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {cat}{' '}
                <span className="font-mono tabular-nums text-[11px] opacity-65">
                  {categoryCounts[cat] ?? 0}
                </span>
              </button>
            );
          })}
        </div>

        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={onOpenFirstScan}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 rounded-lg transition-colors whitespace-nowrap"
          >
            <ScanLine className="w-3.5 h-3.5 text-slate-500" />
            Run Scan
          </button>
          <button
            type="button"
            onClick={() => {
              setSelectMode((prev) => !prev);
              setSelectedIds([]);
            }}
            className={`px-3 py-1.5 text-xs font-medium rounded-lg border transition-colors whitespace-nowrap ${
              selectMode
                ? 'bg-slate-900 text-white border-slate-900'
                : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-50'
            }`}
          >
            {selectMode ? 'Done Selecting' : 'Select'}
          </button>
        </div>
      </div>

      {/* Bulk actions bar */}
      {selectMode && (
        <div className="flex flex-wrap items-center justify-between gap-3 px-4 py-3 bg-white border border-slate-200 rounded-xl text-xs">
          <span className="font-medium text-slate-700">
            <span className="font-mono tabular-nums">{selectedIds.length}</span> selected
          </span>
          <div className="flex flex-wrap items-center gap-2">
            <select
              aria-label="Target folder for selected screenshots"
              value={bulkFolderId}
              onChange={(e) => setBulkFolderId(e.target.value)}
              className="px-2.5 py-1.5 text-xs bg-white border border-slate-200 rounded-lg text-slate-800"
            >
              {folders.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                </option>
              ))}
            </select>
            <button
              type="button"
              disabled={selectedIds.length === 0 || !bulkFolderId}
              onClick={() => {
                onBulkAssignFolder(selectedIds, bulkFolderId);
                setSelectedIds([]);
                setSelectMode(false);
              }}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 font-medium text-slate-800 bg-slate-100 hover:bg-slate-200 disabled:opacity-40 rounded-lg whitespace-nowrap"
            >
              <FolderInput className="w-3.5 h-3.5" />
              Add to Folder
            </button>
            <button
              type="button"
              disabled={selectedIds.length === 0}
              onClick={() => {
                onBulkTrash(selectedIds);
                setSelectedIds([]);
                setSelectMode(false);
              }}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 font-medium text-red-700 bg-red-50 hover:bg-red-100 disabled:opacity-40 rounded-lg whitespace-nowrap"
            >
              <Trash2 className="w-3.5 h-3.5" />
              Move to Trash
            </button>
          </div>
        </div>
      )}

      {/* Screenshot grid */}
      {filteredShots.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-xl p-12 text-center space-y-3">
          <h3 className="text-base font-semibold text-slate-900">
            No screenshots in {categoryFilter === 'All' ? 'your library' : categoryFilter}
          </h3>
          <p className="text-sm text-slate-500 max-w-md mx-auto">
            Import a screenshot or paste text from a receipt, boarding pass, place, or task and it
            appears here automatically structured.
          </p>
          <button
            type="button"
            onClick={onOpenImport}
            className="inline-flex items-center gap-2 px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors"
          >
            <Upload className="w-3.5 h-3.5" />
            Import Screenshot
          </button>
        </div>
      ) : (
        <div
          className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5"
          data-testid="screenshot-grid"
        >
          {filteredShots.map((shot) => {
            const selected = selectedIds.includes(shot.id);
            const hasLowConf = shot.lowConfidenceFields.length > 0;
            const actionLabel = getPrimaryActionLabel(shot.category);

            return (
              <article
                key={shot.id}
                className={`group bg-white rounded-xl border transition-colors flex flex-col overflow-hidden ${
                  selected ? 'border-sky-600 ring-2 ring-sky-500/20' : 'border-slate-200 hover:border-slate-300'
                }`}
              >
                <div className="relative">
                  <button
                    type="button"
                    onClick={() => (selectMode ? toggleSelect(shot.id) : onSelectShot(shot))}
                    aria-label={`Open ${shot.title}`}
                    className="block w-full text-left focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-500"
                  >
                    <ScreenshotPreview shot={shot} size="card" />
                  </button>

                  {selectMode && (
                    <button
                      type="button"
                      onClick={() => toggleSelect(shot.id)}
                      aria-label={selected ? `Deselect ${shot.title}` : `Select ${shot.title}`}
                      className="absolute top-2.5 right-2.5 p-1 bg-white/95 rounded-md border border-slate-200 text-slate-800 shadow-xs"
                    >
                      {selected ? (
                        <CheckSquare className="w-4 h-4 text-sky-600" />
                      ) : (
                        <Square className="w-4 h-4 text-slate-400" />
                      )}
                    </button>
                  )}
                </div>

                <div className="p-4 flex-1 flex flex-col justify-between gap-3">
                  <div className="space-y-1.5">
                    {/* Zero-pill clean inline metadata */}
                    <div className="flex items-center justify-between gap-2 text-xs text-slate-500">
                      <div className="flex items-center gap-1.5 truncate">
                        <span className="font-medium text-slate-700">{shot.category}</span>
                        <span aria-hidden="true">·</span>
                        <span className="truncate">{shot.sourceLabel}</span>
                      </div>
                      {shot.redactedCount > 0 && (
                        <span
                          className="inline-flex items-center gap-1 text-[11px] text-emerald-700 shrink-0"
                          title="Sensitive data redacted on-device"
                        >
                          <ShieldCheck className="w-3.5 h-3.5" />
                          Redacted
                        </span>
                      )}
                    </div>

                    <button
                      type="button"
                      onClick={() => (selectMode ? toggleSelect(shot.id) : onSelectShot(shot))}
                      className="text-left text-sm font-semibold text-slate-900 hover:text-sky-700 transition-colors line-clamp-1"
                    >
                      {shot.title}
                    </button>

                    <p className="text-xs text-slate-600 line-clamp-1 font-mono tabular-nums">
                      {getKeyFact(shot)}
                    </p>

                    {hasLowConf && (
                      <div className="inline-flex items-center gap-1 text-[11px] font-medium text-amber-700 pt-0.5">
                        <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                        Check {shot.lowConfidenceFields.join(', ')}
                      </div>
                    )}
                  </div>

                  <div className="pt-3 border-t border-slate-100 flex items-center justify-between gap-2">
                    <button
                      type="button"
                      onClick={() => onPrimaryAction(shot)}
                      className="text-xs font-medium text-sky-700 hover:text-sky-900 transition-colors whitespace-nowrap"
                    >
                      {actionLabel} →
                    </button>
                    <button
                      type="button"
                      onClick={() => onSelectShot(shot)}
                      className="text-xs text-slate-500 hover:text-slate-900 transition-colors whitespace-nowrap"
                    >
                      Inspect
                    </button>
                  </div>
                </div>
              </article>
            );
          })}

          {/* Single quiet native sponsor card strictly for Free tier (per Design Doc §6: never on user's screenshot, zero ads on Pro) */}
          {planState.plan === 'free' && filteredShots.length >= 3 && (
            <aside
              aria-label="SnapVault Pro upgrade notice"
              className="bg-slate-50 rounded-xl border border-slate-200 p-5 flex flex-col justify-between gap-4"
            >
              <div className="space-y-2">
                <div className="text-xs text-slate-500">Sponsored · Free Plan</div>
                <h3 className="text-sm font-semibold text-slate-900">
                  Remove ads & search screenshots in plain words
                </h3>
                <p className="text-xs text-slate-600 leading-relaxed">
                  Upgrade to SnapVault Pro for 300 monthly AI analyses, natural language search,
                  automatic duplicate clean-up, and 2 GB encrypted cross-device backup.
                </p>
              </div>
              <button
                type="button"
                onClick={onOpenUpgrade}
                className="self-start px-3.5 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors whitespace-nowrap"
              >
                Start 7-Day Free Trial
              </button>
            </aside>
          )}
        </div>
      )}
    </div>
  );
};
