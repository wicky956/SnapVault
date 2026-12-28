import type {
  DuplicateGroup,
  ExtractedFields,
  ScreenshotCategory,
  ScreenshotItem,
} from '../types';

/**
 * Free, unlimited on-device basic categorization using keyword and pattern rules.
 */
export function categorizeOnDevice(text: string): ScreenshotCategory {
  const lower = text.toLowerCase();

  if (
    /\b(boarding pass|flight|gate\s+[a-z]?\d+|seat\s+\d+[a-f]|departure|airline)\b/i.test(text) ||
    /\b[A-Z]{3}\s*(?:->|→|\s+to\s+)\s*[A-Z]{3}\b/.test(text)
  ) {
    return 'Flight';
  }

  if (
    /\b(receipt|subtotal|tax|total paid|order total|invoice|visa ending|mastercard|thank you for shopping|cashier)\b/i.test(
      lower,
    )
  ) {
    return 'Receipt';
  }

  if (
    /\b(tickets?|doors open|concert|festival|rsvp|calendar|venue|admit one|showtime|open air|meetup|conference)\b/i.test(
      lower,
    )
  ) {
    return 'Event';
  }

  if (
    /\b(add to cart|buy now|in stock|free shipping|size:|color:|wishlist|reviews|price drop|\$\d+(?:\.\d{2})?\s+(?:usd|each|off))\b/i.test(
      lower,
    )
  ) {
    return 'Product';
  }

  if (
    /\b(restaurant|cafe|bistro|ramen|sushi|bakery|open daily|opening hours|directions|menu|reviews\s*\(\d+\)|street|ave|blvd|rd\.)\b/i.test(
      lower,
    )
  ) {
    return 'Place';
  }

  if (
    /\b(please send|don't forget|can you|due by|deadline|todo|to-do|action item|remind me|submit by|follow up|by friday|by tomorrow)\b/i.test(
      lower,
    )
  ) {
    return 'Task';
  }

  return 'Other';
}

/**
 * Fast local field extractor fallback (used when Free AI quota is exhausted or offline).
 */
export function extractBasicFieldsOnDevice(
  text: string,
  category: ScreenshotCategory,
): ExtractedFields {
  const fields: ExtractedFields = {};
  const lines = text
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);

  const firstLine = lines[0] || 'Untitled Screenshot';
  const priceMatch = text.match(/(?:USD\s*|\$|£|€)\s?\d{1,5}(?:,\d{3})*(?:\.\d{2})?/);
  const dateMatch = text.match(
    /\b(?:\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:,?\s*\d{4})?|\d{4}-\d{2}-\d{2}|Tomorrow|Friday|Monday)\b/i,
  );
  const timeMatch = text.match(/\b\d{1,2}:\d{2}\s*(?:AM|PM)?\b/i);
  const emailMatch = text.match(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}/i);
  const phoneMatch = text.match(/(?:\+?\d{1,3}[\s-]?)?(?:\(\d{3}\)|\d{3})[\s-]\d{3}[\s-]\d{4}/);
  const urlMatch = text.match(/https?:\/\/[^\s]+/i);

  if (category === 'Place') {
    fields.name = firstLine;
    const addr = lines.find((l) => /\d+\s+[A-Za-z]+/.test(l));
    if (addr) fields.address = addr;
  } else if (category === 'Product') {
    fields.name = firstLine;
    if (priceMatch) fields.price = priceMatch[0].trim();
  } else if (category === 'Event') {
    fields.name = firstLine;
    if (dateMatch) fields.date = dateMatch[0];
    if (timeMatch) fields.time = timeMatch[0];
  } else if (category === 'Flight') {
    const routeMatch = text.match(/\b([A-Z]{3})\s*(?:->|→|to)\s*([A-Z]{3})\b/);
    if (routeMatch) fields.route = `${routeMatch[1]} → ${routeMatch[2]}`;
    const gateMatch = text.match(/Gate\s*[:#]?\s*([A-Z]?\d+[A-Z]?)/i);
    if (gateMatch) fields.gate = gateMatch[1];
    const seatMatch = text.match(/Seat\s*[:#]?\s*(\d+[A-F])/i);
    if (seatMatch) fields.seat = seatMatch[1];
    if (dateMatch) fields.date = dateMatch[0];
    if (timeMatch) fields.time = timeMatch[0];
  } else if (category === 'Task') {
    fields.name = firstLine;
    if (dateMatch) fields.dueDate = dateMatch[0];
  } else if (category === 'Receipt') {
    fields.shop = firstLine;
    if (priceMatch) fields.total = priceMatch[0].trim();
    if (dateMatch) fields.date = dateMatch[0];
  } else {
    if (urlMatch) fields.links = urlMatch[0];
    if (phoneMatch) fields.phone = phoneMatch[0];
    if (emailMatch) fields.email = emailMatch[0];
  }

  return fields;
}

/**
 * Computes Hamming distance between two hex or binary visual fingerprint strings.
 */
export function hammingDistanceHex(hashA: string, hashB: string): number {
  const len = Math.min(hashA.length, hashB.length);
  if (len === 0) return 64;
  let dist = Math.abs(hashA.length - hashB.length) * 4;
  for (let i = 0; i < len; i++) {
    const a = parseInt(hashA[i], 16);
    const b = parseInt(hashB[i], 16);
    if (Number.isNaN(a) || Number.isNaN(b)) {
      if (hashA[i] !== hashB[i]) dist += 4;
      continue;
    }
    let xor = a ^ b;
    while (xor > 0) {
      dist += xor & 1;
      xor >>= 1;
    }
  }
  return dist;
}

/**
 * Groups screenshots into duplicate / near-duplicate clusters using perceptual visual hashes.
 * Keeps the sharpest (highest sharpnessScore, then highest pixel area) copy by default.
 */
export function findDuplicateGroups(
  screenshots: ScreenshotItem[],
  maxHammingDistance = 8,
): DuplicateGroup[] {
  const active = screenshots.filter((s) => !s.isTrashed && s.visualHash.length >= 8);
  const visited = new Set<string>();
  const groups: DuplicateGroup[] = [];

  for (let i = 0; i < active.length; i++) {
    const base = active[i];
    if (visited.has(base.id)) continue;

    const cluster: ScreenshotItem[] = [base];
    let worstDistance = 0;

    for (let j = i + 1; j < active.length; j++) {
      const candidate = active[j];
      if (visited.has(candidate.id)) continue;
      const dist = hammingDistanceHex(base.visualHash, candidate.visualHash);
      if (dist <= maxHammingDistance) {
        cluster.push(candidate);
        worstDistance = Math.max(worstDistance, dist);
      }
    }

    if (cluster.length > 1) {
      cluster.forEach((item) => visited.add(item.id));
      const sorted = [...cluster].sort((a, b) => {
        if (b.sharpnessScore !== a.sharpnessScore) {
          return b.sharpnessScore - a.sharpnessScore;
        }
        return b.width * b.height - a.width * a.height;
      });
      const keep = sorted[0];
      const totalBits = Math.max(base.visualHash.length * 4, 64);
      const similarityPercent = Math.max(
        80,
        Math.round(((totalBits - worstDistance) / totalBits) * 100),
      );
      const reclaimableKb = sorted
        .slice(1)
        .reduce((acc, item) => acc + Math.max(1, item.fileSizeKb), 0);

      groups.push({
        id: `dup-${keep.id}`,
        items: sorted,
        recommendedKeepId: keep.id,
        similarityPercent,
        reclaimableKb,
      });
    }
  }

  return groups;
}

/**
 * Instant local full-text & field keyword search (Free, unlimited).
 */
export function searchScreenshotsLocally(
  screenshots: ScreenshotItem[],
  queryText: string,
  categoryFilter: ScreenshotCategory | 'All' = 'All',
): ScreenshotItem[] {
  const q = queryText.trim().toLowerCase();
  const terms = q.split(/\s+/).filter(Boolean);

  return screenshots.filter((shot) => {
    if (shot.isTrashed) return false;
    if (categoryFilter !== 'All' && shot.category !== categoryFilter) return false;
    if (terms.length === 0) return true;

    const fieldValues = Object.values(shot.fields || {})
      .filter(Boolean)
      .join(' ');
    const haystack = `${shot.title} ${shot.category} ${shot.ocrText} ${fieldValues} ${shot.sourceLabel}`.toLowerCase();

    return terms.every((term) => haystack.includes(term));
  });
}

/**
 * Parses currency amount strings like "$142.80" or "£29.99" into a float.
 */
export function parseMoneyAmount(value?: string): number {
  if (!value) return 0;
  const cleaned = value.replace(/[^0-9.]/g, '');
  const parsed = parseFloat(cleaned);
  return Number.isFinite(parsed) ? parsed : 0;
}

/**
 * Computes aggregate receipt and shopping list totals.
 */
export function computeFinancialTotals(screenshots: ScreenshotItem[]): {
  receiptsTotal: number;
  receiptCount: number;
  shoppingTotal: number;
  shoppingCount: number;
} {
  let receiptsTotal = 0;
  let receiptCount = 0;
  let shoppingTotal = 0;
  let shoppingCount = 0;

  for (const s of screenshots) {
    if (s.isTrashed) continue;
    if (s.category === 'Receipt' || s.folderIds.includes('folder-receipts')) {
      receiptsTotal += parseMoneyAmount(s.fields.total || s.fields.price);
      receiptCount += 1;
    }
    if (s.category === 'Product' || s.folderIds.includes('folder-shopping')) {
      shoppingTotal += parseMoneyAmount(s.fields.price || s.fields.total);
      shoppingCount += 1;
    }
  }

  return {
    receiptsTotal: Math.round(receiptsTotal * 100) / 100,
    receiptCount,
    shoppingTotal: Math.round(shoppingTotal * 100) / 100,
    shoppingCount,
  };
}

/**
 * Builds a standards-compliant .ics calendar event payload for Event or Flight screenshots.
 */
export function buildIcsContent(shot: ScreenshotItem): string {
  const title =
    shot.category === 'Flight'
      ? `Flight ${shot.fields.flightNumber || ''} ${shot.fields.route || shot.title}`.trim()
      : shot.fields.name || shot.title;

  const location =
    shot.category === 'Flight'
      ? `Gate ${shot.fields.gate || 'TBA'}${shot.fields.seat ? ` · Seat ${shot.fields.seat}` : ''}`
      : shot.fields.place || shot.fields.address || '';

  const now = new Date();
  const dtStamp = now.toISOString().replace(/[-:]/g, '').split('.')[0] + 'Z';
  // Default start 2 days ahead at 10:00 UTC if date cannot be strictly parsed
  const parsedDate = shot.fields.date ? new Date(shot.fields.date) : null;
  const startDate =
    parsedDate && !Number.isNaN(parsedDate.getTime())
      ? parsedDate
      : new Date(now.getTime() + 48 * 3600 * 1000);
  const endDate = new Date(startDate.getTime() + 2 * 3600 * 1000);

  const fmt = (d: Date) => d.toISOString().replace(/[-:]/g, '').split('.')[0] + 'Z';
  const escapeIcs = (s: string) => s.replace(/[,;\\]/g, '\\$&').replace(/\n/g, '\\n');

  return [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//SnapVault//Screenshot Organizer//EN',
    'BEGIN:VEVENT',
    `UID:${shot.id}@snapvault.app`,
    `DTSTAMP:${dtStamp}`,
    `DTSTART:${fmt(startDate)}`,
    `DTEND:${fmt(endDate)}`,
    `SUMMARY:${escapeIcs(title)}`,
    location ? `LOCATION:${escapeIcs(location)}` : '',
    `DESCRIPTION:${escapeIcs(shot.ocrText.slice(0, 300))}`,
    'END:VEVENT',
    'END:VCALENDAR',
  ]
    .filter(Boolean)
    .join('\r\n');
}

/**
 * Generates CSV string for Receipt exports.
 */
export function buildReceiptsCsv(screenshots: ScreenshotItem[]): string {
  const receipts = screenshots.filter(
    (s) => !s.isTrashed && (s.category === 'Receipt' || s.folderIds.includes('folder-receipts')),
  );
  const header = ['Title', 'Merchant', 'Date', 'Total', 'Category', 'Source'].join(',');
  const rows = receipts.map((r) => {
    const cols = [
      r.title,
      r.fields.shop || r.fields.name || '',
      r.fields.date || '',
      r.fields.total || r.fields.price || '',
      r.category,
      r.sourceLabel,
    ];
    return cols.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(',');
  });
  return [header, ...rows].join('\n');
}

export function getPrimaryActionLabel(category: ScreenshotCategory): string {
  switch (category) {
    case 'Place':
      return 'Open in Maps';
    case 'Product':
      return 'Add to Shopping List';
    case 'Event':
      return 'Add to Calendar';
    case 'Flight':
      return 'Add to Calendar';
    case 'Task':
      return 'Set Reminder';
    case 'Receipt':
      return 'Save to Receipts';
    default:
      return 'Copy Text';
  }
}
