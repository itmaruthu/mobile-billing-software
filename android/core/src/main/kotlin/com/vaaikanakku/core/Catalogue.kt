package com.vaaikanakku.core

private val SIZE = Regex("\\d\\s*(g|gm|gms|gram|grams|kg|ml|l|ltr|litre|liter)\\b", RegexOption.IGNORE_CASE)
/** True if a packet's name says how much is in it. */
fun hasSize(name: String) = SIZE.containsMatchIn(name)

/**
 * Packets on sale in India, from Open Food Facts (see tools/products.py). Names were typed in by volunteers, so the
 * owner always sees one before it becomes an item of the shop. No prices: MRP changes and is on the packet.
 */
class Catalogue(rows: Sequence<String>) {
    class Product(val code: String, name: String, size: String) {
        val name = if (size.isEmpty()) name else "$name $size"
        internal val sound = sound(this.name)
    }

    /** Most often looked up first. */
    private val all = rows.filter { it.isNotEmpty() && it[0] != '#' }.map { val (c, n, q) = it.split('\t'); Product(c, n, q) }.toList()
    private val byCode = all.associateBy { it.code.trimStart('0') }
    val size get() = all.size

    /** A 12-digit UPC is the same packet as the 13-digit code with a 0 in front. */
    fun byBarcode(code: String): Product? = byCode[code.trimStart('0')]

    /** Packets are listed in English, so a search in Tamil letters also tries the English names of the [near]est items of the shop. */
    fun search(text: String, near: List<Item>, limit: Int = 25): List<Product> =
        search(text, limit).ifEmpty { if (isLatin(fold(text))) emptyList() else near.take(3).flatMap { search(it.en, limit) }.distinct().take(limit) }

    /** Products with every word of [text] at the start of one of their words. */
    fun search(text: String, limit: Int = 25): List<Product> {
        val words = sound(text).split(' ').filter { it.isNotEmpty() }
        if (words.sumOf { it.length } < 3) return emptyList()
        return all.asSequence().filter { p -> words.all { w -> p.sound.startsWith(w) || " $w" in p.sound } }.distinctBy { it.name.lowercase() }
            .take(limit * 4).sortedBy { !it.name.contains(text.trim(), ignoreCase = true) }.take(limit).toList() // "Maggi" before "Magic"
    }

    companion object {
        fun open() = Catalogue::class.java.getResourceAsStream("/products.tsv")!!.bufferedReader().useLines { Catalogue(it) }
    }
}
