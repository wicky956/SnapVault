import { createHash } from 'node:crypto';
import type { Sender } from './requests.ts';
import type { User } from './limits.ts';

const PRO_PRODUCT = 'snapvault_pro';
// A canceled plan stays Pro until the time already paid for ends.
const PAID_STATES = ['ACTIVE', 'IN_GRACE_PERIOD', 'CANCELED'].map((state) => `SUBSCRIPTION_STATE_${state}`);
const KEEP_MS = 10 * 60_000;

/** Asks Google Play about a purchase: purchases.subscriptionsv2.get. */
export type GetPurchase = (token: string) => Promise<any>;

export type FindUser = (sender: Sender) => Promise<User>;

export function userFinder(getPurchase: GetPurchase, now: () => number = Date.now): FindUser {
  // Saves asking Google again for every screenshot.
  const known = new Map<string, { pro: boolean; until: number }>();

  async function isPro(token: string): Promise<boolean> {
    const cached = known.get(token);
    if (cached && cached.until > now()) return cached.pro;
    let purchase: any;
    try {
      purchase = await getPurchase(token);
    } catch (error: any) {
      const status = error?.status ?? error?.response?.status;
      // Google does not know the token, or it belongs to an old purchase.
      if (![400, 404, 410].includes(status)) throw error;
    }
    const pro =
      PAID_STATES.includes(purchase?.subscriptionState) &&
      purchase.lineItems?.some((item: any) => item.productId === PRO_PRODUCT && Date.parse(item.expiryTime) > now());
    known.set(token, { pro: Boolean(pro), until: now() + KEEP_MS });
    return Boolean(pro);
  }

  return async ({ deviceId, purchaseToken }) =>
    purchaseToken && (await isPro(purchaseToken))
      ? { id: createHash('sha256').update(purchaseToken).digest('hex'), pro: true }
      : { id: deviceId, pro: false };
}

/** For test builds, which cannot buy from Google Play. Tokens made by the test store count as Pro. */
export const testUser: FindUser = async ({ deviceId, purchaseToken }) => ({
  id: deviceId,
  pro: purchaseToken?.startsWith('test-') ?? false,
});
