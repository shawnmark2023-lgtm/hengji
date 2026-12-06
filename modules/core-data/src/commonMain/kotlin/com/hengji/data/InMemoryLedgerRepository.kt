package com.hengji.data

import com.hengji.domain.Asset
import com.hengji.domain.AssetId
import com.hengji.domain.MaintenanceCost
import com.hengji.domain.MarketQuote
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.UsageEvent

/**
 * Deterministic, thread-confined repository used by previews, tests, and the no-login prototype.
 * Production UI must call it from a single application scope until the SQLite adapter replaces it.
 */
class InMemoryLedgerRepository(
    initial: LedgerSnapshot = LedgerSnapshot(
        revision = 0,
        transactions = emptyList(),
        assets = emptyList(),
        maintenanceCosts = emptyList(),
        usageEvents = emptyList(),
        marketQuotes = emptyList(),
    ),
) : LedgerRepository {
    private val transactions = LinkedHashMap<TransactionId, Transaction>()
    private val idByFingerprint = HashMap<String, TransactionId>()
    private val activeRefundIdsByOriginal = HashMap<TransactionId, MutableSet<TransactionId>>()
    private val assets = LinkedHashMap<AssetId, Asset>()
    private val maintenanceCosts = LinkedHashMap<String, MaintenanceCost>()
    private val usageEvents = LinkedHashMap<String, UsageEvent>()
    private val marketQuotes = LinkedHashMap<String, MarketQuote>()
    private var insightPreferences: InsightPreferenceRecord = initial.insightPreferences
    private val importBatches = LinkedHashMap<String, ImportBatchRecord>()
    private var revision: Long = initial.revision

    init {
        load(initial)
    }

    override fun snapshot(includeDeleted: Boolean): LedgerSnapshot = LedgerSnapshot(
        revision = revision,
        transactions = transactions.values.filter { includeDeleted || !it.isDeleted },
        assets = assets.values.toList(),
        maintenanceCosts = maintenanceCosts.values.toList(),
        usageEvents = usageEvents.values.toList(),
        marketQuotes = marketQuotes.values.toList(),
        insightPreferences = insightPreferences,
        importBatches = importBatches.values.toList(),
    )

    override fun upsertTransaction(transaction: Transaction): UpsertTransactionResult {
        val duplicateId = transaction.importFingerprint?.let(idByFingerprint::get)
        if (duplicateId != null && duplicateId != transaction.id) {
            return UpsertTransactionResult.DUPLICATE_IMPORT_SKIPPED
        }
        transaction.originalTransactionId?.let { originalId ->
            require(transaction.id != originalId) { "Transaction cannot reference itself as original" }
            val original = requireNotNull(transactions[originalId]) {
                "Refund references an unknown original transaction"
            }
            require(transaction.isDeleted || !original.isDeleted) {
                "Active refund cannot reference a soft-deleted original transaction"
            }
        }

        val previous = transactions[transaction.id]
        val result = if (previous != null) {
            deindexTransaction(previous)
            UpsertTransactionResult.UPDATED
        } else {
            UpsertTransactionResult.INSERTED
        }
        transactions[transaction.id] = transaction
        indexTransaction(transaction)
        bumpRevision()
        return result
    }

    override fun softDeleteTransaction(id: TransactionId, deletedAtEpochMillis: Long): Boolean {
        require(deletedAtEpochMillis >= 0) { "Deletion time cannot be negative" }
        val current = transactions[id] ?: return false
        if (current.isDeleted) return false
        if (!activeRefundIdsByOriginal[id].isNullOrEmpty()) return false
        val updated = current.copy(deletedAtEpochMillis = deletedAtEpochMillis)
        deindexTransaction(current)
        transactions[id] = updated
        indexTransaction(updated)
        bumpRevision()
        return true
    }

    override fun restoreTransaction(
        id: TransactionId,
        expectedDeletedAtEpochMillis: Long,
    ): Boolean {
        require(expectedDeletedAtEpochMillis >= 0) { "Expected deletion time cannot be negative" }
        val current = transactions[id] ?: return false
        if (current.deletedAtEpochMillis != expectedDeletedAtEpochMillis) return false
        val fingerprintConflict = current.importFingerprint?.let { fingerprint ->
            val ownerId = idByFingerprint[fingerprint]
            ownerId != null && ownerId != id && transactions[ownerId]?.isDeleted == false
        } ?: false
        val originalUnavailable = current.originalTransactionId?.let { originalId ->
            transactions[originalId]?.isDeleted != false
        } ?: false
        if (fingerprintConflict || originalUnavailable) return false
        val updated = current.copy(deletedAtEpochMillis = null)
        deindexTransaction(current)
        transactions[id] = updated
        indexTransaction(updated)
        bumpRevision()
        return true
    }

    override fun upsertAsset(asset: Asset) {
        require(maintenanceCosts.values.all { it.assetId != asset.id || it.amount.currency == asset.purchasePrice.currency }) {
            "Existing maintenance costs must use the asset purchase currency"
        }
        require(marketQuotes.values.all { it.assetId != asset.id || it.price.currency == asset.purchasePrice.currency }) {
            "Existing quotes must use the asset purchase currency"
        }
        assets[asset.id] = asset
        bumpRevision()
    }

    override fun upsertAssetWithOptionalTransaction(asset: Asset, purchaseTransaction: Transaction?) {
        require(maintenanceCosts.values.all { it.assetId != asset.id || it.amount.currency == asset.purchasePrice.currency }) {
            "Existing maintenance costs must use the asset purchase currency"
        }
        require(marketQuotes.values.all { it.assetId != asset.id || it.price.currency == asset.purchasePrice.currency }) {
            "Existing quotes must use the asset purchase currency"
        }
        if (purchaseTransaction != null) {
            val duplicateId = purchaseTransaction.importFingerprint?.let(idByFingerprint::get)
            if (duplicateId == null || duplicateId == purchaseTransaction.id) {
                purchaseTransaction.originalTransactionId?.let { originalId ->
                    require(purchaseTransaction.id != originalId) {
                        "Transaction cannot reference itself as original"
                    }
                    val original = requireNotNull(transactions[originalId]) {
                        "Refund references an unknown original transaction"
                    }
                    require(purchaseTransaction.isDeleted || !original.isDeleted) {
                        "Active refund cannot reference a soft-deleted original transaction"
                    }
                }
                transactions[purchaseTransaction.id]?.let(::deindexTransaction)
                transactions[purchaseTransaction.id] = purchaseTransaction
                indexTransaction(purchaseTransaction)
            }
        }
        assets[asset.id] = asset
        bumpRevision()
    }

    override fun findAsset(id: AssetId): Asset? = assets[id]

    override fun addMaintenanceCost(cost: MaintenanceCost) {
        val asset = requireNotNull(assets[cost.assetId]) { "Cannot add maintenance cost for an unknown asset" }
        require(cost.amount.currency == asset.purchasePrice.currency) {
            "Maintenance cost must use the asset purchase currency"
        }
        maintenanceCosts[cost.id.value] = cost
        bumpRevision()
    }

    override fun addUsageEvent(event: UsageEvent) {
        require(assets.containsKey(event.assetId)) { "Cannot add usage for an unknown asset" }
        usageEvents[event.id.value] = event
        bumpRevision()
    }

    override fun addMarketQuote(quote: MarketQuote) {
        val asset = requireNotNull(assets[quote.assetId]) { "Cannot add a quote for an unknown asset" }
        require(quote.price.currency == asset.purchasePrice.currency) {
            "Quote must use the asset purchase currency"
        }
        marketQuotes[quote.id] = quote
        bumpRevision()
    }

    override fun saveInsightPreferences(preferences: InsightPreferenceRecord) {
        insightPreferences = preferences
        bumpRevision()
    }

    override fun replaceWith(snapshot: LedgerSnapshot) {
        val nextRevision = checkedIncrement(maxOf(revision, snapshot.revision))
        load(snapshot.copy(revision = nextRevision))
    }

    override fun clear() {
        transactions.clear()
        idByFingerprint.clear()
        activeRefundIdsByOriginal.clear()
        assets.clear()
        maintenanceCosts.clear()
        usageEvents.clear()
        marketQuotes.clear()
        insightPreferences = InsightPreferenceRecord()
        importBatches.clear()
        bumpRevision()
    }

    private fun load(snapshot: LedgerSnapshot) {
        validateLedgerSnapshot(snapshot)
        transactions.clear()
        idByFingerprint.clear()
        activeRefundIdsByOriginal.clear()
        assets.clear()
        maintenanceCosts.clear()
        usageEvents.clear()
        marketQuotes.clear()
        importBatches.clear()

        snapshot.transactions.forEach { tx ->
            transactions[tx.id] = tx
            indexTransaction(tx)
        }
        snapshot.assets.forEach { assets[it.id] = it }
        snapshot.maintenanceCosts.forEach { maintenanceCosts[it.id.value] = it }
        snapshot.usageEvents.forEach { usageEvents[it.id.value] = it }
        snapshot.marketQuotes.forEach { marketQuotes[it.id] = it }
        insightPreferences = snapshot.insightPreferences
        snapshot.importBatches.forEach { importBatches[it.batchId] = it }
        revision = snapshot.revision
    }

    private fun indexTransaction(transaction: Transaction) {
        transaction.importFingerprint?.let { idByFingerprint[it] = transaction.id }
        if (!transaction.isDeleted) {
            transaction.originalTransactionId?.let { originalId ->
                activeRefundIdsByOriginal.getOrPut(originalId) { HashSet(2) }.add(transaction.id)
            }
        }
    }

    private fun deindexTransaction(transaction: Transaction) {
        transaction.importFingerprint?.let { fingerprint ->
            if (idByFingerprint[fingerprint] == transaction.id) {
                idByFingerprint.remove(fingerprint)
            }
        }
        transaction.originalTransactionId?.let { originalId ->
            activeRefundIdsByOriginal[originalId]?.let { refunds ->
                refunds.remove(transaction.id)
                if (refunds.isEmpty()) {
                    activeRefundIdsByOriginal.remove(originalId)
                }
            }
        }
    }

    private fun bumpRevision() {
        revision = checkedIncrement(revision)
    }

    private fun checkedIncrement(value: Long): Long {
        if (value == Long.MAX_VALUE) throw ArithmeticException("Ledger revision overflow")
        return value + 1
    }
}
