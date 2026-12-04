package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.auth.GoogleAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class AdminPushBackendStatus(
    val connected: Boolean,
    val isAdmin: Boolean,
    val region: String = "asia-south1",
    val actor: String = "",
    val role: String = "",
    val activeTokenCount: Int = 0,
    val registeredUsersCount: Int = 0,
    val errorCode: String = "",
    val errorMessage: String = ""
)

data class AdminPushRequest(
    val title: String,
    val body: String,
    val type: String = PushNotificationManager.TYPE_GENERAL,
    val imageUrl: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val actionUrl: String = "",
    val updateMode: String = "FLEXIBLE",
    val version: String = "",
    val inboxOnly: Boolean = false
)

data class AdminPushDispatchResult(
    val ok: Boolean,
    val notificationId: String = "",
    val status: String = "",
    val fcmSent: Boolean = false,
    val totalRecipients: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val topicDelivered: Boolean = false,
    val prunedInvalidTokens: Int = 0,
    val fcmError: String = "",
    val errorCode: String = "",
    val errorMessage: String = ""
)

data class LocalDeviceFcmStatus(
    val firebaseInitialized: Boolean,
    val permissionGranted: Boolean,
    val tokenPreview: String,
    val hasToken: Boolean
)

/**
 * Authenticated Android client for Doctor List BD Cloud Functions v2 Admin Push Notification endpoints.
 *
 * Security invariants:
 * - Zero hardcoded service account credentials or secrets.
 * - Every request authenticates with the signed-in user's live Firebase ID Token (Bearer).
 * - Server-side Cloud Functions v2 enforces Admin claims / `/admins/{uid}` / active `/subAdmins/{uid}`.
 * - Never reports fake push success: reports real `totalRecipients`, `successCount`, `failureCount`, and `topicDelivered`.
 */
object AdminPushSenderService {
    private const val TAG = "AdminPushSender"
    private const val FUNCTIONS_BASE_URL = "https://asia-south1-octor-aad88.cloudfunctions.net"
    private const val RTDB_ROOT = "https://octor-aad88-default-rtdb.europe-west1.firebasedatabase.app"

    private const val CHECK_ENDPOINT = "$FUNCTIONS_BASE_URL/checkNotificationBackend"
    private const val SEND_ENDPOINT = "$FUNCTIONS_BASE_URL/sendNotificationCallable"

    suspend fun inspectLocalDeviceFcm(context: Context): LocalDeviceFcmStatus = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val initialized = runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)
        val permGranted = PushNotificationManager.hasNotificationPermission(appCtx)
        val token = if (initialized) {
            runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull().orEmpty().trim()
        } else ""
        val preview = if (token.length >= 16) "${token.take(10)}...${token.takeLast(6)}" else ""
        LocalDeviceFcmStatus(
            firebaseInitialized = initialized,
            permissionGranted = permGranted,
            tokenPreview = preview,
            hasToken = token.length >= 20
        )
    }

    suspend fun checkBackendConnection(): AdminPushBackendStatus = withContext(Dispatchers.IO) {
        val idToken = GoogleAuthManager.getIdToken(false)
        if (idToken.isNullOrBlank()) {
            return@withContext AdminPushBackendStatus(
                connected = false,
                isAdmin = false,
                errorCode = "UNAUTHENTICATED",
                errorMessage = "Please sign in with an Admin account first."
            )
        }

        var response = postCallable(CHECK_ENDPOINT, JSONObject(), idToken)
        if (response.httpCode == 401 || response.errorStatus == "UNAUTHENTICATED") {
            val refreshed = GoogleAuthManager.getIdToken(true)
            if (!refreshed.isNullOrBlank()) {
                response = postCallable(CHECK_ENDPOINT, JSONObject(), refreshed)
            }
        }

        if (response.ok && response.result != null) {
            val r = response.result
            return@withContext AdminPushBackendStatus(
                connected = true,
                isAdmin = true,
                region = r.optString("region", "asia-south1"),
                actor = r.optString("actor", ""),
                role = r.optString("role", "ADMIN"),
                activeTokenCount = r.optInt("activeTokenCount", 0),
                registeredUsersCount = r.optInt("registeredUsersCount", 0)
            )
        }

        val isPermissionDenied = response.httpCode == 403 || response.errorStatus == "PERMISSION_DENIED"
        val isUnauthenticated = response.httpCode == 401 || response.errorStatus == "UNAUTHENTICATED"
        AdminPushBackendStatus(
            connected = isPermissionDenied,
            isAdmin = false,
            errorCode = when {
                isPermissionDenied -> "PERMISSION_DENIED"
                isUnauthenticated -> "UNAUTHENTICATED"
                response.httpCode == 404 -> "NOT_DEPLOYED"
                else -> response.errorStatus.ifBlank { "UNAVAILABLE" }
            },
            errorMessage = response.errorMessage.ifBlank {
                if (response.httpCode == 404) {
                    "Cloud Functions v2 (asia-south1) is not deployed yet. Run: firebase deploy --only functions"
                } else {
                    "Could not reach push notification backend."
                }
            }
        )
    }

    suspend fun sendPushNotification(request: AdminPushRequest): AdminPushDispatchResult = withContext(Dispatchers.IO) {
        val validationError = validateRequest(request)
        if (validationError != null) {
            return@withContext AdminPushDispatchResult(
                ok = false,
                errorCode = "INVALID_ARGUMENT",
                errorMessage = validationError
            )
        }

        val idToken = GoogleAuthManager.getIdToken(false)
        if (idToken.isNullOrBlank()) {
            return@withContext AdminPushDispatchResult(
                ok = false,
                errorCode = "UNAUTHENTICATED",
                errorMessage = "Please sign in with an authorized Admin account."
            )
        }

        val cleanType = PushNotificationManager.normalizeType(request.type)
        val dataObj = JSONObject().apply {
            put("title", request.title.trim())
            put("body", request.body.trim())
            put("type", cleanType)
            put("recipientMode", "ALL")
            put("inboxOnly", request.inboxOnly)
            val safeImg = PushNotificationManager.sanitizeHttpUrl(request.imageUrl)
            if (safeImg.isNotBlank()) put("imageUrl", safeImg)
            if (cleanType == PushNotificationManager.TYPE_NEW_DOCTOR) {
                put("doctorId", request.doctorId.trim())
                if (request.doctorName.isNotBlank()) {
                    put("selectedDoctorName", request.doctorName.trim())
                }
            } else if (cleanType == PushNotificationManager.TYPE_APP_UPDATE) {
                val safeAction = PushNotificationManager.sanitizeActionUrl(request.actionUrl)
                if (safeAction.isNotBlank()) put("actionUrl", safeAction)
                put("updateMode", request.updateMode.trim().uppercase().ifBlank { "FLEXIBLE" })
                if (request.version.isNotBlank()) put("version", request.version.trim().take(40))
            }
        }

        var response = postCallable(SEND_ENDPOINT, dataObj, idToken)
        if (response.httpCode == 401 || response.errorStatus == "UNAUTHENTICATED") {
            val refreshed = GoogleAuthManager.getIdToken(true)
            if (!refreshed.isNullOrBlank()) {
                response = postCallable(SEND_ENDPOINT, dataObj, refreshed)
            }
        }

        if (response.ok && response.result != null) {
            val r = response.result
            return@withContext AdminPushDispatchResult(
                ok = r.optBoolean("ok", true),
                notificationId = r.optString("notificationId", ""),
                status = r.optString("status", "INBOX_ONLY"),
                fcmSent = r.optBoolean("fcmSent", false),
                totalRecipients = r.optInt("totalRecipients", 0),
                successCount = r.optInt("successCount", 0),
                failureCount = r.optInt("failureCount", 0),
                topicDelivered = r.optBoolean("topicDelivered", false),
                prunedInvalidTokens = r.optInt("prunedInvalidTokens", 0),
                fcmError = r.optString("fcmError", "")
            )
        }

        val errCode = when {
            response.httpCode == 403 || response.errorStatus == "PERMISSION_DENIED" -> "PERMISSION_DENIED"
            response.httpCode == 401 || response.errorStatus == "UNAUTHENTICATED" -> "UNAUTHENTICATED"
            response.httpCode == 404 -> "NOT_DEPLOYED"
            else -> response.errorStatus.ifBlank { "BACKEND_UNAVAILABLE" }
        }
        AdminPushDispatchResult(
            ok = false,
            errorCode = errCode,
            errorMessage = response.errorMessage.ifBlank {
                "Push notification backend could not be reached. Deploy Cloud Functions v2 or use Inbox Only."
            }
        )
    }

    /**
     * Explicit Inbox-Only fallback saving directly to Firebase RTDB when Cloud Functions v2 is offline.
     * Enforced by RTDB security rules (`database.rules.json`); NEVER reports FCM push delivery as true.
     */
    suspend fun saveInboxOnlyNotification(request: AdminPushRequest): AdminPushDispatchResult = withContext(Dispatchers.IO) {
        val validationError = validateRequest(request)
        if (validationError != null) {
            return@withContext AdminPushDispatchResult(
                ok = false,
                errorCode = "INVALID_ARGUMENT",
                errorMessage = validationError
            )
        }

        val idToken = GoogleAuthManager.getIdToken(true)
        if (idToken.isNullOrBlank()) {
            return@withContext AdminPushDispatchResult(
                ok = false,
                errorCode = "UNAUTHENTICATED",
                errorMessage = "Please sign in with an authorized Admin account."
            )
        }

        val cleanType = PushNotificationManager.normalizeType(request.type)
        val safeImg = PushNotificationManager.sanitizeHttpUrl(request.imageUrl)
        val safeAction = PushNotificationManager.sanitizeActionUrl(request.actionUrl)
        val notifId = "ntf_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val now = System.currentTimeMillis()
        val actor = GoogleAuthManager.currentUser.value?.email?.ifBlank {
            GoogleAuthManager.currentUser.value?.uid.orEmpty()
        }.orEmpty()

        val record = JSONObject().apply {
            put("notificationId", notifId)
            put("title", request.title.trim())
            put("titleBn", request.title.trim())
            put("titleEn", request.title.trim())
            put("body", request.body.trim())
            put("message", request.body.trim())
            put("messageBn", request.body.trim())
            put("messageEn", request.body.trim())
            put("type", cleanType)
            put("messageType", cleanType)
            put("recipient", "ALL_APP_USERS")
            put("recipientMode", "ALL")
            put("recipientType", "all_users")
            put("targetRole", "ALL")
            put("imageUrl", safeImg)
            put("actionUrl", if (cleanType == PushNotificationManager.TYPE_APP_UPDATE) safeAction else "")
            put("doctorId", if (cleanType == PushNotificationManager.TYPE_NEW_DOCTOR) request.doctorId.trim() else "")
            put("selectedDoctorId", if (cleanType == PushNotificationManager.TYPE_NEW_DOCTOR) request.doctorId.trim() else "")
            put("selectedDoctorName", if (cleanType == PushNotificationManager.TYPE_NEW_DOCTOR) request.doctorName.trim() else "")
            put("updateMode", if (cleanType == PushNotificationManager.TYPE_APP_UPDATE) request.updateMode.trim().uppercase().ifBlank { "FLEXIBLE" } else "")
            put("version", if (cleanType == PushNotificationManager.TYPE_APP_UPDATE) request.version.trim().take(40) else "")
            put("deepLink", when (cleanType) {
                PushNotificationManager.TYPE_NEW_DOCTOR -> "doctorlistbd://doctor/${request.doctorId.trim()}"
                PushNotificationManager.TYPE_APP_UPDATE -> safeAction
                else -> ""
            })
            put("createdAt", now)
            put("updatedAt", now)
            put("createdBy", actor)
            put("status", "INBOX_ONLY")
            put("totalRecipients", 0)
            put("successCount", 0)
            put("failureCount", 0)
            put("topicDelivered", false)
            put("fcmError", "Saved in Inbox Only mode (no FCM push sent).")
        }

        val encodedAuth = URLEncoder.encode(idToken, "UTF-8")
        val primary = putRtdbJson("$RTDB_ROOT/notifications/$notifId.json?auth=$encodedAuth", record.toString())
        val mirror = putRtdbJson("$RTDB_ROOT/directory/notifications/$notifId.json?auth=$encodedAuth", record.toString())

        if (primary.first && mirror.first) {
            AdminPushDispatchResult(
                ok = true,
                notificationId = notifId,
                status = "INBOX_ONLY",
                fcmSent = false,
                totalRecipients = 0,
                successCount = 0,
                failureCount = 0,
                topicDelivered = false
            )
        } else {
            val code = if (primary.second == 401 || primary.second == 403 || mirror.second == 401 || mirror.second == 403) {
                "PERMISSION_DENIED"
            } else {
                "RTDB_WRITE_FAILED"
            }
            AdminPushDispatchResult(
                ok = false,
                errorCode = code,
                errorMessage = if (code == "PERMISSION_DENIED") {
                    "Admin permission denied by Firebase Database rules. Sign in with your Admin account."
                } else {
                    "Failed to save notification to Firebase Realtime Database."
                }
            )
        }
    }

    private fun validateRequest(request: AdminPushRequest): String? {
        val title = request.title.trim()
        val body = request.body.trim()
        if (title.length < 2 || title.length > 160) {
            return "Title must be between 2 and 160 characters."
        }
        if (body.length < 2 || body.length > 1200) {
            return "Message body must be between 2 and 1200 characters."
        }
        if (request.imageUrl.trim().isNotBlank() &&
            PushNotificationManager.sanitizeHttpUrl(request.imageUrl).isBlank()
        ) {
            return "Banner Image URL must start with https:// or http://."
        }
        val cleanType = PushNotificationManager.normalizeType(request.type)
        if (cleanType == PushNotificationManager.TYPE_NEW_DOCTOR && request.doctorId.trim().isBlank()) {
            return "Please select a doctor for New Doctor Alert."
        }
        if (cleanType == PushNotificationManager.TYPE_APP_UPDATE &&
            request.actionUrl.trim().isNotBlank() &&
            PushNotificationManager.sanitizeActionUrl(request.actionUrl).isBlank()
        ) {
            return "Update URL must start with https://, http://, or market://."
        }
        return null
    }

    private data class CallableHttpResponse(
        val ok: Boolean,
        val httpCode: Int,
        val result: JSONObject? = null,
        val errorStatus: String = "",
        val errorMessage: String = ""
    )

    private fun postCallable(urlString: String, dataObj: JSONObject, idToken: String): CallableHttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            val wrapper = JSONObject().apply { put("data", dataObj) }
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer $idToken")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(wrapper.toString()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val parsed = runCatching { JSONObject(raw) }.getOrNull()

            if (code in 200..299 && parsed != null) {
                val errObj = parsed.optJSONObject("error")
                if (errObj != null) {
                    CallableHttpResponse(
                        ok = false,
                        httpCode = code,
                        errorStatus = errObj.optString("status", "INTERNAL"),
                        errorMessage = errObj.optString("message", "Server rejected request.")
                    )
                } else {
                    val resultObj = parsed.optJSONObject("result") ?: parsed.optJSONObject("data") ?: parsed
                    CallableHttpResponse(ok = true, httpCode = code, result = resultObj)
                }
            } else {
                val errObj = parsed?.optJSONObject("error")
                CallableHttpResponse(
                    ok = false,
                    httpCode = code,
                    errorStatus = errObj?.optString("status", "").orEmpty(),
                    errorMessage = errObj?.optString("message", "").orEmpty()
                        .ifBlank { parsed?.optString("error", "").orEmpty() }
                        .ifBlank { "HTTP $code from push backend." }
                )
            }
        } catch (ioe: IOException) {
            Log.w(TAG, "Callable network failure ($urlString): ${ioe.message}")
            CallableHttpResponse(
                ok = false,
                httpCode = 0,
                errorStatus = "NETWORK_ERROR",
                errorMessage = "Unable to connect to push backend. Check internet or deploy Cloud Functions v2."
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected callable failure ($urlString)", t)
            CallableHttpResponse(
                ok = false,
                httpCode = 0,
                errorStatus = "INTERNAL",
                errorMessage = t.localizedMessage ?: "Unexpected error calling push backend."
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun putRtdbJson(urlString: String, body: String): Pair<Boolean, Int> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 8_000
                readTimeout = 8_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            (code in 200..299) to code
        } catch (t: Throwable) {
            Log.w(TAG, "RTDB write error: ${t.message}")
            false to 0
        } finally {
            conn?.disconnect()
        }
    }
}
