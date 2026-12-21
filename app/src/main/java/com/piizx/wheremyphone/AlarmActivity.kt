package com.piizx.wheremyphone

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        setContent {
            val pulse = rememberInfiniteTransition(label = "alarm")
            val alpha by pulse.animateFloat(.4f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
            Column(Modifier.fillMaxSize().background(Color(0xFF100B22)).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("📍", fontSize = 56.sp, modifier = Modifier.graphicsLayer { this.alpha = alpha })
                Spacer(Modifier.height(28.dp))
                Text("AKU DI SINI!", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, modifier = Modifier.graphicsLayer { this.alpha = alpha })
                Spacer(Modifier.height(10.dp))
                Text("HP kamu sedang berbunyi", color = Color(0xFFD7C9F5), fontSize = 15.sp)
                Spacer(Modifier.height(44.dp))
                Button(onClick = {
                    startService(Intent(this@AlarmActivity, FinderService::class.java).setAction("STOP_ALARM"))
                    finish()
                }, modifier = Modifier.fillMaxWidth().height(58.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF39C99B))) {
                    Text("SAYA SUDAH MENEMUKAN HP", color = Color(0xFF071A15), fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                Text("Mode pencarian tetap aktif setelah alarm dihentikan.", color = Color(0xFF9D91B8), fontSize = 11.sp)
            }
        }
    }
}
