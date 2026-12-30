package com.containergate.ocr.data.remote

import com.containergate.ocr.data.local.ContainerItemEntity
import com.containergate.ocr.data.local.GateTransactionEntity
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
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class LoginResult(
    val token: String,
    val email: String,
    val name: String,
    val role: String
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

            val request = Request.Builder()
                .url("$baseUrl/api/collections/users/auth-with-password")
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
                    email = record.optString("email", email.trim()),
                    name = record.optString("name", "").ifBlank { email.substringBefore("@") },
                    role = record.optString("role", "officer").ifBlank { "officer" }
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

        val photoFile = File(tx.truckPhotoPath)
        if (photoFile.exists() && photoFile.length() > 0) {
            multipart.addFormDataPart(
                "truck_photo",
                photoFile.name,
                photoFile.asRequestBody("image/jpeg".toMediaType())
            )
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

        val photoFile = File(item.containerPhotoPath)
        if (photoFile.exists() && photoFile.length() > 0) {
            multipart.addFormDataPart(
                "container_photo",
                photoFile.name,
                photoFile.asRequestBody("image/jpeg".toMediaType())
            )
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

    suspend fun deleteGateTransaction(
        serverUrl: String,
        authToken: String,
        remoteRecordId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val request = Request.Builder()
                .url("$baseUrl/api/collections/gate_transactions/records/$remoteRecordId")
                .header("Authorization", authToken)
                .delete()
                .build()

            client.newCall(request).execute().use { response ->
                // 204/200 deleted, 404 already gone on server
                if (!response.isSuccessful && response.code != 404) {
                    val bodyStr = response.body?.string().orEmpty()
                    throw IllegalStateException(
                        parsePocketBaseError(bodyStr, "Hapus transaksi di server gagal (HTTP ${response.code})")
                    )
                }
            }
        }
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
        fun formatIso8601(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            sdf.timeZone = TimeZone.getDefault()
            return sdf.format(Date(millis))
        }

        fun formatDisplayTime(millis: Long): String {
            val sdf = SimpleDateFormat("HH:mm", Locale.US)
            return sdf.format(Date(millis))
        }
    }
}
