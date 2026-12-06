export type MoneyRounding = 'HALF_AWAY_FROM_ZERO' | 'DOWN';

const MAX_SAFE_MINOR = 9007199254740991; // Number.MAX_SAFE_INTEGER

const CURRENCY_SCALES: Record<string, number> = {
  JPY: 0,
  KRW: 0,
  CLP: 0,
  VND: 0,
  BHD: 3,
  IQD: 3,
  JOD: 3,
  KWD: 3,
  LYD: 3,
  OMR: 3,
  TND: 3,
  CLF: 4,
  CNY: 2,
  USD: 2,
  EUR: 2,
  GBP: 2,
  HKD: 2,
  TWD: 2,
  SGD: 2,
};

const CURRENCY_PREFIXES: Record<string, string> = {
  CNY: '¥',
  USD: '$',
  EUR: '€',
  GBP: '£',
  JPY: '¥',
  HKD: 'HK$',
};

export function currencyScale(currencyCode: string): number {
  const normalized = currencyCode.trim().toUpperCase();
  const found = CURRENCY_SCALES[normalized];
  return found !== undefined ? found : 2;
}

export function currencyDisplayPrefix(currencyCode: string): string {
  const normalized = currencyCode.trim().toUpperCase();
  const found = CURRENCY_PREFIXES[normalized];
  return found !== undefined ? found : `${normalized} `;
}

export function assertSafeMinor(value: number, label: string = 'minorUnits'): number {
  if (!Number.isSafeInteger(value) || value > MAX_SAFE_MINOR || value < -MAX_SAFE_MINOR) {
    throw new Error(`${label} exceeds safe integer range: ${value}`);
  }
  return value === 0 ? 0 : value;
}

export class ExactMath {
  static add(left: number, right: number): number {
    assertSafeMinor(left, 'left');
    assertSafeMinor(right, 'right');
    const sum = left + right;
    return assertSafeMinor(sum, 'sum');
  }

  static subtract(left: number, right: number): number {
    assertSafeMinor(left, 'left');
    assertSafeMinor(right, 'right');
    const diff = left - right;
    return assertSafeMinor(diff, 'diff');
  }

  static negate(value: number): number {
    assertSafeMinor(value, 'value');
    return value === 0 ? 0 : -value;
  }

  static multiply(left: number, right: number): number {
    assertSafeMinor(left, 'left');
    assertSafeMinor(right, 'right');
    const product = BigInt(left) * BigInt(right);
    const max = BigInt(MAX_SAFE_MINOR);
    if (product > max || product < -max) {
      throw new Error(`Product overflows safe minor units: ${product.toString()}`);
    }
    const numeric = Number(product);
    return numeric === 0 ? 0 : numeric;
  }

  static multiplyDivideRounded(
    value: number,
    multiplier: number,
    divisor: number,
    rounding: MoneyRounding = 'HALF_AWAY_FROM_ZERO'
  ): number {
    assertSafeMinor(value, 'value');
    assertSafeMinor(multiplier, 'multiplier');
    assertSafeMinor(divisor, 'divisor');
    if (divisor === 0) {
      throw new Error('Division by zero in money calculation');
    }
    if (value === 0 || multiplier === 0) {
      return 0;
    }
    const numerator = BigInt(value) * BigInt(multiplier);
    const den = BigInt(divisor);
    const zero = BigInt(0);
    const negative = (numerator < zero) !== (den < zero);
    const absNum = numerator < zero ? -numerator : numerator;
    const absDen = den < zero ? -den : den;
    let quotient = absNum / absDen;
    const remainder = absNum % absDen;
    if (rounding === 'HALF_AWAY_FROM_ZERO' && remainder * BigInt(2) >= absDen) {
      quotient = quotient + BigInt(1);
    }
    const signed = negative ? -quotient : quotient;
    const max = BigInt(MAX_SAFE_MINOR);
    if (signed > max || signed < -max) {
      throw new Error(`Quotient overflows safe minor units: ${signed.toString()}`);
    }
    const result = Number(signed);
    return result === 0 ? 0 : result;
  }
}

export class MinorUnitsParser {
  static parse(
    raw: string,
    currency: string = 'CNY',
    encoding: 'MAJOR_DECIMAL' | 'MINOR_UNITS' = 'MAJOR_DECIMAL'
  ): number | null {
    const trimmed = raw.trim();
    if (trimmed.length === 0) {
      return null;
    }
    const isParenthesized = trimmed.startsWith('(') && trimmed.endsWith(')');
    const unwrapped = isParenthesized ? `-${trimmed.substring(1, trimmed.length - 1).trim()}` : trimmed;
    let signPrefix = '';
    if (unwrapped.startsWith('-')) {
      signPrefix = '-';
    } else if (unwrapped.startsWith('+')) {
      signPrefix = '+';
    }
    let body = unwrapped;
    if (body.startsWith('-') || body.startsWith('+')) {
      body = body.substring(1);
    }
    body = body.trim();
    const symbolPrefixes = ['US$', 'HK$', 'CN¥', '¥', '￥', '$', '€', '£'];
    for (let i = 0; i < symbolPrefixes.length; i++) {
      const sym = symbolPrefixes[i];
      if (body.startsWith(sym)) {
        body = body.substring(sym.length).trim();
        break;
      }
    }
    if (body.length === 0 || body.startsWith('-') || body.startsWith('+')) {
      return null;
    }
    if (encoding === 'MINOR_UNITS') {
      const compact = body.replace(/,/g, '');
      const normalizedMinor = `${signPrefix}${compact}`;
      if (!/^[+-]?\d+$/.test(normalizedMinor)) {
        return null;
      }
      const parsedInt = Number(normalizedMinor);
      if (!Number.isSafeInteger(parsedInt)) {
        return null;
      }
      return Math.abs(parsedInt);
    }
    const groupedMatch = /^([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.([0-9]+))?$/.exec(body);
    if (groupedMatch === null) {
      return null;
    }
    const scale = currencyScale(currency);
    const wholePart = groupedMatch[1].replace(/,/g, '');
    const fractionPart = groupedMatch[2] !== undefined ? groupedMatch[2] : '';
    if (fractionPart.length > scale) {
      return null;
    }
    const factor = BigInt(10) ** BigInt(scale);
    const whole = BigInt(wholePart);
    const fractionPadded = fractionPart.padEnd(scale, '0');
    const fraction = BigInt(fractionPadded.length > 0 ? fractionPadded : '0');
    const total = whole * factor + fraction;
    if (total > BigInt(MAX_SAFE_MINOR)) {
      return null;
    }
    return Number(total);
  }
}

export function formatMoney(
  minorUnits: number,
  currencyCode: string = 'CNY',
  showSign: boolean = false
): string {
  const safe = assertSafeMinor(minorUnits, 'minorUnits');
  const negative = safe < 0;
  const absValue = negative ? -safe : safe;
  const scale = currencyScale(currencyCode);
  let factor = 1;
  for (let i = 0; i < scale; i++) {
    factor *= 10;
  }
  const whole = Math.floor(absValue / factor).toString();
  const parts: string[] = [];
  for (let i = whole.length; i > 0; i -= 3) {
    const start = Math.max(0, i - 3);
    parts.unshift(whole.substring(start, i));
  }
  const grouped = parts.join(',');
  let sign = '';
  if (negative) {
    sign = '−';
  } else if (showSign && safe > 0) {
    sign = '+';
  }
  const prefix = currencyDisplayPrefix(currencyCode);
  if (scale === 0) {
    return `${sign}${prefix}${grouped}`;
  }
  const cents = (absValue % factor).toString().padStart(scale, '0');
  return `${sign}${prefix}${grouped}.${cents}`;
}

export function sanitizeMoneyInput(raw: string): string {
  let result = '';
  let dotSeen = false;
  let decimalCount = 0;
  for (let i = 0; i < raw.length; i++) {
    const ch = raw.charAt(i);
    if (ch >= '0' && ch <= '9') {
      if (dotSeen) {
        if (decimalCount < 2) {
          result += ch;
          decimalCount += 1;
        }
      } else if (result.length < 10) {
        result += ch;
      }
    } else if (ch === '.' && !dotSeen) {
      dotSeen = true;
      result += result.length === 0 ? '0.' : '.';
    }
  }
  return result;
}
