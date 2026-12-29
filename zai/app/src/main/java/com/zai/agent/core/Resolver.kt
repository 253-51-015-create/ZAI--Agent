package com.zai.agent.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import java.io.File
import java.util.Locale

/** Fuzzy app / contact / file resolution + device actions. */
object Resolver {

    private val aliases = mapOf(
        "watsap" to "com.whatsapp", "whatsapp" to "com.whatsapp", "whatsap" to "com.whatsapp",
        "messenger" to "com.facebook.orca", "messeger" to "com.facebook.orca",
        "facebook" to "com.facebook.katana", "fb" to "com.facebook.katana",
        "youtube" to "com.google.android.youtube", "instagram" to "com.instagram.android",
        "gmail" to "com.google.android.gm", "camera" to "com.android.camera2",
        "phone" to "com.android.dialer", "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps", "telegram" to "org.telegram.messenger"
    )

    fun findApp(ctx: Context, spoken: String): String? {
        val s = spoken.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        aliases[s]?.let { return it }
        val pm = ctx.packageManager
        var best: Pair<Int, String>? = null
        for (app in pm.getInstalledApplications(0)) {
            val label = pm.getApplicationLabel(app).toString().lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]"), "")
            if (label.isEmpty()) continue
            val score = when {
                label == s -> 100
                label.contains(s) && s.length >= 3 -> 80
                label.startsWith(s) && s.length >= 3 -> 70
                else -> 0
            }
            if (score > (best?.first ?: 0)) best = score to app.packageName
        }
        return best?.second
    }

    fun resolveContact(ctx: Context, name: String): String? {
        val lower = name.lowercase(Locale.ROOT)
        ctx.contentResolver.query(
            android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            ), null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(1).lowercase(Locale.ROOT)
                if (n.contains(lower) || lower.contains(n)) return c.getString(0)
            }
        }
        return null
    }

    fun findFile(ctx: Context, query: String): List<File> {
        val q = query.lowercase(Locale.ROOT)
        val roots = listOf(
            File("/storage/emulated/0/Download"),
            File("/storage/emulated/0/Documents"),
            File("/storage/emulated/0/DCIM"),
            File("/storage/emulated/0/Pictures"),
            File("/storage/emulated/0/Movies")
        )
        return roots.filter { it.exists() }.flatMap { r ->
            r.walkTopDown().filter { it.isFile && it.name.lowercase(Locale.ROOT).contains(q) }.take(15)
        }
    }

    fun openApp(ctx: Context, pkg: String): Boolean = runCatching {
        ctx.startActivity(
            ctx.packageManager.getLaunchIntentForPackage(pkg)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        )
    }.isSuccess

    fun searchWeb(ctx: Context, q: String) = openAppIntent(
        ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(q)}"))
    )

    fun openUrl(ctx: Context, url: String) = openAppIntent(
        ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url))
    )

    fun setAlarm(ctx: Context, hour: Int, minute: Int) = runCatching {
        ctx.startActivity(
            Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour); putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess

    private fun openAppIntent(ctx: Context, i: Intent): Boolean = runCatching {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

/** WhatsApp / Messenger message drafts (ZAI fills the box; user presses send). */
object ChatIntents {
    fun whatsapp(ctx: Context, phone: String?, message: String): Boolean = runCatching {
        val uri = phone?.let { Uri.parse("https://wa.me/${it.filter { c -> c.isDigit() }}") }
            ?: Uri.parse("smsto:")
        ctx.startActivity(
            Intent(Intent.ACTION_SENDTO, uri).apply {
                putExtra("sms_body", message); putExtra("chat", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.isSuccess

    fun messenger(ctx: Context, message: String): Boolean = runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, message)
                setPackage("com.facebook.orca")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.isSuccess
}
