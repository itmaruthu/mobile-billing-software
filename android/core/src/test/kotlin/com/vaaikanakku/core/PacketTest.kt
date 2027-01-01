package com.vaaikanakku.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import kotlin.test.*

class PacketTest {
    @Test fun `size is taken out of the name`() {
        fun p(s: String) = splitPack(s).let { (n, k) -> "$n|${k ?: ""}" }
        assertEquals("Parle-G|100g", p("Parle-G 100g")); assertEquals("Parle g|800g", p("Parle g 800 g")); assertEquals("Kismi|39.5g", p("Kismi 39.5 gm"))
        assertEquals("Sprite|250ml", p("Sprite 250ml")); assertEquals("Oil|1L", p("Oil 1 ltr")); assertEquals("50 50 Gold|", p("50 50 Gold"))
        assertEquals("Soap 4x100g|", p("Soap 4x100g")); assertEquals("Soap 4 x 100g|", p("Soap 4 x 100g")); assertEquals("5g|", p("5g")); assertEquals("7up|", p("7up"))
        assertEquals("Parle-G 100g", Packet("Parle-G", Pack(100_000, Unit_.G)).title)
        assertEquals(nameKey("Parle-G 100 g"), nameKey("parle g 100g")); assertNotEquals(nameKey("Parle-G 100g"), nameKey("Parle-G 10g"))
    }

    @Test fun `one packet has one barcode however it is written`() {
        assertEquals(barcodeKey("012345678905"), barcodeKey("0012345678905")); assertEquals(barcodeKey("012345678905"), barcodeKey("00012345678905"))
        assertEquals("00012", barcodeKey("00012")); assertNotEquals(barcodeKey("12"), barcodeKey("012"))                  // a shop's own labels
        assertTrue(validGtin("8901719128462")); assertFalse(validGtin("8901719128463")); assertFalse(validGtin("00000000"))
        assertEquals("042100005264", fromUpcE("04252614")); assertEquals("8901234", fromUpcE("8901234"))
    }

    @Test fun `packets are exact to the paisa, weighed goods to the rupee`() {
        val p = Item(1, "a", "a", Base.PC, 450, mrp = 450); val kg = Item(2, "b", "b", Base.KG, 4650)
        fun amount(i: Item, qty: Long, rate: Long? = null) = Line(1, i.id, "x", qty = qty, unit = Unit_.of(i.base), rate = rate).amount(i)
        assertEquals(450, amount(p, 1000)); assertEquals(1350, amount(p, 3000)); assertEquals(4700, amount(kg, 1000))
        assertEquals(1000, amount(p, 3000, 333))                                                                        // 3 for 10 rupees
        assertEquals(450, amount(Item(3, "c", "c", Base.PC), 1000, 450))
    }

    @Test fun `more than MRP is a question`() {
        val i = Item(1, "a", "a", Base.PC, 1000, mrp = 1000)
        val l = Line(1, 1, "a", checked = true)
        assertNull(l.doubt(i)); assertEquals(Doubt.ABOVE_MRP, l.copy(rate = 1200).doubt(i)); assertEquals(0, l.copy(rate = 1200).amount(i)); assertNull(l.copy(rate = 900).doubt(i))
    }

    @Test fun `a sealed file opens only whole and with its password`() {
        for (n in listOf(0, 1, 65_535, 65_536, 65_537, 200_000)) {
            val data = Random(n).nextBytes(n)
            val out = ByteArrayOutputStream(); Sealed.write(out, "ரகசியம்12").use { it.write(data) }
            val f = out.toByteArray()
            fun open(b: ByteArray, pw: String = "ரகசியம்12") = Sealed.read(ByteArrayInputStream(b), pw).use { it.readBytes() }
            assertContentEquals(data, open(f))
            if (n != 200_000) continue
            assertFailsWith<Sealed.WrongPassword> { open(f, "wrong") }
            assertFailsWith<Sealed.Damaged> { open(f.copyOf(35 + 65_552 * 2)) }                                          // cut at the end of a block
            assertFailsWith<Sealed.Damaged> { open(f.copyOf(f.size - 1)) }; assertFailsWith<Sealed.Damaged> { open(f + 0) }
            assertFailsWith<Sealed.Damaged> { open(f.clone().also { it[f.size - 100]++ }) }; assertFailsWith<Sealed.Damaged> { open("hello".toByteArray()) }
        }
    }

    @Test fun `names cannot start a formula`() =
        assertEquals("1,'=A1,\"a,\"\"b\"\"\",-5,\r\n", csvRow(1, "=A1", "a,\"b\"", -5, null))
}
