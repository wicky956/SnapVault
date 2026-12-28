import { UserError } from './errors.ts';

const MAX_CHARACTERS = 6_000;

export const KINDS = ['place', 'product', 'event', 'flight', 'task', 'receipt', 'other'] as const;
export type Kind = (typeof KINDS)[number];

/** Sent with every request: which phone it is and, for Pro, the Google Play purchase. */
export interface Sender {
  deviceId: string;
  purchaseToken?: string;
}

export interface AnalysisRequest extends Sender {
  /** The words in the screenshot, read on the phone. */
  text: string;
  /** The type that the phone's own rules chose. */
  guess: Kind;
  /** The day of the screenshot, to work out "tomorrow" and missing years. */
  taken: string;
  /** Part of the one pass over old screenshots that Pro includes. */
  old: boolean;
}

function parse(body: string): any {
  try {
    const json = JSON.parse(body);
    if (json && typeof json === 'object') return json;
  } catch {
    // Reported below.
  }
  throw new UserError(400, 'The app sent a request the server could not read.');
}

function sender(json: any): Sender {
  if (typeof json.deviceId !== 'string' || !/^[0-9a-f]{64}$/.test(json.deviceId)) {
    throw new UserError(400, 'Please update the app and try again.');
  }
  const token = typeof json.purchaseToken === 'string' ? json.purchaseToken.trim().slice(0, 2000) : '';
  return { deviceId: json.deviceId, purchaseToken: token || undefined };
}

export const parseSender = (body: string): Sender => sender(parse(body));

export function parseAnalysis(body: string): AnalysisRequest {
  const json = parse(body);
  const text = typeof json.text === 'string' ? json.text.trim().slice(0, MAX_CHARACTERS) : '';
  if ((text.match(/\p{L}/gu) ?? []).length < 3) throw new UserError(422, 'There is no text in this screenshot to read.');
  if (!isDate(json.taken)) throw new UserError(400, 'Please update the app and try again.');
  return { ...sender(json), text, guess: KINDS.includes(json.guess) ? json.guess : 'other', taken: json.taken, old: json.old === true };
}

/** True for a real day written as 2027-06-14. */
export function isDate(value: unknown): value is string {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value);
}
