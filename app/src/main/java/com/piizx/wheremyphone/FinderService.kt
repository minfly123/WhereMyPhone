package com.piizx.wheremyphone

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.*
import android.os.*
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
    private var alarmTrack: AudioTrack? = null
    private var flashEnabled = false
    private var cameraId: String? = null
    private var speech: SpeechRecognizer? = null
    private var wakeName = "HP saya"
    private val handler = Handler(Looper.getMainLooper())
    private val clapTimes = ArrayDeque<Long>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP_ALARM" -> { stopAlarm(); return START_STICKY }
            "STOP_SERVICE" -> { stopSelf(); return START_NOT_STICKY }
        }
        flashEnabled = intent?.getBooleanExtra("flash", true) ?: flashEnabled
        wakeName = intent?.getStringExtra("wake_name")?.trim()?.takeIf { it.isNotEmpty() } ?: wakeName
        createChannels()
        val stop = PendingIntent.getService(this, 7, Intent(this, FinderService::class.java).setAction("STOP_SERVICE"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "finder_active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Where my phone? aktif")
            .setContentText("Siaga: tepuk tangan dan nama $wakeName")
            .setOngoing(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Matikan", stop).build()
        startForeground(41, notification)
        if (!running) { running = true; startClapDetector(); startVoiceRecognition() }
        return START_STICKY
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("finder_active", "Pencarian HP", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel("finder_alarm_v2", "Alarm pencarian", NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(true)
            })
        }
    }

    // Three distinct sharp transients are required; a single drop/impact cannot trigger.
    private fun startClapDetector() {
        val rate = 16000
        val minBytes = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBytes <= 0) return
        try {
            recorder = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBytes * 2, 4096))
            if (recorder?.state != AudioRecord.STATE_INITIALIZED) return
            recorder?.startRecording()
        } catch (_: Exception) { return }
        thread(name = "clap-detector") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val buffer = ShortArray(1024)
            var ambient = 700.0
            var last = 0L
            while (running) {
                val n = try { recorder?.read(buffer, 0, buffer.size) ?: -1 } catch (_: Exception) { -1 }
                if (n <= 0 || alarm) continue
                var sum = 0.0
                var peak = 0
                for (i in 0 until n) {
                    val sample = buffer[i].toInt()
                    peak = maxOf(peak, kotlin.math.abs(sample))
                    sum += sample.toDouble() * sample
                }
                val rms = sqrt(sum / n)
                ambient = ambient * .985 + rms * .015
                val now = System.currentTimeMillis()
                val transient = peak >= 10500 && rms >= maxOf(1700.0, ambient * 2.7) && peak / maxOf(1.0, rms) >= 3.0
                if (transient && now - last > 170) {
                    last = now
                    clapTimes.addLast(now)
                    while (clapTimes.isNotEmpty() && now - clapTimes.first() > 1700) clapTimes.removeFirst()
                    if (clapTimes.size >= 3) {
                        val times = clapTimes.toList()
                        val gaps = times.zipWithNext { a, b -> b - a }.takeLast(2)
                        if (gaps.all { it in 180..700 }) {
                            clapTimes.clear()
                            triggerAlarm("Tiga tepukan terdeteksi")
                        }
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
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { scheduleRecognition(500) }
                override fun onError(error: Int) { scheduleRecognition(1200) }
                override fun onResults(results: Bundle?) { inspectSpeech(results); scheduleRecognition(600) }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            scheduleRecognition(500)
        } catch (_: Exception) { speech = null }
    }

    private fun scheduleRecognition(delay: Long) {
        handler.postDelayed({
            if (!running || alarm) return@postDelayed
            try {
                val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                speech?.startListening(request)
            } catch (_: Exception) { scheduleRecognition(1800) }
        }, delay)
    }

    private fun normalize(s: String) = s.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().replace(Regex("\\s+"), " ")

    private fun inspectSpeech(bundle: Bundle?) {
        val target = normalize(wakeName)
        if (target.length < 3) return
        val phrases = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val match = phrases.any { phrase ->
            val heard = normalize(phrase)
            heard == target || heard.startsWith("$target ") || heard.endsWith(" $target") || heard.contains(" $target ")
        }
        if (match) triggerAlarm("Nama panggilan HP terdeteksi")
    }

    private fun triggerAlarm(reason: String) {
        if (alarm || !running) return
        alarm = true
        handler.post {
            try { speech?.cancel() } catch (_: Exception) { }
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            try { audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) } catch (_: Exception) { }
            startAlarmSfx()
            if (flashEnabled) startFlash()
            val stop = PendingIntent.getService(this, 8, Intent(this, FinderService::class.java).setAction("STOP_ALARM"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val open = PendingIntent.getActivity(this, 9, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(this, "finder_alarm_v2")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("AKU DI SINI! • $wakeName")
                .setContentText("$reason — bunyi berulang sampai dihentikan")
                .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(open, true).setContentIntent(open).setOngoing(true)
                .addAction(android.R.drawable.ic_media_pause, "SAYA SUDAH MENEMUKANNYA", stop).build()
            getSystemService(NotificationManager::class.java).notify(42, notification)
            try { startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) } catch (_: Exception) { }
        }
    }

    private fun startAlarmSfx() {
        try {
            val sampleRate = 22050
            val samples = ShortArray(sampleRate * 3)
            for (i in samples.indices) {
                val seconds = i.toDouble() / sampleRate
                val phase = seconds % 1.0
                val frequency = if (phase < 0.5) 880.0 else 660.0
                val local = phase % 0.5
                val envelope = minOf(1.0, local / 0.035, (0.5 - local) / 0.035).coerceAtLeast(0.0)
                val wave = kotlin.math.sin(2.0 * Math.PI * frequency * seconds)
                samples[i] = (wave * envelope * 29000.0).toInt().toShort()
            }
            val track = AudioTrack(AudioManager.STREAM_ALARM, sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, samples.size * 2, AudioTrack.MODE_STATIC)
            track.write(samples, 0, samples.size)
            track.setLoopPoints(0, samples.size, -1)
            track.setVolume(1.0f)
            alarmTrack = track
            track.play()
        } catch (_: Exception) { }
    }

    private fun startFlash() {
        try {
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cameraId = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            val id = cameraId ?: return
            thread(name = "flash-alert") {
                var on = false
                while (alarm && running) {
                    on = !on
                    try { manager.setTorchMode(id, on) } catch (_: Exception) { }
                    Thread.sleep(450)
                }
                try { manager.setTorchMode(id, false) } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
    }

    private fun stopAlarm() {
        alarm = false
        try { alarmTrack?.pause(); alarmTrack?.flush(); alarmTrack?.release() } catch (_: Exception) { }
        alarmTrack = null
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
        try { recorder?.stop(); recorder?.release() } catch (_: Exception) { }
        recorder = null
        try { alarmTrack?.pause(); alarmTrack?.flush(); alarmTrack?.release() } catch (_: Exception) { }
        alarmTrack = null
        cameraId?.let { try { (getSystemService(Context.CAMERA_SERVICE) as CameraManager).setTorchMode(it, false) } catch (_: Exception) { } }
        getSystemService(NotificationManager::class.java).cancel(42)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}