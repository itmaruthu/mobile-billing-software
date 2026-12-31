package com.vaaikanakku.core

/** 12,34,567 with the Indian grouping; paise only when there are any. */
fun rupees(paise: Long): String {
    val r = (kotlin.math.abs(paise) / 100).toString()
    val head = r.dropLast(3)
    val grouped = if (head.isEmpty()) r else head.reversed().chunked(2).joinToString(",").reversed() + "," + r.takeLast(3)
    val p = kotlin.math.abs(paise) % 100
    return (if (paise < 0) "-" else "") + "₹" + grouped + if (p > 0) "." + p.toString().padStart(2, '0') else ""
}

/** 1500 -> 1½, 250 -> ¼, 1234 -> 1.234 */
fun quantity(milli: Long): String {
    val whole = milli / 1000
    val f = when (milli % 1000) { 0L -> ""; 250L -> "¼"; 500L -> "½"; 750L -> "¾"; else -> return milli.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString() }
    return if (whole == 0L && f.isNotEmpty()) f else "$whole$f"
}

/** "2.5" to 2500; null unless it is a plain quantity above zero. */
fun milli(text: String): Long? {
    val t = text.trim()
    if (!Regex("\\d{1,5}(\\.\\d{1,3})?|\\.\\d{1,3}").matches(t)) return null
    return t.toBigDecimal().movePointRight(3).toLong().takeIf { it > 0 }
}

/** For typing in a field: 2500 to "2.5". */
fun plain(thousandths: Long): String = thousandths.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString()
fun plainRupees(paise: Long): String = if (paise % 100 == 0L) (paise / 100).toString() else paise.toBigDecimal().movePointLeft(2).toPlainString()

/** Items for a search box, best first. An empty search gives the best sellers. */
fun search(items: Collection<Item>, text: String, limit: Int = 40): List<Item> {
    val q = fold(text)
    val bySale = items.sortedWith(compareByDescending<Item> { it.sold }.thenBy { it.id })
    if (q.isEmpty()) return bySale.take(limit)
    val qs = sound(text)
    fun rank(i: Item): Int {
        val raw = listOf(i.ta, i.en) + i.aliases
        val names = raw.map(::fold)
        val sounds = if (qs.length > 1) raw.map(::sound) else emptyList()
        return when {
            names.any { it == q } -> 0
            names.any { it.startsWith(q) } -> 1
            names.any { q in it } -> 2
            sounds.any { it == qs } -> 3                                 // "sakkarai", "thuvaram paruppu"
            sounds.any { it.startsWith(qs) } -> 4
            sounds.any { " $qs" in it } -> 5
            q.length > 3 && names.any { distance(it, q) < .34 } -> 6
            qs.length > 3 && sounds.any { distance(it, qs) < .34 || distance(it.take(qs.length), qs) < .26 } -> 7
            qs.length > 3 && sounds.any { qs in it } -> 8
            else -> 9
        }
    }
    val hits = bySale.map { it to rank(it) }.filter { it.second < 9 }.sortedBy { it.second }
    // guesses only when nothing fits, so that they do not push good answers off the screen
    return (hits.filter { it.second < 6 }.ifEmpty { hits }).map { it.first }.take(limit)
}
