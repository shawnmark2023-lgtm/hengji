export interface HengjiPalette {
  isDark: boolean;
  canvas: string;
  sidebarSurface: string;
  cardSurface: string;
  elevatedSurface: string;
  insetWell: string;
  hairline: string;
  jade: string;
  jadeTint: string;
  onJadeTint: string;
  textPrimary: string;
  textSecondary: string;
  expenseInk: string;
  expenseTint: string;
  incomeInk: string;
  incomeTint: string;
  assetInk: string;
  assetTint: string;
  warningInk: string;
  warningTint: string;
  categoryColors: string[];
}

export const WARM_PAPER_LIGHT: HengjiPalette = {
  isDark: false,
  canvas: '#F4F6FA',
  sidebarSurface: '#EEF2F8',
  cardSurface: '#FFFFFF',
  elevatedSurface: '#EDF1F7',
  insetWell: '#E2E8F0',
  hairline: '#E3E8F0',
  jade: '#155EEF',
  jadeTint: '#EBF2FF',
  onJadeTint: '#093285',
  textPrimary: '#0F172A',
  textSecondary: '#526075',
  expenseInk: '#D92D20',
  expenseTint: '#FEECEB',
  incomeInk: '#068558',
  incomeTint: '#E6F6EF',
  assetInk: '#4F46E5',
  assetTint: '#EEF0FF',
  warningInk: '#C86A08',
  warningTint: '#FEF3E2',
  categoryColors: [
    '#E11D48',
    '#155EEF',
    '#0D9488',
    '#4F46E5',
    '#9333EA',
    '#DC2626',
    '#D97706',
    '#0284C7',
    '#475569',
  ],
};

export const DEEP_FOREST_DARK: HengjiPalette = {
  isDark: true,
  canvas: '#090D16',
  sidebarSurface: '#0D1320',
  cardSurface: '#111827',
  elevatedSurface: '#192234',
  insetWell: '#222E45',
  hairline: '#222F46',
  jade: '#529BFF',
  jadeTint: '#15294B',
  onJadeTint: '#D6E6FF',
  textPrimary: '#F1F5F9',
  textSecondary: '#94A3B8',
  expenseInk: '#FB7185',
  expenseTint: '#3B1822',
  incomeInk: '#34D399',
  incomeTint: '#103329',
  assetInk: '#818CF8',
  assetTint: '#1E2248',
  warningInk: '#FBBF24',
  warningTint: '#36280E',
  categoryColors: [
    '#FB7185',
    '#60A5FA',
    '#2DD4BF',
    '#818CF8',
    '#C084FC',
    '#F87171',
    '#FBBF24',
    '#38BDF8',
    '#94A3B8',
  ],
};

export function categoryAccentColorHm(categoryLabel: string, isDark: boolean): string {
  switch (categoryLabel) {
    case '餐饮':
      return isDark ? '#FB7185' : '#E11D48';
    case '交通':
      return isDark ? '#60A5FA' : '#155EEF';
    case '居家':
      return isDark ? '#2DD4BF' : '#0D9488';
    case '数码':
      return isDark ? '#818CF8' : '#4F46E5';
    case '服饰':
      return isDark ? '#C084FC' : '#9333EA';
    case '医疗':
      return isDark ? '#F87171' : '#DC2626';
    case '娱乐':
      return isDark ? '#FBBF24' : '#D97706';
    case '学习':
      return isDark ? '#38BDF8' : '#0284C7';
    default:
      return isDark ? '#94A3B8' : '#475569';
  }
}

export function resolvePalette(mode: 'SYSTEM' | 'LIGHT' | 'DARK', systemDark: boolean): HengjiPalette {
  if (mode === 'DARK') {
    return DEEP_FOREST_DARK;
  }
  if (mode === 'LIGHT') {
    return WARM_PAPER_LIGHT;
  }
  return systemDark ? DEEP_FOREST_DARK : WARM_PAPER_LIGHT;
}
