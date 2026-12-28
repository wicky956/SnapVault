import test from 'node:test';
import assert from 'node:assert/strict';
import { redactSensitiveText } from './privacyRedactor';

test('redacts Luhn-valid payment card numbers while keeping normal dates and order IDs', () => {
  const input = 'Receipt #8849201 Paid with Visa 4532 0151 1283 0366 on 2026-06-14 Total $42.50';
  const result = redactSensitiveText(input);
  assert.equal(result.redactedCount, 1);
  assert.deepEqual(result.redactedTypes, ['Card number']);
  assert.ok(result.redactedText.includes('[REDACTED CARD]'));
  assert.ok(!result.redactedText.includes('4532'));
  assert.ok(result.redactedText.includes('$42.50'));
});

test('redacts OTP verification codes and passwords', () => {
  const input = 'Your verification code: 849201. Temporary password=Summer2026! Please sign in.';
  const result = redactSensitiveText(input);
  assert.equal(result.redactedCount, 2);
  assert.ok(result.redactedTypes.includes('One-time code'));
  assert.ok(result.redactedTypes.includes('Password / secret'));
  assert.ok(!result.redactedText.includes('849201'));
  assert.ok(!result.redactedText.includes('Summer2026!'));
});

test('respects disabled redaction toggles', () => {
  const input = 'OTP code: 441920';
  const result = redactSensitiveText(input, {
    redactCards: true,
    redactOtps: false,
    redactPasswords: true,
  });
  assert.equal(result.redactedCount, 0);
  assert.equal(result.redactedText, input);
});
