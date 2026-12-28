import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Cloud,
  Download,
  LogIn,
  LogOut,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import type { ScreenshotItem, UserPlanState } from '../../types';
import { redactSensitiveText } from '../../utils/privacyRedactor';
import { buildReceiptsCsv } from '../../utils/screenshotLogic';

interface Props {
  user: User | null;
  authLoading: boolean;
  syncStatus: string;
  planState: UserPlanState;
  screenshots: ScreenshotItem[];
  onSignIn: () => void;
  onSignOut: () => void;
  onBackupNow: () => void;
  onUpdatePrivacy: (patch: Partial<UserPlanState>) => void;
  onOpenUpgrade: () => void;
  onDeleteEverything: () => void;
}

export const SettingsView: React.FC<Props> = ({
  user,
  authLoading,
  syncStatus,
  planState,
  screenshots,
  onSignIn,
  onSignOut,
  onBackupNow,
  onUpdatePrivacy,
  onOpenUpgrade,
  onDeleteEverything,
}) => {
  const [testInput, setTestInput] = useState(
    'Card 4532 0151 1283 0366 · OTP code: 849201 · password=MySecret26',
  );
  const [confirmReset, setConfirmReset] = useState(false);

  const isPro = planState.plan === 'pro';
  const aiLimit = (isPro ? 300 : 20) + planState.bonusAnalyses;

  const testRedaction = useMemo(
    () =>
      redactSensitiveText(testInput, {
        redactCards: planState.redactCards,
        redactOtps: planState.redactOtps,
        redactPasswords: planState.redactPasswords,
      }),
    [testInput, planState.redactCards, planState.redactOtps, planState.redactPasswords],
  );

  const handleExportJson = () => {
    const payload = JSON.stringify(
      screenshots.map(({ localImageDataUrl: _img, ...rest }) => rest),
      null,
      2,
    );
    const blob = new Blob([payload], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'snapvault-library-export.json';
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleExportCsv = () => {
    const csv = buildReceiptsCsv(screenshots);
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'snapvault-receipts.csv';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-6 max-w-3xl">
      {/* Account & Cloud Sync */}
      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <div className="flex items-start justify-between gap-4">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <Cloud className="w-4 h-4 text-slate-600" />
              <h2 className="text-base font-semibold text-slate-900">
                Account & Cross-Device Cloud Sync
              </h2>
            </div>
            <p className="text-xs text-slate-500">
              Sign in with Google to back up your structured library, folders, and reminders to
              Firebase Firestore across devices.
            </p>
          </div>
          {user ? (
            <button
              type="button"
              onClick={onSignOut}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 border border-slate-200 hover:bg-slate-50 rounded-lg whitespace-nowrap shrink-0"
            >
              <LogOut className="w-3.5 h-3.5" />
              Sign Out
            </button>
          ) : (
            <button
              type="button"
              disabled={authLoading}
              onClick={onSignIn}
              className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 disabled:opacity-50 rounded-lg whitespace-nowrap shrink-0"
            >
              <LogIn className="w-3.5 h-3.5" />
              Sign in with Google
            </button>
          )}
        </div>

        {user && (
          <div className="pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3 text-xs">
            <div>
              <div className="font-medium text-slate-900">{user.displayName || 'Signed in'}</div>
              <div className="text-slate-500">
                {user.email} · {syncStatus}
              </div>
            </div>
            <div className="flex items-center gap-2">
              <label className="inline-flex items-center gap-2 text-slate-700 cursor-pointer">
                <input
                  type="checkbox"
                  checked={planState.cloudBackupEnabled}
                  onChange={(e) => {
                    if (!isPro && e.target.checked) {
                      onOpenUpgrade();
                      return;
                    }
                    onUpdatePrivacy({ cloudBackupEnabled: e.target.checked });
                  }}
                  className="rounded border-slate-300 text-slate-900"
                />
                <span>Auto-sync changes</span>
              </label>
              <button
                type="button"
                onClick={onBackupNow}
                className="px-3 py-1.5 font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg whitespace-nowrap"
              >
                Sync Now
              </button>
            </div>
          </div>
        )}
      </section>

      {/* Usage & Plan Quotas */}
      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <div className="flex items-center justify-between gap-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Plan & Monthly Limits</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Current plan: <strong className="text-slate-800">{isPro ? 'SnapVault Pro' : 'Free'}</strong>
            </p>
          </div>
          <button
            type="button"
            onClick={onOpenUpgrade}
            className="px-3.5 py-2 text-xs font-medium text-slate-800 bg-slate-100 hover:bg-slate-200 rounded-lg whitespace-nowrap"
          >
            {isPro ? 'Manage Plan' : 'Upgrade to Pro'}
          </button>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-2">
          <div className="space-y-1.5">
            <div className="flex justify-between text-xs">
              <span className="text-slate-600">AI Detail Analyses</span>
              <span className="font-mono tabular-nums font-medium text-slate-900">
                {planState.aiAnalysesUsed} / {aiLimit}
              </span>
            </div>
            <div className="h-2 bg-slate-100 rounded-full overflow-hidden">
              <div
                className="h-full bg-slate-900"
                style={{ width: `${Math.min(100, Math.round((planState.aiAnalysesUsed / Math.max(1, aiLimit)) * 100))}%` }}
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <div className="flex justify-between text-xs">
              <span className="text-slate-600">Plain-Word AI Searches</span>
              <span className="font-mono tabular-nums font-medium text-slate-900">
                {isPro ? `${planState.plainWordSearchesUsed} / 50` : 'Pro only'}
              </span>
            </div>
            <div className="h-2 bg-slate-100 rounded-full overflow-hidden">
              <div
                className="h-full bg-sky-600"
                style={{ width: isPro ? `${Math.min(100, Math.round((planState.plainWordSearchesUsed / 50) * 100))}%` : '0%' }}
              />
            </div>
          </div>
        </div>
      </section>

      {/* On-Device Privacy Shield */}
      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <div className="flex items-center gap-2">
          <ShieldCheck className="w-4 h-4 text-emerald-600" />
          <h2 className="text-base font-semibold text-slate-900">On-Device Privacy Shield</h2>
        </div>
        <p className="text-xs text-slate-500 leading-relaxed">
          Before text is ever sent for AI field extraction, SnapVault automatically strips sensitive
          patterns locally. Server requests use zero-retention mode and are discarded immediately.
        </p>

        <div className="space-y-2.5 pt-1 text-xs">
          <label className="flex items-center justify-between py-1.5 cursor-pointer">
            <span className="text-slate-800">Strip payment card numbers (Luhn-validated)</span>
            <input
              type="checkbox"
              checked={planState.redactCards}
              onChange={(e) => onUpdatePrivacy({ redactCards: e.target.checked })}
              className="rounded border-slate-300 text-slate-900"
            />
          </label>
          <label className="flex items-center justify-between py-1.5 cursor-pointer border-t border-slate-100">
            <span className="text-slate-800">Strip one-time verification codes (OTP / 2FA)</span>
            <input
              type="checkbox"
              checked={planState.redactOtps}
              onChange={(e) => onUpdatePrivacy({ redactOtps: e.target.checked })}
              className="rounded border-slate-300 text-slate-900"
            />
          </label>
          <label className="flex items-center justify-between py-1.5 cursor-pointer border-t border-slate-100">
            <span className="text-slate-800">Strip passwords, tokens, and API secrets</span>
            <input
              type="checkbox"
              checked={planState.redactPasswords}
              onChange={(e) => onUpdatePrivacy({ redactPasswords: e.target.checked })}
              className="rounded border-slate-300 text-slate-900"
            />
          </label>
        </div>

        {/* Live privacy verification sandbox */}
        <div className="pt-3 border-t border-slate-100 space-y-2">
          <label htmlFor="privacy-tester" className="block text-xs font-medium text-slate-700">
            Verify redaction live
          </label>
          <input
            id="privacy-tester"
            type="text"
            value={testInput}
            onChange={(e) => setTestInput(e.target.value)}
            className="w-full px-3 py-2 text-xs font-mono text-slate-800 bg-slate-50 border border-slate-200 rounded-lg"
          />
          <div className="p-2.5 rounded-lg bg-slate-900 text-slate-100 text-xs font-mono break-all">
            {testRedaction.redactedText || '—'}
          </div>
        </div>
      </section>

      {/* Export & Delete Everything */}
      <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
        <h2 className="text-base font-semibold text-slate-900">Data Control</h2>
        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={handleExportJson}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 border border-slate-200 hover:bg-slate-50 rounded-lg"
          >
            <Download className="w-3.5 h-3.5" />
            Export Library JSON
          </button>
          <button
            type="button"
            onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 border border-slate-200 hover:bg-slate-50 rounded-lg"
          >
            <Download className="w-3.5 h-3.5" />
            Export Receipts CSV
          </button>
        </div>

        <div className="pt-4 border-t border-slate-100 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <div className="text-xs font-semibold text-red-700">Delete Everything</div>
            <p className="text-xs text-slate-500 mt-0.5">
              Clears all saved screenshots, folders, and reminders from local storage.
            </p>
          </div>
          {!confirmReset ? (
            <button
              type="button"
              onClick={() => setConfirmReset(true)}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-red-700 bg-red-50 hover:bg-red-100 rounded-lg self-start whitespace-nowrap"
            >
              <Trash2 className="w-3.5 h-3.5" />
              Delete Everything
            </button>
          ) : (
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setConfirmReset(false)}
                className="px-3 py-1.5 text-xs text-slate-600 hover:text-slate-900"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onDeleteEverything();
                  setConfirmReset(false);
                }}
                className="px-3.5 py-1.5 text-xs font-medium text-white bg-red-600 hover:bg-red-700 rounded-lg"
              >
                Confirm Delete All
              </button>
            </div>
          )}
        </div>
      </section>
    </div>
  );
};
