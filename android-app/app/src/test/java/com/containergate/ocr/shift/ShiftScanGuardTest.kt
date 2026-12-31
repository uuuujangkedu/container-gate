package com.containergate.ocr.shift

import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.UserSessionState
import com.containergate.ocr.data.remote.JadwalEntry
import com.containergate.ocr.data.remote.JadwalShiftResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ShiftScanGuardTest {

    private val wib = TimeZone.getTimeZone("Asia/Jakarta")

    private fun wibMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(wib).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleSession(name: String, role: String = "officer", authenticated: Boolean = true): UserSessionState {
        return UserSessionState(
            serverUrl = "https://gate.rilah.site",
            authToken = if (authenticated) "token-123" else "",
            userEmail = "${name.lowercase()}@gate.rilah.site",
            officerName = name,
            userRole = role,
            isOfflineOnly = !authenticated
        )
    }

    private fun sampleJadwal(
        matchedName: String,
        role: String = "officer",
        matched: Boolean = true,
        allWeek: List<JadwalEntry>
    ): JadwalShiftResponse {
        return JadwalShiftResponse(
            source = "jadwalbsi.rilah.site",
            weekOffset = 0,
            weekStart = "2026-12-28",
            weekEnd = "2027-01-03",
            today = "2026-12-31",
            activeShiftDate = "2026-12-31",
            currentShiftType = ShiftType.PAGI,
            userRole = role,
            isMatchedInSchedule = matched,
            matchedName = matchedName,
            todayEntry = allWeek.firstOrNull { it.tanggal == "2026-12-31" && it.nama.equals(matchedName, true) },
            activeEntry = null,
            activeShiftOfficers = emptyList(),
            scanPermission = null,
            myWeek = allWeek.filter { it.nama.equals(matchedName, true) },
            allWeek = allWeek
        )
    }

    private val dec30And31Entries = listOf(
        JadwalEntry("2026-12-30", "Rizki", "malam", ShiftType.MALAM, "MALAM (20:00-08:00)", "20:00-08:00"),
        JadwalEntry("2026-12-30", "Budi", "pagi", ShiftType.PAGI, "PAGI (08:00-20:00)", "08:00-20:00"),
        JadwalEntry("2026-12-31", "Budi", "pagi", ShiftType.PAGI, "PAGI (08:00-20:00)", "08:00-20:00"),
        JadwalEntry("2026-12-31", "Rizki", "malam", ShiftType.MALAM, "MALAM (20:00-08:00)", "20:00-08:00"),
        JadwalEntry("2026-12-31", "Deni", "off", "OFF", "OFF / Libur", "-")
    )

    @Test
    fun onShiftPagi_isAllowed() {
        val decision = ShiftScanGuard.evaluate(
            session = sampleSession("Budi"),
            jadwal = sampleJadwal("Budi", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 10, 15)
        )
        assertTrue(decision.canScan)
        assertEquals(ShiftScanReason.ON_SHIFT, decision.reason)
    }

    @Test
    fun onShiftMalamPostMidnight_matchesYesterdayEntry() {
        val decision = ShiftScanGuard.evaluate(
            session = sampleSession("Rizki"),
            jadwal = sampleJadwal("Rizki", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 2, 30)
        )
        assertTrue(decision.canScan)
        assertEquals(ShiftScanReason.ON_SHIFT, decision.reason)
        assertEquals("2026-12-30", decision.currentShiftDate)
        assertEquals(ShiftType.MALAM, decision.currentShiftType)
    }

    @Test
    fun offShiftOfficer_isBlockedWithScheduledOfficerNames() {
        val decision = ShiftScanGuard.evaluate(
            session = sampleSession("Rizki", role = "officer"),
            jadwal = sampleJadwal("Rizki", role = "officer", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 14, 0)
        )
        assertFalse(decision.canScan)
        assertEquals(ShiftScanReason.OFF_SHIFT, decision.reason)
        assertEquals(listOf("Budi"), decision.scheduledOfficers)
    }

    @Test
    fun morningGracePeriod_allowsBothOutgoingMalamAndIncomingPagi_blocksOffOfficer() {
        // 07:45 WIB -> incoming PAGI (Budi) allowed in grace period
        val incoming = ShiftScanGuard.evaluate(
            session = sampleSession("Budi"),
            jadwal = sampleJadwal("Budi", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 7, 45)
        )
        assertTrue(incoming.canScan)
        assertEquals(ShiftScanReason.GRACE_PERIOD, incoming.reason)

        // 08:15 WIB -> outgoing MALAM (Rizki from Dec 30) allowed in grace period
        val outgoing = ShiftScanGuard.evaluate(
            session = sampleSession("Rizki"),
            jadwal = sampleJadwal("Rizki", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 8, 15)
        )
        assertTrue(outgoing.canScan)
        assertEquals(ShiftScanReason.GRACE_PERIOD, outgoing.reason)

        // 08:15 WIB -> OFF officer (Deni) still blocked
        val offOfficer = ShiftScanGuard.evaluate(
            session = sampleSession("Deni"),
            jadwal = sampleJadwal("Deni", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 8, 15)
        )
        assertFalse(offOfficer.canScan)
        assertEquals(ShiftScanReason.OFF_SHIFT, offOfficer.reason)
    }

    @Test
    fun eveningGracePeriod_allowsBothOutgoingPagiAndIncomingMalam() {
        // 19:45 WIB -> incoming MALAM (Rizki) allowed
        val incoming = ShiftScanGuard.evaluate(
            session = sampleSession("Rizki"),
            jadwal = sampleJadwal("Rizki", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 19, 45)
        )
        assertTrue(incoming.canScan)
        assertEquals(ShiftScanReason.GRACE_PERIOD, incoming.reason)

        // 20:15 WIB -> outgoing PAGI (Budi) allowed
        val outgoing = ShiftScanGuard.evaluate(
            session = sampleSession("Budi"),
            jadwal = sampleJadwal("Budi", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 20, 15)
        )
        assertTrue(outgoing.canScan)
        assertEquals(ShiftScanReason.GRACE_PERIOD, outgoing.reason)

        // 20:30 WIB -> grace period ended, outgoing PAGI (Budi) blocked
        val afterGrace = ShiftScanGuard.evaluate(
            session = sampleSession("Budi"),
            jadwal = sampleJadwal("Budi", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 20, 30)
        )
        assertFalse(afterGrace.canScan)
        assertEquals(ShiftScanReason.OFF_SHIFT, afterGrace.reason)
    }

    @Test
    fun adminOffShift_isAllowedWithAdminBypass() {
        val decision = ShiftScanGuard.evaluate(
            session = sampleSession("Rizki", role = "admin"),
            jadwal = sampleJadwal("Rizki", role = "admin", allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 14, 0)
        )
        assertTrue(decision.canScan)
        assertEquals(ShiftScanReason.ADMIN_BYPASS, decision.reason)
    }

    @Test
    fun offlineOrNullSchedule_failsOpen() {
        val decision = ShiftScanGuard.evaluate(
            session = sampleSession("Budi", authenticated = false),
            jadwal = null,
            nowMillis = wibMillis(2026, 12, 31, 14, 0)
        )
        assertTrue(decision.canScan)
        assertEquals(ShiftScanReason.FAIL_OPEN_NO_SCHEDULE, decision.reason)
    }

    @Test
    fun emptyScheduleForDate_failsOpen() {
        val decision = ShiftScanGuard.evaluate(
            session = sampleSession("Deni"),
            jadwal = sampleJadwal("Deni", allWeek = emptyList()),
            nowMillis = wibMillis(2026, 12, 31, 14, 0)
        )
        assertTrue(decision.canScan)
        assertEquals(ShiftScanReason.FAIL_OPEN_SCHEDULE_EMPTY, decision.reason)
    }

    @Test
    fun guestRole_isAlwaysBlockedReadOnly() {
        val decisionOffline = ShiftScanGuard.evaluate(
            session = sampleSession("Tamu", role = "guest", authenticated = false),
            jadwal = null,
            nowMillis = wibMillis(2026, 12, 31, 14, 0)
        )
        assertFalse(decisionOffline.canScan)
        assertEquals(ShiftScanReason.GUEST_READ_ONLY, decisionOffline.reason)

        val decisionOnline = ShiftScanGuard.evaluate(
            session = sampleSession("Tamu", role = "guest", authenticated = true),
            jadwal = sampleJadwal("Tamu", role = "guest", matched = false, allWeek = dec30And31Entries),
            nowMillis = wibMillis(2026, 12, 31, 19, 45)
        )
        assertFalse(decisionOnline.canScan)
        assertEquals(ShiftScanReason.GUEST_READ_ONLY, decisionOnline.reason)
    }
}
