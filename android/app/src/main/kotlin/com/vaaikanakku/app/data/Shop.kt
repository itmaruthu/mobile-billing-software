package com.vaaikanakku.app.data

import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import com.vaaikanakku.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** Everything the shop remembers. One owner, one phone. */
class Shop(private val db: ShopDb) {
    private val dao = db.dao()

    val items: Flow<List<Item>> = dao.items().map { rows ->
        rows.map { (i, names) -> Item(i.id, i.ta, i.en, i.base, i.price, names.map { it.text }, i.sold) }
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

    suspend fun setPrice(item: Long, price: Long) = dao.setPrice(item, price)
    suspend fun hide(item: Long) = dao.hideItem(item)
    suspend fun addItem(name: String, base: Base, price: Long?): Long = dao.addItem(ItemRow(ta = name, en = name, base = base, price = price))
    suspend fun changeItem(i: Item) = dao.updateItem(ItemRow(i.id, i.ta, i.en, i.base, i.price, i.sold))
    /** The owner said [heard] and meant this item: remember it for next time. */
    suspend fun learnName(item: Long, heard: String) { if (fold(heard).length > 1) dao.addNames(listOf(AliasRow(item, heard))) }

    suspend fun byBarcode(code: String) = dao.itemByBarcode(code)
    suspend fun learnBarcode(code: String, item: Long) = dao.addBarcode(BarcodeRow(code, item))

    suspend fun addCustomer(name: String, mobile: String?) = dao.addCustomer(CustomerRow(name = name, mobile = mobile))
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
            tendered = s.tendered, owedBefore = customer?.let { dao.owes(it.id) } ?: 0))
        val fresh = mutableMapOf<String, Long>()
        dao.addLines(slip.lines.map { l ->
            val item = l.itemId?.let(items::get)
            val rate = l.price(item)!!
            val id = item?.id ?: fresh.getOrPut(fold(l.name)) { addItem(l.name, l.unit.base, rate) }
            if (item != null && item.price == null) dao.setPrice(id, rate)
            dao.countSale(id)
            val byWorth = l.worthQty(item)
            BillLineRow(billNo = no, itemId = id, name = item?.ta ?: l.name, nameEn = item?.en ?: l.name,
                qty = byWorth ?: l.qty, unit = if (byWorth != null) Unit_.of(l.unit.base) else l.unit, rate = rate, amount = l.amount(item))
        })
        dao.addPayments(s.parts.map { PaymentRow(billNo = no, customerId = customer?.id, kind = it.kind, paise = it.paise, at = at) })
        dao.bill(no)!!
    }

    suspend fun cancel(no: Long, at: Long) = dao.cancelBill(no, at)
}

/** The shop's own details and the slip in progress, so that a call or a flat battery does not lose an order. */
class Settings(c: Context) {
    private val p = c.getSharedPreferences("shop", Context.MODE_PRIVATE)
    private fun text(key: String) = object : kotlin.properties.ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = p.getString(key, "")!!
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: String) = p.edit { putString(key, value.trim()) }
    }
    var mobile by text("mobile")
    var shopName by text("name")
    var place by text("place")
    var upiId by text("upi")
    var printer by text("printer")
    var language by text("language")
    var starterItems: Int
        get() = p.getInt("starter", 0)
        set(n) = p.edit { putInt("starter", n) }

    fun saveSlip(slip: Slip, customer: Long?) = p.edit {
        val rows = JSONArray(slip.lines.map { l ->
            JSONObject().put("id", l.id).put("item", l.itemId).put("name", l.name).put("heard", l.heard).put("qty", l.qty).put("unit", l.unit.name)
                .put("rate", l.rate).put("unclear", l.unclearPrice).put("worth", l.worth).put("options", JSONArray(l.options)).put("checked", l.checked).put("noUnit", l.noUnit)
        })
        putString("slip", JSONObject().put("customer", customer).put("lines", rows).toString())
    }

    fun loadSlip(): Pair<Slip, Long?> = try {
        val o = JSONObject(p.getString("slip", null) ?: "{}")
        fun JSONObject.num(k: String) = if (has(k) && !isNull(k)) getLong(k) else null
        val rows = o.optJSONArray("lines") ?: JSONArray()
        val lines = (0 until rows.length()).map { rows.getJSONObject(it) }.map { r ->
            val opts = r.getJSONArray("options")
            Line(r.getLong("id"), r.num("item"), r.getString("name"), r.getString("heard"), r.getLong("qty"), Unit_.valueOf(r.getString("unit")),
                r.num("rate"), r.num("unclear"), r.num("worth"), (0 until opts.length()).map { opts.getLong(it) }, r.getBoolean("checked"), r.optBoolean("noUnit"))
        }
        Slip(lines, (lines.maxOfOrNull { it.id } ?: 0) + 1) to o.num("customer")
    } catch (e: org.json.JSONException) { Slip() to null } catch (e: IllegalArgumentException) { Slip() to null }
}
