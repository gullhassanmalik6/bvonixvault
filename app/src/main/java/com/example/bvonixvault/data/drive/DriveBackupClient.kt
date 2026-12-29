package com.example.bvonixvault.data.drive

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrl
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
 * Only the foreground Activity can resolve consent. Workers must pause instead.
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
    fun authorize(activity: Context = appContext): DriveAuthResult {
        playServicesMessage()?.let { return DriveAuthResult.Failed(it) }
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_APPDATA)))
                .build()
            val result = Tasks.await((if (activity is Activity) Identity.getAuthorizationClient(activity) else Identity.getAuthorizationClient(appContext)).authorize(request))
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

    fun accountId(token: String): String {
        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/about?fields=user(permissionId)")
            .header("Authorization", "Bearer $token").build()
        return http.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("Reconnect Google Drive.")
            JSONObject(it.body!!.string()).getJSONObject("user").getString("permissionId").also { id ->
                require(id.isNotBlank())
            }
        }
    }

    /** Drive resumable session. Keep session URLs and bearer tokens out of persistent storage. */
    fun upload(token: String, name: String, source: File, active: () -> Boolean = { true }): DriveBackupFile {
        val metadata = JSONObject().put("name", name)
            .put("parents", org.json.JSONArray().put("appDataFolder"))
        val request = Request.Builder()
            .url("$UPLOAD_URL?uploadType=resumable&fields=id,name,size,modifiedTime,sha256Checksum")
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", "application/octet-stream")
            .header("X-Upload-Content-Length", source.length().toString())
            .post(metadata.toString().toRequestBody("application/json".toMediaType())).build()
        val location = http.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("Drive did not start the upload (${it.code}).")
            checkNotNull(it.header("Location")).toHttpUrl()
        }
        check(location.isHttps && (location.host == "googleapis.com" || location.host.endsWith(".googleapis.com")))
        val client = http.newBuilder().followRedirects(false).build()
        val length = source.length()
        val buffer = ByteArray(4 * 1024 * 1024)
        val digest = MessageDigest.getInstance("SHA-256")
        source.inputStream().use { file ->
            var offset = 0L
            while (offset < length) {
                if (!active()) throw IOException("Backup cancelled.")
                val count = minOf(buffer.size.toLong(), length - offset).toInt()
                java.io.DataInputStream(file).readFully(buffer, 0, count)
                digest.update(buffer, 0, count)
                val end = offset + count - 1
                val put = Request.Builder().url(location)
                    .header("Content-Range", "bytes $offset-$end/$length")
                    .put(buffer.toRequestBody("application/octet-stream".toMediaType(), 0, count)).build()
                client.newCall(put).execute().use { response ->
                    if (response.code == 308) {
                        if (response.header("Range") != "bytes=0-$end") throw IOException("Incomplete upload.")
                    } else {
                        if (!response.isSuccessful || end + 1 != length) throw IOException("Upload failed (${response.code}).")
                        val result = JSONObject(response.body!!.string())
                        val remote = parseFile(result)
                        val expected = digest.digest().joinToString("") { "%02x".format(it) }
                        if (remote.sizeBytes != length || result.optString("sha256Checksum") != expected) {
                            throw IOException("Drive upload could not be verified. Keep your local files.")
                        }
                        return remote
                    }
                }
                offset += count
            }
        }
        throw IOException("Drive did not confirm the upload.")
    }

    fun list(accessToken: String): List<DriveBackupFile> = buildList {
        var page: String? = null
        do {
            val url = FILES_URL.toHttpUrl().newBuilder()
                .addQueryParameter("spaces", "appDataFolder")
                .addQueryParameter("fields", "nextPageToken,files(id,name,size,modifiedTime)")
                .addQueryParameter("orderBy", "modifiedTime desc")
                .addQueryParameter("pageSize", "100")
                .addQueryParameter("q", "trashed = false and name contains '.svbackup'")
            page?.let { url.addQueryParameter("pageToken", it) }
            val request = Request.Builder().url(url.build()).header("Authorization", "Bearer $accessToken").build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Drive listing failed (${response.code}).")
                val json = JSONObject(response.body!!.string())
                val files = json.getJSONArray("files")
                for (i in 0 until files.length()) add(parseFile(files.getJSONObject(i)))
                page = json.optString("nextPageToken").ifBlank { null }
            }
        } while (page != null)
    }

    fun download(accessToken: String, file: DriveBackupFile, output: File) {
        val request = Request.Builder().url("$FILES_URL/${file.id}?alt=media")
            .header("Authorization", "Bearer $accessToken").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download failed (${response.code}).")
            val size = output.outputStream().use { response.body!!.byteStream().copyTo(it) }
            if (size == 0L || size != file.sizeBytes) throw IOException("Incomplete download.")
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
