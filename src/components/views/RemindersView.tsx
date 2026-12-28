import React from 'react';
import {
  Bell,
  CheckCircle2,
  Circle,
  ExternalLink,
  Pencil,
  Plus,
  Trash2,
} from 'lucide-react';
import type { ReminderItem, ScreenshotItem } from '../../types';

interface Props {
  reminders: ReminderItem[];
  screenshots: ScreenshotItem[];
  onToggleComplete: (id: string) => void;
  onEdit: (reminder: ReminderItem) => void;
  onDelete: (id: string) => void;
  onCreateNew: () => void;
  onOpenShot: (shot: ScreenshotItem) => void;
}

function formatDue(dueAt: string): string {
  const parsed = new Date(dueAt);
  if (Number.isNaN(parsed.getTime())) return dueAt;
  return parsed.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

export const RemindersView: React.FC<Props> = ({
  reminders,
  screenshots,
  onToggleComplete,
  onEdit,
  onDelete,
  onCreateNew,
  onOpenShot,
}) => {
  const pending = reminders
    .filter((r) => !r.completed)
    .sort((a, b) => a.dueAt.localeCompare(b.dueAt));
  const completed = reminders
    .filter((r) => r.completed)
    .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt));

  const renderRow = (rem: ReminderItem) => {
    const linkedShot = rem.screenshotId
      ? screenshots.find((s) => s.id === rem.screenshotId && !s.isTrashed)
      : null;

    return (
      <div
        key={rem.id}
        className="px-5 py-4 flex items-start justify-between gap-4 hover:bg-slate-50/70 transition-colors"
      >
        <div className="flex items-start gap-3 min-w-0">
          <button
            type="button"
            onClick={() => onToggleComplete(rem.id)}
            aria-label={rem.completed ? `Mark "${rem.title}" incomplete` : `Complete "${rem.title}"`}
            className="mt-0.5 text-slate-400 hover:text-slate-900 shrink-0"
          >
            {rem.completed ? (
              <CheckCircle2 className="w-5 h-5 text-emerald-600" />
            ) : (
              <Circle className="w-5 h-5" />
            )}
          </button>

          <div className="min-w-0">
            <div
              className={`text-sm font-medium ${
                rem.completed ? 'line-through text-slate-400' : 'text-slate-900'
              }`}
            >
              {rem.title}
            </div>
            <div className="text-xs text-slate-500 mt-0.5 font-mono tabular-nums">
              {formatDue(rem.dueAt)}
              {linkedShot ? ` · From ${linkedShot.category}` : ''}
            </div>
            {rem.notes && <p className="text-xs text-slate-600 mt-1 leading-relaxed">{rem.notes}</p>}

            {linkedShot && (
              <button
                type="button"
                onClick={() => onOpenShot(linkedShot)}
                className="inline-flex items-center gap-1 text-xs font-medium text-sky-700 hover:text-sky-900 mt-1.5"
              >
                <ExternalLink className="w-3 h-3" />
                Open source screenshot
              </button>
            )}
          </div>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={() => onEdit(rem)}
            aria-label={`Edit reminder ${rem.title}`}
            className="p-2 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg"
          >
            <Pencil className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => onDelete(rem.id)}
            aria-label={`Delete reminder ${rem.title}`}
            className="p-2 text-slate-500 hover:text-red-700 hover:bg-red-50 rounded-lg"
          >
            <Trash2 className="w-4 h-4" />
          </button>
        </div>
      </div>
    );
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-slate-900">Action Reminders</h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Turn task messages, flight check-ins, and event screenshots into timely alerts.
          </p>
        </div>
        <button
          type="button"
          onClick={onCreateNew}
          className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors self-start whitespace-nowrap"
        >
          <Plus className="w-3.5 h-3.5" />
          New Reminder
        </button>
      </div>

      {reminders.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-xl p-12 text-center space-y-3">
          <Bell className="w-6 h-6 text-slate-400 mx-auto" />
          <h3 className="text-sm font-semibold text-slate-900">No reminders scheduled</h3>
          <p className="text-xs text-slate-500 max-w-sm mx-auto">
            Open any task, flight, or event screenshot and tap Set Reminder to create one in seconds.
          </p>
        </div>
      ) : (
        <div className="space-y-6">
          <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
            <div className="px-5 py-3 bg-slate-50 border-b border-slate-200 text-xs font-semibold text-slate-700">
              Upcoming ({pending.length})
            </div>
            {pending.length === 0 ? (
              <div className="px-5 py-6 text-xs text-slate-500">All reminders completed.</div>
            ) : (
              <div className="divide-y divide-slate-100">{pending.map(renderRow)}</div>
            )}
          </section>

          {completed.length > 0 && (
            <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
              <div className="px-5 py-3 bg-slate-50 border-b border-slate-200 text-xs font-semibold text-slate-600">
                Completed ({completed.length})
              </div>
              <div className="divide-y divide-slate-100">{completed.map(renderRow)}</div>
            </section>
          )}
        </div>
      )}
    </div>
  );
};
