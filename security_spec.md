# Security Specification — SnapVault Firestore Rules

## 1. Data Invariants

1. **Strict Owner Isolation (PII & Private Library)**: Every document under `/users/{userId}` and its subcollections (`screenshots`, `folders`, `reminders`) belongs strictly to `userId`. No authenticated user may read, list, create, update, or delete another user's documents.
2. **Master Gate**: Subcollection documents (`screenshots`, `folders`, `reminders`) may only be created, updated, or accessed when the parent `/users/{userId}` document exists and `request.auth.uid == userId`.
3. **Verified Identity**: All write operations require `request.auth != null && request.auth.token.email_verified == true`.
4. **Immutable Ownership & Timestamps**: `ownerId`, `uid`, `id`, and `createdAt` cannot be modified after creation. `createdAt == request.time` on create; `updatedAt == request.time` on update.
5. **Bounded Payloads & Strict Keys**: Every string has an explicit `.size()` bound matching `firebase-blueprint.json`; every array (`folderIds`, `redactedTypes`, `lowConfidenceFields`) is strictly bounded (`<= 10` or `<= 6`); every document ID matches `^[a-zA-Z0-9_\-]+$` (`<= 128` chars); shadow/ghost fields are blocked via `hasOnly()`.
6. **Action-Based Updates**: Every `allow update` begins with `isValid[Entity](incoming())` and explicitly allowlists affected keys per action via `incoming().diff(existing()).affectedKeys().hasOnly(...)`.

## 2. The "Dirty Dozen" Adversarial Payloads (Must Return PERMISSION_DENIED)

1. **Cross-User PII Read**: User B attempts `get(/users/userA)` -> DENIED (`isOwner` fails).
2. **Blanket User List**: User A attempts `list(/users)` -> DENIED (`allow list: if false`).
3. **Identity Spoofing on Create**: User A creates `/users/userA/screenshots/s1` with `ownerId: "userB"` -> DENIED (`data.ownerId == request.auth.uid`).
4. **Shadow Field Injection**: User A creates or updates a screenshot with extra ghost field `isAdmin: true` -> DENIED (`keys().hasOnly(...)` / `affectedKeys().hasOnly(...)`).
5. **ID Poisoning**: User A writes to `/users/userA/screenshots/<200-char-invalid-id$!>` -> DENIED (`isValidId` fails).
6. **Unverified Email Write**: Authenticated user with `email_verified: false` attempts write -> DENIED (`isVerifiedUser()` fails).
7. **Orphaned Subcollection Write**: User A creates `/users/userA/folders/f1` when parent `/users/userA` does not exist -> DENIED (`parentUserExists` Master Gate fails).
8. **Client Timestamp Forgery**: User A creates a reminder with backdated `createdAt` instead of `request.time` -> DENIED (`incoming().createdAt == request.time`).
9. **Immutable Field Tampering**: User A updates screenshot `createdAt` or `ownerId` -> DENIED (`incoming().ownerId == existing().ownerId && incoming().createdAt == existing().createdAt`).
10. **Array Flood / Denial of Wallet**: User A writes a screenshot with 25 entries in `folderIds` -> DENIED (`folderIds.size() <= 10`).
11. **Value Poisoning on Allowed Key**: User A updates `title` on a screenshot to a boolean `true` or 500-char string -> DENIED (`isValidScreenshotItem(incoming())` wraps update).
12. **Unscoped List Query**: User B attempts `list(/users/userA/screenshots)` -> DENIED (`isOwner(userId) && resource.data.ownerId == request.auth.uid`).
