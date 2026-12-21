package com.piizx.wheremyphone

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        setContent {
            val transition = rememberInfiniteTransition(label = "alarm-radar")
            val radius by transition.animateFloat(.25f, 1f, infiniteRepeatable(tween(1250, easing = LinearEasing), RepeatMode.Restart), label = "radius")
            val alpha by transition.animateFloat(.8f, .05f, infiniteRepeatable(tween(1250, easing = LinearEasing), RepeatMode.Restart), label = "alpha")
            Column(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF27102D), Color(0xFF100B1D), Color(0xFF070A12)))).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color(0xFFFF5277).copy(alpha = alpha), radius = size.minDimension * .48f * radius, style = Stroke(3.dp.toPx()))
                        drawCircle(Color(0xFFFF5277).copy(alpha = .18f), radius = size.minDimension * .34f, style = Stroke(2.dp.toPx()))
                        drawCircle(Color(0xFFFF5277), radius = size.minDimension * .13f)
                        drawCircle(Color.White, radius = size.minDimension * .035f)
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("AKU DI SINI!", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Spacer(Modifier.height(10.dp))
                Text("Alarm akan terus berbunyi sampai kamu menghentikannya.", color = Color(0xFFD6CBE6), fontSize = 14.sp)
                Spacer(Modifier.height(42.dp))
                Button(
                    onClick = {
                        startService(Intent(this@AlarmActivity, FinderService::class.java).setAction("STOP_ALARM"))
                        finish()
                    },
                    modifier = Modifier.fillMaxWidth().height(60.dp).shadow(12.dp, CircleShape),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF35D6A0))
                ) {
                    Text("SAYA SUDAH MENEMUKANNYA", color = Color(0xFF071A15), fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                Text("Pencarian tetap aktif setelah alarm dihentikan.", color = Color(0xFF9D91B8), fontSize = 11.sp)
            }
        }
    }
}