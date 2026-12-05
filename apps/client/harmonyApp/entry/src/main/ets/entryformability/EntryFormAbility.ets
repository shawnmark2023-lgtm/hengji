import { Want } from '@kit.AbilityKit';
import { formBindingData, FormExtensionAbility, formInfo } from '@kit.FormKit';

export default class EntryFormAbility extends FormExtensionAbility {
  onAddForm(_want: Want): formBindingData.FormBindingData {
    const data: Record<string, string> = {
      title: '恒迹 · 本机记一笔',
      subtitle: '零网络权限 · 加密只留本机',
    };
    return formBindingData.createFormBindingData(data);
  }

  onUpdateForm(_formId: string): void {
    // Card shows static privacy-safe quick launcher without reading or exposing ledger rows
  }

  onAcquireFormState(_want: Want): formInfo.FormState {
    return formInfo.FormState.READY;
  }
}
