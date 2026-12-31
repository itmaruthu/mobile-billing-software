package com.vaaikanakku.core

import java.text.Normalizer

/** Folds together letters that the recogniser and dialects mix up, so that near-spellings compare equal. */
fun fold(s: String): String {
    val t = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase()
    val b = StringBuilder(t.length)
    for (c in t) when (c) {
        'ழ', 'ள' -> b.append('ல')
        'ண', 'ந' -> b.append('ன')
        'ற' -> b.append('ர')
        'ஸ', 'ஷ', 'ஜ' -> b.append('ச')
        'ீ' -> b.append('ி')
        'ூ' -> b.append('ு')
        'ே' -> b.append('ெ')
        'ோ' -> b.append('ொ')
        'ஃ' -> {}
        else -> if (c in '\u0b80'..'\u0bff' || c in 'a'..'z' || c in '0'..'9' || c == ' ' || c == '.') b.append(c)
    }
    return DOUBLED.replace(b, "$1").replace("ெய்", "ை").trim(' ', '.')
}

private val DOUBLED = Regex("([க-ஹ])்\\1")

/** 0 = same, 1 = nothing in common. */
fun distance(a: String, b: String): Double {
    if (a == b) return 0.0
    if (a.isEmpty() || b.isEmpty()) return 1.0
    val d = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var diag = d[0]
        d[0] = i
        for (j in 1..b.length) {
            val up = d[j]
            d[j] = minOf(up + 1, d[j - 1] + 1, diag + if (a[i - 1] == b[j - 1]) 0 else 1)
            diag = up
        }
    }
    return d[b.length].toDouble() / maxOf(a.length, b.length)
}

private fun table(vararg rows: Pair<Long, String>) =
    rows.flatMap { (v, words) -> words.split(' ').map { fold(it) to v } }.toMap()

/** Spoken numbers, in thousandths. */
internal val NUMBERS = table(
    1000L to "ஒரு ஒன்று ஒண்ணு ஒன்னு ஒன்றே one", 2000L to "இரண்டு ரெண்டு இரண்டே ரெண்டே two", 3000L to "மூன்று மூணு மூன்றே மூணே three",
    4000L to "நான்கு நாலு நான்கே நாலே four", 5000L to "ஐந்து அஞ்சு ஐந்தே அஞ்சே five", 6000L to "ஆறு ஆறே six", 7000L to "ஏழு ஏழே seven",
    8000L to "எட்டு எட்டே eight", 9000L to "ஒன்பது ஒம்பது nine", 10_000L to "பத்து ten",
    11_000L to "பதினொன்று பதினொண்ணு eleven", 12_000L to "பன்னிரண்டு பன்னெண்டு twelve", 13_000L to "பதின்மூன்று பதிமூணு",
    14_000L to "பதினான்கு பதினாலு", 15_000L to "பதினைந்து பதினஞ்சு fifteen", 16_000L to "பதினாறு", 17_000L to "பதினேழு",
    18_000L to "பதினெட்டு", 19_000L to "பத்தொன்பது பத்தொம்பது",
    20_000L to "இருபது இருவது இருபத்தி twenty", 21_000L to "இருபத்தொன்று", 22_000L to "இருபத்திரண்டு", 25_000L to "இருபத்தைந்து இருபத்தஞ்சு", 30_000L to "முப்பது முப்பத்தி thirty",
    35_000L to "முப்பத்தைந்து முப்பத்தஞ்சு", 40_000L to "நாற்பது நாப்பது நாற்பத்தி forty", 45_000L to "நாற்பத்தைந்து நாப்பத்தஞ்சு",
    50_000L to "ஐம்பது அம்பது ஐம்பத்தி fifty", 55_000L to "ஐம்பத்தைந்து அம்பத்தஞ்சு", 60_000L to "அறுபது அறுவது அறுபத்தி sixty", 65_000L to "அறுபத்தைந்து அறுபத்தஞ்சு",
    70_000L to "எழுபது எழுவது எழுபத்தி seventy", 75_000L to "எழுபத்தைந்து எழுபத்தஞ்சு", 80_000L to "எண்பது எம்பது எண்பத்தி eighty", 85_000L to "எண்பத்தைந்து எம்பத்தஞ்சு",
    90_000L to "தொண்ணூறு தொன்னூறு தொண்ணூற்றி ninety", 95_000L to "தொண்ணூற்றைந்து தொண்ணூத்தஞ்சு",
    100_000L to "நூறு நூற்று நூத்தி hundred", 150_000L to "நூற்றைம்பது நூத்தம்பது", 200_000L to "இருநூறு இருநூற்று எரநூறு இருநூத்தி",
    300_000L to "முந்நூறு முன்னூறு முன்னூற்று முன்னூத்தி", 400_000L to "நானூறு நானூற்று நானூத்தி", 500_000L to "ஐநூறு ஐந்நூறு ஐநூற்று அஞ்ஞூறு ஐநூத்தி",
    600_000L to "அறுநூறு அறுநூற்று", 700_000L to "எழுநூறு எழுநூற்று", 750_000L to "எழுநூற்றைம்பது எழுநூத்தம்பது", 800_000L to "எண்ணூறு எண்ணூற்று", 900_000L to "தொள்ளாயிரம்",
    1_000_000L to "ஆயிரம் ஆயிரத்து thousand",
    500L to "அரை half", 250L to "கால்", 750L to "முக்கால்",
    1500L to "ஒன்றரை ஒண்ணரை ஒன்னரை", 2500L to "இரண்டரை ரெண்டரை", 3500L to "மூன்றரை மூணரை", 4500L to "நாலரை நான்கரை", 5500L to "ஐந்தரை அஞ்சரை",
    1250L to "ஒன்றேகால் ஒண்ணேகால்", 2250L to "இரண்டேகால் ரெண்டேகால்", 1750L to "ஒன்றேமுக்கால் ஒண்ணேமுக்கால்",
)

internal val UNITS: Map<String, Unit_> = listOf(
    Unit_.KG to "கிலோ கிலோகிராம் kg kgs kilo kilos", Unit_.G to "கிராம் கிராமு கிராம கிராமம் கிராம்ஸ் gram grams gm gms g", Unit_.L to "லிட்டர் லிட்டரு litre litres liter l",
    Unit_.ML to "மில்லி மில்லிலிட்டர் ml", Unit_.PC to "பாக்கெட் பாக்கெட்டு பீஸ் packet packets pack piece pieces pcs", Unit_.DOZEN to "டஜன் dozen",
).flatMap { (u, w) -> w.split(' ').map { fold(it) to u } }.toMap()

private fun set(words: String) = words.split(' ').map(::fold).toSet()
internal val SKIP = set("அப்புறம் அப்பறம் மற்றும் வேணும் வேண்டும் கொடுங்க குடுங்க கொடுங்கள் சார் அண்ணா அக்கா போடு போடுங்க போடுங்கள் சேர்த்து and please")
/** Said when the list is over. */
private val DONE = listOf("அவ்வளவுதான்", "அவ்வளவு தான்", "அவ்ளோதான்", "அவ்ளோ தான்", "அவ்ளவுதான்", "அவ்ளவு தான்").map(::fold)
internal fun withoutDone(s: String) = DONE.fold(s) { t, d -> if (fold(t).endsWith(d)) t.trimEnd(' ', '.', ',', '!').split(' ').dropLast(d.count { it == ' ' } + 1).joinToString(" ") else t }
/** True if [text] ends with "that is all". */
fun saysDone(text: String) = fold(text.trimEnd(' ', '.', ',', '!', '?')).let { t -> DONE.any { t.endsWith(it) } }

/**
 * "கிராம்" is often heard as "கிராம்பு", cloves. After an amount like 100 it is grams.
 * The bare forms are never an item, so they are always grams.
 */
internal val GRAM_LIKE = set("கிராம்பு கிராம்பூ கிராம்ப கிராம்பா grambu krambu kirambu")
internal val RUPEES = set("ரூபாய் ரூபா ரூவா rupees rupee rs")
internal val WORTH = set("ரூபாய்க்கு ரூபாக்கு ரூவாக்கு")
internal val REMOVE = set("வேண்டாம் வேணாம் cancel remove")

/** "இரண்டுகிலோ": the recogniser often writes number and unit as one word. */
internal val GLUED: Map<String, Pair<Long, Unit_>> by lazy {
    buildMap { for ((n, v) in NUMBERS) for ((u, x) in UNITS) if (u.length > 2 && n.length > 1) put(n + u, v to x) }
}

/** "rendu kilo", typed. Only for words in English letters. */
internal val NUMBERS_BY_SOUND by lazy { NUMBERS.filterKeys { !isLatin(it) }.mapKeys { sound(it.key) } }
internal val UNITS_BY_SOUND by lazy { UNITS.filterKeys { !isLatin(it) }.mapKeys { sound(it.key) } }

/** True for "கிராம்பு": one of its words is easily taken for a unit or a number. */
internal fun likeUnitOrNumber(name: String) = fold(name).split(' ').any { w -> w in GRAM_LIKE || (UNITS.keys + NUMBERS.keys).any { w == it } }
