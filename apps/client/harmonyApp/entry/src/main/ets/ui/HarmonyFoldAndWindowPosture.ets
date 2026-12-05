import { display, window } from '@kit.ArkUI';

export type HarmonyShellClass =
  | 'SQUARE_COVER' // e.g. Huawei Pura X / Pocket 2 1:1 outer screen (~340x340vp)
  | 'COMPACT_PHONE' // standard candybar / folded screen (<600vp)
  | 'COMPACT_LANDSCAPE' // landscape phone / short split window (<480vp height, >=480vp width)
  | 'DUAL_FOLD_HINGE' // Huawei Mate X5 / X6 / Pura 2-screen unfolded hinge crease
  | 'EXPANDED_MULTI_COLUMN'; // Huawei Mate XT 3-fold / MatePad / 2in1 PC

export interface HarmonyWindowMetrics {
  widthVp: number;
  heightVp: number;
  topAvoidVp: number;
  bottomAvoidVp: number;
  shellClass: HarmonyShellClass;
  hingeLeftVp: number;
  hingeRightVp: number;
  creaseCount: number;
}

export function classifyHarmonyShell(
  widthVp: number,
  heightVp: number,
  topAvoidVp: number,
  bottomAvoidVp: number,
  hingeRectVp: { left: number; right: number } | null,
  creaseCount: number
): HarmonyWindowMetrics {
  let shellClass: HarmonyShellClass = 'COMPACT_PHONE';
  const validDualHinge =
    creaseCount === 1 &&
    hingeRectVp !== null &&
    hingeRectVp.left >= 240 &&
    widthVp - hingeRectVp.right >= 240;

  if (validDualHinge) {
    shellClass = 'DUAL_FOLD_HINGE';
  } else if (widthVp < 480 && heightVp < 440) {
    shellClass = 'SQUARE_COVER';
  } else if (heightVp < 480 && widthVp >= 480) {
    shellClass = 'COMPACT_LANDSCAPE';
  } else if (widthVp >= 760 || creaseCount >= 2) {
    shellClass = 'EXPANDED_MULTI_COLUMN';
  }

  return {
    widthVp,
    heightVp,
    topAvoidVp,
    bottomAvoidVp,
    shellClass,
    hingeLeftVp: hingeRectVp !== null ? hingeRectVp.left : 0,
    hingeRightVp: hingeRectVp !== null ? hingeRectVp.right : 0,
    creaseCount,
  };
}

export function measureHarmonyWindowMetrics(mainWindow: window.Window): HarmonyWindowMetrics {
  const props = mainWindow.getWindowProperties();
  const disp = display.getDefaultDisplaySync();
  const density = Math.max(1, disp.densityPixels);
  const widthVp = props.windowRect.width / density;
  const heightVp = props.windowRect.height / density;
  const sysAvoid = mainWindow.getWindowAvoidArea(window.AvoidAreaType.TYPE_SYSTEM);
  const navAvoid = mainWindow.getWindowAvoidArea(window.AvoidAreaType.TYPE_NAVIGATION_INDICATOR);
  const topAvoidVp = sysAvoid.topRect.height / density;
  const bottomAvoidVp = Math.max(sysAvoid.bottomRect.height, navAvoid.bottomRect.height) / density;

  let creaseCount = 0;
  let hingeRectVp: { left: number; right: number } | null = null;
  try {
    if (display.isFoldable()) {
      const crease = display.getCurrentFoldCreaseRegion();
      const rects = crease.creaseRects;
      const verticalRects = rects.filter((r): boolean => r.height >= props.windowRect.height * 0.7 && r.width < r.height);
      creaseCount = verticalRects.length;
      if (verticalRects.length === 1) {
        const seam = verticalRects[0];
        hingeRectVp = {
          left: seam.left / density,
          right: (seam.left + seam.width) / density,
        };
      }
    }
  } catch {
    creaseCount = 0;
    hingeRectVp = null;
  }
  return classifyHarmonyShell(widthVp, heightVp, topAvoidVp, bottomAvoidVp, hingeRectVp, creaseCount);
}
