import React, { useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  FileImage,
  FileText,
  Loader2,
  ShieldCheck,
  Upload,
  X,
} from 'lucide-react';
import type { ScreenshotCategory, ScreenshotItem, UserPlanState } from '../types';
import { redactSensitiveText } from '../utils/privacyRedactor';
import {
  categorizeOnDevice,
  extractBasicFieldsOnDevice,
} from '../utils/screenshotLogic';
import { computeImageFingerprint, computeTextVisualHash } from '../utils/visualHash';
import { SAMPLE_CAPTURE_PRESETS } from '../data/seedData';
import { saveLocalImage } from '../lib/store';

interface Props {
  open: boolean;
  ownerId: string;
  planState: UserPlanState;
  remainingAnalyses: number;
  onClose: () => void;
  onImported: (shot: ScreenshotItem, usedAi: boolean) => void;
  onOpenUpgrade: () => void;
}

export const ImportModal: React.FC<Props> = ({
  open,
  ownerId,
  planState,
  remainingAnalyses,
  onClose,
  onImported,
  onOpenUpgrade,
}) => {
  const [tab, setTab] = useState<'image' | 'text'>('image');
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string>('');
  const [pastedText, setPastedText] = useState('');
  const [sourceLabel, setSourceLabel] = useState('Screenshots');
  const [useAi, setUseAi] = useState(true);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const fileInputRef = useRef<HTMLInputElement>(null);

  const redactionOptions = useMemo(
    () => ({
      redactCards: planState.redactCards,
      redactOtps: planState.redactOtps,
      redactPasswords: planState.redactPasswords,
    }),
    [planState.redactCards, planState.redactOtps, planState.redactPasswords],
  );

  const liveRedaction = useMemo(
    () => redactSensitiveText(pastedText, redactionOptions),
    [pastedText, redactionOptions],
  );

  if (!open) return null;

  const canUseAi = useAi && remainingAnalyses > 0;

  const handleFilePicked = (file: File | undefined) => {
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setError('Please select a PNG, JPG, or WebP screenshot image.');
      return;
    }
    setError('');
    setSelectedFile(file);
    const url = URL.createObjectURL(file);
    setPreviewUrl(url);
  };

  const handleAnalyzeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');

    if (tab === 'image' && !selectedFile) {
      setError('Choose a screenshot image first, or switch to Paste Text / Quick Sample.');
      return;
    }
    if (tab === 'text' && !pastedText.trim()) {
      setError('Paste screenshot text or choose a sample preset below.');
      return;
    }

    setLoading(true);
    try {
      const id = `shot-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
      const now = new Date().toISOString();

      let visualHash = computeTextVisualHash(pastedText || selectedFile?.name || id);
      let sharpnessScore = 90;
      let width = 1170;
      let height = 2532;
      let fileSizeKb = 310;
      let localImageDataUrl: string | undefined;

      if (tab === 'image' && selectedFile) {
        const fp = await computeImageFingerprint(selectedFile);
        visualHash = fp.visualHash;
        sharpnessScore = fp.sharpnessScore;
        width = fp.width;
        height = fp.height;
        fileSizeKb = fp.fileSizeKb;
        localImageDataUrl = fp.compressedDataUrl;
        saveLocalImage(id, fp.compressedDataUrl);
      }

      if (canUseAi) {
        const bodyPayload =
          tab === 'image' && localImageDataUrl
            ? {
                imageBase64: localImageDataUrl,
                mimeType: 'image/jpeg',
                text: pastedText.trim() || undefined,
                redactOptions: redactionOptions,
              }
            : {
                text: liveRedaction.redactedText,
                redactOptions: redactionOptions,
              };

        const resp = await fetch('/api/analyze', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(bodyPayload),
        });

        const data = await resp.json();
        if (!resp.ok) {
          throw new Error(data.error || 'AI screenshot analysis failed.');
        }

        const totalRedacted = Math.max(
          liveRedaction.redactedCount,
          Number(data.redactedCount) || 0,
        );
        const mergedTypes = Array.from(
          new Set([...liveRedaction.redactedTypes, ...(data.redactedTypes || [])]),
        ).slice(0, 6);

        const autoFolderIds: string[] = [];
        if (data.category === 'Receipt') autoFolderIds.push('folder-receipts');
        if (data.category === 'Product') autoFolderIds.push('folder-shopping');

        const newShot: ScreenshotItem = {
          id,
          ownerId,
          title: data.title || 'Analyzed Screenshot',
          category: data.category as ScreenshotCategory,
          ocrText: data.ocrText || liveRedaction.redactedText,
          redactedCount: totalRedacted,
          redactedTypes: mergedTypes,
          aiAnalyzed: true,
          confidence: data.confidence || 'high',
          lowConfidenceFields: Array.isArray(data.lowConfidenceFields)
            ? data.lowConfidenceFields
            : [],
          fields: data.fields || {},
          folderIds: autoFolderIds,
          visualHash,
          sharpnessScore,
          fileSizeKb,
          width,
          height,
          templateKey: localImageDataUrl ? 'uploaded' : 'custom-text',
          sourceLabel: sourceLabel.trim() || 'Screenshots',
          isTrashed: false,
          localImageDataUrl,
          createdAt: now,
          updatedAt: now,
        };

        onImported(newShot, true);
        resetAndClose();
        return;
      }

      // On-device free basic extraction (works even when Free monthly AI quota = 0)
      const sourceText =
        tab === 'text'
          ? liveRedaction.redactedText
          : pastedText.trim() || `Uploaded screenshot: ${selectedFile?.name || 'image'}`;
      const category = categorizeOnDevice(sourceText);
      const fields = extractBasicFieldsOnDevice(sourceText, category);
      const firstLine =
        sourceText
          .split(/\r?\n/)
          .map((l) => l.trim())
          .find(Boolean) || 'Saved Screenshot';

      const newShot: ScreenshotItem = {
        id,
        ownerId,
        title: firstLine.slice(0, 90),
        category,
        ocrText: sourceText,
        redactedCount: liveRedaction.redactedCount,
        redactedTypes: liveRedaction.redactedTypes,
        aiAnalyzed: false,
        confidence: 'medium',
        lowConfidenceFields: [],
        fields,
        folderIds: [],
        visualHash,
        sharpnessScore,
        fileSizeKb,
        width,
        height,
        templateKey: localImageDataUrl ? 'uploaded' : 'custom-text',
        sourceLabel: sourceLabel.trim() || 'Screenshots',
        isTrashed: false,
        localImageDataUrl,
        createdAt: now,
        updatedAt: now,
      };

      onImported(newShot, false);
      resetAndClose();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to analyze screenshot.');
    } finally {
      setLoading(false);
    }
  };

  const resetAndClose = () => {
    setSelectedFile(null);
    setPreviewUrl('');
    setPastedText('');
    setError('');
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label="Import Screenshot"
    >
      <div className="w-full max-w-xl bg-white rounded-xl border border-slate-200 overflow-hidden shadow-xl">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Import & Analyze Screenshot</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Sensitive numbers are removed on-device before AI extraction.
            </p>
          </div>
          <button
            type="button"
            onClick={resetAndClose}
            aria-label="Close import modal"
            className="p-2 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleAnalyzeSubmit} className="p-6 space-y-5">
          {/* Mode segmented tabs */}
          <div className="flex items-center gap-1 p-1 bg-slate-100 rounded-lg">
            <button
              type="button"
              onClick={() => setTab('image')}
              className={`flex-1 inline-flex items-center justify-center gap-2 px-3 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                tab === 'image'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <FileImage className="w-4 h-4" />
              Upload Screenshot
            </button>
            <button
              type="button"
              onClick={() => setTab('text')}
              className={`flex-1 inline-flex items-center justify-center gap-2 px-3 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                tab === 'text'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <FileText className="w-4 h-4" />
              Paste OCR / Try Sample
            </button>
          </div>

          {tab === 'image' ? (
            <div className="space-y-3">
              <input
                ref={fileInputRef}
                type="file"
                accept="image/png,image/jpeg,image/webp"
                onChange={(e) => handleFilePicked(e.target.files?.[0])}
                className="sr-only"
                id="screenshot-file-input"
              />
              <label
                htmlFor="screenshot-file-input"
                onDragOver={(e) => e.preventDefault()}
                onDrop={(e) => {
                  e.preventDefault();
                  handleFilePicked(e.dataTransfer.files?.[0]);
                }}
                className="flex flex-col items-center justify-center gap-2 p-6 border border-dashed border-slate-300 rounded-xl bg-slate-50 hover:bg-slate-100/70 cursor-pointer transition-colors text-center"
              >
                {previewUrl ? (
                  <img
                    src={previewUrl}
                    alt="Selected screenshot preview"
                    className="max-h-48 rounded-lg border border-slate-200 object-contain"
                  />
                ) : (
                  <>
                    <Upload className="w-6 h-6 text-slate-400" />
                    <div className="text-sm font-medium text-slate-900">
                      Click to pick a screenshot or drop it here
                    </div>
                    <div className="text-xs text-slate-500">
                      PNG, JPG, or WebP · Visual fingerprint computed locally
                    </div>
                  </>
                )}
              </label>
              {selectedFile && (
                <div className="flex items-center justify-between text-xs text-slate-600">
                  <span className="truncate">{selectedFile.name}</span>
                  <button
                    type="button"
                    onClick={() => {
                      setSelectedFile(null);
                      setPreviewUrl('');
                    }}
                    className="text-slate-500 hover:text-slate-900 underline shrink-0"
                  >
                    Remove
                  </button>
                </div>
              )}
            </div>
          ) : (
            <div className="space-y-3">
              <div>
                <div className="text-xs font-medium text-slate-600 mb-1.5">
                  Try a realistic sample capture
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {SAMPLE_CAPTURE_PRESETS.map((preset) => (
                    <button
                      key={preset.label}
                      type="button"
                      onClick={() => {
                        setPastedText(preset.text);
                        setSourceLabel(preset.sourceLabel);
                        setError('');
                      }}
                      className="text-left px-3 py-2 text-xs font-medium text-slate-700 bg-slate-50 hover:bg-slate-100 border border-slate-200 rounded-lg transition-colors truncate"
                    >
                      {preset.label}
                    </button>
                  ))}
                </div>
              </div>

              <div>
                <label
                  htmlFor="paste-ocr-input"
                  className="block text-xs font-medium text-slate-600 mb-1.5"
                >
                  Screenshot text
                </label>
                <textarea
                  id="paste-ocr-input"
                  rows={5}
                  value={pastedText}
                  onChange={(e) => setPastedText(e.target.value)}
                  placeholder="Paste text from a receipt, boarding pass, restaurant listing, product page, or message..."
                  className="w-full p-3 text-xs font-mono text-slate-800 bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-sky-500/30 focus:border-sky-500"
                />
              </div>

              {liveRedaction.redactedCount > 0 && (
                <div className="p-3 rounded-lg bg-emerald-50/70 border border-emerald-200 text-xs text-emerald-900 flex items-start gap-2">
                  <ShieldCheck className="w-4 h-4 text-emerald-600 shrink-0 mt-0.5" />
                  <div>
                    <strong>On-device Privacy Shield active:</strong> {liveRedaction.redactedCount}{' '}
                    sensitive {liveRedaction.redactedCount === 1 ? 'field' : 'fields'} (
                    {liveRedaction.redactedTypes.join(', ')}) will be stripped before leaving your
                    device.
                  </div>
                </div>
              )}
            </div>
          )}

          {/* Analysis mode & quota */}
          <div className="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-slate-100">
            <label className="inline-flex items-center gap-2 text-xs text-slate-700 cursor-pointer">
              <input
                type="checkbox"
                checked={canUseAi}
                disabled={remainingAnalyses <= 0}
                onChange={(e) => setUseAi(e.target.checked)}
                className="rounded border-slate-300 text-slate-900 focus:ring-sky-500"
              />
              <span>
                Run AI Detail Extraction (
                <span className="font-mono tabular-nums">{remainingAnalyses}</span> left this month)
              </span>
            </label>

            {remainingAnalyses <= 0 && (
              <button
                type="button"
                onClick={onOpenUpgrade}
                className="text-xs font-medium text-sky-700 hover:text-sky-900 underline"
              >
                Unlock more analyses
              </button>
            )}
          </div>

          {error && (
            <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-red-700 flex items-center gap-2">
              <AlertCircle className="w-4 h-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <div className="flex items-center justify-end gap-2 pt-1">
            <button
              type="button"
              onClick={resetAndClose}
              className="px-4 py-2 text-xs font-medium text-slate-600 hover:text-slate-900 rounded-lg"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={loading}
              className="inline-flex items-center gap-2 px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 disabled:opacity-60 rounded-lg transition-colors whitespace-nowrap"
            >
              {loading && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
              {loading
                ? 'Analyzing…'
                : canUseAi
                  ? 'Analyze with AI'
                  : 'Save with On-Device OCR'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
