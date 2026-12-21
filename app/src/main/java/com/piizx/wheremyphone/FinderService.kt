package com.piizx.wheremyphone

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import kotlin.concurrent.thread
import kotlin.math.sqrt
import java.util.Locale

class FinderService : Service() {
    @Volatile private var running = false
    @Volatile private var alarm = false
    private var recorder: AudioRecord? = null
    private var tone: ToneGenerator? = null
    private var flashEnabled = false
    private var cameraId: String? = null
    private var speech: SpeechRecognizer? = null
    private var wakeName = "HP saya"
    private val handler = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_ALARM") { stopAlarm(); return START_STICKY }
        if (intent?.action == "STOP_SERVICE") { stopSelf(); return START_NOT_STICKY }
        flashEnabled = intent?.getBooleanExtra("flash", true) ?: flashEnabled
        wakeName = intent?.getStringExtra("wake_name")?.trim()?.takeIf { it.isNotEmpty() } ?: wakeName
        createChannel()
        val stopIntent = PendingIntent.getService(this, 7, Intent(this, FinderService::class.java).setAction("STOP_SERVICE"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "finder_active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Where my phone? aktif")
            .setContentText("Mendengarkan tepukan dan nama HP: $wakeName")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Matikan pencarian", stopIntent)
            .build()
        startForeground(41, notification)
        if (!running) {
            running = true
            startClapDetector()
            startVoiceRecognition()
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("finder_active", "Pencarian HP", NotificationManager.IMPORTANCE_LOW))
            manager.createNotificationChannel(NotificationChannel("finder_alarm", "Alarm pencarian", NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(true)
            })
        }
    }

    private fun startClapDetector() {
        val sampleRate = 16000
        val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return
        try {
            recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2)
            if (recorder?.state != AudioRecord.STATE_INITIALIZED) return
            recorder?.startRecording()
        } catch (_: SecurityException) { return }
        thread(name = "clap-detector") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val buffer = ShortArray(min / 2)
            var lastClap = 0L
            var ambient = 0.0
            while (running) {
                val count = try { recorder?.read(buffer, 0, buffer.size) ?: -1 } catch (_: Exception) { -1 }
                if (count > 0) {
                    var sum = 0.0
                    for (i in 0 until count) { val v = buffer[i].toDouble(); sum += v * v }
                    val rms = sqrt(sum / count)
                    ambient = ambient * .94 + rms * .06
                    val now = System.currentTimeMillis()
                    if (!alarm && rms > maxOf(2100.0, ambient * 3.2) && now - lastClap > 1100) {
                        lastClap = now
                        triggerAlarm("Tepukan terdeteksi")
                    }
                }
            }
        }
    }

    private fun startVoiceRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        try {
            speech = if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this))
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this)
            speech?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { scheduleRecognition() }
                override fun onError(error: Int) { scheduleRecognition() }
                override fun onResults(results: android.os.Bundle?) { inspectSpeech(results); scheduleRecognition() }
                override fun onPartialResults(partialResults: android.os.Bundle?) { inspectSpeech(partialResults) }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            })
            scheduleRecognition(250)
        } catch (_: Exception) { speech = null }
    }

    private fun scheduleRecognition(delay: Long = 700) {
        handler.postDelayed({
            if (!running || alarm) return@postDelayed
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                speech?.startListening(intent)
            } catch (_: Exception) { scheduleRecognition(1800) }
        }, delay)
    }

    private fun inspectSpeech(bundle: android.os.Bundle?) {
        val phrases = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val target = wakeName.lowercase(Locale.ROOT).trim()
        if (target.length < 2) return
        if (phrases.any { it.lowercase(Locale.ROOT).contains(target) }) triggerAlarm("Nama HP terdeteksi")
    }

    private fun triggerAlarm(reason: String) {
        if (alarm) return
        alarm = true
        handler.post { try { speech?.cancel() } catch (_: Exception) { } }
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try { audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) } catch (_: Exception) { }
        tone = ToneGenerator(AudioManager.STREAM_ALARM, 85).also { it.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 12000) }
        if (flashEnabled) startFlash()
        val stopAlarm = PendingIntent.getService(this, 8, Intent(this, FinderService::class.java).setAction("STOP_ALARM"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val openAlarm = PendingIntent.getActivity(this, 9, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "finder_alarm")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("AKU DI SINI! • $wakeName")
            .setContentText("$reason — ketuk untuk membuka layar alarm")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(openAlarm, true)
            .setContentIntent(openAlarm)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "HENTIKAN ALARM", stopAlarm)
            .build()
        getSystemService(NotificationManager::class.java).notify(42, notification)
        try { startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) } catch (_: Exception) { }
    }

    private fun startFlash() {
        try {
            val camera = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cameraId = camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            val id = cameraId ?: return
            thread(name = "flash-alert") {
                var on = false
                while (alarm && running) {
                    on = !on
                    try { camera.setTorchMode(id, on) } catch (_: Exception) { }
                    Thread.sleep(650)
                }
                try { camera.setTorchMode(id, false) } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
    }

    private fun stopAlarm() {
        alarm = false
        tone?.stopTone(); tone?.release(); tone = null
        cameraId?.let { try { (getSystemService(Context.CAMERA_SERVICE) as CameraManager).setTorchMode(it, false) } catch (_: Exception) { } }
        getSystemService(NotificationManager::class.java).cancel(42)
        handler.post { scheduleRecognition(500) }
    }

    override fun onDestroy() {
        running = false
        alarm = false
        handler.removeCallbacksAndMessages(null)
        try { speech?.cancel(); speech?.destroy() } catch (_: Exception) { }
        speech = null
        try { recorder?.stop() } catch (_: Exception) { }
        recorder?.release(); recorder = null
        tone?.stopTone(); tone?.release(); tone = null
        cameraId?.let { try { (getSystemService(Context.CAMERA_SERVICE) as CameraManager).setTorchMode(it, false) } catch (_: Exception) { } }
        getSystemService(NotificationManager::class.java).cancel(42)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
