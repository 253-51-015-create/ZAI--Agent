package com.zai.agent.core

import java.util.Locale

/**
 * Banglish ↔ Bangla transliteration for typing messages.
 * If user says a message in Banglish ("kemon acho"), ZAI types proper
 * Bangla in the target app; if user explicitly says "in banglish" or
 * "english e", it types the romanized text as-is.
 */
object Banglish {

    // most common phonetic chunks, longest first
    private val map = listOf(
        "kemon acho" to "কেমন আছো", "kemon aso" to "কেমন আসো",
        "bhalo achi" to "ভালো আছি", "ki khobor" to "কি খবর",
        "korecho" to "করেছো", "korchi" to "করছি", "korbo" to "করব",
        "dhonnobad" to "ধন্যবাদ", "thanks" to "ধন্যবাদ",
        "khabar khaila" to "খাবার খাইলা", "khaile" to "খাইলা",
        "bhalobashi" to "ভালোবাসি", "valobashi" to "ভালোবাসি",
        "ashchi" to "আসছি", "jaitesi" to "যাইতেসি", "jai" to "যাই",
        "ashbo" to "আসব", "dao" to "দাও", "dibo" to "দিব",
        "ache" to "আছে", "acho" to "আছো", "ami" to "আমি", "tumi" to "তুমি",
        "apni" to "আপনি", "kemon" to "কেমন", "bhalo" to "ভালো",
        "kotha" to "কথা", "bolo" to "বলো", "shono" to "শোনো",
        "ajke" to "আজকে", "kalke" to "কালকে", "ekhon" to "এখন",
        "ghum" to "ঘুম", "khawa" to "খাওয়া", "jabe" to "যাবে",
        "kothay" to "কোথায়", "kobe" to "কবে", "keno" to "কেন"
    ).sortedByDescending { it.first.length }

    fun toBangla(text: String): String {
        var out = text
        for ((roman, bn) in map) out = out.replace(Regex("\\b${Regex.escape(roman)}\\b", RegexOption.IGNORE_CASE), bn)
        return out
    }

    fun isBanglish(text: String): Boolean {
        val hasBangla = text.any { it.code in 0x0980..0x09FF }
        if (hasBangla) return false
        val t = text.lowercase(Locale.ROOT)
        return map.any { (r, _) -> t.contains(r) }
    }
}
