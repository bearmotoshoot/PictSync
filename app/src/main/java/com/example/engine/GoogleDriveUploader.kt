package com.example.engine

import android.accounts.Account
import android.accounts.AccountManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.model.DriveFileItem
import com.example.model.DriveFolderOption
import com.example.model.DriveStorageQuota
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed interface DriveApiResult<out T> {
    data class Success<T>(val data: T) : DriveApiResult<T>
    data class NetworkError(val message: String) : DriveApiResult<Nothing>
    data class AuthError(val message: String) : DriveApiResult<Nothing>
    data class ApiError(val message: String) : DriveApiResult<Nothing>
}

class DriveUploadException(
    val httpCode: Int?,
    val isRetryable: Boolean,
    override val message: String,
    cause: Throwable? = null
) : IOException(message, cause)

class GoogleDriveUploader(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun isWifiConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
        } catch (_: Exception) {
            false
        }
    }

    fun getSignInIntent(): Intent {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope("https://www.googleapis.com/auth/drive.file"))
            .build()
        val googleSignInClient = GoogleSignIn.getClient(context, gso)
        return googleSignInClient.signInIntent
    }

    fun handleSignInResult(data: Intent?): String? {
        if (data == null) return null
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
            account?.email
        } catch (_: Exception) {
            null
        }
    }

    fun getConnectedAccount(preferredEmail: String? = null): Account? {
        if (!preferredEmail.isNullOrBlank()) {
            return Account(preferredEmail, "com.google")
        }
        val account = GoogleSignIn.getLastSignedInAccount(context)?.account
        if (account != null) return account
        val accounts = AccountManager.get(context).accounts
        return accounts.firstOrNull { it.type == "com.google" } ?: accounts.firstOrNull()
    }

    @Throws(IOException::class, UserRecoverableAuthException::class)
    fun getAccessToken(account: Account): String {
        val scope = "oauth2:https://www.googleapis.com/auth/drive.file"
        return GoogleAuthUtil.getToken(context, account, scope)
    }

    private fun refreshTokenAfter401(account: Account, expiredToken: String): String {
        runCatching { GoogleAuthUtil.clearToken(context, expiredToken) }
        return getAccessToken(account)
    }

    private fun <T> executeWithFreshToken(
        account: Account,
        callWithToken: (token: String) -> Pair<Int, T?>
    ): Pair<Int, T?> {
        val token1 = getAccessToken(account)
        val (code1, data1) = callWithToken(token1)
        if (code1 != 401) {
            return code1 to data1
        }
        val token2 = refreshTokenAfter401(account, token1)
        return callWithToken(token2)
    }

    fun ensureDedicatedFolder(
        account: Account,
        folderName: String,
        preferredFolderId: String? = null
    ): DriveApiResult<DriveFolderOption> {
        if (!isNetworkAvailable()) {
            return DriveApiResult.NetworkError("Koneksi internet terputus. Tidak dapat mengecek folder Google Drive.")
        }
        return try {
            val cleanName = folderName.trim().ifBlank { "PictSync Drive" }
            val (_, resolvedOption) = executeWithFreshToken(account) { token ->
                if (!preferredFolderId.isNullOrBlank()) {
                    val id = preferredFolderId.trim()
                    val req = Request.Builder()
                        .url("https://www.googleapis.com/drive/v3/files/$id?fields=id,name,trashed,webViewLink")
                        .addHeader("Authorization", "Bearer $token")
                        .get()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.code == 401) {
                            return@executeWithFreshToken 401 to null
                        }
                        if (resp.isSuccessful) {
                            val json = JSONObject(resp.body?.string() ?: "{}")
                            if (!json.optBoolean("trashed", false)) {
                                val actualName = json.optString("name").ifBlank { cleanName }
                                val webLink = json.optString("webViewLink").takeIf { it.isNotBlank() }
                                    ?: "https://drive.google.com/drive/folders/$id"
                                return@executeWithFreshToken 200 to DriveFolderOption(
                                    id = id,
                                    name = actualName,
                                    webViewLink = webLink
                                )
                            }
                        }
                    }
                }
                val (folderCode, folderId) = findOrCreateFolderWithCode(token, cleanName)
                if (folderCode == 401) {
                    return@executeWithFreshToken 401 to null
                }
                if (folderId.isNullOrBlank()) {
                    folderCode to null
                } else {
                    200 to DriveFolderOption(
                        id = folderId,
                        name = cleanName,
                        webViewLink = "https://drive.google.com/drive/folders/$folderId"
                    )
                }
            }

            if (resolvedOption == null) {
                DriveApiResult.ApiError("Gagal menyiapkan folder \"$cleanName\" di Google Drive.")
            } else {
                DriveApiResult.Success(resolvedOption)
            }
        } catch (e: UserRecoverableAuthException) {
            DriveApiResult.AuthError("Izin akses Google Drive perlu diperbarui: ${e.localizedMessage ?: "Autentikasi ulang diperlukan"}")
        } catch (e: Exception) {
            classifyException(e, "Gagal memeriksa folder Google Drive")
        }
    }

    fun searchFiles(
        account: Account,
        queryText: String,
        folderId: String? = null
    ): DriveApiResult<List<DriveFileItem>> {
        if (!isNetworkAvailable()) {
            return DriveApiResult.NetworkError("Koneksi internet terputus. Pencarian file Google Drive membutuhkan koneksi internet.")
        }
        return try {
            val clauses = mutableListOf(
                "trashed=false",
                "mimeType!='application/vnd.google-apps.folder'"
            )
            if (!folderId.isNullOrBlank()) {
                val escapedParent = folderId.trim().replace("'", "\\'")
                clauses.add("'$escapedParent' in parents")
            }
            val cleanQuery = queryText.trim()
            if (cleanQuery.isNotEmpty()) {
                val escapedQuery = cleanQuery.replace("\\", "\\\\").replace("'", "\\'")
                clauses.add("name contains '$escapedQuery'")
            }

            val qParam = URLEncoder.encode(clauses.joinToString(" and "), "UTF-8")
            val url = "https://www.googleapis.com/drive/v3/files?q=$qParam" +
                "&fields=files(id,name,mimeType,size,modifiedTime,webViewLink)" +
                "&orderBy=modifiedTime%20desc&pageSize=50"

            val (httpCode, items) = executeWithFreshToken(account) { token ->
                val request = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@executeWithFreshToken response.code to null
                    }
                    val json = JSONObject(response.body?.string() ?: "{}")
                    val files = json.optJSONArray("files") ?: return@executeWithFreshToken 200 to emptyList()
                    val parsed = mutableListOf<DriveFileItem>()
                    for (i in 0 until files.length()) {
                        val obj = files.getJSONObject(i)
                        val id = obj.optString("id")
                        val name = obj.optString("name")
                        if (id.isNotBlank() && name.isNotBlank()) {
                            parsed.add(
                                DriveFileItem(
                                    id = id,
                                    name = name,
                                    mimeType = obj.optString("mimeType", "image/jpeg"),
                                    sizeBytes = obj.optString("size").toLongOrNull() ?: 0L,
                                    modifiedTime = obj.optString("modifiedTime").takeIf { it.isNotBlank() },
                                    webViewLink = obj.optString("webViewLink").takeIf { it.isNotBlank() }
                                        ?: "https://drive.google.com/file/d/$id/view"
                                )
                            )
                        }
                    }
                    200 to parsed
                }
            }

            if (items != null) {
                DriveApiResult.Success(items)
            } else if (httpCode == 401 || httpCode == 403) {
                DriveApiResult.AuthError("Izin akses Google Drive ditolak ($httpCode). Silakan hubungkan ulang akun.")
            } else {
                DriveApiResult.ApiError("Gagal mencari file Google Drive (kode $httpCode).")
            }
        } catch (e: UserRecoverableAuthException) {
            DriveApiResult.AuthError("Sesi Google Drive berakhir. Silakan login ulang.")
        } catch (e: Exception) {
            classifyException(e, "Gagal memuat daftar file Google Drive")
        }
    }

    fun getDriveStorageQuota(account: Account): DriveStorageQuota? {
        if (!isNetworkAvailable()) return null
        return try {
            val (_, quota) = executeWithFreshToken(account) { token ->
                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/about?fields=storageQuota,user")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@executeWithFreshToken response.code to null
                    val json = JSONObject(response.body?.string() ?: "{}")
                    val quotaObj = json.optJSONObject("storageQuota") ?: return@executeWithFreshToken 200 to null
                    val user = json.optJSONObject("user")
                    val usage = quotaObj.optString("usage").toLongOrNull() ?: 0L
                    val limit = quotaObj.optString("limit").toLongOrNull()?.takeIf { it > 0L }
                    val email = user?.optString("emailAddress")?.takeIf { it.isNotBlank() } ?: account.name
                    200 to DriveStorageQuota(
                        usageBytes = usage,
                        limitBytes = limit,
                        email = email
                    )
                }
            }
            quota
        } catch (_: Exception) {
            null
        }
    }

    fun listFolders(account: Account, parentFolderId: String? = null): List<DriveFolderOption> {
        if (!isNetworkAvailable()) return emptyList()
        return try {
            val query = if (!parentFolderId.isNullOrBlank()) {
                "'$parentFolderId' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false"
            } else {
                "'root' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false"
            }
            val url = "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}" +
                "&fields=files(id,name,webViewLink)&orderBy=name&pageSize=100"

            val (_, folders) = executeWithFreshToken(account) { token ->
                val request = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@executeWithFreshToken response.code to null
                    val json = JSONObject(response.body?.string() ?: "{}")
                    val files = json.optJSONArray("files") ?: return@executeWithFreshToken 200 to emptyList()
                    val result = mutableListOf<DriveFolderOption>()
                    for (i in 0 until files.length()) {
                        val obj = files.getJSONObject(i)
                        val id = obj.optString("id")
                        val name = obj.optString("name")
                        val webViewLink = obj.optString("webViewLink").takeIf { it.isNotBlank() }
                            ?: "https://drive.google.com/drive/folders/$id"
                        if (id.isNotBlank() && name.isNotBlank()) {
                            result.add(DriveFolderOption(id = id, name = name, webViewLink = webLinkOrDefault(id, webViewLink)))
                        }
                    }
                    200 to result
                }
            }
            if (folders.isNullOrEmpty() && parentFolderId.isNullOrBlank()) {
                // Fallback for restricted scope (e.g. drive.file) where app-accessible folders may not have 'root' in parents
                val fallbackQuery = "mimeType='application/vnd.google-apps.folder' and trashed=false"
                val fallbackUrl = "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(fallbackQuery, "UTF-8")}&fields=files(id,name,webViewLink)&orderBy=name&pageSize=100"
                val (_, fallbackFolders) = executeWithFreshToken(account) { token ->
                    val request = Request.Builder().url(fallbackUrl).addHeader("Authorization", "Bearer $token").get().build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@executeWithFreshToken response.code to null
                        val json = JSONObject(response.body?.string() ?: "{}")
                        val files = json.optJSONArray("files") ?: return@executeWithFreshToken 200 to emptyList()
                        val result = mutableListOf<DriveFolderOption>()
                        for (i in 0 until files.length()) {
                            val obj = files.getJSONObject(i)
                            val id = obj.optString("id")
                            val name = obj.optString("name")
                            val webViewLink = obj.optString("webViewLink").takeIf { it.isNotBlank() } ?: "https://drive.google.com/drive/folders/$id"
                            if (id.isNotBlank() && name.isNotBlank()) {
                                result.add(DriveFolderOption(id = id, name = name, webViewLink = webLinkOrDefault(id, webViewLink)))
                            }
                        }
                        200 to result
                    }
                }
                fallbackFolders ?: emptyList()
            } else {
                folders ?: emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun webLinkOrDefault(id: String, webViewLink: String): String {
        return webViewLink.ifBlank { "https://drive.google.com/drive/folders/$id" }
    }

    fun createFolder(
        account: Account,
        folderName: String,
        parentFolderId: String? = null
    ): DriveFolderOption? {
        if (!isNetworkAvailable()) return null
        return try {
            val cleanName = folderName.trim().ifBlank { "PictSync Drive" }
            val createJson = JSONObject().apply {
                put("name", cleanName)
                put("mimeType", "application/vnd.google-apps.folder")
                if (!parentFolderId.isNullOrBlank()) {
                    put("parents", org.json.JSONArray().put(parentFolderId))
                }
            }.toString()

            val (_, created) = executeWithFreshToken(account) { token ->
                val createReq = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?fields=id,name,webViewLink")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Content-Type", "application/json")
                    .post(createJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .build()

                client.newCall(createReq).execute().use { response ->
                    if (!response.isSuccessful) return@executeWithFreshToken response.code to null
                    val json = JSONObject(response.body?.string() ?: "{}")
                    val id = json.optString("id").takeIf { it.isNotBlank() } ?: return@executeWithFreshToken 200 to null
                    val name = json.optString("name", cleanName)
                    val webLink = json.optString("webViewLink").takeIf { it.isNotBlank() }
                        ?: "https://drive.google.com/drive/folders/$id"
                    200 to DriveFolderOption(id = id, name = name, webViewLink = webLink)
                }
            }
            created
        } catch (_: Exception) {
            null
        }
    }

    fun findOrCreateSubfolder(
        account: Account,
        folderName: String,
        parentFolderId: String
    ): DriveFolderOption? {
        if (!isNetworkAvailable()) return null
        val cleanName = folderName.trim().ifBlank { return null }
        val existing = listFolders(account, parentFolderId).firstOrNull { it.name == cleanName }
        if (existing != null) return existing
        return createFolder(account, cleanName, parentFolderId)
    }

    fun resolveFolderId(
        account: Account,
        folderName: String,
        preferredFolderId: String? = null
    ): String? {
        if (!preferredFolderId.isNullOrBlank()) {
            return preferredFolderId.trim()
        }
        return try {
            val token = getAccessToken(account)
            findOrCreateFolder(token, folderName)
        } catch (_: Exception) {
            null
        }
    }

    fun getFolderWebLink(
        account: Account,
        folderName: String,
        preferredFolderId: String? = null
    ): String? {
        val folderId = resolveFolderId(account, folderName, preferredFolderId) ?: return null
        return "https://drive.google.com/drive/folders/$folderId"
    }

    @Throws(Exception::class)
    fun uploadFileToDrive(
        account: Account,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        targetFolderName: String,
        targetFolderId: String? = null,
        description: String? = null
    ): String {
        if (!isNetworkAvailable()) {
            throw IOException("Koneksi internet terputus. Periksa jaringan Anda lalu coba lagi.")
        }
        var token = getAccessToken(account)
        for (authAttempt in 0..1) {
            val folderId = if (!targetFolderId.isNullOrBlank()) {
                targetFolderId.trim()
            } else {
                findOrCreateFolder(token, targetFolderName)
            }

            val metadataJson = JSONObject().apply {
                put("name", fileName)
                if (!description.isNullOrBlank()) {
                    put("description", description.trim())
                }
                if (folderId != null) {
                    put("parents", org.json.JSONArray().put(folderId))
                }
            }.toString()

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "metadata",
                    null,
                    metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .addFormDataPart(
                    "file",
                    fileName,
                    bytes.toRequestBody(mimeType.toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                .addHeader("Authorization", "Bearer $token")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 401 && authAttempt == 0) {
                    token = refreshTokenAfter401(account, token)
                    return@use
                }
                if (!response.isSuccessful) {
                    val errBody = response.body?.string() ?: "Unknown error"
                    val retryable = isRetryableHttpCode(response.code)
                    throw DriveUploadException(
                        httpCode = response.code,
                        isRetryable = retryable,
                        message = "Gagal mengunggah ke Google Drive (${response.code}): ${errBody.take(180)}"
                    )
                }
                val respJson = JSONObject(response.body?.string() ?: "{}")
                return respJson.optString("id", "uploaded_file_id")
            }
        }
        throw DriveUploadException(401, false, "Sesi Google Drive berakhir. Silakan hubungkan ulang akun.")
    }

    /**
     * Uploads with automatic staged retry backoff (2s -> 5s -> 15s, max 5 attempts)
     * on transient network failures, HTTP 429 rate limits, and HTTP 5xx server errors.
     */
    suspend fun uploadFileWithRetry(
        account: Account,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        targetFolderName: String,
        targetFolderId: String? = null,
        description: String? = null,
        wifiOnly: Boolean = false,
        maxRetries: Int = MAX_UPLOAD_RETRIES,
        onAttemptFailed: ((attempt: Int, error: String) -> Unit)? = null
    ): Pair<String, Int> {
        var lastError: Throwable? = null
        val totalAttempts = maxRetries.coerceAtLeast(1)
        for (attempt in 1..totalAttempts) {
            try {
                if (wifiOnly && !isWifiConnected()) {
                    throw DriveUploadException(
                        httpCode = null,
                        isRetryable = true,
                        message = "Menunggu koneksi Wi-Fi untuk mengunggah."
                    )
                }
                val fileId = uploadFileToDrive(
                    account = account,
                    bytes = bytes,
                    fileName = fileName,
                    mimeType = mimeType,
                    targetFolderName = targetFolderName,
                    targetFolderId = targetFolderId,
                    description = description
                )
                return fileId to attempt
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lastError = e
                val retryable = when (e) {
                    is DriveUploadException -> e.isRetryable
                    else -> isLikelyNetworkException(e)
                }
                onAttemptFailed?.invoke(attempt, e.message ?: "Error upload")
                if (!retryable || attempt >= totalAttempts) {
                    throw e
                }
                kotlinx.coroutines.delay(retryDelayForAttempt(attempt))
            }
        }
        throw lastError ?: IOException("Upload gagal setelah $totalAttempts percobaan.")
    }

    private fun findOrCreateFolder(token: String, folderName: String): String? =
        findOrCreateFolderWithCode(token, folderName).second

    private fun findOrCreateFolderWithCode(token: String, folderName: String): Pair<Int, String?> {
        try {
            val cleanName = folderName.trim().ifBlank { "PictSync Drive" }
            val encodedName = cleanName.replace("'", "\\'")
            val query = "name='$encodedName' and mimeType='application/vnd.google-apps.folder' and trashed=false"
            val url = "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(query, "UTF-8")}"

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 401) return 401 to null
                if (response.isSuccessful) {
                    val json = JSONObject(response.body?.string() ?: "{}")
                    val files = json.optJSONArray("files")
                    if (files != null && files.length() > 0) {
                        return 200 to files.getJSONObject(0).optString("id")
                    }
                }
            }

            // Create folder if not found
            val createJson = JSONObject().apply {
                put("name", cleanName)
                put("mimeType", "application/vnd.google-apps.folder")
            }.toString()

            val createReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(createJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()

            client.newCall(createReq).execute().use { response ->
                if (response.code == 401) return 401 to null
                if (response.isSuccessful) {
                    val json = JSONObject(response.body?.string() ?: "{}")
                    return 200 to json.optString("id").takeIf { it.isNotBlank() }
                }
                return response.code to null
            }
        } catch (_: Exception) {
        }
        return 500 to null
    }

    private fun classifyException(e: Exception, fallback: String): DriveApiResult<Nothing> {
        return when (e) {
            is UnknownHostException,
            is SocketTimeoutException,
            is ConnectException -> DriveApiResult.NetworkError("Koneksi internet terputus atau tidak stabil. Periksa jaringan lalu coba lagi.")
            is IOException -> {
                if (!isNetworkAvailable()) {
                    DriveApiResult.NetworkError("Koneksi internet terputus. Periksa Wi-Fi atau data seluler Anda.")
                } else {
                    DriveApiResult.NetworkError(e.localizedMessage ?: "Gangguan koneksi ke Google Drive.")
                }
            }
            else -> DriveApiResult.ApiError(e.localizedMessage ?: fallback)
        }
    }

    companion object {
        const val MAX_UPLOAD_RETRIES = 5
        val RETRY_DELAYS_MS = longArrayOf(2_000L, 5_000L, 15_000L, 15_000L, 15_000L)

        fun isRetryableHttpCode(code: Int): Boolean = code == 429 || code in 500..599

        fun retryDelayForAttempt(attemptNumber: Int): Long {
            val idx = (attemptNumber - 1).coerceIn(0, RETRY_DELAYS_MS.lastIndex)
            return RETRY_DELAYS_MS[idx]
        }

        fun extractFolderIdFromInput(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return null
            val folderRegex = Regex("""/folders/([a-zA-Z0-9_-]+)""")
            folderRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            val idParamRegex = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")
            idParamRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            return if (trimmed.matches(Regex("""^[a-zA-Z0-9_-]{10,}$"""))) trimmed else null
        }

        fun isLikelyNetworkException(throwable: Throwable): Boolean {
            return throwable is UnknownHostException ||
                throwable is SocketTimeoutException ||
                throwable is ConnectException ||
                (throwable is DriveUploadException && throwable.isRetryable) ||
                (throwable is IOException && (throwable.message?.contains("terputus", ignoreCase = true) == true ||
                    throwable.message?.contains("network", ignoreCase = true) == true ||
                    throwable.message?.contains("timeout", ignoreCase = true) == true ||
                    throwable.message?.contains("Unable to resolve host", ignoreCase = true) == true))
        }
    }
}
