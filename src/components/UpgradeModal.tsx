import React, { useState } from 'react';
import { Check, PlayCircle, ShieldCheck, X } from 'lucide-react';
import type { UserPlanState } from '../types';

interface Props {
  open: boolean;
  planState: UserPlanState;
  onClose: () => void;
  onActivatePro: (cycle: 'monthly' | 'annual') => void;
  onSwitchToFree: () => void;
  onWatchRewardedAd: () => void;
}

const PLAN_MATRIX = [
  { feature: 'On-device OCR, folders & keyword search', free: 'Unlimited', pro: 'Unlimited' },
  { feature: 'Automatic AI detail extraction', free: '20 / month', pro: '300 / month' },
  { feature: 'Natural language plain-word search', free: '—', pro: '50 / month' },
  { feature: 'Reminders from screenshots', free: 'From 20 analyzed', pro: 'Unlimited' },
  { feature: 'Duplicate & near-duplicate clean-up', free: 'Count preview', pro: 'Full clean-up' },
  { feature: 'Smart collections & receipt CSV export', free: 'Manual folders', pro: 'Full access' },
  { feature: 'Cloud backup & cross-device sync', free: '—', pro: '2 GB encrypted' },
  { feature: 'Ads', free: '1 native card', pro: 'None' },
];

export const UpgradeModal: React.FC<Props> = ({
  open,
  planState,
  onClose,
  onActivatePro,
  onSwitchToFree,
  onWatchRewardedAd,
}) => {
  const [billing, setBilling] = useState<'monthly' | 'annual'>(planState.billingCycle);

  if (!open) return null;

  const isPro = planState.plan === 'pro';
  const rewardedRemaining = Math.max(0, 2 - planState.rewardedAdsToday);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/45 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label="SnapVault Plans and Upgrade"
    >
      <div className="w-full max-w-2xl bg-white rounded-xl border border-slate-200 overflow-hidden shadow-xl max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between px-6 py-5 border-b border-slate-200">
          <div>
            <h2 className="text-lg font-semibold text-slate-900">
              {isPro ? 'SnapVault Pro Active' : 'Upgrade to SnapVault Pro'}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Start a 7-day free trial. Cancel anytime. Built for heavy screenshot organizers.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close upgrade modal"
            className="p-2 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-6 space-y-6">
          {/* Billing cycle switcher */}
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 p-4 rounded-xl bg-slate-50 border border-slate-200">
            <div>
              <div className="text-xs text-slate-500">Pro Plan · 7-day free trial</div>
              <div className="mt-1 flex items-baseline gap-2">
                <span className="text-2xl font-bold font-mono tabular-nums text-slate-900">
                  {billing === 'annual' ? '$29.99' : '$4.99'}
                </span>
                <span className="text-xs text-slate-600">
                  {billing === 'annual' ? '/ year ($2.50/mo · Save 50%)' : '/ month'}
                </span>
              </div>
            </div>

            <div className="inline-flex items-center gap-1 p-1 bg-slate-200/70 rounded-lg self-start">
              <button
                type="button"
                onClick={() => setBilling('monthly')}
                className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                  billing === 'monthly'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                Monthly
              </button>
              <button
                type="button"
                onClick={() => setBilling('annual')}
                className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                  billing === 'annual'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                Annual (Save 50%)
              </button>
            </div>
          </div>

          {/* Comparison matrix */}
          <div className="overflow-x-auto border border-slate-200 rounded-xl">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="bg-slate-50 border-b border-slate-200 text-slate-600">
                  <th className="py-2.5 px-4 font-semibold">Capability</th>
                  <th className="py-2.5 px-4 font-semibold w-32">Free</th>
                  <th className="py-2.5 px-4 font-semibold text-slate-900 w-36">Pro</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {PLAN_MATRIX.map((row) => (
                  <tr key={row.feature}>
                    <td className="py-2.5 px-4 text-slate-800">{row.feature}</td>
                    <td className="py-2.5 px-4 text-slate-500 font-mono tabular-nums">
                      {row.free}
                    </td>
                    <td className="py-2.5 px-4 text-slate-900 font-medium font-mono tabular-nums">
                      {row.pro}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Action buttons */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pt-1">
            {!isPro ? (
              <>
                <button
                  type="button"
                  disabled={rewardedRemaining === 0}
                  onClick={() => {
                    onWatchRewardedAd();
                    onClose();
                  }}
                  className="inline-flex items-center justify-center gap-2 px-4 py-2.5 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 disabled:opacity-50 rounded-lg transition-colors whitespace-nowrap"
                >
                  <PlayCircle className="w-4 h-4 text-slate-500" />
                  Unlock +5 AI Analyses ({rewardedRemaining}/2 today)
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onActivatePro(billing);
                    onClose();
                  }}
                  className="inline-flex items-center justify-center gap-2 px-5 py-2.5 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors whitespace-nowrap"
                >
                  <Check className="w-4 h-4" />
                  Start 7-Day Free Pro Trial
                </button>
              </>
            ) : (
              <>
                <div className="inline-flex items-center gap-2 text-xs text-emerald-700">
                  <ShieldCheck className="w-4 h-4" />
                  Pro trial active · 300 AI analyses & 50 plain-word searches/mo unlocked
                </div>
                <button
                  type="button"
                  onClick={() => {
                    onSwitchToFree();
                    onClose();
                  }}
                  className="px-4 py-2 text-xs font-medium text-slate-700 border border-slate-200 hover:bg-slate-50 rounded-lg transition-colors whitespace-nowrap"
                >
                  Switch back to Free tier
                </button>
              </>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
