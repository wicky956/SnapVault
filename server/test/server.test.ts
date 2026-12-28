import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { createServer, type Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { after, test } from 'node:test';
import { CreateTableCommand, DynamoDBClient } from '@aws-sdk/client-dynamodb';
import type { LambdaFunctionURLEvent } from 'aws-lambda';
import { check, openAi } from '../src/ai.ts';
import { createApp } from '../src/app.ts';
import { playIntegrity } from '../src/integrity.ts';
import { dynamoLimits, type Limits, type Use } from '../src/limits.ts';
import { testUser, userFinder } from '../src/pro.ts';

const servers: Server[] = [];
after(() => servers.forEach((server) => server.close()));

const DEVICE = 'a'.repeat(64);
const event = { kind: 'event', fields: { name: 'Open Air', date: '2027-06-14', time: '19:30', place: 'River Park', price: '$20' }, unsure: ['place', 'price'] };
const message = (text: string) => ({ type: 'message', content: [{ type: 'output_text', text }] });
const completed = (...output: object[]) => ({ status: 'completed', output });
const result = (value: object) => completed(message(JSON.stringify(value)));

/** Stands in for OpenAI, which gives the answers one after another. A number is an error with that status. */
async function start(...answers: (object | number)[]) {
  const calls: any[] = [];
  const server = createServer(async (request, response) => {
    let body = '';
    for await (const chunk of request) body += chunk;
    calls.push(JSON.parse(body));
    const answer = answers[Math.min(calls.length, answers.length) - 1];
    if (typeof answer === 'number') response.writeHead(answer).end('{}');
    else response.end(JSON.stringify(answer));
  });
  servers.push(server);
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

  const counts = { reserved: [] as Use[], givenBack: 0, bonuses: 0 };
  const limits: Limits = {
    async reserve(use) {
      counts.reserved.push(use);
      return async () => void counts.givenBack++;
    },
    async addBonus() {
      counts.bonuses++;
    },
  };
  const app = createApp({
    analyse: openAi({ apiKey: 'key', model: 'model', baseUrl: `http://127.0.0.1:${(server.address() as AddressInfo).port}` }),
    limits,
    checkIntegrity: async () => {},
    findUser: testUser,
    contactEmail: 'help@example.com',
  });
  const request = async (method: string, path: string, body?: string) => {
    const call = { requestContext: { http: { method, path } }, headers: {}, body, isBase64Encoded: false };
    return (await app(call as unknown as LambdaFunctionURLEvent)) as { statusCode: number; body: string };
  };
  const send = async (change: object = {}) => {
    const body = JSON.stringify({ deviceId: DEVICE, text: 'Open Air 14 June 7:30 PM', guess: 'event', taken: '2026-12-28', ...change });
    const answer = await request('POST', '/api/screenshots/analyze', body);
    return { status: answer.statusCode, body: JSON.parse(answer.body) };
  };
  return { send, request, calls, counts };
}

test('returns the fields of the type and stores nothing at OpenAI', async () => {
  const { send, calls, counts } = await start(result(event));
  const { status, body } = await send();
  assert.equal(status, 200);
  assert.deepEqual(body, {
    kind: 'event',
    fields: { name: 'Open Air', date: '2027-06-14', time: '19:30', place: 'River Park' },
    unsure: ['place'],
  });
  assert.equal(calls[0].store, false);
  assert.match(calls[0].input, /2026-12-28[\s\S]*Open Air/);
  assert.deepEqual(counts, { reserved: ['analyses'], givenBack: 0, bonuses: 0 });
});

test('asks once more after a wrong format, and then leaves the field empty', async () => {
  const wrong = result({ ...event, fields: { ...event.fields, date: '14 June' } });
  const repaired = await start(wrong, result(event));
  assert.equal((await repaired.send()).body.fields.date, '2027-06-14');
  assert.match(repaired.calls[1].input, /wrong format in: date/);

  const stubborn = await start(wrong);
  const { status, body } = await stubborn.send();
  assert.deepEqual([status, body.fields.date, body.fields.name, stubborn.calls.length], [200, null, 'Open Air', 2]);
});

test('checks each format', () => {
  const fields = (kind: string, values: object) => check({ kind, fields: values, unsure: [] });
  assert.deepEqual(fields('flight', { date: '2027-02-30', time: '9:40', route: 'AMS to LIS' }).wrong, ['date', 'time']);
  assert.deepEqual(fields('product', { price: 'free', name: '[hidden]' }).wrong, ['name', 'price']);
  assert.equal(check(null).kind, 'other');
});

test('retries a failure once, then gives the use back without showing details', async () => {
  assert.equal((await (await start(500, result(event))).send()).status, 200);
  const down = await start(500);
  const { status, body } = await down.send();
  assert.equal(status, 503);
  assert.doesNotMatch(body.error, /OpenAI|500/);
  assert.deepEqual([down.calls.length, down.counts.givenBack], [2, 1]);
  const refused = await start(completed({ type: 'message', content: [{ type: 'refusal', refusal: 'No' }] }));
  assert.deepEqual([(await refused.send()).status, refused.counts.givenBack], [422, 1]);
});

test('refuses bad requests before counting them or calling the AI', async () => {
  const { send, request, calls, counts } = await start(result(event));
  const cases: [object, number][] = [
    [{ deviceId: 'x' }, 400],
    [{ text: '12:30' }, 422],
    [{ taken: '2026-02-30' }, 400],
    [{ text: 'x'.repeat(200_000) }, 413],
  ];
  for (const [change, expected] of cases) assert.equal((await send(change)).status, expected);
  assert.equal((await request('POST', '/api/screenshots/analyze', '{')).statusCode, 400);
  assert.equal((await request('GET', '/other')).statusCode, 404);
  assert.deepEqual([calls.length, counts.reserved.length], [0, 0]);
});

test('counts old screenshots apart, takes the bonus and shows the privacy policy', async () => {
  const { send, request, counts } = await start(result(event));
  await send({ old: true, purchaseToken: 'test-plan' });
  assert.deepEqual(counts.reserved, ['old']);
  assert.equal((await request('POST', '/api/analyses/bonus', JSON.stringify({ deviceId: DEVICE }))).statusCode, 200);
  assert.equal(counts.bonuses, 1);
  assert.match((await request('GET', '/privacy')).body, /mailto:help@example\.com/);
});

test('accepts only the Google Play app on a genuine phone, for this request', async () => {
  const body = Buffer.from('{"a":1}');
  const now = 1_800_000_000_000;
  const good = {
    requestDetails: {
      requestPackageName: 'app.snapvault',
      requestHash: createHash('sha256').update(body).digest('base64url'),
      timestampMillis: String(now - 1000),
    },
    appIntegrity: { appRecognitionVerdict: 'PLAY_RECOGNIZED' },
    deviceIntegrity: { deviceRecognitionVerdict: ['MEETS_DEVICE_INTEGRITY'] },
  };
  const verify = (verdict: any, token: string | undefined = 'token') =>
    playIntegrity('app.snapvault', async () => verdict, () => now)(token, body);
  await verify(good);
  const bad = [
    {},
    { ...good, requestDetails: { ...good.requestDetails, requestPackageName: 'copy' } },
    { ...good, requestDetails: { ...good.requestDetails, requestHash: 'other' } },
    { ...good, requestDetails: { ...good.requestDetails, timestampMillis: String(now - 3_600_000) } },
    { ...good, appIntegrity: { appRecognitionVerdict: 'UNRECOGNIZED_VERSION' } },
    { ...good, deviceIntegrity: {} },
  ];
  for (const verdict of bad) await assert.rejects(verify(verdict), { status: 403 });
  await assert.rejects(verify(good, ''), { status: 403 });
});

test('Pro follows what Google Play says about the purchase', async () => {
  const now = Date.parse('2026-12-28T10:00:00Z');
  const purchase = (state: string, expiryTime: string, productId = 'snapvault_pro') => ({
    subscriptionState: `SUBSCRIPTION_STATE_${state}`,
    lineItems: [{ productId, expiryTime }],
  });
  const later = '2027-01-28T10:00:00Z';
  const pro = async (answer: any) =>
    (await userFinder(async () => answer, () => now)({ deviceId: DEVICE, purchaseToken: 'token' })).pro;
  assert.equal(await pro(purchase('ACTIVE', later)), true);
  assert.equal(await pro(purchase('CANCELED', later)), true);
  assert.equal(await pro(purchase('CANCELED', '2026-12-01T00:00:00Z')), false);
  assert.equal(await pro(purchase('ON_HOLD', later)), false);
  assert.equal(await pro(purchase('ACTIVE', later, 'other')), false);
  const failing = (status: number) => userFinder(async () => { throw Object.assign(new Error('no'), { status }); });
  assert.deepEqual(await failing(404)({ deviceId: DEVICE, purchaseToken: 'invented' }), { id: DEVICE, pro: false });
  await assert.rejects(failing(500)({ deviceId: DEVICE, purchaseToken: 'token' }));
});

// Needs DynamoDB local: see "Tests" in README.md.
test('counts uses for each person and in total', { skip: !process.env.AWS_ENDPOINT_URL_DYNAMODB }, async () => {
  const db = new DynamoDBClient({ region: 'local', credentials: { accessKeyId: 'local', secretAccessKey: 'local' } });
  const TableName = `usage-${Date.now()}`;
  await db.send(
    new CreateTableCommand({
      TableName,
      BillingMode: 'PAY_PER_REQUEST',
      AttributeDefinitions: [{ AttributeName: 'id', AttributeType: 'S' }],
      KeySchema: [{ AttributeName: 'id', KeyType: 'HASH' }],
    }),
  );
  let today = new Date('2026-12-28T10:00:00Z');
  const limits = dynamoLimits(db, TableName, { analyses: 60, old: 2 }, () => today);
  const one = { id: 'one', pro: false };
  const results = await Promise.allSettled(Array.from({ length: 25 }, () => limits.reserve('analyses', one)));
  const made = results.filter((answer) => answer.status === 'fulfilled');
  assert.equal(made.length, 20);
  await assert.rejects(limits.reserve('analyses', one), { status: 429, message: /January 1/ });
  await made[0].value();
  await limits.reserve('analyses', one);

  await limits.addBonus(one);
  await limits.addBonus(one);
  await assert.rejects(limits.addBonus(one), { status: 429 });
  for (let i = 0; i < 10; i++) await limits.reserve('analyses', one);
  await assert.rejects(limits.reserve('analyses', one), { status: 429 });

  await assert.rejects(limits.reserve('old', one), { status: 429, message: /Pro/ });
  const pro = { id: 'two', pro: true };
  await limits.reserve('old', pro);
  await limits.reserve('old', pro);
  await assert.rejects(limits.reserve('old', pro), { status: 503 });
  for (let i = 0; i < 29; i++) await limits.reserve('analyses', pro);
  await assert.rejects(limits.reserve('analyses', pro), { status: 503, message: /tomorrow/ });

  today = new Date('2027-01-01T00:00:00Z');
  await limits.reserve('analyses', one);
});
