export interface HengjiPalette {
  isDark: boolean;
  canvas: string;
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
  assetInk: string;
  assetTint: string;
  warningInk: string;
  warningTint: string;
  categoryColors: string[];
}

export const WARM_PAPER_LIGHT: HengjiPalette = {
  isDark: false,
  canvas: '#F7F5F0',
  cardSurface: '#FFFFFF',
  elevatedSurface: '#F1EDE3',
  insetWell: '#ECE7DC',
  hairline: '#E2DCD0',
  jade: '#0F6E56',
  jadeTint: '#DFF2EC',
  onJadeTint: '#094435',
  textPrimary: '#1A1C1A',
  textSecondary: '#5D635E',
  expenseInk: '#C44536',
  expenseTint: '#FBE8E5',
  incomeInk: '#0F6E56',
  assetInk: '#2B5B84',
  assetTint: '#E5EEF6',
  warningInk: '#9C6215',
  warningTint: '#F9EEDB',
  categoryColors: [
    '#0F6E56',
    '#C44536',
    '#2B5B84',
    '#9C6215',
    '#7B6B9E',
    '#4F8A8B',
    '#D48C46',
    '#5C7AEA',
    '#8E9AAF',
  ],
};

export const DEEP_FOREST_DARK: HengjiPalette = {
  isDark: true,
  canvas: '#0D1512',
  cardSurface: '#15211C',
  elevatedSurface: '#1D2C26',
  insetWell: '#1A2722',
  hairline: '#283831',
  jade: '#4CC3A1',
  jadeTint: '#16382E',
  onJadeTint: '#A9EAD6',
  textPrimary: '#F0F4F1',
  textSecondary: '#A4B2AA',
  expenseInk: '#FF7D6B',
  expenseTint: '#3B221F',
  incomeInk: '#4CC3A1',
  assetInk: '#7EB3E6',
  assetTint: '#1C2E3D',
  warningInk: '#E3B05C',
  warningTint: '#362B19',
  categoryColors: [
    '#4CC3A1',
    '#FF7D6B',
    '#7EB3E6',
    '#E3B05C',
    '#A494C7',
    '#6FB3B5',
    '#E8A666',
    '#7E99F5',
    '#A2B0C4',
  ],
};

export function resolvePalette(mode: 'SYSTEM' | 'LIGHT' | 'DARK', systemDark: boolean): HengjiPalette {
  if (mode === 'DARK') {
    return DEEP_FOREST_DARK;
  }
  if (mode === 'LIGHT') {
    return WARM_PAPER_LIGHT;
  }
  return systemDark ? DEEP_FOREST_DARK : WARM_PAPER_LIGHT;
}
