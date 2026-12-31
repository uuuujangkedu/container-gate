package com.containergate.ocr.data.repository

import com.containergate.ocr.data.local.ShiftType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ShiftRolloverTest {

    private fun localTime(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun activeCurrentShift_neverRollsOver() {
        val now = localTime(2027, 1, 1, 10, 30)
        assertFalse(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2027-01-01",
                shiftType = ShiftType.PAGI,
                txCount = 0,
                nowMillis = now
            )
        )
    }

    @Test
    fun endedNightShift_empty_rollsOverImmediatelyAt0800() {
        val now = localTime(2027, 1, 1, 8, 0)
        assertTrue(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2026-12-31",
                shiftType = ShiftType.MALAM,
                txCount = 0,
                nowMillis = now
            )
        )
    }

    @Test
    fun endedNightShift_withData_staysOpenDuringWrapUpGrace() {
        val now = localTime(2027, 1, 1, 8, 45)
        assertFalse(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2026-12-31",
                shiftType = ShiftType.MALAM,
                txCount = 14,
                nowMillis = now
            )
        )
    }

    @Test
    fun endedNightShift_withData_rollsOverAt0900() {
        val now = localTime(2027, 1, 1, 9, 0)
        assertTrue(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2026-12-31",
                shiftType = ShiftType.MALAM,
                txCount = 14,
                nowMillis = now
            )
        )
    }

    @Test
    fun endedDayShift_withData_staysOpenAt2030_andRollsOverAt2100() {
        assertFalse(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2027-01-01",
                shiftType = ShiftType.PAGI,
                txCount = 22,
                nowMillis = localTime(2027, 1, 1, 20, 30)
            )
        )
        assertTrue(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2027-01-01",
                shiftType = ShiftType.PAGI,
                txCount = 22,
                nowMillis = localTime(2027, 1, 1, 21, 0)
            )
        )
    }

    @Test
    fun futureShift_neverAutoRollsOver() {
        val now = localTime(2027, 1, 1, 15, 0)
        assertFalse(
            GateRepository.shouldAutoRolloverShift(
                shiftDate = "2027-01-02",
                shiftType = ShiftType.PAGI,
                txCount = 0,
                nowMillis = now
            )
        )
    }
}
