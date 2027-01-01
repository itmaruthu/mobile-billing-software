package com.vaaikanakku.core

import kotlin.test.*

class OrderTest {
    private val items = starterItems()
    private val byId = items.associateBy { it.id }
    private val parser = OrderParser(ItemFinder(items))

    private fun read(s: String) = parser.parse(s, typed).joinToString("|") { h ->
        listOfNotNull(
            h.itemId?.let { byId.getValue(it).en } ?: if (h.options.isNotEmpty()) "${h.said}?" else "\"${h.said}\"",
            h.qty?.let { quantity(it) + (h.unit?.name ?: "") }, h.worth?.let { "worth " + rupees(it) },
            h.price?.let { "@" + rupees(it) + if (h.priceIsForOne) " each" else "" }, if (h.remove) "remove" else null,
        ).joinToString(" ")
    }
    private var typed = false
    private fun check(vararg t: Pair<String, String>) = assertEquals(
        t.joinToString("\n") { "${it.first} => ${it.second}" }, t.joinToString("\n") { "${it.first} => ${read(it.first)}" })

    @Test fun `item first and quantity first`() = check(
        "சர்க்கரை ரெண்டு கிலோ துவரம் பருப்பு அரை கிலோ" to "Sugar 2KG|Toor dal ½KG",
        "இரண்டு கிலோ சர்க்கரை அரை கிலோ உளுந்து மூன்று ரின் சோப்பு" to "Sugar 2KG|Urad dal ½KG|Rin bar 3",
        "பன்னெண்டு முட்டை" to "Egg 12",
        "முட்டை ஒரு டஜன் பால் மூணு பாக்கெட்" to "Egg 1DOZEN|Milk 3PC",
        "சர்க்கரை" to "Sugar",
    )

    @Test fun `spoken numbers`() = check(
        "சக்கரை ஒன்றரை கிலோ" to "Sugar 1½KG",
        "கடுகு இருநூற்று ஐம்பது கிராம்" to "Mustard 250000G".replace("250000", "250"),
        "இரண்டே கால் கிலோ வெல்லம்" to "Jaggery 2¼KG",
        "முட்டை இருபத்தி நாலு" to "Egg 24",
        "பல்பு முப்பத்தி ரெண்டு" to "Bulb 32",
        "கடுகு 100 கிராம்" to "Mustard 100G",
        "கடுகு 4,000 கிராம்" to "Mustard 4000G",
        "சர்க்கரை 2.5 kg." to "Sugar 2½KG",
        "சர்க்கரை 1/2 கிலோ, உளுந்து ¼ கிலோ" to "Sugar ½KG|Urad dal ¼KG",
        "சர்க்கரை இரண்டுகிலோ" to "Sugar 2KG",
        "சர்க்கரை 2கிலோ" to "Sugar 2KG",
    )

    @Test fun `prices and money first`() = check(
        "சர்க்கரை ரெண்டு கிலோ தொண்ணூறு ரூபாய்" to "Sugar 2KG @₹90",
        "பத்து ரூபாய் பிஸ்கட் அஞ்சு" to "Biscuit 5 @₹10 each",
        "இருபது ரூபாய்க்கு சர்க்கரை" to "Sugar worth ₹20",
        "டீ தூள் பத்து ரூபாய்க்கு" to "Tea powder worth ₹10",
        "அப்பளம் ரெண்டு பாக்கெட் ₹40" to "Appalam 2PC @₹40",
        "சர்க்கரை ரெண்டு கிலோ நூத்தி இருபது ரூபாய்" to "Sugar 2KG @₹120",
    )

    @Test fun `mishearings and dialect`() = check(
        "நல்லெண்ணை அரை லிட்டர்" to "Gingelly oil ½L",
        "மிளகா தூள் கால் கிலோ" to "Chilli powder ¼KG",
        "தொவரம் பருப்பு ஒரு கிலோ" to "Toor dal 1KG",
        "மூட்டை ஒரு டஜன்" to "Egg 1DOZEN",                       // no sacks in a grocery shop: this is eggs
        "Colgate 1 sugar 2 kg" to "Colgate paste 1|Sugar 2KG",
    )

    @Test fun `asks instead of guessing`() {
        for (w in listOf("எண்ணெய்", "அரிசி", "பருப்பு", "சோப்பு", "வெங்காயம்")) {
            val h = parser.parse("$w ஒரு கிலோ").single()
            assertNull(h.itemId, w); assertTrue(h.options.size > 1, w)
        }
        assertEquals("\"டிராகன் பழம்\" 2KG", read("டிராகன் பழம் ரெண்டு கிலோ"))
    }

    @Test fun `every starter item is found by each of its names`() {
        val f = ItemFinder(items)
        val wrong = items.flatMap { i -> (listOf(i.ta, i.en) + i.aliases).map { it to i } }
            .filter { (n, i) -> f.find(n.split(' ')).let { it?.itemId != i.id && i.id !in it?.options.orEmpty() } }
        assertEquals(emptyList(), wrong.map { it.first + " / " + it.second.en })
        val asks = items.filter { f.find(it.ta.split(' '))?.itemId != it.id }.map { it.ta }
        assertEquals(emptyList(), asks, "a full Tamil name must never need a question")
    }

    @Test fun `removal and noise`() {
        check("சர்க்கரை வேண்டாம்" to "Sugar remove")
        for (s in listOf("", "...", "ரெண்டு கிலோ", "ரூபாய்", "வேண்டாம்", "₹", "9999999999")) parser.parse(s)
    }

    @Test fun `cloves are an item and gram is a weight`() {
        check(
            "சீரகம் 100 கிராம் கிராம்பு 50 கிராம்" to "Cumin 100G|Clove 50G",
            "50 கிராம் கிராம்பு" to "Clove 50G",
            "100 கிராம்பு" to "Clove 100",
            "சீரகம் 100 கிராம்பு" to "Cumin 100|Clove",
            "சீரகம் 100 கிராமு" to "Cumin 100G",
        )
        // no unit was heard: 50 of pepper must not become 50 kilos
        val priced = { id: Long -> byId[id]?.copy(price = 10000) }
        val l = Slip().write(parser.parse("மிளகு 50"), priced).slip.lines.single()
        assertEquals(Doubt.SMALL_OR_BIG_UNIT, l.doubt(priced(l.itemId!!)))
        assertNull(l.copy(unit = Unit_.G, noUnit = false).doubt(priced(l.itemId!!)))
        for (fine in listOf("மிளகு 50 கிராம்", "சர்க்கரை 2", "முட்டை 30")) Slip().write(parser.parse(fine), priced).slip.lines.single().let { assertNull(it.doubt(priced(it.itemId!!)), fine) }
    }

    @Test fun `a long list with pauses`() {
        check(
            "சர்க்கரை\nரெண்டு கிலோ.\nதுவரம் பருப்பு அரை கிலோ\nமுட்டை பத்து. அவ்வளவுதான்." to "Sugar 2KG|Toor dal ½KG|Egg 10",
            "ரெண்டு கிலோ\nசர்க்கரை\nஅரை கிலோ உளுந்து" to "Sugar 2KG|Urad dal ½KG",
            "ஒரு கிலோ\nசர்க்கரை ரெண்டு கிலோ\nஉளுந்து அரை கிலோ" to "Sugar 2KG|Urad dal ½KG", // a stray amount does not shift the list
        )
        assertTrue(saysDone("முட்டை பத்து அவ்வளவு தான்.") && saysDone("அவ்ளோதான்") && !saysDone("முட்டை பத்து"))
    }

    @Test fun `typed in English letters`() {
        assertNull(parser.parse("ulundhu 1 kg").single().itemId) // spoken: a mishearing, so ask
        typed = true
        check(
            "sakkarai rendu kilo thuvaram paruppu arai kilo" to "Sugar 2KG|Toor dal ½KG",
            "muttai pathu" to "Egg 10",
            "ulundhu 1 kg" to "Urad dal 1KG",
            "kadugu nooru gram" to "Mustard 100G",
        )
        assertTrue(parser.parse("ennai oru litre", typed).single().options.size > 1)
        for ((q, en) in listOf("sakkarai" to "Sugar", "sarkarai" to "Sugar", "chakkarai" to "Sugar", "thuvaram" to "Toor dal", "tuvaram paruppu" to "Toor dal",
            "ulundu" to "Urad dal", "vengayam" to "Onion", "milagai thool" to "Chilli powder", "manjal thool" to "Turmeric powder", "muttai" to "Egg", "paal" to "Milk",
            "uppu" to "Salt", "puli" to "Tamarind", "kadugu" to "Mustard", "seeragam" to "Cumin", "jeeragam" to "Cumin", "nallennai" to "Gingelly oil", "vellam" to "Jaggery",
            "thakkali" to "Tomato", "urulai" to "Potato", "poondu" to "Garlic", "inji" to "Ginger", "elakkai" to "Cardamom", "krambu" to "Clove", "kothamalli" to "Coriander seed"))
            assertTrue(search(items, q).take(3).any { it.en.startsWith(en) }, "$q: " + search(items, q).take(5).map { it.en })
    }

    @Test fun `what to listen for`() {
        val e = com.vaaikanakku.speech.SpeechToText.expected(items)
        assertEquals(60, e.size); assertTrue("கிராம்பு" !in e && "கிராம்" in e && "சர்க்கரை" in e)
    }

    @Test fun `packets by barcode and name`() {
        val t0 = System.nanoTime()
        val c = Catalogue.open()
        println("catalogue ${(System.nanoTime() - t0) / 1_000_000} ms")
        assertTrue(c.size > 30_000)
        assertEquals("Britannia Bourbon 50g", c.byBarcode("8901063139329")?.name)
        assertEquals(c.byBarcode("0716270001660"), c.byBarcode("716270001660"))
        assertNull(c.byBarcode("8900000000000"))
        assertEquals("Parle-G 100g", c.byBarcode("8901719128462")?.name)
        assertEquals("Parle-G gold 75g", c.byBarcode("8901719125478")?.name)
        assertTrue(hasSize("Parle-G 100g") && hasSize("Parle g 800 g") && !hasSize("Parle-G") && !hasSize("50 50 Gold"))
        for (q in listOf("aachi sambar", "maggi", "horlicks", "ஹார்லிக்ஸ்", "மேகி", "surf excel", "colgate")) assertTrue(c.search(q, search(items, q)).isNotEmpty(), q)
        assertTrue(c.search("ab").isEmpty())
    }
}
