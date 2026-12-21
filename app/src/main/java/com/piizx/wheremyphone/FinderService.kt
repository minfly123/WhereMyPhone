package com.piizx.wheremyphone

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.Process
import androidx.core.app.NotificationCompat
import kotlin.concurrent.thread
import kotlin.math.sqrt

class FinderService : Service() {
    @Volatile private var running = false
    @Volatile private var alarm = false
    private var recorder: AudioRecord? = null
    private var tone: ToneGenerator? = null
    private var flashEnabled = false
    private var cameraId: String? = null
    private var flashThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        flashEnabled = intent?.getBooleanExtra("flash", true) ?: true
        createChannel()
        val stopIntent = PendingIntent.getService(this, 7, Intent(this, FinderService::class.java).setAction("STOP"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "finder_active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Where my phone? aktif")
            .setContentText("Mendengarkan tepukan • Ketuk Hentikan untuk menonaktifkan")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Hentikan", stopIntent)
            .build()
        startForeground(41, notification)
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (!running) startListening()
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("finder_active", "Pencarian HP", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun startListening() {
        val sampleRate = 16000
        val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) { stopSelf(); return }
        recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2)
        if (recorder?.state != AudioRecord.STATE_INITIALIZED) { stopSelf(); return }
        running = true
        recorder?.startRecording()
        thread(name = "clap-detector") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val buffer = ShortArray(min / 2)
            var lastClap = 0L
            var ambient = 0.0
            while (running) {
                val count = recorder?.read(buffer, 0, buffer.size) ?: -1
                if (count > 0) {
                    var sum = 0.0
                    for (i in 0 until count) { val v = buffer[i].toDouble(); sum += v * v }
                    val rms = sqrt(sum / count)
                    ambient = ambient * .94 + rms * .06
                    val now = System.currentTimeMillis()
                    if (!alarm && rms > maxOf(2100.0, ambient * 3.2) && now - lastClap > 850) {
                        lastClap = now
                        triggerAlarm()
                    }
                }
            }
        }
    }

    private fun triggerAlarm() {
        alarm = true
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val permitted = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, permitted, 0)
        tone = ToneGenerator(AudioManager.STREAM_ALARM, 90).also { it.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 12000) }
        if (flashEnabled) startFlash()
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(42, NotificationCompat.Builder(this, "finder_active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("HP ditemukan!")
            .setContentText("Alarm aktif. Buka aplikasi atau hentikan dari notifikasi.")
            .setPriority(NotificationCompat.PRIORITY_MAX).setOngoing(true).build())
    }

    private fun startFlash() {
        try {
            val camera = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cameraId = camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            val id = cameraId ?: return
            flashThread = thread(name = "flash-alert") {
                var on = false
                while (alarm && running) {
                    on = !on
                    try { camera.setTorchMode(id, on) } catch (_: Exception) { }
                    Thread.sleep(500)
                }
                try { camera.setTorchMode(id, false) } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        running = false
        alarm = false
        try { recorder?.stop() } catch (_: Exception) { }
        recorder?.release(); recorder = null
        tone?.stopTone(); tone?.release(); tone = null
        cameraId?.let { try { (getSystemService(Context.CAMERA_SERVICE) as CameraManager).setTorchMode(it, false) } catch (_: Exception) { } }
        getSystemService(NotificationManager::class.java).cancel(42)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
