import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildIcsContent,
  buildReceiptsCsv,
  categorizeOnDevice,
  computeFinancialTotals,
  findDuplicateGroups,
  hammingDistanceHex,
  parseMoneyAmount,
  searchScreenshotsLocally,
} from './screenshotLogic';
import type { ScreenshotItem } from '../types';

function makeShot(overrides: Partial<ScreenshotItem>): ScreenshotItem {
  return {
    id: 'shot-1',
    ownerId: 'demo',
    title: 'Sample Shot',
    category: 'Other',
    ocrText: 'Sample text',
    redactedCount: 0,
    redactedTypes: [],
    aiAnalyzed: true,
    confidence: 'high',
    lowConfidenceFields: [],
    fields: {},
    folderIds: [],
    visualHash: 'a1b2c3d4e5f60718',
    sharpnessScore: 80,
    fileSizeKb: 320,
    width: 1170,
    height: 2532,
    templateKey: 'other',
    sourceLabel: 'Screenshots',
    isTrashed: false,
    createdAt: '2026-06-10T10:00:00Z',
    updatedAt: '2026-06-10T10:00:00Z',
    ...overrides,
  };
}

test('categorizeOnDevice identifies all 6 core categories accurately', () => {
  assert.equal(categorizeOnDevice('Boarding Pass JL001 SFO -> NRT Gate G94 Seat 14A'), 'Flight');
  assert.equal(categorizeOnDevice('Blue Bottle Coffee Receipt Subtotal $14.00 Total Paid $15.20'), 'Receipt');
  assert.equal(categorizeOnDevice('Open Air Jazz Festival Jun 14 Doors Open 6:00 PM Admit One'), 'Event');
  assert.equal(categorizeOnDevice('Sony WH-1000XM6 $349.00 Add to Cart Free Shipping'), 'Product');
  assert.equal(categorizeOnDevice('Ichiran Ramen 132 W 31st St Open Daily 11 AM - 11 PM Menu'), 'Place');
  assert.equal(categorizeOnDevice('Hey Alex, please send the Q3 deck by Friday afternoon'), 'Task');
});

test('hammingDistanceHex and findDuplicateGroups select sharpest copy to keep', () => {
  assert.equal(hammingDistanceHex('0000000000000000', '0000000000000000'), 0);
  assert.equal(hammingDistanceHex('0000000000000000', '000000000000000f'), 4);

  const sharp = makeShot({
    id: 'sharp-1',
    visualHash: 'a1b2c3d4e5f60718',
    sharpnessScore: 96,
    fileSizeKb: 540,
  });
  const blurryCopy = makeShot({
    id: 'blurry-2',
    visualHash: 'a1b2c3d4e5f60719', // Hamming distance 1
    sharpnessScore: 61,
    fileSizeKb: 410,
  });
  const distinct = makeShot({
    id: 'distinct-3',
    visualHash: 'ffffffff00000000',
    sharpnessScore: 88,
    fileSizeKb: 300,
  });

  const groups = findDuplicateGroups([blurryCopy, sharp, distinct], 8);
  assert.equal(groups.length, 1);
  assert.equal(groups[0].recommendedKeepId, 'sharp-1');
  assert.equal(groups[0].reclaimableKb, 410);
});

test('searchScreenshotsLocally filters by keyword and category', () => {
  const shots = [
    makeShot({ id: '1', title: 'Ramen Nagi', category: 'Place', ocrText: 'Palo Alto ramen spot' }),
    makeShot({ id: '2', title: 'AirPods Max', category: 'Product', ocrText: '$549 Apple Store' }),
  ];
  assert.equal(searchScreenshotsLocally(shots, 'ramen').length, 1);
  assert.equal(searchScreenshotsLocally(shots, 'ramen', 'Product').length, 0);
  assert.equal(searchScreenshotsLocally(shots, '', 'Product').length, 1);
});

test('financial totals, ICS calendar generation, and CSV receipt export', () => {
  assert.equal(parseMoneyAmount('$1,249.50'), 1249.5);
  const receipt = makeShot({
    id: 'r1',
    title: 'Trader Joes',
    category: 'Receipt',
    fields: { shop: 'Trader Joes', total: '$68.45', date: '2026-06-12' },
    folderIds: ['folder-receipts'],
  });
  const flight = makeShot({
    id: 'f1',
    title: 'Flight to Tokyo',
    category: 'Flight',
    fields: { route: 'SFO → NRT', gate: 'G94', seat: '14A', date: '2026-06-20' },
  });
  const totals = computeFinancialTotals([receipt, flight]);
  assert.equal(totals.receiptsTotal, 68.45);
  assert.equal(totals.receiptCount, 1);

  const ics = buildIcsContent(flight);
  assert.ok(ics.includes('BEGIN:VCALENDAR'));
  assert.ok(ics.includes('SFO → NRT'));
  assert.ok(ics.includes('Gate G94'));

  const csv = buildReceiptsCsv([receipt, flight]);
  assert.ok(csv.includes('Trader Joes'));
  assert.ok(csv.includes('$68.45'));
});
