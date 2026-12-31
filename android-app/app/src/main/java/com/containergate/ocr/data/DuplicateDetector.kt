package com.containergate.ocr.data

import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService

data class DuplicateMatch(
    val existingTxId: Long,
    val existingPlate: String,
    val existingDirection: String,
    val existingTime: String,
    val matchedContainers: List<String>
)

/**
 * Detects duplicate container numbers within the same operational shift and direction.
 * - Flags ONLY when a container number matches an existing transaction on the same direction
 *   (IN/IN or OUT/OUT) in the active shift.
 * - Same truck plate carrying different containers is completely normal and never flagged.
 * - Opposite direction (IN then OUT) is normal gate flow and never flagged.
 */
object DuplicateDetector {

    private fun normalize(value: String?): String =
        value.orEmpty().uppercase().replace(Regex("\\s+"), "")

    fun findMatchesForInput(
        existingTransactions: List<TransactionWithContainers>,
        excludeTxId: Long?,
        direction: String,
        containerNumbers: List<String>
    ): List<DuplicateMatch> {
        val cleanContainers = containerNumbers.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
        if (cleanContainers.isEmpty()) return emptyList()

        val matches = mutableListOf<DuplicateMatch>()
        for (item in existingTransactions) {
            val tx = item.transaction
            if (excludeTxId != null && tx.id == excludeTxId) continue
            if (!tx.direction.equals(direction, ignoreCase = true)) continue

            val txContainers = item.containers.map { normalize(it.containerNumber) }.filter { it.isNotBlank() }
            val commonContainers = txContainers.filter { it in cleanContainers }.distinct()

            if (commonContainers.isNotEmpty()) {
                matches.add(
                    DuplicateMatch(
                        existingTxId = tx.id,
                        existingPlate = normalize(tx.licensePlate),
                        existingDirection = tx.direction,
                        existingTime = SyncApiService.formatDisplayTime(tx.displayTimeMillis),
                        matchedContainers = commonContainers
                    )
                )
            }
        }
        return matches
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
