package com.zai.agent

import android.app.Application
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

sealed interface ZaiEvent {
    data object WakeWord : ZaiEvent                 // user said "ZAI"
    data class Command(val text: String) : ZaiEvent // final transcription
    data class Reply(val text: String) : ZaiEvent   // show reply as text in chat
    data object Sleep : ZaiEvent                    // "shut ZAI"
}

class ZaiApp : Application() {
    override fun onCreate() { super.onCreate(); instance = this }

    companion object {
        lateinit var instance: ZaiApp
            private set
        val bus by lazy { Bus() }
    }

    class Bus {
        private val _events = MutableSharedFlow<ZaiEvent>(extraBufferCapacity = 32)
        val events: SharedFlow<ZaiEvent> = _events
        fun tryEmit(e: ZaiEvent) { _events.tryEmit(e) }
    }
}
