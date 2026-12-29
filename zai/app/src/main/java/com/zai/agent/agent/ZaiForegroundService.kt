package com.zai.agent.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.zai.agent.R
import com.zai.agent.ZaiApp
import com.zai.agent.ZaiEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * ZAI's heart — foreground mic service.
 * Wake word via Google SpeechRecognizer loop (no 50MB models needed).
 * After wake, session stays open for follow-ups until "shut ZAI".
 */
class ZaiForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recognizer: SpeechRecognizer? = null
    private var router: CommandRouter? = null
    private var sessionOpen = false

    override fun onCreate() {
        super.onCreate()
        startForeground(
            1001, notif("Say \"ZAI\" to wake me"),
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        )
        router = CommandRouter(this)
        observe()
        startListening()
    }

    private fun observe() = scope.launch {
        ZaiApp.bus.events.collect { e ->
            when (e) {
                is ZaiEvent.WakeWord -> {
                    sessionOpen = true
                    updateNotif("ZAI awake — bolun")
                }
                is ZaiEvent.Command -> router?.route(e.text)
                is ZaiEvent.Sleep -> { sessionOpen = false; updateNotif("Say \"ZAI\" to wake me") }
                is ZaiEvent.Reply -> updateNotif("ZAI — last: ${e.text.take(60)}")
            }
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            ZaiApp.bus.tryEmit(ZaiEvent.Reply("Google speech service nai / not available"))
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(listener)
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD,en-US")
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("bn-BD", "en-IN", "en-US"))
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            })
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: android.os.Bundle?) {
            val all = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: emptyList()
            val heard = all.firstOrNull()?.lowercase()?.trim().orEmpty()
            if (heard.isEmpty()) return restart()
            val isWake = !sessionOpen && WAKE.any { heard.contains(it) }
            if (isWake) {
                ZaiApp.bus.tryEmit(ZaiEvent.WakeWord)
                // strip wake word from the same utterance if a command follows
                val after = WAKE.fold(heard) { acc, w -> acc.replaceFirst(w, "").trim(Regex("[\\s,.!?]+")) }
                if (after.length > 2) ZaiApp.bus.tryEmit(ZaiEvent.Command(after))
            } else if (sessionOpen) {
                ZaiApp.bus.tryEmit(ZaiEvent.Command(heard))
            }
            restart()
        }
        override fun onPartialResults(p: android.os.Bundle?) {}
        override fun onError(error: Int) = restart()
        override fun onReadyForSpeech(params: android.os.Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
    }

    private fun restart() = recognizer?.let { r ->
        r.cancel()
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD,en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        })
    }

    private fun notif(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("zai", "ZAI", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "zai")
            .setContentTitle("ZAI listening").setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).build()
    }

    private fun updateNotif(text: String) {
        getSystemService(NotificationManager::class.java).notify(1001, notif(text))
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { recognizer?.destroy(); scope.cancel(); super.onDestroy() }

    companion object { val WAKE = listOf("zai", "zayed", "jarvis", "hey zai") }
}
