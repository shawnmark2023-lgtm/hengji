import { describe, it } from 'node:test';
import assert from 'node:assert/strict';

import { ExactMath, MinorUnitsParser, formatMoney, sanitizeMoneyInput } from '../entry/src/main/ets/core/MoneyCore';
import {
  HarmonyLedgerCsvExporter,
  HarmonyLedgerJsonCodec,
  createEmptySnapshot,
  validateLedgerSnapshot,
} from '../entry/src/main/ets/core/LedgerModels';
import {
  HarmonyTransactionImporter,
  LocalCategorySuggester,
  QuickEntryTextParser,
  StableTransactionFingerprint,
} from '../entry/src/main/ets/core/HarmonyBillImporter';
import { HarmonyInsightsEngine } from '../entry/src/main/ets/core/HarmonyInsightsEngine';

describe('HarmonyOS Core Money & Fingerprints', () => {
  it('enforces exact minor unit arithmetic and ISO currency scales', () => {
    assert.equal(MinorUnitsParser.parse('¥123.40', 'CNY'), 12340);
    assert.equal(MinorUnitsParser.parse('(49.74)', 'CNY'), 4974);
    assert.equal(MinorUnitsParser.parse('US$18.50', 'USD'), 1850);
    assert.equal(MinorUnitsParser.parse('1200', 'JPY'), 1200);
    assert.equal(MinorUnitsParser.parse('12.345', 'CNY'), null);
    assert.equal(formatMoney(1234567, 'CNY'), '¥12,345.67');
    assert.equal(formatMoney(-459, 'CNY'), '−¥4.59');
    assert.equal(formatMoney(800, 'CNY', true), '+¥8.00');
    assert.equal(formatMoney(800, 'USD'), '$8.00');
    assert.equal(ExactMath.multiplyDivideRounded(1000, 1, 3, 'HALF_AWAY_FROM_ZERO'), 333);
    assert.equal(ExactMath.multiplyDivideRounded(1000, 2, 3, 'HALF_AWAY_FROM_ZERO'), 667);
    assert.equal(sanitizeMoneyInput('12a.345'), '12.34');
  });

  it('matches Kotlin StableTransactionFingerprint FNV-1a output format', () => {
    const fp1 = StableTransactionFingerprint.create(
      '2026-03-01',
      125000,
      'CNY',
      'EXPENSE',
      'KEYSTONE LETTINGS RENT MAR',
      null,
      'local-file-csv'
    );
    const fp2 = StableTransactionFingerprint.create(
      '2026-03-01',
      125000,
      'CNY',
      'EXPENSE',
      '  keystone   lettings rent mar ',
      '',
      'LOCAL-FILE-CSV'
    );
    assert.ok(/^hj1_[0-9a-f]{32}$/.test(fp1));
    assert.equal(fp1, fp2);
  });
});

describe('HarmonyOS Real-World Bill Import & Category Alignment', () => {
  it('handles signed UK bank CSV with transfers skipped and ADOBE categorized as digital', () => {
    const bankCsv = [
      'date,description,amount,category',
      '2026-03-01,PAYROLL HARBOR & PINE LTD,3150.00,salary',
      '2026-03-01,KEYSTONE LETTINGS RENT MAR,-1250.00,housing',
      '2026-03-02,NETFLIX.COM 866-579-7172,-15.99,subscriptions',
      '2026-03-09,TRANSFER TO SAVINGS 4471,-500.00,transfers',
      '2026-03-13,FREELANCE INV-0311 BRIGHTLINE,720.00,freelance-income',
      '2026-03-15,ADOBE *CREATIVE CLOUD,-19.97,subscriptions',
      '2026-03-16,REFUND AMZN Mktp UK,23.99,refunds',
    ].join('\n');

    const inspected = HarmonyTransactionImporter.inspectCsv(bankCsv, 'jev_sample.csv');
    const mapping = HarmonyTransactionImporter.suggestMapping(inspected.summary.fields);
    assert.equal(mapping.occurredAt, 'date');
    assert.equal(mapping.amount, 'amount');
    assert.equal(mapping.merchant, 'description');
    assert.equal(mapping.category, 'category');

    const preview = HarmonyTransactionImporter.previewRows(inspected.rows, mapping, 'local-file-csv');
    assert.equal(preview.readyCount, 6);
    assert.equal(preview.invalidCount, 1);

    const accepted = new Set<string>(
      preview.candidates.map((c) => (c.transaction !== null ? c.transaction.fingerprint : '')).filter((s) => s.length > 0)
    );
    const committed = HarmonyTransactionImporter.commitPreviewToSnapshot(
      createEmptySnapshot(),
      preview,
      accepted,
      1772300000000,
      'doc:jev'
    );
    assert.equal(committed.insertedCount, 6);
    assert.equal(
      committed.nextSnapshot.transactions.find((t) => t.merchant?.displayName.includes('ADOBE'))?.categoryId,
      'digital'
    );
    assert.equal(
      committed.nextSnapshot.transactions.find((t) => t.merchant?.displayName.includes('NETFLIX'))?.categoryId,
      'entertainment'
    );
    assert.equal(
      committed.nextSnapshot.transactions.find((t) => t.kind === 'REFUND')?.categoryId,
      'home'
    );
  });

  it('parses Alipay preamble, closed orders, WeChat inner quotes/tabs, and word boundaries', () => {
    const wechatCsv = [
      '微信支付账单明细,,,,,,,,,,',
      '----------------------微信支付账单明细列表--------------------,,,,,,,,,,',
      '交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注',
      '2023-07-09 13:25:22,"商户消费","云膳过桥米线(传奇广场店)","总共消费:28.16","支出",¥28.16,"中国银行(1234)","支付成功","3985734"\t,"129847129"\t,"/"',
      '2021-07-18 10:48:09,商户消费,打开拼多多，点击底部"多多视频","/",收入,¥0.07,/,充值成功,wx-quote-1,m-1,"/"',
      '2020-02-14 01:32:14,购买理财通,理财通,"鹏华增值宝",/,¥10000.00,工商银行,支付成功,wx-neutral-1,m-2,"/"',
    ].join('\n');

    const inspected = HarmonyTransactionImporter.inspectCsv(wechatCsv, 'wechat.csv');
    const mapping = HarmonyTransactionImporter.suggestMapping(inspected.summary.fields);
    const preview = HarmonyTransactionImporter.previewRows(inspected.rows, mapping, 'local-file-csv');
    assert.equal(preview.readyCount, 2);
    assert.equal(preview.invalidCount, 1);

    const catHotelBooking = LocalCategorySuggester.suggest('Hotel Booking');
    assert.equal(catHotelBooking, '娱乐');
    const catNetflix = LocalCategorySuggester.suggest('Netflix Subscription');
    assert.equal(catNetflix, '娱乐');

    const alipayCsv = [
      '------------------------------------------------------------------------------------',
      '导出信息：',
      '支付宝账户：xx@gmail.com',
      '------------------------支付宝（中国）网络技术有限公司 电子客户回单------------------------',
      '交易时间 ,交易分类 ,交易对方 ,对方账号 ,商品说明 ,收/支 ,金额 ,收/付款方式 ,交易状态 ,交易订单号 ,商家订单号 ,备注 ,',
      '2023-02-12 21:32:14 ,亲友代付 ,亲属商户 ,/ ,亲情卡 ,支出 ,49.74 ,信用卡 ,交易成功 ,ali-1 ,m-1 , ,',
      '2023-02-04 18:21:04 ,退款 ,亲属商户 ,/ ,退款-亲情卡 ,不计收支 ,16.03 ,信用卡 ,退款成功 ,ali-2 ,m-2 , ,',
      '2023-01-09 18:21:50 ,交通出行 ,一卡通 ,/ ,一卡通充值 ,支出 ,50.00 ,余额宝 ,交易关闭 ,ali-3 ,m-3 , ,',
    ].join('\n');
    const aliInspected = HarmonyTransactionImporter.inspectCsv(alipayCsv, 'alipay.csv');
    const aliMap = HarmonyTransactionImporter.suggestMapping(aliInspected.summary.fields);
    const aliPreview = HarmonyTransactionImporter.previewRows(aliInspected.rows, aliMap, 'local-file-csv');
    assert.equal(aliPreview.readyCount, 2);
    assert.equal(aliPreview.invalidCount, 1);
    const refundCandidate = aliPreview.candidates[1];
    assert.equal(refundCandidate.transaction?.direction, 'REFUND');
    assert.equal(refundCandidate.transaction?.note, '退款-亲情卡');
    assert.equal(
      HarmonyTransactionImporter.normalizeCategoryId(
        refundCandidate.transaction?.category ?? null,
        refundCandidate.transaction?.merchant ?? null,
        refundCandidate.transaction?.note ?? null
      ),
      'home'
    );

    const parsedQuick = QuickEntryTextParser.parse('昨天 瑞幸咖啡 19.9 #餐饮', '2026-12-05');
    assert.equal(parsedQuick.bookedOn, '2026-12-04');
    assert.equal(parsedQuick.amountMinor, 1990);
    assert.equal(parsedQuick.merchant, '瑞幸咖啡');
    assert.equal(parsedQuick.categoryLabel, '餐饮');
  });
});

describe('HarmonyOS Backup Codec, Atomic Batch Rollback & Insights', () => {
  it('supports lossless JSON backup, formula-safe CSV export, batch rollback, and historical insight anchoring', () => {
    const csv = [
      'date,description,amount,category',
      '2026-01-05,=HYPERLINK("bad"),25.00,Food',
      '2026-01-10,Cloud Storage,100.00,Subscriptions',
      '2026-02-10,Cloud Storage,100.00,Subscriptions',
      '2026-03-10,Cloud Storage,100.00,Subscriptions',
      '2026-03-11,Apartment Rent,3000.00,Rent',
      '2026-03-12,Panadol,500.00,Health',
      '2026-03-13,Uber Ride,400.00,Transport',
      '2026-03-14,Foodpanda,400.00,Food',
    ].join('\n');
    const inspected = HarmonyTransactionImporter.inspectCsv(csv, 'multi.csv');
    const map = HarmonyTransactionImporter.suggestMapping(inspected.summary.fields);
    const preview = HarmonyTransactionImporter.previewRows(inspected.rows, map, 'local-file-csv');
    assert.equal(preview.invalidCount, 1);
    assert.equal(preview.readyCount, 7);

    const accepted = new Set<string>(
      preview.candidates.map((c) => (c.transaction !== null ? c.transaction.fingerprint : '')).filter((s) => s.length > 0)
    );
    const committed = HarmonyTransactionImporter.commitPreviewToSnapshot(
      createEmptySnapshot(),
      preview,
      accepted,
      1772300000000,
      'doc:multi'
    );
    validateLedgerSnapshot(committed.nextSnapshot);

    const jsonText = HarmonyLedgerJsonCodec.exportJson(committed.nextSnapshot);
    const restored = HarmonyLedgerJsonCodec.importJson(jsonText);
    assert.equal(restored.transactions.length, 7);

    const csvOut = HarmonyLedgerCsvExporter.exportCsv(restored.transactions);
    assert.ok(csvOut.includes('Cloud Storage'));

    const summary = HarmonyInsightsEngine.analyze(restored, '2026-12-05');
    assert.equal(summary.anchorMonthKey, '2026-03');
    assert.equal(summary.isHistoricalAnchor, true);
    assert.equal(summary.periodSpendMinor, 440000);
    assert.equal(summary.subscriptions.length, 1);
    assert.equal(summary.subscriptions[0].cadenceLabel, '每月');
    assert.ok(summary.insights.some((ins) => ins.type === 'CATEGORY_CONCENTRATION'));

    const rolledBack = HarmonyTransactionImporter.rollbackBatchInSnapshot(restored, committed.batchId, 1772300005000);
    assert.equal(rolledBack.alreadyRolledBack, false);
    assert.equal(rolledBack.removedCount, 7);
    assert.equal(rolledBack.nextSnapshot.transactions.length, 0);
  });

  it('enforces schema v6, UTF-8 byte checks, tab formula escaping, comma grouping, and multi-tier subscriptions', () => {
    const empty = createEmptySnapshot();
    assert.equal(empty.schemaVersion, 6);
    assert.equal(MinorUnitsParser.parse('1,23.45', 'CNY'), null);
    assert.equal(MinorUnitsParser.parse('+-12.00', 'CNY'), null);
    assert.equal(MinorUnitsParser.parse('1,234.56', 'CNY'), 123456);

    const exported = HarmonyLedgerCsvExporter.exportCsv([
      {
        id: 'tab-tx',
        kind: 'EXPENSE',
        amount: { minorUnits: 1500, currency: 'JPY' },
        bookedOn: '2026-07-15',
        categoryId: 'dining',
        merchant: { displayName: '\t=CMD()', normalizedName: '=cmd()' },
        source: 'MANUAL',
        note: null,
        originalTransactionId: null,
        importFingerprint: null,
        deletedAtEpochMillis: null,
      },
    ]);
    assert.ok(exported.includes("'\t=CMD()"));
    assert.ok(exported.includes(',1500,JPY,'));

    assert.throws(
      () => HarmonyTransactionImporter.inspectCsv(`a,b\n${'汉'.repeat(200)},1`, 'big.csv', false, { maxBytes: 300, maxRows: 100, maxColumns: 10, maxCellCharacters: 4096 }),
      /大小限制/
    );

    const multiTier = createEmptySnapshot();
    multiTier.transactions = [
      { id: 'm1', kind: 'EXPENSE', amount: { minorUnits: 1800, currency: 'CNY' }, bookedOn: '2026-01-01', categoryId: 'digital', merchant: { displayName: 'CloudCo', normalizedName: 'cloudco' }, source: 'MANUAL', note: null, originalTransactionId: null, importFingerprint: null, deletedAtEpochMillis: null },
      { id: 'm2', kind: 'EXPENSE', amount: { minorUnits: 1800, currency: 'CNY' }, bookedOn: '2026-02-01', categoryId: 'digital', merchant: { displayName: 'CloudCo', normalizedName: 'cloudco' }, source: 'MANUAL', note: null, originalTransactionId: null, importFingerprint: null, deletedAtEpochMillis: null },
      { id: 'm3', kind: 'EXPENSE', amount: { minorUnits: 1800, currency: 'CNY' }, bookedOn: '2026-03-01', categoryId: 'digital', merchant: { displayName: 'CloudCo', normalizedName: 'cloudco' }, source: 'MANUAL', note: null, originalTransactionId: null, importFingerprint: null, deletedAtEpochMillis: null },
      { id: 'w1', kind: 'EXPENSE', amount: { minorUnits: 500, currency: 'CNY' }, bookedOn: '2026-03-02', categoryId: 'digital', merchant: { displayName: 'CloudCo', normalizedName: 'cloudco' }, source: 'MANUAL', note: null, originalTransactionId: null, importFingerprint: null, deletedAtEpochMillis: null },
      { id: 'w2', kind: 'EXPENSE', amount: { minorUnits: 500, currency: 'CNY' }, bookedOn: '2026-03-09', categoryId: 'digital', merchant: { displayName: 'CloudCo', normalizedName: 'cloudco' }, source: 'MANUAL', note: null, originalTransactionId: null, importFingerprint: null, deletedAtEpochMillis: null },
      { id: 'w3', kind: 'EXPENSE', amount: { minorUnits: 500, currency: 'CNY' }, bookedOn: '2026-03-16', categoryId: 'digital', merchant: { displayName: 'CloudCo', normalizedName: 'cloudco' }, source: 'MANUAL', note: null, originalTransactionId: null, importFingerprint: null, deletedAtEpochMillis: null },
    ];
    const analyzed = HarmonyInsightsEngine.analyze(multiTier, '2026-04-01');
    assert.equal(analyzed.subscriptions.length, 2);
  });
});
