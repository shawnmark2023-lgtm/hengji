import { createHash, randomBytes, timingSafeEqual } from "node:crypto";
import type { SandboxConnectorId } from "./contracts.js";

export interface PendingOAuthFlow {
  flowId: string;
  connectorId: SandboxConnectorId;
  stateHash: Buffer;
  verifier: string;
  redirectUri: string;
  expiresAtEpochMs: number;
}

export interface OAuthFlowStart {
  flowId: string;
  state: string;
  codeChallenge: string;
  expiresAtEpochMs: number;
}

export class OAuthStateStore {
  private readonly pending = new Map<string, PendingOAuthFlow>();

  constructor(
    private readonly ttlMs = 5 * 60_000,
    private readonly now: () => number = Date.now,
    private readonly maxPending = 10_000,
  ) {
    if (!Number.isInteger(maxPending) || maxPending < 1) {
      throw new RangeError("maxPending must be a positive integer");
    }
  }

  create(connectorId: SandboxConnectorId, redirectUri: string): OAuthFlowStart {
    this.removeExpired();
    while (this.pending.size >= this.maxPending) {
      const oldestKey = this.pending.keys().next().value;
      if (oldestKey === undefined) break;
      this.pending.delete(oldestKey);
    }
    const flowId = randomBytes(16).toString("base64url");
    const state = randomBytes(32).toString("base64url");
    const verifier = randomBytes(64).toString("base64url");
    const stateHash = digest(state);
    const expiresAtEpochMs = this.now() + this.ttlMs;
    this.pending.set(stateHash.toString("hex"), {
      flowId,
      connectorId,
      stateHash,
      verifier,
      redirectUri,
      expiresAtEpochMs,
    });
    return {
      flowId,
      state,
      codeChallenge: digest(verifier).toString("base64url"),
      expiresAtEpochMs,
    };
  }

  consume(connectorId: SandboxConnectorId, state: string, redirectUri: string): PendingOAuthFlow | undefined {
    this.removeExpired();
    const incomingStateHash = digest(state);
    const stateKey = incomingStateHash.toString("hex");
    const entry = this.pending.get(stateKey);
    if (
      entry === undefined
      || entry.connectorId !== connectorId
      || entry.redirectUri !== redirectUri
      || !safeEqual(entry.stateHash, incomingStateHash)
    ) {
      return undefined;
    }
    this.pending.delete(stateKey);
    return entry;
  }

  get size(): number {
    this.removeExpired();
    return this.pending.size;
  }

  private removeExpired(): void {
    const now = this.now();
    for (const [key, value] of this.pending) {
      if (value.expiresAtEpochMs <= now) this.pending.delete(key);
    }
  }
}

function digest(value: string): Buffer {
  return createHash("sha256").update(value, "utf8").digest();
}

function safeEqual(left: Buffer, right: Buffer): boolean {
  return left.length === right.length && timingSafeEqual(left, right);
}
