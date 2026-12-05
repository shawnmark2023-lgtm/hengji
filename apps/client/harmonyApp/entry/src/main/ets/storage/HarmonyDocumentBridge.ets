import { fileIo, picker } from '@kit.CoreFileKit';
import { common } from '@kit.AbilityKit';
import { util } from '@kit.ArkTS';

export const MAX_HARMONY_IMPORT_BYTES = 5 * 1024 * 1024;
export const MAX_HARMONY_RESTORE_BYTES = 25 * 1024 * 1024;

export interface PickedHarmonyDocument {
  displayName: string;
  content: string;
  byteCount: number;
}

/**
 * Local-only document picker & exporter using HarmonyOS system DocumentViewPicker.
 * Requires zero storage scan permissions and enforces UTF-8 -> GB18030 decoding for Chinese bank/Alipay CSVs.
 */
export class HarmonyDocumentBridge {
  static async pickTransactionCsvOrJson(
    context: common.UIAbilityContext,
    purpose: 'IMPORT' | 'RESTORE'
  ): Promise<PickedHarmonyDocument | null> {
    const maxBytes = purpose === 'RESTORE' ? MAX_HARMONY_RESTORE_BYTES : MAX_HARMONY_IMPORT_BYTES;
    const docPicker = new picker.DocumentViewPicker(context);
    const selectOptions = new picker.DocumentSelectOptions();
    selectOptions.maxSelectNumber = 1;
    selectOptions.fileSuffixFilters = purpose === 'RESTORE' ? ['.json'] : ['.csv', '.json'];

    const uris = await docPicker.select(selectOptions);
    if (uris === null || uris.length === 0) {
      return null;
    }
    const uri = uris[0];
    const file = fileIo.openSync(uri, fileIo.OpenMode.READ_ONLY);
    try {
      const stat = fileIo.statSync(file.fd);
      if (stat.size <= 0) {
        throw new Error('所选文件为空');
      }
      if (stat.size > maxBytes) {
        throw new Error(purpose === 'RESTORE' ? '账本备份超过 25 MiB 安全上限' : '导入文件超过 5 MiB 安全上限');
      }
      const buffer = new ArrayBuffer(stat.size);
      fileIo.readSync(file.fd, buffer);
      const bytes = new Uint8Array(buffer);
      const displayName = decodeURIComponent(uri.substring(uri.lastIndexOf('/') + 1)) || 'selected.csv';
      const content = HarmonyDocumentBridge.decodeWithChineseCsvFallback(bytes, purpose === 'IMPORT' && displayName.toLowerCase().endsWith('.csv'));
      return {
        displayName,
        content,
        byteCount: stat.size,
      };
    } finally {
      fileIo.closeSync(file.fd);
    }
  }

  static async saveExportDocument(
    context: common.UIAbilityContext,
    suggestedName: string,
    utf8Content: string
  ): Promise<boolean> {
    const docPicker = new picker.DocumentViewPicker(context);
    const saveOptions = new picker.DocumentSaveOptions();
    saveOptions.newFileNames = [suggestedName];
    const uris = await docPicker.save(saveOptions);
    if (uris === null || uris.length === 0) {
      return false;
    }
    const file = fileIo.openSync(uris[0], fileIo.OpenMode.READ_WRITE | fileIo.OpenMode.TRUNC);
    try {
      fileIo.writeSync(file.fd, utf8Content);
      fileIo.fsyncSync(file.fd);
      return true;
    } finally {
      fileIo.closeSync(file.fd);
    }
  }

  static decodeWithChineseCsvFallback(bytes: Uint8Array, allowGb18030Fallback: boolean): string {
    const utf8Decoder = util.TextDecoder.create('utf-8', { fatal: true });
    try {
      return utf8Decoder.decodeToString(bytes);
    } catch {
      if (!allowGb18030Fallback) {
        throw new Error('文件不是有效的 UTF-8 编码');
      }
      const gbDecoder = util.TextDecoder.create('gb18030', { fatal: true });
      return gbDecoder.decodeToString(bytes);
    }
  }
}
