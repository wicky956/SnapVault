import { ConditionalCheckFailedException, type DynamoDBClient, UpdateItemCommand } from '@aws-sdk/client-dynamodb';
import { UserError } from './errors.ts';

/** analyses: counted each month. old: the one pass over old screenshots that Pro includes. */
export type Use = 'analyses' | 'old';

export interface User {
  /** The phone, or the purchase for Pro, so that Pro limits hold across the person's phones. */
  id: string;
  pro: boolean;
}

export interface Limits {
  /**
   * Counts one use before it happens, and throws when a limit is reached. The returned function
   * gives it back to the person. The daily total keeps it, because failed work can cost money too.
   */
  reserve(use: Use, user: User): Promise<() => Promise<void>>;
  /** Adds the analyses earned with a rewarded ad. */
  addBonus(user: User): Promise<void>;
}

/** Most uses by all phones together in one day. They cap the AI bill. */
export type DailyTotals = Record<Use, number>;

// The app shows the same numbers: see Limits.kt.
const FREE = 20;
const PRO = 300;
const PRO_OLD = 1_500;
const BONUS = 5;
const BONUSES_A_DAY = 2;
const DAY_SECONDS = 86_400;

export function dynamoLimits(db: DynamoDBClient, table: string, totals: DailyTotals, now: () => Date = () => new Date()): Limits {
  /** Adds an amount in a single step, so requests at the same moment cannot pass the limit together. */
  async function add(id: string, amount: number, limit: number, expiresAt: number): Promise<boolean> {
    try {
      await db.send(
        new UpdateItemCommand({
          TableName: table,
          Key: { id: { S: id } },
          UpdateExpression: 'SET used = if_not_exists(used, :zero) + :amount, expiresAt = :expiresAt',
          ConditionExpression: amount > 0 ? '(attribute_not_exists(used) AND :zero < :limit) OR used < :limit' : undefined,
          ExpressionAttributeValues: {
            ':zero': { N: '0' },
            ':amount': { N: String(amount) },
            ':expiresAt': { N: String(Math.floor(expiresAt)) },
            ...(amount > 0 && { ':limit': { N: String(limit) } }),
          },
        }),
      );
      return true;
    } catch (error) {
      if (error instanceof ConditionalCheckFailedException) return false;
      throw error;
    }
  }

  function month() {
    const today = now();
    const next = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth() + 1, 1));
    return { name: today.toISOString().slice(0, 7), next, expiresAt: next.getTime() / 1000 + 7 * DAY_SECONDS };
  }

  const day = () => now().toISOString().slice(0, 10);

  return {
    async reserve(use, user) {
      const { name, next, expiresAt } = month();
      if (use === 'old' && !user.pro) throw new UserError(429, 'Reading old screenshots is part of Pro.');
      const reset = next.toLocaleDateString('en-US', { month: 'long', day: 'numeric', timeZone: 'UTC' });
      const limit = use === 'old' ? PRO_OLD : user.pro ? PRO : FREE;
      const [id, until, used] =
        use === 'old'
          ? // Two years, so that the pass does not start again with every month.
            [`old_${user.id}`, now().getTime() / 1000 + 730 * DAY_SECONDS, `Pro includes ${limit} old screenshots, and they are done.`]
          : [`${name}_analyses_${user.id}`, expiresAt, `You have used all ${limit} AI analyses for this month. You get more on ${reset}.`];

      if (!(await add(id, 1, limit, until))) throw new UserError(429, used);
      const giveBack = async () => void (await add(id, -1, limit, until));
      if (!(await add(`${day()}_total_${use}`, 1, totals[use], expiresAt))) {
        await giveBack();
        // Not 429: the person's own limit is not reached.
        throw new UserError(503, 'SnapVault is very busy today. Please try again tomorrow.');
      }
      return giveBack;
    },

    async addBonus(user) {
      const { name, expiresAt } = month();
      if (!(await add(`${day()}_bonus_${user.id}`, 1, BONUSES_A_DAY, expiresAt))) {
        throw new UserError(429, 'You can get extra analyses twice a day. Try again tomorrow.');
      }
      // The count goes down, which leaves room for more analyses.
      await add(`${name}_analyses_${user.id}`, -BONUS, 0, expiresAt);
    },
  };
}
