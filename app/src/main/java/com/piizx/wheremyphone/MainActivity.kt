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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private val Ink = Color(0xFF090817)
private val Violet = Color(0xFF8B5CF6)
private val Mint = Color(0xFF38D9A9)

class MainActivity : ComponentActivity() {
    private var pendingStart = false
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val mic = result[Manifest.permission.RECORD_AUDIO] == true
        val camera = result[Manifest.permission.CAMERA] == true
        if (pendingStart && mic) startFinder(camera)
        pendingStart = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FinderScreen(onToggle = { active ->
            if (active) requestAndStart() else stopFinder()
        }) }
    }

    private fun requestAndStart() {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.RECORD_AUDIO)
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) startFinder(true) else {
            pendingStart = true
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startFinder(flashAllowed: Boolean) {
        val intent = Intent(this, FinderService::class.java).putExtra("flash", flashAllowed)
        ContextCompat.startForegroundService(this, intent)
    }
    private fun stopFinder() { stopService(Intent(this, FinderService::class.java)) }
}

@Composable
private fun FinderScreen(onToggle: (Boolean) -> Unit) {
    var active by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF17102D), Ink, Color(0xFF090817))))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppMark(Modifier.size(42.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("WHERE MY PHONE?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Text("Temukan HP-mu dengan tepuk tangan", color = Color(0xFFB7AECF), fontSize = 11.sp)
                }
                Text("v1.0.0", color = Color(0xFF9A8FB7), fontSize = 11.sp)
            }
            Spacer(Modifier.height(42.dp))
            Text(if (active) "MODE PENCARI AKTIF" else "JANGAN PANIK, CARI DI SINI", color = if (active) Mint else Color(0xFFC8BDE0), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Spacer(Modifier.height(28.dp))
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(244.dp)) {
                    drawCircle(if (active) Mint.copy(alpha=.12f) else Violet.copy(alpha=.12f), style=Stroke(2.dp.toPx()))
                    drawCircle(if (active) Mint.copy(alpha=.22f) else Violet.copy(alpha=.25f), radius=size.minDimension*.39f, style=Stroke(2.dp.toPx()))
                }
                Button(onClick = {
                    active = !active
                    onToggle(active)
                }, modifier = Modifier.size(174.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF168B6B) else Color(0xFFB93854)), elevation = ButtonDefaults.buttonElevation(defaultElevation = 12.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("⏻", fontSize = 58.sp, color = Color.White)
                        Text(if (active) "MATIKAN" else "AKTIFKAN", fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
            Text(if (active) "HP siap mendengarkan tepukan." else "Tekan tombol untuk mengaktifkan pencarian.", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Text("Pastikan notifikasi layanan tetap aktif saat mode pencari berjalan.", color = Color(0xFFAAA1C2), fontSize = 11.sp)
            Spacer(Modifier.height(26.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF211A36)), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("CARA MENGGUNAKAN", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(12.dp))
                    StepLine("01", "Letakkan HP di tempat yang aman.")
                    StepLine("02", "Aktifkan mode pencari sebelum meninggalkannya.")
                    StepLine("03", "Tepuk tangan di dekat HP untuk memicu alarm.")
                    StepLine("04", "Tekan Matikan pada aplikasi atau notifikasi.")
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = flash, onCheckedChange = { flash = it }, colors = CheckboxDefaults.colors(checkedColor = Violet))
                Text("Gunakan lampu flash saat alarm", color = Color(0xFFD5CDE5), fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Tentang aplikasi") }
                OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Bantuan") }
            }
            Spacer(Modifier.height(10.dp))
            Text("Gratis digunakan • Dikembangkan oleh PiiZx", color = Color(0xFF817796), fontSize = 10.sp)
        }
        if (showAbout) AlertDialog(onDismissRequest = { showAbout = false }, title = { Text("Where my phone?") }, text = { Text("Versi 1.0.0\nDeveloper: PiiZx\n\nAplikasi gratis untuk membantu menemukan HP melalui deteksi tepukan. Alarm dan flash dapat dihentikan kapan saja.\n\n© 2026 PiiZx. Dilarang menjual ulang atau memodifikasi aplikasi tanpa izin resmi developer.") }, confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Tutup") } })
    }
}

@Composable private fun StepLine(number: String, label: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(number, color = Violet, fontWeight = FontWeight.Black, fontSize = 12.sp)
        Spacer(Modifier.width(12.dp))
        Text(label, color = Color(0xFFE0D9EF), fontSize = 12.sp)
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
