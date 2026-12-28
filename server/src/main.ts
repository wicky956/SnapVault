import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { GetParameterCommand, SSMClient } from '@aws-sdk/client-ssm';
import { JWT } from 'google-auth-library';
import { openAi } from './ai.ts';
import { type App, createApp } from './app.ts';
import { type CheckIntegrity, playIntegrity } from './integrity.ts';
import { dynamoLimits } from './limits.ts';
import { type FindUser, testUser, userFinder } from './pro.ts';

function setting(name: string): string {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Set ${name}`);
  return value;
}

function count(name: string): number {
  const value = Number(setting(name));
  if (!Number.isInteger(value) || value < 0) throw new Error(`${name} must be a whole number`);
  return value;
}

const parameters = new SSMClient();

async function secret(name: string): Promise<string> {
  const { Parameter } = await parameters.send(new GetParameterCommand({ Name: name, WithDecryption: true }));
  if (!Parameter?.Value) throw new Error(`Parameter ${name} is empty`);
  return Parameter.Value.trim();
}

/** Calls Google's APIs with the service account that Play Console trusts. */
async function googleClient() {
  const account = JSON.parse(await secret('/snapvault/google-service-account'));
  const google = new JWT({
    email: account.client_email,
    key: account.private_key,
    scopes: ['https://www.googleapis.com/auth/playintegrity', 'https://www.googleapis.com/auth/androidpublisher'],
  });
  return async (url: string, data?: object): Promise<any> =>
    (await google.request({ url, method: data ? 'POST' : 'GET', data })).data;
}

/** Test builds do not come from Google Play, so its checks always fail for them. While they are allowed, only the daily totals protect the AI budget. */
async function playChecks(): Promise<{ checkIntegrity: CheckIntegrity; findUser: FindUser }> {
  if (process.env.ALLOW_TEST_BUILDS === 'true') {
    console.warn('Test builds are allowed, so Google Play checks are off');
    return { checkIntegrity: async () => {}, findUser: testUser };
  }
  const app = setting('ANDROID_PACKAGE');
  const google = await googleClient();
  return {
    checkIntegrity: playIntegrity(app, async (token) => {
      const answer = await google(`https://playintegrity.googleapis.com/v1/${app}:decodeIntegrityToken`, { integrity_token: token });
      return answer.tokenPayloadExternal;
    }),
    findUser: userFinder((token) =>
      google(
        `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${app}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`,
      ),
    ),
  };
}

async function start(): Promise<App> {
  const db = new DynamoDBClient();
  return createApp({
    analyse: openAi({ apiKey: await secret('/snapvault/openai-api-key'), model: setting('OPENAI_MODEL') }),
    limits: dynamoLimits(db, setting('USAGE_TABLE'), { analyses: count('ANALYSES_PER_DAY'), old: count('OLD_ONES_PER_DAY') }),
    contactEmail: setting('CONTACT_EMAIL'),
    ...(await playChecks()),
  });
}

let app: Promise<App> | undefined;

export const handler: App = async (event) => {
  app ??= start();
  try {
    return await (await app)(event);
  } catch (error) {
    // Starting failed, so the next request tries again.
    app = undefined;
    throw error;
  }
};
