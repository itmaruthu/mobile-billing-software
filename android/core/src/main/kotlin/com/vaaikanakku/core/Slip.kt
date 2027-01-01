package com.vaaikanakku.core

import kotlin.math.abs
import kotlin.math.ln

/** The slip being written. Immutable: every change returns a new one, so undo is keeping the old one. */
data class Slip(
    val lines: List<Line> = emptyList(), private val nextId: Long = 1,
    /** A percentage on the whole bill also covers what is added later. */
    val off: Int? = null,
) {

    data class Added(val slip: Slip, val added: Int, val removed: Int, val touched: Set<Long>)

    fun write(heard: List<Heard>, item: (Long) -> Item?): Added {
        var s = this
        var added = 0
        var removed = 0
        val touched = mutableSetOf<Long>()
        for (h in heard) {
            val it = h.itemId?.let(item)
            if (h.remove) {
                val gone = s.lines.lastOrNull { l -> if (it != null) l.itemId == it.id else l.itemId in h.options || fold(l.name) == fold(h.said) }
                if (gone != null) { s = s.remove(gone.id); removed++ }
                continue
            }
            val base = it?.base ?: h.unit?.base ?: h.options.firstOrNull()?.let(item)?.base ?: Base.PC
            var line = Line(
                id = s.nextId, itemId = it?.id, name = it?.ta ?: h.said, heard = h.said, qty = h.qty ?: 1000,
                unit = h.unit ?: Unit_.of(base), worth = h.worth, options = if (it == null) h.options else emptyList(),
                noUnit = h.unit == null && h.worth == null && (base != Base.PC && (h.qty ?: 0) >= 10_000 || it != null && it.alsoCounted), off = off,
            )
            if (h.price != null) line = line.withSpokenPrice(h.price, h.priceIsForOne, it)
            val same = s.lines.firstOrNull { l -> l.canGrowBy(line) }
            s = if (same != null) s.replace(same.copy(qty = same.qty + line.qty, checked = false)) else s.copy(lines = s.lines + line, nextId = s.nextId + 1)
            touched += same?.id ?: line.id
            added++
        }
        return Added(s, added, removed, touched)
    }

    /** One more of an item, from a barcode or the item list. */
    fun add(item: Item): Added = write(listOf(Heard(item.ta, item.id))) { item }

    fun replace(l: Line) = copy(lines = lines.map { if (it.id == l.id) l else it })
    fun remove(id: Long) = copy(lines = lines.filter { it.id != id })
    fun total(item: (Long) -> Item?) = lines.sumOf { l -> l.amount(l.itemId?.let(item)) }
    fun actualTotal(item: (Long) -> Item?) = lines.sumOf { l -> l.actualAmount(l.itemId?.let(item)) }

    /** [percent] in hundredths off the chosen [rows]. 0 takes every discount off them. */
    fun discount(percent: Int, rows: Set<Long>): Slip {
        require(percent in 0 until 10_000)
        return copy(lines = lines.map { if (it.id in rows) it.copy(off = percent, less = 0) else it }, off = if (lines.all { it.id in rows }) percent else off)
    }

    /** [paise] off the chosen [rows] together, shared out by what each costs. Null if that is not less than they cost. */
    fun discountRupees(paise: Long, rows: Set<Long>, item: (Long) -> Item?): Slip? {
        val cost = lines.filter { it.id in rows && it.worth == null }.associate { it.id to it.copy(less = 0).amount(it.itemId?.let(item)) }.filterValues { it > 0 }
        var left = paise
        var rest = cost.values.sum()
        if (paise <= 0 || paise >= rest) return null
        val step = if (paise % 100 == 0L) 100L else 1L
        val share = cost.mapValues { (_, c) ->
            rest -= c
            val fair = Math.round(left.toDouble() * c / (c + rest) / step) * step
            fair.coerceIn(maxOf(0, left - rest), minOf(c, left)).also { left -= it }
        }
        return copy(lines = lines.map { if (it.id in rows) it.copy(less = share[it.id] ?: 0) else it })
    }

    fun firstDoubt(item: (Long) -> Item?): Line? = lines.firstOrNull { l -> l.doubt(l.itemId?.let(item)) != null }
}

private fun Line.canGrowBy(o: Line) = plain && o.plain && unit == o.unit && off == o.off &&
    (if (itemId != null) itemId == o.itemId else o.itemId == null && fold(name) == fold(o.name))
private val Line.plain get() = rate == null && unclearPrice == null && worth == null && options.isEmpty() && !noUnit

/** Quantity in thousandths of the unit the price is quoted for. */
val Line.baseQty: Long get() = qty * unit.milli / 1000

/** What the shop asks for one of the unit on this row. */
fun Line.savedPrice(item: Item?): Long? = when (unit.base) { item?.base -> item?.price; item?.otherBase -> item?.otherPrice; else -> null }

/** Before any discount. */
fun Line.price(item: Item?): Long? = rate ?: savedPrice(item)

/** In hundredths of a percent. A price named for this bill is already the owner's last word, so a kept discount does not cut it again. */
fun Line.percentOff(item: Item?): Int = off ?: if (rate != null) 0 else item?.off ?: item?.shopOff ?: 0

/** What the customer would pay elsewhere: the MRP, or the shop's usual price. */
fun Line.actualPrice(item: Item?): Long? = listOfNotNull(price(item), savedPrice(item), item?.mrp?.takeIf { unit.base == item.base }).maxOrNull()

/** What the customer pays here for one. */
fun Line.ourPrice(item: Item?): Long? = price(item)?.let { p -> if (less > 0 && worth == null && baseQty > 0) amount(item) * 1000 / baseQty else cut(p, percentOff(item)) }

private fun cut(paise: Long, percent: Int) = Math.round(paise * (10_000.0 - percent) / 10_000)

/** A spoken price can be for the whole row ("2 kg, 90 rupees") or for one ("90 a kilo"): take the one nearer the saved price. */
fun Line.withSpokenPrice(spoken: Long, forOne: Boolean, item: Item?): Line {
    val units = baseQty / 1000.0
    val all = Math.round(spoken / units)
    val saved = savedPrice(item)
    return when {
        worth != null || forOne || units == 1.0 -> copy(rate = spoken, unclearPrice = null)
        saved == null || saved == 0L -> copy(unclearPrice = spoken, rate = null)
        abs(ln(all.toDouble() / saved)) <= abs(ln(spoken.toDouble() / saved)) -> copy(rate = all, unclearPrice = null)
        else -> copy(rate = spoken, unclearPrice = null)
    }
}

fun Line.settlePrice(forAll: Boolean): Line {
    val p = unclearPrice ?: return this
    return copy(rate = if (forAll) Math.round(p * 1000.0 / baseQty) else p, unclearPrice = null)
}

fun Line.doubt(item: Item?): Doubt? = when {
    options.isNotEmpty() -> Doubt.WHICH_ITEM
    noUnit && !checked -> Doubt.SMALL_OR_BIG_UNIT
    item != null && unit.base != item.base && unit.base != item.otherBase && rate == null && unclearPrice == null -> Doubt.WRONG_UNIT
    unclearPrice != null -> Doubt.PRICE_FOR_ONE_OR_ALL
    price(item) == null || price(item) == 0L -> Doubt.NO_PRICE
    item?.mrp != null && unit.base == item.base && price(item)!! > item.mrp -> Doubt.ABOVE_MRP
    !checked && worth == null && baseQty > USUAL.getValue(unit.base) -> Doubt.UNUSUAL
    else -> null
}

/** Beyond this a grocery quantity is more likely misheard ("400" as "4,000") than real, so ask once. */
private val USUAL = mapOf(Base.KG to 50_000L, Base.L to 20_000L, Base.PC to 100_000L)

/**
 * In paise. Weighed goods come to whole rupees, as shops round them; packets are exact, so that ₹4.50 never becomes more than its MRP.
 * A row that still has a question counts as nothing.
 */
fun Line.amount(item: Item?): Long {
    if (doubt(item) != null) return 0
    worth?.let { return it }
    val p = percentOff(item)
    val full = rounded(price(item)!!, rate != null)
    val now = if (p == 0) full else if (unit.base == Base.PC) cut(full, p) else Math.round(price(item)!! * (baseQty / 1000.0) * (10_000 - p) / 1_000_000) * 100
    return maxOf(0, now - less)
}

/** The same row at the actual price. Never less than what is paid. */
fun Line.actualAmount(item: Item?): Long {
    val paid = amount(item)
    if (doubt(item) != null) return 0
    val p = actualPrice(item)!!
    if (worth != null) return maxOf(paid, Math.round(p * worthQty(item)!! / 100_000.0) * 100)
    return maxOf(paid, rounded(p, rate != null && p == rate))
}

private fun Line.rounded(price: Long, spoken: Boolean): Long {
    val exact = price * (baseQty / 1000.0)
    val rupees = Math.round(exact / 100.0) * 100
    // "3 for 10 rupees" is kept as 3.33 each: still 10 rupees
    val split = spoken && kotlin.math.abs(rupees - exact) <= baseQty / 2000.0
    return if (unit.base == Base.PC && !split) Math.round(exact) else rupees
}

/** For "20 rupees' worth": how much to weigh out, in thousandths of the base unit. */
fun Line.worthQty(item: Item?): Long? {
    val p = price(item)?.let { cut(it, percentOff(item)) } ?: return null
    return worth?.let { if (p == 0L) null else it * 1000 / p }
}

/** Fruit that is weighed but asked for by number: "two coconuts" is not two kilos. */
private val COUNTED = setOf("coconut", "banana", "nendran banana", "red banana", "apple", "orange", "mosambi", "sweet lime", "mango", "pineapple", "pomegranate", "guava", "papaya", "watermelon", "muskmelon", "jackfruit", "custard apple", "sapota", "pear", "kiwi", "lemon")
val Item.alsoCounted get() = base == Base.KG && (otherBase == Base.PC || en.trim().lowercase() in COUNTED)
