import { common } from '@kit.AbilityKit';
import { display, promptAction, window } from '@kit.ArkUI';
import {
  AssetRecord,
  HarmonyLedgerCsvExporter,
  HarmonyLedgerJsonCodec,
  HengjiCategories,
  LedgerSnapshot,
  TransactionKind,
  TransactionRecord,
  createDemoSnapshot,
  createEmptySnapshot,
  createMerchant,
  spendingContributionMinor,
} from '../core/LedgerModels';
import {
  HarmonyTransactionImporter,
  ImportDocumentSummary,
  ImportFieldMapping,
  ImportPreview,
  LocalCategorySuggester,
  QuickEntryTextParser,
} from '../core/HarmonyBillImporter';
import { HarmonyAnalyticsSummary, HarmonyInsightsEngine } from '../core/HarmonyInsightsEngine';
import { ExactMath, MinorUnitsParser, formatMoney, sanitizeMoneyInput } from '../core/MoneyCore';
import { HarmonyDocumentBridge } from '../storage/HarmonyDocumentBridge';
import { HuksProtectedLedgerStore } from '../storage/HuksProtectedLedgerStore';
import {
  DEEP_FOREST_DARK,
  HengjiPalette,
  WARM_PAPER_LIGHT,
  categoryAccentColorHm,
  resolvePalette,
} from '../theme/HengjiHarmonyTheme';
import {
  HarmonyWindowMetrics,
  classifyHarmonyShell,
  measureHarmonyWindowMetrics,
} from '../ui/HarmonyFoldAndWindowPosture';

type TabIndex = 0 | 1 | 2 | 3 | 4;

class TransactionLazyDataSource implements IDataSource {
  private items: TransactionRecord[] = [];
  private listeners: DataChangeListener[] = [];

  setItems(next: TransactionRecord[]): void {
    this.items = next;
    for (let i = 0; i < this.listeners.length; i++) {
      this.listeners[i].onDataReloaded();
    }
  }

  totalCount(): number {
    return this.items.length;
  }

  getData(index: number): TransactionRecord {
    return this.items[index];
  }

  registerDataChangeListener(listener: DataChangeListener): void {
    if (this.listeners.indexOf(listener) < 0) {
      this.listeners.push(listener);
    }
  }

  unregisterDataChangeListener(listener: DataChangeListener): void {
    const idx = this.listeners.indexOf(listener);
    if (idx >= 0) {
      this.listeners.splice(idx, 1);
    }
  }
}

function todayIsoDate(): string {
  const now = new Date();
  const y = now.getFullYear().toString().padStart(4, '0');
  const m = (now.getMonth() + 1).toString().padStart(2, '0');
  const d = now.getDate().toString().padStart(2, '0');
  return `${y}-${m}-${d}`;
}

@Entry
@Component
struct Index {
  @StorageLink('hengjiSystemDark') systemDark: boolean = false;
  @StorageLink('hengjiReduceMotion') reduceMotionOverride: boolean = false;
  @StorageLink('hengjiWindowResizeNonce') @Watch('onWindowSizeChanged') resizeNonce: number = 0;
  @StorageLink('hengjiQuickEntrySeq') @Watch('onQuickEntryRequested') quickEntrySeq: number = 0;
  @StorageLink('hengjiSharedImportSeq') @Watch('onSharedImportRequested') sharedImportSeq: number = 0;

  @State appearanceMode: 'SYSTEM' | 'LIGHT' | 'DARK' = 'SYSTEM';
  @State activeTab: TabIndex = 0;
  @State snapshot: LedgerSnapshot = createEmptySnapshot();
  @State analytics: HarmonyAnalyticsSummary = HarmonyInsightsEngine.analyze(createEmptySnapshot(), todayIsoDate());
  @State storageLoading: boolean = true;
  @State storageError: string | null = null;
  @State windowMetrics: HarmonyWindowMetrics = classifyHarmonyShell(400, 860, 32, 24, null, 0);

  // Ledger screen filters
  @State searchQuery: string = '';
  @State categoryFilter: string = '全部';
  @State sortByAmount: boolean = false;
  private ledgerDataSource: TransactionLazyDataSource = new TransactionLazyDataSource();

  // Quick Entry / Refund dialogs
  @State showEntrySheet: boolean = false;
  @State quickPhrase: string = '';
  @State entryMerchant: string = '';
  @State entryAmountText: string = '';
  @State entryCategoryLabel: string = '餐饮';
  @State entryKind: TransactionKind = 'EXPENSE';
  @State entryDate: string = todayIsoDate();
  @State entryNote: string = '';
  @State refundTarget: TransactionRecord | null = null;
  @State refundAmountText: string = '';

  // Budget & Asset dialogs
  @State showBudgetDialog: boolean = false;
  @State budgetInputText: string = '';
  @State showAddAssetDialog: boolean = false;
  @State newAssetName: string = '';
  @State newAssetPriceText: string = '';

  // Import wizard modal state
  @State showImportModal: boolean = false;
  @State importStep: number = 0; // 0=Source, 1=Mapping, 2=Preview, 3=Done
  @State importSummary: ImportDocumentSummary | null = null;
  @State importRows: Record<string, string>[] = [];
  @State importMapping: ImportFieldMapping | null = null;
  @State importPreview: ImportPreview | null = null;
  @State importResultMessage: string = '';

  // Privacy & Destructive confirmation dialogs
  @State showPrivacyDialog: boolean = false;
  @State showClearConfirmDialog: boolean = false;

  private store: HuksProtectedLedgerStore | null = null;
  private donutSettings: RenderingContextSettings = new RenderingContextSettings(true);
  private donutCanvas: CanvasRenderingContext2D = new CanvasRenderingContext2D(this.donutSettings);

  private palette(): HengjiPalette {
    return resolvePalette(this.appearanceMode, this.systemDark);
  }

  aboutToAppear(): void {
    const context = getContext(this) as common.UIAbilityContext;
    this.store = new HuksProtectedLedgerStore(context);
    window.getLastWindow(context).then((win) => {
      this.windowMetrics = measureHarmonyWindowMetrics(win);
    }).catch(() => {});
    try {
      display.on('foldStatusChange', () => {
        this.onWindowSizeChanged();
      });
    } catch {
      // Non-foldable hardware does not require fold callbacks
    }
    this.openProtectedLedger();
  }

  onWindowSizeChanged(): void {
    const context = getContext(this) as common.UIAbilityContext;
    window.getLastWindow(context).then((win) => {
      this.windowMetrics = measureHarmonyWindowMetrics(win);
    }).catch(() => {});
  }

  onQuickEntryRequested(): void {
    const sharedText = AppStorage.get<string>('hengjiSharedText');
    if (sharedText !== undefined && sharedText.trim().length > 0) {
      const parsed = QuickEntryTextParser.parse(sharedText, todayIsoDate());
      this.quickPhrase = sharedText;
      this.entryMerchant = parsed.merchant;
      this.entryAmountText = parsed.amountMinor !== null ? (parsed.amountMinor / 100).toFixed(2) : '';
      this.entryCategoryLabel = parsed.categoryLabel;
      this.entryKind = parsed.kind;
      this.entryDate = parsed.bookedOn;
      AppStorage.setOrCreate('hengjiSharedText', '');
    }
    this.showEntrySheet = true;
  }

  onSharedImportRequested(): void {
    const raw = AppStorage.get<string>('hengjiSharedImportContent');
    const name = AppStorage.get<string>('hengjiSharedImportName') ?? '系统分享账单.csv';
    if (raw !== undefined && raw.trim().length > 0) {
      AppStorage.setOrCreate('hengjiSharedImportContent', '');
      this.beginCsvImport(raw, name, false);
    }
  }

  private async openProtectedLedger(): Promise<void> {
    if (this.store === null) {
      return;
    }
    this.storageLoading = true;
    this.storageError = null;
    try {
      const loaded = await this.store.openOrCreate();
      this.applySnapshot(loaded);
    } catch {
      this.storageError = 'HUKS 硬件密钥或 AES-GCM 密文校验失败；恒迹未创建明文替代账本，原有数据保持不变。';
    } finally {
      this.storageLoading = false;
    }
  }

  private applySnapshot(next: LedgerSnapshot): void {
    this.snapshot = next;
    this.analytics = HarmonyInsightsEngine.analyze(next, todayIsoDate());
    this.refreshFilteredLedger();
  }

  private refreshFilteredLedger(): void {
    const q = this.searchQuery.trim().toLowerCase();
    const active = this.snapshot.transactions.filter((tx: TransactionRecord): boolean => {
      if (tx.deletedAtEpochMillis !== null) {
        return false;
      }
      const catLabel = HengjiCategories.labelForId(tx.categoryId);
      if (this.categoryFilter !== '全部' && catLabel !== this.categoryFilter) {
        return false;
      }
      if (q.length > 0) {
        const merchantMatch = tx.merchant !== null && tx.merchant.normalizedName.includes(q);
        const noteMatch = tx.note !== null && tx.note.toLowerCase().includes(q);
        const catMatch = catLabel.toLowerCase().includes(q);
        if (!merchantMatch && !noteMatch && !catMatch) {
          return false;
        }
      }
      return true;
    });
    if (this.sortByAmount) {
      active.sort((a: TransactionRecord, b: TransactionRecord): number => b.amount.minorUnits - a.amount.minorUnits);
    } else {
      active.sort((a: TransactionRecord, b: TransactionRecord): number => b.bookedOn.localeCompare(a.bookedOn));
    }
    this.ledgerDataSource.setItems(active);
  }

  private async persistMutation(next: LedgerSnapshot, toastMessage?: string): Promise<void> {
    if (this.store === null) {
      return;
    }
    try {
      await this.store.saveSnapshot(next);
      this.applySnapshot(next);
      if (toastMessage !== undefined) {
        promptAction.showToast({ message: toastMessage });
      }
    } catch {
      promptAction.showToast({ message: '本机加密写入未完成，原账本保持不变。' });
    }
  }

  private beginCsvImport(content: string, displayName: string, isSandbox: boolean): void {
    try {
      const inspected = HarmonyTransactionImporter.inspectCsv(content, displayName, isSandbox);
      this.importSummary = inspected.summary;
      this.importRows = inspected.rows;
      this.importMapping = HarmonyTransactionImporter.suggestMapping(inspected.summary.fields);
      this.importStep = 1;
      this.showImportModal = true;
    } catch {
      promptAction.showToast({ message: '文件格式不受支持或超过安全大小限制' });
    }
  }

  private runPreview(): void {
    if (this.importMapping === null) {
      return;
    }
    const existing = new Set<string>();
    for (let i = 0; i < this.snapshot.transactions.length; i++) {
      const fp = this.snapshot.transactions[i].importFingerprint;
      if (fp !== null) {
        existing.add(fp);
      }
    }
    const sourceId = this.importSummary !== null && this.importSummary.isSandbox ? 'sandbox-csv' : 'harmony-file-csv';
    this.importPreview = HarmonyTransactionImporter.previewRows(this.importRows, this.importMapping, sourceId, existing);
    this.importStep = 2;
  }

  private async commitImport(): Promise<void> {
    if (this.importPreview === null) {
      return;
    }
    const accepted = new Set<string>();
    for (let i = 0; i < this.importPreview.candidates.length; i++) {
      const c = this.importPreview.candidates[i];
      if (c.status === 'READY' && c.transaction !== null) {
        accepted.add(c.transaction.fingerprint);
      }
    }
    if (accepted.size === 0) {
      promptAction.showToast({ message: '没有新增可导入记录' });
      return;
    }
    const res = HarmonyTransactionImporter.commitPreviewToSnapshot(
      this.snapshot,
      this.importPreview,
      accepted,
      Date.now(),
      `hm:${this.importSummary !== null ? this.importSummary.displayName : 'import'}`
    );
    await this.persistMutation(res.nextSnapshot, `已加密导入 ${res.insertedCount} 笔`);
    this.importResultMessage = `已原子写入 ${res.insertedCount} 笔（批次 ${res.batchId}），随时可在设置整批撤销。`;
    this.importStep = 3;
  }

  build() {
    Column() {
      if (this.storageLoading) {
        this.LoadingView()
      } else if (this.storageError !== null) {
        this.StorageErrorView()
      } else {
        this.MainAdaptiveShell()
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor(this.palette().canvas)
    .padding({ top: this.windowMetrics.topAvoidVp, bottom: this.windowMetrics.bottomAvoidVp })
  }

  @Builder
  LoadingView() {
    Column({ space: 12 }) {
      LoadingProgress().width(36).height(36).color(this.palette().jade)
      Text('正在通过 HUKS 解密本机账本…').fontSize(15).fontColor(this.palette().textSecondary)
    }
    .width('100%')
    .height('100%')
    .justifyContent(FlexAlign.Center)
  }

  @Builder
  StorageErrorView() {
    Column({ space: 14 }) {
      Text('无法安全打开本机账本').fontSize(20).fontWeight(FontWeight.Bold).fontColor(this.palette().expenseInk)
      Text(this.storageError ?? '').fontSize(14).fontColor(this.palette().textSecondary).textAlign(TextAlign.Center)
      Button('重试解密').backgroundColor(this.palette().jade).onClick(() => {
        this.openProtectedLedger();
      })
    }
    .width('100%')
    .height('100%')
    .padding(24)
    .justifyContent(FlexAlign.Center)
  }

  @Builder
  MainAdaptiveShell() {
    Stack({ alignContent: Alignment.BottomEnd }) {
      if (this.windowMetrics.shellClass === 'DUAL_FOLD_HINGE') {
        Row() {
          Column() {
            this.NavigationRail(false)
          }
          .width(this.windowMetrics.hingeLeftVp)
          .height('100%')

          Blank().width(this.windowMetrics.hingeRightVp - this.windowMetrics.hingeLeftVp)

          Column() {
            this.ActiveScreenBody()
          }
          .layoutWeight(1)
          .height('100%')
        }
        .width('100%')
        .height('100%')
      } else if (
        this.windowMetrics.shellClass === 'EXPANDED_MULTI_COLUMN' ||
        this.windowMetrics.shellClass === 'COMPACT_LANDSCAPE'
      ) {
        Row() {
          this.NavigationRail(this.windowMetrics.shellClass === 'COMPACT_LANDSCAPE')
          Column() {
            this.ActiveScreenBody()
          }
          .layoutWeight(1)
          .height('100%')
        }
        .width('100%')
        .height('100%')
      } else {
        Column() {
          Column() {
            this.ActiveScreenBody()
          }
          .layoutWeight(1)
          .width('100%')

          this.CompactBottomDock(this.windowMetrics.shellClass === 'SQUARE_COVER')
        }
        .width('100%')
        .height('100%')
      }

      if (
        this.windowMetrics.shellClass === 'COMPACT_PHONE' ||
        this.windowMetrics.shellClass === 'SQUARE_COVER'
      ) {
        Button('+ 记一笔')
          .height(this.windowMetrics.shellClass === 'SQUARE_COVER' ? 38 : 44)
          .borderRadius(20)
          .backgroundColor(this.palette().jade)
          .fontColor('#FFFFFF')
          .fontSize(this.windowMetrics.shellClass === 'SQUARE_COVER' ? 12 : 14)
          .margin({ right: 16, bottom: this.windowMetrics.shellClass === 'SQUARE_COVER' ? 62 : 82 })
          .onClick(() => {
            this.showEntrySheet = true;
          })
      }

      if (this.showEntrySheet) {
        this.QuickEntryOverlay()
      }
      if (this.refundTarget !== null) {
        this.LinkedRefundOverlay()
      }
      if (this.showBudgetDialog) {
        this.BudgetOverlay()
      }
      if (this.showAddAssetDialog) {
        this.AddAssetOverlay()
      }
      if (this.showImportModal) {
        this.ImportWizardOverlay()
      }
      if (this.showPrivacyDialog) {
        this.PrivacyNoticeOverlay()
      }
      if (this.showClearConfirmDialog) {
        this.ClearDataConfirmOverlay()
      }
    }
    .width('100%')
    .height('100%')
  }

  @Builder
  NavigationRail(compactHeight: boolean) {
    Column({ space: compactHeight ? 8 : 12 }) {
      Row({ space: 10 }) {
        Image($r('app.media.app_icon'))
          .width(compactHeight ? 24 : 30)
          .height(compactHeight ? 24 : 30)
          .borderRadius(8)
        Text('恒迹')
          .fontSize(compactHeight ? 17 : 20)
          .fontWeight(FontWeight.Bold)
          .fontColor(this.palette().textPrimary)
      }.width('100%')

      Button('+ 记一笔')
        .width('100%')
        .height(compactHeight ? 36 : 42)
        .borderRadius(14)
        .backgroundColor(this.palette().jade)
        .fontColor('#FFFFFF')
        .fontWeight(FontWeight.SemiBold)
        .onClick(() => {
          this.showEntrySheet = true;
        })
      this.NavButton(0, '首页')
      this.NavButton(1, '账单')
      this.NavButton(2, '我的物品')
      this.NavButton(3, '智能分析')
      this.NavButton(4, '设置')
      Blank()
      Text('零账户 · HUKS 加密')
        .fontSize(11)
        .fontColor(this.palette().incomeInk)
    }
    .width(compactHeight ? 132 : 196)
    .height('100%')
    .padding(compactHeight ? 10 : 16)
    .backgroundColor(this.palette().sidebarSurface)
    .border({ width: { right: 0.75 }, color: this.palette().hairline })
  }

  @Builder
  NavButton(index: TabIndex, label: string) {
    Button(label)
      .width('100%')
      .height(40)
      .borderRadius(12)
      .backgroundColor(this.activeTab === index ? this.palette().jadeTint : Color.Transparent)
      .fontColor(this.activeTab === index ? this.palette().onJadeTint : this.palette().textSecondary)
      .fontWeight(this.activeTab === index ? FontWeight.Bold : FontWeight.Medium)
      .onClick(() => {
        this.activeTab = index;
      })
  }

  @Builder
  CompactBottomDock(squareCover: boolean) {
    Row() {
      this.DockTab(0, '首页', squareCover)
      this.DockTab(1, '账单', squareCover)
      this.DockTab(2, '物品', squareCover)
      this.DockTab(3, '分析', squareCover)
      this.DockTab(4, '设置', squareCover)
    }
    .width('100%')
    .height(squareCover ? 50 : 64)
    .padding({ left: 8, right: 8, top: 6, bottom: 6 })
    .backgroundColor(this.palette().cardSurface)
    .border({ width: { top: 0.75 }, color: this.palette().hairline })
  }

  @Builder
  DockTab(index: TabIndex, label: string, compact: boolean) {
    Column({ space: 2 }) {
      Text(label)
        .fontSize(compact ? 11 : 13)
        .fontWeight(this.activeTab === index ? FontWeight.Bold : FontWeight.Medium)
        .fontColor(this.activeTab === index ? this.palette().jade : this.palette().textSecondary)
    }
    .layoutWeight(1)
    .height('100%')
    .justifyContent(FlexAlign.Center)
    .backgroundColor(this.activeTab === index ? this.palette().jadeTint : Color.Transparent)
    .borderRadius(16)
    .onClick(() => {
      this.activeTab = index;
    })
  }

  @Builder
  ActiveScreenBody() {
    if (this.activeTab === 0) {
      this.OverviewTab()
    } else if (this.activeTab === 1) {
      this.LedgerTab()
    } else if (this.activeTab === 2) {
      this.AssetsTab()
    } else if (this.activeTab === 3) {
      this.InsightsTab()
    } else {
      this.SettingsTab()
    }
  }

  @Builder
  OverviewTab() {
    Scroll() {
      Column({ space: 14 }) {
        Row() {
          Column({ space: 4 }) {
            Text('零账户 · 零云端上传')
              .fontSize(12)
              .fontWeight(FontWeight.SemiBold)
              .fontColor(this.palette().jade)
            Text('这个月过得怎么样')
              .fontSize(25)
              .fontWeight(FontWeight.Bold)
              .fontColor(this.palette().textPrimary)
          }.layoutWeight(1).alignItems(HorizontalAlign.Start)

          Text('仅保存在本机')
            .fontSize(11)
            .fontWeight(FontWeight.SemiBold)
            .fontColor(this.palette().incomeInk)
            .backgroundColor(this.palette().incomeTint)
            .padding({ left: 11, right: 11, top: 5, bottom: 5 })
            .borderRadius(16)
        }.width('100%')

        if (this.snapshot.transactions.length === 0 && this.snapshot.assets.length === 0) {
          Column({ space: 10 }) {
            Text('先记第一笔，就能开始').fontSize(18).fontWeight(FontWeight.SemiBold).fontColor(this.palette().textPrimary)
            Text('不用注册，也不用上传。手动记一笔，或直接导入支付宝、微信及银行账单 CSV。')
              .fontSize(13)
              .fontColor(this.palette().textSecondary)
            Row({ space: 10 }) {
              Button('记第一笔').backgroundColor(this.palette().jade).onClick(() => {
                this.showEntrySheet = true;
              })
              Button('导入旧账单').backgroundColor(this.palette().elevatedSurface).fontColor(this.palette().textPrimary).onClick(() => {
                this.importStep = 0;
                this.showImportModal = true;
              })
              Button('加载演示账本').backgroundColor(Color.Transparent).fontColor(this.palette().jade).onClick(() => {
                this.persistMutation(createDemoSnapshot(todayIsoDate()), '已载入演示账本');
              })
            }
          }
          .width('100%')
          .padding(18)
          .backgroundColor(this.palette().cardSurface)
          .border({ width: 0.75, color: this.palette().hairline })
          .borderRadius(22)
        } else {
          Column({ space: 14 }) {
            Row() {
              Text(this.analytics.isHistoricalAnchor ? `最近账单月（${this.analytics.anchorMonthKey}）` : '本月概览')
                .fontSize(18)
                .fontWeight(FontWeight.SemiBold)
                .fontColor(this.palette().textPrimary)
                .layoutWeight(1)
              Button(this.snapshot.insightPreferences.monthlyBudgetMinor === null ? '设置预算' : '修改预算')
                .height(30)
                .fontSize(12)
                .borderRadius(15)
                .backgroundColor(this.palette().jadeTint)
                .fontColor(this.palette().onJadeTint)
                .onClick(() => {
                  this.showBudgetDialog = true;
                })
            }.width('100%')

            Column({ space: 2 }) {
              Text('当期支出')
                .fontSize(12)
                .fontWeight(FontWeight.SemiBold)
                .fontColor(this.palette().textSecondary)
              Text(formatMoney(this.analytics.periodSpendMinor))
                .fontSize(30)
                .fontWeight(FontWeight.Bold)
                .fontColor(this.palette().expenseInk)
              Text('退款已从支出中扣除')
                .fontSize(11)
                .fontColor(this.palette().textSecondary)
            }.width('100%').alignItems(HorizontalAlign.Start)

            Row({ space: 10 }) {
              this.MetricWell('当期收入', formatMoney(this.analytics.periodIncomeMinor), this.palette().incomeInk)
              this.MetricWell(
                '净结余',
                formatMoney(this.analytics.periodBalanceMinor, 'CNY', true),
                this.analytics.periodBalanceMinor >= 0 ? this.palette().jade : this.palette().expenseInk
              )
            }.width('100%')

            if (this.analytics.categoryBreakdown.length > 0) {
              Row({ space: 16 }) {
                Canvas(this.donutCanvas)
                  .width(124)
                  .height(124)
                  .onReady(() => {
                    this.drawDonutChart();
                  })
                Column({ space: 8 }) {
                  ForEach(this.analytics.categoryBreakdown.slice(0, 5), (item) => {
                    Row({ space: 6 }) {
                      Row()
                        .width(8)
                        .height(8)
                        .borderRadius(4)
                        .backgroundColor(categoryAccentColorHm(item.label, this.palette().isDark))
                      Text(`${item.label} ${item.sharePercent}%`)
                        .fontSize(12)
                        .fontWeight(FontWeight.Medium)
                        .fontColor(this.palette().textPrimary)
                        .layoutWeight(1)
                      Text(formatMoney(item.netSpendMinor))
                        .fontSize(12)
                        .fontWeight(FontWeight.SemiBold)
                        .fontColor(this.palette().textSecondary)
                    }.width('100%')
                  })
                }.layoutWeight(1)
              }.width('100%')
            }
          }
          .width('100%')
          .padding(18)
          .backgroundColor(this.palette().cardSurface)
          .border({ width: 0.75, color: this.palette().hairline })
          .borderRadius(24)
        }
      }.padding(16)
    }.width('100%').height('100%')
  }

  private drawDonutChart(): void {
    const ctx = this.donutCanvas;
    ctx.clearRect(0, 0, 124, 124);
    const total = this.analytics.categoryBreakdown.reduce((acc, item) => acc + item.netSpendMinor, 0);
    if (total <= 0) {
      return;
    }
    ctx.beginPath();
    ctx.lineWidth = 18;
    ctx.strokeStyle = this.palette().insetWell;
    ctx.arc(62, 62, 46, 0, Math.PI * 2);
    ctx.stroke();

    let startAngle = -Math.PI / 2;
    const isDark = this.palette().isDark;
    const gap = this.analytics.categoryBreakdown.length > 1 ? 0.04 : 0;
    for (let i = 0; i < this.analytics.categoryBreakdown.length; i++) {
      const slice = this.analytics.categoryBreakdown[i];
      const sweep = Math.max(0.03, (slice.netSpendMinor / total) * (Math.PI * 2 - gap * this.analytics.categoryBreakdown.length));
      ctx.beginPath();
      ctx.lineWidth = 18;
      ctx.strokeStyle = categoryAccentColorHm(slice.label, isDark);
      ctx.arc(62, 62, 46, startAngle, startAngle + sweep);
      ctx.stroke();
      startAngle += sweep + gap;
    }
  }

  @Builder
  MetricWell(label: string, val: string, ink: string) {
    Column({ space: 4 }) {
      Text(label).fontSize(11).fontColor(this.palette().textSecondary)
      Text(val).fontSize(16).fontWeight(FontWeight.Bold).fontColor(ink)
    }
    .layoutWeight(1)
    .padding(12)
    .backgroundColor(this.palette().elevatedSurface)
    .borderRadius(14)
    .alignItems(HorizontalAlign.Start)
  }

  @Builder
  LedgerTab() {
    Column({ space: 10 }) {
      Row({ space: 8 }) {
        TextInput({ placeholder: '搜索商户、分类或备注', text: this.searchQuery })
          .layoutWeight(1)
          .onChange((val: string) => {
            this.searchQuery = val;
            this.refreshFilteredLedger();
          })
        Button(this.sortByAmount ? '按金额' : '按日期')
          .height(36)
          .backgroundColor(this.palette().elevatedSurface)
          .fontColor(this.palette().textPrimary)
          .onClick(() => {
            this.sortByAmount = !this.sortByAmount;
            this.refreshFilteredLedger();
          })
      }.width('100%')

      List({ space: 8 }) {
        LazyForEach(this.ledgerDataSource, (tx: TransactionRecord) => {
          ListItem() {
            Row({ space: 10 }) {
              Column({ space: 3 }) {
                Text(tx.merchant !== null ? tx.merchant.displayName : '未命名交易')
                  .fontSize(15)
                  .fontWeight(FontWeight.Medium)
                  .fontColor(this.palette().textPrimary)
                Text(`${HengjiCategories.labelForId(tx.categoryId)} · ${tx.bookedOn}`)
                  .fontSize(12)
                  .fontColor(this.palette().textSecondary)
              }.layoutWeight(1).alignItems(HorizontalAlign.Start)

              Text(formatMoney(tx.kind === 'REFUND' ? -tx.amount.minorUnits : tx.amount.minorUnits, tx.amount.currency, tx.kind === 'INCOME'))
                .fontSize(15)
                .fontWeight(FontWeight.Bold)
                .fontColor(tx.kind === 'INCOME' ? this.palette().incomeInk : (tx.kind === 'REFUND' ? this.palette().jade : this.palette().expenseInk))

              if (tx.kind === 'EXPENSE') {
                Button('退款')
                  .height(26)
                  .fontSize(11)
                  .backgroundColor(this.palette().jadeTint)
                  .fontColor(this.palette().jade)
                  .onClick(() => {
                    this.refundTarget = tx;
                    this.refundAmountText = (tx.amount.minorUnits / 100).toFixed(2);
                  })
              }
            }
            .width('100%')
            .padding(12)
            .backgroundColor(this.palette().cardSurface)
            .borderRadius(14)
          }
        }, (tx: TransactionRecord) => tx.id)
      }
      .layoutWeight(1)
      .width('100%')
    }
    .padding(16)
    .width('100%')
    .height('100%')
  }

  @Builder
  AssetsTab() {
    Scroll() {
      Column({ space: 12 }) {
        Row() {
          Text(`我的物品 (${this.analytics.assetMetrics.length})`).fontSize(20).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary).layoutWeight(1)
          Button('新增物品').backgroundColor(this.palette().jade).onClick(() => {
            this.showAddAssetDialog = true;
          })
        }.width('100%')

        ForEach(this.analytics.assetMetrics, (asset) => {
          Column({ space: 6 }) {
            Row() {
              Text(asset.name).fontSize(16).fontWeight(FontWeight.SemiBold).fontColor(this.palette().textPrimary).layoutWeight(1)
              Text(asset.quoteSourceLabel).fontSize(11).fontColor(this.palette().assetInk)
            }.width('100%')
            Text(`持有 ${asset.ownedDays} 天 · 净日均 ${formatMoney(asset.netDailyCostMinor)} · 残值 ${formatMoney(asset.residualMinor)}`)
              .fontSize(13)
              .fontColor(this.palette().textSecondary)
          }
          .width('100%')
          .padding(14)
          .backgroundColor(this.palette().cardSurface)
          .borderRadius(14)
        })
      }.padding(16)
    }.width('100%').height('100%')
  }

  @Builder
  InsightsTab() {
    Scroll() {
      Column({ space: 12 }) {
        Text('确定性财务洞察（仅在设备本地计算）').fontSize(18).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
        Text(
          this.analytics.firstAnalysisEligible
            ? `已累积 ${this.analytics.observedDays} 天记录，以下结论基于 ${this.analytics.anchorMonthKey} 真实流水计算。`
            : `已累积 ${this.analytics.observedDays} 天；满 90 天消费记录后将解锁完整趋势结论。`
        )
          .fontSize(13)
          .fontColor(this.palette().textSecondary)

        ForEach(this.analytics.insights, (item) => {
          Column({ space: 6 }) {
            Text(item.title).fontSize(16).fontWeight(FontWeight.SemiBold).fontColor(this.palette().textPrimary)
            Text(item.summary).fontSize(13).fontColor(this.palette().textSecondary)
            Text(item.evidenceText).fontSize(12).fontColor(this.palette().jade)
          }
          .width('100%')
          .padding(14)
          .backgroundColor(this.palette().cardSurface)
          .borderRadius(14)
        })
      }.padding(16)
    }.width('100%').height('100%')
  }

  @Builder
  SettingsTab() {
    Scroll() {
      Column({ space: 12 }) {
        Text('设置与本机隐私控制').fontSize(20).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
        Column({ space: 8 }) {
          Text('外观模式（默认跟随鸿蒙系统）').fontSize(15).fontWeight(FontWeight.Medium).fontColor(this.palette().textPrimary)
          Row({ space: 8 }) {
            Button('跟随系统').backgroundColor(this.appearanceMode === 'SYSTEM' ? this.palette().jade : this.palette().elevatedSurface)
              .fontColor(this.appearanceMode === 'SYSTEM' ? '#FFFFFF' : this.palette().textPrimary)
              .onClick(() => { this.appearanceMode = 'SYSTEM'; })
            Button('浅色').backgroundColor(this.appearanceMode === 'LIGHT' ? this.palette().jade : this.palette().elevatedSurface)
              .fontColor(this.appearanceMode === 'LIGHT' ? '#FFFFFF' : this.palette().textPrimary)
              .onClick(() => { this.appearanceMode = 'LIGHT'; })
            Button('深色').backgroundColor(this.appearanceMode === 'DARK' ? this.palette().jade : this.palette().elevatedSurface)
              .fontColor(this.appearanceMode === 'DARK' ? '#FFFFFF' : this.palette().textPrimary)
              .onClick(() => { this.appearanceMode = 'DARK'; })
          }
          Row() {
            Text('进一步减少动态效果').fontSize(14).fontColor(this.palette().textPrimary).layoutWeight(1)
            Toggle({ type: ToggleType.Switch, isOn: this.reduceMotionOverride }).onChange((val: boolean) => {
              this.reduceMotionOverride = val;
            })
          }.width('100%')
        }.width('100%').padding(14).backgroundColor(this.palette().cardSurface).borderRadius(14)

        Column({ space: 8 }) {
          Button('导入本机 CSV / 支付宝 / 微信账单').width('100%').backgroundColor(this.palette().jade).onClick(async () => {
            const context = getContext(this) as common.UIAbilityContext;
            const picked = await HarmonyDocumentBridge.pickTransactionCsvOrJson(context, 'IMPORT');
            if (picked !== null) {
              this.beginCsvImport(picked.content, picked.displayName, false);
            }
          })
          Button('导出完整 JSON 备份').width('100%').backgroundColor(this.palette().elevatedSurface).fontColor(this.palette().textPrimary).onClick(async () => {
            const context = getContext(this) as common.UIAbilityContext;
            const content = HarmonyLedgerJsonCodec.exportJson(this.snapshot);
            await HarmonyDocumentBridge.saveExportDocument(context, `hengji-backup-${todayIsoDate()}.json`, content);
          })
          Button('导出账单 CSV').width('100%').backgroundColor(this.palette().elevatedSurface).fontColor(this.palette().textPrimary).onClick(async () => {
            const context = getContext(this) as common.UIAbilityContext;
            const content = HarmonyLedgerCsvExporter.exportCsv(this.snapshot.transactions);
            await HarmonyDocumentBridge.saveExportDocument(context, `hengji-ledger-${todayIsoDate()}.csv`, content);
          })
          Button('查看隐私说明').width('100%').backgroundColor(Color.Transparent).fontColor(this.palette().jade).onClick(() => {
            this.showPrivacyDialog = true;
          })
          Button('清除所有本机数据').width('100%').backgroundColor(this.palette().expenseTint).fontColor(this.palette().expenseInk).onClick(() => {
            this.showClearConfirmDialog = true;
          })
        }.width('100%').padding(14).backgroundColor(this.palette().cardSurface).borderRadius(14)
      }.padding(16)
    }.width('100%').height('100%')
  }

  @Builder
  QuickEntryOverlay() {
    Column({ space: 10 }) {
      Text('记一笔').fontSize(18).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
      TextInput({ placeholder: '一句话快记（如：昨天 瑞幸 19.9）', text: this.quickPhrase })
        .onChange((val: string) => {
          this.quickPhrase = val;
          const parsed = QuickEntryTextParser.parse(val, todayIsoDate());
          this.entryMerchant = parsed.merchant;
          if (parsed.amountMinor !== null) {
            this.entryAmountText = (parsed.amountMinor / 100).toFixed(2);
          }
          this.entryCategoryLabel = parsed.categoryLabel;
          this.entryKind = parsed.kind;
          this.entryDate = parsed.bookedOn;
        })
      TextInput({ placeholder: '商户或用途（必填）', text: this.entryMerchant })
        .onChange((val: string) => {
          this.entryMerchant = val;
          const suggested = LocalCategorySuggester.suggest(val, this.snapshot.transactions);
          if (suggested !== '其他') {
            this.entryCategoryLabel = suggested;
          }
        })
      TextInput({ placeholder: '金额（如：28.50）', text: this.entryAmountText })
        .onChange((val: string) => {
          this.entryAmountText = sanitizeMoneyInput(val);
        })
      Row({ space: 10 }) {
        Button('取消').layoutWeight(1).backgroundColor(this.palette().elevatedSurface).fontColor(this.palette().textPrimary).onClick(() => {
          this.showEntrySheet = false;
        })
        Button('保存').layoutWeight(1).backgroundColor(this.palette().jade).onClick(() => {
          const minor = MinorUnitsParser.parse(this.entryAmountText, 'CNY', 'MAJOR_DECIMAL');
          if (minor === null || minor <= 0 || this.entryMerchant.trim().length === 0) {
            promptAction.showToast({ message: '请填写有效商户和正数金额' });
            return;
          }
          const newTx: TransactionRecord = {
            id: `hm-tx-${Date.now()}`,
            kind: this.entryKind,
            amount: { minorUnits: minor, currency: 'CNY' },
            bookedOn: this.entryDate,
            categoryId: HengjiCategories.idForLabel(this.entryCategoryLabel),
            merchant: createMerchant(this.entryMerchant),
            source: 'MANUAL',
            note: this.entryNote.trim().length > 0 ? this.entryNote.trim() : null,
            originalTransactionId: null,
            importFingerprint: null,
            deletedAtEpochMillis: null,
          };
          const next: LedgerSnapshot = {
            schemaVersion: this.snapshot.schemaVersion,
            revision: this.snapshot.revision + 1,
            transactions: this.snapshot.transactions.concat([newTx]),
            assets: this.snapshot.assets,
            maintenanceCosts: this.snapshot.maintenanceCosts,
            usageEvents: this.snapshot.usageEvents,
            marketQuotes: this.snapshot.marketQuotes,
            importBatches: this.snapshot.importBatches,
            insightPreferences: this.snapshot.insightPreferences,
          };
          this.showEntrySheet = false;
          this.persistMutation(next, '已加密保存到本机');
        })
      }
    }
    .width('90%')
    .padding(18)
    .backgroundColor(this.palette().cardSurface)
    .borderRadius(18)
    .margin({ bottom: 40, right: '5%' })
  }

  @Builder
  LinkedRefundOverlay() {
    Column({ space: 10 }) {
      Text('记录关联退款').fontSize(17).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
      TextInput({ placeholder: '退款金额', text: this.refundAmountText }).onChange((val: string) => {
        this.refundAmountText = sanitizeMoneyInput(val);
      })
      Row({ space: 10 }) {
        Button('取消').layoutWeight(1).onClick(() => { this.refundTarget = null; })
        Button('保存退款').layoutWeight(1).backgroundColor(this.palette().jade).onClick(() => {
          const target = this.refundTarget;
          const minor = MinorUnitsParser.parse(this.refundAmountText, 'CNY', 'MAJOR_DECIMAL');
          if (target === null || minor === null || minor <= 0 || minor > target.amount.minorUnits) {
            promptAction.showToast({ message: '退款金额不能大于原消费金额' });
            return;
          }
          const refundTx: TransactionRecord = {
            id: `hm-refund-${Date.now()}`,
            kind: 'REFUND',
            amount: { minorUnits: minor, currency: target.amount.currency },
            bookedOn: todayIsoDate(),
            categoryId: target.categoryId,
            merchant: target.merchant,
            source: 'MANUAL',
            note: '关联退款',
            originalTransactionId: target.id,
            importFingerprint: null,
            deletedAtEpochMillis: null,
          };
          const next: LedgerSnapshot = {
            schemaVersion: this.snapshot.schemaVersion,
            revision: this.snapshot.revision + 1,
            transactions: this.snapshot.transactions.concat([refundTx]),
            assets: this.snapshot.assets,
            maintenanceCosts: this.snapshot.maintenanceCosts,
            usageEvents: this.snapshot.usageEvents,
            marketQuotes: this.snapshot.marketQuotes,
            importBatches: this.snapshot.importBatches,
            insightPreferences: this.snapshot.insightPreferences,
          };
          this.refundTarget = null;
          this.persistMutation(next, '已记录关联退款');
        })
      }
    }.width('90%').padding(18).backgroundColor(this.palette().cardSurface).borderRadius(18)
  }

  @Builder
  BudgetOverlay() {
    Column({ space: 10 }) {
      Text('设置本月预算').fontSize(17).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
      TextInput({ placeholder: '例如：5000', text: this.budgetInputText }).onChange((val: string) => {
        this.budgetInputText = sanitizeMoneyInput(val);
      })
      Row({ space: 10 }) {
        Button('取消').layoutWeight(1).onClick(() => { this.showBudgetDialog = false; })
        Button('保存').layoutWeight(1).backgroundColor(this.palette().jade).onClick(() => {
          const minor = MinorUnitsParser.parse(this.budgetInputText, 'CNY', 'MAJOR_DECIMAL');
          if (minor === null || minor <= 0) {
            return;
          }
          const nextPrefs = {
            mutedTypes: this.snapshot.insightPreferences.mutedTypes,
            ignoredDeduplicationKeys: this.snapshot.insightPreferences.ignoredDeduplicationKeys,
            adoptedDeduplicationKeys: this.snapshot.insightPreferences.adoptedDeduplicationKeys,
            snoozedUntilEpochMillisByKey: this.snapshot.insightPreferences.snoozedUntilEpochMillisByKey,
            feedbackTypeByKey: this.snapshot.insightPreferences.feedbackTypeByKey,
            personalAiEnabled: this.snapshot.insightPreferences.personalAiEnabled,
            onboardingCompletedAtEpochMillis: this.snapshot.insightPreferences.onboardingCompletedAtEpochMillis,
            monthlyBudgetMinor: minor,
            personalAnalysisHistory: this.snapshot.insightPreferences.personalAnalysisHistory,
            updatedAtEpochMillis: Date.now(),
          };
          const next: LedgerSnapshot = {
            schemaVersion: this.snapshot.schemaVersion,
            revision: this.snapshot.revision + 1,
            transactions: this.snapshot.transactions,
            assets: this.snapshot.assets,
            maintenanceCosts: this.snapshot.maintenanceCosts,
            usageEvents: this.snapshot.usageEvents,
            marketQuotes: this.snapshot.marketQuotes,
            importBatches: this.snapshot.importBatches,
            insightPreferences: nextPrefs,
          };
          this.showBudgetDialog = false;
          this.persistMutation(next, '月预算已更新');
        })
      }
    }.width('90%').padding(18).backgroundColor(this.palette().cardSurface).borderRadius(18)
  }

  @Builder
  AddAssetOverlay() {
    Column({ space: 10 }) {
      Text('添加物品').fontSize(17).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
      TextInput({ placeholder: '物品名称', text: this.newAssetName }).onChange((val: string) => { this.newAssetName = val; })
      TextInput({ placeholder: '购买价格', text: this.newAssetPriceText }).onChange((val: string) => { this.newAssetPriceText = sanitizeMoneyInput(val); })
      Row({ space: 10 }) {
        Button('取消').layoutWeight(1).onClick(() => { this.showAddAssetDialog = false; })
        Button('保存').layoutWeight(1).backgroundColor(this.palette().jade).onClick(() => {
          const minor = MinorUnitsParser.parse(this.newAssetPriceText, 'CNY', 'MAJOR_DECIMAL');
          if (minor === null || minor <= 0 || this.newAssetName.trim().length === 0) {
            return;
          }
          const asset: AssetRecord = {
            id: `hm-asset-${Date.now()}`,
            name: this.newAssetName.trim(),
            categoryId: 'digital',
            purchasePrice: { minorUnits: minor, currency: 'CNY' },
            purchasedOn: todayIsoDate(),
            status: 'ACTIVE',
            warrantyEndsOn: null,
            currentEstimatedValue: { minorUnits: minor, currency: 'CNY' },
            saleTargetPrice: null,
          };
          const next: LedgerSnapshot = {
            schemaVersion: this.snapshot.schemaVersion,
            revision: this.snapshot.revision + 1,
            transactions: this.snapshot.transactions,
            assets: this.snapshot.assets.concat([asset]),
            maintenanceCosts: this.snapshot.maintenanceCosts,
            usageEvents: this.snapshot.usageEvents,
            marketQuotes: this.snapshot.marketQuotes,
            importBatches: this.snapshot.importBatches,
            insightPreferences: this.snapshot.insightPreferences,
          };
          this.showAddAssetDialog = false;
          this.persistMutation(next, '物品已保存');
        })
      }
    }.width('90%').padding(18).backgroundColor(this.palette().cardSurface).borderRadius(18)
  }

  @Builder
  ImportWizardOverlay() {
    Column({ space: 10 }) {
      Text('导入账单（先预览再确认，可整批撤销）').fontSize(16).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
      if (this.importStep === 0) {
        Button('选择本机 CSV（自动兼容支付宝 GB18030 / 微信）').backgroundColor(this.palette().jade).onClick(async () => {
          const context = getContext(this) as common.UIAbilityContext;
          const picked = await HarmonyDocumentBridge.pickTransactionCsvOrJson(context, 'IMPORT');
          if (picked !== null) {
            this.beginCsvImport(picked.content, picked.displayName, false);
          }
        })
      } else if (this.importStep === 1 && this.importMapping !== null) {
        Text(`已自动匹配：日期=${this.importMapping.occurredAt} · 金额=${this.importMapping.amount}`)
          .fontSize(13)
          .fontColor(this.palette().textSecondary)
        Button('生成去重预览').backgroundColor(this.palette().jade).onClick(() => {
          this.runPreview();
        })
      } else if (this.importStep === 2 && this.importPreview !== null) {
        Text(`可导入 ${this.importPreview.readyCount} 笔 · 重复跳过 ${this.importPreview.duplicateCount} 笔 · 已拦截 ${this.importPreview.invalidCount} 笔`)
          .fontSize(13)
          .fontColor(this.palette().textPrimary)
        Button(`确认原子导入 ${this.importPreview.readyCount} 笔`).backgroundColor(this.palette().jade).onClick(() => {
          this.commitImport();
        })
      } else {
        Text(this.importResultMessage).fontSize(13).fontColor(this.palette().jade)
      }
      Button('关闭').backgroundColor(this.palette().elevatedSurface).fontColor(this.palette().textPrimary).onClick(() => {
        this.showImportModal = false;
      })
    }.width('92%').padding(18).backgroundColor(this.palette().cardSurface).borderRadius(18)
  }

  @Builder
  PrivacyNoticeOverlay() {
    Column({ space: 10 }) {
      Text('隐私与安全边界说明').fontSize(18).fontWeight(FontWeight.Bold).fontColor(this.palette().textPrimary)
      Text('• 不要求账户、不联网、不申请网络权限，绝不上传账单原件或个人信息。\n• 账本经鸿蒙 HUKS 硬件根密钥 + AES-256-GCM 加密，仅存储于锁屏后可访问的 EL2 安全区。\n• 你可随时导出完整 JSON/CSV 备份，也可随时彻底清除全部本机数据。')
        .fontSize(13)
        .fontColor(this.palette().textSecondary)
      Button('完成').backgroundColor(this.palette().jade).onClick(() => {
        this.showPrivacyDialog = false;
      })
    }.width('90%').padding(18).backgroundColor(this.palette().cardSurface).borderRadius(18)
  }

  @Builder
  ClearDataConfirmOverlay() {
    Column({ space: 12 }) {
      Text('清除所有本机数据？').fontSize(18).fontWeight(FontWeight.Bold).fontColor(this.palette().expenseInk)
      Text('这会永久清空本机已记录的全部流水、物品、报价与偏好设置，且无法恢复。建议先导出 JSON 备份。')
        .fontSize(13)
        .fontColor(this.palette().textSecondary)
      Row({ space: 10 }) {
        Button('取消').layoutWeight(1).backgroundColor(this.palette().elevatedSurface).fontColor(this.palette().textPrimary).onClick(() => {
          this.showClearConfirmDialog = false;
        })
        Button('确认清除').layoutWeight(1).backgroundColor(this.palette().expenseInk).fontColor('#FFFFFF').onClick(() => {
          const cleared: LedgerSnapshot = {
            schemaVersion: this.snapshot.schemaVersion,
            revision: this.snapshot.revision + 1,
            transactions: [],
            assets: [],
            maintenanceCosts: [],
            usageEvents: [],
            marketQuotes: [],
            importBatches: [],
            insightPreferences: createEmptySnapshot().insightPreferences,
          };
          this.showClearConfirmDialog = false;
          this.persistMutation(cleared, '本机账本已清除');
        })
      }
    }.width('90%').padding(18).backgroundColor(this.palette().cardSurface).borderRadius(18)
  }
}
