package com.vaaikanakku.core

/** How much is in a packet: 100 g is (100000, G). */
data class Pack(val qty: Long, val unit: Unit_) {
    override fun toString() = plain(qty) + when (unit) { Unit_.G -> "g"; Unit_.KG -> "kg"; Unit_.ML -> "ml"; Unit_.L -> "L"; else -> " pcs" }
}

enum class Category { FOOD, SNACKS, DRINKS, DAIRY, SPICES, SOAP, BEAUTY, HOME, OTHER }

/** What a packet is, the same in every shop. Prices are not here: they belong to the shop's own [Item]. */
data class Packet(val name: String, val pack: Pack? = null, val brand: String = "", val category: Category? = null) {
    /** As it is called on the slip and the bill. */
    val title get() = if (pack == null) name else "$name $pack"
}

// not the "100g" of "4 x 100g", which is four packs
private val SIZE = Regex("(?<![\\d.x×*])(?<![x×*] )(\\d{1,5}(?:\\.\\d{1,3})?)\\s*(g|gm|gms|gram|grams|kg|kgs|ml|l|ltr|litre|liter)\\b\\.?", RegexOption.IGNORE_CASE)

/** "Parle-G 100g" to the name and the size. The size is null if the name has none. */
fun splitPack(title: String): Pair<String, Pack?> {
    val m = SIZE.findAll(title).lastOrNull() ?: return title.trim() to null
    val n = milli(m.groupValues[1]) ?: return title.trim() to null
    val u = m.groupValues[2].lowercase()
    val unit = when { u[0] == 'k' -> Unit_.KG; u[0] == 'g' -> Unit_.G; u == "ml" -> Unit_.ML; else -> Unit_.L }
    val name = title.removeRange(m.range).replace(Regex("\\s+"), " ").trim(' ', '-', ',', '(', ')')
    return if (name.isEmpty()) title.trim() to null else name to Pack(n, unit)
}

/** For finding the same thing entered twice: "Parle-G 100 g" and "parle g 100g". */
fun nameKey(s: String) = fold(s).replace(" ", "")

// ---- barcodes

/** The last digit of a shop barcode checks the others. */
fun validGtin(code: String): Boolean {
    if (code.length !in setOf(8, 12, 13, 14) || code.any { it !in '0'..'9' } || code.all { it == '0' }) return false
    return code.reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10 == 0
}

/**
 * The form in which barcodes are stored and compared. A 12-digit UPC and the same number with a 0 in front are one packet.
 * A shop's own label stays as it is.
 */
fun barcodeKey(code: String): String = code.trim().let { if (validGtin(it)) it.padStart(14, '0') else it }

/** Small American packets carry a shortened code. Gives the full 12 digits. */
fun fromUpcE(code: String): String {
    if (!Regex("[01]\\d{7}").matches(code)) return code
    val d = code.substring(1, 7)
    val body = when (d[5]) {
        '0', '1', '2' -> d.take(2) + d[5] + "0000" + d.substring(2, 5)
        '3' -> d.take(3) + "00000" + d.substring(3, 5)
        '4' -> d.take(4) + "00000" + d[4]
        else -> d.take(5) + "0000" + d[5]
    }
    return (code[0] + body + code[7]).let { if (validGtin(it)) it else code }
}
