package com.piizx.wheremyphone

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private val Background = Color(0xFF090D18)
private val Panel = Color(0xFF151D2D)
private val Purple = Color(0xFF8B7CFF)
private val Green = Color(0xFF35D6A0)
private val Muted = Color(0xFF9AA8BD)

class MainActivity : ComponentActivity() {
    private var pendingStart = false
    private var flashAllowed = true
    private var wakeName = "Redmi Dimzz"
    private var pendingResult: ((Boolean) -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val mic = result[Manifest.permission.RECORD_AUDIO] == true
        val camera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (pendingStart && mic) { startFinder(camera && flashAllowed); pendingResult?.invoke(true) }
        else if (pendingStart) pendingResult?.invoke(false)
        pendingResult = null
        pendingStart = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("finder_settings", MODE_PRIVATE)
        wakeName = prefs.getString("wake_name", "Redmi Dimzz") ?: "Redmi Dimzz"
        flashAllowed = prefs.getBoolean("flash_enabled", true)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Purple, background = Background, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) {
                FinderScreen(
                    initialName = wakeName,
                    initialFlash = flashAllowed,
                    fullScreenAllowed = fullScreenAllowed(),
                    onSave = { name, flash ->
                        wakeName = name.trim().ifBlank { "HP saya" }
                        flashAllowed = flash
                        prefs.edit().putString("wake_name", wakeName).putBoolean("flash_enabled", flash).apply()
                    },
                    onToggle = { enabled, report -> if (enabled) requestAndStart(report) else { stopFinder(); report(false) } },
                    onFullScreenPermission = { requestFullScreenPermission() },
                    onAboutLink = { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                )
            }
        }
    }

    private fun fullScreenAllowed(): Boolean =
        Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun requestFullScreenPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    private fun requestAndStart(report: (Boolean) -> Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.RECORD_AUDIO)
            if (flashAllowed && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) { startFinder(flashAllowed); report(true) } else {
            pendingStart = true
            pendingResult = report
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startFinder(flash: Boolean) {
        val intent = Intent(this, FinderService::class.java).putExtra("flash", flash).putExtra("wake_name", wakeName)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopFinder() { stopService(Intent(this, FinderService::class.java)) }
}

@Composable
private fun FinderScreen(
    initialName: String,
    initialFlash: Boolean,
    fullScreenAllowed: Boolean,
    onSave: (String, Boolean) -> Unit,
    onToggle: (Boolean, (Boolean) -> Unit) -> Unit,
    onFullScreenPermission: () -> Unit,
    onAboutLink: (String) -> Unit
) {
    var active by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(initialFlash) }
    var deviceName by remember { mutableStateOf(initialName) }
    val pulse = rememberInfiniteTransition(label = "power")
    val glow by pulse.animateFloat(.18f, .42f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "glow")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF18223A), Background, Color(0xFF070A12))))) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                BrandMark(Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("WHERE MY PHONE?", fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = .8.sp, color = Color.White)
                    Text("Smart phone finder", fontSize = 11.sp, color = Muted)
                }
                Text("1.2.0", fontSize = 11.sp, color = Muted)
            }
            Spacer(Modifier.height(26.dp))
            Text("NAMA PANGGILAN", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = deviceName,
                onValueChange = { newValue -> deviceName = newValue.take(32); onSave(newValue.take(32), flash) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Contoh: Redmi Dimzz", color = Muted) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF34415A),
                    cursorColor = Purple
                )
            )
            Text("Ucapkan nama ini dengan jelas untuk membunyikan alarm.", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.Start).padding(top = 6.dp))
            Spacer(Modifier.height(22.dp))
            Text(if (active) "PENCARIAN SEDANG AKTIF" else "SIAP MENJAGA HP-MU?", color = if (active) Green else Color(0xFFD5DCEF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(15.dp))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(218.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(if (active) Green.copy(alpha = glow) else Purple.copy(alpha = .13f), style = Stroke(2.dp.toPx()))
                    drawCircle(if (active) Green.copy(alpha = .25f) else Purple.copy(alpha = .22f), radius = size.minDimension * .40f, style = Stroke(2.dp.toPx()))
                }
                Box(
                    Modifier.size(158.dp).shadow(24.dp, CircleShape)
                        .background(Brush.verticalGradient(if (active) listOf(Color(0xFF39E5AD), Color(0xFF087B63)) else listOf(Color(0xFFFF647C), Color(0xFFB92F53))), CircleShape)
                        .clickable {
                            if (!active) onSave(deviceName, flash)
                            if (active) onToggle(false) { active = false }
                            else { onSave(deviceName, flash); onToggle(true) { started -> active = started } }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PowerGlyph(Modifier.size(58.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(if (active) "MATIKAN" else "AKTIFKAN", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    }
                }
            }
            Spacer(Modifier.height(13.dp))
            Text(if (active) "Mikrofon siaga di latar belakang" else "Tekan tombol untuk mengaktifkan penjagaan", color = Color.White, fontSize = 12.sp)
            Card(Modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("CARA PEMICU", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TriggerGlyph("01")
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Tiga tepukan berurutan", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Benturan tunggal tidak akan memicu alarm.", color = Muted, fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TriggerGlyph("02")
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Panggil nama HP", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Pencocokan dilakukan dari hasil ucapan final.", color = Muted, fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = flash, onCheckedChange = { flash = it; onSave(deviceName, it) }, colors = CheckboxDefaults.colors(checkedColor = Purple))
                        Text("Gunakan lampu flash saat alarm", color = Color(0xFFD5DCEF), fontSize = 11.sp)
                    }
                }
            }
            Card(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = if (fullScreenAllowed) Color(0xFF123329) else Color(0xFF392B1D))) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (fullScreenAllowed) "Izin layar alarm aktif" else "Izinkan alarm tampil di layar terkunci", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(if (fullScreenAllowed) "Android mengizinkan notifikasi layar penuh." else "Buka pengaturan khusus Android untuk mengizinkan layar penuh.", color = Muted, fontSize = 10.sp)
                    }
                    if (!fullScreenAllowed) TextButton(onClick = onFullScreenPermission) { Text("ATUR", color = Color(0xFFFFC66D), fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Tentang") }
                OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Bantuan") }
            }
            Text("Gratis • Dibuat oleh PiiZx", color = Color(0xFF65738B), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        }
        if (showAbout) {
            AlertDialog(
                onDismissRequest = { showAbout = false },
                title = { Text("Where my phone?") },
                text = {
                    Column {
                        Text("Versi 1.2.0\nDeveloper: PiiZx\n\nAlarm berulang sampai dihentikan. Deteksi tepuk memakai pola beberapa transien, bukan satu benturan. Pengenalan suara bergantung pada layanan Android dan dukungan perangkat.\n\n© 2026 PiiZx. Dilarang menjual ulang atau memodifikasi aplikasi tanpa izin resmi developer.")
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = { onAboutLink("https://wa.me/message/BM2SY5YYVTMEN1") }) { Text("Hubungi developer") }
                        TextButton(onClick = { onAboutLink("https://whatsapp.com/channel/0029VbDlzlq2phHNpX6Suo24") }) { Text("Kanal resmi PiiZx") }
                    }
                },
                confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Tutup") } }
            )
        }
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFF9B8CFF), Color(0xFF403B8E))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * .25f))
        drawRoundRect(Color.White, topLeft = Offset(size.width*.29f, size.height*.16f), size = androidx.compose.ui.geometry.Size(size.width*.42f, size.height*.68f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width*.08f), style = Stroke(size.width*.055f))
        drawCircle(Green, radius = size.width*.065f, center = Offset(size.width*.5f, size.height*.49f))
        drawArc(Color.White, -55f, 110f, false, topLeft = Offset(size.width*.13f,size.height*.25f), size = androidx.compose.ui.geometry.Size(size.width*.74f,size.height*.5f), style = Stroke(size.width*.045f, cap = StrokeCap.Round))
    }
}

@Composable
private fun PowerGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * .09f
        drawArc(Color.White, 135f, 270f, false, topLeft = Offset(size.width*.16f,size.height*.16f), size = androidx.compose.ui.geometry.Size(size.width*.68f,size.height*.68f), style = Stroke(stroke, cap = StrokeCap.Round))
        drawLine(Color.White, Offset(size.width*.5f,size.height*.08f), Offset(size.width*.5f,size.height*.49f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun TriggerGlyph(label: String) {
    Box(Modifier.size(30.dp).background(Color(0xFF292647), CircleShape), contentAlignment = Alignment.Center) {
        Text(label, color = Purple, fontSize = 9.sp, fontWeight = FontWeight.Black)
    }
}
