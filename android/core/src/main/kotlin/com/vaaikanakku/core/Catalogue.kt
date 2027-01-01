package com.vaaikanakku.core

/**
 * Packets on sale in India, from Open Food Facts (see tools/products.py). Names were typed in by volunteers, so the
 * owner always sees one before it becomes an item of the shop. No prices: MRP changes and is on the packet.
 */
class Catalogue(rows: Sequence<String>) {
    class Product(val code: String, name: String, size: String, val brand: String) {
        val name = if (size.isEmpty()) name else "$name $size"
        fun packet() = splitPack(name).let { (n, p) -> Packet(n, p, brand) }
        internal val sound = sound(this.name)
    }

    /** Most often looked up first. */
    private val all = rows.filter { it.isNotEmpty() && it[0] != '#' }.map { val (c, n, q, b) = it.split('\t'); Product(c, n, q, b) }.toList()
    private val byCode = all.associateBy { barcodeKey(it.code) }
    val size get() = all.size

    fun byBarcode(code: String): Product? = byCode[barcodeKey(code)]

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
