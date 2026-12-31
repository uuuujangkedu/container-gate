package com.containergate.ocr.data.remote

import android.os.Build
import com.containergate.ocr.data.local.ContainerItemEntity
import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.GateTransactionEntity
import com.containergate.ocr.data.local.LoadStatus
import com.containergate.ocr.data.local.ShiftType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class LoginResult(
    val token: String,
    val userId: String = "",
    val email: String,
    val name: String,
    val role: String,
    val activeAndroidSession: String = ""
)

data class JadwalEntry(
    val tanggal: String,
    val nama: String,
    val status: String,
    val shiftType: String,
    val label: String,
    val jam: String
)

data class RemoteScanPermission(
    val canScan: Boolean,
    val reasonCode: String,
    val isGraceAllowed: Boolean,
    val isAdminBypass: Boolean,
    val currentShiftDate: String,
    val currentShiftType: String,
    val graceLabel: String,
    val scheduledOfficers: List<String>,
    val message: String
)

data class JadwalShiftResponse(
    val source: String,
    val weekOffset: Int,
    val weekStart: String,
    val weekEnd: String,
    val today: String,
    val activeShiftDate: String,
    val currentShiftType: String = "",
    val userRole: String = "",
    val isMatchedInSchedule: Boolean = true,
    val matchedName: String,
    val todayEntry: JadwalEntry?,
    val activeEntry: JadwalEntry?,
    val activeShiftOfficers: List<String> = emptyList(),
    val scanPermission: RemoteScanPermission? = null,
    val myWeek: List<JadwalEntry>,
    val allWeek: List<JadwalEntry>
)

data class RemoteContainerItem(
    val remoteId: String,
    val clientItemId: String,
    val remoteTransactionId: String,
    val sequenceOrder: Int,
    val containerNumber: String,
    val isoCode: String?,
    val sizeFeet: String,
    val containerType: String,
    val loadStatus: String,
    val isIsoValid: Boolean,
    val containerPhotoUrl: String,
    val rawOcrContainer: String?,
    val rawOcrIso: String?
)

class UnauthorizedSessionException(message: String) : IllegalStateException(message)

data class RemoteGateTransaction(
    val remoteId: String,
    val clientTxId: String,
    val shiftDate: String,
    val shiftType: String,
    val officerName: String,
    val licensePlate: String,
    val direction: String,
    val capturedAtMillis: Long,
    val displayTimeMillis: Long,
    val displayTime: String,
    val truckPhotoUrl: String,
    val rawOcrPlate: String?,
    val isSharedToWa: Boolean = false,
    val updatedBy: String? = null,
    val containers: List<RemoteContainerItem>
)

class SyncApiService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun loginWithPassword(
        serverUrl: String,
        email: String,
        password: String
    ): Result<LoginResult> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val payload = JSONObject()
                .put("identity", email.trim())
                .put("password", password)
                .toString()

            val deviceLabel = buildString {
                append("Android ")
                val mfg = Build.MANUFACTURER?.trim().orEmpty()
                val model = Build.MODEL?.trim().orEmpty()
                if (model.startsWith(mfg, ignoreCase = true)) {
                    append(model)
                } else {
                    if (mfg.isNotBlank()) append("$mfg ")
                    append(model)
                }
            }.trim().ifBlank { "Aplikasi Android" }

            val request = Request.Builder()
                .url("$baseUrl/api/collections/users/auth-with-password")
                .header("X-Client-Type", "android")
                .header("X-Device-Label", deviceLabel)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = parsePocketBaseError(bodyStr, "Login gagal (HTTP ${response.code})")
                    throw IllegalStateException(msg)
                }
                val json = JSONObject(bodyStr)
                val token = json.getString("token")
                val record = json.getJSONObject("record")
                LoginResult(
                    token = token,
                    userId = record.optString("id", ""),
                    email = record.optString("email", email.trim()),
                    name = record.optString("name", "").ifBlank { email.substringBefore("@") },
                    role = record.optString("role", "officer").ifBlank { "officer" },
                    activeAndroidSession = record.optString("active_android_session", "")
                )
            }
        }
    }

    suspend fun refreshAuthToken(
        serverUrl: String,
        authToken: String
    ): Result<LoginResult> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val request = Request.Builder()
                .url("$baseUrl/api/collections/users/auth-refresh")
                .header("Authorization", authToken)
                .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.code == 401) {
                    throw UnauthorizedSessionException(
                        parsePocketBaseError(bodyStr, "Sesi login berakhir. Silakan masuk ulang.")
                    )
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        parsePocketBaseError(bodyStr, "Gagal memperbarui sesi (HTTP ${response.code})")
                    )
                }
                val json = JSONObject(bodyStr)
                val token = json.getString("token")
                val record = json.getJSONObject("record")
                val recEmail = record.optString("email", "")
                LoginResult(
                    token = token,
                    userId = record.optString("id", ""),
                    email = recEmail,
                    name = record.optString("name", "").ifBlank { recEmail.substringBefore("@") },
                    role = record.optString("role", "officer").ifBlank { "officer" },
                    activeAndroidSession = record.optString("active_android_session", "")
                )
            }
        }
    }

    suspend fun updateAccountCredentials(
        serverUrl: String,
        authToken: String,
        currentPassword: String,
        newEmail: String,
        newPassword: String,
        newName: String
    ): Result<LoginResult> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val payload = JSONObject()
                .put("currentPassword", currentPassword)
                .put("newEmail", newEmail.trim())
                .put("newPassword", newPassword)
                .put("newName", newName.trim())
                .toString()

            val request = Request.Builder()
                .url("$baseUrl/api/account/update-credentials")
                .header("Authorization", authToken)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = parsePocketBaseError(bodyStr, "Gagal memperbarui akun (HTTP ${response.code})")
                    throw IllegalStateException(msg)
                }
                val json = JSONObject(bodyStr)
                val token = json.getString("token")
                val record = json.getJSONObject("record")
                val updatedEmail = record.optString("email", newEmail.trim())
                LoginResult(
                    token = token,
                    email = updatedEmail,
                    name = record.optString("name", newName.trim()).ifBlank { updatedEmail.substringBefore("@") },
                    role = record.optString("role", "officer").ifBlank { "officer" }
                )
            }
        }
    }

    suspend fun upsertGateTransaction(
        serverUrl: String,
        authToken: String,
        tx: GateTransactionEntity
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = serverUrl.trim().trimEnd('/')
        val existingId = tx.remoteRecordId?.takeIf { it.isNotBlank() }
            ?: findRecordIdByClientId(baseUrl, authToken, "gate_transactions", "client_tx_id", tx.clientTxId)

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("client_tx_id", tx.clientTxId)
            .addFormDataPart("shift_date", tx.shiftDate)
            .addFormDataPart("shift_type", tx.shiftType)
            .addFormDataPart("officer_name", tx.officerName)
            .addFormDataPart("license_plate", tx.licensePlate)
            .addFormDataPart("direction", tx.direction)
            .addFormDataPart("captured_at", formatIso8601(tx.capturedAtMillis))
            .addFormDataPart("display_time", formatDisplayTime(tx.displayTimeMillis))
            .addFormDataPart("raw_ocr_plate", tx.rawOcrPlate.orEmpty())
            .addFormDataPart(
                "was_plate_corrected",
                (!tx.rawOcrPlate.isNullOrBlank() && tx.rawOcrPlate != tx.licensePlate).toString()
            )
            .addFormDataPart("is_shared_to_wa", tx.isSharedToWa.toString())

        if (tx.truckPhotoPath.isNotBlank() && !isRemotePhotoUrl(tx.truckPhotoPath)) {
            val photoFile = File(tx.truckPhotoPath)
            if (photoFile.exists() && photoFile.length() > 0) {
                multipart.addFormDataPart(
                    "truck_photo",
                    photoFile.name,
                    photoFile.asRequestBody("image/jpeg".toMediaType())
                )
            }
        }

        val url = if (existingId != null) {
            "$baseUrl/api/collections/gate_transactions/records/$existingId"
        } else {
            "$baseUrl/api/collections/gate_transactions/records"
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", authToken)

        val request = if (existingId != null) {
            reqBuilder.patch(multipart.build()).build()
        } else {
            reqBuilder.post(multipart.build()).build()
        }

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(
                    parsePocketBaseError(bodyStr, "Upload transaksi gagal (HTTP ${response.code})")
                )
            }
            JSONObject(bodyStr).getString("id")
        }
    }

    suspend fun upsertContainerItem(
        serverUrl: String,
        authToken: String,
        remoteTransactionId: String,
        item: ContainerItemEntity
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = serverUrl.trim().trimEnd('/')
        val existingId = item.remoteRecordId?.takeIf { it.isNotBlank() }
            ?: findRecordIdByClientId(baseUrl, authToken, "container_items", "client_item_id", item.clientItemId)

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("client_item_id", item.clientItemId)
            .addFormDataPart("transaction", remoteTransactionId)
            .addFormDataPart("sequence_order", item.sequenceOrder.toString())
            .addFormDataPart("container_number", item.containerNumber)
            .addFormDataPart("iso_code", item.isoCode.orEmpty())
            .addFormDataPart("size_feet", item.sizeFeet)
            .addFormDataPart("container_type", item.containerType)
            .addFormDataPart("load_status", item.loadStatus)
            .addFormDataPart("is_iso_valid", item.isIsoValid.toString())
            .addFormDataPart("raw_ocr_container", item.rawOcrContainer.orEmpty())
            .addFormDataPart("raw_ocr_iso", item.rawOcrIso.orEmpty())
            .addFormDataPart(
                "was_container_corrected",
                (
                    (!item.rawOcrContainer.isNullOrBlank() && item.rawOcrContainer != item.containerNumber) ||
                        (!item.rawOcrIso.isNullOrBlank() && item.rawOcrIso != item.isoCode.orEmpty())
                    ).toString()
            )

        if (item.containerPhotoPath.isNotBlank() && !isRemotePhotoUrl(item.containerPhotoPath)) {
            val photoFile = File(item.containerPhotoPath)
            if (photoFile.exists() && photoFile.length() > 0) {
                multipart.addFormDataPart(
                    "container_photo",
                    photoFile.name,
                    photoFile.asRequestBody("image/jpeg".toMediaType())
                )
            }
        }

        val url = if (existingId != null) {
            "$baseUrl/api/collections/container_items/records/$existingId"
        } else {
            "$baseUrl/api/collections/container_items/records"
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", authToken)

        val request = if (existingId != null) {
            reqBuilder.patch(multipart.build()).build()
        } else {
            reqBuilder.post(multipart.build()).build()
        }

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(
                    parsePocketBaseError(bodyStr, "Upload kontainer gagal (HTTP ${response.code})")
                )
            }
            JSONObject(bodyStr).getString("id")
        }
    }

    suspend fun updateTransactionWaShared(
        serverUrl: String,
        authToken: String,
        remoteRecordId: String,
        isShared: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val payload = JSONObject().put("is_shared_to_wa", isShared).toString()
            val request = Request.Builder()
                .url("$baseUrl/api/collections/gate_transactions/records/$remoteRecordId")
                .header("Authorization", authToken)
                .patch(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val bodyStr = response.body?.string().orEmpty()
                    throw IllegalStateException(
                        parsePocketBaseError(bodyStr, "Update status WA gagal (HTTP ${response.code})")
                    )
                }
            }
        }
    }

    suspend fun deleteGateTransaction(
        serverUrl: String,
        authToken: String,
        remoteRecordId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            // Soft-delete into Tempat Sampah (retains record & photos for 30 days so Admin can restore)
            val request = Request.Builder()
                .url("$baseUrl/api/transactions/$remoteRecordId/trash")
                .header("Authorization", authToken)
                .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                // 200 trashed, 404 already gone on server
                if (!response.isSuccessful && response.code != 404) {
                    val bodyStr = response.body?.string().orEmpty()
                    throw IllegalStateException(
                        parsePocketBaseError(bodyStr, "Hapus transaksi di server gagal (HTTP ${response.code})")
                    )
                }
            }
        }
    }

    suspend fun downloadPhotoToFile(
        photoUrl: String,
        authToken: String,
        targetFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val reqBuilder = Request.Builder().url(photoUrl).get()
            if (authToken.isNotBlank()) {
                reqBuilder.header("Authorization", authToken)
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@runCatching false
                val bytes = response.body?.bytes() ?: return@runCatching false
                targetFile.parentFile?.mkdirs()
                targetFile.writeBytes(bytes)
                targetFile.exists() && targetFile.length() > 0L
            }
        }.getOrDefault(false)
    }

    /**
     * Fetches all transactions (with their container items) belonging to the given operational shift.
     * Supports two-shift schedule (PAGI 08:00-20:00 and MALAM 20:00-08:00 across midnight rollover).
     */
    suspend fun fetchShiftTransactions(
        serverUrl: String,
        authToken: String,
        shiftDate: String,
        shiftType: String
    ): Result<List<RemoteGateTransaction>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val nextDate = addDaysToYmd(shiftDate, 1)
            val safeDate = shiftDate.replace("'", "")
            val safeNext = nextDate.replace("'", "")

            val pbFilter = if (shiftType == ShiftType.MALAM) {
                "(shift_date='$safeDate'||shift_date='$safeNext')&&shift_type='MALAM'&&deleted_at=''"
            } else {
                "shift_date='$safeDate'&&shift_type='PAGI'&&deleted_at=''"
            }

            val rawTxObjects = fetchAllPages(
                baseUrl = baseUrl,
                authToken = authToken,
                collection = "gate_transactions",
                filter = pbFilter,
                sort = "-created"
            )

            val matchedTx = rawTxObjects.mapNotNull { obj ->
                val remoteId = obj.optString("id", "").trim()
                if (remoteId.isBlank()) return@mapNotNull null

                val recDate = obj.optString("shift_date", shiftDate).trim()
                val recShiftType = obj.optString("shift_type", shiftType).trim().ifBlank { shiftType }
                val displayTime = obj.optString("display_time", "").trim()
                if (!belongsToShift(shiftDate, shiftType, recDate, recShiftType, displayTime)) {
                    return@mapNotNull null
                }

                val capturedAtMillis = parseIsoMillis(obj.optString("captured_at", ""))
                    ?: parseIsoMillis(obj.optString("created", ""))
                    ?: System.currentTimeMillis()
                val displayTimeMillis = parseDisplayTimeMillis(recDate, displayTime, capturedAtMillis)
                val truckPhotoName = obj.optString("truck_photo", "").trim()
                val truckPhotoUrl = if (truckPhotoName.isNotBlank()) {
                    "$baseUrl/api/files/gate_transactions/$remoteId/$truckPhotoName"
                } else {
                    ""
                }

                RemoteGateTransaction(
                    remoteId = remoteId,
                    clientTxId = obj.optString("client_tx_id", "").trim().ifBlank { "remote_$remoteId" },
                    shiftDate = recDate,
                    shiftType = recShiftType,
                    officerName = obj.optString("officer_name", "").trim().ifBlank { "Petugas Gerbang" },
                    licensePlate = obj.optString("license_plate", "").trim().uppercase().replace(Regex("\\s+"), ""),
                    direction = obj.optString("direction", DirectionType.IN).trim().ifBlank { DirectionType.IN },
                    capturedAtMillis = capturedAtMillis,
                    displayTimeMillis = displayTimeMillis,
                    displayTime = displayTime,
                    truckPhotoUrl = truckPhotoUrl,
                    rawOcrPlate = obj.optString("raw_ocr_plate", "").trim().ifBlank { null },
                    isSharedToWa = obj.optBoolean("is_shared_to_wa", false),
                    updatedBy = obj.optString("updated_by", "").trim().ifBlank { null },
                    containers = emptyList()
                )
            }

            if (matchedTx.isEmpty()) {
                return@runCatching emptyList()
            }

            val containersByTxId = mutableMapOf<String, MutableList<RemoteContainerItem>>()
            matchedTx.map { it.remoteId }.chunked(25).forEach { idChunk ->
                val chunkFilter = idChunk.joinToString("||") { id -> "transaction='${id.replace("'", "")}'" }
                val itemObjects = fetchAllPages(
                    baseUrl = baseUrl,
                    authToken = authToken,
                    collection = "container_items",
                    filter = chunkFilter,
                    sort = "sequence_order"
                )
                itemObjects.forEach { obj ->
                    val itemRemoteId = obj.optString("id", "").trim()
                    val txId = obj.optString("transaction", "").trim()
                    if (itemRemoteId.isBlank() || txId.isBlank()) return@forEach

                    val photoName = obj.optString("container_photo", "").trim()
                    val photoUrl = if (photoName.isNotBlank()) {
                        "$baseUrl/api/files/container_items/$itemRemoteId/$photoName"
                    } else {
                        ""
                    }
                    val item = RemoteContainerItem(
                        remoteId = itemRemoteId,
                        clientItemId = obj.optString("client_item_id", "").trim().ifBlank { "remote_item_$itemRemoteId" },
                        remoteTransactionId = txId,
                        sequenceOrder = obj.optInt("sequence_order", 1).coerceAtLeast(1),
                        containerNumber = obj.optString("container_number", "").trim().uppercase().replace(Regex("\\s+"), ""),
                        isoCode = obj.optString("iso_code", "").trim().uppercase().ifBlank { null },
                        sizeFeet = obj.optString("size_feet", ContainerSize.FT_40).trim().ifBlank { ContainerSize.FT_40 },
                        containerType = obj.optString("container_type", ContainerType.DRY).trim().uppercase().ifBlank { ContainerType.DRY },
                        loadStatus = obj.optString("load_status", LoadStatus.FL).trim().uppercase().ifBlank { LoadStatus.FL },
                        isIsoValid = obj.optBoolean("is_iso_valid", false),
                        containerPhotoUrl = photoUrl,
                        rawOcrContainer = obj.optString("raw_ocr_container", "").trim().ifBlank { null },
                        rawOcrIso = obj.optString("raw_ocr_iso", "").trim().ifBlank { null }
                    )
                    containersByTxId.getOrPut(txId) { mutableListOf() }.add(item)
                }
            }

            matchedTx.map { tx ->
                val items = containersByTxId[tx.remoteId]
                    ?.sortedBy { it.sequenceOrder }
                    .orEmpty()
                tx.copy(containers = items)
            }
        }
    }

    suspend fun fetchJadwalShift(
        serverUrl: String,
        authToken: String,
        weekOffset: Int = 0,
        officerName: String = "",
        forceRefresh: Boolean = false
    ): Result<JadwalShiftResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val params = buildList {
                add("geser=${weekOffset.coerceIn(-4, 4)}")
                if (officerName.isNotBlank()) {
                    add("nama=${URLEncoder.encode(officerName.trim(), "UTF-8")}")
                }
                if (forceRefresh) {
                    add("refresh=1")
                }
            }.joinToString("&")

            val request = Request.Builder()
                .url("$baseUrl/api/jadwal-shift?$params")
                .header("Authorization", authToken)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        parsePocketBaseError(body, "Gagal memuat jadwal shift (HTTP ${response.code})")
                    )
                }
                val json = JSONObject(body)
                fun parseEntry(obj: JSONObject?): JadwalEntry? {
                    if (obj == null) return null
                    val tanggal = obj.optString("tanggal", "").trim()
                    if (tanggal.isBlank()) return null
                    return JadwalEntry(
                        tanggal = tanggal,
                        nama = obj.optString("nama", "").trim(),
                        status = obj.optString("status", "off").trim().lowercase(),
                        shiftType = obj.optString("shiftType", "OFF").trim().uppercase(),
                        label = obj.optString("label", "OFF / Libur").trim(),
                        jam = obj.optString("jam", "-").trim()
                    )
                }

                fun parseList(arrName: String): List<JadwalEntry> {
                    val arr = json.optJSONArray(arrName) ?: return emptyList()
                    return buildList {
                        for (i in 0 until arr.length()) {
                            parseEntry(arr.optJSONObject(i))?.let { add(it) }
                        }
                    }
                }

                fun parseStringList(arrName: String, parent: JSONObject = json): List<String> {
                    val arr = parent.optJSONArray(arrName) ?: return emptyList()
                    return buildList {
                        for (i in 0 until arr.length()) {
                            val s = arr.optString(i, "").trim()
                            if (s.isNotBlank()) add(s)
                        }
                    }
                }

                val permObj = json.optJSONObject("scanPermission")
                val scanPerm = if (permObj != null) {
                    RemoteScanPermission(
                        canScan = permObj.optBoolean("canScan", true),
                        reasonCode = permObj.optString("reasonCode", "ON_SHIFT"),
                        isGraceAllowed = permObj.optBoolean("isGraceAllowed", false),
                        isAdminBypass = permObj.optBoolean("isAdminBypass", false),
                        currentShiftDate = permObj.optString("currentShiftDate", ""),
                        currentShiftType = permObj.optString("currentShiftType", ""),
                        graceLabel = permObj.optString("graceLabel", ""),
                        scheduledOfficers = parseStringList("scheduledOfficers", permObj),
                        message = permObj.optString("message", "")
                    )
                } else {
                    null
                }

                JadwalShiftResponse(
                    source = json.optString("source", "jadwalbsi.rilah.site"),
                    weekOffset = json.optInt("weekOffset", weekOffset),
                    weekStart = json.optString("weekStart", ""),
                    weekEnd = json.optString("weekEnd", ""),
                    today = json.optString("today", ""),
                    activeShiftDate = json.optString("activeShiftDate", ""),
                    currentShiftType = json.optString("currentShiftType", ""),
                    userRole = json.optString("userRole", ""),
                    isMatchedInSchedule = json.optBoolean("isMatchedInSchedule", true),
                    matchedName = json.optString("matchedName", officerName.ifBlank { "Petugas" }),
                    todayEntry = parseEntry(json.optJSONObject("todayEntry")),
                    activeEntry = parseEntry(json.optJSONObject("activeEntry")),
                    activeShiftOfficers = parseStringList("activeShiftOfficers"),
                    scanPermission = scanPerm,
                    myWeek = parseList("myWeek"),
                    allWeek = parseList("allWeek")
                )
            }
        }
    }

    private fun fetchAllPages(
        baseUrl: String,
        authToken: String,
        collection: String,
        filter: String,
        sort: String
    ): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        var page = 1
        val encodedFilter = URLEncoder.encode(filter, "UTF-8")
        val encodedSort = URLEncoder.encode(sort, "UTF-8")

        while (page <= 10) {
            val url = "$baseUrl/api/collections/$collection/records?page=$page&perPage=200&filter=$encodedFilter&sort=$encodedSort"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", authToken)
                .get()
                .build()

            val pageJson = client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        parsePocketBaseError(body, "Gagal memuat $collection (HTTP ${response.code})")
                    )
                }
                JSONObject(body)
            }

            val items = pageJson.optJSONArray("items")
            if (items != null) {
                for (i in 0 until items.length()) {
                    result.add(items.getJSONObject(i))
                }
            }
            val totalPages = pageJson.optInt("totalPages", 1)
            if (page >= totalPages) break
            page++
        }
        return result
    }

    private fun findRecordIdByClientId(
        baseUrl: String,
        authToken: String,
        collection: String,
        field: String,
        value: String
    ): String? {
        val escaped = value.replace("'", "\\'")
        val filter = URLEncoder.encode("$field='$escaped'", "UTF-8")
        val request = Request.Builder()
            .url("$baseUrl/api/collections/$collection/records?filter=$filter&perPage=1")
            .header("Authorization", authToken)
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val items = JSONObject(body).optJSONArray("items") ?: return null
                if (items.length() > 0) items.getJSONObject(0).optString("id", "").ifBlank { null } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parsePocketBaseError(body: String, fallback: String): String {
        return try {
            val json = JSONObject(body)
            json.optString("message", fallback).ifBlank { fallback }
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        fun isRemotePhotoUrl(path: String?): Boolean {
            if (path.isNullOrBlank()) return false
            return path.startsWith("http://", ignoreCase = true) ||
                path.startsWith("https://", ignoreCase = true)
        }

        fun formatIso8601(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            sdf.timeZone = TimeZone.getDefault()
            return sdf.format(Date(millis))
        }

        fun formatDisplayTime(millis: Long): String {
            val sdf = SimpleDateFormat("HH:mm", Locale.US)
            return sdf.format(Date(millis))
        }

        fun belongsToShift(
            targetShiftDate: String,
            targetShiftType: String,
            recShiftDate: String,
            recShiftType: String,
            displayTime: String
        ): Boolean {
            if (targetShiftType == ShiftType.PAGI) {
                return recShiftDate == targetShiftDate && recShiftType == ShiftType.PAGI
            }
            if (recShiftType != ShiftType.MALAM) return false
            val nextDate = addDaysToYmd(targetShiftDate, 1)
            val dispHour = displayTime.split(":").firstOrNull()?.toIntOrNull() ?: -1
            return when (recShiftDate) {
                targetShiftDate -> dispHour !in 0..7
                nextDate -> dispHour in 0..7
                else -> false
            }
        }

        fun parseDisplayTimeMillis(
            shiftDate: String,
            displayTime: String,
            fallbackMillis: Long
        ): Long {
            val dateParts = shiftDate.split("-")
            val timeParts = displayTime.split(":")
            if (dateParts.size != 3 || timeParts.size < 2) return fallbackMillis
            val year = dateParts[0].toIntOrNull() ?: return fallbackMillis
            val month = dateParts[1].toIntOrNull() ?: return fallbackMillis
            val day = dateParts[2].toIntOrNull() ?: return fallbackMillis
            val hour = timeParts[0].toIntOrNull() ?: return fallbackMillis
            val minute = timeParts[1].toIntOrNull() ?: return fallbackMillis
            if (hour !in 0..23 || minute !in 0..59) return fallbackMillis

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

        fun parseIsoMillis(raw: String?): Long? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return null
            val normalized = trimmed.replace(' ', 'T')
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        if (pattern.endsWith("'Z'")) {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                    }.parse(normalized)?.time
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return null
        }

        private fun addDaysToYmd(ymd: String, deltaDays: Int): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = runCatching { sdf.parse(ymd) }.getOrNull() ?: return ymd
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, deltaDays)
            }
            return sdf.format(cal.time)
        }
    }
}
