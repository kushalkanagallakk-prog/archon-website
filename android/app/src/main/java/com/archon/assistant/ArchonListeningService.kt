package com.archon.assistant

import ai.picovoice.porcupine.PorcupineManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.Locale

class ArchonListeningService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var porcupineManager: PorcupineManager? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var handlingCommand = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initialiseTextToSpeech()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground("Preparing on-device wake-word detection…")
        startWakeWordEngine()
        return START_STICKY
    }

    private fun startAsForeground(message: String) {
        val notification = buildNotification(message)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startWakeWordEngine() {
        if (porcupineManager != null) return
        val preferences = getSharedPreferences("archon_private_settings", MODE_PRIVATE)
        val accessKey = preferences.getString("picovoice_access_key", "").orEmpty()

        if (accessKey.isBlank()) {
            updateNotification("Setup needed: add your Picovoice AccessKey in ARCHON.")
            stopSelf()
            return
        }

        val models = arrayOf(
            "wakewords/hey_archon_android.ppn",
            "wakewords/archon_android.ppn"
        )
        val assetsPresent = models.all { path -> runCatching { assets.open(path).use { } }.isSuccess }
        if (!assetsPresent) {
            updateNotification("Setup needed: add both ARCHON wake-word model files.")
            stopSelf()
            return
        }

        try {
            porcupineManager = PorcupineManager.Builder()
                .setAccessKey(accessKey)
                .setKeywordPaths(models)
                .build(applicationContext) { keywordIndex ->
                    mainHandler.post { onWakeWordDetected(keywordIndex) }
                }
            porcupineManager?.start()
            updateNotification("Listening for “Hey Archon” or “Archon”")
        } catch (error: Exception) {
            updateNotification("Wake-word engine could not start: " + (error.localizedMessage ?: "check setup"))
            stopSelf()
        }
    }

    private fun onWakeWordDetected(keywordIndex: Int) {
        if (handlingCommand) return
        handlingCommand = true
        try {
            porcupineManager?.stop()
        } catch (_: Exception) {
            // The engine may already be stopping.
        }
        updateNotification(
            if (keywordIndex == 0) "“Hey Archon” detected — listening for your command"
            else "“Archon” detected — listening for your command"
        )
        textToSpeech?.speak("Yes?", TextToSpeech.QUEUE_FLUSH, null, "archon_wake")
        mainHandler.postDelayed({ beginCommandRecognition() }, 850L)
    }

    private fun beginCommandRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            finishCommand(null)
            return
        }
        try {
            speechRecognizer = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }

            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    updateNotification("ARCHON is listening to your command")
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onError(error: Int) { finishCommand(null) }
                override fun onResults(results: Bundle?) {
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    finishCommand(heard)
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val recognitionIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            speechRecognizer?.startListening(recognitionIntent)
        } catch (_: Exception) {
            finishCommand(null)
        }
    }

    private fun finishCommand(transcript: String?) {
        if (!handlingCommand) return
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null

        if (!transcript.isNullOrBlank()) {
            updateNotification("Command heard: " + transcript.take(90))
            textToSpeech?.speak(
                "I heard: $transcript. Your voice connection is working. The AI brain and phone actions are the next development stage.",
                TextToSpeech.QUEUE_FLUSH, null, "archon_response"
            )
        } else {
            updateNotification("I could not understand that. Returning to wake-word listening.")
            textToSpeech?.speak(
                "Sorry, I didn't catch that. Please try again.",
                TextToSpeech.QUEUE_FLUSH, null, "archon_response"
            )
        }

        mainHandler.postDelayed({
            handlingCommand = false
            try {
                porcupineManager?.start()
                updateNotification("Listening for “Hey Archon” or “Archon”")
            } catch (error: Exception) {
                updateNotification("Listening stopped: " + (error.localizedMessage ?: "restart ARCHON"))
            }
        }, 3500L)
    }

    private fun initialiseTextToSpeech() {
        textToSpeech = TextToSpeech(applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = textToSpeech?.setLanguage(Locale("en", "IN"))
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    textToSpeech?.setLanguage(Locale.US)
                }
                textToSpeech?.setSpeechRate(0.96f)
                textToSpeech?.setPitch(1.0f)
            }
        }
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ARCHON:WakeWord").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            wakeLock = null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "ARCHON listening", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when ARCHON is monitoring for its wake phrases."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopServiceIntent = PendingIntent.getService(
            this, 1, Intent(this, ArchonListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("ARCHON is active")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopServiceIntent)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onDestroy() {
        try {
            porcupineManager?.stop()
        } catch (_: Exception) {
            // Ignore shutdown errors.
        }
        porcupineManager?.delete()
        porcupineManager = null
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        if (wakeLock?.isHeld == true) wakeLock?.release()
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.archon.assistant.action.START"
        const val ACTION_STOP = "com.archon.assistant.action.STOP"
        private const val CHANNEL_ID = "archon_listening_channel"
        private const val NOTIFICATION_ID = 4101
    }
}
