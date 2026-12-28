export type ScreenshotCategory =
  | 'Place'
  | 'Product'
  | 'Event'
  | 'Flight'
  | 'Task'
  | 'Receipt'
  | 'Other';

export const SCREENSHOT_CATEGORIES: ScreenshotCategory[] = [
  'Place',
  'Product',
  'Event',
  'Flight',
  'Task',
  'Receipt',
  'Other',
];

export type ConfidenceLevel = 'high' | 'medium' | 'low';

export interface ExtractedFields {
  name?: string;
  address?: string;
  hours?: string;
  price?: string;
  shop?: string;
  date?: string;
  time?: string;
  place?: string;
  route?: string;
  gate?: string;
  seat?: string;
  flightNumber?: string;
  dueDate?: string;
  requester?: string;
  total?: string;
  links?: string;
  phone?: string;
  email?: string;
}

export interface ScreenshotItem {
  id: string;
  ownerId: string;
  title: string;
  category: ScreenshotCategory;
  ocrText: string;
  redactedCount: number;
  redactedTypes: string[];
  aiAnalyzed: boolean;
  confidence: ConfidenceLevel;
  lowConfidenceFields: string[];
  fields: ExtractedFields;
  folderIds: string[];
  visualHash: string;
  sharpnessScore: number;
  fileSizeKb: number;
  width: number;
  height: number;
  templateKey: string;
  sourceLabel: string;
  isTrashed: boolean;
  /** Local-only object/data URL for user-uploaded images (never stored in Firestore) */
  localImageDataUrl?: string;
  createdAt: string;
  updatedAt: string;
}

export interface FolderItem {
  id: string;
  ownerId: string;
  name: string;
  kind: 'manual' | 'smart';
  isSystem: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ReminderItem {
  id: string;
  ownerId: string;
  screenshotId: string;
  title: string;
  dueAt: string;
  completed: boolean;
  notes: string;
  createdAt: string;
  updatedAt: string;
}

export interface UserPlanState {
  plan: 'free' | 'pro';
  billingCycle: 'monthly' | 'annual';
  trialEndsAt: string;
  aiAnalysesUsed: number;
  plainWordSearchesUsed: number;
  rewardedAdsToday: number;
  bonusAnalyses: number;
  cloudBackupEnabled: boolean;
  redactCards: boolean;
  redactOtps: boolean;
  redactPasswords: boolean;
}

export type AppScreen =
  | 'library'
  | 'search'
  | 'reminders'
  | 'collections'
  | 'cleanup'
  | 'settings';

export interface PlainWordSearchResult {
  answer: string;
  matches: Array<{
    screenshotId: string;
    reason: string;
    relevance: 'high' | 'medium';
  }>;
}

export interface DuplicateGroup {
  id: string;
  items: ScreenshotItem[];
  recommendedKeepId: string;
  similarityPercent: number;
  reclaimableKb: number;
}

export const FIELD_LIMITS = {
  ID_MAX: 128,
  ID_PATTERN: /^[a-zA-Z0-9_-]+$/,
  TITLE_MAX: 160,
  OCR_MAX: 8000,
  FOLDER_NAME_MAX: 80,
  NOTES_MAX: 500,
  MAX_FOLDERS_PER_SHOT: 10,
  MAX_REDACTED_TYPES: 6,
  MAX_LOW_CONFIDENCE: 10,
} as const;
