package com.vaaikanakku.core

import kotlin.math.abs
import kotlin.math.ln

/** The slip being written. Immutable: every change returns a new one, so undo is keeping the old one. */
data class Slip(val lines: List<Line> = emptyList(), private val nextId: Long = 1) {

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
                noUnit = h.qty != null && h.unit == null && base != Base.PC && h.qty >= 10_000,
            )
            if (h.price != null) line = line.withSpokenPrice(h.price, h.priceIsForOne, it)
            val same = s.lines.firstOrNull { l -> l.canGrowBy(line) }
            s = if (same != null) s.replace(same.copy(qty = same.qty + line.qty, checked = false)) else Slip(s.lines + line, s.nextId + 1)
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
    fun firstDoubt(item: (Long) -> Item?): Line? = lines.firstOrNull { l -> l.doubt(l.itemId?.let(item)) != null }
}

private fun Line.canGrowBy(o: Line) = plain && o.plain && unit == o.unit &&
    (if (itemId != null) itemId == o.itemId else o.itemId == null && fold(name) == fold(o.name))
private val Line.plain get() = rate == null && unclearPrice == null && worth == null && options.isEmpty() && !noUnit

/** Quantity in thousandths of the unit the price is quoted for. */
val Line.baseQty: Long get() = qty * unit.milli / 1000

fun Line.price(item: Item?): Long? = rate ?: item?.price

/** A spoken price can be for the whole row ("2 kg, 90 rupees") or for one ("90 a kilo"): take the one nearer the saved price. */
fun Line.withSpokenPrice(spoken: Long, forOne: Boolean, item: Item?): Line {
    val units = baseQty / 1000.0
    val all = Math.round(spoken / units)
    val saved = item?.price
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
    item != null && unit.base != item.base -> Doubt.WRONG_UNIT
    noUnit && !checked -> Doubt.SMALL_OR_BIG_UNIT
    unclearPrice != null -> Doubt.PRICE_FOR_ONE_OR_ALL
    price(item) == null || price(item) == 0L -> Doubt.NO_PRICE
    item?.mrp != null && price(item)!! > item.mrp -> Doubt.ABOVE_MRP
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
    val exact = price(item)!! * (baseQty / 1000.0)
    val rupees = Math.round(exact / 100.0) * 100
    // "3 for 10 rupees" is kept as 3.33 each: still 10 rupees
    val split = rate != null && kotlin.math.abs(rupees - exact) <= baseQty / 2000.0
    return if (unit.base == Base.PC && !split) Math.round(exact) else rupees
}

/** For "20 rupees' worth": how much to weigh out, in thousandths of the base unit. */
fun Line.worthQty(item: Item?): Long? {
    val p = price(item) ?: return null
    return worth?.let { if (p == 0L) null else it * 1000 / p }
}
