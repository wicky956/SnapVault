import type { LambdaFunctionURLEvent, LambdaFunctionURLResult } from 'aws-lambda';
import type { Analyse } from './ai.ts';
import { UserError } from './errors.ts';
import type { CheckIntegrity } from './integrity.ts';
import type { Limits, User } from './limits.ts';
import { privacyPage } from './privacy.ts';
import type { FindUser } from './pro.ts';
import { parseAnalysis, parseSender, type Sender } from './requests.ts';

const MAX_BODY_BYTES = 100_000;

interface Services {
  analyse: Analyse;
  limits: Limits;
  checkIntegrity: CheckIntegrity;
  findUser: FindUser;
  contactEmail: string;
}

export type App = (event: LambdaFunctionURLEvent) => Promise<LambdaFunctionURLResult>;

export function createApp({ analyse, limits, checkIntegrity, findUser, contactEmail }: Services): App {
  function route<R extends Sender>(parse: (body: string) => R, answer: (request: R, user: User) => Promise<object>) {
    return async (event: LambdaFunctionURLEvent) => {
      const body = Buffer.from(event.body ?? '', event.isBase64Encoded ? 'base64' : 'utf8');
      if (body.length > MAX_BODY_BYTES) throw new UserError(413, 'This holds too much text.');
      const request = parse(body.toString('utf8'));
      await checkIntegrity(event.headers['x-integrity-token'], body);
      return answer(request, await findUser(request));
    };
  }

  const routes: Record<string, (event: LambdaFunctionURLEvent) => Promise<object>> = {
    'GET /api/health': async () => ({ ok: true }),

    'POST /api/screenshots/analyze': route(parseAnalysis, async (request, user) => {
      const giveBack = await limits.reserve(request.old ? 'old' : 'analyses', user);
      try {
        return await analyse(request);
      } catch (error) {
        await giveBack().catch((failure) => console.error('Could not give back a use', failure));
        throw error;
      }
    }),

    'POST /api/analyses/bonus': route(parseSender, async (_request, user) => {
      await limits.addBonus(user);
      return { ok: true };
    }),
  };

  const answer = (statusCode: number, body: object) => ({
    statusCode,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });

  return async (event) => {
    const { method, path } = event.requestContext.http;
    if (method === 'GET' && path === '/privacy') {
      return { statusCode: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' }, body: privacyPage(contactEmail) };
    }
    try {
      const found = routes[`${method} ${path}`];
      if (!found) throw new UserError(404, 'Not found.');
      return answer(200, await found(event));
    } catch (error) {
      if (error instanceof UserError) return answer(error.status, { error: error.message });
      console.error(error);
      return answer(500, { error: 'Something went wrong. Please try again.' });
    }
  };
}
