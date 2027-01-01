package com.vaaikanakku.app.data

import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import com.vaaikanakku.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/** Everything the shop remembers. One owner, one phone. */
class Shop(private val db: ShopDb) {
    private val dao = db.dao()

    val items: Flow<List<Item>> = dao.items().map { rows ->
        rows.map { (i, names, p) ->
            val packet = p?.let { Packet(it.name, if (it.packQty != null && it.packUnit != null) Pack(it.packQty, it.packUnit) else null, it.brand, it.category) }
            Item(i.id, i.ta, i.en, i.base, i.price, names.map { it.text }, i.sold, i.mrp, packet, i.hsn, i.gst, i.otherBase, i.otherPrice, i.off)
        }
    }
    val customers = dao.customers()
    val lastBillNo = dao.lastBillNo()
    fun billsSince(from: Long) = dao.billsSince(from)
    fun takingsSince(from: Long) = dao.takingsSince(from)
    fun account(customer: Long) = dao.account(customer)
    suspend fun bill(no: Long) = dao.bill(no)

    /**
     * Fills an empty shop with common names. After an app update, adds only the names that came with it.
     * [had]: how many starter items were offered before. Returns how many are now.
     */
    suspend fun stockNames(had: Int): Int = db.withTransaction {
        val s = starterItems()
        if (dao.itemCount() == 0) {
            dao.addItems(s.map { ItemRow(it.id, it.ta, it.en, it.base, null) })
            dao.addNames(s.flatMap { i -> i.aliases.map { AliasRow(i.id, it) } })
        } else {
            // An early test version did not count them. It had 218.
            val known = dao.allNames().mapTo(HashSet(), ::fold)
            val first = dao.lastItemId() + 1
            val new = s.drop(if (had == 0) 218 else had).filter { fold(it.ta) !in known && fold(it.en) !in known } // unless the owner added it already
                .mapIndexed { n, i -> i.copy(id = first + n) }
            dao.addItems(new.map { ItemRow(it.id, it.ta, it.en, it.base, null) })
            dao.addNames(new.flatMap { i -> i.aliases.filter { fold(it) !in known }.map { AliasRow(i.id, it) } })
        }
        s.size
    }

    suspend fun setPrice(item: Long, price: Long) = changeRow(item) { it.copy(price = price) }
    suspend fun setMrp(item: Long, mrp: Long, price: Long) = changeRow(item) { it.copy(mrp = mrp, price = price) }
    suspend fun setOtherPrice(item: Long, base: Base, price: Long) = changeRow(item) { it.copy(otherBase = base, otherPrice = price) }
    /** [off] in hundredths of a percent, null for none. */
    suspend fun setDiscount(items: Set<Long>, off: Int?) = db.withTransaction { for (i in items) changeRow(i) { it.copy(off = off) } }
    suspend fun hide(item: Long) = dao.hideItem(item)
    fun changes(item: Long) = dao.changes(item)

    /** Every change to an item goes through here, so that the old price can always be found again. */
    private suspend fun changeRow(id: Long, how: suspend (ItemRow) -> ItemRow) = db.withTransaction {
        val old = dao.item(id) ?: return@withTransaction
        val now = System.currentTimeMillis()
        val new = how(old).let { if (it.price != old.price) it.copy(priceAt = now) else it }
        dao.updateItem(new)
        suspend fun note(what: What, a: Any?, b: Any?) { if (a != b) dao.addChange(ChangeRow(itemId = id, at = now, what = what, before = a?.toString(), after = b?.toString())) }
        note(What.NAME, old.ta, new.ta); note(What.PRICE, old.price, new.price); note(What.MRP, old.mrp, new.mrp); note(What.OTHER_PRICE, old.otherPrice, new.otherPrice); note(What.DISCOUNT, old.off, new.off)
    }

    private suspend fun saveProduct(p: Packet?, old: Long?, source: Source): Long? {
        if (p == null) return old
        val was = old?.let { dao.product(it) }
        val row = ProductRow(was?.id ?: 0, p.name, p.brand, p.pack?.qty, p.pack?.unit, p.category, was?.source ?: source, System.currentTimeMillis())
        return if (was == null) dao.addProduct(row) else { dao.updateProduct(row); was.id }
    }

    /** With its barcode, or not at all. The id in [i] is not used. */
    suspend fun addItem(i: Item, code: String? = null, source: Source = Source.OWNER): Long = db.withTransaction {
        val id = dao.addItem(ItemRow(ta = i.ta, en = i.en, base = i.base, price = i.price, mrp = i.mrp, priceAt = i.price?.let { System.currentTimeMillis() },
            productId = saveProduct(i.packet, null, source), hsn = i.hsn, gst = i.gst, otherBase = i.otherBase, otherPrice = i.otherPrice))
        if (code != null) check(learnBarcode(code, id)) { "The barcode belongs to another item" }
        id
    }
    suspend fun changeItem(i: Item) = changeRow(i.id) { old ->
        old.copy(ta = i.ta, en = i.en, base = i.base, price = i.price, mrp = i.mrp, hsn = i.hsn, gst = i.gst, otherBase = i.otherBase, otherPrice = i.otherPrice, productId = saveProduct(i.packet, old.productId, Source.OWNER))
    }
    /** The owner said [heard] and meant this item: remember it for next time. */
    suspend fun learnName(item: Long, heard: String) { if (fold(heard).length > 1) dao.addNames(listOf(AliasRow(item, heard))) }

    suspend fun byBarcode(code: String) = dao.itemByBarcode(barcodeKey(code))
    fun barcodes(item: Long) = dao.barcodes(item)

    /** False, and nothing changed, if another item on the list has it. The owner first takes it off that one. */
    suspend fun learnBarcode(code: String, item: Long): Boolean = db.withTransaction {
        val key = barcodeKey(code)
        val owner = dao.barcodeOwner(key)
        if (owner?.id == item) return@withTransaction true
        if (owner != null && !owner.hidden) return@withTransaction false
        if (owner != null) dropBarcode(key, owner.id)
        dao.addBarcode(BarcodeRow(key, item))
        dao.addChange(ChangeRow(itemId = item, at = System.currentTimeMillis(), what = What.BARCODE, before = null, after = key))
        true
    }
    suspend fun removeBarcode(code: String, item: Long) = db.withTransaction { dropBarcode(code, item) }
    private suspend fun dropBarcode(key: String, item: Long) {
        dao.removeBarcode(key)
        dao.addChange(ChangeRow(itemId = item, at = System.currentTimeMillis(), what = What.BARCODE, before = key, after = null))
    }

    /** One mobile number is one customer. Returns the id of the one who has it, with the name as given now. */
    suspend fun saveCustomer(id: Long?, name: String, mobile: String?): Long = db.withTransaction {
        val had = mobile?.let { dao.customerByMobile(it) }?.id ?: id ?: return@withTransaction dao.addCustomer(CustomerRow(name = name, mobile = mobile))
        dao.updateCustomer(CustomerRow(had, name, mobile))
        had
    }
    suspend fun addCustomer(name: String, mobile: String?) = saveCustomer(null, name, mobile)
    suspend fun repay(customer: Long, kind: PayKind, paise: Long, at: Long) {
        require(kind != PayKind.CREDIT && paise > 0)
        dao.addPayments(listOf(PaymentRow(billNo = null, customerId = customer, kind = kind, paise = paise, at = at)))
    }

    /** Saves the bill, its rows and how it was paid together or not at all. Items and prices heard for the first time are kept. */
    suspend fun makeBill(slip: Slip, items: Map<Long, Item>, customer: CustomerRow?, s: Settlement, at: Long): FullBill = db.withTransaction {
        require(slip.lines.isNotEmpty() && slip.firstDoubt(items::get) == null) { "A row still has a question" }
        require(slip.total(items::get) == s.total) { "The total changed" }
        require(s.credit == 0L || customer != null) { "Credit needs a customer" }
        val no = dao.addBill(BillRow(at = at, customerId = customer?.id, customerName = customer?.name, total = s.total,
            tendered = s.tendered, owedBefore = customer?.let { dao.owes(it.id) } ?: 0, customerMobile = customer?.mobile))
        val fresh = mutableMapOf<String, Long>()
        dao.addLines(slip.lines.map { l ->
            val item = l.itemId?.let(items::get)
            val rate = l.price(item)!!
            val id = item?.id ?: fresh.getOrPut(fold(l.name)) { addItem(Item(0, l.name, l.name, l.unit.base, rate)) }
            if (item != null && item.price == null && l.unit.base == item.base) setPrice(id, rate)
            dao.countSale(id)
            val byWorth = l.worthQty(item)
            BillLineRow(billNo = no, itemId = id, name = item?.ta ?: l.name, nameEn = item?.en ?: l.name,
                qty = byWorth ?: l.qty, unit = if (byWorth != null) Unit_.of(l.unit.base) else l.unit, rate = l.ourPrice(item)!!, amount = l.amount(item),
                actualRate = l.actualPrice(item), actualAmount = l.actualAmount(item))
        })
        dao.addPayments(s.parts.map { PaymentRow(billNo = no, customerId = customer?.id, kind = it.kind, paise = it.paise, at = at) })
        dao.bill(no)!!
    }

    suspend fun cancel(no: Long, at: Long) = dao.cancelBill(no, at)

    // ---- taking the book elsewhere

    suspend fun billCount() = dao.billCount()
    fun billsAfter(at: Long) = dao.billsAfter(at)

    /** One row for each item sold. Excel needs the mark at the start to show Tamil. */
    suspend fun billsCsv(out: java.io.Writer) {
        out.write("\uFEFF" + csvRow("Bill", "Date", "Time", "Customer", "Item", "Item (English)", "Quantity", "Unit", "Rate", "Amount", "Bill total", "Cash", "UPI", "Card", "Credit", "Cancelled", "Mobile", "Actual rate", "Actual amount", "Discount"))
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH); val time = SimpleDateFormat("HH:mm", Locale.ENGLISH)
        var last = 0L
        while (true) {
            val some = dao.billsFrom(last).ifEmpty { break }
            for (b in some) b.lines.forEachIndexed { n, l ->
                // the bill's own amounts only once, so that a column can be added up
                fun once(paise: Long) = if (n == 0 && paise != 0L) plainRupees(paise).toBigDecimal() else null
                fun paid(k: PayKind) = once(b.payments.filter { it.kind == k }.sumOf { it.paise })
                out.write(csvRow(b.bill.no, day.format(b.bill.at), time.format(b.bill.at), b.bill.customerName, l.name, l.nameEn, plain(l.qty).toBigDecimal(), l.unit.name.lowercase(),
                    plainRupees(l.rate).toBigDecimal(), plainRupees(l.amount).toBigDecimal(), once(b.bill.total),
                    paid(PayKind.CASH), paid(PayKind.UPI), paid(PayKind.CARD), paid(PayKind.CREDIT), if (b.bill.cancelledAt != null) "yes" else null, b.bill.customerMobile,
                    l.actualRate?.let { plainRupees(it).toBigDecimal() }, l.actualAmount?.let { plainRupees(it).toBigDecimal() }, l.actualAmount?.let { plainRupees(it - l.amount).toBigDecimal() }))
            }
            last = some.last().bill.no
        }
    }
    suspend fun pricesCsv(out: java.io.Writer) {
        out.write("\uFEFF" + csvRow("Item", "Item (English)", "Brand", "Pack", "Sold by", "Price", "MRP", "HSN", "GST %", "Barcodes"))
        // a barcode as a number would lose its zeros
        for (i in items.first().sortedBy { it.en.lowercase() }) out.write(csvRow(i.ta, i.en, i.packet?.brand, i.packet?.pack?.toString(), i.base.name.lowercase(), i.price?.let { plainRupees(it).toBigDecimal() },
            i.mrp?.let { plainRupees(it).toBigDecimal() }, i.hsn, i.gst?.let { it.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString().toBigDecimal() }, dao.barcodes(i.id).first().joinToString(" ") { "#" + it.trimStart('0') }))
    }
    suspend fun duesCsv(out: java.io.Writer) {
        out.write("\uFEFF" + csvRow("Customer", "Mobile", "To collect"))
        for (c in customers.first()) out.write(csvRow(c.customer.name, c.customer.mobile, plainRupees(c.owes).toBigDecimal()))
    }
}

/** The shop's own details and the slip in progress, so that a call or a flat battery does not lose an order. */
class Settings(c: Context) {
    private val p = c.getSharedPreferences("shop", Context.MODE_PRIVATE)
    private fun text(key: String) = object : kotlin.properties.ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = p.getString(key, "")!!
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: String) = p.edit { putString(key, value.trim()) }
    }
    /** Signed in now; empty after signing out. */
    var mobile by text("mobile")
    /** Whose book is on this phone. Another number cannot open it. */
    var owner by text("owner")
    var shopName by text("name")
    var place by text("place")
    var upiId by text("upi")
    var printer by text("printer")
    var language by text("language")
    var starterItems: Int
        get() = p.getInt("starter", 0)
        set(n) = p.edit { putInt("starter", n) }

    /** Kept on everything the shop sells, in hundredths of a percent. */
    var shopOff: Int?
        get() = p.getInt("off", 0).takeIf { it > 0 }
        set(n) = p.edit { putInt("off", n ?: 0) }

    /** When the book was last saved to a file that opened again. */
    var backedUpAt: Long
        get() = p.getLong("backup", 0)
        set(t) = p.edit { putLong("backup", t) }

    /** For a backup. Who is signed in and which printer is near belong to the phone, not to the book. */
    fun export() = JSONObject().apply { for (k in BOOK) put(k, p.getString(k, "")); put("starter", starterItems); put("off", shopOff ?: 0) }
    fun restore(o: JSONObject) = p.edit(commit = true) {
        for (k in BOOK) putString(k, o.optString(k))
        putInt("starter", o.optInt("starter")); putInt("off", o.optInt("off")); putLong("backup", o.optLong("at"))
    }
    private companion object { val BOOK = listOf("name", "place", "upi", "language", "slip") }

    fun saveSlip(slip: Slip, customer: Long?) = p.edit {
        val rows = JSONArray(slip.lines.map { l ->
            JSONObject().put("id", l.id).put("item", l.itemId).put("name", l.name).put("heard", l.heard).put("qty", l.qty).put("unit", l.unit.name)
                .put("rate", l.rate).put("unclear", l.unclearPrice).put("worth", l.worth).put("options", JSONArray(l.options)).put("checked", l.checked).put("noUnit", l.noUnit).put("off", l.off).put("less", l.less)
        })
        putString("slip", JSONObject().put("customer", customer).put("lines", rows).put("off", slip.off).toString())
    }

    fun loadSlip(): Pair<Slip, Long?> = try {
        val o = JSONObject(p.getString("slip", null)?.ifEmpty { null } ?: "{}")
        fun JSONObject.num(k: String) = if (has(k) && !isNull(k)) getLong(k) else null
        val rows = o.optJSONArray("lines") ?: JSONArray()
        val lines = (0 until rows.length()).map { rows.getJSONObject(it) }.map { r ->
            val opts = r.getJSONArray("options")
            Line(r.getLong("id"), r.num("item"), r.getString("name"), r.getString("heard"), r.getLong("qty"), Unit_.valueOf(r.getString("unit")),
                r.num("rate"), r.num("unclear"), r.num("worth"), (0 until opts.length()).map { opts.getLong(it) }, r.getBoolean("checked"), r.optBoolean("noUnit"), r.num("off")?.toInt(), r.optLong("less"))
        }
        Slip(lines, (lines.maxOfOrNull { it.id } ?: 0) + 1, o.num("off")?.toInt()) to o.num("customer")
    } catch (e: org.json.JSONException) { Slip() to null } catch (e: IllegalArgumentException) { Slip() to null }
}
