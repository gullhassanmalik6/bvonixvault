package com.example.bvonixvault.data.drive

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** A backup file that lives in this app's private Drive folder. */
data class DriveBackupFile(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedTime: String?,
)

sealed interface DriveAuthResult {
    data class Ready(val accessToken: String) : DriveAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Failed(val message: String) : DriveAuthResult
}

/**
 * Optional Google Drive backups. Only encrypted `.svbackup` bytes are uploaded, into the app's
 * private Drive app-data folder (`drive.appdata`). Google never sees the passphrase. The vault
 * still works fully without Drive.
 *
 * Authorization must be started with an [Activity] so Google can show the account / permission UI.
 */
@Singleton
class DriveBackupClient @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun playServicesMessage(): String? {
        val code = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
        if (code == ConnectionResult.SUCCESS) return null
        return GoogleApiAvailability.getInstance().getErrorString(code)
            ?: "Google Play services are missing or need an update."
    }

    /**
     * Asks Google for access to this app's Drive app-data folder.
     * Pass the visible [Activity] so the account picker / permission screen can open.
     */
    fun authorize(activity: Activity): DriveAuthResult {
        playServicesMessage()?.let { return DriveAuthResult.Failed(it) }
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_APPDATA)))
                .build()
            val result = Tasks.await(Identity.getAuthorizationClient(activity).authorize(request))
            when {
                result.hasResolution() -> {
                    val intent = result.pendingIntent
                        ?: return DriveAuthResult.Failed("Google Drive could not open the permission screen.")
                    DriveAuthResult.NeedsConsent(intent)
                }
                result.accessToken.isNullOrBlank() ->
                    DriveAuthResult.Failed("Google Drive did not return an access token.")
                else -> DriveAuthResult.Ready(result.accessToken!!)
            }
        } catch (exception: Exception) {
            Log.e(TAG, "Drive authorize failed", exception)
            DriveAuthResult.Failed(humanMessage(exception))
        }
    }

    /** Reads the access token after the user finished Google's permission screen. */
    fun tokenFromConsent(activity: Activity, data: Intent?): DriveAuthResult = try {
        val result = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            DriveAuthResult.Failed("Google Drive access was not granted.")
        } else {
            DriveAuthResult.Ready(token)
        }
    } catch (exception: Exception) {
        Log.e(TAG, "Drive consent result failed", exception)
        DriveAuthResult.Failed(humanMessage(exception))
    }

    fun upload(accessToken: String, fileName: String, bytes: ByteArray): DriveBackupFile {
        val metadata = JSONObject()
            .put("name", fileName)
            .put("parents", org.json.JSONArray().put("appDataFolder"))
            .toString()
        val boundary = "secure_vault_" + System.currentTimeMillis()
        val preamble = (
            "--$boundary\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                "$metadata\r\n" +
                "--$boundary\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        val epilogue = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val bodyBytes = ByteArray(preamble.size + bytes.size + epilogue.size)
        System.arraycopy(preamble, 0, bodyBytes, 0, preamble.size)
        System.arraycopy(bytes, 0, bodyBytes, preamble.size, bytes.size)
        System.arraycopy(epilogue, 0, bodyBytes, preamble.size + bytes.size, epilogue.size)
        val request = Request.Builder()
            .url("$UPLOAD_URL?uploadType=multipart&fields=id,name,size,modifiedTime")
            .header("Authorization", "Bearer $accessToken")
            .post(bodyBytes.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()
        try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException(driveError(text) ?: "Upload failed (${response.code})")
                }
                return parseFile(JSONObject(text))
            }
        } finally {
            bodyBytes.fill(0)
        }
    }

    fun list(accessToken: String): List<DriveBackupFile> {
        val url = "$FILES_URL?spaces=appDataFolder&fields=files(id,name,size,modifiedTime)" +
            "&orderBy=modifiedTime desc&pageSize=50" +
            "&q=${java.net.URLEncoder.encode("name contains '.svbackup'", Charsets.UTF_8.name())}"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(driveError(text) ?: "Listing failed (${response.code})")
            }
            val files = JSONObject(text).optJSONArray("files") ?: return emptyList()
            return buildList {
                for (i in 0 until files.length()) {
                    add(parseFile(files.getJSONObject(i)))
                }
            }
        }
    }

    fun download(accessToken: String, fileId: String): ByteArray {
        val request = Request.Builder()
            .url("$FILES_URL/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val text = response.body?.string().orEmpty()
                throw IllegalStateException(driveError(text) ?: "Download failed (${response.code})")
            }
            return response.body?.bytes() ?: throw IllegalStateException("The Drive file was empty.")
        }
    }

    fun delete(accessToken: String, fileId: String) {
        val request = Request.Builder()
            .url("$FILES_URL/$fileId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 404) {
                val text = response.body?.string().orEmpty()
                throw IllegalStateException(driveError(text) ?: "Delete failed (${response.code})")
            }
        }
    }

    private fun humanMessage(exception: Exception): String {
        val api = exception as? ApiException
            ?: (exception.cause as? ApiException)
        val status = api?.statusCode
        val raw = (api?.message ?: exception.message).orEmpty()
        val lower = raw.lowercase()
        return when {
            status == 10 || lower.contains("developer_error") || lower.contains("unregistered_on_api_console") ->
                "Google Drive is not set up for this app build yet. In Google Cloud Console create an " +
                    "Android OAuth client for package com.gullhassanmalik.bvonixvault with this app's " +
                    "signing SHA-1, enable the Drive API, and add the drive.appdata scope. " +
                    "Then try Connect again."
            status == 7 || lower.contains("network") || lower.contains("unavailable") ->
                "No internet connection. Turn on Wi‑Fi or mobile data and try again."
            status == 12501 || lower.contains("canceled") || lower.contains("cancelled") ->
                "Google Drive permission was cancelled."
            status == 16 || lower.contains("sign_in") ->
                "Sign in to a Google account on this phone, then try again."
            raw.isNotBlank() -> "Google Drive could not connect: $raw"
            else -> "Google Drive could not be opened. Check Google Play services and try again."
        }
    }

    private fun parseFile(json: JSONObject) = DriveBackupFile(
        id = json.getString("id"),
        name = json.optString("name"),
        sizeBytes = json.optString("size").toLongOrNull() ?: 0L,
        modifiedTime = json.optString("modifiedTime").ifBlank { null },
    )

    private fun driveError(body: String): String? = runCatching {
        JSONObject(body).getJSONObject("error").optString("message").ifBlank { null }
    }.getOrNull()

    companion object {
        const val SCOPE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val TAG = "DriveBackup"
    }
}
