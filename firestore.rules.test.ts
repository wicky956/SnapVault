import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

// Structural & static verification test suite for the "Dirty Dozen" invariants
// declared in security_spec.md against the Firestore security ruleset.
const rulesPath = fs.existsSync('./firestore.rules')
  ? './firestore.rules'
  : './DRAFT_firestore.rules';
const rulesText = fs.readFileSync(rulesPath, 'utf8');

test('Pillar 0: Default-deny global catch-all exists at top of match /databases', () => {
  assert.match(rulesText, /match \/\{document=\*\*\}\s*\{\s*allow read, write: if false;/);
});

test('Pillar 1 & 2: Master Gate parentUserExists and Validation Blueprints cover all entities', () => {
  assert.ok(rulesText.includes('function parentUserExists(userId)'));
  assert.ok(rulesText.includes('function isValidUserProfile(data, userId)'));
  assert.ok(rulesText.includes('function isValidScreenshotItem(data, userId, screenshotId)'));
  assert.ok(rulesText.includes('function isValidFolderItem(data, userId, folderId)'));
  assert.ok(rulesText.includes('function isValidReminderItem(data, userId, reminderId)'));
});

test('Pillar 3 & 5: Path ID regex guard and bounded array guards prevent poisoning', () => {
  assert.ok(rulesText.includes("id.matches('^[a-zA-Z0-9_\\\\-]+$')"));
  assert.ok(rulesText.includes('isValidStringList(data.folderIds, 10)'));
  assert.ok(rulesText.includes('isValidStringList(data.redactedTypes, 6)'));
});

test('Pillar 6 & 8: PII Isolation blocks /users list and enforces ownerId on subcollection lists', () => {
  assert.ok(rulesText.includes('allow list: if false;'));
  assert.ok(
    rulesText.includes(
      'allow list: if isSignedIn() && isOwner(userId) && resource.data.ownerId == request.auth.uid;',
    ),
  );
});

test('Verified email, immutable timestamps, and action-based affectedKeys().hasOnly() enforced', () => {
  assert.ok(rulesText.includes('request.auth.token.email_verified == true'));
  assert.ok(rulesText.includes('incoming().createdAt == request.time'));
  assert.ok(rulesText.includes('incoming().updatedAt == request.time'));
  assert.ok(rulesText.includes('incoming().diff(existing()).affectedKeys().hasOnly('));
});
