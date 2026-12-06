import {
  HengjiCategories,
  ImportBatchItemRecord,
  ImportBatchRecord,
  LedgerSnapshot,
  TransactionKind,
  TransactionRecord,
  createMerchant,
} from './LedgerModels';
import { MinorUnitsParser } from './MoneyCore';

export type ImportDirection = 'EXPENSE' | 'INCOME' | 'REFUND';

export interface ImportLimits {
  maxBytes: number;
  maxRows: number;
  maxColumns: number;
  maxCellCharacters: number;
}

export const DEFAULT_IMPORT_LIMITS: ImportLimits = {
  maxBytes: 5 * 1024 * 1024,
  maxRows: 10000,
  maxColumns: 64,
  maxCellCharacters: 4096,
};

export interface ImportFieldMapping {
  occurredAt: string;
  amount: string;
  amountEncoding?: 'MAJOR_DECIMAL' | 'MINOR_UNITS';
  currency: string | null;
  direction: string | null;
  merchant: string | null;
  category: string | null;
  note: string | null;
  externalId: string | null;
  defaultCurrency?: string;
  defaultDirection?: ImportDirection;
}

export interface ImportIssue {
  code: string;
  message: string;
  rowNumber: number | null;
  field: string | null;
}

export interface ExternalTransaction {
  occurredAt: string;
  amountMinor: number;
  currency: string;
  direction: ImportDirection;
  merchant: string | null;
  category: string | null;
  note: string | null;
  externalId: string | null;
  sourceConnectorId: string;
  fingerprint: string;
}

export interface ImportCandidate {
  sourceRowNumber: number;
  transaction: ExternalTransaction | null;
  status: 'READY' | 'DUPLICATE' | 'INVALID';
  issues: ImportIssue[];
}

export interface ImportPreview {
  sourceConnectorId: string;
  candidates: ImportCandidate[];
  readyCount: number;
  duplicateCount: number;
  invalidCount: number;
}

export interface ImportDocumentSummary {
  displayName: string;
  format: 'CSV' | 'JSON';
  byteCount: number;
  fields: string[];
  sampleRows: Record<string, string>[];
  isSandbox: boolean;
}

export class StableTransactionFingerprint {
  private static readonly FNV_OFFSET_1 = BigInt('0xcbf29ce484222325');
  private static readonly FNV_OFFSET_2 = BigInt('0x84222325cbf29ce4');
  private static readonly FNV_PRIME = BigInt('0x100000001b3');
  private static readonly MASK_64 = BigInt('0xffffffffffffffff');

  static create(
    occurredAt: string,
    amountMinor: number,
    currency: string,
    direction: ImportDirection,
    merchant: string | null,
    externalId: string | null,
    sourceConnectorId: string
  ): string {
    const canonical = [
      sourceConnectorId.trim().toLowerCase(),
      occurredAt.trim(),
      String(amountMinor),
      currency.trim().toUpperCase(),
      direction,
      StableTransactionFingerprint.normalizeText(merchant),
      StableTransactionFingerprint.normalizeText(externalId),
    ].join('\u001f');
    const bytes = StableTransactionFingerprint.utf8Bytes(canonical);
    const first = StableTransactionFingerprint.fnv1a64(bytes, StableTransactionFingerprint.FNV_OFFSET_1);
    const second = StableTransactionFingerprint.fnv1a64(bytes, StableTransactionFingerprint.FNV_OFFSET_2);
    return `hj1_${first.toString(16).padStart(16, '0')}${second.toString(16).padStart(16, '0')}`;
  }

  private static normalizeText(value: string | null): string {
    if (value === null) {
      return '';
    }
    return value.trim().toLowerCase().replace(/\s+/g, ' ');
  }

  private static fnv1a64(bytes: number[], seed: bigint): bigint {
    let hash = seed;
    for (let i = 0; i < bytes.length; i++) {
      hash = (hash ^ BigInt(bytes[i])) & StableTransactionFingerprint.MASK_64;
      hash = (hash * StableTransactionFingerprint.FNV_PRIME) & StableTransactionFingerprint.MASK_64;
    }
    return hash;
  }

  private static utf8Bytes(value: string): number[] {
    const out: number[] = [];
    for (let i = 0; i < value.length; i++) {
      let code = value.charCodeAt(i);
      if (code < 0x80) {
        out.push(code);
      } else if (code < 0x800) {
        out.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
      } else if (code >= 0xd800 && code <= 0xdbff && i + 1 < value.length) {
        const low = value.charCodeAt(i + 1);
        if (low >= 0xdc00 && low <= 0xdfff) {
          code = 0x10000 + ((code - 0xd800) << 10) + (low - 0xdc00);
          i += 1;
          out.push(
            0xf0 | (code >> 18),
            0x80 | ((code >> 12) & 0x3f),
            0x80 | ((code >> 6) & 0x3f),
            0x80 | (code & 0x3f)
          );
          continue;
        }
        out.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
      } else {
        out.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
      }
    }
    return out;
  }
}

export class ChineseBillCsvNormalizer {
  private static readonly PREAMBLE_MARKERS = ['微信支付', '支付宝', '交易明细', '起始时间', '导出信息', '------'];

  static normalize(content: string): string {
    const clean = content.startsWith('\uFEFF') ? content.substring(1) : content;
    const lines = clean.split(/\r\n|\n|\r/);
    const limit = Math.min(lines.length, 40);
    let headerIndex = -1;
    for (let i = 0; i < limit; i++) {
      const line = lines[i].trim();
      const hasTime = line.includes('交易时间') || line.includes('交易创建时间') || line.includes('记账日期');
      const hasAmt = line.includes('金额(元)') || line.includes('金额（元）') || line.includes('金额');
      if (hasTime && hasAmt) {
        headerIndex = i;
        break;
      }
    }
    if (headerIndex <= 0) {
      return clean;
    }
    const preamble = lines.slice(0, headerIndex).join('\n');
    let looksLikeChineseBill = false;
    for (let i = 0; i < ChineseBillCsvNormalizer.PREAMBLE_MARKERS.length; i++) {
      if (preamble.includes(ChineseBillCsvNormalizer.PREAMBLE_MARKERS[i])) {
        looksLikeChineseBill = true;
        break;
      }
    }
    if (!looksLikeChineseBill) {
      return clean;
    }
    const kept: string[] = [];
    for (let i = headerIndex; i < lines.length; i++) {
      const trimmed = lines[i].trim();
      if (!trimmed.startsWith('---') && !trimmed.startsWith('特别提示')) {
        kept.push(lines[i]);
      }
    }
    return kept.join('\n');
  }
}

export class LocalCategorySuggester {
  private static readonly RULES: [string, RegExp][] = [
    [
      '餐饮',
      /(?:餐饮|早餐|午餐|晚餐|夜宵|外卖|饭店|餐厅|米线|面馆|拉面|饺子|快餐|小吃|火锅|烧烤|咖啡|奶茶|面包|烘焙|美团|饿了么|瑞幸|星巴克|霸王茶姬|喜茶|蜜雪|麦当劳|肯德基|海底捞|盒马|叮咚|山姆|食堂|\b(?:coffee|cafe|restaurant|starbucks|costa|pret|deliveroo|foodpanda|just\s*eat|tesco|aldi|sainsburys?|whole\s*foods|mcdonalds?|kfc|biryani|chai)\b)/i,
    ],
    [
      '交通',
      /(?:交通|地铁|公交|一卡通|乘车|打车|加油|停车|滴滴|出行|高德|曹操|哈啰|青桔|12306|高铁|火车|动车|机票|航空|高速|过路费|充电桩|\b(?:metro|taxi|rail|train|bus|uber|careem|bykea|indrive|shell|petrol|fuel|easyjet|airline|emirates|tfl)\b)/i,
    ],
    [
      '医疗',
      /(?:医疗|医院|诊所|挂号|药店|药房|买药|体检|牙科|口腔|眼科|医保|\b(?:pharmacy|clinic|hospital|medical|doctor|panadol|boots)\b)/i,
    ],
    [
      '学习',
      /(?:学习|书店|图书|书籍|课程|网课|培训|考试|报名费|学费|文具|资料|\b(?:tuition|course|courses|textbook|bookstore|books?)\b)/i,
    ],
    [
      '服饰',
      /(?:服饰|衣服|服装|裤子|鞋子|球鞋|运动鞋|羽绒服|优衣库|帽子|包包|穿搭|\b(?:clothes|clothing|apparel|uniqlo|nike|adidas|zara)\b)/i,
    ],
    [
      '娱乐',
      /(?:娱乐|电影|影院|游戏|剧本杀|密室|演唱会|门票|旅游|酒店|景区|哔哩哔哩|腾讯视频|爱奇艺|优酷|网易云|QQ音乐|\b(?:movie|movies|game|games|cinema|concert|hotel|netflix|spotify|gym|puregym|steam|switch)\b)/i,
    ],
    [
      '数码',
      /(?:数码|手机|电脑|笔记本|平板|相机|镜头|键盘|鼠标|耳机|显示器|软件|会员|充值|云盘|苹果|华为|小米|\b(?:software|digital|adobe|openai|chatgpt|cursor|figma|icloud|app\s*store|cloud\s*storage)\b)/i,
    ],
    [
      '居家',
      /(?:居家|家居|日用|百货|超市|便利店|全家|罗森|宜家|水电|水费|电费|燃气|煤气|物业|房租|房东|房贷|宽带|话费|联通|移动|电信|顺丰|快递|菜鸟|亲属卡|亲情卡|\b(?:grocery|groceries|super\s*market|supermarket|home|ikea|amazon|amzn|target|walmart|bazaar|daraz|rent|leasing|hostel|water|electric|electricity|gas|internet|airbnb)\b)/i,
    ],
  ];

  static suggest(merchantInput: string, history: TransactionRecord[] = []): string {
    const normalized = merchantInput.trim().toLowerCase();
    if (normalized.length === 0) {
      return '其他';
    }
    const exactMatches: TransactionRecord[] = [];
    for (let i = 0; i < history.length; i++) {
      const tx = history[i];
      if (tx.deletedAtEpochMillis === null && tx.merchant !== null && tx.merchant.normalizedName === normalized) {
        exactMatches.push(tx);
      }
    }
    if (exactMatches.length > 0) {
      return LocalCategorySuggester.dominantLabel(exactMatches);
    }
    for (let i = 0; i < LocalCategorySuggester.RULES.length; i++) {
      const rule = LocalCategorySuggester.RULES[i];
      if (rule[1].test(merchantInput)) {
        return rule[0];
      }
    }
    return '其他';
  }

  private static dominantLabel(matches: TransactionRecord[]): string {
    const counts = new Map<string, number>();
    for (let i = 0; i < matches.length; i++) {
      const id = matches[i].categoryId;
      counts.set(id, (counts.get(id) ?? 0) + 1);
    }
    let bestId = 'other';
    let bestCount = -1;
    counts.forEach((count: number, id: string): void => {
      if (count > bestCount) {
        bestCount = count;
        bestId = id;
      }
    });
    return HengjiCategories.labelForId(bestId);
  }
}

export class QuickEntryTextParser {
  static parse(rawText: string, todayIso: string): {
    merchant: string;
    amountMinor: number | null;
    categoryLabel: string;
    kind: TransactionKind;
    bookedOn: string;
  } {
    let text = rawText.trim();
    let kind: TransactionKind = 'EXPENSE';
    if (text.includes('收入') || text.includes('工资') || text.includes('报销')) {
      kind = 'INCOME';
    } else if (text.includes('退款')) {
      kind = 'REFUND';
    }
    let bookedOn = todayIso;
    if (text.includes('前天')) {
      bookedOn = QuickEntryTextParser.shiftIso(todayIso, -2);
      text = text.replace(/前天/g, ' ');
    } else if (text.includes('昨天')) {
      bookedOn = QuickEntryTextParser.shiftIso(todayIso, -1);
      text = text.replace(/昨天/g, ' ');
    } else if (text.includes('今天')) {
      text = text.replace(/今天/g, ' ');
    }
    let categoryLabel = '其他';
    const hashMatch = /#([^\s#]+)/.exec(text);
    if (hashMatch !== null) {
      const matched = HengjiCategories.idForLabel(hashMatch[1]);
      if (matched !== 'other') {
        categoryLabel = HengjiCategories.labelForId(matched);
      }
      text = text.replace(hashMatch[0], ' ');
    }
    let amountMinor: number | null = null;
    const amtMatch = /(?:^|\s)[¥￥$€£]?(\d+(?:\.\d{1,2})?)(?:元|块)?(?:\s|$)/.exec(text);
    if (amtMatch !== null) {
      amountMinor = MinorUnitsParser.parse(amtMatch[1], 'CNY', 'MAJOR_DECIMAL');
      text = text.replace(amtMatch[0], ' ');
    }
    const merchant = text.replace(/\s+/g, ' ').trim();
    if (categoryLabel === '其他' && merchant.length > 0) {
      categoryLabel = LocalCategorySuggester.suggest(merchant);
    }
    return {
      merchant,
      amountMinor,
      categoryLabel,
      kind,
      bookedOn,
    };
  }

  private static shiftIso(todayIso: string, deltaDays: number): string {
    const ms = Date.parse(`${todayIso}T00:00:00Z`) + deltaDays * 86400000;
    const d = new Date(ms);
    return `${d.getUTCFullYear().toString().padStart(4, '0')}-${(d.getUTCMonth() + 1).toString().padStart(2, '0')}-${d.getUTCDate().toString().padStart(2, '0')}`;
  }
}

export class HarmonyTransactionImporter {
  private static readonly NEUTRAL_DIRECTION_LABELS = new Set(['不计收支', '中性交易', '/']);
  private static readonly CLOSED_TRADE_STATUSES = new Set(['交易关闭', '还款失败', '支付失败', '已关闭']);
  private static readonly REFUND_SUCCESS_STATUSES = new Set(['退款成功', '已全额退款']);
  private static readonly NEUTRAL_TRANSFER_CATEGORIES = new Set([
    'transfer',
    'transfers',
    'internal-transfer',
    '内部转账',
    '储蓄转存',
    '零钱通转入',
    '信用卡还款',
  ]);
  private static readonly REFUND_CATEGORIES = new Set(['refund', 'refunds', '退款', '退货']);
  private static readonly INCOME_CATEGORIES = new Set([
    'salary',
    'income',
    'freelance-income',
    'other-income',
    'payroll',
    'interest',
    'dividend',
    'bonus',
    '工资',
    '薪资',
    '收入',
    '奖金',
    '兼职',
    '利息',
    '报销',
  ]);

  static inspectCsv(
    content: string,
    displayName: string,
    isSandbox: boolean = false,
    limits: ImportLimits = DEFAULT_IMPORT_LIMITS
  ): {
    summary: ImportDocumentSummary;
    rows: Record<string, string>[];
  } {
    if (content.length > limits.maxBytes || HarmonyTransactionImporter.utf8ByteLength(content) > limits.maxBytes) {
      throw new Error('CSV 文件超出安全大小限制');
    }
    const normalized = ChineseBillCsvNormalizer.normalize(content);
    const records = HarmonyTransactionImporter.parseCsvRecords(normalized, limits);
    if (records.length === 0) {
      throw new Error('CSV 文件为空');
    }
    const headers = records[0].map((val: string, idx: number): string => {
      const cleaned = val.replace(/^\uFEFF/, '').trim();
      return cleaned.length > 0 ? cleaned : `column_${idx + 1}`;
    });
    if (new Set(headers).size !== headers.length) {
      throw new Error('CSV 表头存在重复名称');
    }
    const rows: Record<string, string>[] = [];
    for (let r = 1; r < records.length; r++) {
      const values = records[r];
      let allBlank = true;
      for (let c = 0; c < values.length; c++) {
        if (values[c].trim().length > 0) {
          allBlank = false;
          break;
        }
      }
      if (allBlank) {
        continue;
      }
      if (values.length !== headers.length) {
        throw new Error(`第 ${r + 1} 行列数与表头不一致`);
      }
      const rowObj: Record<string, string> = {};
      for (let c = 0; c < headers.length; c++) {
        rowObj[headers[c]] = values[c];
      }
      rows.push(rowObj);
    }
    return {
      summary: {
        displayName,
        format: 'CSV',
        byteCount: content.length,
        fields: headers,
        sampleRows: rows.slice(0, 5),
        isSandbox,
      },
      rows,
    };
  }

  static suggestMapping(fields: string[]): ImportFieldMapping {
    const match = (aliases: string[]): string | null => {
      for (let i = 0; i < fields.length; i++) {
        const lowerField = fields[i].toLowerCase();
        for (let j = 0; j < aliases.length; j++) {
          if (lowerField === aliases[j].toLowerCase()) {
            return fields[i];
          }
        }
      }
      return null;
    };
    const occurredAt = match([
      'occurredAt',
      'date',
      'transaction date',
      'time',
      'timestamp',
      '交易时间',
      '交易创建时间',
      '支付时间',
      '记账日期',
      '日期',
    ]);
    const amount = match(['amount', 'value', 'cost', '金额(元)', '金额（元）', '金额', '交易金额']);
    return {
      occurredAt: occurredAt !== null ? occurredAt : fields[0] ?? 'date',
      amount: amount !== null ? amount : fields[1] ?? 'amount',
      currency: match(['currency', '币种']),
      direction: match(['direction', 'type', 'transaction type', '收/支', '收支类型']),
      merchant: match([
        'merchant',
        'description',
        'payee',
        'vendor',
        'name',
        'counterparty',
        '商户',
        '交易对方',
        '商品',
        '收款方',
      ]),
      category: match(['category', 'type_category', '分类', '品类', '交易类型', '交易分类', '类型']),
      note: match(['note', 'notes', 'memo', 'comments', '备注', '商品说明']),
      externalId: match([
        'externalId',
        'orderId',
        'id',
        'transaction id',
        '订单号',
        '交易号',
        '交易单号',
        '交易订单号',
        '商家订单号',
      ]),
      defaultCurrency: 'CNY',
      defaultDirection: 'EXPENSE',
    };
  }

  static previewRows(
    rows: Record<string, string>[],
    mapping: ImportFieldMapping,
    sourceConnectorId: string,
    existingFingerprints: Set<string> = new Set<string>()
  ): ImportPreview {
    const seen = new Set<string>(existingFingerprints);
    let hasSignedNegativeAmounts = false;
    if (mapping.direction === null) {
      for (let i = 0; i < rows.length; i++) {
        const rawAmt = (rows[i][mapping.amount] ?? '').trim();
        if (rawAmt.startsWith('-') || (rawAmt.startsWith('(') && rawAmt.endsWith(')'))) {
          hasSignedNegativeAmounts = true;
          break;
        }
      }
    }
    const candidates: ImportCandidate[] = [];
    let readyCount = 0;
    let duplicateCount = 0;
    let invalidCount = 0;

    for (let i = 0; i < rows.length; i++) {
      const row = rows[i];
      const rowNumber = i + 2;
      const issues: ImportIssue[] = [];
      const getMapped = (col: string | null, required: boolean): string | null => {
        if (col === null) {
          return null;
        }
        const rawVal = row[col];
        const trimmed = rawVal !== undefined ? rawVal.trim() : '';
        if (required && trimmed.length === 0) {
          issues.push({
            code: 'MISSING_REQUIRED_FIELD',
            message: '必填值缺失',
            rowNumber,
            field: col,
          });
        }
        return trimmed.length > 0 ? trimmed : null;
      };

      const occurredAt = getMapped(mapping.occurredAt, true);
      if (occurredAt !== null && !HarmonyTransactionImporter.isSupportedDate(occurredAt)) {
        issues.push({
          code: 'INVALID_DATE',
          message: '日期需为 YYYY-MM-DD 或标准时间戳',
          rowNumber,
          field: mapping.occurredAt,
        });
      }
      const currency = (getMapped(mapping.currency, false) ?? mapping.defaultCurrency ?? 'CNY').toUpperCase();
      if (!/^[A-Z]{3}$/.test(currency)) {
        issues.push({
          code: 'INVALID_CURRENCY',
          message: '币种必须为三位大写字母代码',
          rowNumber,
          field: mapping.currency,
        });
      }
      const rawAmount = getMapped(mapping.amount, true);
      const amountMinor = rawAmount !== null
        ? MinorUnitsParser.parse(rawAmount, currency, mapping.amountEncoding ?? 'MAJOR_DECIMAL')
        : null;
      if (rawAmount !== null && amountMinor === null) {
        issues.push({
          code: 'INVALID_AMOUNT',
          message: '金额格式无效或超出范围',
          rowNumber,
          field: mapping.amount,
        });
      }
      const rawMerchant = getMapped(mapping.merchant, false);
      const rawCategory = getMapped(mapping.category, false);
      const rawNote = HarmonyTransactionImporter.nonSlash(getMapped(mapping.note, false));
      const productRaw = row['商品说明'] !== undefined ? row['商品说明'] : row['商品'];
      const productDesc = HarmonyTransactionImporter.nonSlash(productRaw !== undefined ? productRaw.trim() : null);
      const merchant = HarmonyTransactionImporter.nonSlash(rawMerchant)
        ?? productDesc
        ?? HarmonyTransactionImporter.nonSlash(rawCategory);
      let note: string | null = null;
      if (rawNote !== null && productDesc !== null && rawNote !== productDesc && productDesc !== merchant) {
        note = `${productDesc} · ${rawNote}`;
      } else if (rawNote !== null) {
        note = rawNote;
      } else if (productDesc !== null && productDesc !== merchant) {
        note = productDesc;
      }
      const category = HarmonyTransactionImporter.nonSlash(rawCategory);
      const externalId = HarmonyTransactionImporter.nonSlash(getMapped(mapping.externalId, false));

      const statusRaw = row['交易状态'] !== undefined ? row['交易状态'] : row['当前状态'];
      const tradeStatus = statusRaw !== undefined ? statusRaw.trim() : '';
      if (HarmonyTransactionImporter.CLOSED_TRADE_STATUSES.has(tradeStatus)) {
        issues.push({
          code: 'INVALID_DIRECTION',
          message: '未成交或已关闭记录已跳过',
          rowNumber,
          field: mapping.direction ?? '交易状态',
        });
      }

      const rawDirection = getMapped(mapping.direction, false);
      let direction: ImportDirection = mapping.defaultDirection ?? 'EXPENSE';
      if (rawDirection !== null) {
        const parsedDir = HarmonyTransactionImporter.parseDirection(rawDirection);
        if (parsedDir !== null) {
          direction = parsedDir;
        } else if (
          HarmonyTransactionImporter.NEUTRAL_DIRECTION_LABELS.has(rawDirection.trim()) &&
          (HarmonyTransactionImporter.REFUND_SUCCESS_STATUSES.has(tradeStatus) ||
            category === '退款' ||
            (note !== null && note.startsWith('退款')))
        ) {
          direction = 'REFUND';
        } else {
          issues.push({
            code: 'INVALID_DIRECTION',
            message: HarmonyTransactionImporter.NEUTRAL_DIRECTION_LABELS.has(rawDirection.trim())
              ? '中性或不计收支记录已跳过'
              : '收支方向不受支持',
            rowNumber,
            field: mapping.direction,
          });
        }
      } else if (HarmonyTransactionImporter.isNeutralTransferCategory(category)) {
        issues.push({
          code: 'INVALID_DIRECTION',
          message: '内部划转或储蓄转存记录已跳过',
          rowNumber,
          field: mapping.category,
        });
      } else if (HarmonyTransactionImporter.isRefundHint(category, merchant)) {
        direction = 'REFUND';
      } else if (HarmonyTransactionImporter.isIncomeCategory(category)) {
        direction = 'INCOME';
      } else if (hasSignedNegativeAmounts && rawAmount !== null) {
        const trimmedAmt = rawAmount.trim();
        direction = trimmedAmt.startsWith('-') || (trimmedAmt.startsWith('(') && trimmedAmt.endsWith(')'))
          ? 'EXPENSE'
          : 'INCOME';
      }

      const formulaChecks: [string | null, string | null][] = [
        [mapping.merchant, merchant],
        [mapping.category, category],
        [mapping.note, note],
      ];
      for (let f = 0; f < formulaChecks.length; f++) {
        const val = formulaChecks[f][1];
        if (val !== null && HarmonyTransactionImporter.isFormula(val)) {
          issues.push({
            code: 'DANGEROUS_FORMULA',
            message: '疑似表格公式注入，已拦截',
            rowNumber,
            field: formulaChecks[f][0],
          });
        }
      }

      if (issues.length > 0 || occurredAt === null || amountMinor === null) {
        invalidCount += 1;
        candidates.push({
          sourceRowNumber: rowNumber,
          transaction: null,
          status: 'INVALID',
          issues,
        });
        continue;
      }

      const fingerprint = StableTransactionFingerprint.create(
        occurredAt,
        amountMinor,
        currency,
        direction,
        merchant,
        externalId,
        sourceConnectorId
      );
      const isDuplicate = seen.has(fingerprint);
      seen.add(fingerprint);
      if (isDuplicate) {
        duplicateCount += 1;
      } else {
        readyCount += 1;
      }
      candidates.push({
        sourceRowNumber: rowNumber,
        transaction: {
          occurredAt,
          amountMinor,
          currency,
          direction,
          merchant,
          category,
          note,
          externalId,
          sourceConnectorId,
          fingerprint,
        },
        status: isDuplicate ? 'DUPLICATE' : 'READY',
        issues: [],
      });
    }

    return {
      sourceConnectorId,
      candidates,
      readyCount,
      duplicateCount,
      invalidCount,
    };
  }

  static normalizeCategoryId(
    rawCategory: string | null,
    merchant: string | null,
    note: string | null
  ): string {
    const normalizedRaw = rawCategory !== null ? rawCategory.trim().toLowerCase() : '';
    const specificMap: Record<string, string> = {
      餐饮: 'dining',
      餐饮美食: 'dining',
      food: 'dining',
      dining: 'dining',
      'eating-out': 'dining',
      groceries: 'dining',
      restaurant: 'dining',
      coffee: 'dining',
      交通: 'transport',
      交通出行: 'transport',
      transport: 'transport',
      transportation: 'transport',
      car: 'transport',
      travel: 'transport',
      transit: 'transport',
      commute: 'transport',
      fuel: 'transport',
      居家: 'home',
      家居: 'home',
      家居家装: 'home',
      日用百货: 'home',
      生活日用: 'home',
      充值缴费: 'home',
      住房物业: 'home',
      home: 'home',
      housing: 'home',
      rent: 'home',
      'mortgage & rent': 'home',
      utilities: 'home',
      数码: 'digital',
      数码电器: 'digital',
      digital: 'digital',
      electronics: 'digital',
      technology: 'digital',
      'technology/software': 'digital',
      software: 'digital',
      服饰: 'clothing',
      服饰装扮: 'clothing',
      穿戴: 'clothing',
      clothing: 'clothing',
      apparel: 'clothing',
      医疗: 'medical',
      医疗健康: 'medical',
      medical: 'medical',
      health: 'medical',
      'health-fitness': 'medical',
      healthcare: 'medical',
      pharmacy: 'medical',
      娱乐: 'entertainment',
      文化休闲: 'entertainment',
      运动户外: 'entertainment',
      休闲娱乐: 'entertainment',
      entertainment: 'entertainment',
      games: 'entertainment',
      学习: 'education',
      教育培训: 'education',
      读书学习: 'education',
      education: 'education',
      books: 'education',
      tuition: 'education',
    };
    const direct = specificMap[normalizedRaw];
    if (direct !== undefined) {
      return direct;
    }
    const hintParts: string[] = [];
    if (merchant !== null && merchant.trim().length > 0) {
      hintParts.push(merchant.trim());
    }
    if (note !== null && note.trim().length > 0) {
      hintParts.push(note.trim());
    }
    if (hintParts.length > 0) {
      const suggested = LocalCategorySuggester.suggest(hintParts.join(' '));
      if (suggested !== '其他') {
        return HengjiCategories.idForLabel(suggested);
      }
    }
    if (
      normalizedRaw === 'shopping' ||
      normalizedRaw === '购物' ||
      normalizedRaw === '网购' ||
      normalizedRaw === '亲友代付' ||
      normalizedRaw === '亲属卡交易'
    ) {
      return 'home';
    }
    if (normalizedRaw === 'subscriptions' || normalizedRaw === 'subscription' || normalizedRaw === '订阅') {
      return 'entertainment';
    }
    return 'other';
  }

  static commitPreviewToSnapshot(
    snapshot: LedgerSnapshot,
    preview: ImportPreview,
    acceptedFingerprints: Set<string>,
    nowEpochMillis: number,
    sourceDigest: string
  ): { nextSnapshot: LedgerSnapshot; batchId: string; insertedCount: number } {
    const existingFps = new Set<string>();
    for (let i = 0; i < snapshot.transactions.length; i++) {
      const fp = snapshot.transactions[i].importFingerprint;
      if (fp !== null) {
        existingFps.add(fp);
      }
    }
    const insertedTransactions: TransactionRecord[] = [];
    const batchItems: ImportBatchItemRecord[] = [];
    for (let i = 0; i < preview.candidates.length; i++) {
      const candidate = preview.candidates[i];
      if (candidate.status !== 'READY' || candidate.transaction === null) {
        continue;
      }
      const ext = candidate.transaction;
      if (!acceptedFingerprints.has(ext.fingerprint) || existingFps.has(ext.fingerprint)) {
        continue;
      }
      existingFps.add(ext.fingerprint);
      const txId = `import-${ext.fingerprint.replace(/^hj1_/, '')}`;
      insertedTransactions.push({
        id: txId,
        kind: ext.direction,
        amount: { minorUnits: ext.amountMinor, currency: ext.currency },
        bookedOn: ext.occurredAt.replace(/\//g, '-').substring(0, 10),
        categoryId: HarmonyTransactionImporter.normalizeCategoryId(ext.category, ext.merchant, ext.note),
        merchant: ext.merchant !== null ? createMerchant(ext.merchant) : null,
        source: 'FILE_IMPORT',
        note: ext.note !== null ? ext.note.substring(0, 2000) : null,
        originalTransactionId: null,
        importFingerprint: ext.fingerprint,
        deletedAtEpochMillis: null,
      });
      batchItems.push({ transactionId: txId, fingerprint: ext.fingerprint });
    }
    if (insertedTransactions.length === 0) {
      throw new Error('没有可提交的新记录');
    }
    const batchId = `batch_${nowEpochMillis}_${batchItems[0].fingerprint.slice(-8)}`;
    const batchRecord: ImportBatchRecord = {
      batchId,
      sourceConnectorId: preview.sourceConnectorId,
      sourceDigest,
      state: 'COMMITTED',
      createdAtEpochMillis: nowEpochMillis,
      committedAtEpochMillis: nowEpochMillis,
      rolledBackAtEpochMillis: null,
      items: batchItems,
    };
    return {
      nextSnapshot: {
        schemaVersion: snapshot.schemaVersion,
        revision: snapshot.revision + 1,
        transactions: snapshot.transactions.concat(insertedTransactions),
        assets: snapshot.assets,
        maintenanceCosts: snapshot.maintenanceCosts,
        usageEvents: snapshot.usageEvents,
        marketQuotes: snapshot.marketQuotes,
        importBatches: snapshot.importBatches.concat([batchRecord]),
        insightPreferences: snapshot.insightPreferences,
      },
      batchId,
      insertedCount: insertedTransactions.length,
    };
  }

  static rollbackBatchInSnapshot(
    snapshot: LedgerSnapshot,
    batchId: string,
    rolledBackAtEpochMillis: number
  ): { nextSnapshot: LedgerSnapshot; removedCount: number; alreadyRolledBack: boolean } {
    let targetBatch: ImportBatchRecord | null = null;
    for (let i = 0; i < snapshot.importBatches.length; i++) {
      if (snapshot.importBatches[i].batchId === batchId) {
        targetBatch = snapshot.importBatches[i];
        break;
      }
    }
    if (targetBatch === null) {
      throw new Error(`未找到导入批次 ${batchId}`);
    }
    if (targetBatch.state === 'ROLLED_BACK') {
      return { nextSnapshot: snapshot, removedCount: 0, alreadyRolledBack: true };
    }
    const removedIdSet = new Set<string>(
      targetBatch.items.map((item: ImportBatchItemRecord): string => item.transactionId)
    );
    for (let i = 0; i < snapshot.transactions.length; i++) {
      const tx = snapshot.transactions[i];
      if (
        tx.deletedAtEpochMillis === null &&
        !removedIdSet.has(tx.id) &&
        tx.originalTransactionId !== null &&
        removedIdSet.has(tx.originalTransactionId)
      ) {
        throw new Error('已有退货记录关联本批次交易，无法撤销整批');
      }
    }
    const remainingTransactions = snapshot.transactions.filter(
      (tx: TransactionRecord): boolean => !removedIdSet.has(tx.id)
    );
    const updatedBatches = snapshot.importBatches.map((batch: ImportBatchRecord): ImportBatchRecord => {
      if (batch.batchId !== batchId) {
        return batch;
      }
      return {
        batchId: batch.batchId,
        sourceConnectorId: batch.sourceConnectorId,
        sourceDigest: batch.sourceDigest,
        state: 'ROLLED_BACK',
        createdAtEpochMillis: batch.createdAtEpochMillis,
        committedAtEpochMillis: batch.committedAtEpochMillis,
        rolledBackAtEpochMillis,
        items: batch.items,
      };
    });
    return {
      nextSnapshot: {
        schemaVersion: snapshot.schemaVersion,
        revision: snapshot.revision + 1,
        transactions: remainingTransactions,
        assets: snapshot.assets,
        maintenanceCosts: snapshot.maintenanceCosts,
        usageEvents: snapshot.usageEvents,
        marketQuotes: snapshot.marketQuotes,
        importBatches: updatedBatches,
        insightPreferences: snapshot.insightPreferences,
      },
      removedCount: removedIdSet.size,
      alreadyRolledBack: false,
    };
  }

  private static utf8ByteLength(value: string): number {
    let bytes = 0;
    for (let i = 0; i < value.length; i++) {
      const code = value.charCodeAt(i);
      if (code < 0x80) {
        bytes += 1;
      } else if (code < 0x800) {
        bytes += 2;
      } else if (code >= 0xd800 && code <= 0xdbff && i + 1 < value.length) {
        const low = value.charCodeAt(i + 1);
        if (low >= 0xdc00 && low <= 0xdfff) {
          i += 1;
          bytes += 4;
          continue;
        }
        bytes += 3;
      } else {
        bytes += 3;
      }
    }
    return bytes;
  }

  private static parseCsvRecords(content: string, limits: ImportLimits): string[][] {
    if (content.length > limits.maxBytes || HarmonyTransactionImporter.utf8ByteLength(content) > limits.maxBytes) {
      throw new Error('CSV 文件超出安全大小限制');
    }
    const records: string[][] = [];
    let record: string[] = [];
    let cell = '';
    let quoted = false;
    let afterQuote = false;

    const finishCell = (): void => {
      if (cell.length > limits.maxCellCharacters) {
        throw new Error('单个单元格长度超出限制');
      }
      record.push(cell);
      cell = '';
      afterQuote = false;
      if (record.length > limits.maxColumns) {
        throw new Error('CSV 列数超出限制');
      }
    };
    const finishRecord = (): void => {
      finishCell();
      records.push(record);
      record = [];
      if (records.length > limits.maxRows + 1) {
        throw new Error('CSV 行数超出限制');
      }
    };

    for (let i = 0; i < content.length; i++) {
      const ch = content.charAt(i);
      if (quoted) {
        if (ch === '"' && i + 1 < content.length && content.charAt(i + 1) === '"') {
          cell += '"';
          i += 1;
        } else if (ch === '"') {
          quoted = false;
          afterQuote = true;
        } else {
          cell += ch;
        }
      } else if (ch === '"') {
        if (cell.length === 0 && !afterQuote) {
          quoted = true;
        } else if (!afterQuote) {
          cell += '"';
        } else {
          throw new Error('引号格式错误');
        }
      } else if (ch === ',') {
        finishCell();
      } else if (ch === '\n') {
        finishRecord();
      } else if (ch === '\r') {
        finishRecord();
        if (i + 1 < content.length && content.charAt(i + 1) === '\n') {
          i += 1;
        }
      } else {
        if (afterQuote && !/\s/.test(ch)) {
          throw new Error('闭合引号后存在非法字符');
        }
        if (!afterQuote) {
          cell += ch;
        }
      }
    }
    if (quoted) {
      throw new Error('CSV 引号未闭合');
    }
    if (cell.length > 0 || record.length > 0) {
      finishRecord();
    }
    return records;
  }

  private static nonSlash(value: string | null): string | null {
    if (value === null || value === '/') {
      return null;
    }
    return value;
  }

  private static parseDirection(value: string): ImportDirection | null {
    const low = value.trim().toLowerCase();
    if (low === 'expense' || low === 'debit' || low === 'outflow' || low === '支出' || low === '消费') {
      return 'EXPENSE';
    }
    if (low === 'income' || low === 'credit' || low === 'inflow' || low === '收入') {
      return 'INCOME';
    }
    if (low === 'refund' || low === '退款' || low === '退回') {
      return 'REFUND';
    }
    return null;
  }

  private static isNeutralTransferCategory(cat: string | null): boolean {
    return cat !== null && HarmonyTransactionImporter.NEUTRAL_TRANSFER_CATEGORIES.has(cat.trim().toLowerCase());
  }

  private static isRefundHint(cat: string | null, merchant: string | null): boolean {
    if (cat !== null && HarmonyTransactionImporter.REFUND_CATEGORIES.has(cat.trim().toLowerCase())) {
      return true;
    }
    const lowM = merchant !== null ? merchant.trim().toLowerCase() : '';
    return (
      lowM.startsWith('refund ') ||
      lowM.startsWith('refund:') ||
      lowM.startsWith('退款-') ||
      lowM.startsWith('退款：')
    );
  }

  private static isIncomeCategory(cat: string | null): boolean {
    return cat !== null && HarmonyTransactionImporter.INCOME_CATEGORIES.has(cat.trim().toLowerCase());
  }

  private static isSupportedDate(value: string): boolean {
    const match = /^(\d{4})[-/](\d{2})[-/](\d{2})(?:\s+\d{2}:\d{2}(?::\d{2})?)?$/.exec(value);
    if (match !== null) {
      const m = Number(match[2]);
      const d = Number(match[3]);
      return m >= 1 && m <= 12 && d >= 1 && d <= 31;
    }
    return !Number.isNaN(Date.parse(value));
  }

  private static isFormula(value: string): boolean {
    const trimmed = value.replace(/^ +/, '');
    if (trimmed.length === 0) {
      return false;
    }
    const ch = trimmed.charAt(0);
    return ch === '=' || ch === '+' || ch === '-' || ch === '@' || ch === '\t' || ch === '\r';
  }
}
