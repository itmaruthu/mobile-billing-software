package com.vaaikanakku.core

/**
 * How a word sounds, the same for Tamil letters and for Tamil typed in English letters:
 * "சர்க்கரை", "sakkarai" and "Sarkkarai" come out equal or nearly so. Only for comparing, never shown.
 */
fun sound(s: String): String {
    val b = StringBuilder(s.length)
    val t = fold(s)
    val latin = StringBuilder()
    fun endLatin() { if (latin.isNotEmpty()) { b.append(latinSound(latin.toString())); latin.clear() } }
    for ((i, c) in t.withIndex()) {
        if (c in 'a'..'z') { latin.append(c); continue }
        endLatin()
        val v = VOWELS[c] ?: SIGNS[c]
        when {
            v != null -> b.append(v)
            c == '்' -> {}
            c in CONSONANTS -> { b.append(CONSONANTS[c]); if (t.getOrNull(i + 1).let { it == null || it !in SIGNS && it != '்' }) b.append('a') }
            c.isDigit() || c == ' ' -> b.append(c)
        }
    }
    endLatin()
    return SAME.replace(b, "$1")
}

private val SAME = Regex("([a-z])\\1+")
private val CONSONANTS = mapOf('க' to 'k', 'ங' to 'n', 'ச' to 's', 'ஞ' to 'n', 'ட' to 't', 'ன' to 'n', 'த' to 't', 'ப' to 'p', 'ம' to 'm',
    'ய' to 'i', 'ர' to 'r', 'ல' to 'l', 'வ' to 'v', 'ஹ' to 'k')
private val VOWELS = mapOf('அ' to "a", 'ஆ' to "a", 'இ' to "i", 'ஈ' to "i", 'உ' to "u", 'ஊ' to "u", 'எ' to "i", 'ஏ' to "i", 'ஐ' to "ai", 'ஒ' to "u", 'ஓ' to "u", 'ஔ' to "av")
private val SIGNS = mapOf('ா' to "a", 'ி' to "i", 'ு' to "u", 'ெ' to "i", 'ை' to "ai", 'ொ' to "u", 'ௌ' to "av")

private val SPELLINGS = listOf(
    "zh" to "l", "sh" to "s", "ch" to "s", "th" to "t", "dh" to "t", "gh" to "k", "kh" to "k", "bh" to "p", "ph" to "p", "ck" to "k",
    "ou" to "av", "ow" to "av", "au" to "av", "ce" to "se", "ci" to "si", "x" to "ks",
)
private val LETTERS = mapOf('d' to 't', 'g' to 'k', 'c' to 'k', 'q' to 'k', 'h' to 'k', 'b' to 'p', 'f' to 'p', 'j' to 's', 'z' to 's', 'w' to 'v', 'y' to 'i', 'e' to 'i', 'o' to 'u')

private fun latinSound(s: String): String {
    var t = s
    for ((a, b) in SPELLINGS) t = t.replace(a, b)
    return t.map { LETTERS[it] ?: it }.joinToString("")
}

internal fun isLatin(s: String) = s.any { it in 'a'..'z' }
