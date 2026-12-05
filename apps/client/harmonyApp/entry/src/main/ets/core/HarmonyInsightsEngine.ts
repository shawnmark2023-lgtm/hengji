import {
  AssetRecord,
  HengjiCategories,
  LedgerSnapshot,
  MaintenanceCostRecord,
  MarketQuoteRecord,
  TransactionRecord,
  UsageEventRecord,
  quoteLandedMinor,
  spendingContributionMinor,
} from './LedgerModels';
import { ExactMath, formatMoney } from './MoneyCore';

export type InsightType =
  | 'CATEGORY_CONCENTRATION'
  | 'MERCHANT_CONCENTRATION'
  | 'SPENDING_TREND'
  | 'BUDGET_PACE'
  | 'LARGE_EXPENSE'
  | 'POSSIBLE_DUPLICATE'
  | 'POSSIBLE_SUBSCRIPTION'
  | 'LOW_USAGE_ASSET'
  | 'PRICE_TARGET_REACHED';

export interface HarmonyAssetMetrics {
  assetId: string;
  name: string;
  categoryLabel: string;
  ownedDays: number;
  usageCount: number;
  totalCostMinor: number;
  residualMinor: number;
  netCostMinor: number;
  netDailyCostMinor: number;
  costPerUseMinor: number;
  quoteSourceLabel: string;
  saleTargetReached: boolean;
}

export interface HarmonyCategoryBreakdownItem {
  categoryId: string;
  label: string;
  netSpendMinor: number;
  sharePercent: number;
  shareBasisPoints: number;
  transactionCount: number;
}

export interface HarmonySubscriptionItem {
  merchantName: string;
  cadenceLabel: '每周' | '每月' | '每季' | '每年';
  typicalAmountMinor: number;
  monthlyEquivalentMinor: number;
  annualEquivalentMinor: number;
  paymentCount: number;
  nextExpectedOn: string;
}

export interface HarmonyMonthlyPoint {
  monthKey: string;
  label: string;
  spendMinor: number;
  incomeMinor: number;
}

export interface HarmonyInsightItem {
  deduplicationKey: string;
  type: InsightType;
  title: string;
  summary: string;
  evidenceText: string;
  actionLabel: string;
  impactMinor: number;
  confidencePercent: number;
  rankScore: number;
}

export interface HarmonyAnalyticsSummary {
  anchorMonthKey: string;
  isHistoricalAnchor: boolean;
  periodSpendMinor: number;
  periodIncomeMinor: number;
  periodBalanceMinor: number;
  dailyAverageMinor: number;
  savingsRatePercent: number | null;
  categoryBreakdown: HarmonyCategoryBreakdownItem[];
  sixMonthTrend: HarmonyMonthlyPoint[];
  topMerchants: { merchantName: string; netSpendMinor: number; count: number }[];
  subscriptions: HarmonySubscriptionItem[];
  assetMetrics: HarmonyAssetMetrics[];
  insights: HarmonyInsightItem[];
  observedDays: number;
  firstAnalysisEligible: boolean;
}

export class HarmonyInsightsEngine {
  static analyze(snapshot: LedgerSnapshot, asOfIso: string): HarmonyAnalyticsSummary {
    const cnyTx = snapshot.transactions.filter(
      (tx: TransactionRecord): boolean => tx.deletedAtEpochMillis === null && tx.amount.currency === 'CNY'
    );
    const calendarMonthKey = asOfIso.substring(0, 7);
    let hasCalendarMonth = false;
    let earliestDate: string | null = null;
    let latestDate: string | null = null;
    for (let i = 0; i < cnyTx.length; i++) {
      const d = cnyTx[i].bookedOn;
      if (d.startsWith(calendarMonthKey)) {
        hasCalendarMonth = true;
      }
      if (earliestDate === null || d < earliestDate) {
        earliestDate = d;
      }
      if (latestDate === null || d > latestDate) {
        latestDate = d;
      }
    }
    const anchorMonthKey = hasCalendarMonth || latestDate === null ? calendarMonthKey : latestDate.substring(0, 7);
    const isHistoricalAnchor = anchorMonthKey !== calendarMonthKey;
    const prevMonthKey = HarmonyInsightsEngine.shiftMonthKey(anchorMonthKey, -1);

    let observedDays = 0;
    if (earliestDate !== null) {
      observedDays = Math.max(
        1,
        Math.floor((Date.parse(`${asOfIso}T00:00:00Z`) - Date.parse(`${earliestDate}T00:00:00Z`)) / 86400000) + 1
      );
    }

    const periodTx = cnyTx.filter((tx: TransactionRecord): boolean => tx.bookedOn.startsWith(anchorMonthKey));
    const prevTx = cnyTx.filter((tx: TransactionRecord): boolean => tx.bookedOn.startsWith(prevMonthKey));
    const totals = HarmonyInsightsEngine.sumFlows(periodTx);
    const prevTotals = HarmonyInsightsEngine.sumFlows(prevTx);

    const dayDivisor = isHistoricalAnchor ? HarmonyInsightsEngine.maxDayInTransactions(periodTx) : Math.max(1, Number(asOfIso.substring(8, 10)));
    const dailyAverageMinor = ExactMath.multiplyDivideRounded(totals.spend, 1, dayDivisor, 'HALF_AWAY_FROM_ZERO');
    const savingsRatePercent = totals.income > 0
      ? ExactMath.multiplyDivideRounded(ExactMath.subtract(totals.income, totals.spend), 100, totals.income, 'HALF_AWAY_FROM_ZERO')
      : null;

    const categoryBreakdown = HarmonyInsightsEngine.computeCategoryBreakdown(periodTx);
    const sixMonthTrend: HarmonyMonthlyPoint[] = [];
    for (let offset = -5; offset <= 0; offset++) {
      const mKey = HarmonyInsightsEngine.shiftMonthKey(anchorMonthKey, offset);
      const mRows = cnyTx.filter((tx: TransactionRecord): boolean => tx.bookedOn.startsWith(mKey));
      const mFlow = HarmonyInsightsEngine.sumFlows(mRows);
      sixMonthTrend.push({
        monthKey: mKey,
        label: `${Number(mKey.substring(5, 7))}月`,
        spendMinor: mFlow.spend,
        incomeMinor: mFlow.income,
      });
    }

    const topMerchants = HarmonyInsightsEngine.computeTopMerchants(periodTx);
    const subscriptions = HarmonyInsightsEngine.detectSubscriptions(cnyTx);
    const assetMetrics = HarmonyInsightsEngine.computeAssetMetrics(
      snapshot.assets,
      snapshot.maintenanceCosts,
      snapshot.usageEvents,
      snapshot.marketQuotes,
      asOfIso
    );

    const insights: HarmonyInsightItem[] = [];
    const activeCats = categoryBreakdown.filter((c: HarmonyCategoryBreakdownItem): boolean => c.netSpendMinor > 0);
    const catThresholdBp = activeCats.length >= 5 ? 2600 : 3500;
    for (let i = 0; i < activeCats.length; i++) {
      const cat = activeCats[i];
      if (cat.shareBasisPoints >= catThresholdBp) {
        insights.push({
          deduplicationKey: `category:${cat.categoryId}:concentration`,
          type: 'CATEGORY_CONCENTRATION',
          title: `${cat.label}支出占比较高`,
          summary: `${cat.label}占当期净支出的 ${cat.sharePercent}%，建议先复核其中可调减项目。`,
          evidenceText: `品类占比 ${cat.sharePercent}% · 净支出 ${formatMoney(cat.netSpendMinor)}`,
          actionLabel: `查看${cat.label}账单`,
          impactMinor: ExactMath.multiplyDivideRounded(cat.netSpendMinor, 1000, 10000, 'HALF_AWAY_FROM_ZERO'),
          confidencePercent: 95,
          rankScore: cat.shareBasisPoints,
        });
      }
    }

    if (prevTotals.spend > 0 && totals.spend > prevTotals.spend) {
      const changeBp = ExactMath.multiplyDivideRounded(totals.spend - prevTotals.spend, 10000, prevTotals.spend, 'HALF_AWAY_FROM_ZERO');
      if (changeBp >= 2000) {
        insights.push({
          deduplicationKey: 'spending:trend-increase',
          type: 'SPENDING_TREND',
          title: '当期净支出较上月上涨',
          summary: '已扣减关联退款后，本期总花销仍明显高于上一账单月。',
          evidenceText: `较上期 +${Math.round(changeBp / 100)}% · 增量 ${formatMoney(totals.spend - prevTotals.spend)}`,
          actionLabel: '对比月度趋势',
          impactMinor: totals.spend - prevTotals.spend,
          confidencePercent: 95,
          rankScore: changeBp,
        });
      }
    }

    if (topMerchants.length > 0 && totals.spend > 0) {
      const topM = topMerchants[0];
      const mShareBp = ExactMath.multiplyDivideRounded(topM.netSpendMinor, 10000, totals.spend, 'HALF_AWAY_FROM_ZERO');
      if (mShareBp >= 3000 || (topM.count >= 8 && mShareBp >= 400)) {
        insights.push({
          deduplicationKey: `merchant:${topM.merchantName.toLowerCase()}:concentration`,
          type: 'MERCHANT_CONCENTRATION',
          title: `支出集中于 ${topM.merchantName}`,
          summary: `该商户当期发生 ${topM.count} 笔支出，占比 ${Math.round(mShareBp / 100)}%。`,
          evidenceText: `交易 ${topM.count} 笔 · 合计 ${formatMoney(topM.netSpendMinor)}`,
          actionLabel: '筛选该商户明细',
          impactMinor: ExactMath.multiplyDivideRounded(topM.netSpendMinor, 1000, 10000, 'HALF_AWAY_FROM_ZERO'),
          confidencePercent: mShareBp >= 3000 ? 90 : 85,
          rankScore: Math.max(mShareBp, topM.count * 350),
        });
      }
    }

    if (!isHistoricalAnchor && snapshot.insightPreferences.monthlyBudgetMinor !== null && snapshot.insightPreferences.monthlyBudgetMinor > 0) {
      const budget = snapshot.insightPreferences.monthlyBudgetMinor;
      const usedBp = ExactMath.multiplyDivideRounded(totals.spend, 10000, budget, 'HALF_AWAY_FROM_ZERO');
      if (usedBp >= 7500) {
        insights.push({
          deduplicationKey: 'budget:monthly:pace',
          type: 'BUDGET_PACE',
          title: totals.spend > budget ? '本月预算已超出' : '预算消耗偏快',
          summary: `本月预算 ${formatMoney(budget)}，目前已使用 ${Math.round(usedBp / 100)}%。`,
          evidenceText: `已用 ${formatMoney(totals.spend)} / ${formatMoney(budget)}`,
          actionLabel: '复核月预算',
          impactMinor: Math.max(0, totals.spend - budget),
          confidencePercent: 90,
          rankScore: usedBp,
        });
      }
    }

    for (let i = 0; i < subscriptions.length && i < 2; i++) {
      const sub = subscriptions[i];
      insights.push({
        deduplicationKey: `subscription:${sub.merchantName.toLowerCase()}:${sub.cadenceLabel}`,
        type: 'POSSIBLE_SUBSCRIPTION',
        title: `疑似${sub.cadenceLabel}固定扣款：${sub.merchantName}`,
        summary: `已识别 ${sub.paymentCount} 次接近金额扣款，折合每月约 ${formatMoney(sub.monthlyEquivalentMinor)}。`,
        evidenceText: `常见金额 ${formatMoney(sub.typicalAmountMinor)} · 预计下次 ${sub.nextExpectedOn}`,
        actionLabel: '核对是否为订阅',
        impactMinor: sub.monthlyEquivalentMinor,
        confidencePercent: 90,
        rankScore: 6800,
      });
    }

    for (let i = 0; i < assetMetrics.length; i++) {
      const asset = assetMetrics[i];
      if (asset.saleTargetReached) {
        insights.push({
          deduplicationKey: `asset:price-target:${asset.assetId}`,
          type: 'PRICE_TARGET_REACHED',
          title: `${asset.name} 已达到出售目标价`,
          summary: '可信的非示例二手参考估值中位数已达到你设置的心理出售价位。',
          evidenceText: `${asset.quoteSourceLabel} · 当前估值 ${formatMoney(asset.residualMinor)}`,
          actionLabel: '查看物品残值',
          impactMinor: asset.residualMinor,
          confidencePercent: 92,
          rankScore: 9800,
        });
      }
    }

    insights.sort((a: HarmonyInsightItem, b: HarmonyInsightItem): number => b.rankScore - a.rankScore);

    return {
      anchorMonthKey,
      isHistoricalAnchor,
      periodSpendMinor: totals.spend,
      periodIncomeMinor: totals.income,
      periodBalanceMinor: ExactMath.subtract(totals.income, totals.spend),
      dailyAverageMinor,
      savingsRatePercent,
      categoryBreakdown,
      sixMonthTrend,
      topMerchants: topMerchants.slice(0, 5),
      subscriptions,
      assetMetrics,
      insights: insights.slice(0, 5),
      observedDays,
      firstAnalysisEligible: observedDays >= 90,
    };
  }

  private static sumFlows(rows: TransactionRecord[]): { spend: number; income: number } {
    let spend = 0;
    let income = 0;
    for (let i = 0; i < rows.length; i++) {
      const tx = rows[i];
      if (tx.kind === 'INCOME') {
        income = ExactMath.add(income, tx.amount.minorUnits);
      } else {
        spend = ExactMath.add(spend, spendingContributionMinor(tx));
      }
    }
    return { spend: Math.max(0, spend), income };
  }

  private static computeCategoryBreakdown(rows: TransactionRecord[]): HarmonyCategoryBreakdownItem[] {
    const byCat = new Map<string, { spend: number; count: number }>();
    let totalSpend = 0;
    for (let i = 0; i < rows.length; i++) {
      const tx = rows[i];
      if (tx.kind === 'INCOME') {
        continue;
      }
      const delta = spendingContributionMinor(tx);
      const cur = byCat.get(tx.categoryId) ?? { spend: 0, count: 0 };
      cur.spend = ExactMath.add(cur.spend, delta);
      cur.count += 1;
      byCat.set(tx.categoryId, cur);
      totalSpend = ExactMath.add(totalSpend, delta);
    }
    const items: HarmonyCategoryBreakdownItem[] = [];
    const denominator = Math.max(1, totalSpend);
    byCat.forEach((val: { spend: number; count: number }, id: string): void => {
      if (val.spend > 0) {
        items.push({
          categoryId: id,
          label: HengjiCategories.labelForId(id),
          netSpendMinor: val.spend,
          sharePercent: ExactMath.multiplyDivideRounded(val.spend, 100, denominator, 'HALF_AWAY_FROM_ZERO'),
          shareBasisPoints: ExactMath.multiplyDivideRounded(val.spend, 10000, denominator, 'HALF_AWAY_FROM_ZERO'),
          transactionCount: val.count,
        });
      }
    });
    items.sort((a: HarmonyCategoryBreakdownItem, b: HarmonyCategoryBreakdownItem): number => b.netSpendMinor - a.netSpendMinor);
    return items;
  }

  private static computeTopMerchants(rows: TransactionRecord[]): { merchantName: string; netSpendMinor: number; count: number }[] {
    const map = new Map<string, { name: string; spend: number; count: number }>();
    for (let i = 0; i < rows.length; i++) {
      const tx = rows[i];
      if (tx.kind === 'INCOME' || tx.merchant === null) {
        continue;
      }
      const key = tx.merchant.normalizedName;
      const cur = map.get(key) ?? { name: tx.merchant.displayName, spend: 0, count: 0 };
      cur.spend = ExactMath.add(cur.spend, spendingContributionMinor(tx));
      cur.count += 1;
      map.set(key, cur);
    }
    const out: { merchantName: string; netSpendMinor: number; count: number }[] = [];
    map.forEach((entry: { name: string; spend: number; count: number }): void => {
      if (entry.spend > 0) {
        out.push({ merchantName: entry.name, netSpendMinor: entry.spend, count: entry.count });
      }
    });
    out.sort((a, b): number => b.netSpendMinor - a.netSpendMinor);
    return out;
  }

  private static detectSubscriptions(cnyTx: TransactionRecord[]): HarmonySubscriptionItem[] {
    const refundedOriginals = new Set<string>();
    const refundTotals = new Map<string, number>();
    for (let i = 0; i < cnyTx.length; i++) {
      const tx = cnyTx[i];
      if (tx.kind === 'REFUND' && tx.originalTransactionId !== null) {
        refundTotals.set(tx.originalTransactionId, (refundTotals.get(tx.originalTransactionId) ?? 0) + tx.amount.minorUnits);
      }
    }
    for (let i = 0; i < cnyTx.length; i++) {
      const tx = cnyTx[i];
      if (tx.kind === 'EXPENSE' && (refundTotals.get(tx.id) ?? 0) >= tx.amount.minorUnits) {
        refundedOriginals.add(tx.id);
      }
    }
    const byMerchant = new Map<string, TransactionRecord[]>();
    for (let i = 0; i < cnyTx.length; i++) {
      const tx = cnyTx[i];
      if (tx.kind === 'EXPENSE' && tx.merchant !== null && !refundedOriginals.has(tx.id)) {
        const list = byMerchant.get(tx.merchant.normalizedName) ?? [];
        list.push(tx);
        byMerchant.set(tx.merchant.normalizedName, list);
      }
    }
    const result: HarmonySubscriptionItem[] = [];
    byMerchant.forEach((rows: TransactionRecord[]): void => {
      if (rows.length < 3) {
        return;
      }
      rows.sort((a: TransactionRecord, b: TransactionRecord): number => a.bookedOn.localeCompare(b.bookedOn));
      const amounts = rows.map((r: TransactionRecord): number => r.amount.minorUnits).sort((a: number, b: number): number => a - b);
      const typical = amounts[Math.floor(amounts.length / 2)];
      if (typical <= 0) {
        return;
      }
      const stable = rows.filter(
        (r: TransactionRecord): boolean => Math.abs(r.amount.minorUnits - typical) * 10000 <= typical * 750
      );
      if (stable.length < 3) {
        return;
      }
      const intervals: number[] = [];
      for (let i = 1; i < stable.length; i++) {
        const days = Math.round(
          (Date.parse(`${stable[i].bookedOn}T00:00:00Z`) - Date.parse(`${stable[i - 1].bookedOn}T00:00:00Z`)) / 86400000
        );
        if (days > 0) {
          intervals.push(days);
        }
      }
      if (intervals.length < 2) {
        return;
      }
      const sortedIntervals = intervals.slice().sort((a: number, b: number): number => a - b);
      const medianDays = sortedIntervals[Math.floor(sortedIntervals.length / 2)];
      let cadenceLabel: '每周' | '每月' | '每季' | '每年' | null = null;
      let monthly = typical;
      let annual = typical;
      if (medianDays >= 5 && medianDays <= 9) {
        cadenceLabel = '每周';
        monthly = ExactMath.multiplyDivideRounded(typical, 52, 12);
        annual = ExactMath.multiply(typical, 52);
      } else if (medianDays >= 25 && medianDays <= 35) {
        cadenceLabel = '每月';
        monthly = typical;
        annual = ExactMath.multiply(typical, 12);
      } else if (medianDays >= 80 && medianDays <= 100) {
        cadenceLabel = '每季';
        monthly = ExactMath.multiplyDivideRounded(typical, 1, 3);
        annual = ExactMath.multiply(typical, 4);
      } else if (medianDays >= 350 && medianDays <= 380) {
        cadenceLabel = '每年';
        monthly = ExactMath.multiplyDivideRounded(typical, 1, 12);
        annual = typical;
      }
      if (cadenceLabel === null) {
        return;
      }
      const nextMs = Date.parse(`${stable[stable.length - 1].bookedOn}T00:00:00Z`) + medianDays * 86400000;
      const nd = new Date(nextMs);
      const nextExpectedOn = `${nd.getUTCFullYear().toString().padStart(4, '0')}-${(nd.getUTCMonth() + 1).toString().padStart(2, '0')}-${nd.getUTCDate().toString().padStart(2, '0')}`;
      result.push({
        merchantName: stable[0].merchant!.displayName,
        cadenceLabel,
        typicalAmountMinor: typical,
        monthlyEquivalentMinor: monthly,
        annualEquivalentMinor: annual,
        paymentCount: stable.length,
        nextExpectedOn,
      });
    });
    result.sort((a: HarmonySubscriptionItem, b: HarmonySubscriptionItem): number => b.monthlyEquivalentMinor - a.monthlyEquivalentMinor);
    return result;
  }

  private static computeAssetMetrics(
    assets: AssetRecord[],
    maintenanceCosts: MaintenanceCostRecord[],
    usageEvents: UsageEventRecord[],
    marketQuotes: MarketQuoteRecord[],
    asOfIso: string
  ): HarmonyAssetMetrics[] {
    const out: HarmonyAssetMetrics[] = [];
    for (let i = 0; i < assets.length; i++) {
      const asset = assets[i];
      const ownedDays = Math.max(
        1,
        Math.floor((Date.parse(`${asOfIso}T00:00:00Z`) - Date.parse(`${asset.purchasedOn}T00:00:00Z`)) / 86400000) + 1
      );
      let maintenanceTotal = 0;
      for (let m = 0; m < maintenanceCosts.length; m++) {
        if (maintenanceCosts[m].assetId === asset.id) {
          maintenanceTotal = ExactMath.add(maintenanceTotal, maintenanceCosts[m].amount.minorUnits);
        }
      }
      let usageCount = 0;
      for (let u = 0; u < usageEvents.length; u++) {
        if (usageEvents[u].assetId === asset.id) {
          usageCount += usageEvents[u].units;
        }
      }
      const totalCostMinor = ExactMath.add(asset.purchasePrice.minorUnits, maintenanceTotal);
      const assetQuotes = marketQuotes.filter((q: MarketQuoteRecord): boolean => q.assetId === asset.id && q.collectedOn <= asOfIso);
      const hasDemo = assetQuotes.some((q: MarketQuoteRecord): boolean => q.provenance === 'DEMO');
      const nonDemoQuotes = assetQuotes.filter((q: MarketQuoteRecord): boolean => q.provenance !== 'DEMO');
      const allSorted = assetQuotes.map(quoteLandedMinor).sort((a: number, b: number): number => a - b);
      const residualMinor = allSorted.length > 0
        ? allSorted[Math.floor(allSorted.length / 2)]
        : (asset.currentEstimatedValue !== null ? asset.currentEstimatedValue.minorUnits : 0);
      const nonDemoSorted = nonDemoQuotes.map(quoteLandedMinor).sort((a: number, b: number): number => a - b);
      const actionableMedian = nonDemoSorted.length > 0 ? nonDemoSorted[Math.floor(nonDemoSorted.length / 2)] : null;
      const saleTargetReached =
        asset.saleTargetPrice !== null &&
        actionableMedian !== null &&
        actionableMedian >= asset.saleTargetPrice.minorUnits;
      const netCostMinor = Math.max(0, ExactMath.subtract(totalCostMinor, residualMinor));
      const netDailyCostMinor = ExactMath.multiplyDivideRounded(netCostMinor, 1, ownedDays, 'HALF_AWAY_FROM_ZERO');
      const costPerUseMinor = usageCount > 0 ? ExactMath.multiplyDivideRounded(netCostMinor, 1, usageCount, 'HALF_AWAY_FROM_ZERO') : 0;

      let quoteSourceLabel = '手工估值 · 非实时';
      if (hasDemo && nonDemoQuotes.length > 0) {
        quoteSourceLabel = '混合来源 · 含示例/手工 · 非实时';
      } else if (hasDemo) {
        quoteSourceLabel = '示例行情 · 非实时';
      } else if (nonDemoQuotes.length > 0 && nonDemoQuotes.every((q: MarketQuoteRecord): boolean => q.isLive)) {
        quoteSourceLabel = '授权实时行情';
      }
      out.push({
        assetId: asset.id,
        name: asset.name,
        categoryLabel: HengjiCategories.labelForId(asset.categoryId),
        ownedDays,
        usageCount,
        totalCostMinor,
        residualMinor,
        netCostMinor,
        netDailyCostMinor,
        costPerUseMinor,
        quoteSourceLabel,
        saleTargetReached,
      });
    }
    return out;
  }

  private static shiftMonthKey(monthKey: string, delta: number): string {
    const year = Number(monthKey.substring(0, 4));
    const month = Number(monthKey.substring(5, 7)) - 1;
    const total = year * 12 + month + delta;
    const targetYear = Math.floor(total / 12);
    const targetMonth = ((total % 12) + 12) % 12 + 1;
    return `${targetYear.toString().padStart(4, '0')}-${targetMonth.toString().padStart(2, '0')}`;
  }

  private static maxDayInTransactions(rows: TransactionRecord[]): number {
    let maxDay = 1;
    for (let i = 0; i < rows.length; i++) {
      const day = Number(rows[i].bookedOn.substring(8, 10));
      if (day > maxDay) {
        maxDay = day;
      }
    }
    return maxDay;
  }
}
