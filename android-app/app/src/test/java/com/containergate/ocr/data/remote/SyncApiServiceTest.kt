package com.containergate.ocr.data.remote

import com.containergate.ocr.data.local.ShiftType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncApiServiceTest {

    @Test
    fun malamShiftIncludesPreAndPostMidnightAndExcludesAdjacentShifts() {
        // Active MALAM shift started on 2026-12-30 (covers 2026-12-30 20:00-23:59 and 2026-12-31 00:00-07:59)
        assertTrue(
            SyncApiService.belongsToShift("2026-12-30", ShiftType.MALAM, "2026-12-30", ShiftType.MALAM, "22:15")
        )
        assertTrue(
            SyncApiService.belongsToShift("2026-12-30", ShiftType.MALAM, "2026-12-31", ShiftType.MALAM, "02:12")
        )
        // Early morning of 2026-12-30 belongs to 2026-12-29 MALAM, not 2026-12-30 MALAM
        assertFalse(
            SyncApiService.belongsToShift("2026-12-30", ShiftType.MALAM, "2026-12-30", ShiftType.MALAM, "03:00")
        )
        // Evening of 2026-12-31 belongs to 2026-12-31 MALAM, not 2026-12-30 MALAM
        assertFalse(
            SyncApiService.belongsToShift("2026-12-30", ShiftType.MALAM, "2026-12-31", ShiftType.MALAM, "21:00")
        )
        // PAGI shift on same date should not leak into MALAM
        assertFalse(
            SyncApiService.belongsToShift("2026-12-30", ShiftType.MALAM, "2026-12-30", ShiftType.PAGI, "14:00")
        )
    }

    @Test
    fun pagiShiftMatchesSameDatePagiOnly() {
        assertTrue(
            SyncApiService.belongsToShift("2026-12-31", ShiftType.PAGI, "2026-12-31", ShiftType.PAGI, "09:30")
        )
        assertFalse(
            SyncApiService.belongsToShift("2026-12-31", ShiftType.PAGI, "2026-12-31", ShiftType.MALAM, "21:30")
        )
        assertFalse(
            SyncApiService.belongsToShift("2026-12-31", ShiftType.PAGI, "2026-12-30", ShiftType.PAGI, "11:00")
        )
    }

    @Test
    fun displayTimeMillisOrdersAcrossMidnightChronologically() {
        val preMidnight = SyncApiService.parseDisplayTimeMillis("2026-12-30", "23:44", 0L)
        val postMidnight = SyncApiService.parseDisplayTimeMillis("2026-12-31", "02:12", 0L)
        assertTrue(preMidnight > 0L)
        assertTrue(postMidnight > preMidnight)
    }

    @Test
    fun isoMillisParsesPocketBaseAndOffsetFormats() {
        assertNotNull(SyncApiService.parseIsoMillis("2026-12-30 14:22:00.123Z"))
        assertNotNull(SyncApiService.parseIsoMillis("2026-12-30T14:22:00.000Z"))
        assertNotNull(SyncApiService.parseIsoMillis("2026-12-30T21:22:00+07:00"))
    }

    @Test
    fun detectsRemotePhotoUrlsCleanly() {
        assertTrue(SyncApiService.isRemotePhotoUrl("https://gate.rilah.site/api/files/gate_transactions/abc/truck.jpg"))
        assertTrue(SyncApiService.isRemotePhotoUrl("http://127.0.0.1:8090/api/files/a/b/c.jpg"))
        assertFalse(SyncApiService.isRemotePhotoUrl("/storage/emulated/0/Android/data/truck.jpg"))
        assertFalse(SyncApiService.isRemotePhotoUrl(""))
    }
}
