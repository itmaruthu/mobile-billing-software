package com.vaaikanakku.core

import kotlin.test.*

class DiscountTest {
    private val sugar = Item(1, "சர்க்கரை", "Sugar", Base.KG, 5000)
    private val soap = Item(2, "சோப்பு", "Soap", Base.PC, 3800, mrp = 4000)
    private val coconut = Item(3, "தேங்காய்", "Coconut", Base.KG, 6000)
    private val items = mutableMapOf(1L to sugar, 2L to soap, 3L to coconut)
    private val get: (Long) -> Item? = { items[it] }
    private fun say(s: String, on: Slip = Slip()) = on.write(OrderParser(ItemFinder(items.values)).parse(s), get).slip
    private fun Slip.amounts() = lines.map { it.amount(get(it.itemId!!)) }

    @Test fun `percent on all, some or one`() {
        val s = say("சர்க்கரை ரெண்டு கிலோ சோப்பு 3")
        assertEquals(listOf(10000L, 11400L), s.amounts()); assertEquals(22000, s.actualTotal(get))
        val all = s.discount(1000, s.lines.map { it.id }.toSet())
        assertEquals(listOf(9000L, 10260L), all.amounts()); assertEquals(3420, all.lines[1].ourPrice(soap)); assertEquals(4000, all.lines[1].actualPrice(soap))
        assertEquals(listOf(18000L, 10260L), say("சர்க்கரை ரெண்டு கிலோ", all).amounts())                     // what comes later too, in the same row
        val one = s.discount(1000, setOf(s.lines[0].id))
        assertEquals(listOf(9000L, 11400L), one.amounts()); assertEquals(listOf(9000L, 11400L, 10000L), say("சர்க்கரை ரெண்டு கிலோ", one).amounts())
        assertEquals(s.amounts(), all.discount(0, s.lines.map { it.id }.toSet()).amounts())
    }

    @Test fun `rupees off come to exactly that`() {
        val s = say("சர்க்கரை ரெண்டு கிலோ சோப்பு 3"); val ids = s.lines.map { it.id }.toSet()
        for (off in listOf(100L, 1000L, 1400L, 1234L, 21300L)) { val d = s.discountRupees(off, ids, get)!!; assertEquals(21400 - off, d.total(get), "$off"); assertTrue(d.amounts().all { it >= 0 }) }
        assertNull(s.discountRupees(21400, ids, get)); assertNull(s.discountRupees(0, ids, get))
        assertEquals(listOf(10000L, 10400L), s.discountRupees(1000, setOf(s.lines[1].id), get)!!.amounts())
    }

    @Test fun `a discount the owner keeps`() {
        items[1] = sugar.copy(shopOff = 1000); items[2] = soap.copy(off = 500, shopOff = 1000)
        assertEquals(listOf(4500L, 3610L), say("சர்க்கரை ஒரு கிலோ சோப்பு 1").amounts())                      // the item's own comes first
        assertEquals(listOf(4800L), say("சர்க்கரை ஒரு கிலோ 48 ரூபாய்").amounts())                 // a price said for this bill is not cut again
        val w = say("இருபது ரூபாய்க்கு சர்க்கரை").lines.single()
        assertEquals(2000, w.amount(items[1])); assertEquals(444, w.worthQty(items[1])); assertEquals(2200, w.actualAmount(items[1]))
    }

    @Test fun `coconut by the kilo and by the piece`() {
        fun one(s: String) = say(s).lines.single().let { it to it.doubt(items[3]) }
        assertNull(one("தேங்காய் ரெண்டு கிலோ").second); assertEquals(listOf(12000L), say("தேங்காய் ரெண்டு கிலோ").amounts())
        assertEquals(Doubt.SMALL_OR_BIG_UNIT, one("தேங்காய் ரெண்டு").second)                                 // two kilos or two nuts?
        val two = one("தேங்காய் ரெண்டு").first.copy(unit = Unit_.PC, noUnit = false)
        assertEquals(Doubt.WRONG_UNIT, two.doubt(items[3])); assertNull(two.copy(rate = 3000).doubt(items[3]))
        items[3] = coconut.copy(otherBase = Base.PC, otherPrice = 2500)
        assertNull(two.doubt(items[3])); assertEquals(5000, two.amount(items[3])); assertEquals(2500, two.actualPrice(items[3]))
        items[3] = Item(3, "தேங்காய்", "Coconut", Base.PC, 2500, otherBase = Base.KG, otherPrice = 6000)
        assertEquals(5000, say("தேங்காய் ரெண்டு").total(get)); assertEquals(9000, say("தேங்காய் ஒன்றரை கிலோ").total(get))
    }
}
