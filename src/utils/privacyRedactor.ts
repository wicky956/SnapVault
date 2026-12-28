export interface RedactionOptions {
  redactCards: boolean;
  redactOtps: boolean;
  redactPasswords: boolean;
}

export interface RedactionResult {
  redactedText: string;
  redactedCount: number;
  redactedTypes: string[];
}

export const DEFAULT_REDACTION_OPTIONS: RedactionOptions = {
  redactCards: true,
  redactOtps: true,
  redactPasswords: true,
};

const CARD_REGEX = /\b(?:\d[ -]*?){13,19}\b/g;
const OTP_CONTEXT_REGEX =
  /\b(code|otp|verification|verify|passcode|pin|2fa|security code|one-time)([\s:=-]{1,12})(\d{4,8})\b/gi;
const PASSWORD_REGEX =
  /\b(password|passwd|pwd|passphrase|secret|api[_-]?key|token)([\s:=-]{1,6})([^\s,;]{4,64})/gi;

function isPlausibleCardNumber(raw: string): boolean {
  const digits = raw.replace(/\D/g, '');
  if (digits.length < 13 || digits.length > 19) return false;
  // Luhn check
  let sum = 0;
  let shouldDouble = false;
  for (let i = digits.length - 1; i >= 0; i--) {
    let digit = parseInt(digits[i], 10);
    if (shouldDouble) {
      digit *= 2;
      if (digit > 9) digit -= 9;
    }
    sum += digit;
    shouldDouble = !shouldDouble;
  }
  return sum % 10 === 0;
}

export function redactSensitiveText(
  input: string,
  options: RedactionOptions = DEFAULT_REDACTION_OPTIONS,
): RedactionResult {
  if (!input) {
    return { redactedText: '', redactedCount: 0, redactedTypes: [] };
  }

  let output = input;
  let count = 0;
  const typesSet = new Set<string>();

  if (options.redactCards) {
    output = output.replace(CARD_REGEX, (match) => {
      if (isPlausibleCardNumber(match)) {
        count += 1;
        typesSet.add('Card number');
        return '[REDACTED CARD]';
      }
      return match;
    });
  }

  if (options.redactOtps) {
    output = output.replace(OTP_CONTEXT_REGEX, (_match, label, sep) => {
      count += 1;
      typesSet.add('One-time code');
      return `${label}${sep}[REDACTED CODE]`;
    });
  }

  if (options.redactPasswords) {
    output = output.replace(PASSWORD_REGEX, (_match, label, sep) => {
      count += 1;
      typesSet.add('Password / secret');
      return `${label}${sep}[REDACTED SECRET]`;
    });
  }

  return {
    redactedText: output,
    redactedCount: count,
    redactedTypes: Array.from(typesSet).slice(0, 6),
  };
}
