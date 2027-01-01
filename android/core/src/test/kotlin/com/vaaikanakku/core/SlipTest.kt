package com.vaaikanakku.core

import kotlin.test.*

class SlipTest {
    private val items = starterItems().map { i ->
        i.copy(price = when (i.en) { "Sugar" -> 4600; "Egg" -> 700; "Mustard" -> 11000; "Biscuit" -> 1000; "Tea powder" -> 42000; else -> null }?.toLong())
    }
    private val byId = items.associateBy { it.id }
    private val get: (Long) -> Item? = { byId[it] }
    private val parser = OrderParser(ItemFinder(items))
    private fun Slip.say(s: String) = write(parser.parse(s), get).slip
    private fun Slip.doubts() = lines.map { it.doubt(it.itemId?.let(get)) }

    @Test fun `saved price is used when none is spoken`() {
        val s = Slip().say("சர்க்கரை ரெண்டு கிலோ கடுகு நூறு கிராம் முட்டை ஒரு டஜன்")
        assertEquals(listOf(9200L, 1100L, 8400L), s.lines.map { it.amount(get(it.itemId!!)) })
        assertEquals(18700, s.total(get))
    }

    @Test fun `a spoken price is for all or for one, whichever is nearer`() {
        assertEquals(9000, Slip().say("சர்க்கரை ரெண்டு கிலோ தொண்ணூறு ரூபாய்").total(get))
        assertEquals(9000, Slip().say("சர்க்கரை ரெண்டு கிலோ நாற்பத்தைந்து ரூபாய்").total(get))
        assertEquals(5000, Slip().say("பத்து ரூபாய் பிஸ்கட் அஞ்சு").total(get))
    }

    @Test fun `new item with an unclear price asks, then bills`() {
        val s = Slip().say("அப்பளம் ரெண்டு பாக்கெட் நாற்பது ரூபாய்")
        assertEquals(listOf<Doubt?>(Doubt.PRICE_FOR_ONE_OR_ALL), s.doubts()); assertEquals(0, s.total(get))
        assertEquals(4000, s.replace(s.lines[0].settlePrice(true)).total(get))
        assertEquals(8000, s.replace(s.lines[0].settlePrice(false)).total(get))
    }

    @Test fun `doubtful rows are not counted`() {
        assertEquals(listOf<Doubt?>(Doubt.WHICH_ITEM), Slip().say("எண்ணெய் ஒரு லிட்டர்").doubts())
        assertEquals(listOf<Doubt?>(Doubt.NO_PRICE), Slip().say("உளுந்து ஒரு கிலோ").doubts())
        assertEquals(listOf<Doubt?>(Doubt.WRONG_UNIT), Slip().say("சர்க்கரை ரெண்டு பாக்கெட்").doubts())
        val big = Slip().say("முட்டை 400")
        assertEquals(listOf<Doubt?>(Doubt.UNUSUAL), big.doubts()); assertEquals(0, big.total(get))
        assertEquals(280000, big.replace(big.lines[0].copy(checked = true)).total(get))
    }

    @Test fun `worth works out the weight`() {
        val l = Slip().say("இருபது ரூபாய்க்கு டீ தூள்").lines.single()
        assertEquals(2000, l.amount(get(l.itemId!!))); assertEquals(47, l.worthQty(get(l.itemId!!)))
    }

    @Test fun `same item adds up, a different price stays apart`() {
        val s = Slip().say("சர்க்கரை ரெண்டு கிலோ").say("சர்க்கரை ஒரு கிலோ").say("சர்க்கரை ஒரு கிலோ நாற்பது ரூபாய்")
        assertEquals(listOf(3000L, 1000L), s.lines.map { it.qty }); assertEquals(17800, s.total(get))
    }

    @Test fun `remove takes the last matching row`() {
        val s = Slip().say("சர்க்கரை ரெண்டு கிலோ முட்டை 6")
        assertEquals(listOf("முட்டை"), s.say("சர்க்கரை வேண்டாம்").lines.map { it.name })
        assertEquals(s, s.say("கடுகு வேண்டாம்"))
    }

    @Test fun `settling a bill`() {
        val c = Settlement(71400, 100000, null)
        assertEquals(28600, c.change); assertEquals(listOf(Paid(PayKind.CASH, 71400)), c.parts)
        val s = Settlement(44600, 20000, PayKind.CREDIT)
        assertEquals(24600, s.credit); assertEquals(44600, s.parts.sumOf { it.paise })
        assertEquals(listOf(Paid(PayKind.UPI, 44600)), Settlement(44600, null, PayKind.UPI).parts)
        assertFails { Settlement(44600, 20000, null) }
    }

    @Test fun `money text`() {
        assertEquals("₹12,34,567", rupees(123456700)); assertEquals("₹999.50", rupees(99950)); assertEquals("₹1,000", rupees(100000))
        assertEquals(100050, paise("1,000.50")); assertNull(paise("abc")); assertNull(paise("-5")); assertNull(paise(""))
        assertEquals(listOf(71400L, 75000, 80000, 100000, 200000), quickCash(71400))
        assertEquals("upi://pay?pa=murugan@okaxis&pn=Murugan%20Store&am=446.00&cu=INR&tn=Bill%2048", upiLink("murugan@okaxis", "Murugan Store", 44600, 48))
        assertTrue(validUpiId("a.b-1@okhdfc")); assertFalse(validUpiId("abc")); assertTrue(validMobile("9876543210")); assertFalse(validMobile("1234567890"))
    }

    @Test fun `printer picture`() {
        val b = escPosPicture(384, 100) { x, y -> x == 0 && y == 0 }
        assertEquals(2 + 8 + 48 * 64 + 8 + 48 * 36 + 3, b.size); assertEquals(0x80.toByte(), b[10]); assertEquals(1, b.drop(10).take(48 * 64).count { it != 0.toByte() })
    }
}
