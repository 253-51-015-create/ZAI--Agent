package com.zai.agent

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ZAI chat screen: shows voice command replies as text, lets you type
 * commands manually too, and holds LLM settings.
 */
class MainActivity : Activity() {

    private lateinit var chat: TextView
    private lateinit var input: EditText
    private val history = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = TextView(this).apply {
            setPadding(32, 32, 32, 32); textSize = 15f; setTextColor(0xFFEAEAF0.toInt())
            text = "ZAI ready. Say \"ZAI\" to wake me.\n\n"
        }
        input = EditText(this).apply { hint = "Type a command or just talk…" }
        val send = Button(this).apply {
            text = "Send"; setOnClickListener { onSend() }
        }
        val root = ScrollView(this).apply {
            setBackgroundColor(0xFF0E0E16.toInt())
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(24, 48, 24, 24)
                addView(Button(this@MainActivity).apply {
                    text = "⚙ Permissions (mic / accessibility)"
                    setOnClickListener { requestPerms() }
                })
                addView(Button(this@MainActivity).apply {
                    text = "🧠 LLM settings (API key)"
                    setOnClickListener { promptLlm() }
                })
                addView(Button(this@MainActivity).apply {
                    text = "▶ Start / Stop ZAI service"
                    setOnClickListener { toggleService() }
                })
                addView(chat)
                addView(input)
                addView(send)
            })
        }
        setContentView(root)

        CoroutineScope(Dispatchers.Main).launch {
            ZaiApp.bus.events.collect { e ->
                when (e) {
                    is ZaiEvent.Reply -> append("ZAI: ${e.text}")
                    is ZaiEvent.WakeWord -> append("🔊 Wake word detected — session open")
                    is ZaiEvent.Command -> append("You: ${e.text}")
                    is ZaiEvent.Sleep -> append("😴 ZAI sleeping")
                }
            }
        }
    }

    private fun onSend() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.setText("")
        append("You: $text")
        com.zai.agent.agent.CommandRouter(this).route(text)
    }

    private fun append(line: String) {
        history.append(line).append("\n\n")
        chat.text = history.toString()
    }

    private fun requestPerms() {
        requestPermissions(arrayOf(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS
        ), 1)
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun promptLlm() {
        val p = getSharedPreferences("zai", 0)
        val et = EditText(this).apply {
            hint = "API key (leave empty to keep existing)"
            setText(p.getString("llm_key", ""))
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("LLM settings")
            .setMessage("Any OpenAI-compatible API.\nURL examples:\nOpenAI: https://api.openai.com/v1\nGroq: https://api.groq.com/openai/v1\nOpenRouter: https://openrouter.ai/api/v1")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                p.edit().putString("llm_key", et.text.toString().trim()).apply()
                Toast.makeText(this, "Key saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleService() {
        if (android.provider.Settings.canDrawOverlays(this) || true) {
            startForegroundService(
                Intent(this, com.zai.agent.agent.ZaiForegroundService::class.java)
            )
            Toast.makeText(this, "ZAI listening…", Toast.LENGTH_SHORT).show()
        }
    }
}
