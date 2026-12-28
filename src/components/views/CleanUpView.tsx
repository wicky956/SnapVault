import React, { useMemo, useState } from 'react';
import {
  CheckCircle2,
  Lock,
  RotateCcw,
  Sparkles,
  Trash2,
} from 'lucide-react';
import type { DuplicateGroup, ScreenshotItem, UserPlanState } from '../../types';
import { ScreenshotPreview } from '../ScreenshotPreview';

interface Props {
  duplicateGroups: DuplicateGroup[];
  trashedScreenshots: ScreenshotItem[];
  planState: UserPlanState;
  onMoveToTrash: (ids: string[]) => void;
  onRestoreFromTrash: (id: string) => void;
  onEmptyTrash: () => void;
  onOpenUpgrade: () => void;
}

export const CleanUpView: React.FC<Props> = ({
  duplicateGroups,
  trashedScreenshots,
  planState,
  onMoveToTrash,
  onRestoreFromTrash,
  onEmptyTrash,
  onOpenUpgrade,
}) => {
  // Map of groupId -> chosen keepId (defaults to sharpest copy)
  const [keepChoice, setKeepChoice] = useState<Record<string, string>>({});
  const isPro = planState.plan === 'pro';

  const totalExtraCopies = useMemo(
    () => duplicateGroups.reduce((acc, g) => acc + (g.items.length - 1), 0),
    [duplicateGroups],
  );
  const totalReclaimableKb = useMemo(
    () => duplicateGroups.reduce((acc, g) => acc + g.reclaimableKb, 0),
    [duplicateGroups],
  );

  const handleCleanGroup = (group: DuplicateGroup) => {
    if (!isPro) {
      onOpenUpgrade();
      return;
    }
    const keepId = keepChoice[group.id] || group.recommendedKeepId;
    const toTrash = group.items.filter((i) => i.id !== keepId).map((i) => i.id);
    if (toTrash.length > 0) onMoveToTrash(toTrash);
  };

  const handleCleanAll = () => {
    if (!isPro) {
      onOpenUpgrade();
      return;
    }
    const allTrashIds: string[] = [];
    for (const group of duplicateGroups) {
      const keepId = keepChoice[group.id] || group.recommendedKeepId;
      group.items.forEach((item) => {
        if (item.id !== keepId) allTrashIds.push(item.id);
      });
    }
    if (allTrashIds.length > 0) onMoveToTrash(allTrashIds);
  };

  return (
    <div className="space-y-6">
      {/* Header summary */}
      <div className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div className="space-y-1">
          <h2 className="text-base font-semibold text-slate-900">
            Duplicate & Near-Duplicate Clean Up
          </h2>
          <p className="text-xs text-slate-500">
            Matched on-device using 64-bit visual fingerprints. The sharpest copy is kept by default.
          </p>
          <div className="text-xs font-mono tabular-nums text-slate-700 pt-1">
            {duplicateGroups.length} duplicate {duplicateGroups.length === 1 ? 'set' : 'sets'} ·{' '}
            {totalExtraCopies} extra {totalExtraCopies === 1 ? 'copy' : 'copies'} ·{' '}
            {(totalReclaimableKb / 1024).toFixed(2)} MB reclaimable
          </div>
        </div>

        {duplicateGroups.length > 0 && (
          <button
            type="button"
            onClick={handleCleanAll}
            className="inline-flex items-center gap-2 px-4 py-2.5 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors self-start md:self-center whitespace-nowrap"
          >
            {isPro ? <Trash2 className="w-3.5 h-3.5" /> : <Lock className="w-3.5 h-3.5" />}
            {isPro
              ? `Move ${totalExtraCopies} Copies to Trash`
              : `Unlock Pro to Clean ${totalExtraCopies} Copies`}
          </button>
        )}
      </div>

      {/* Duplicate groups */}
      {duplicateGroups.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-xl p-12 text-center space-y-2.5">
          <CheckCircle2 className="w-7 h-7 text-emerald-600 mx-auto" />
          <h3 className="text-base font-semibold text-slate-900">Nothing to clean</h3>
          <p className="text-xs text-slate-500 max-w-sm mx-auto">
            No duplicate or near-duplicate screenshots were detected across your library.
          </p>
        </div>
      ) : (
        <div className="space-y-4">
          {duplicateGroups.map((group) => {
            const activeKeepId = keepChoice[group.id] || group.recommendedKeepId;
            return (
              <section
                key={group.id}
                className="bg-white border border-slate-200 rounded-xl overflow-hidden"
              >
                <div className="px-5 py-3.5 bg-slate-50 border-b border-slate-200 flex flex-wrap items-center justify-between gap-3">
                  <div className="text-xs text-slate-700">
                    <span className="font-semibold text-slate-900">{group.items[0].title}</span>
                    <span className="mx-2 text-slate-300">·</span>
                    <span className="font-mono tabular-nums text-slate-600">
                      {group.similarityPercent}% visual match
                    </span>
                    <span className="mx-2 text-slate-300">·</span>
                    <span className="font-mono tabular-nums text-slate-600">
                      Save {group.reclaimableKb} KB
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleCleanGroup(group)}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-900 bg-white border border-slate-200 hover:bg-slate-100 rounded-lg transition-colors whitespace-nowrap"
                  >
                    {isPro ? <Trash2 className="w-3.5 h-3.5 text-red-600" /> : <Sparkles className="w-3.5 h-3.5 text-sky-600" />}
                    {isPro ? 'Trash Extra Copy' : 'Unlock Clean-Up'}
                  </button>
                </div>

                <div className="p-5 grid grid-cols-1 md:grid-cols-2 gap-4">
                  {group.items.map((item) => {
                    const isKeeping = item.id === activeKeepId;
                    const isSharpest = item.id === group.recommendedKeepId;
                    return (
                      <div
                        key={item.id}
                        className={`p-4 rounded-xl border flex gap-4 items-center transition-colors ${
                          isKeeping
                            ? 'border-emerald-300 bg-emerald-50/30'
                            : 'border-slate-200 bg-slate-50/40'
                        }`}
                      >
                        <ScreenshotPreview shot={item} size="thumb" />
                        <div className="min-w-0 flex-1 space-y-1">
                          <div className="text-xs font-semibold text-slate-900 truncate">
                            {item.title}
                          </div>
                          <div className="text-[11px] font-mono tabular-nums text-slate-500">
                            {item.width}×{item.height} · {item.fileSizeKb} KB · Sharpness{' '}
                            {item.sharpnessScore}/100
                          </div>
                          <div className="pt-1 flex items-center gap-3">
                            <button
                              type="button"
                              onClick={() =>
                                setKeepChoice((prev) => ({ ...prev, [group.id]: item.id }))
                              }
                              className={`text-xs font-medium ${
                                isKeeping
                                  ? 'text-emerald-700'
                                  : 'text-slate-600 hover:text-slate-900 underline'
                              }`}
                            >
                              {isKeeping
                                ? isSharpest
                                  ? 'Keeping (Sharpest)'
                                  : 'Keeping this copy'
                                : 'Keep this instead'}
                            </button>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </section>
            );
          })}
        </div>
      )}

      {/* Trash bin with restore */}
      {trashedScreenshots.length > 0 && (
        <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="px-5 py-3.5 bg-slate-50 border-b border-slate-200 flex items-center justify-between gap-3">
            <div className="text-xs font-semibold text-slate-800">
              Trash ({trashedScreenshots.length})
            </div>
            <button
              type="button"
              onClick={onEmptyTrash}
              className="text-xs font-medium text-red-700 hover:text-red-900 underline"
            >
              Empty Trash permanently
            </button>
          </div>
          <div className="divide-y divide-slate-100">
            {trashedScreenshots.map((shot) => (
              <div
                key={shot.id}
                className="px-5 py-3 flex items-center justify-between gap-4 text-xs"
              >
                <div className="min-w-0">
                  <div className="font-medium text-slate-800 truncate">{shot.title}</div>
                  <div className="text-slate-500 font-mono tabular-nums">
                    {shot.category} · {shot.fileSizeKb} KB
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onRestoreFromTrash(shot.id)}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 font-medium text-slate-700 border border-slate-200 hover:bg-slate-50 rounded-lg shrink-0"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  Restore
                </button>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
};
