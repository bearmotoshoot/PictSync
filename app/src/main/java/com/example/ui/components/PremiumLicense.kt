package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val LICENSE_URL = "https://pictsync-auth.beruang.workers.dev/verify"
private const val BUY_URL = "" // contoh: https://wa.me/62xxxxxxxxxx

object LicenseManager {
    private val client = OkHttpClient()
    private val _isPremium = mutableStateOf(false)
    val isPremium: Boolean get() = _isPremium.value

    private fun prefs(c: Context) = c.getSharedPreferences("license", Context.MODE_PRIVATE)

    fun load(c: Context) {
        _isPremium.value = prefs(c).getString("key", null) != null
    }

    fun savedKey(c: Context): String? = prefs(c).getString("key", null)

    /** check = true: cek ulang saja, Worker tidak boleh mengikat perangkat baru. */
    suspend fun verify(c: Context, key: String, check: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val deviceId = Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID)
            val body = JSONObject().put("license_key", key).put("device_id", deviceId)
                .put("check", check).toString()
                .toRequestBody("application/json".toMediaType())
            client.newCall(Request.Builder().url(LICENSE_URL).post(body).build()).execute().use { res ->
                // Error server atau pembatasan percobaan tidak boleh mencabut lisensi aktif
                if (res.code == 429 || res.code >= 500) error("Server sibuk, coba lagi nanti")
                val json = JSONObject(res.body?.string().orEmpty())
                val valid = json.getBoolean("valid")
                if (valid) prefs(c).edit().putString("key", key).apply()
                else if (savedKey(c) == key) prefs(c).edit().remove("key").apply()
                withContext(Dispatchers.Main) { load(c) }
                if (!valid) error(json.optString("message", "Lisensi tidak valid"))
                "Premium aktif"
            }
        }
    }
}

@Composable
fun PremiumButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        LicenseManager.load(context)
        LicenseManager.savedKey(context)?.let { LicenseManager.verify(context, it, check = true) }
    }

    TextButton(onClick = { open = true }) {
        Text(if (LicenseManager.isPremium) "PRO ✓" else "★ Premium")
    }

    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("PictSync Premium") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (LicenseManager.isPremium) {
                    Text("Semua fitur sudah terbuka.")
                } else {
                    Text("Batch tanpa batas, watermark logo dan full layar, antrean latar ke Drive.")
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it.uppercase() },
                        label = { Text("License key") },
                        singleLine = true
                    )
                    if (BUY_URL.isNotEmpty()) TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BUY_URL)))
                    }) { Text("Beli lisensi") }
                }
                if (message.isNotEmpty()) Text(message)
            }
        },
        confirmButton = {
            if (!LicenseManager.isPremium) TextButton(
                enabled = !busy && key.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        message = LicenseManager.verify(context, key.trim())
                            .getOrElse { it.message ?: "Gagal terhubung" }
                        busy = false
                    }
                }
            ) { Text(if (busy) "Memeriksa..." else "Aktifkan") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Tutup") } }
    )
}
