import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  Bell,
  Calendar,
  Check,
  Copy,
  ExternalLink,
  FolderPlus,
  MapPin,
  Receipt,
  ShieldCheck,
  ShoppingBag,
  Trash2,
  X,
} from 'lucide-react';
import {
  SCREENSHOT_CATEGORIES,
  type ExtractedFields,
  type FolderItem,
  type ScreenshotCategory,
  type ScreenshotItem,
} from '../types';
import { getPrimaryActionLabel } from '../utils/screenshotLogic';
import { ScreenshotPreview } from './ScreenshotPreview';

interface Props {
  shot: ScreenshotItem | null;
  folders: FolderItem[];
  onClose: () => void;
  onUpdate: (updated: ScreenshotItem, mode: 'details' | 'folders') => void;
  onDelete: (id: string) => void;
  onPrimaryAction: (shot: ScreenshotItem) => void;
  onOpenReminderModal: (shot: ScreenshotItem) => void;
}

const CATEGORY_FIELDS: Record<ScreenshotCategory, Array<{ key: keyof ExtractedFields; label: string }>> = {
  Place: [
    { key: 'name', label: 'Place name' },
    { key: 'address', label: 'Address' },
    { key: 'hours', label: 'Opening hours' },
    { key: 'phone', label: 'Phone' },
  ],
  Product: [
    { key: 'name', label: 'Product name' },
    { key: 'price', label: 'Price' },
    { key: 'shop', label: 'Shop / retailer' },
    { key: 'links', label: 'Product link' },
  ],
  Event: [
    { key: 'name', label: 'Event name' },
    { key: 'date', label: 'Date' },
    { key: 'time', label: 'Time' },
    { key: 'place', label: 'Venue / location' },
  ],
  Flight: [
    { key: 'flightNumber', label: 'Flight number' },
    { key: 'route', label: 'Route' },
    { key: 'date', label: 'Date' },
    { key: 'time', label: 'Departure time' },
    { key: 'gate', label: 'Gate' },
    { key: 'seat', label: 'Seat' },
  ],
  Task: [
    { key: 'name', label: 'Task description' },
    { key: 'dueDate', label: 'Due date' },
    { key: 'requester', label: 'Who asked' },
  ],
  Receipt: [
    { key: 'shop', label: 'Merchant / shop' },
    { key: 'total', label: 'Total amount' },
    { key: 'date', label: 'Purchase date' },
  ],
  Other: [
    { key: 'links', label: 'Link' },
    { key: 'phone', label: 'Phone number' },
    { key: 'email', label: 'Email address' },
  ],
};

export const DetailInspector: React.FC<Props> = ({
  shot,
  folders,
  onClose,
  onUpdate,
  onDelete,
  onPrimaryAction,
  onOpenReminderModal,
}) => {
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState<ScreenshotCategory>('Other');
  const [fields, setFields] = useState<ExtractedFields>({});
  const [ocrText, setOcrText] = useState('');
  const [lowConf, setLowConf] = useState<string[]>([]);
  const [dirty, setDirty] = useState(false);
  const [copiedOcr, setCopiedOcr] = useState(false);

  useEffect(() => {
    if (shot) {
      setTitle(shot.title);
      setCategory(shot.category);
      setFields({ ...shot.fields });
      setOcrText(shot.ocrText);
      setLowConf([...shot.lowConfidenceFields]);
      setDirty(false);
      setCopiedOcr(false);
    }
  }, [shot]);

  if (!shot) return null;

  const fieldDefs = CATEGORY_FIELDS[category];
  const primaryLabel = getPrimaryActionLabel(category);

  const handleFieldChange = (key: keyof ExtractedFields, value: string) => {
    setFields((prev) => ({ ...prev, [key]: value }));
    setLowConf((prev) => prev.filter((k) => k !== key));
    setDirty(true);
  };

  const handleConfirmField = (key: string) => {
    const nextLow = lowConf.filter((k) => k !== key);
    setLowConf(nextLow);
    onUpdate(
      {
        ...shot,
        title: title.trim() || shot.title,
        category,
        fields,
        ocrText,
        lowConfidenceFields: nextLow,
        confidence: nextLow.length === 0 ? 'high' : shot.confidence,
        updatedAt: new Date().toISOString(),
      },
      'details',
    );
    setDirty(false);
  };

  const handleSaveChanges = (e: React.FormEvent) => {
    e.preventDefault();
    onUpdate(
      {
        ...shot,
        title: title.trim() || shot.title,
        category,
        fields,
        ocrText,
        lowConfidenceFields: lowConf,
        confidence: lowConf.length === 0 ? 'high' : shot.confidence,
        updatedAt: new Date().toISOString(),
      },
      'details',
    );
    setDirty(false);
  };

  const handleToggleFolder = (folderId: string) => {
    const exists = shot.folderIds.includes(folderId);
    const nextFolders = exists
      ? shot.folderIds.filter((f) => f !== folderId)
      : [...shot.folderIds, folderId].slice(0, 10);
    onUpdate(
      {
        ...shot,
        folderIds: nextFolders,
        updatedAt: new Date().toISOString(),
      },
      'folders',
    );
  };

  const handleCopyOcr = async () => {
    try {
      await navigator.clipboard.writeText(ocrText);
      setCopiedOcr(true);
      setTimeout(() => setCopiedOcr(false), 1800);
    } catch {
      // Clipboard fallback ignored silently
    }
  };

  const renderPrimaryIcon = () => {
    switch (category) {
      case 'Place':
        return <MapPin className="w-4 h-4" />;
      case 'Product':
        return <ShoppingBag className="w-4 h-4" />;
      case 'Event':
      case 'Flight':
        return <Calendar className="w-4 h-4" />;
      case 'Task':
        return <Bell className="w-4 h-4" />;
      case 'Receipt':
        return <Receipt className="w-4 h-4" />;
      default:
        return <ExternalLink className="w-4 h-4" />;
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex justify-end bg-slate-900/35 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label={`Screenshot details: ${shot.title}`}
    >
      <div className="w-full max-w-4xl bg-white h-full overflow-y-auto border-l border-slate-200 flex flex-col">
        {/* Top inspector bar */}
        <div className="sticky top-0 z-10 flex items-center justify-between gap-4 px-6 py-4 bg-white border-b border-slate-200">
          <div className="min-w-0">
            <div className="text-xs text-slate-500 flex items-center gap-1.5">
              <span>{category}</span>
              <span aria-hidden="true">·</span>
              <span>{shot.sourceLabel}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono tabular-nums">{shot.fileSizeKb} KB</span>
            </div>
            <h2 className="text-lg font-semibold text-slate-900 truncate mt-0.5">{title}</h2>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => onDelete(shot.id)}
              aria-label={`Delete ${shot.title}`}
              className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-medium text-red-700 hover:bg-red-50 rounded-lg transition-colors whitespace-nowrap"
            >
              <Trash2 className="w-4 h-4" />
              Delete
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close detail inspector"
              className="p-2 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg transition-colors"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Two-column body */}
        <div className="flex-1 p-6 grid grid-cols-1 lg:grid-cols-12 gap-8">
          {/* Left column: Screenshot preview & quick actions */}
          <div className="lg:col-span-5 space-y-5">
            <ScreenshotPreview shot={{ ...shot, category, fields, title, ocrText }} size="detail" />

            <div className="space-y-2.5">
              <button
                type="button"
                onClick={() => onPrimaryAction({ ...shot, category, fields, title, ocrText })}
                className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 text-sm font-medium text-white bg-slate-900 rounded-lg hover:bg-slate-800 transition-colors"
              >
                {renderPrimaryIcon()}
                {primaryLabel}
              </button>

              {category !== 'Task' && (
                <button
                  type="button"
                  onClick={() => onOpenReminderModal({ ...shot, category, fields, title })}
                  className="w-full inline-flex items-center justify-center gap-2 px-4 py-2 text-sm font-medium text-slate-700 bg-white border border-slate-200 rounded-lg hover:bg-slate-50 transition-colors"
                >
                  <Bell className="w-4 h-4 text-slate-500" />
                  Create Reminder from Screenshot
                </button>
              )}
            </div>

            {shot.redactedCount > 0 && (
              <div className="p-3.5 rounded-lg bg-slate-50 border border-slate-200 text-xs text-slate-700 flex items-start gap-2.5">
                <ShieldCheck className="w-4 h-4 text-emerald-600 shrink-0 mt-0.5" />
                <div>
                  <div className="font-medium text-slate-900">
                    Privacy Shield removed {shot.redactedCount} sensitive{' '}
                    {shot.redactedCount === 1 ? 'item' : 'items'} on-device
                  </div>
                  <div className="text-slate-500 mt-0.5">
                    Scrubbed before AI extraction: {shot.redactedTypes.join(', ')}
                  </div>
                </div>
              </div>
            )}
          </div>

          {/* Right column: Structured fields, folders, OCR */}
          <div className="lg:col-span-7 space-y-6">
            <form onSubmit={handleSaveChanges} className="space-y-5">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label
                    htmlFor="detail-title"
                    className="block text-xs font-medium text-slate-600 mb-1.5"
                  >
                    Title
                  </label>
                  <input
                    id="detail-title"
                    type="text"
                    value={title}
                    maxLength={160}
                    onChange={(e) => {
                      setTitle(e.target.value);
                      setDirty(true);
                    }}
                    className="w-full px-3 py-2 text-sm text-slate-900 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
                  />
                </div>

                <div>
                  <label
                    htmlFor="detail-category"
                    className="block text-xs font-medium text-slate-600 mb-1.5"
                  >
                    Category
                  </label>
                  <select
                    id="detail-category"
                    value={category}
                    onChange={(e) => {
                      setCategory(e.target.value as ScreenshotCategory);
                      setDirty(true);
                    }}
                    className="w-full px-3 pr-8 py-2 text-sm text-slate-900 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
                  >
                    {SCREENSHOT_CATEGORIES.map((c) => (
                      <option key={c} value={c}>
                        {c}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div>
                <div className="flex items-center justify-between mb-2">
                  <h3 className="text-sm font-semibold text-slate-900">Extracted Details</h3>
                  {!shot.aiAnalyzed && (
                    <span className="text-xs text-slate-500">On-device basic extraction</span>
                  )}
                </div>

                <div className="space-y-3">
                  {fieldDefs.map(({ key, label }) => {
                    const needsCheck = lowConf.includes(key);
                    return (
                      <div key={key}>
                        <div className="flex items-center justify-between mb-1">
                          <label
                            htmlFor={`field-${key}`}
                            className="text-xs font-medium text-slate-600"
                          >
                            {label}
                          </label>
                          {needsCheck && (
                            <div className="flex items-center gap-2 text-xs text-amber-700">
                              <span className="inline-flex items-center gap-1 font-medium">
                                <AlertCircle className="w-3.5 h-3.5" />
                                Check this
                              </span>
                              <button
                                type="button"
                                onClick={() => handleConfirmField(key)}
                                className="underline hover:text-amber-900 font-medium"
                              >
                                Confirm
                              </button>
                            </div>
                          )}
                        </div>
                        <input
                          id={`field-${key}`}
                          type="text"
                          value={fields[key] || ''}
                          placeholder={`Enter ${label.toLowerCase()}`}
                          onChange={(e) => handleFieldChange(key, e.target.value)}
                          className={`w-full px-3 py-2 text-sm text-slate-900 bg-white border rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 ${
                            needsCheck
                              ? 'border-amber-400 bg-amber-50/30'
                              : 'border-slate-200 focus:border-sky-500'
                          }`}
                        />
                      </div>
                    );
                  })}
                </div>
              </div>

              {dirty && (
                <div className="flex items-center justify-end gap-2 pt-1">
                  <button
                    type="button"
                    onClick={() => {
                      setTitle(shot.title);
                      setCategory(shot.category);
                      setFields({ ...shot.fields });
                      setOcrText(shot.ocrText);
                      setDirty(false);
                    }}
                    className="px-3.5 py-2 text-xs font-medium text-slate-600 hover:text-slate-900 rounded-lg"
                  >
                    Discard
                  </button>
                  <button
                    type="submit"
                    className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium text-white bg-sky-600 hover:bg-sky-700 rounded-lg transition-colors"
                  >
                    <Check className="w-3.5 h-3.5" />
                    Save Changes
                  </button>
                </div>
              )}
            </form>

            {/* Folders assignment */}
            <div className="pt-5 border-t border-slate-200">
              <div className="flex items-center gap-2 mb-3">
                <FolderPlus className="w-4 h-4 text-slate-500" />
                <h3 className="text-sm font-semibold text-slate-900">Folders</h3>
              </div>
              <div className="flex flex-wrap gap-2">
                {folders.map((folder) => {
                  const active = shot.folderIds.includes(folder.id);
                  return (
                    <button
                      key={folder.id}
                      type="button"
                      onClick={() => handleToggleFolder(folder.id)}
                      className={`px-3 py-1.5 text-xs font-medium rounded-lg border transition-colors whitespace-nowrap ${
                        active
                          ? 'bg-slate-900 text-white border-slate-900'
                          : 'bg-white text-slate-700 border-slate-200 hover:bg-slate-50'
                      }`}
                    >
                      {active ? '✓ ' : '+ '}
                      {folder.name}
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Full OCR Text */}
            <div className="pt-5 border-t border-slate-200">
              <div className="flex items-center justify-between mb-2">
                <h3 className="text-sm font-semibold text-slate-900">Extracted OCR Text</h3>
                <button
                  type="button"
                  onClick={handleCopyOcr}
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 text-xs font-medium text-slate-600 hover:text-slate-900 hover:bg-slate-100 rounded-md transition-colors"
                >
                  {copiedOcr ? <Check className="w-3.5 h-3.5 text-emerald-600" /> : <Copy className="w-3.5 h-3.5" />}
                  {copiedOcr ? 'Copied' : 'Copy text'}
                </button>
              </div>
              <textarea
                aria-label="Extracted OCR Text"
                rows={5}
                value={ocrText}
                maxLength={8000}
                onChange={(e) => {
                  setOcrText(e.target.value);
                  setDirty(true);
                }}
                className="w-full p-3 text-xs font-mono text-slate-700 bg-slate-50 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:bg-white leading-relaxed"
              />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
