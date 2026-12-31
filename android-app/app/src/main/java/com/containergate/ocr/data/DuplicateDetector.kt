package com.containergate.ocr.data

import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService

data class DuplicateMatch(
    val existingTxId: Long,
    val existingPlate: String,
    val existingDirection: String,
    val existingTime: String,
    val matchedContainers: List<String>,
    val isStrongContainerDuplicate: Boolean
)

/**
 * Detects duplicate or potentially repeated transactions within the same operational shift.
 * - Strong duplicate: same container number AND same direction (IN/IN or OUT/OUT) in the active shift.
 * - Plate-only warning: same license plate AND same direction in the active shift (different container).
 * - Opposite direction (IN then OUT) is normal gate flow and never flagged as a duplicate.
 */
object DuplicateDetector {

    private fun normalize(value: String?): String =
        value.orEmpty().uppercase().replace(Regex("\\s+"), "")

    fun findMatchesForInput(
        existingTransactions: List<TransactionWithContainers>,
        excludeTxId: Long?,
        direction: String,
        licensePlate: String,
        containerNumbers: List<String>
    ): List<DuplicateMatch> {
        val cleanPlate = normalize(licensePlate)
        val cleanContainers = containerNumbers.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
        if (cleanPlate.isBlank() && cleanContainers.isEmpty()) return emptyList()

        val matches = mutableListOf<DuplicateMatch>()
        for (item in existingTransactions) {
            val tx = item.transaction
            if (excludeTxId != null && tx.id == excludeTxId) continue
            if (!tx.direction.equals(direction, ignoreCase = true)) continue

            val txPlate = normalize(tx.licensePlate)
            val txContainers = item.containers.map { normalize(it.containerNumber) }.filter { it.isNotBlank() }
            val commonContainers = txContainers.filter { it in cleanContainers }.distinct()

            val samePlate = cleanPlate.isNotBlank() && txPlate == cleanPlate
            if (commonContainers.isNotEmpty() || samePlate) {
                matches.add(
                    DuplicateMatch(
                        existingTxId = tx.id,
                        existingPlate = txPlate,
                        existingDirection = tx.direction,
                        existingTime = SyncApiService.formatDisplayTime(tx.displayTimeMillis),
                        matchedContainers = commonContainers,
                        isStrongContainerDuplicate = commonContainers.isNotEmpty()
                    )
                )
            }
        }
        return matches.sortedByDescending { it.isStrongContainerDuplicate }
    }

    /**
     * Returns the set of transaction IDs in a shift that share a duplicate container number
     * in the same direction (IN/IN or OUT/OUT).
     */
    fun findDuplicateTransactionIds(transactions: List<TransactionWithContainers>): Set<Long> {
        val keyToTxIds = mutableMapOf<String, MutableSet<Long>>()
        for (item in transactions) {
            val tx = item.transaction
            val dir = normalize(tx.direction)
            for (c in item.containers) {
                val num = normalize(c.containerNumber)
                if (num.isBlank()) continue
                val key = "$dir|$num"
                keyToTxIds.getOrPut(key) { mutableSetOf() }.add(tx.id)
            }
        }
        val dupIds = mutableSetOf<Long>()
        for ((_, ids) in keyToTxIds) {
            if (ids.size > 1) {
                dupIds.addAll(ids)
            }
        }
        return dupIds
    }
}
