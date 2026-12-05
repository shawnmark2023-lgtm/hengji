import { huks } from '@kit.UniversalKeystoreKit';
import { cryptoFramework } from '@kit.CryptoArchitectureKit';
import { fileIo } from '@kit.CoreFileKit';
import { common, contextConstant } from '@kit.AbilityKit';
import { util } from '@kit.ArkTS';
import { LedgerSnapshot, createEmptySnapshot, validateLedgerSnapshot } from '../core/LedgerModels';

export class StorageProtectionError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'StorageProtectionError';
  }
}

interface EncryptedEnvelope {
  version: number;
  revision: number;
  nonceBase64: string;
  aadBase64: string;
  ciphertextAndTagBase64: string;
}

const HUKS_KEY_ALIAS = 'hengji_ledger_master_aes256_v1';
const ENVELOPE_FILE_NAME = 'hengji.ledger.hjenc';
const TEMP_FILE_NAME = 'hengji.ledger.hjenc.tmp';

/**
 * Hardware-backed HUKS AES-256-GCM encrypted ledger store under EL2 user-unlocked storage.
 * Keys remain inside HUKS TEE (HUKS_STORAGE_ONLY_USED_IN_HUKS) and failures fail closed
 * without ever creating a plaintext SQLite or JSON substitute on disk.
 */
export class HuksProtectedLedgerStore {
  private readonly dirPath: string;
  private readonly envelopePath: string;
  private readonly tempPath: string;
  private cachedEnvelopeRaw: string | null = null;

  constructor(context: common.Context) {
    // Switch storage context to EL2 (encrypted, available only after first device unlock)
    context.area = contextConstant.AreaMode.EL2;
    this.dirPath = `${context.filesDir}/vault`;
    this.envelopePath = `${this.dirPath}/${ENVELOPE_FILE_NAME}`;
    this.tempPath = `${this.dirPath}/${TEMP_FILE_NAME}`;
    if (!fileIo.accessSync(this.dirPath)) {
      fileIo.mkdirSync(this.dirPath, true);
    }
  }

  async openOrCreate(): Promise<LedgerSnapshot> {
    await this.ensureHuksKey();
    if (!fileIo.accessSync(this.envelopePath)) {
      const empty = createEmptySnapshot();
      await this.saveSnapshot(empty, null);
      return empty;
    }
    const raw = this.readFileUtf8(this.envelopePath);
    const snapshot = await this.decryptEnvelope(raw);
    validateLedgerSnapshot(snapshot);
    this.cachedEnvelopeRaw = raw;
    return snapshot;
  }

  async saveSnapshot(snapshot: LedgerSnapshot, expectedPreviousRaw: string | null = this.cachedEnvelopeRaw): Promise<void> {
    validateLedgerSnapshot(snapshot);
    await this.ensureHuksKey();
    const currentOnDisk = fileIo.accessSync(this.envelopePath) ? this.readFileUtf8(this.envelopePath) : null;
    if (currentOnDisk !== expectedPreviousRaw) {
      throw new StorageProtectionError('Encrypted ledger revision changed externally; retry operation');
    }

    const nonce = this.generateNonce12();
    const aad = this.utf8Encode(`hengji-hm-v1-rev-${snapshot.revision}`);
    const plaintext = this.utf8Encode(JSON.stringify(snapshot));
    const sealed = await this.encryptWithHuksGcm(plaintext, nonce, aad);

    const base64 = new util.Base64Helper();
    const envelope: EncryptedEnvelope = {
      version: 1,
      revision: snapshot.revision,
      nonceBase64: base64.encodeToStringSync(nonce),
      aadBase64: base64.encodeToStringSync(aad),
      ciphertextAndTagBase64: base64.encodeToStringSync(sealed),
    };
    const serialized = `${JSON.stringify(envelope)}\n`;

    // Atomic temp-write + fsync + rename so crashes never leave half-written ciphertext
    const fd = fileIo.openSync(
      this.tempPath,
      fileIo.OpenMode.CREATE | fileIo.OpenMode.READ_WRITE | fileIo.OpenMode.TRUNC
    );
    try {
      fileIo.writeSync(fd.fd, serialized);
      fileIo.fsyncSync(fd.fd);
    } finally {
      fileIo.closeSync(fd.fd);
    }
    fileIo.renameSync(this.tempPath, this.envelopePath);
    this.cachedEnvelopeRaw = serialized;
  }

  private async ensureHuksKey(): Promise<void> {
    const queryOptions: huks.HuksOptions = { properties: [] };
    const exists = await huks.isKeyItemExist(HUKS_KEY_ALIAS, queryOptions);
    if (exists) {
      return;
    }
    const generateProperties: huks.HuksParam[] = [
      { tag: huks.HuksTag.HUKS_TAG_ALGORITHM, value: huks.HuksKeyAlg.HUKS_ALG_AES },
      { tag: huks.HuksTag.HUKS_TAG_KEY_SIZE, value: huks.HuksKeySize.HUKS_AES_KEY_SIZE_256 },
      {
        tag: huks.HuksTag.HUKS_TAG_PURPOSE,
        value: huks.HuksKeyPurpose.HUKS_KEY_PURPOSE_ENCRYPT | huks.HuksKeyPurpose.HUKS_KEY_PURPOSE_DECRYPT,
      },
      { tag: huks.HuksTag.HUKS_TAG_BLOCK_MODE, value: huks.HuksCipherMode.HUKS_MODE_GCM },
      { tag: huks.HuksTag.HUKS_TAG_PADDING, value: huks.HuksKeyPadding.HUKS_PADDING_NONE },
      { tag: huks.HuksTag.HUKS_TAG_KEY_STORAGE_FLAG, value: huks.HuksKeyStorageType.HUKS_STORAGE_ONLY_USED_IN_HUKS },
      { tag: huks.HuksTag.HUKS_TAG_DIGEST, value: huks.HuksKeyDigest.HUKS_DIGEST_NONE },
    ];
    await huks.generateKeyItem(HUKS_KEY_ALIAS, { properties: generateProperties });
  }

  private async encryptWithHuksGcm(plaintext: Uint8Array, nonce: Uint8Array, aad: Uint8Array): Promise<Uint8Array> {
    const props: huks.HuksParam[] = [
      { tag: huks.HuksTag.HUKS_TAG_ALGORITHM, value: huks.HuksKeyAlg.HUKS_ALG_AES },
      { tag: huks.HuksTag.HUKS_TAG_KEY_SIZE, value: huks.HuksKeySize.HUKS_AES_KEY_SIZE_256 },
      { tag: huks.HuksTag.HUKS_TAG_PURPOSE, value: huks.HuksKeyPurpose.HUKS_KEY_PURPOSE_ENCRYPT },
      { tag: huks.HuksTag.HUKS_TAG_BLOCK_MODE, value: huks.HuksCipherMode.HUKS_MODE_GCM },
      { tag: huks.HuksTag.HUKS_TAG_PADDING, value: huks.HuksKeyPadding.HUKS_PADDING_NONE },
      { tag: huks.HuksTag.HUKS_TAG_NONCE, value: nonce },
      { tag: huks.HuksTag.HUKS_TAG_ASSOCIATED_DATA, value: aad },
    ];
    const handle = await huks.initSession(HUKS_KEY_ALIAS, { properties: props });
    const result = await huks.finishSession(handle.handle, { properties: props, inData: plaintext });
    if (result.outData === undefined) {
      throw new StorageProtectionError('HUKS AES-GCM encryption produced empty ciphertext');
    }
    return result.outData;
  }

  private async decryptEnvelope(raw: string): Promise<LedgerSnapshot> {
    let parsed: EncryptedEnvelope;
    try {
      parsed = JSON.parse(raw) as EncryptedEnvelope;
    } catch {
      throw new StorageProtectionError('Encrypted ledger envelope is corrupt');
    }
    if (
      parsed.version !== 1 ||
      typeof parsed.nonceBase64 !== 'string' ||
      typeof parsed.aadBase64 !== 'string' ||
      typeof parsed.ciphertextAndTagBase64 !== 'string'
    ) {
      throw new StorageProtectionError('Unsupported encrypted ledger envelope format');
    }
    const base64 = new util.Base64Helper();
    const nonce = base64.decodeSync(parsed.nonceBase64);
    const aad = base64.decodeSync(parsed.aadBase64);
    const cipherAndTag = base64.decodeSync(parsed.ciphertextAndTagBase64);

    if (cipherAndTag.length < 16) {
      throw new StorageProtectionError('Ciphertext authentication tag missing');
    }
    const aeData = cipherAndTag.slice(cipherAndTag.length - 16);
    const cipherText = cipherAndTag.slice(0, cipherAndTag.length - 16);

    const props: huks.HuksParam[] = [
      { tag: huks.HuksTag.HUKS_TAG_ALGORITHM, value: huks.HuksKeyAlg.HUKS_ALG_AES },
      { tag: huks.HuksTag.HUKS_TAG_KEY_SIZE, value: huks.HuksKeySize.HUKS_AES_KEY_SIZE_256 },
      { tag: huks.HuksTag.HUKS_TAG_PURPOSE, value: huks.HuksKeyPurpose.HUKS_KEY_PURPOSE_DECRYPT },
      { tag: huks.HuksTag.HUKS_TAG_BLOCK_MODE, value: huks.HuksCipherMode.HUKS_MODE_GCM },
      { tag: huks.HuksTag.HUKS_TAG_PADDING, value: huks.HuksKeyPadding.HUKS_PADDING_NONE },
      { tag: huks.HuksTag.HUKS_TAG_NONCE, value: nonce },
      { tag: huks.HuksTag.HUKS_TAG_ASSOCIATED_DATA, value: aad },
      { tag: huks.HuksTag.HUKS_TAG_AE_TAG, value: aeData },
    ];
    try {
      const handle = await huks.initSession(HUKS_KEY_ALIAS, { properties: props });
      const result = await huks.finishSession(handle.handle, { properties: props, inData: cipherText });
      if (result.outData === undefined) {
        throw new StorageProtectionError('HUKS AES-GCM decryption returned empty output');
      }
      const decoder = util.TextDecoder.create('utf-8', { fatal: true });
      const jsonText = decoder.decodeToString(result.outData);
      return JSON.parse(jsonText) as LedgerSnapshot;
    } catch {
      throw new StorageProtectionError('HUKS key or AES-GCM authentication tag verification failed');
    }
  }

  private generateNonce12(): Uint8Array {
    const rand = cryptoFramework.createRandom();
    return rand.generateRandomSync(12).data;
  }

  private readFileUtf8(path: string): string {
    const stat = fileIo.statSync(path);
    const fd = fileIo.openSync(path, fileIo.OpenMode.READ_ONLY);
    try {
      const buffer = new ArrayBuffer(stat.size);
      fileIo.readSync(fd.fd, buffer);
      const decoder = util.TextDecoder.create('utf-8', { fatal: true });
      return decoder.decodeToString(new Uint8Array(buffer));
    } finally {
      fileIo.closeSync(fd.fd);
    }
  }

  private utf8Encode(text: string): Uint8Array {
    const helper = new util.TextEncoder();
    return helper.encodeInto(text);
  }
}
