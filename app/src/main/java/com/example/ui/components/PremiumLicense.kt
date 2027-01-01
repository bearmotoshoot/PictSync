package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.WatermarkConfig
import com.example.model.WatermarkType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val BASE_URL = "https://pictsync-auth.beruang.workers.dev"
private const val LICENSE_URL = "$BASE_URL/verify"
private const val WA_NUMBER = "6285157983822"

object LicenseManager {
    const val FREE_BATCH_LIMIT = 10

    /** Pesan penolakan jika fitur premium dipakai tanpa lisensi, atau null jika boleh. */
    fun blockReason(photoCount: Int, watermark: WatermarkConfig, background: Boolean): String? = when {
        isPremium -> null
        background -> "Antrean latar khusus Premium"
        photoCount > FREE_BATCH_LIMIT -> "Versi gratis maksimal $FREE_BATCH_LIMIT foto per batch"
        watermark.enabled && watermark.type == WatermarkType.IMAGE -> "Watermark logo khusus Premium"
        watermark.enabled && watermark.tiled -> "Watermark full layar khusus Premium"
        else -> null
    }
    private val client = OkHttpClient()
    private val _isPremium = mutableStateOf(false)
    val isPremium: Boolean get() = _isPremium.value

    private fun prefs(c: Context) = c.getSharedPreferences("license", Context.MODE_PRIVATE)

    fun load(c: Context) {
        _isPremium.value = prefs(c).getString("key", null) != null
    }

    fun savedKey(c: Context): String? = prefs(c).getString("key", null)

    private fun deviceId(c: Context): String =
        Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID)

    private fun post(url: String, body: JSONObject): JSONObject =
        client.newCall(
            Request.Builder().url(url)
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        ).execute().use { JSONObject(it.body?.string().orEmpty()) }

    /** Buat pesanan, hasilnya kode pesanan. */
    suspend fun order(c: Context, name: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = post("$BASE_URL/order", JSONObject().put("device_id", deviceId(c)).put("buyer_name", name))
            if (!json.getBoolean("success")) error(json.optString("message"))
            prefs(c).edit().putBoolean("ordered", true).apply()
            json.getString("order_code")
        }
    }

    /** Jika pesanan sudah disetujui, ambil key lalu aktifkan otomatis. */
    suspend fun checkOrder(c: Context) {
        if (isPremium || !prefs(c).getBoolean("ordered", false)) return
        val key = withContext(Dispatchers.IO) {
            runCatching {
                val json = post("$BASE_URL/order/status", JSONObject().put("device_id", deviceId(c)))
                if (json.isNull("license_key")) null else json.getString("license_key")
            }.getOrNull()
        } ?: return
        verify(c, key)
    }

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
private fun QrisSection() {
    val context = LocalContext.current
    var zoom by remember { mutableStateOf(false) }
    val saveQr = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            val saved = runCatching {
                context.resources.openRawResource(R.drawable.qris).use { input ->
                    context.contentResolver.openOutputStream(uri)!!.use { input.copyTo(it) }
                }
            }.isSuccess
            Toast.makeText(context, if (saved) "QRIS tersimpan" else "Gagal menyimpan QRIS", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(R.drawable.qris),
            contentDescription = "QRIS BEAR MOTOSHOOT, ketuk untuk memperbesar",
            modifier = Modifier.width(180.dp).clickable { zoom = true }
        )
        Row {
            TextButton(onClick = { zoom = true }) { Text("Perbesar") }
            TextButton(onClick = { saveQr.launch("QRIS-PictSync.png") }) { Text("Unduh QR") }
        }
    }

    if (zoom) Dialog(
        onDismissRequest = { zoom = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val gesture = rememberTransformableState { zoomChange, pan, _ ->
            scale = (scale * zoomChange).coerceIn(1f, 4f)
            offset = if (scale == 1f) Offset.Zero else offset + pan
        }
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Box(Modifier.fillMaxSize().clipToBounds().transformable(gesture), contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.qris),
                    contentDescription = "QRIS BEAR MOTOSHOOT",
                    modifier = Modifier.fillMaxWidth().graphicsLayer(
                        scaleX = scale, scaleY = scale,
                        translationX = offset.x, translationY = offset.y
                    )
                )
                TextButton(
                    onClick = { zoom = false },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                ) { Text("Tutup") }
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
    var name by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        LicenseManager.load(context)
        LicenseManager.savedKey(context)?.let { LicenseManager.verify(context, it, check = true) }
        LicenseManager.checkOrder(context)
    }

    // Selama dialog terbuka, cek persetujuan tiap 10 detik
    LaunchedEffect(open) {
        while (open && !LicenseManager.isPremium) {
            LicenseManager.checkOrder(context)
            delay(10_000)
        }
    }

    TextButton(
        onClick = { open = true },
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Text(if (LicenseManager.isPremium) "PRO ✓" else "★ Pro", maxLines = 1)
    }

    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("PictSync Premium") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    Text("Harga Premium Rp35.000. Bayar lewat QRIS a.n. BEAR MOTOSHOOT, lalu isi nama dan konfirmasi ke admin.")
                    QrisSection()
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Anda") },
                        singleLine = true
                    )
                    Button(
                        enabled = !busy && name.isNotBlank(),
                        onClick = {
                            busy = true
                            scope.launch {
                                LicenseManager.order(context, name.trim()).onSuccess { code ->
                                    message = "Menunggu persetujuan admin. Premium aktif otomatis."
                                    val text = Uri.encode("Halo admin, saya ${name.trim()} sudah bayar PictSync Premium Rp35.000. Kode pesanan: $code")
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$WA_NUMBER?text=$text")))
                                    }
                                }.onFailure { message = it.message ?: "Gagal terhubung" }
                                busy = false
                            }
                        }
                    ) { Text("Sudah bayar, konfirmasi via WhatsApp") }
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
