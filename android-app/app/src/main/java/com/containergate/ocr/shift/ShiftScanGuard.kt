package com.containergate.ocr.shift

import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.UserSessionState
import com.containergate.ocr.data.remote.JadwalEntry
import com.containergate.ocr.data.remote.JadwalShiftResponse
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class ShiftScanReason {
    GUEST_READ_ONLY,
    ON_SHIFT,
    GRACE_PERIOD,
    ADMIN_BYPASS,
    FAIL_OPEN_NO_SCHEDULE,
    FAIL_OPEN_SCHEDULE_EMPTY,
    OFF_SHIFT
}

data class ShiftScanDecision(
    val canScan: Boolean,
    val reason: ShiftScanReason,
    val currentShiftDate: String,
    val currentShiftType: String,
    val scheduledOfficers: List<String>,
    val userEntryToday: JadwalEntry?,
    val graceLabel: String = "",
    val title: String,
    val message: String
)

/**
 * Evaluates whether the logged-in account is permitted to scan containers right now (Option 1):
 * - Allowed if the user is scheduled on the active shift (PAGI 08:00-20:00 or MALAM 20:00-08:00 WIB)
 * - Allowed during +/-30 min shift handover grace periods (07:30-08:30 and 19:30-20:30 WIB)
 *   for both the outgoing and incoming scheduled officers
 * - Allowed for role == "admin" at any time (with clear indicator when off-shift)
 * - Fails open when offline / schedule unavailable / no schedule published for today
 * - Blocks non-admin off-shift accounts so they must switch to the on-duty officer's account
 */
object ShiftScanGuard {

    private val wibTimeZone: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")

    fun evaluate(
        session: UserSessionState,
        jadwal: JadwalShiftResponse?,
        nowMillis: Long = System.currentTimeMillis()
    ): ShiftScanDecision {
        val cal = Calendar.getInstance(wibTimeZone).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val minutesOfDay = hour * 60 + minute

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = wibTimeZone }
        val today = sdf.format(Date(nowMillis))
        val yesterday = sdf.format(Date(nowMillis - 24L * 3600L * 1000L))

        val currentShiftType = if (hour in 8..19) ShiftType.PAGI else ShiftType.MALAM
        val currentShiftDate = if (hour < 8) yesterday else today

        val effectiveRole = (jadwal?.userRole?.takeIf { it.isNotBlank() } ?: session.userRole)
            .trim()
            .lowercase()
        val isAdmin = effectiveRole == "admin"
        val isGuest = effectiveRole == "guest"

        if (isGuest) {
            return ShiftScanDecision(
                canScan = false,
                reason = ShiftScanReason.GUEST_READ_ONLY,
                currentShiftDate = currentShiftDate,
                currentShiftType = currentShiftType,
                scheduledOfficers = emptyList(),
                userEntryToday = null,
                title = "Mode Tamu (Lihat Saja)",
                message = "Akun ini hanya dapat melihat data transaksi dan foto tanpa melakukan scan atau perubahan."
            )
        }

        // Offline / not authenticated / schedule not fetched yet -> fail open
        if (!session.isAuthenticated || jadwal == null) {
            return ShiftScanDecision(
                canScan = true,
                reason = ShiftScanReason.FAIL_OPEN_NO_SCHEDULE,
                currentShiftDate = currentShiftDate,
                currentShiftType = currentShiftType,
                scheduledOfficers = emptyList(),
                userEntryToday = null,
                title = "Jadwal belum termuat",
                message = "Mode offline atau jadwal belum tersedia. Scan tetap diizinkan agar operasional tidak terhambat."
            )
        }

        val allRows = jadwal.allWeek
        val scheduledOfficers = allRows
            .filter { it.tanggal == currentShiftDate && it.shiftType == currentShiftType && it.nama.isNotBlank() }
            .map { it.nama }
            .distinct()

        val accountName = (if (jadwal.isMatchedInSchedule) jadwal.matchedName else session.officerName)
            .trim()
            .lowercase()

        fun matchesAccount(entryName: String): Boolean {
            if (accountName.isBlank()) return false
            val target = entryName.trim().lowercase()
            if (target.isBlank()) return false
            return target == accountName || target.contains(accountName) || accountName.contains(target)
        }

        val userEntryForActiveDate = allRows.firstOrNull {
            it.tanggal == currentShiftDate && matchesAccount(it.nama)
        } ?: jadwal.activeEntry ?: jadwal.todayEntry

        // Fail open if schedule for this shift date has not been published on jadwalbsi.rilah.site
        if (scheduledOfficers.isEmpty()) {
            return ShiftScanDecision(
                canScan = true,
                reason = ShiftScanReason.FAIL_OPEN_SCHEDULE_EMPTY,
                currentShiftDate = currentShiftDate,
                currentShiftType = currentShiftType,
                scheduledOfficers = emptyList(),
                userEntryToday = userEntryForActiveDate,
                title = "Jadwal shift belum terisi",
                message = "Belum ada petugas terjadwal di jadwalbsi.rilah.site untuk shift $currentShiftType. Scan tetap diizinkan."
            )
        }

        val isOnActiveShift = allRows.any {
            it.tanggal == currentShiftDate &&
                it.shiftType == currentShiftType &&
                matchesAccount(it.nama)
        }

        if (isOnActiveShift) {
            return ShiftScanDecision(
                canScan = true,
                reason = ShiftScanReason.ON_SHIFT,
                currentShiftDate = currentShiftDate,
                currentShiftType = currentShiftType,
                scheduledOfficers = scheduledOfficers,
                userEntryToday = userEntryForActiveDate,
                title = "Shift aktif sesuai jadwal",
                message = "Anda terjadwal pada shift $currentShiftType saat ini."
            )
        }

        // Check +/-30 min handover grace windows (07:30-08:29 and 19:30-20:29 WIB)
        val graceWindows: List<Pair<String, String>>
        val graceLabel: String
        when {
            minutesOfDay in 450 until 510 -> {
                graceLabel = "Masa tenggang ganti shift (07:30-08:30 WIB)"
                graceWindows = listOf(
                    yesterday to ShiftType.MALAM,
                    today to ShiftType.PAGI
                )
            }
            minutesOfDay in 1170 until 1230 -> {
                graceLabel = "Masa tenggang ganti shift (19:30-20:30 WIB)"
                graceWindows = listOf(
                    today to ShiftType.PAGI,
                    today to ShiftType.MALAM
                )
            }
            else -> {
                graceLabel = ""
                graceWindows = emptyList()
            }
        }

        val isInGraceWindow = graceWindows.isNotEmpty() && allRows.any { entry ->
            matchesAccount(entry.nama) && graceWindows.any { (winDate, winShift) ->
                entry.tanggal == winDate && entry.shiftType == winShift
            }
        }

        if (isInGraceWindow) {
            return ShiftScanDecision(
                canScan = true,
                reason = ShiftScanReason.GRACE_PERIOD,
                currentShiftDate = currentShiftDate,
                currentShiftType = currentShiftType,
                scheduledOfficers = scheduledOfficers,
                userEntryToday = userEntryForActiveDate,
                graceLabel = graceLabel,
                title = "Masa tenggang ganti shift",
                message = "$graceLabel. Scan masih diizinkan untuk serah terima shift."
            )
        }

        if (isAdmin) {
            return ShiftScanDecision(
                canScan = true,
                reason = ShiftScanReason.ADMIN_BYPASS,
                currentShiftDate = currentShiftDate,
                currentShiftType = currentShiftType,
                scheduledOfficers = scheduledOfficers,
                userEntryToday = userEntryForActiveDate,
                title = "Akses Admin (di luar jadwal)",
                message = "Shift $currentShiftType saat ini terjadwal untuk ${scheduledOfficers.joinToString(", ")}. Akun Admin tetap diizinkan scan."
            )
        }

        val shiftWindowText = if (currentShiftType == ShiftType.PAGI) "PAGI (08:00-20:00)" else "MALAM (20:00-08:00)"
        return ShiftScanDecision(
            canScan = false,
            reason = ShiftScanReason.OFF_SHIFT,
            currentShiftDate = currentShiftDate,
            currentShiftType = currentShiftType,
            scheduledOfficers = scheduledOfficers,
            userEntryToday = userEntryForActiveDate,
            title = "Mode Lihat Saja (Bukan Shift Anda)",
            message = "Shift $shiftWindowText saat ini terjadwal untuk ${scheduledOfficers.joinToString(", ")}. Seperti akun Tamu, Anda hanya dapat melihat data sampai shift Anda aktif."
        )
    }
}
