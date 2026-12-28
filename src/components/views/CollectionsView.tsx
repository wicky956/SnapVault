import React, { useMemo, useState } from 'react';
import {
  ArrowRight,
  Download,
  Folder,
  FolderPlus,
  GitMerge,
  Lock,
  Pencil,
  Sparkles,
  Trash2,
} from 'lucide-react';
import type { FolderItem, ScreenshotItem, UserPlanState } from '../../types';
import {
  buildReceiptsCsv,
  computeFinancialTotals,
  parseMoneyAmount,
} from '../../utils/screenshotLogic';

interface Props {
  folders: FolderItem[];
  screenshots: ScreenshotItem[];
  planState: UserPlanState;
  onCreateFolder: (name: string) => void;
  onRenameFolder: (id: string, name: string) => void;
  onMergeFolders: (sourceId: string, targetId: string) => void;
  onDeleteFolder: (id: string) => void;
  onOpenFolderInLibrary: (folderId: string) => void;
  onOpenUpgrade: () => void;
}

export const CollectionsView: React.FC<Props> = ({
  folders,
  screenshots,
  planState,
  onCreateFolder,
  onRenameFolder,
  onMergeFolders,
  onDeleteFolder,
  onOpenFolderInLibrary,
  onOpenUpgrade,
}) => {
  const [newName, setNewName] = useState('');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editValue, setEditValue] = useState('');
  const [mergeSourceId, setMergeSourceId] = useState<string | null>(null);

  const activeShots = useMemo(() => screenshots.filter((s) => !s.isTrashed), [screenshots]);
  const totals = useMemo(() => computeFinancialTotals(activeShots), [activeShots]);
  const isPro = planState.plan === 'pro';

  const manualFolders = folders.filter((f) => f.kind === 'manual');
  const smartFolders = folders.filter((f) => f.kind === 'smart');

  // Auto-computed Smart Collections from extracted semantics
  const autoGroups = useMemo(() => {
    const travelShots = activeShots.filter(
      (s) =>
        s.category === 'Flight' ||
        /tokyo|shibuya|harajuku|haneda|hotel/i.test(`${s.title} ${s.ocrText}`),
    );
    const receipts = activeShots.filter((s) => s.category === 'Receipt');
    const shopping = activeShots.filter((s) => s.category === 'Product');
    const schedule = activeShots.filter((s) => s.category === 'Event' || s.category === 'Task');

    return [
      {
        id: 'smart-travel',
        name: 'Travel & Trip Itinerary',
        detail: `${travelShots.length} items · Flights, dining & lounge info`,
        count: travelShots.length,
        folderId: 'folder-tokyo',
      },
      {
        id: 'smart-receipts',
        name: 'Expense Receipts Ledger',
        detail: `${receipts.length} receipts · Total $${totals.receiptsTotal.toFixed(2)}`,
        count: receipts.length,
        folderId: 'folder-receipts',
      },
      {
        id: 'smart-shopping',
        name: 'Tracked Products & Prices',
        detail: `${shopping.length} items · Combined $${totals.shoppingTotal.toFixed(2)}`,
        count: shopping.length,
        folderId: 'folder-shopping',
      },
      {
        id: 'smart-schedule',
        name: 'Upcoming Events & Tasks',
        detail: `${schedule.length} actionable items with dates`,
        count: schedule.length,
        folderId: 'folder-work',
      },
    ];
  }, [activeShots, totals]);

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName.trim()) return;
    onCreateFolder(newName.trim());
    setNewName('');
  };

  const handleExportCsv = () => {
    const csv = buildReceiptsCsv(activeShots);
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'snapvault-receipts.csv';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-8">
      {/* Manual Folders (Free, Unlimited) */}
      <section className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Manual Folders</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Organize receipts, shopping lists, and projects. Unlimited on Free and Pro.
            </p>
          </div>
          <button
            type="button"
            onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 rounded-lg transition-colors self-start whitespace-nowrap"
          >
            <Download className="w-3.5 h-3.5" />
            Export Receipts CSV
          </button>
        </div>

        {/* Create new folder inline form */}
        <form onSubmit={handleCreate} className="flex gap-2 max-w-md">
          <input
            type="text"
            aria-label="New folder name"
            value={newName}
            maxLength={80}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="New folder name (e.g. Apartment Hunt)"
            className="flex-1 px-3 py-2 text-xs text-slate-900 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
          />
          <button
            type="submit"
            disabled={!newName.trim()}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 disabled:opacity-40 rounded-lg transition-colors whitespace-nowrap"
          >
            <FolderPlus className="w-3.5 h-3.5" />
            Create
          </button>
        </form>

        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
          {manualFolders.map((folder) => {
            const folderShots = activeShots.filter((s) => s.folderIds.includes(folder.id));
            const folderSum = folderShots.reduce(
              (acc, s) => acc + parseMoneyAmount(s.fields.total || s.fields.price),
              0,
            );
            const isEditing = editingId === folder.id;

            return (
              <div
                key={folder.id}
                className="bg-white border border-slate-200 rounded-xl p-5 flex flex-col justify-between gap-4"
              >
                <div className="space-y-1.5">
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2 min-w-0">
                      <Folder className="w-4 h-4 text-slate-500 shrink-0" />
                      {isEditing ? (
                        <form
                          onSubmit={(e) => {
                            e.preventDefault();
                            if (editValue.trim()) onRenameFolder(folder.id, editValue.trim());
                            setEditingId(null);
                          }}
                          className="flex items-center gap-1.5"
                        >
                          <input
                            type="text"
                            aria-label="Rename folder"
                            value={editValue}
                            onChange={(e) => setEditValue(e.target.value)}
                            className="px-2 py-1 text-xs border border-sky-500 rounded-md w-36"
                            autoFocus
                          />
                          <button
                            type="submit"
                            className="text-xs font-medium text-sky-700 hover:text-sky-900"
                          >
                            Save
                          </button>
                        </form>
                      ) : (
                        <h3 className="text-sm font-semibold text-slate-900 truncate">
                          {folder.name}
                        </h3>
                      )}
                    </div>

                    {!folder.isSystem && !isEditing && (
                      <div className="flex items-center gap-0.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => {
                            setEditingId(folder.id);
                            setEditValue(folder.name);
                          }}
                          aria-label={`Rename ${folder.name}`}
                          className="p-1.5 text-slate-400 hover:text-slate-900 rounded-md"
                        >
                          <Pencil className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setMergeSourceId(mergeSourceId === folder.id ? null : folder.id)
                          }
                          aria-label={`Merge ${folder.name}`}
                          className="p-1.5 text-slate-400 hover:text-slate-900 rounded-md"
                        >
                          <GitMerge className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => onDeleteFolder(folder.id)}
                          aria-label={`Delete ${folder.name}`}
                          className="p-1.5 text-slate-400 hover:text-red-700 rounded-md"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    )}
                  </div>

                  <div className="text-xs text-slate-500 font-mono tabular-nums">
                    {folderShots.length} {folderShots.length === 1 ? 'screenshot' : 'screenshots'}
                    {folderSum > 0 ? ` · $${folderSum.toFixed(2)}` : ''}
                  </div>

                  {mergeSourceId === folder.id && (
                    <div className="pt-2 space-y-1.5">
                      <div className="text-[11px] text-slate-500">Merge into another folder:</div>
                      <div className="flex flex-wrap gap-1.5">
                        {folders
                          .filter((target) => target.id !== folder.id)
                          .map((target) => (
                            <button
                              key={target.id}
                              type="button"
                              onClick={() => {
                                onMergeFolders(folder.id, target.id);
                                setMergeSourceId(null);
                              }}
                              className="px-2 py-1 text-[11px] font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md"
                            >
                              → {target.name}
                            </button>
                          ))}
                      </div>
                    </div>
                  )}
                </div>

                <button
                  type="button"
                  onClick={() => onOpenFolderInLibrary(folder.id)}
                  className="inline-flex items-center gap-1.5 text-xs font-medium text-sky-700 hover:text-sky-900 self-start"
                >
                  Open folder
                  <ArrowRight className="w-3.5 h-3.5" />
                </button>
              </div>
            );
          })}
        </div>
      </section>

      {/* Smart Collections (Pro) */}
      <section className="space-y-4 pt-6 border-t border-slate-200">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-sky-600" />
              <h2 className="text-base font-semibold text-slate-900">Smart Collections</h2>
            </div>
            <p className="text-xs text-slate-500 mt-0.5">
              Automatically groups trips, receipts, wishlist prices, and deadlines as you capture.
            </p>
          </div>
          {!isPro && (
            <button
              type="button"
              onClick={onOpenUpgrade}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg self-start whitespace-nowrap"
            >
              <Lock className="w-3.5 h-3.5" />
              Unlock Smart Collections
            </button>
          )}
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {autoGroups.map((group) => (
            <div
              key={group.id}
              className="bg-white border border-slate-200 rounded-xl p-5 flex items-center justify-between gap-4"
            >
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-slate-900">{group.name}</h3>
                <p className="text-xs text-slate-500 mt-1 font-mono tabular-nums">{group.detail}</p>
              </div>
              <button
                type="button"
                onClick={() =>
                  isPro ? onOpenFolderInLibrary(group.folderId) : onOpenUpgrade()
                }
                className="px-3 py-1.5 text-xs font-medium text-slate-700 bg-slate-50 hover:bg-slate-100 border border-slate-200 rounded-lg transition-colors whitespace-nowrap shrink-0"
              >
                {isPro ? 'Open' : 'Pro'}
              </button>
            </div>
          ))}

          {smartFolders.map((sf) => {
            const count = activeShots.filter((s) => s.folderIds.includes(sf.id)).length;
            return (
              <div
                key={sf.id}
                className="bg-white border border-slate-200 rounded-xl p-5 flex items-center justify-between gap-4"
              >
                <div>
                  <h3 className="text-sm font-semibold text-slate-900">{sf.name}</h3>
                  <p className="text-xs text-slate-500 mt-1 font-mono tabular-nums">
                    Auto-grouped trip · {count} screenshots
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => (isPro ? onOpenFolderInLibrary(sf.id) : onOpenUpgrade())}
                  className="px-3 py-1.5 text-xs font-medium text-slate-700 bg-slate-50 hover:bg-slate-100 border border-slate-200 rounded-lg transition-colors whitespace-nowrap shrink-0"
                >
                  {isPro ? 'Open' : 'Pro'}
                </button>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
};
