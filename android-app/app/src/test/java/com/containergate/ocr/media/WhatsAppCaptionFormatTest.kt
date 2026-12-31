package com.containergate.ocr.media

import com.containergate.ocr.data.local.ContainerItemEntity
import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.GateTransactionEntity
import com.containergate.ocr.data.local.LoadStatus
import com.containergate.ocr.data.local.TransactionWithContainers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WhatsAppCaptionFormatTest {

    @Test
    fun captionIncludesOnlyDirectionPlateContainerLoadStatusAndSize() {
        val tx = GateTransactionEntity(
            id = 1L,
            clientTxId = "tx-1",
            shiftSessionId = 1L,
            shiftDate = "2026-12-31",
            shiftType = "MALAM",
            officerName = "rizki",
            licensePlate = "B9216UIZ",
            direction = DirectionType.IN,
            capturedAtMillis = 1798700000000L,
            displayTimeMillis = 1798700000000L,
            truckPhotoPath = ""
        )
        val c1 = ContainerItemEntity(
            id = 1L,
            clientItemId = "c-1",
            transactionId = 1L,
            sequenceOrder = 1,
            containerNumber = "EGSU1285244",
            isoCode = "45G1",
            sizeFeet = ContainerSize.FT_40,
            containerType = ContainerType.HC,
            loadStatus = LoadStatus.FL,
            isIsoValid = true,
            containerPhotoPath = ""
        )
        val caption = WhatsAppShareHelper.formatCaption(TransactionWithContainers(tx, listOf(c1)))
        assertEquals("IN\nB9216UIZ\nEGSU1285244 FL 40'", caption)
        assertFalse(caption.contains("rizki"))
        assertFalse(caption.contains("Jam"))
        assertFalse(caption.contains("Petugas"))
    }

    @Test
    fun comboContainersRenderOneLinePerContainer() {
        val tx = GateTransactionEntity(
            id = 2L,
            clientTxId = "tx-2",
            shiftSessionId = 1L,
            shiftDate = "2026-12-31",
            shiftType = "MALAM",
            officerName = "rizki",
            licensePlate = "B9517UGY",
            direction = DirectionType.OUT,
            capturedAtMillis = 1798700000000L,
            displayTimeMillis = 1798700000000L,
            truckPhotoPath = ""
        )
        val c1 = ContainerItemEntity(
            id = 1L,
            clientItemId = "c-1",
            transactionId = 2L,
            sequenceOrder = 1,
            containerNumber = "EGSU1285244",
            isoCode = "22G1",
            sizeFeet = ContainerSize.FT_20,
            containerType = ContainerType.DRY,
            loadStatus = LoadStatus.FL,
            isIsoValid = true,
            containerPhotoPath = ""
        )
        val c2 = ContainerItemEntity(
            id = 2L,
            clientItemId = "c-2",
            transactionId = 2L,
            sequenceOrder = 2,
            containerNumber = "MSKU9876543",
            isoCode = "22G1",
            sizeFeet = ContainerSize.FT_20,
            containerType = ContainerType.DRY,
            loadStatus = LoadStatus.MT,
            isIsoValid = true,
            containerPhotoPath = ""
        )
        val caption = WhatsAppShareHelper.formatCaption(TransactionWithContainers(tx, listOf(c1, c2)))
        assertEquals("OUT\nB9517UGY\nEGSU1285244 FL 20'\nMSKU9876543 MT 20'", caption)
    }
}
