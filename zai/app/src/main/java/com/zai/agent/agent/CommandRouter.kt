package com.zai.agent.agent

import com.zai.agent.ZaiApp
import com.zai.agent.ZaiEvent
import com.zai.agent.core.Banglish
import com.zai.agent.core.ChatIntents
import com.zai.agent.core.Resolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale
import java.text.SimpleDateFormat

/**
 * Brain-stem. Interprets each command (EN / BN / Banglish), performs device
 * actions directly; everything else goes to the LLM brain if internet is on.
 * All replies are TEXT (shown in the ZAI chat UI), no TTS.
 */
class CommandRouter(private val context: android.content.Context) {

    private val llm = com.zai.agent.llm.LlmBrain()
    private val scope = CoroutineScope(Dispatchers.Default)

    fun route(raw: String) {
        val t = raw.lowercase(Locale.ROOT).trim()
        if (t.isEmpty()) return

        // shutdown
        if (match(t, listOf("shut zai", "so jao", "bondho koro", "sleep", "bye zai", "stop zai"))) {
            reply("ZAI off. Bolle abar jagaibo / say 'ZAI' to wake me again.")
            ZaiApp.bus.tryEmit(ZaiEvent.Sleep)
            return
        }

        // open app
        Regex("(?:open|khul|khoi|start|launch|chol)\\s+([a-z0-9\\s]+)").find(t)?.let { m ->
            val target = m.groupValues[1].trim()
            val pkg = Resolver.findApp(context, target)
            reply(if (pkg != null && Resolver.openApp(context, pkg))
                "✅ $target opened" else "❌ $target khuje pachchi na")
            return
        }

        // search
        Regex("(?:search|google|khojo|find on internet)\\s+(.+)").find(t)?.let { m ->
            Resolver.searchWeb(context, m.groupValues[1].trim())
            reply("🔍 Searching: ${m.groupValues[1].trim()}")
            return
        }

        // find file
        Regex("(?:find file|file khujo|file dao|locate file)\\s*(.+)").find(t)?.let { m ->
            val files = Resolver.findFile(context, m.groupValues[1].trim())
            reply(if (files.isEmpty()) "❌ Kono file paoa jay nai"
            else "📂 ${files.size} files:\n" + files.take(5).joinToString("\n") { it.name })
            return
        }

        // call
        Regex("(?:call|phone dhor|dial)\\s+([a-z0-9+\\s]+?)\\s*(?:koro|dao)?$").find(t)?.let { m ->
            val who = m.groupValues[1].trim()
            val number = if (who.any { it.isDigit() }) who
            else Resolver.resolveContact(context, who)
            if (number != null && context is android.app.Activity) {
                runCatching {
                    context.startActivity(android.content.Intent(
                        android.content.Intent.ACTION_CALL,
                        android.net.Uri.parse("tel:${number.filter { it.isDigit() || it == '+' }}")
                    ))
                }
                reply("📞 Calling $who")
            } else reply("❌ '$who' contacts e paoa jay nai")
            return
        }

        // whatsapp / messenger message
        Regex("(?:whatsapp|watsap|whatsap)\\s+(?:message|msg|sms)\\s+(?:to\\s+)?(\\S+)(?:\\s+(?:saying|bol|lekh|likho)\\s+(.+))?").find(t)?.let { m ->
            val to = m.groupValues[1]
            var msg = m.groupValues[2].ifBlank { "" }
            if (msg.isNotEmpty() && !t.contains("in english") && Banglish.isBanglish(msg)) {
                msg = Banglish.toBangla(msg)
            }
            val phone = Resolver.resolveContact(context, to)
            val ok = ChatIntents.whatsapp(context, phone, msg.ifBlank { " " })
            reply(if (ok) "💬 WhatsApp khola hoise — message likha hoise, send chapo:\n\"$msg\""
            else "❌ WhatsApp open korte parchi na")
            return
        }

        Regex("(?:messenger|msgr)\\s+(?:message|msg)\\s+(.+)").find(t)?.let { m ->
            var msg = m.groupValues[1]
            if (Banglish.isBanglish(msg)) msg = Banglish.toBangla(msg)
            val ok = ChatIntents.messenger(context, msg)
            reply(if (ok) "💬 Messenger khola hoise, send chapo:\n\"$msg\"" else "❌ Messenger paoa jay nai")
            return
        }

        // screen hands
        val hands = ZaiAccessibilityService.instance
        when {
            match(t, listOf("scroll down", "niche jao", "niche nao", "scroll kor")) -> {
                hands?.scrollDown(); reply("⬇️ Scrolled down"); return
            }
            match(t, listOf("scroll up", "upor jao", "upor utho")) -> {
                hands?.scrollUp(); reply("⬆️ Scrolled up"); return
            }
            match(t, listOf("go back", "back dao", "pichone jao")) -> { hands?.goBack(); reply("⬅️ Back"); return }
            match(t, listOf("go home", "home e jao")) -> { hands?.goHome(); reply("🏠 Home"); return }
        }

        Regex("(?:tap|click|chapo|press)\\s+(.+)").find(t)?.let { m ->
            val label = m.groupValues[1].trim()
            reply(if (hands?.tapByText(label) == true) "✅ Tapped '$label'" else "❌ '$label' paoa jay nai on screen")
            return
        }

        Regex("(?:type|likho|write)\\s+(.+)").find(t)?.let { m ->
            var txt = m.groupValues[1]
            if (Banglish.isBanglish(txt)) txt = Banglish.toBangla(txt)
            reply(if (hands?.type(txt) == true) "✍️ Typed: $txt" else "❌ Kono typing field focus kora nai")
            return
        }

        // alarm: "set alarm 7 30"
        Regex("(?:alarm|jagao)\\s+(\\d{1,2})\\D*(\\d{0,2})").find(t)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifBlank { "0" }.toInt()
            val ok = Resolver.setAlarm(context, h, min)
            reply(if (ok) "⏰ Alarm set: $h:${min.toString().padStart(2, '0')}" else "❌ Alarm set korte parchi na")
            return
        }

        // ---- everything else → LLM (talk about anything) ----
        scope.launch {
            val answer = llm.ask(raw)
                ?: "❌ Internet or LLM key nai. Settings e key diye din, or net on korun."
            reply(answer)
        }
    }

    private fun reply(text: String) = ZaiApp.bus.tryEmit(ZaiEvent.Reply(text))
    private fun match(t: String, keys: List<String>) = keys.any { t.contains(it) }
}
