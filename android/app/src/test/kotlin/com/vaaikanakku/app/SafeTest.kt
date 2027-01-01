package com.vaaikanakku.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.vaaikanakku.app.data.*
import com.vaaikanakku.core.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringWriter
import kotlin.test.*

/** The shop's money record survives an update, a lost phone and a bad file. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class SafeTest {
    private val c = ApplicationProvider.getApplicationContext<Context>()
    private val settings = Settings(c)
    private val book = c.getDatabasePath(ShopDb.FILE)

    /** A database as an earlier version of the app left it. */
    private fun old(f: File, version: Int = 1) {
        f.parentFile!!.mkdirs()
        val schema = JSONObject(File("schemas/com.vaaikanakku.app.data.ShopDb/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            val t = schema.getJSONArray("entities")
            for (e in (0 until t.length()).map(t::getJSONObject)) {
                fun sql(o: JSONObject) = o.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName"))
                d.execSQL(sql(e))
                e.optJSONArray("indices")?.let { i -> for (x in 0 until i.length()) d.execSQL(sql(i.getJSONObject(x))) }
            }
            val q = schema.getJSONArray("setupQueries"); for (i in 0 until q.length()) d.execSQL(q.getString(i))
            d.execSQL("INSERT INTO item (id,ta,en,base,price,sold,hidden) VALUES (1,'சர்க்கரை','Sugar','KG',4600,3,0),(2,'Soap','Soap','PC',1000,0,0),(3,'Soap','Soap','PC',1100,0,0)")
            d.execSQL("INSERT INTO barcode VALUES ('012345678905',2),('0012345678905',3),('77',1)")
            d.execSQL("INSERT INTO customer VALUES (1,'செல்வி','9876543210')")
            d.execSQL("INSERT INTO bill VALUES (1,1000,1,'செல்வி',9200,NULL,0,NULL)")
            d.execSQL("INSERT INTO bill_line VALUES (1,1,1,'சர்க்கரை','Sugar',2000,'KG',4600,9200)")
            d.execSQL("INSERT INTO payment VALUES (1,1,1,'CREDIT',9200,1000)")
            d.execSQL("INSERT INTO item (id,ta,en,base,price,sold,hidden) VALUES (4,'தேங்காய்','Coconut','PC',NULL,0,0),(5,'வாழைப்பழம்','Banana','PC',500,0,0)")
            d.version = version
        }
    }

    @Test fun `an update keeps the book and joins double barcodes`() = runBlocking<Unit> {
        old(book)
        val db = ShopDb.open(c); val shop = Shop(db)
        assertEquals(5, shop.items.first().size); assertEquals(4600, shop.items.first().first { it.id == 1L }.price)
        assertEquals(9200, shop.customers.first().single().owes); assertEquals(1, shop.bill(1)!!.lines.size)
        for (code in listOf("012345678905", "0012345678905")) assertEquals(2, shop.byBarcode(code))
        assertEquals(1, shop.byBarcode("77"))
        db.close()
    }

    @Test fun `coconut goes by weight after an update, unless it has a price`() = runBlocking<Unit> {
        for (v in 1..2) {
            c.deleteDatabase(ShopDb.FILE); old(book, v)
            val db = ShopDb.open(c); val shop = Shop(db)
            assertEquals(listOf(Base.KG to null, Base.PC to 500L), shop.items.first().filter { it.id > 3 }.sortedBy { it.id }.map { it.base to it.price }, "$v")
            val b = shop.bill(1)!!; assertEquals(9200, b.bill.total); assertNull(b.bill.customerMobile); assertNull(b.lines.single().actualRate)
            db.close()
        }
    }

    private fun backup(b: Backup, pw: String = "நோட்டு2027") = ByteArrayOutputStream().also { b.write(it, pw, 5000) }.toByteArray()

    @Test fun `a book goes to a new phone`() = runBlocking {
        settings.shopName = "முருகன்"; settings.owner = "9876543210"
        var db = ShopDb.open(c); var shop = Shop(db)
        settings.starterItems = shop.stockNames(0)
        val packet = Packet("Parle-G", Pack(100_000, Unit_.G), "Parle", Category.SNACKS)
        val id = shop.addItem(Item(0, packet.title, packet.title, Base.PC, 1000, mrp = 1000, packet = packet, hsn = "1905", gst = 500), "8901719128462")
        settings.saveSlip(Slip().add(shop.items.first().first { it.id == id }).slip, null)
        val f = backup(Backup(c, db, settings))
        assertFalse("Parle" in String(f, Charsets.ISO_8859_1))
        db.close()

        // the new phone: another owner's number, a bill made before the restore
        c.deleteDatabase(ShopDb.FILE); settings.shopName = "x"; settings.owner = "9000000000"; settings.saveSlip(Slip(), null)
        db = ShopDb.open(c); shop = Shop(db); shop.addCustomer("gone", null)
        val b = Backup(c, db, settings)
        assertFailsWith<Sealed.WrongPassword> { b.open(f.inputStream(), "wrong password") }
        assertFailsWith<java.io.IOException> { b.open(f.copyOf(f.size - 20).inputStream(), "நோட்டு2027") }
        Backup.finish(c, settings); assertEquals("x", settings.shopName)                                    // a file that did not open changes nothing
        assertEquals(Backup.Inside("முருகன்", 5000, 0, starterItems().size + 1L, 0), b.open(f.inputStream(), "நோட்டு2027"))
        Backup.finish(c, settings); assertEquals("x", settings.shopName)                                    // nor one the owner did not accept
        b.open(f.inputStream(), "நோட்டு2027"); b.accept()
        db.close()
        Backup.finish(c, settings); Backup.finish(c, settings)

        db = ShopDb.open(c); shop = Shop(db)
        assertEquals("முருகன்", settings.shopName); assertEquals("9000000000", settings.owner); assertEquals(5000, settings.backedUpAt)
        val i = shop.items.first().first { it.id == shop.byBarcode("8901719128462") }
        assertEquals(packet, i.packet); assertEquals(listOf<Any?>(1000L, 1000L, "1905", 500), listOf(i.price, i.mrp, i.hsn, i.gst))
        assertEquals(id, settings.loadSlip().first.lines.single().itemId); assertTrue(shop.customers.first().isEmpty())
        db.close()
    }

    @Test fun `a backup from an older app is brought up to date, a newer one is refused`() = runBlocking {
        old(book)
        val db = ShopDb.open(c); val b = Backup(c, db, settings)
        val now = backup(b)
        fun remade(how: (SQLiteDatabase) -> Unit): ByteArray {
            val f = File(c.cacheDir, "x.db"); f.delete(); old(f); SQLiteDatabase.openOrCreateDatabase(f, null).use(how)
            val out = ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(Sealed.write(out, "12345678")).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry("shop.json")); z.write("""{"name":"old","at":1}""".toByteArray())
                z.putNextEntry(java.util.zip.ZipEntry("shop.db")); z.write(f.readBytes())
            }
            return out.toByteArray()
        }
        assertEquals(1, b.open(now.inputStream(), "நோட்டு2027").bills)
        assertFailsWith<Backup.TooNew> { b.open(remade { it.version = 99 }.inputStream(), "12345678") }
        assertEquals(1, b.open(remade { }.inputStream(), "12345678").bills)
        b.accept(); db.close(); Backup.finish(c, settings)
        ShopDb.open(c).let { assertEquals(9200, Shop(it).customers.first().single().owes); it.close() }
    }

    @Test fun `tables for Excel`() = runBlocking {
        old(book)
        val db = ShopDb.open(c); val shop = Shop(db)
        suspend fun text(how: suspend (java.io.Writer) -> Unit) = StringWriter().also { how(it) }.toString().trim().lines()
        val bills = text(shop::billsCsv)
        assertEquals(2, bills.size); assertTrue(bills[0].startsWith("\uFEFFBill,")); assertTrue(bills[1].endsWith("செல்வி,சர்க்கரை,Sugar,2,kg,46,92,92,,,,92,,,,,"), bills[1])
        assertEquals("செல்வி,9876543210,92", text(shop::duesCsv)[1]); assertEquals(6, text(shop::pricesCsv).size); assertTrue(text(shop::pricesCsv).any { it.endsWith("#12345678905") })
        db.close()
    }
}
