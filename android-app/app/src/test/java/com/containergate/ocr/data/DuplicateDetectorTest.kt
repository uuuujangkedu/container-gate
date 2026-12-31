package com.containergate.ocr.data

import com.containergate.ocr.data.local.ContainerItemEntity
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.GateTransactionEntity
import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.TransactionWithContainers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateDetectorTest {

    private fun makeTx(
        id: Long,
        plate: String,
        direction: String,
        containers: List<String>
    ): TransactionWithContainers {
        val tx = GateTransactionEntity(
            id = id,
            clientTxId = "tx-$id",
            shiftSessionId = 1L,
            shiftDate = "2026-12-31",
            shiftType = ShiftType.MALAM,
            officerName = "rizki",
            licensePlate = plate,
            direction = direction,
            capturedAtMillis = 1798720000000L,
            displayTimeMillis = 1798720000000L,
            truckPhotoPath = ""
        )
        val items = containers.mapIndexed { idx, num ->
            ContainerItemEntity(
                id = id * 10 + idx,
                clientItemId = "c-$id-$idx",
                transactionId = id,
                sequenceOrder = idx + 1,
                containerNumber = num,
                isoCode = "45G1",
                sizeFeet = "40'",
                loadStatus = "FL",
                isIsoValid = true,
                containerPhotoPath = ""
            )
        }
        return TransactionWithContainers(tx, items)
    }

    @Test
    fun sameContainerSameDirection_flagsStrongDuplicate() {
        val existing = listOf(makeTx(1, "B9216UIZ", DirectionType.IN, listOf("EGSU1285244")))
        val matches = DuplicateDetector.findMatchesForInput(
            existingTransactions = existing,
            excludeTxId = null,
            direction = DirectionType.IN,
            licensePlate = "B9999XYZ",
            containerNumbers = listOf("egsu 1285244")
        )
        assertEquals(1, matches.size)
        assertTrue(matches.first().isStrongContainerDuplicate)
        assertEquals(listOf("EGSU1285244"), matches.first().matchedContainers)
    }

    @Test
    fun sameContainerOppositeDirection_isAllowedNormalFlow() {
        val existing = listOf(makeTx(1, "B9216UIZ", DirectionType.IN, listOf("EGSU1285244")))
        val matches = DuplicateDetector.findMatchesForInput(
            existingTransactions = existing,
            excludeTxId = null,
            direction = DirectionType.OUT,
            licensePlate = "B9216UIZ",
            containerNumbers = listOf("EGSU1285244")
        )
        assertTrue(matches.isEmpty())
    }

    @Test
    fun samePlateDifferentContainer_flagsSoftPlateWarningOnly() {
        val existing = listOf(makeTx(1, "B9216UIZ", DirectionType.IN, listOf("EGSU1285244")))
        val matches = DuplicateDetector.findMatchesForInput(
            existingTransactions = existing,
            excludeTxId = null,
            direction = DirectionType.IN,
            licensePlate = "B9216UIZ",
            containerNumbers = listOf("MSKU9988776")
        )
        assertEquals(1, matches.size)
        assertFalse(matches.first().isStrongContainerDuplicate)
    }

    @Test
    fun editingSelf_isExcludedFromMatches() {
        val existing = listOf(makeTx(5, "B9216UIZ", DirectionType.IN, listOf("EGSU1285244")))
        val matches = DuplicateDetector.findMatchesForInput(
            existingTransactions = existing,
            excludeTxId = 5L,
            direction = DirectionType.IN,
            licensePlate = "B9216UIZ",
            containerNumbers = listOf("EGSU1285244")
        )
        assertTrue(matches.isEmpty())
    }

    @Test
    fun findDuplicateTransactionIds_identifiesAllDuplicatePairs() {
        val list = listOf(
            makeTx(1, "B1111AA", DirectionType.IN, listOf("MSKU1111111")),
            makeTx(2, "B2222BB", DirectionType.IN, listOf("MSKU2222222")),
            makeTx(3, "B1111AA", DirectionType.IN, listOf("MSKU1111111")),
            makeTx(4, "B1111AA", DirectionType.OUT, listOf("MSKU1111111"))
        )
        val dupIds = DuplicateDetector.findDuplicateTransactionIds(list)
        assertEquals(setOf(1L, 3L), dupIds)
    }
}
