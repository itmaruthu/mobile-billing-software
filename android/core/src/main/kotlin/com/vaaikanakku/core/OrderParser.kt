package com.vaaikanakku.core

/** One thing the shopkeeper asked for, before prices are applied. */
data class Heard(
    val said: String,
    val itemId: Long? = null,
    val options: List<Long> = emptyList(),
    val qty: Long? = null,
    val unit: Unit_? = null,
    val price: Long? = null,
    val priceIsForOne: Boolean = false,
    val worth: Long? = null,
    val remove: Boolean = false,
)

/** Finds which of the shop's items a few words mean. Build once per change of the item list. */
class ItemFinder(items: Collection<Item>) {
    /** [vague]: only a word that several items share, such as "oil". */
    data class Hit(val words: Int, val itemId: Long?, val options: List<Long>, val vague: Boolean = false)

    private class Name(val item: Item, val text: String)

    private val names = items.flatMap { i ->
        (listOf(i.ta, i.en) + i.aliases).map(::fold).filter { it.isNotEmpty() }.distinct().map { Name(i, it) }
    }

    /** Words shared by several items: "எண்ணெய்", "அரிசி". Alone they are a question, not an answer. */
    private val parts: Map<String, List<Item>> = names
        .flatMap { n -> n.text.split(' ').filter { it.length > 1 }.map { it to n.item } }
        .groupBy({ it.first }, { it.second }).mapValues { (_, v) -> v.distinctBy { it.id } }

    fun find(words: List<String>): Hit? {
        var best: Hit? = null
        var bestD = 1.0
        for (n in minOf(MAX_WORDS, words.size) downTo 1) {
            val w = fold(words.subList(0, n).joinToString(" "))
            if (w.length < 2) continue
            val ranked = names.map { it.item to distance(w, it.text) }.filter { it.second <= if (w.length < SHORT) 0.0 else NEAR }
                .groupBy { it.first.id }.map { (id, v) -> id to v.minOf { it.second } }.sortedBy { it.second }
            val (id, d) = ranked.firstOrNull() ?: continue
            if (best == null || d < bestD - LONGER_WINS_BY) {
                val rivals = ranked.filter { it.second - d < TOO_CLOSE && (d > 0 || it.second == 0.0) }.map { it.first }
                best = if (rivals.size > 1) Hit(n, null, rivals.take(MAX_OPTIONS)) else Hit(n, id, emptyList())
                bestD = d
            }
        }
        val first = fold(words[0])
        if (best == null || bestD > 0.0) {
            val shared = parts[first]
            if (shared != null && (best == null || best.words == 1)) {
                val byUse = shared.sortedByDescending { it.sold }.map { it.id }
                return if (byUse.size == 1) Hit(1, byUse[0], emptyList(), true) else Hit(1, null, byUse.take(MAX_OPTIONS), true)
            }
        }
        return best
    }

    private companion object {
        const val MAX_WORDS = 4
        const val MAX_OPTIONS = 4
        const val NEAR = .26
        const val SHORT = 5                 // "ஏலம்" and "பழம்" are one letter apart: short words must match exactly
        const val TOO_CLOSE = .08
        const val LONGER_WINS_BY = .12
    }
}

/** Splits one spoken order into items, quantities and prices. */
class OrderParser(private val finder: ItemFinder) {
    private sealed interface Bit
    private data class Thing(var said: String, val id: Long?, val options: List<Long>, val known: Boolean) : Bit
    private data class Qty(val milli: Long, val unit: Unit_?) : Bit
    private data class Price(val paise: Long) : Bit
    private data class Worth(val paise: Long) : Bit
    private data object Remove : Bit

    fun parse(text: String): List<Heard> = join(split(words(text)))

    private fun words(text: String) = text
        .replace(Regex("(?<=\\d),(?=\\d)"), "")                       // 4,000
        .replace(Regex("(\\d)\\s+1/2"), "$1.5").replace("1/2", "0.5").replace("1/4", "0.25").replace("3/4", "0.75")
        .replace(Regex("(\\d)½"), "$1.5").replace("½", "0.5").replace("¼", "0.25").replace("¾", "0.75")
        .replace(Regex("(?:₹|\\bRs\\.?)\\s*(\\d+(?:\\.\\d+)?)(?!\\s*ரூ)", RegexOption.IGNORE_CASE), "$1 ரூபாய்")
        .replace("₹", "")
        .replace(Regex("(\\d)(?=[^\\d.\\s])"), "$1 ")
        .split(Regex("[\\s,;!?|\"'‘’“”()\\-–]+")).filter { fold(it).isNotEmpty() }

    private fun number(w: String): Long? {
        val f = fold(w)
        f.toBigDecimalOrNull()?.let { return if (it.signum() > 0 && it < LIMIT) it.movePointRight(3).toLong() else null }
        return NUMBERS[f]
    }

    private fun split(w: List<String>): List<Bit> {
        val out = mutableListOf<Bit>()
        var i = 0
        while (i < w.size) {
            val f = fold(w[i])
            val glued = GLUED[f]
            var v = number(w[i])
            when {
                f in SKIP -> i++
                f in REMOVE -> { out += Remove; i++ }
                v != null -> {
                    i++
                    while (i < w.size) {                               // "இருநூற்று ஐம்பது", "இரண்டே கால்", "ரெண்டு ஆயிரம்"
                        val x = if (w[i][0].isDigit()) null else NUMBERS[fold(w[i])]
                        v = when {
                            x == null || v == null -> break
                            x == 1_000_000L && v < 100_000 -> v * 1000
                            x < v && v >= 20_000 && x >= 1000 && x < smallestStep(v) -> v + x
                            x < 1000 && v % 1000 == 0L && w[i - 1].endsWith('ே') -> v + x
                            else -> break
                        }
                        i++
                    }
                    val g = w.getOrNull(i)?.let(::fold)
                    out += when {
                        g in WORTH -> { i++; Worth(v!! / 10) }
                        g in RUPEES -> { i++; Price(v!! / 10) }
                        g != null && UNITS[g] != null -> { i++; Qty(v!!, UNITS[g]) }
                        else -> Qty(v!!, null)
                    }
                }
                glued != null -> { out += Qty(glued.first, glued.second); i++ }
                UNITS[f] != null -> { out += Qty(1000, UNITS[f]); i++ }
                else -> {
                    val hit = finder.find(w.subList(i, w.size))
                    val last = out.lastOrNull()
                    if (hit != null && !(hit.vague && last is Thing && !last.known)) {
                        out += Thing(w.subList(i, i + hit.words).joinToString(" ").trim('.'), hit.itemId, hit.options, true)
                        i += hit.words
                    } else {
                        if (last is Thing && !last.known) last.said += " " + w[i].trim('.') else out += Thing(w[i].trim('.'), null, emptyList(), false)
                        i++
                    }
                }
            }
        }
        return out
    }

    /** 200 can take 50 after it, 20 can take 5, 25 can take nothing. */
    private fun smallestStep(v: Long): Long = when {
        v % 1_000_000 == 0L -> 1_000_000
        v % 100_000 == 0L -> 100_000
        v % 10_000 == 0L -> 10_000
        else -> 0
    }

    /** People say "sugar 2 kg, dal 1 kg" or "2 kg sugar, 1 kg dal" and rarely mix; the first pair decides. */
    private fun join(bits: List<Bit>): List<Heard> {
        val q = bits.indexOfFirst { it is Qty || it is Worth }
        val t = bits.indexOfFirst { it is Thing }
        val amountFirst = q in 0 until t
        val out = mutableListOf<Heard>()
        var hold = Heard("")
        for (b in bits) {
            fun onLast(change: (Heard) -> Heard) { if (out.isNotEmpty()) out[out.lastIndex] = change(out.last()) }
            when (b) {
                is Thing -> { out += hold.copy(said = b.said, itemId = b.id, options = b.options); hold = Heard("") }
                is Remove -> onLast { it.copy(remove = true) }
                is Price -> if (out.isEmpty()) hold = hold.copy(price = b.paise, priceIsForOne = true) else onLast { it.copy(price = b.paise) }
                is Qty -> if (amountFirst || out.isEmpty()) hold = hold.copy(qty = b.milli, unit = b.unit) else onLast { it.copy(qty = b.milli, unit = b.unit) }
                is Worth -> if (amountFirst || out.isEmpty()) hold = hold.copy(worth = b.paise) else onLast { it.copy(worth = b.paise) }
            }
        }
        // "ரெண்டு கிலோ" with no item after it: attach to the last row only if that row has no quantity yet.
        if (hold.qty != null && out.isNotEmpty() && out.last().qty == null && out.last().worth == null)
            out[out.lastIndex] = out.last().copy(qty = hold.qty, unit = hold.unit)
        return out
    }

    private companion object { val LIMIT = 1_000_000.toBigDecimal() }
}
