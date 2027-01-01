package com.vaaikanakku.core

/** What a price is quoted for. */
enum class Base { KG, L, PC }

/** What the shopkeeper said. [milli] = thousandths of the base unit in one of these. */
enum class Unit_(val base: Base, val milli: Long) {
    KG(Base.KG, 1000), G(Base.KG, 1), L(Base.L, 1000), ML(Base.L, 1), PC(Base.PC, 1000), DOZEN(Base.PC, 12_000);

    companion object {
        fun of(base: Base) = when (base) { Base.KG -> KG; Base.L -> L; Base.PC -> PC }
    }
}

/** An item the shop sells. Money is always whole paise. [price] is null until the owner has said it once. */
data class Item(
    val id: Long,
    val ta: String,
    val en: String,
    val base: Base,
    val price: Long? = null,
    val aliases: List<String> = emptyList(),
    /** How often it was billed, for putting the usual ones first. Not a quantity. */
    val sold: Int = 0,
    /** Printed on the packet; it may not be sold for more. */
    val mrp: Long? = null,
    val packet: Packet? = null,
    val hsn: String = "",
    /** GST in hundredths of a percent: 5% is 500. */
    val gst: Int? = null,
    /** Coconuts go by weight and by the piece: a second unit with its own price. */
    val otherBase: Base? = null,
    val otherPrice: Long? = null,
    /** Discount the owner keeps on this item, and on the whole shop, in hundredths of a percent. The item's own comes first. */
    val off: Int? = null,
    val shopOff: Int? = null,
) {
    /** All its names, made ready once for comparing. */
    internal val folded by lazy { (listOf(ta, en) + aliases).map(::fold) }
    internal val sounds by lazy { (listOf(ta, en) + aliases).map(::sound) }
}

/**
 * One row of the slip.
 * [qty] is in thousandths of [unit]. [rate] is a price for this bill only.
 * [unclearPrice] was spoken but could be for one or for all. [worth] is "20 rupees' worth".
 */
data class Line(
    val id: Long,
    val itemId: Long? = null,
    val name: String,
    val heard: String = name,
    val qty: Long = 1000,
    val unit: Unit_ = Unit_.PC,
    val rate: Long? = null,
    val unclearPrice: Long? = null,
    val worth: Long? = null,
    val options: List<Long> = emptyList(),
    val checked: Boolean = false,
    /** A weighed item with no unit, where it is not clear: "pepper 100" (grams?), "coconut 2" (pieces?). */
    val noUnit: Boolean = false,
    /** Discount on this row of this bill, in hundredths of a percent; 0 sets aside the one the owner keeps. */
    val off: Int? = null,
    /** Rupees off this row, in paise, after any percentage. */
    val less: Long = 0,
)

/** Why a row is yellow. A bill cannot be made while any row has one. */
enum class Doubt { WHICH_ITEM, PRICE_FOR_ONE_OR_ALL, NO_PRICE, WRONG_UNIT, SMALL_OR_BIG_UNIT, ABOVE_MRP, UNUSUAL }
