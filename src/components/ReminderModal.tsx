import React, { useEffect, useState } from 'react';
import { Bell, X } from 'lucide-react';
import type { ReminderItem, ScreenshotItem } from '../types';

interface Props {
  open: boolean;
  sourceScreenshot: ScreenshotItem | null;
  editingReminder: ReminderItem | null;
  ownerId: string;
  onClose: () => void;
  onSave: (reminder: ReminderItem, isNew: boolean) => void;
}

function getDefaultDueDateTime(): string {
  const d = new Date(Date.now() + 24 * 3600 * 1000);
  d.setMinutes(0, 0, 0);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:00`;
}

export const ReminderModal: React.FC<Props> = ({
  open,
  sourceScreenshot,
  editingReminder,
  ownerId,
  onClose,
  onSave,
}) => {
  const [title, setTitle] = useState('');
  const [dueAt, setDueAt] = useState(getDefaultDueDateTime());
  const [notes, setNotes] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    if (!open) return;
    setError('');
    if (editingReminder) {
      setTitle(editingReminder.title);
      setDueAt(editingReminder.dueAt);
      setNotes(editingReminder.notes);
    } else if (sourceScreenshot) {
      setTitle(sourceScreenshot.fields.name || sourceScreenshot.title);
      setDueAt(getDefaultDueDateTime());
      const parts = [
        sourceScreenshot.fields.requester ? `From: ${sourceScreenshot.fields.requester}` : '',
        sourceScreenshot.fields.dueDate ? `Mentioned due: ${sourceScreenshot.fields.dueDate}` : '',
        sourceScreenshot.fields.address || sourceScreenshot.fields.place || '',
        sourceScreenshot.fields.route
          ? `${sourceScreenshot.fields.route} · Gate ${sourceScreenshot.fields.gate || 'TBA'}`
          : '',
      ].filter(Boolean);
      setNotes(parts.join(' · '));
    } else {
      setTitle('');
      setDueAt(getDefaultDueDateTime());
      setNotes('');
    }
  }, [open, sourceScreenshot, editingReminder]);

  if (!open) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) {
      setError('Enter a reminder title.');
      return;
    }
    if (!dueAt) {
      setError('Pick a date and time for this reminder.');
      return;
    }
    const now = new Date().toISOString();
    const reminder: ReminderItem = editingReminder
      ? {
          ...editingReminder,
          title: title.trim().slice(0, 160),
          dueAt,
          notes: notes.trim().slice(0, 500),
          updatedAt: now,
        }
      : {
          id: `rem-${Date.now().toString(36)}`,
          ownerId,
          screenshotId: sourceScreenshot?.id || '',
          title: title.trim().slice(0, 160),
          dueAt,
          completed: false,
          notes: notes.trim().slice(0, 500),
          createdAt: now,
          updatedAt: now,
        };
    onSave(reminder, !editingReminder);
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label={editingReminder ? 'Edit Reminder' : 'Set Reminder'}
    >
      <div className="w-full max-w-md bg-white rounded-xl border border-slate-200 overflow-hidden shadow-xl">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
          <div className="flex items-center gap-2">
            <Bell className="w-4 h-4 text-slate-700" />
            <h2 className="text-base font-semibold text-slate-900">
              {editingReminder ? 'Edit Reminder' : 'Set Reminder'}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close reminder modal"
            className="p-1.5 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          <div>
            <label
              htmlFor="reminder-title"
              className="block text-xs font-medium text-slate-600 mb-1.5"
            >
              Reminder title
            </label>
            <input
              id="reminder-title"
              type="text"
              value={title}
              maxLength={160}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g. Send expense receipts to Maya"
              className="w-full px-3 py-2 text-sm text-slate-900 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
            />
          </div>

          <div>
            <label
              htmlFor="reminder-due"
              className="block text-xs font-medium text-slate-600 mb-1.5"
            >
              Alert date and time
            </label>
            <input
              id="reminder-due"
              type="datetime-local"
              value={dueAt}
              onChange={(e) => setDueAt(e.target.value)}
              className="w-full px-3 py-2 text-sm font-mono text-slate-900 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
            />
          </div>

          <div>
            <label
              htmlFor="reminder-notes"
              className="block text-xs font-medium text-slate-600 mb-1.5"
            >
              Notes
            </label>
            <textarea
              id="reminder-notes"
              rows={3}
              value={notes}
              maxLength={500}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Optional context from screenshot..."
              className="w-full px-3 py-2 text-sm text-slate-900 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
            />
          </div>

          {error && <p className="text-xs text-red-600">{error}</p>}

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 text-xs font-medium text-slate-600 hover:text-slate-900 rounded-lg"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors"
            >
              {editingReminder ? 'Update Reminder' : 'Save Reminder'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
