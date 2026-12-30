package com.kinetix.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.kinetix.app.KinetixApp
import com.kinetix.app.MainActivity
import com.kinetix.app.R
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.ui.components.JarvisState
import com.kinetix.app.ui.overlay.OverlayController
import com.kinetix.app.util.ChimePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Pluggable wake-word interface so offline engines (Porcupine / Vosk) can be swapped in cleanly.
 */
interface WakeWordEngine {
    fun start(wakePhrase: String, languageTag: String)
    fun stop()
}

/**
 * Lightweight foreground microphone service listening for "Hey Kinetix"
 * (or custom wake phrase), automatically pausing during phone calls.
 */
class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var recognizer: SpeechRecognizer? = null
    private var isListeningForCommand = false
    private var isDestroyed = false
    private var wakePhrase = "hey kinetix"
    private var languageTag = "en-IN"
    private var audioChime = true

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Listening for wake word…"))
        AgentRuntimeState.setWakeWordRunning(true)

        val app = application as? KinetixApp
        serviceScope.launch {
            app?.preferences?.settings?.collect { s ->
                wakePhrase = s.wakePhrase.trim().lowercase().ifEmpty { "hey kinetix" }
                languageTag = s.speechLanguage
                audioChime = s.audioChimeEnabled
            }
        }

        mainHandler.post { initAndStartLoop() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SUMMON_COMMAND -> {
                triggerCommandCapture()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isDestroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        recognizer = null
        AgentRuntimeState.setWakeWordRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isInPhoneCall(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun initAndStartLoop() {
        if (isDestroyed) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            AgentRuntimeState.setJarvisState(JarvisState.ERROR, "Speech recognizer unavailable")
            return
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (isListeningForCommand) {
                        AgentRuntimeState.setJarvisState(JarvisState.LISTENING, "Listening…")
                        OverlayController.updateVoicePill(JarvisState.LISTENING, "Listening…", 0.2f)
                    }
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    AgentRuntimeState.setAudioRms(normalized)
                    if (isListeningForCommand) {
                        OverlayController.updateVoicePill(JarvisState.LISTENING, "Listening…", normalized)
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    AgentRuntimeState.setAudioRms(0f)
                    isListeningForCommand = false
                    scheduleRestart(delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 450L)
                }

                override fun onResults(results: Bundle?) {
                    AgentRuntimeState.setAudioRms(0f)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull()?.trim().orEmpty()
                    handleSpeechResult(best)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (isListeningForCommand && partial.isNotEmpty()) {
                        AgentRuntimeState.setTranscript(partial)
                    } else if (!isListeningForCommand && partial.lowercase().contains(wakePhrase)) {
                        // Fast wake-word hit
                        triggerCommandCapture()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        startRecognizerPass()
    }

    private fun handleSpeechResult(text: String) {
        if (text.isEmpty()) {
            isListeningForCommand = false
            scheduleRestart(400L)
            return
        }

        if (isListeningForCommand) {
            isListeningForCommand = false
            AgentRuntimeState.setTranscript(text)
            AgentRuntimeState.emitVoiceCommand(text)
            (application as? KinetixApp)?.orchestrator?.executeCommand(text)
            scheduleRestart(1800L)
            return
        }

        val lower = text.lowercase()
        if (lower.contains(wakePhrase)) {
            val trailing = lower.substringAfter(wakePhrase).trim()
            if (trailing.length > 2) {
                if (audioChime) ChimePlayer.playWakeChime()
                AgentRuntimeState.setTranscript(trailing)
                (application as? KinetixApp)?.orchestrator?.executeCommand(trailing)
                scheduleRestart(1800L)
            } else {
                triggerCommandCapture()
            }
        } else {
            scheduleRestart(350L)
        }
    }

    private fun triggerCommandCapture() {
        val app = application as? KinetixApp
        if (audioChime) ChimePlayer.playWakeChime()
        isListeningForCommand = true
        AgentRuntimeState.setJarvisState(JarvisState.LISTENING, "Listening…")
        if (app != null) {
            serviceScope.launch {
                val s = app.preferences.settings.first()
                if (s.floatingPillEnabled) {
                    OverlayController.showVoicePill(
                        context = this@WakeWordService,
                        prefs = app.preferences,
                        onTapSummon = { triggerCommandCapture() },
                        onStopDismiss = { app.orchestrator.stop() }
                    )
                    OverlayController.updateVoicePill(JarvisState.LISTENING, "Listening…", 0.25f)
                }
            }
        }
        mainHandler.post {
            runCatching { recognizer?.cancel() }
            startRecognizerPass()
        }
    }

    private fun startRecognizerPass() {
        if (isDestroyed) return
        if (isInPhoneCall()) {
            scheduleRestart(2500L)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
        }
        runCatching { recognizer?.startListening(intent) }.onFailure {
            scheduleRestart(1200L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (isDestroyed) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startRecognizerPass() }, delayMs)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_wake),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("KINETIX Wake Word")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Mute", stopIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "kinetix_wake_channel"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.kinetix.app.action.STOP_WAKE"
        const val ACTION_SUMMON_COMMAND = "com.kinetix.app.action.SUMMON_COMMAND"

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
