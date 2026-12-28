import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type Timestamp,
} from 'firebase/firestore';
import {
  onAuthStateChanged,
  signInWithPopup,
  signOut,
  type User,
} from 'firebase/auth';
import {
  auth,
  db,
  googleProvider,
  handleFirestoreError,
  OperationType,
  testFirestoreConnection,
} from './firebase';
import {
  FIELD_LIMITS,
  type FolderItem,
  type ReminderItem,
  type ScreenshotItem,
  type UserPlanState,
} from '../types';
import {
  DEFAULT_PLAN_STATE,
  INITIAL_FOLDERS,
  INITIAL_REMINDERS,
  INITIAL_SCREENSHOTS,
} from '../data/seedData';

const STORAGE_KEYS = {
  screenshots: 'snapvault_screenshots_v1',
  folders: 'snapvault_folders_v1',
  reminders: 'snapvault_reminders_v1',
  plan: 'snapvault_plan_v1',
  onboarded: 'snapvault_onboarded_v1',
  localImages: 'snapvault_local_images_v1',
};

export function sanitizeId(raw: string): string {
  const cleaned = raw.replace(/[^a-zA-Z0-9_-]/g, '').slice(0, FIELD_LIMITS.ID_MAX);
  return cleaned || `id-${Date.now()}`;
}

function toIsoString(value: unknown): string {
  if (typeof value === 'string') return value;
  if (value && typeof value === 'object' && 'toDate' in value) {
    return (value as Timestamp).toDate().toISOString();
  }
  return new Date().toISOString();
}

export function loadLocalImages(): Record<string, string> {
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.localImages);
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

export function saveLocalImage(id: string, dataUrl: string): void {
  try {
    const map = loadLocalImages();
    map[id] = dataUrl;
    // Cap stored local image previews to latest 15 so localStorage never overflows
    const entries = Object.entries(map).slice(-15);
    localStorage.setItem(STORAGE_KEYS.localImages, JSON.stringify(Object.fromEntries(entries)));
  } catch {
    // Ignore storage quota errors gracefully
  }
}

export function loadLocalState(): {
  screenshots: ScreenshotItem[];
  folders: FolderItem[];
  reminders: ReminderItem[];
  planState: UserPlanState;
  onboarded: boolean;
} {
  try {
    const localImages = loadLocalImages();
    const rawShots = localStorage.getItem(STORAGE_KEYS.screenshots);
    const rawFolders = localStorage.getItem(STORAGE_KEYS.folders);
    const rawReminders = localStorage.getItem(STORAGE_KEYS.reminders);
    const rawPlan = localStorage.getItem(STORAGE_KEYS.plan);
    const onboarded = localStorage.getItem(STORAGE_KEYS.onboarded) === 'true';

    const screenshots: ScreenshotItem[] = rawShots
      ? JSON.parse(rawShots).map((s: ScreenshotItem) => ({
          ...s,
          localImageDataUrl: s.localImageDataUrl || localImages[s.id],
        }))
      : INITIAL_SCREENSHOTS;

    const folders: FolderItem[] = rawFolders ? JSON.parse(rawFolders) : INITIAL_FOLDERS;
    const reminders: ReminderItem[] = rawReminders ? JSON.parse(rawReminders) : INITIAL_REMINDERS;
    const planState: UserPlanState = rawPlan
      ? { ...DEFAULT_PLAN_STATE, ...JSON.parse(rawPlan) }
      : DEFAULT_PLAN_STATE;

    return { screenshots, folders, reminders, planState, onboarded };
  } catch {
    return {
      screenshots: INITIAL_SCREENSHOTS,
      folders: INITIAL_FOLDERS,
      reminders: INITIAL_REMINDERS,
      planState: DEFAULT_PLAN_STATE,
      onboarded: false,
    };
  }
}

export function saveLocalState(data: {
  screenshots?: ScreenshotItem[];
  folders?: FolderItem[];
  reminders?: ReminderItem[];
  planState?: UserPlanState;
  onboarded?: boolean;
}): void {
  try {
    if (data.screenshots) {
      const compact = data.screenshots.map(({ localImageDataUrl: _img, ...rest }) => rest);
      localStorage.setItem(STORAGE_KEYS.screenshots, JSON.stringify(compact));
    }
    if (data.folders) {
      localStorage.setItem(STORAGE_KEYS.folders, JSON.stringify(data.folders));
    }
    if (data.reminders) {
      localStorage.setItem(STORAGE_KEYS.reminders, JSON.stringify(data.reminders));
    }
    if (data.planState) {
      localStorage.setItem(STORAGE_KEYS.plan, JSON.stringify(data.planState));
    }
    if (typeof data.onboarded === 'boolean') {
      localStorage.setItem(STORAGE_KEYS.onboarded, String(data.onboarded));
    }
  } catch {
    // Ignore localStorage quota exceptions
  }
}

export function clearLocalState(): void {
  try {
    Object.values(STORAGE_KEYS).forEach((k) => localStorage.removeItem(k));
  } catch {
    // ignore
  }
}

export function initFirebaseBoot(): void {
  void testFirestoreConnection();
}

export function subscribeAuth(callback: (user: User | null) => void): () => void {
  return onAuthStateChanged(auth, callback);
}

export async function signInWithGoogle(): Promise<User> {
  const result = await signInWithPopup(auth, googleProvider);
  return result.user;
}

export async function signOutAccount(): Promise<void> {
  await signOut(auth);
}

/**
 * Ensures /users/{uid} exists before any subcollection write (Master Gate invariant).
 */
export async function ensureUserProfileInCloud(
  user: User,
  localPlan: UserPlanState,
): Promise<UserPlanState> {
  const path = `users/${user.uid}`;
  const ref = doc(db, 'users', user.uid);
  try {
    const snap = await getDoc(ref);
    if (snap.exists()) {
      const d = snap.data();
      return {
        plan: d.plan === 'pro' ? 'pro' : 'free',
        billingCycle: d.billingCycle === 'monthly' ? 'monthly' : 'annual',
        trialEndsAt: typeof d.trialEndsAt === 'string' ? d.trialEndsAt : '',
        aiAnalysesUsed: Number(d.aiAnalysesUsed) || 0,
        plainWordSearchesUsed: Number(d.plainWordSearchesUsed) || 0,
        rewardedAdsToday: Number(d.rewardedAdsToday) || 0,
        bonusAnalyses: Number(d.bonusAnalyses) || 0,
        cloudBackupEnabled: Boolean(d.cloudBackupEnabled),
        redactCards: d.redactCards !== false,
        redactOtps: d.redactOtps !== false,
        redactPasswords: d.redactPasswords !== false,
      };
    }

    await setDoc(ref, {
      uid: user.uid,
      email: (user.email || 'user@snapvault.app').slice(0, 254),
      displayName: (user.displayName || 'SnapVault User').slice(0, 120),
      plan: localPlan.plan,
      billingCycle: localPlan.billingCycle,
      trialEndsAt: localPlan.trialEndsAt.slice(0, 40),
      aiAnalysesUsed: Math.max(0, Math.floor(localPlan.aiAnalysesUsed)),
      plainWordSearchesUsed: Math.max(0, Math.floor(localPlan.plainWordSearchesUsed)),
      rewardedAdsToday: Math.min(2, Math.max(0, Math.floor(localPlan.rewardedAdsToday))),
      bonusAnalyses: Math.max(0, Math.floor(localPlan.bonusAnalyses)),
      cloudBackupEnabled: Boolean(localPlan.cloudBackupEnabled),
      redactCards: Boolean(localPlan.redactCards),
      redactOtps: Boolean(localPlan.redactOtps),
      redactPasswords: Boolean(localPlan.redactPasswords),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    return localPlan;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function loadCloudWorkspace(user: User): Promise<{
  screenshots: ScreenshotItem[];
  folders: FolderItem[];
  reminders: ReminderItem[];
} | null> {
  const uid = user.uid;
  const localImages = loadLocalImages();
  try {
    const [shotsSnap, foldersSnap, remSnap] = await Promise.all([
      getDocs(
        query(
          collection(db, 'users', uid, 'screenshots'),
          where('ownerId', '==', uid),
          limit(100),
        ),
      ),
      getDocs(
        query(
          collection(db, 'users', uid, 'folders'),
          where('ownerId', '==', uid),
          limit(50),
        ),
      ),
      getDocs(
        query(
          collection(db, 'users', uid, 'reminders'),
          where('ownerId', '==', uid),
          limit(100),
        ),
      ),
    ]);

    if (shotsSnap.empty && foldersSnap.empty && remSnap.empty) {
      return null;
    }

    const screenshots: ScreenshotItem[] = shotsSnap.docs.map((d) => {
      const data = d.data();
      return {
        id: data.id,
        ownerId: data.ownerId,
        title: data.title,
        category: data.category,
        ocrText: data.ocrText,
        redactedCount: Number(data.redactedCount) || 0,
        redactedTypes: Array.isArray(data.redactedTypes) ? data.redactedTypes : [],
        aiAnalyzed: Boolean(data.aiAnalyzed),
        confidence: data.confidence || 'high',
        lowConfidenceFields: Array.isArray(data.lowConfidenceFields) ? data.lowConfidenceFields : [],
        fields: data.fields || {},
        folderIds: Array.isArray(data.folderIds) ? data.folderIds : [],
        visualHash: data.visualHash,
        sharpnessScore: Number(data.sharpnessScore) || 85,
        fileSizeKb: Number(data.fileSizeKb) || 300,
        width: Number(data.width) || 1170,
        height: Number(data.height) || 2532,
        templateKey: data.templateKey || 'custom-text',
        sourceLabel: data.sourceLabel || 'Screenshots',
        isTrashed: Boolean(data.isTrashed),
        localImageDataUrl: localImages[data.id],
        createdAt: toIsoString(data.createdAt),
        updatedAt: toIsoString(data.updatedAt),
      };
    });

    const folders: FolderItem[] = foldersSnap.docs.map((d) => {
      const data = d.data();
      return {
        id: data.id,
        ownerId: data.ownerId,
        name: data.name,
        kind: data.kind === 'smart' ? 'smart' : 'manual',
        isSystem: Boolean(data.isSystem),
        createdAt: toIsoString(data.createdAt),
        updatedAt: toIsoString(data.updatedAt),
      };
    });

    const reminders: ReminderItem[] = remSnap.docs.map((d) => {
      const data = d.data();
      return {
        id: data.id,
        ownerId: data.ownerId,
        screenshotId: data.screenshotId || '',
        title: data.title,
        dueAt: data.dueAt,
        completed: Boolean(data.completed),
        notes: data.notes || '',
        createdAt: toIsoString(data.createdAt),
        updatedAt: toIsoString(data.updatedAt),
      };
    });

    screenshots.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    return { screenshots, folders, reminders };
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, `users/${uid}/screenshots`);
  }
}

export async function syncScreenshotToCloud(
  user: User,
  shot: ScreenshotItem,
  isNew: boolean,
  updateMode: 'details' | 'folders' | 'trash' = 'details',
): Promise<void> {
  const uid = user.uid;
  const safeId = sanitizeId(shot.id);
  const path = `users/${uid}/screenshots/${safeId}`;
  const ref = doc(db, 'users', uid, 'screenshots', safeId);

  const sanitizedFields: Record<string, string> = {};
  Object.entries(shot.fields || {})
    .slice(0, 20)
    .forEach(([k, v]) => {
      if (typeof v === 'string' && v.trim()) {
        sanitizedFields[k] = v.trim().slice(0, 240);
      }
    });

  try {
    if (isNew) {
      await setDoc(ref, {
        id: safeId,
        ownerId: uid,
        title: (shot.title || 'Untitled Screenshot').slice(0, FIELD_LIMITS.TITLE_MAX),
        category: shot.category,
        ocrText: (shot.ocrText || '').slice(0, FIELD_LIMITS.OCR_MAX),
        redactedCount: Math.max(0, Math.min(500, Math.floor(shot.redactedCount || 0))),
        redactedTypes: (shot.redactedTypes || []).slice(0, FIELD_LIMITS.MAX_REDACTED_TYPES),
        aiAnalyzed: Boolean(shot.aiAnalyzed),
        confidence: shot.confidence || 'high',
        lowConfidenceFields: (shot.lowConfidenceFields || []).slice(
          0,
          FIELD_LIMITS.MAX_LOW_CONFIDENCE,
        ),
        fields: sanitizedFields,
        folderIds: (shot.folderIds || []).slice(0, FIELD_LIMITS.MAX_FOLDERS_PER_SHOT),
        visualHash: (shot.visualHash || 'a1b2c3d4e5f60718').slice(0, 128),
        sharpnessScore: Math.max(0, Math.min(100, Number(shot.sharpnessScore) || 85)),
        fileSizeKb: Math.max(0, Math.min(50000, Number(shot.fileSizeKb) || 300)),
        width: Math.max(1, Math.min(16000, Math.floor(shot.width || 1170))),
        height: Math.max(1, Math.min(16000, Math.floor(shot.height || 2532))),
        templateKey: (shot.templateKey || 'custom-text').slice(0, 64),
        sourceLabel: (shot.sourceLabel || 'Screenshots').slice(0, 80),
        isTrashed: Boolean(shot.isTrashed),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else if (updateMode === 'folders') {
      await updateDoc(ref, {
        folderIds: (shot.folderIds || []).slice(0, FIELD_LIMITS.MAX_FOLDERS_PER_SHOT),
        updatedAt: serverTimestamp(),
      });
    } else if (updateMode === 'trash') {
      await updateDoc(ref, {
        isTrashed: Boolean(shot.isTrashed),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, {
        title: (shot.title || 'Untitled Screenshot').slice(0, FIELD_LIMITS.TITLE_MAX),
        category: shot.category,
        fields: sanitizedFields,
        ocrText: (shot.ocrText || '').slice(0, FIELD_LIMITS.OCR_MAX),
        confidence: shot.confidence || 'high',
        lowConfidenceFields: (shot.lowConfidenceFields || []).slice(
          0,
          FIELD_LIMITS.MAX_LOW_CONFIDENCE,
        ),
        aiAnalyzed: Boolean(shot.aiAnalyzed),
        updatedAt: serverTimestamp(),
      });
    }
  } catch (error) {
    handleFirestoreError(error, isNew ? OperationType.CREATE : OperationType.UPDATE, path);
  }
}

export async function deleteScreenshotFromCloud(user: User, screenshotId: string): Promise<void> {
  const safeId = sanitizeId(screenshotId);
  const path = `users/${user.uid}/screenshots/${safeId}`;
  try {
    await deleteDoc(doc(db, 'users', user.uid, 'screenshots', safeId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function syncFolderToCloud(
  user: User,
  folder: FolderItem,
  isNew: boolean,
): Promise<void> {
  const uid = user.uid;
  const safeId = sanitizeId(folder.id);
  const path = `users/${uid}/folders/${safeId}`;
  const ref = doc(db, 'users', uid, 'folders', safeId);
  try {
    if (isNew) {
      await setDoc(ref, {
        id: safeId,
        ownerId: uid,
        name: folder.name.trim().slice(0, FIELD_LIMITS.FOLDER_NAME_MAX),
        kind: folder.kind,
        isSystem: Boolean(folder.isSystem),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, {
        name: folder.name.trim().slice(0, FIELD_LIMITS.FOLDER_NAME_MAX),
        kind: folder.kind,
        updatedAt: serverTimestamp(),
      });
    }
  } catch (error) {
    handleFirestoreError(error, isNew ? OperationType.CREATE : OperationType.UPDATE, path);
  }
}

export async function deleteFolderFromCloud(user: User, folderId: string): Promise<void> {
  const safeId = sanitizeId(folderId);
  const path = `users/${user.uid}/folders/${safeId}`;
  try {
    await deleteDoc(doc(db, 'users', user.uid, 'folders', safeId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function syncReminderToCloud(
  user: User,
  reminder: ReminderItem,
  isNew: boolean,
): Promise<void> {
  const uid = user.uid;
  const safeId = sanitizeId(reminder.id);
  const path = `users/${uid}/reminders/${safeId}`;
  const ref = doc(db, 'users', uid, 'reminders', safeId);
  try {
    if (isNew) {
      await setDoc(ref, {
        id: safeId,
        ownerId: uid,
        screenshotId: reminder.screenshotId ? sanitizeId(reminder.screenshotId) : '',
        title: reminder.title.trim().slice(0, FIELD_LIMITS.TITLE_MAX),
        dueAt: reminder.dueAt.slice(0, 40),
        completed: Boolean(reminder.completed),
        notes: (reminder.notes || '').slice(0, FIELD_LIMITS.NOTES_MAX),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, {
        title: reminder.title.trim().slice(0, FIELD_LIMITS.TITLE_MAX),
        dueAt: reminder.dueAt.slice(0, 40),
        notes: (reminder.notes || '').slice(0, FIELD_LIMITS.NOTES_MAX),
        completed: Boolean(reminder.completed),
        updatedAt: serverTimestamp(),
      });
    }
  } catch (error) {
    handleFirestoreError(error, isNew ? OperationType.CREATE : OperationType.UPDATE, path);
  }
}

export async function deleteReminderFromCloud(user: User, reminderId: string): Promise<void> {
  const safeId = sanitizeId(reminderId);
  const path = `users/${user.uid}/reminders/${safeId}`;
  try {
    await deleteDoc(doc(db, 'users', user.uid, 'reminders', safeId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function syncPlanToCloud(
  user: User,
  patch: Partial<UserPlanState>,
  action: 'plan' | 'usage' | 'privacy',
): Promise<void> {
  const path = `users/${user.uid}`;
  const ref = doc(db, 'users', user.uid);
  try {
    if (action === 'plan') {
      await updateDoc(ref, {
        ...(patch.plan !== undefined ? { plan: patch.plan } : {}),
        ...(patch.billingCycle !== undefined ? { billingCycle: patch.billingCycle } : {}),
        ...(patch.trialEndsAt !== undefined ? { trialEndsAt: patch.trialEndsAt.slice(0, 40) } : {}),
        ...(patch.cloudBackupEnabled !== undefined
          ? { cloudBackupEnabled: Boolean(patch.cloudBackupEnabled) }
          : {}),
        updatedAt: serverTimestamp(),
      });
    } else if (action === 'usage') {
      await updateDoc(ref, {
        ...(patch.aiAnalysesUsed !== undefined
          ? { aiAnalysesUsed: Math.max(0, Math.floor(patch.aiAnalysesUsed)) }
          : {}),
        ...(patch.plainWordSearchesUsed !== undefined
          ? { plainWordSearchesUsed: Math.max(0, Math.floor(patch.plainWordSearchesUsed)) }
          : {}),
        ...(patch.rewardedAdsToday !== undefined
          ? { rewardedAdsToday: Math.min(2, Math.max(0, Math.floor(patch.rewardedAdsToday))) }
          : {}),
        ...(patch.bonusAnalyses !== undefined
          ? { bonusAnalyses: Math.max(0, Math.floor(patch.bonusAnalyses)) }
          : {}),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(ref, {
        ...(patch.cloudBackupEnabled !== undefined
          ? { cloudBackupEnabled: Boolean(patch.cloudBackupEnabled) }
          : {}),
        ...(patch.redactCards !== undefined ? { redactCards: Boolean(patch.redactCards) } : {}),
        ...(patch.redactOtps !== undefined ? { redactOtps: Boolean(patch.redactOtps) } : {}),
        ...(patch.redactPasswords !== undefined
          ? { redactPasswords: Boolean(patch.redactPasswords) }
          : {}),
        updatedAt: serverTimestamp(),
      });
    }
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

/**
 * Explicit user action to push the current local library to Cloud Firestore (<= 10 seeded items or user's items).
 */
export async function backupWorkspaceToCloud(
  user: User,
  screenshots: ScreenshotItem[],
  folders: FolderItem[],
  reminders: ReminderItem[],
): Promise<void> {
  const uid = user.uid;
  try {
    const batch = writeBatch(db);
    folders.slice(0, 20).forEach((f) => {
      const safeId = sanitizeId(f.id);
      batch.set(doc(db, 'users', uid, 'folders', safeId), {
        id: safeId,
        ownerId: uid,
        name: f.name.slice(0, FIELD_LIMITS.FOLDER_NAME_MAX),
        kind: f.kind,
        isSystem: Boolean(f.isSystem),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    });

    screenshots.slice(0, 50).forEach((s) => {
      const safeId = sanitizeId(s.id);
      const cleanFields: Record<string, string> = {};
      Object.entries(s.fields || {})
        .slice(0, 20)
        .forEach(([k, v]) => {
          if (typeof v === 'string' && v.trim()) cleanFields[k] = v.trim().slice(0, 240);
        });
      batch.set(doc(db, 'users', uid, 'screenshots', safeId), {
        id: safeId,
        ownerId: uid,
        title: s.title.slice(0, FIELD_LIMITS.TITLE_MAX),
        category: s.category,
        ocrText: s.ocrText.slice(0, FIELD_LIMITS.OCR_MAX),
        redactedCount: Math.max(0, Math.floor(s.redactedCount || 0)),
        redactedTypes: (s.redactedTypes || []).slice(0, FIELD_LIMITS.MAX_REDACTED_TYPES),
        aiAnalyzed: Boolean(s.aiAnalyzed),
        confidence: s.confidence || 'high',
        lowConfidenceFields: (s.lowConfidenceFields || []).slice(
          0,
          FIELD_LIMITS.MAX_LOW_CONFIDENCE,
        ),
        fields: cleanFields,
        folderIds: (s.folderIds || []).slice(0, FIELD_LIMITS.MAX_FOLDERS_PER_SHOT),
        visualHash: s.visualHash.slice(0, 128),
        sharpnessScore: Math.max(0, Math.min(100, Number(s.sharpnessScore) || 85)),
        fileSizeKb: Math.max(0, Math.min(50000, Number(s.fileSizeKb) || 300)),
        width: Math.max(1, Math.floor(s.width || 1170)),
        height: Math.max(1, Math.floor(s.height || 2532)),
        templateKey: (s.templateKey || 'custom-text').slice(0, 64),
        sourceLabel: (s.sourceLabel || 'Screenshots').slice(0, 80),
        isTrashed: Boolean(s.isTrashed),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    });

    reminders.slice(0, 30).forEach((r) => {
      const safeId = sanitizeId(r.id);
      batch.set(doc(db, 'users', uid, 'reminders', safeId), {
        id: safeId,
        ownerId: uid,
        screenshotId: r.screenshotId ? sanitizeId(r.screenshotId) : '',
        title: r.title.slice(0, FIELD_LIMITS.TITLE_MAX),
        dueAt: r.dueAt.slice(0, 40),
        completed: Boolean(r.completed),
        notes: (r.notes || '').slice(0, FIELD_LIMITS.NOTES_MAX),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    });

    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, `users/${uid}`);
  }
}
