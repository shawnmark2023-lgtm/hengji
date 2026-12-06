import { ExactMath, assertSafeMinor, formatMoney } from './MoneyCore';

export type TransactionKind = 'EXPENSE' | 'INCOME' | 'REFUND';
export type TransactionSource = 'MANUAL' | 'FILE_IMPORT' | 'SHARE_EXTENSION' | 'OFFICIAL_CONNECTOR' | 'SAMPLE';
export type AssetStatus = 'ACTIVE' | 'STORED' | 'SOLD';
export type ItemCondition = 'MINT' | 'GOOD' | 'FAIR' | 'POOR';
export type QuoteProvenance = 'DEMO' | 'MANUAL' | 'AUTHORIZED_PARTNER' | 'OFFICIAL_API';
export type ImportBatchState = 'COMMITTED' | 'ROLLED_BACK';

export interface Money {
  minorUnits: number;
  currency: string;
}

export interface Merchant {
  displayName: string;
  normalizedName: string;
}

export interface TransactionRecord {
  id: string;
  kind: TransactionKind;
  amount: Money;
  bookedOn: string; // YYYY-MM-DD
  categoryId: string;
  merchant: Merchant | null;
  source: TransactionSource;
  note: string | null;
  originalTransactionId: string | null;
  importFingerprint: string | null;
  deletedAtEpochMillis: number | null;
}

export interface AssetRecord {
  id: string;
  name: string;
  categoryId: string;
  purchasePrice: Money;
  purchasedOn: string;
  status: AssetStatus;
  warrantyEndsOn: string | null;
  currentEstimatedValue: Money | null;
  saleTargetPrice: Money | null;
}

export interface MaintenanceCostRecord {
  id: string;
  assetId: string;
  occurredOn: string;
  amount: Money;
  description: string;
}

export interface UsageEventRecord {
  id: string;
  assetId: string;
  occurredOn: string;
  units: number;
}

export interface MarketQuoteRecord {
  id: string;
  assetId: string;
  providerId: string;
  provenance: QuoteProvenance;
  specification: string;
  condition: ItemCondition;
  price: Money;
  shippingFeeMinor: number;
  collectedOn: string;
  confidenceBasisPoints: number;
  isLive: boolean;
  sourceUrl: string | null;
}

export interface ImportBatchItemRecord {
  transactionId: string;
  fingerprint: string;
}

export interface ImportBatchRecord {
  batchId: string;
  sourceConnectorId: string;
  sourceDigest: string;
  state: ImportBatchState;
  createdAtEpochMillis: number;
  committedAtEpochMillis: number;
  rolledBackAtEpochMillis: number | null;
  items: ImportBatchItemRecord[];
}

export interface PersonalAnalysisRecord {
  createdAtEpochMillis: number;
  localDeduplicationKey: string;
  headline: string;
  summary: string;
  actionLabel: string;
  evidenceCodes: string[];
}

export interface InsightPreferenceRecord {
  mutedTypes: string[];
  ignoredDeduplicationKeys: string[];
  adoptedDeduplicationKeys: string[];
  snoozedUntilEpochMillisByKey: Record<string, number>;
  feedbackTypeByKey: Record<string, string>;
  personalAiEnabled: boolean;
  onboardingCompletedAtEpochMillis: number | null;
  monthlyBudgetMinor: number | null;
  personalAnalysisHistory: PersonalAnalysisRecord[];
  updatedAtEpochMillis: number;
}

export interface LedgerSnapshot {
  schemaVersion: number;
  revision: number;
  transactions: TransactionRecord[];
  assets: AssetRecord[];
  maintenanceCosts: MaintenanceCostRecord[];
  usageEvents: UsageEventRecord[];
  marketQuotes: MarketQuoteRecord[];
  importBatches: ImportBatchRecord[];
  insightPreferences: InsightPreferenceRecord;
}

export interface CategoryDescriptor {
  id: string;
  label: string;
}

export class HengjiCategories {
  static readonly entries: CategoryDescriptor[] = [
    { id: 'dining', label: '餐饮' },
    { id: 'transport', label: '交通' },
    { id: 'home', label: '居家' },
    { id: 'digital', label: '数码' },
    { id: 'clothing', label: '服饰' },
    { id: 'medical', label: '医疗' },
    { id: 'entertainment', label: '娱乐' },
    { id: 'education', label: '学习' },
    { id: 'other', label: '其他' },
  ];

  static labelForId(categoryId: string): string {
    for (let i = 0; i < HengjiCategories.entries.length; i++) {
      if (HengjiCategories.entries[i].id === categoryId) {
        return HengjiCategories.entries[i].label;
      }
    }
    return '其他';
  }

  static idForLabel(label: string): string {
    const trimmed = label.trim();
    for (let i = 0; i < HengjiCategories.entries.length; i++) {
      if (HengjiCategories.entries[i].label === trimmed) {
        return HengjiCategories.entries[i].id;
      }
    }
    return 'other';
  }

  static allLabels(): string[] {
    return HengjiCategories.entries.map((entry: CategoryDescriptor): string => entry.label);
  }
}

export function normalizeMerchantName(displayName: string): string {
  return displayName.trim().toLowerCase().replace(/\s+/g, ' ');
}

export function createMerchant(displayName: string): Merchant | null {
  const trimmed = displayName.trim();
  if (trimmed.length === 0) {
    return null;
  }
  return {
    displayName: trimmed,
    normalizedName: normalizeMerchantName(trimmed),
  };
}

export function spendingContributionMinor(tx: TransactionRecord): number {
  const units = assertSafeMinor(tx.amount.minorUnits, 'transaction.amount.minorUnits');
  if (tx.kind === 'EXPENSE') {
    return units;
  }
  if (tx.kind === 'REFUND') {
    return ExactMath.negate(units);
  }
  return 0;
}

export function quoteLandedMinor(quote: MarketQuoteRecord): number {
  return ExactMath.add(quote.price.minorUnits, quote.shippingFeeMinor);
}

export function defaultInsightPreferences(): InsightPreferenceRecord {
  return {
    mutedTypes: [],
    ignoredDeduplicationKeys: [],
    adoptedDeduplicationKeys: [],
    snoozedUntilEpochMillisByKey: {},
    feedbackTypeByKey: {},
    personalAiEnabled: true,
    onboardingCompletedAtEpochMillis: null,
    monthlyBudgetMinor: null,
    personalAnalysisHistory: [],
    updatedAtEpochMillis: 0,
  };
}

export const HARMONY_LEDGER_SCHEMA_VERSION = 6;

export function createEmptySnapshot(): LedgerSnapshot {
  return {
    schemaVersion: HARMONY_LEDGER_SCHEMA_VERSION,
    revision: 0,
    transactions: [],
    assets: [],
    maintenanceCosts: [],
    usageEvents: [],
    marketQuotes: [],
    importBatches: [],
    insightPreferences: defaultInsightPreferences(),
  };
}

export function validateMarketQuote(quote: MarketQuoteRecord): void {
  if ((quote.provenance === 'DEMO' || quote.provenance === 'MANUAL') && quote.isLive) {
    throw new Error(`${quote.provenance} quote cannot mark isLive true`);
  }
  assertSafeMinor(quote.price.minorUnits, 'quote.price.minorUnits');
  assertSafeMinor(quote.shippingFeeMinor, 'quote.shippingFeeMinor');
}

export function validateLedgerSnapshot(snapshot: LedgerSnapshot): void {
  if (!Number.isSafeInteger(snapshot.revision) || snapshot.revision < 0) {
    throw new Error('Invalid ledger revision');
  }
  const seenIds = new Set<string>();
  const activeById = new Map<string, TransactionRecord>();
  for (let i = 0; i < snapshot.transactions.length; i++) {
    const tx = snapshot.transactions[i];
    if (seenIds.has(tx.id)) {
      throw new Error(`Duplicate transaction id: ${tx.id}`);
    }
    seenIds.add(tx.id);
    assertSafeMinor(tx.amount.minorUnits, 'tx.amount.minorUnits');
    if (tx.amount.minorUnits <= 0) {
      throw new Error(`Transaction amount must be positive: ${tx.id}`);
    }
    if (!/^\d{4}-\d{2}-\d{2}$/.test(tx.bookedOn)) {
      throw new Error(`Invalid bookedOn date: ${tx.bookedOn}`);
    }
    if (tx.deletedAtEpochMillis === null) {
      activeById.set(tx.id, tx);
    }
  }
  activeById.forEach((tx: TransactionRecord): void => {
    if (tx.kind === 'REFUND' && tx.originalTransactionId !== null) {
      if (!activeById.has(tx.originalTransactionId)) {
        throw new Error(`Refund ${tx.id} references missing original ${tx.originalTransactionId}`);
      }
    }
  });
  for (let i = 0; i < snapshot.marketQuotes.length; i++) {
    validateMarketQuote(snapshot.marketQuotes[i]);
  }
}

export class HarmonyLedgerJsonCodec {
  static exportJson(snapshot: LedgerSnapshot): string {
    validateLedgerSnapshot(snapshot);
    return `${JSON.stringify(snapshot, null, 2)}\n`;
  }

  static importJson(raw: string): LedgerSnapshot {
    if (raw.trim().length === 0) {
      throw new Error('备份 JSON 内容为空');
    }
    const parsed = JSON.parse(raw) as Partial<LedgerSnapshot>;
    if (
      typeof parsed !== 'object' ||
      parsed === null ||
      !Array.isArray(parsed.transactions) ||
      !Array.isArray(parsed.assets)
    ) {
      throw new Error('JSON 结构不是受支持的恒迹账本备份');
    }
    const prefs = parsed.insightPreferences !== undefined && parsed.insightPreferences !== null
      ? parsed.insightPreferences
      : defaultInsightPreferences();
    const snapshot: LedgerSnapshot = {
      schemaVersion: typeof parsed.schemaVersion === 'number' ? parsed.schemaVersion : HARMONY_LEDGER_SCHEMA_VERSION,
      revision: typeof parsed.revision === 'number' ? parsed.revision : 0,
      transactions: parsed.transactions,
      assets: parsed.assets,
      maintenanceCosts: Array.isArray(parsed.maintenanceCosts) ? parsed.maintenanceCosts : [],
      usageEvents: Array.isArray(parsed.usageEvents) ? parsed.usageEvents : [],
      marketQuotes: Array.isArray(parsed.marketQuotes) ? parsed.marketQuotes : [],
      importBatches: Array.isArray(parsed.importBatches) ? parsed.importBatches : [],
      insightPreferences: {
        mutedTypes: Array.isArray(prefs.mutedTypes) ? prefs.mutedTypes : [],
        ignoredDeduplicationKeys: Array.isArray(prefs.ignoredDeduplicationKeys) ? prefs.ignoredDeduplicationKeys : [],
        adoptedDeduplicationKeys: Array.isArray(prefs.adoptedDeduplicationKeys) ? prefs.adoptedDeduplicationKeys : [],
        snoozedUntilEpochMillisByKey: prefs.snoozedUntilEpochMillisByKey ? prefs.snoozedUntilEpochMillisByKey : {},
        feedbackTypeByKey: prefs.feedbackTypeByKey ? prefs.feedbackTypeByKey : {},
        personalAiEnabled: typeof prefs.personalAiEnabled === 'boolean' ? prefs.personalAiEnabled : true,
        onboardingCompletedAtEpochMillis:
          typeof prefs.onboardingCompletedAtEpochMillis === 'number' ? prefs.onboardingCompletedAtEpochMillis : null,
        monthlyBudgetMinor: typeof prefs.monthlyBudgetMinor === 'number' ? prefs.monthlyBudgetMinor : null,
        personalAnalysisHistory: Array.isArray(prefs.personalAnalysisHistory) ? prefs.personalAnalysisHistory : [],
        updatedAtEpochMillis: typeof prefs.updatedAtEpochMillis === 'number' ? prefs.updatedAtEpochMillis : 0,
      },
    };
    validateLedgerSnapshot(snapshot);
    return snapshot;
  }
}

export class HarmonyLedgerCsvExporter {
  static exportCsv(transactions: TransactionRecord[]): string {
    const header = 'date,direction,amount,currency,category,merchant,source,note,fingerprint';
    const active = transactions.filter((tx: TransactionRecord): boolean => tx.deletedAtEpochMillis === null);
    const lines: string[] = [header];
    for (let i = 0; i < active.length; i++) {
      const tx = active[i];
      const majorFormatted = formatMoney(tx.amount.minorUnits, tx.amount.currency, false)
        .replace(/^(?:HK\$|US\$|¥|￥|\$|€|£)/, '')
        .replace(/,/g, '')
        .trim();
      const cells = [
        tx.bookedOn,
        tx.kind.toLowerCase(),
        majorFormatted,
        tx.amount.currency,
        HengjiCategories.labelForId(tx.categoryId),
        HarmonyLedgerCsvExporter.neutralizeCell(tx.merchant !== null ? tx.merchant.displayName : ''),
        tx.source.toLowerCase(),
        HarmonyLedgerCsvExporter.neutralizeCell(tx.note !== null ? tx.note : ''),
        tx.importFingerprint !== null ? tx.importFingerprint : '',
      ];
      lines.push(cells.map(HarmonyLedgerCsvExporter.escapeCsv).join(','));
    }
    return `${lines.join('\n')}\n`;
  }

  private static neutralizeCell(value: string): string {
    if (value.length > 0 && (value.charAt(0) === '\t' || value.charAt(0) === '\r')) {
      return `'${value}`;
    }
    const trimmedLeft = value.replace(/^[ ]+/, '');
    if (trimmedLeft.length > 0) {
      const first = trimmedLeft.charAt(0);
      if (first === '=' || first === '+' || first === '-' || first === '@' || first === '\t' || first === '\r') {
        return `'${value}`;
      }
    }
    return value;
  }

  private static escapeCsv(value: string): string {
    if (value.includes(',') || value.includes('"') || value.includes('\n') || value.includes('\r')) {
      return `"${value.replace(/"/g, '""')}"`;
    }
    return value;
  }
}

export function createDemoSnapshot(todayIso: string): LedgerSnapshot {
  const shiftDate = (daysAgo: number): string => {
    const baseMs = Date.parse(`${todayIso}T00:00:00Z`);
    const target = new Date(baseMs - daysAgo * 86400000);
    const y = target.getUTCFullYear().toString().padStart(4, '0');
    const m = (target.getUTCMonth() + 1).toString().padStart(2, '0');
    const d = target.getUTCDate().toString().padStart(2, '0');
    return `${y}-${m}-${d}`;
  };
  return {
    schemaVersion: HARMONY_LEDGER_SCHEMA_VERSION,
    revision: 1,
    transactions: [
      {
        id: 'demo-tx-1',
        kind: 'EXPENSE',
        amount: { minorUnits: 3280, currency: 'CNY' },
        bookedOn: shiftDate(1),
        categoryId: 'dining',
        merchant: createMerchant('社区早茶铺'),
        source: 'SAMPLE',
        note: '演示账本记录',
        originalTransactionId: null,
        importFingerprint: null,
        deletedAtEpochMillis: null,
      },
      {
        id: 'demo-tx-2',
        kind: 'EXPENSE',
        amount: { minorUnits: 12900, currency: 'CNY' },
        bookedOn: shiftDate(2),
        categoryId: 'transport',
        merchant: createMerchant('地铁月卡充值'),
        source: 'SAMPLE',
        note: '演示账本记录',
        originalTransactionId: null,
        importFingerprint: null,
        deletedAtEpochMillis: null,
      },
      {
        id: 'demo-tx-3',
        kind: 'EXPENSE',
        amount: { minorUnits: 10000, currency: 'CNY' },
        bookedOn: shiftDate(3),
        categoryId: 'dining',
        merchant: createMerchant('街角咖啡馆'),
        source: 'SAMPLE',
        note: '演示账本记录',
        originalTransactionId: null,
        importFingerprint: null,
        deletedAtEpochMillis: null,
      },
    ],
    assets: [
      {
        id: 'asset-headphones',
        name: '无线降噪耳机',
        categoryId: 'digital',
        purchasePrice: { minorUnits: 189900, currency: 'CNY' },
        purchasedOn: shiftDate(120),
        status: 'ACTIVE',
        warrantyEndsOn: null,
        currentEstimatedValue: { minorUnits: 122000, currency: 'CNY' },
        saleTargetPrice: null,
      },
      {
        id: 'asset-chair',
        name: '人体工学办公椅',
        categoryId: 'home',
        purchasePrice: { minorUnits: 349900, currency: 'CNY' },
        purchasedOn: shiftDate(200),
        status: 'ACTIVE',
        warrantyEndsOn: null,
        currentEstimatedValue: { minorUnits: 265000, currency: 'CNY' },
        saleTargetPrice: null,
      },
    ],
    maintenanceCosts: [],
    usageEvents: [
      { id: 'u-1', assetId: 'asset-headphones', occurredOn: shiftDate(10), units: 12 },
      { id: 'u-2', assetId: 'asset-chair', occurredOn: shiftDate(10), units: 45 },
    ],
    marketQuotes: [
      {
        id: 'demo-q-1',
        assetId: 'asset-headphones',
        providerId: 'demo-market',
        provenance: 'DEMO',
        specification: '国行良好（非实时示例）',
        condition: 'GOOD',
        price: { minorUnits: 122000, currency: 'CNY' },
        shippingFeeMinor: 0,
        collectedOn: todayIso,
        confidenceBasisPoints: 5000,
        isLive: false,
        sourceUrl: null,
      },
      {
        id: 'demo-q-2',
        assetId: 'asset-chair',
        providerId: 'demo-market',
        provenance: 'DEMO',
        specification: '黑色良好（非实时示例）',
        condition: 'GOOD',
        price: { minorUnits: 265000, currency: 'CNY' },
        shippingFeeMinor: 0,
        collectedOn: todayIso,
        confidenceBasisPoints: 5000,
        isLive: false,
        sourceUrl: null,
      },
    ],
    importBatches: [],
    insightPreferences: {
      mutedTypes: [],
      ignoredDeduplicationKeys: [],
      adoptedDeduplicationKeys: [],
      snoozedUntilEpochMillisByKey: {},
      feedbackTypeByKey: {},
      personalAiEnabled: true,
      onboardingCompletedAtEpochMillis: 1,
      monthlyBudgetMinor: 500000,
      personalAnalysisHistory: [],
      updatedAtEpochMillis: 1,
    },
  };
}
