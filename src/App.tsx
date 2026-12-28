import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Bell,
  FolderKanban,
  LayoutGrid,
  Menu,
  Search,
  Settings,
  Sparkles,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import type {
  AppScreen,
  FolderItem,
  ReminderItem,
  ScreenshotItem,
  UserPlanState,
} from './types';
import {
  backupWorkspaceToCloud,
  clearLocalState,
  deleteFolderFromCloud,
  deleteReminderFromCloud,
  deleteScreenshotFromCloud,
  ensureUserProfileInCloud,
  initFirebaseBoot,
  loadCloudWorkspace,
  loadLocalState,
  saveLocalState,
  signInWithGoogle,
  signOutAccount,
  subscribeAuth,
  syncFolderToCloud,
  syncPlanToCloud,
  syncReminderToCloud,
  syncScreenshotToCloud,
} from './lib/store';
import { buildIcsContent, findDuplicateGroups } from './utils/screenshotLogic';
import { LibraryView } from './components/views/LibraryView';
import { SearchView } from './components/views/SearchView';
import { RemindersView } from './components/views/RemindersView';
import { CollectionsView } from './components/views/CollectionsView';
import { CleanUpView } from './components/views/CleanUpView';
import { SettingsView } from './components/views/SettingsView';
import { DetailInspector } from './components/DetailInspector';
import { ImportModal } from './components/ImportModal';
import { ReminderModal } from './components/ReminderModal';
import { UpgradeModal } from './components/UpgradeModal';
import { FirstScanModal } from './components/FirstScanModal';

const NAV_ITEMS: Array<{ id: AppScreen; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { id: 'library', label: 'Library', icon: LayoutGrid },
  { id: 'search', label: 'Search', icon: Search },
  { id: 'reminders', label: 'Reminders', icon: Bell },
  { id: 'collections', label: 'Collections', icon: FolderKanban },
  { id: 'cleanup', label: 'Clean Up', icon: Trash2 },
  { id: 'settings', label: 'Settings', icon: Settings },
];

const SCREEN_TITLES: Record<AppScreen, string> = {
  library: 'Library',
  search: 'Search',
  reminders: 'Reminders',
  collections: 'Collections',
  cleanup: 'Clean Up',
  settings: 'Settings',
};

export default function App() {
  const initial = useMemo(() => loadLocalState(), []);
  const [screen, setScreen] = useState<AppScreen>('library');
  const [screenshots, setScreenshots] = useState<ScreenshotItem[]>(initial.screenshots);
  const [folders, setFolders] = useState<FolderItem[]>(initial.folders);
  const [reminders, setReminders] = useState<ReminderItem[]>(initial.reminders);
  const [planState, setPlanState] = useState<UserPlanState>(initial.planState);

  const [activeFolderFilter, setActiveFolderFilter] = useState<string | null>(null);
  const [selectedShotId, setSelectedShotId] = useState<string | null>(null);
  const [importOpen, setImportOpen] = useState(false);
  const [upgradeOpen, setUpgradeOpen] = useState(false);
  const [firstScanOpen, setFirstScanOpen] = useState(false);
  const [reminderModalState, setReminderModalState] = useState<{
    open: boolean;
    sourceShot: ScreenshotItem | null;
    editing: ReminderItem | null;
  }>({ open: false, sourceShot: null, editing: null });

  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [toast, setToast] = useState<{ text: string; actionLabel?: string; onAction?: () => void } | null>(null);

  // Firebase Auth state
  const [user, setUser] = useState<User | null>(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [syncStatus, setSyncStatus] = useState('Local device only');

  // Show toast helper (quiet action notification for <10s core loop)
  const showToast = (text: string, actionLabel?: string, onAction?: () => void) => {
    setToast({ text, actionLabel, onAction });
  };

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 5000);
    return () => clearTimeout(t);
  }, [toast]);

  // Boot Firebase connection check + auth listener
  useEffect(() => {
    initFirebaseBoot();
    const unsub = subscribeAuth(async (firebaseUser) => {
      setUser(firebaseUser);
      setAuthLoading(false);
      if (firebaseUser) {
        setSyncStatus('Connected to Cloud Firestore');
        try {
          const cloudPlan = await ensureUserProfileInCloud(firebaseUser, planState);
          setPlanState(cloudPlan);
          saveLocalState({ planState: cloudPlan });

          const cloudData = await loadCloudWorkspace(firebaseUser);
          if (cloudData) {
            setScreenshots(cloudData.screenshots);
            setFolders(cloudData.folders);
            setReminders(cloudData.reminders);
            saveLocalState(cloudData);
            setSyncStatus('Synced with Cloud Firestore');
          }
        } catch (err) {
          console.error('Cloud load error:', err);
          setSyncStatus('Cloud sync paused');
        }
      } else {
        setSyncStatus('Local device only');
      }
    });
    return unsub;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Persist local state on updates
  useEffect(() => {
    saveLocalState({ screenshots, folders, reminders, planState });
  }, [screenshots, folders, reminders, planState]);

  const ownerId = user?.uid || 'demo';
  const duplicateGroups = useMemo(() => findDuplicateGroups(screenshots, 8), [screenshots]);
  const duplicateExtraCount = useMemo(
    () => duplicateGroups.reduce((acc, g) => acc + (g.items.length - 1), 0),
    [duplicateGroups],
  );
  const activeRemindersCount = useMemo(
    () => reminders.filter((r) => !r.completed).length,
    [reminders],
  );
  const trashedScreenshots = useMemo(
    () => screenshots.filter((s) => s.isTrashed),
    [screenshots],
  );

  const selectedShot = useMemo(
    () => screenshots.find((s) => s.id === selectedShotId) || null,
    [screenshots, selectedShotId],
  );

  const aiLimit = (planState.plan === 'pro' ? 300 : 20) + planState.bonusAnalyses;
  const remainingAnalyses = Math.max(0, aiLimit - planState.aiAnalysesUsed);

  const canAutoSync = Boolean(user && planState.cloudBackupEnabled);

  // Handlers
  const handleImportedShot = (newShot: ScreenshotItem, usedAi: boolean) => {
    setScreenshots((prev) => [newShot, ...prev]);
    if (usedAi) {
      const nextUsed = planState.aiAnalysesUsed + 1;
      setPlanState((prev) => ({ ...prev, aiAnalysesUsed: nextUsed }));
      if (canAutoSync && user) {
        void syncPlanToCloud(user, { aiAnalysesUsed: nextUsed }, 'usage').catch(console.error);
      }
    }
    if (canAutoSync && user) {
      void syncScreenshotToCloud(user, newShot, true).catch(console.error);
    }

    // Core loop notification (<10s from capture to action)
    const actionHint =
      newShot.category === 'Event' || newShot.category === 'Flight'
        ? 'Add to Calendar'
        : newShot.category === 'Task'
          ? 'Set Reminder'
          : 'Inspect';

    showToast(
      `${newShot.category} found: ${newShot.title}`,
      actionHint,
      () => {
        if (newShot.category === 'Task') {
          setReminderModalState({ open: true, sourceShot: newShot, editing: null });
        } else {
          setSelectedShotId(newShot.id);
        }
      },
    );
  };

  const handleUpdateShot = (updated: ScreenshotItem, mode: 'details' | 'folders') => {
    setScreenshots((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
    if (canAutoSync && user) {
      void syncScreenshotToCloud(user, updated, false, mode).catch(console.error);
    }
    showToast('Changes saved.');
  };

  const handleTrashShots = (ids: string[]) => {
    const idSet = new Set(ids);
    const now = new Date().toISOString();
    setScreenshots((prev) =>
      prev.map((s) => {
        if (!idSet.has(s.id)) return s;
        const next = { ...s, isTrashed: true, updatedAt: now };
        if (canAutoSync && user) {
          void syncScreenshotToCloud(user, next, false, 'trash').catch(console.error);
        }
        return next;
      }),
    );
    if (selectedShotId && idSet.has(selectedShotId)) {
      setSelectedShotId(null);
    }
    showToast(`Moved ${ids.length} ${ids.length === 1 ? 'screenshot' : 'screenshots'} to Trash.`);
  };

  const handleRestoreShot = (id: string) => {
    const now = new Date().toISOString();
    setScreenshots((prev) =>
      prev.map((s) => {
        if (s.id !== id) return s;
        const next = { ...s, isTrashed: false, updatedAt: now };
        if (canAutoSync && user) {
          void syncScreenshotToCloud(user, next, false, 'trash').catch(console.error);
        }
        return next;
      }),
    );
    showToast('Screenshot restored to Library.');
  };

  const handleEmptyTrash = () => {
    const toDelete = screenshots.filter((s) => s.isTrashed);
    setScreenshots((prev) => prev.filter((s) => !s.isTrashed));
    if (canAutoSync && user) {
      toDelete.forEach((s) => {
        void deleteScreenshotFromCloud(user, s.id).catch(console.error);
      });
    }
    showToast('Trash emptied permanently.');
  };

  const handleBulkAssignFolder = (ids: string[], folderId: string) => {
    const idSet = new Set(ids);
    const now = new Date().toISOString();
    setScreenshots((prev) =>
      prev.map((s) => {
        if (!idSet.has(s.id)) return s;
        if (s.folderIds.includes(folderId)) return s;
        const next = {
          ...s,
          folderIds: [...s.folderIds, folderId].slice(0, 10),
          updatedAt: now,
        };
        if (canAutoSync && user) {
          void syncScreenshotToCloud(user, next, false, 'folders').catch(console.error);
        }
        return next;
      }),
    );
    const folderName = folders.find((f) => f.id === folderId)?.name || 'folder';
    showToast(`Added ${ids.length} screenshots to ${folderName}.`);
  };

  const handlePrimaryAction = (shot: ScreenshotItem) => {
    if (shot.category === 'Place') {
      const query = encodeURIComponent(
        [shot.fields.name || shot.title, shot.fields.address].filter(Boolean).join(', '),
      );
      const a = document.createElement('a');
      a.href = `https://www.google.com/maps/search/?api=1&query=${query}`;
      a.target = '_blank';
      a.rel = 'noopener noreferrer';
      a.click();
      showToast(`Opened ${shot.fields.name || shot.title} in Google Maps.`);
      return;
    }

    if (shot.category === 'Product') {
      if (!shot.folderIds.includes('folder-shopping')) {
        handleUpdateShot(
          {
            ...shot,
            folderIds: [...shot.folderIds, 'folder-shopping'].slice(0, 10),
            updatedAt: new Date().toISOString(),
          },
          'folders',
        );
      }
      showToast(`Saved ${shot.fields.name || shot.title} (${shot.fields.price || 'price noted'}) to Shopping List.`);
      return;
    }

    if (shot.category === 'Receipt') {
      if (!shot.folderIds.includes('folder-receipts')) {
        handleUpdateShot(
          {
            ...shot,
            folderIds: [...shot.folderIds, 'folder-receipts'].slice(0, 10),
            updatedAt: new Date().toISOString(),
          },
          'folders',
        );
      }
      showToast(`Saved ${shot.fields.shop || shot.title} (${shot.fields.total || ''}) to Receipts.`);
      return;
    }

    if (shot.category === 'Event' || shot.category === 'Flight') {
      const ics = buildIcsContent(shot);
      const blob = new Blob([ics], { type: 'text/calendar;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${shot.id}.ics`;
      a.click();
      URL.revokeObjectURL(url);
      showToast(`Calendar invite (.ics) downloaded for ${shot.title}.`);
      return;
    }

    if (shot.category === 'Task') {
      setReminderModalState({ open: true, sourceShot: shot, editing: null });
      return;
    }

    // Other -> Copy text
    navigator.clipboard?.writeText(shot.ocrText).catch(() => {});
    showToast('Extracted text copied to clipboard.');
  };

  // Reminders handlers
  const handleSaveReminder = (rem: ReminderItem, isNew: boolean) => {
    setReminders((prev) =>
      isNew ? [rem, ...prev] : prev.map((r) => (r.id === rem.id ? rem : r)),
    );
    if (canAutoSync && user) {
      void syncReminderToCloud(user, rem, isNew).catch(console.error);
    }
    showToast(isNew ? `Reminder set: ${rem.title}` : 'Reminder updated.');
  };

  const handleToggleReminder = (id: string) => {
    const now = new Date().toISOString();
    setReminders((prev) =>
      prev.map((r) => {
        if (r.id !== id) return r;
        const next = { ...r, completed: !r.completed, updatedAt: now };
        if (canAutoSync && user) {
          void syncReminderToCloud(user, next, false).catch(console.error);
        }
        return next;
      }),
    );
  };

  const handleDeleteReminder = (id: string) => {
    setReminders((prev) => prev.filter((r) => r.id !== id));
    if (canAutoSync && user) {
      void deleteReminderFromCloud(user, id).catch(console.error);
    }
    showToast('Reminder deleted.');
  };

  // Folder handlers
  const handleCreateFolder = (name: string) => {
    const now = new Date().toISOString();
    const folder: FolderItem = {
      id: `folder-${Date.now().toString(36)}`,
      ownerId,
      name: name.slice(0, 80),
      kind: 'manual',
      isSystem: false,
      createdAt: now,
      updatedAt: now,
    };
    setFolders((prev) => [...prev, folder]);
    if (canAutoSync && user) {
      void syncFolderToCloud(user, folder, true).catch(console.error);
    }
    showToast(`Created folder "${folder.name}".`);
  };

  const handleRenameFolder = (id: string, name: string) => {
    const now = new Date().toISOString();
    setFolders((prev) =>
      prev.map((f) => {
        if (f.id !== id) return f;
        const next = { ...f, name: name.slice(0, 80), updatedAt: now };
        if (canAutoSync && user) {
          void syncFolderToCloud(user, next, false).catch(console.error);
        }
        return next;
      }),
    );
    showToast(`Renamed folder to "${name}".`);
  };

  const handleMergeFolders = (sourceId: string, targetId: string) => {
    const now = new Date().toISOString();
    setScreenshots((prev) =>
      prev.map((s) => {
        if (!s.folderIds.includes(sourceId)) return s;
        const nextIds = Array.from(
          new Set(s.folderIds.filter((f) => f !== sourceId).concat(targetId)),
        ).slice(0, 10);
        const next = { ...s, folderIds: nextIds, updatedAt: now };
        if (canAutoSync && user) {
          void syncScreenshotToCloud(user, next, false, 'folders').catch(console.error);
        }
        return next;
      }),
    );
    setFolders((prev) => prev.filter((f) => f.id !== sourceId));
    if (canAutoSync && user) {
      void deleteFolderFromCloud(user, sourceId).catch(console.error);
    }
    showToast('Folders merged.');
  };

  const handleDeleteFolder = (id: string) => {
    setFolders((prev) => prev.filter((f) => f.id !== id));
    setScreenshots((prev) =>
      prev.map((s) =>
        s.folderIds.includes(id)
          ? { ...s, folderIds: s.folderIds.filter((f) => f !== id) }
          : s,
      ),
    );
    if (canAutoSync && user) {
      void deleteFolderFromCloud(user, id).catch(console.error);
    }
    showToast('Folder removed.');
  };

  // Plan & Cloud handlers
  const handleActivatePro = (cycle: 'monthly' | 'annual') => {
    const trialEndsAt = new Date(Date.now() + 7 * 24 * 3600 * 1000).toISOString();
    const patch: Partial<UserPlanState> = {
      plan: 'pro',
      billingCycle: cycle,
      trialEndsAt,
      cloudBackupEnabled: Boolean(user),
    };
    setPlanState((prev) => ({ ...prev, ...patch }));
    if (user) {
      void syncPlanToCloud(user, patch, 'plan').catch(console.error);
    }
    showToast('7-Day SnapVault Pro trial activated.');
  };

  const handleSwitchToFree = () => {
    const patch: Partial<UserPlanState> = {
      plan: 'free',
      trialEndsAt: '',
      cloudBackupEnabled: false,
    };
    setPlanState((prev) => ({ ...prev, ...patch }));
    if (user) {
      void syncPlanToCloud(user, patch, 'plan').catch(console.error);
    }
    showToast('Switched back to Free plan.');
  };

  const handleWatchRewardedAd = () => {
    if (planState.rewardedAdsToday >= 2) return;
    const patch = {
      rewardedAdsToday: planState.rewardedAdsToday + 1,
      bonusAnalyses: planState.bonusAnalyses + 5,
    };
    setPlanState((prev) => ({ ...prev, ...patch }));
    if (user) {
      void syncPlanToCloud(user, patch, 'usage').catch(console.error);
    }
    showToast('Unlocked +5 extra AI screenshot analyses.');
  };

  const handleUsePlainWordSearch = () => {
    const nextUsed = planState.plainWordSearchesUsed + 1;
    setPlanState((prev) => ({ ...prev, plainWordSearchesUsed: nextUsed }));
    if (user) {
      void syncPlanToCloud(user, { plainWordSearchesUsed: nextUsed }, 'usage').catch(console.error);
    }
  };

  const handleUpdatePrivacy = (patch: Partial<UserPlanState>) => {
    setPlanState((prev) => ({ ...prev, ...patch }));
    if (user) {
      void syncPlanToCloud(user, patch, 'privacy').catch(console.error);
    }
  };

  const handleSignIn = async () => {
    try {
      const signedInUser = await signInWithGoogle();
      setSyncStatus('Connected to Cloud Firestore');
      showToast(`Signed in as ${signedInUser.email || signedInUser.displayName}`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Google Sign-In was cancelled.');
    }
  };

  const handleSignOut = async () => {
    await signOutAccount();
    setSyncStatus('Local device only');
    showToast('Signed out.');
  };

  const handleBackupNow = async () => {
    if (!user) return;
    try {
      setSyncStatus('Syncing…');
      await ensureUserProfileInCloud(user, planState);
      await backupWorkspaceToCloud(user, screenshots, folders, reminders);
      setSyncStatus(`Last synced at ${new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`);
      showToast('Library backed up to Firebase Firestore.');
    } catch (err) {
      setSyncStatus('Sync failed');
      showToast(err instanceof Error ? err.message : 'Cloud backup failed.');
    }
  };

  const handleDeleteEverything = () => {
    clearLocalState();
    setScreenshots([]);
    setReminders([]);
    setSelectedShotId(null);
    showToast('All local screenshots and reminders deleted.');
  };

  const navigateTo = (next: AppScreen) => {
    setScreen(next);
    setMobileNavOpen(false);
  };

  const renderSidebarNav = () => (
    <div className="flex flex-col h-full">
      <div className="px-5 py-5 border-b border-slate-200 flex items-center justify-between">
        <button
          type="button"
          onClick={() => {
            setActiveFolderFilter(null);
            navigateTo('library');
          }}
          className="text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap"
          style={{ fontFamily: 'var(--font-display)' }}
        >
          SnapVault
        </button>
        <button
          type="button"
          onClick={() => setMobileNavOpen(false)}
          aria-label="Close navigation menu"
          className="lg:hidden p-1.5 text-slate-500 hover:text-slate-900 rounded-lg"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      <nav className="flex-1 px-3 py-4 space-y-1" aria-label="Main navigation">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = screen === item.id;
          const count =
            item.id === 'reminders' && activeRemindersCount > 0
              ? activeRemindersCount
              : item.id === 'cleanup' && duplicateExtraCount > 0
                ? duplicateExtraCount
                : null;

          return (
            <button
              key={item.id}
              type="button"
              onClick={() => navigateTo(item.id)}
              aria-current={active ? 'page' : undefined}
              className={`w-full flex items-center justify-between px-3 py-2.5 text-sm font-medium rounded-lg transition-colors whitespace-nowrap ${
                active
                  ? 'bg-slate-900 text-white'
                  : 'text-slate-600 hover:text-slate-900 hover:bg-slate-100'
              }`}
            >
              <span className="flex items-center gap-3">
                <Icon className={`w-4 h-4 ${active ? 'text-white' : 'text-slate-400'}`} />
                {item.label}
              </span>
              {count !== null && (
                <span
                  className={`font-mono tabular-nums text-xs ${
                    active ? 'text-slate-300' : 'text-slate-500'
                  }`}
                >
                  {count}
                </span>
              )}
            </button>
          );
        })}
      </nav>

      {/* Bottom plan quota widget */}
      <div className="p-4 border-t border-slate-200 space-y-3">
        <div className="space-y-1.5">
          <div className="flex items-center justify-between text-xs">
            <span className="font-medium text-slate-700">
              {planState.plan === 'pro' ? 'Pro Plan' : 'Free Plan'}
            </span>
            <span className="font-mono tabular-nums text-slate-500">
              {remainingAnalyses} / {aiLimit} AI left
            </span>
          </div>
          <div className="w-full h-1.5 bg-slate-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-slate-900"
              style={{
                width: `${Math.min(100, Math.round((planState.aiAnalysesUsed / Math.max(1, aiLimit)) * 100))}%`,
              }}
            />
          </div>
        </div>

        <button
          type="button"
          onClick={() => {
            setMobileNavOpen(false);
            setUpgradeOpen(true);
          }}
          className="w-full inline-flex items-center justify-center gap-1.5 px-3 py-2 text-xs font-medium text-slate-800 bg-slate-100 hover:bg-slate-200 rounded-lg transition-colors whitespace-nowrap"
        >
          <Sparkles className="w-3.5 h-3.5 text-sky-600" />
          {planState.plan === 'pro' ? 'Manage Pro Plan' : 'Upgrade to Pro'}
        </button>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-[#0F172A] flex">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:block w-64 shrink-0 bg-white border-r border-slate-200 sticky top-0 h-screen">
        {renderSidebarNav()}
      </aside>

      {/* Mobile Drawer */}
      {mobileNavOpen && (
        <div className="fixed inset-0 z-40 lg:hidden flex">
          <div className="w-64 bg-white h-full border-r border-slate-200 shadow-xl">
            {renderSidebarNav()}
          </div>
          <button
            type="button"
            aria-label="Close menu backdrop"
            onClick={() => setMobileNavOpen(false)}
            className="flex-1 bg-slate-900/30"
          />
        </div>
      )}

      {/* Main workspace viewport */}
      <div className="flex-1 min-w-0 flex flex-col">
        {/* Strict SaaS Top Bar: Contextual breadcrumb on left, 1 primary CTA on right */}
        <header className="sticky top-0 z-30 bg-white/95 backdrop-blur-xs border-b border-slate-200 px-4 sm:px-8 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileNavOpen(true)}
              aria-label="Open navigation menu"
              className="lg:hidden p-2 -ml-2 text-slate-600 hover:text-slate-900 hover:bg-slate-100 rounded-lg"
            >
              <Menu className="w-5 h-5" />
            </button>
            <h1 className="text-base sm:text-lg font-semibold text-slate-900 truncate">
              {SCREEN_TITLES[screen]}
            </h1>
          </div>

          <div className="flex items-center gap-3 shrink-0">
            <button
              type="button"
              onClick={() => setImportOpen(true)}
              className="inline-flex items-center gap-2 px-4 py-2 text-xs font-medium text-white bg-slate-900 hover:bg-slate-800 rounded-lg transition-colors whitespace-nowrap shrink-0"
            >
              <Upload className="w-3.5 h-3.5" />
              Import Screenshot
            </button>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-8 max-w-6xl w-full mx-auto">
          {screen === 'library' && (
            <LibraryView
              screenshots={screenshots}
              folders={folders}
              planState={planState}
              duplicateCount={duplicateExtraCount}
              activeFolderFilter={activeFolderFilter}
              onClearFolderFilter={() => setActiveFolderFilter(null)}
              onSelectShot={(s) => setSelectedShotId(s.id)}
              onPrimaryAction={handlePrimaryAction}
              onBulkTrash={handleTrashShots}
              onBulkAssignFolder={handleBulkAssignFolder}
              onOpenImport={() => setImportOpen(true)}
              onOpenUpgrade={() => setUpgradeOpen(true)}
              onOpenFirstScan={() => setFirstScanOpen(true)}
            />
          )}

          {screen === 'search' && (
            <SearchView
              screenshots={screenshots}
              planState={planState}
              onSelectShot={(s) => setSelectedShotId(s.id)}
              onUsePlainWordSearch={handleUsePlainWordSearch}
              onOpenUpgrade={() => setUpgradeOpen(true)}
            />
          )}

          {screen === 'reminders' && (
            <RemindersView
              reminders={reminders}
              screenshots={screenshots}
              onToggleComplete={handleToggleReminder}
              onEdit={(rem) =>
                setReminderModalState({ open: true, sourceShot: null, editing: rem })
              }
              onDelete={handleDeleteReminder}
              onCreateNew={() =>
                setReminderModalState({ open: true, sourceShot: null, editing: null })
              }
              onOpenShot={(shot) => setSelectedShotId(shot.id)}
            />
          )}

          {screen === 'collections' && (
            <CollectionsView
              folders={folders}
              screenshots={screenshots}
              planState={planState}
              onCreateFolder={handleCreateFolder}
              onRenameFolder={handleRenameFolder}
              onMergeFolders={handleMergeFolders}
              onDeleteFolder={handleDeleteFolder}
              onOpenFolderInLibrary={(folderId) => {
                setActiveFolderFilter(folderId);
                setScreen('library');
              }}
              onOpenUpgrade={() => setUpgradeOpen(true)}
            />
          )}

          {screen === 'cleanup' && (
            <CleanUpView
              duplicateGroups={duplicateGroups}
              trashedScreenshots={trashedScreenshots}
              planState={planState}
              onMoveToTrash={handleTrashShots}
              onRestoreFromTrash={handleRestoreShot}
              onEmptyTrash={handleEmptyTrash}
              onOpenUpgrade={() => setUpgradeOpen(true)}
            />
          )}

          {screen === 'settings' && (
            <SettingsView
              user={user}
              authLoading={authLoading}
              syncStatus={syncStatus}
              planState={planState}
              screenshots={screenshots}
              onSignIn={handleSignIn}
              onSignOut={handleSignOut}
              onBackupNow={handleBackupNow}
              onUpdatePrivacy={handleUpdatePrivacy}
              onOpenUpgrade={() => setUpgradeOpen(true)}
              onDeleteEverything={handleDeleteEverything}
            />
          )}
        </main>
      </div>

      {/* Modals & Inspectors */}
      <DetailInspector
        shot={selectedShot}
        folders={folders}
        onClose={() => setSelectedShotId(null)}
        onUpdate={handleUpdateShot}
        onDelete={(id) => handleTrashShots([id])}
        onPrimaryAction={handlePrimaryAction}
        onOpenReminderModal={(shot) =>
          setReminderModalState({ open: true, sourceShot: shot, editing: null })
        }
      />

      <ImportModal
        open={importOpen}
        ownerId={ownerId}
        planState={planState}
        remainingAnalyses={remainingAnalyses}
        onClose={() => setImportOpen(false)}
        onImported={handleImportedShot}
        onOpenUpgrade={() => {
          setImportOpen(false);
          setUpgradeOpen(true);
        }}
      />

      <ReminderModal
        open={reminderModalState.open}
        sourceScreenshot={reminderModalState.sourceShot}
        editingReminder={reminderModalState.editing}
        ownerId={ownerId}
        onClose={() => setReminderModalState({ open: false, sourceShot: null, editing: null })}
        onSave={handleSaveReminder}
      />

      <UpgradeModal
        open={upgradeOpen}
        planState={planState}
        onClose={() => setUpgradeOpen(false)}
        onActivatePro={handleActivatePro}
        onSwitchToFree={handleSwitchToFree}
        onWatchRewardedAd={handleWatchRewardedAd}
      />

      <FirstScanModal
        open={firstScanOpen}
        screenshots={screenshots}
        onClose={() => setFirstScanOpen(false)}
        onOpenShot={(shot) => setSelectedShotId(shot.id)}
      />

      {/* Quiet bottom action toast */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-5 right-5 z-50 max-w-md bg-slate-900 text-white px-4 py-3 rounded-xl shadow-lg flex items-center gap-3 text-xs"
        >
          <span className="leading-snug">{toast.text}</span>
          {toast.actionLabel && toast.onAction && (
            <button
              type="button"
              onClick={() => {
                toast.onAction?.();
                setToast(null);
              }}
              className="font-semibold text-sky-300 hover:text-sky-200 underline whitespace-nowrap shrink-0"
            >
              {toast.actionLabel}
            </button>
          )}
          <button
            type="button"
            onClick={() => setToast(null)}
            aria-label="Dismiss notification"
            className="text-slate-400 hover:text-white shrink-0"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}
    </div>
  );
}
