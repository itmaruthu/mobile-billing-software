package com.vaaikanakku.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vaaikanakku.app.data.*
import com.vaaikanakku.app.scan.Repeats
import com.vaaikanakku.core.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class ShopTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ShopDb::class.java).allowMainThreadQueries().build()
    private val shop = Shop(db)
    @After fun close() = db.close()

    private suspend fun items() = shop.items.first().associateBy { it.id }
    private suspend fun slipOf(text: String): Slip { val m = items(); return Slip().write(OrderParser(ItemFinder(m.values)).parse(text), m::get).slip }
    private suspend fun owes(id: Long) = shop.customers.first().first { it.customer.id == id }.owes
    private suspend fun sugar() = items().values.first { it.en == "Sugar" }

    @Test fun `starts with names but no prices, once`() = runBlocking {
        val n = shop.stockNames(0); shop.stockNames(n)
        val i = items()
        assertEquals(starterItems().size, i.size)
        assertTrue(i.values.all { it.price == null })
        assertEquals(starterItems().first { it.en == "Toor dal" }.aliases.toSet(), i.values.first { it.en == "Toor dal" }.aliases.toSet())
    }

    @Test fun `an update adds only the new names`() = runBlocking {
        shop.stockNames(0)
        val new = starterItems()[300]; val gone = starterItems()[301]; val old = starterItems()[5]
        // a shop from the first version: without one new name, with one the owner removed, and one renamed
        db.openHelper.writableDatabase.execSQL("DELETE FROM item WHERE id = ${new.id}")
        db.openHelper.writableDatabase.execSQL("DELETE FROM alias WHERE itemId = ${new.id}")
        shop.hide(gone.id); shop.changeItem(old.copy(ta = "வேற பேர்", en = "Other"))
        val n = shop.stockNames(0)
        assertEquals(starterItems().size, n)
        val names = items().values.map { it.ta }
        assertEquals(1, names.count { it == new.ta }); assertTrue(gone.ta !in names && old.ta !in names)
        val before = items().size; shop.stockNames(n); assertEquals(before, items().size)
    }

    @Test fun `credit, repayment and a cancelled bill`() = runBlocking {
        shop.stockNames(0)
        shop.setPrice(sugar().id, 4600)
        val c = CustomerRow(shop.addCustomer("செல்வி", "9876543210"), "செல்வி", "9876543210")
        val s = slipOf("சர்க்கரை ரெண்டு கிலோ")

        val b1 = shop.makeBill(s, items(), c, Settlement(9200, 5000, PayKind.CREDIT), 1000)
        assertEquals(1, b1.bill.no); assertEquals(0, b1.bill.owedBefore)
        assertEquals(listOf(PayKind.CASH to 5000L, PayKind.CREDIT to 4200L), b1.payments.map { it.kind to it.paise })
        assertEquals(4200, owes(c.id))

        val b2 = shop.makeBill(s, items(), c, Settlement(9200, null, PayKind.CREDIT), 2000)
        assertEquals(4200, b2.bill.owedBefore); assertEquals(13400, owes(c.id))

        shop.repay(c.id, PayKind.UPI, 3400, 3000)
        assertEquals(10000, owes(c.id))
        assertEquals(3, shop.account(c.id).first().size)

        shop.cancel(2, 4000)
        assertEquals(800, owes(c.id))
        assertEquals(3, shop.lastBillNo.first() + 1)                       // the number is not used again
        assertEquals(9200, shop.takingsSince(0).first().sumOf { it.paise }) // cancelled bills and repayments are not sales
        assertNotNull(shop.bill(2)!!.bill.cancelledAt)
        assertEquals(2, sugar().sold)
    }

    @Test fun `a bill with a question is refused and leaves nothing behind`() = runBlocking<Unit> {
        shop.stockNames(0)
        assertFails { shop.makeBill(slipOf("சர்க்கரை ஒரு கிலோ"), items(), null, Settlement(100, 100, null), 1) }
        shop.setPrice(sugar().id, 4600)
        assertFails { shop.makeBill(slipOf("சர்க்கரை ஒரு கிலோ"), items(), null, Settlement(4600, null, PayKind.CREDIT), 1) }
        assertFails { shop.makeBill(slipOf("சர்க்கரை ஒரு கிலோ"), items(), null, Settlement(4500, 4500, null), 1) }
        assertEquals(0, shop.lastBillNo.first())
    }

    @Test fun `new items, first prices, corrections and barcodes are remembered`() = runBlocking {
        shop.stockNames(0)
        var s = slipOf("டிராகன் பழம் ரெண்டு கிலோ சர்க்கரை ஒரு கிலோ")
        s = Slip(s.lines.map { it.copy(rate = 5000) })
        shop.makeBill(s, items(), null, Settlement(15000, 20000, null), 1)
        assertEquals(5000, sugar().price)
        assertEquals(listOf(Base.KG to 5000L), items().values.filter { it.ta == "டிராகன் பழம்" }.map { it.base to it.price })

        // a price for one bill does not touch the saved one
        shop.makeBill(Slip(slipOf("சர்க்கரை ஒரு கிலோ").lines.map { it.copy(rate = 4000) }), items(), null, Settlement(4000, 4000, null), 2)
        assertEquals(5000, sugar().price)

        shop.learnName(sugar().id, "இனிப்பு பொடி")
        assertEquals(sugar().id, slipOf("இனிப்பு பொடி ஒரு கிலோ").lines.single().itemId)
        assertNull(shop.byBarcode("8901")); shop.learnBarcode("8901", sugar().id); assertEquals(sugar().id, shop.byBarcode("8901"))
        shop.hide(sugar().id); assertNull(shop.byBarcode("8901"))
    }

    @Test fun `a barcode moves only when the owner takes it off`() = runBlocking {
        val code = "8901719128462"
        val a = shop.addItem(Item(0, "a", "a", Base.PC, 1000), code); val b = shop.addItem(Item(0, "b", "b", Base.PC, 1000))
        assertTrue(shop.learnBarcode(code, a)); assertFalse(shop.learnBarcode(code, b)); assertEquals(a, shop.byBarcode(code))
        assertFails { shop.addItem(Item(0, "c", "c", Base.PC), code) }; assertEquals(2, items().size)     // not half an item
        shop.removeBarcode(barcodeKey(code), a); assertTrue(shop.learnBarcode(code, b)); assertEquals(b, shop.byBarcode(code))
        shop.hide(b); assertTrue(shop.learnBarcode(code, a)); assertEquals(a, shop.byBarcode("0$code"))
        assertEquals(listOf(null to barcodeKey(code), barcodeKey(code) to null, null to barcodeKey(code)), shop.changes(a).first().map { it.before to it.after })
    }

    @Test fun `price changes are noted`() = runBlocking {
        val p = Packet("Soap", Pack(100_000, Unit_.G), "X")
        val id = shop.addItem(Item(0, p.title, p.title, Base.PC, 1000, mrp = 1000, packet = p))
        shop.setPrice(id, 900); shop.setPrice(id, 900); shop.setMrp(id, 1200, 1200)
        shop.changeItem(items()[id]!!.copy(packet = p.copy(category = Category.SOAP)))
        assertEquals(listOf("PRICE 1000 900", "PRICE 900 1200", "MRP 1000 1200"), shop.changes(id).first().reversed().map { "${it.what} ${it.before} ${it.after}" })
        assertEquals(Category.SOAP, items()[id]!!.packet!!.category); assertEquals(1200, items()[id]!!.mrp)
    }

    @Test fun `twenty rupees' worth is billed as twenty rupees`() = runBlocking {
        shop.stockNames(0); shop.setPrice(sugar().id, 4600)
        val b = shop.makeBill(slipOf("இருபது ரூபாய்க்கு சர்க்கரை"), items(), null, Settlement(2000, null, PayKind.UPI), 1)
        assertEquals(2000, b.lines.single().amount); assertEquals(434, b.lines.single().qty)
    }

    @Test fun `one mobile number is one customer`() = runBlocking {
        val id = shop.saveCustomer(null, "செல்வி", "9876543210")
        assertEquals(id, shop.saveCustomer(null, "செல்வி அக்கா", "9876543210"))
        val noNumber = shop.saveCustomer(null, "முருகன்", null)
        assertEquals(noNumber, shop.saveCustomer(noNumber, "முருகன்", "9000000001"))
        assertEquals(listOf("செல்வி அக்கா" to "9876543210", "முருகன்" to "9000000001"), shop.customers.first().sortedBy { it.customer.id }.map { it.customer.name to it.customer.mobile })
    }

    @Test fun `a bill keeps the actual price, the discount and who bought`() = runBlocking {
        shop.stockNames(0); shop.setPrice(sugar().id, 4600)
        val c = CustomerRow(shop.addCustomer("செல்வி", "9876543210"), "செல்வி", "9876543210")
        val s = slipOf("சர்க்கரை ரெண்டு கிலோ").let { it.discount(1000, setOf(it.lines[0].id)) }
        assertEquals(8300, s.total(items()::get))
        val b = shop.makeBill(s, items(), c, Settlement(8300, 8300, null), 1)
        shop.setPrice(sugar().id, 9900)
        assertEquals(b, shop.bill(1)); assertEquals("9876543210", b.bill.customerMobile)
        assertEquals(listOf<Long?>(4140, 8300, 4600, 9200), b.lines.single().let { listOf(it.rate, it.amount, it.actualRate, it.actualAmount) })
        assertEquals(1 to 1L, shop.customers.first().single().let { it.bills to it.lastAt })

        shop.setDiscount(setOf(sugar().id), 500); assertEquals(500, sugar().off)
        shop.setDiscount(setOf(sugar().id), null); assertNull(sugar().off); assertEquals(9900, sugar().price)
    }

    @Test fun `a price for one coconut leaves the price for a kilo`() = runBlocking {
        shop.stockNames(0)
        val nut = items().values.first { it.en == "Coconut" }; assertEquals(Base.KG, nut.base)
        val s = Slip(listOf(Line(1, nut.id, nut.ta, qty = 2000, unit = Unit_.PC, rate = 3000)))
        shop.makeBill(s, items(), null, Settlement(6000, 6000, null), 1)
        assertNull(items()[nut.id]!!.price)
        shop.setPrice(nut.id, 7000); shop.setOtherPrice(nut.id, Base.PC, 3000)
        assertEquals(listOf<Any?>(7000L, Base.PC, 3000L), items()[nut.id]!!.let { listOf(it.price, it.otherBase, it.otherPrice) })
    }

    @Test fun `the slip survives a restart`() {
        val st = Settings(ApplicationProvider.getApplicationContext())
        val s = Slip(listOf(Line(4, 7, "a", "b", 2500, Unit_.KG, 100, null, 2000, listOf(1, 2), true, off = 500, less = 250), Line(9, null, "c")), 10, 1000)
        st.saveSlip(s, 3); assertEquals(s to 3L, st.loadSlip())
        st.saveSlip(Slip(), null); assertEquals(Slip() to null, st.loadSlip())
    }

    @Test fun `one packet held at the camera counts once`() {
        val r = Repeats(1200)
        assertTrue(r.isNew("a", 0)); assertFalse(r.isNew("a", 900)); assertFalse(r.isNew("a", 1800)); assertTrue(r.isNew("b", 1900)); assertTrue(r.isNew("a", 3200))
    }
}
