package com.piizx.wheremyphone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private val Ink = Color(0xFF090817)
private val Violet = Color(0xFF8B5CF6)
private val Mint = Color(0xFF38D9A9)

class MainActivity : ComponentActivity() {
    private var pendingStart = false
    private var flashAllowed = true
    private var wakeName = "Redmi Dimzz"
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val mic = result[Manifest.permission.RECORD_AUDIO] == true
        val camera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (pendingStart && mic) startFinder(camera && flashAllowed)
        pendingStart = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("finder_settings", MODE_PRIVATE)
        wakeName = prefs.getString("wake_name", "Redmi Dimzz") ?: "Redmi Dimzz"
        flashAllowed = prefs.getBoolean("flash_enabled", true)
        setContent {
            FinderScreen(
                initialName = wakeName,
                initialFlash = flashAllowed,
                onSave = { name, flash ->
                    wakeName = name.trim().ifBlank { "HP saya" }
                    flashAllowed = flash
                    prefs.edit().putString("wake_name", wakeName).putBoolean("flash_enabled", flash).apply()
                },
                onToggle = { active -> if (active) requestAndStart() else stopFinder() }
            )
        }
    }

    private fun requestAndStart() {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.RECORD_AUDIO)
            if (flashAllowed && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) startFinder(flashAllowed) else {
            pendingStart = true
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startFinder(flash: Boolean) {
        val intent = Intent(this, FinderService::class.java)
            .putExtra("flash", flash)
            .putExtra("wake_name", wakeName)
        ContextCompat.startForegroundService(this, intent)
    }
    private fun stopFinder() { stopService(Intent(this, FinderService::class.java)) }
}

@Composable
private fun FinderScreen(initialName: String, initialFlash: Boolean, onSave: (String, Boolean) -> Unit, onToggle: (Boolean) -> Unit) {
    var active by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(initialFlash) }
    var deviceName by remember { mutableStateOf(initialName) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF17102D), Ink, Color(0xFF090817))))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppMark(Modifier.size(42.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("WHERE MY PHONE?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Text("Temukan HP saat terselip", color = Color(0xFFB7AECF), fontSize = 11.sp)
                }
                Text("v1.1.0", color = Color(0xFF9A8FB7), fontSize = 11.sp)
            }
            Spacer(Modifier.height(24.dp))
            Text("NAMA PANGGILAN HP", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = deviceName, onValueChange = { deviceName = it.take(32); onSave(deviceName, flash) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Contoh: Redmi Dimzz") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF51466B), cursorColor = Violet)
            )
            Text("Panggil nama ini dengan jelas untuk mencoba memicu alarm.", color = Color(0xFFAAA1C2), fontSize = 10.sp)
            Spacer(Modifier.height(22.dp))
            Text(if (active) "MODE PENCARI AKTIF" else "SIAP MENEMUKAN HP-MU?", color = if (active) Mint else Color(0xFFC8BDE0), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(16.dp))
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(210.dp)) {
                    drawCircle(if (active) Mint.copy(alpha=.14f) else Violet.copy(alpha=.12f), style=Stroke(2.dp.toPx()))
                    drawCircle(if (active) Mint.copy(alpha=.24f) else Violet.copy(alpha=.25f), radius=size.minDimension*.39f, style=Stroke(2.dp.toPx()))
                }
                Button(onClick = {
                    if (!active) onSave(deviceName, flash)
                    active = !active
                    onToggle(active)
                }, modifier = Modifier.size(154.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF168B6B) else Color(0xFFB93854)), elevation = ButtonDefaults.buttonElevation(defaultElevation = 12.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("⏻", fontSize = 52.sp, color = Color.White)
                        Text(if (active) "MATIKAN" else "AKTIFKAN", fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(if (active) "Mendengarkan tepukan dan nama HP." else "Aktifkan sebelum meninggalkan HP.", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Card(Modifier.fillMaxWidth().padding(top = 18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF211A36)), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("PEMICU PENCARIAN", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(8.dp))
                    Text("• Tepuk tangan dengan suara jelas", color = Color(0xFFE0D9EF), fontSize = 12.sp)
                    Text("• Ucapkan nama HP: \"$deviceName\"", color = Color(0xFFE0D9EF), fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Pengenalan nama memakai layanan pengenal suara Android dan dapat bergantung pada dukungan perangkat/jaringan.", color = Color(0xFFAAA1C2), fontSize = 10.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = flash, onCheckedChange = { flash = it; onSave(deviceName, flash) }, colors = CheckboxDefaults.colors(checkedColor = Violet))
                Text("Sertakan lampu flash", color = Color(0xFFD5CDE5), fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Tentang") }
                OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Bantuan") }
            }
            Spacer(Modifier.height(8.dp))
            Text("Gratis digunakan • Dikembangkan oleh PiiZx", color = Color(0xFF817796), fontSize = 10.sp)
        }
        if (showAbout) AlertDialog(onDismissRequest = { showAbout = false }, title = { Text("Where my phone?") }, text = { Text("Versi 1.1.0\nDeveloper: PiiZx\n\nAplikasi gratis untuk membantu menemukan HP melalui tepukan dan pengenalan nama panggilan. Deteksi suara memerlukan mikrofon dan layanan pengenal suara Android.\n\n© 2026 PiiZx. Dilarang menjual ulang atau memodifikasi aplikasi tanpa izin resmi developer.") }, confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Tutup") } })
    }
}

@Composable private fun AppMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFF9C70FF), Color(0xFF3D2B76))), size=size, cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.width*.25f))
        drawRoundRect(Color.White.copy(alpha=.9f), topLeft=Offset(size.width*.29f,size.height*.13f), size=androidx.compose.ui.geometry.Size(size.width*.42f,size.height*.72f), cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.width*.07f), style=Stroke(width=size.width*.055f))
        drawCircle(Color(0xFF43E6C0), radius=size.width*.07f, center=Offset(size.width*.5f,size.height*.49f))
        drawArc(Color.White, -55f, 110f, false, topLeft=Offset(size.width*.12f,size.height*.25f), size=androidx.compose.ui.geometry.Size(size.width*.76f,size.height*.5f), style=Stroke(width=size.width*.045f, cap=StrokeCap.Round))
    }
}
