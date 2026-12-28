import { createHash } from 'node:crypto';
import { UserError } from './errors.ts';

/** Throws unless the request body was sent by the app from Google Play on a genuine phone. */
export type CheckIntegrity = (token: string | undefined, body: Buffer) => Promise<void>;

const MAX_AGE_MS = 10 * 60_000;

export function playIntegrity(
  packageName: string,
  decode: (token: string) => Promise<any>,
  now: () => number = Date.now,
): CheckIntegrity {
  return async (token, body) => {
    const reject = (reason: string) => {
      console.warn(`Integrity check failed: ${reason}`);
      return new UserError(403, 'Install SnapVault from Google Play to use AI details.');
    };
    if (!token) throw reject('no token');
    let verdict: any;
    try {
      verdict = await decode(token);
    } catch (error: any) {
      if (error?.status === 400 || error?.response?.status === 400) throw reject('invalid token');
      console.error(error);
      throw new UserError(503, "We couldn't check the app right now. Please try again.");
    }
    const request = verdict?.requestDetails;
    if (request?.requestPackageName !== packageName) throw reject('other package');
    if (request.requestHash !== createHash('sha256').update(body).digest('base64url')) throw reject('other request');
    if (!(Math.abs(now() - Number(request.timestampMillis)) < MAX_AGE_MS)) throw reject('old token');
    if (verdict.appIntegrity?.appRecognitionVerdict !== 'PLAY_RECOGNIZED') {
      throw reject(`app ${verdict.appIntegrity?.appRecognitionVerdict}`);
    }
    if (!verdict.deviceIntegrity?.deviceRecognitionVerdict?.includes('MEETS_DEVICE_INTEGRITY')) {
      throw reject('device not recognized');
    }
  };
}
