import { AbilityConstant, Configuration, ConfigurationConstant, UIAbility, Want } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { fileIo } from '@kit.CoreFileKit';
import { util } from '@kit.ArkTS';
import { HarmonyDocumentBridge, MAX_HARMONY_IMPORT_BYTES } from '../storage/HarmonyDocumentBridge';

export default class EntryAbility extends UIAbility {
  private mainWindow: window.Window | null = null;

  onCreate(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    AppStorage.setOrCreate('hengjiSystemDark', this.context.config.colorMode === ConfigurationConstant.ColorMode.COLOR_MODE_DARK);
    AppStorage.setOrCreate('hengjiReduceMotion', false);
    this.handleIncomingWant(want);
  }

  onNewWant(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
    this.handleIncomingWant(want);
  }

  onConfigurationUpdate(newConfig: Configuration): void {
    AppStorage.setOrCreate('hengjiSystemDark', newConfig.colorMode === ConfigurationConstant.ColorMode.COLOR_MODE_DARK);
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    windowStage.getMainWindow((err, win) => {
      if (!err && win !== undefined) {
        this.mainWindow = win;
        win.setWindowLayoutFullScreen(true);
        win.on('windowSizeChange', () => {
          AppStorage.setOrCreate('hengjiWindowResizeNonce', (AppStorage.get<number>('hengjiWindowResizeNonce') ?? 0) + 1);
        });
      }
      windowStage.loadContent('pages/Index');
    });
  }

  onWindowStageDestroy(): void {
    if (this.mainWindow !== null) {
      this.mainWindow.off('windowSizeChange');
      this.mainWindow = null;
    }
  }

  private handleIncomingWant(want: Want): void {
    const params = want.parameters as Record<string, Object> | undefined;
    if (params !== undefined && params['hengjiQuickEntry'] === true) {
      const seq = (AppStorage.get<number>('hengjiQuickEntrySeq') ?? 0) + 1;
      AppStorage.setOrCreate('hengjiQuickEntrySeq', seq);
      return;
    }
    if (want.action === 'ohos.want.action.sendData') {
      const textParam = params !== undefined ? params['ability.params.text'] : undefined;
      if (typeof textParam === 'string' && textParam.trim().length > 0) {
        AppStorage.setOrCreate('hengjiSharedText', textParam);
        const seq = (AppStorage.get<number>('hengjiQuickEntrySeq') ?? 0) + 1;
        AppStorage.setOrCreate('hengjiQuickEntrySeq', seq);
        return;
      }
      if (typeof want.uri === 'string' && want.uri.length > 0) {
        try {
          const fd = fileIo.openSync(want.uri, fileIo.OpenMode.READ_ONLY);
          try {
            const stat = fileIo.statSync(fd.fd);
            if (stat.size > 0 && stat.size <= MAX_HARMONY_IMPORT_BYTES) {
              const buffer = new ArrayBuffer(stat.size);
              fileIo.readSync(fd.fd, buffer);
              const bytes = new Uint8Array(buffer);
              const lower = want.uri.toLowerCase();
              if (lower.endsWith('.csv') || lower.endsWith('.txt')) {
                const decoded = HarmonyDocumentBridge.decodeWithChineseCsvFallback(bytes, true);
                AppStorage.setOrCreate('hengjiSharedImportContent', decoded);
                AppStorage.setOrCreate('hengjiSharedImportName', want.uri.substring(want.uri.lastIndexOf('/') + 1));
                const seq = (AppStorage.get<number>('hengjiSharedImportSeq') ?? 0) + 1;
                AppStorage.setOrCreate('hengjiSharedImportSeq', seq);
              } else {
                const decoder = util.TextDecoder.create('utf-8', { fatal: false });
                const previewHint = decoder.decodeToString(bytes.slice(0, 512));
                AppStorage.setOrCreate('hengjiSharedText', previewHint);
                const seq = (AppStorage.get<number>('hengjiQuickEntrySeq') ?? 0) + 1;
                AppStorage.setOrCreate('hengjiQuickEntrySeq', seq);
              }
            }
          } finally {
            fileIo.closeSync(fd.fd);
          }
        } catch {
          AppStorage.setOrCreate('hengjiActionNotice', '分享内容无法直接读取，仍可通过“导入账单”选择文件。');
        }
      }
    }
  }
}
