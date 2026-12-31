package com.vaaikanakku.app

import android.app.Application
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vaaikanakku.app.data.CustomerOwes
import com.vaaikanakku.app.data.FullBill
import com.vaaikanakku.app.speech.Recorder
import com.vaaikanakku.app.ui.Lang
import com.vaaikanakku.app.ui.Words
import com.vaaikanakku.core.*
import com.vaaikanakku.speech.SpeechToText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Page {
    data object SignIn : Page
    data class ShopDetails(val first: Boolean) : Page
    data object Slip : Page
    data object Pay : Page
    data class Receipt(val bill: FullBill, val fromBook: Boolean) : Page
    data object Book : Page
    data class Account(val customer: Long) : Page
    data object Prices : Page
}

/** What the search sheet is being used for. */
sealed interface Finding {
    data object ToAdd : Finding
    data class ForRow(val line: Line) : Finding
    data class ForBarcode(val code: String) : Finding
}

sealed interface Sheet {
    data class Row(val line: Line) : Sheet
    data class Find(val why: Finding) : Sheet
    data class NewItem(val name: String, val why: Finding?) : Sheet
    data class EditItem(val item: Item) : Sheet
    data object Who : Sheet
    data object Licences : Sheet
    data object Printers : Sheet
}

data class Message(val text: String, val undo: Slip? = null, val action: Pair<String, () -> Unit>? = null)
enum class Mic { READY, OPENING, LISTENING, WRITING, BROKEN }

/** The shop counter: the slip being written, and everything the owner can do with it. */
class Desk(app: Application) : AndroidViewModel(app) {
    private val home = app as App
    val shop = home.shop
    val settings = home.settings
    val otp = home.otp

    var words by mutableStateOf(Words(if (settings.language == "EN") Lang.EN else Lang.TA)); private set
    var page by mutableStateOf(when { settings.mobile.isEmpty() -> Page.SignIn; settings.shopName.isEmpty() -> Page.ShopDetails(true); else -> Page.Slip })
    var sheet by mutableStateOf<Sheet?>(null)
    var message by mutableStateOf<Message?>(null)
    var scanning by mutableStateOf(false)

    var items by mutableStateOf<Map<Long, Item>?>(null); private set
    var customers by mutableStateOf<List<CustomerOwes>>(emptyList()); private set
    var nextBill by mutableStateOf(1L); private set
    var slip by mutableStateOf(Slip()); private set
    var customerId by mutableStateOf<Long?>(null); private set
    var touched by mutableStateOf<Set<Long>>(emptySet()); private set
    var saving by mutableStateOf(false); private set

    val customer by derivedStateOf { customers.firstOrNull { it.customer.id == customerId } }
    val total by derivedStateOf { slip.total(::item) }
    val doubt by derivedStateOf { if (items == null) null else slip.firstDoubt(::item) }

    fun item(id: Long): Item? = items?.get(id)
    fun nameOf(l: Line) = l.itemId?.let(::item)?.let(::nameOf) ?: l.name
    fun nameOf(i: Item) = if (words.lang == Lang.TA) i.ta else i.en

    init {
        settings.loadSlip().let { (s, c) -> slip = s; customerId = c }
        viewModelScope.launch {
            shop.stockNames()
            launch { shop.items.collect { list -> items = list.associateBy { it.id }; parser = null } }
            launch { shop.customers.collect { customers = it } }
            launch { shop.lastBillNo.collect { nextBill = it + 1 } }
        }
    }

    fun switchLanguage() {
        words = Words(if (words.lang == Lang.TA) Lang.EN else Lang.TA)
        settings.language = words.lang.name
    }

    // ---- writing the slip

    private var parser: OrderParser? = null
    private suspend fun parser(): OrderParser = parser ?: withContext(Dispatchers.Default) { OrderParser(ItemFinder(items.orEmpty().values)) }.also { parser = it }

    private fun put(s: Slip, said: String? = null, marks: Set<Long> = emptySet()) {
        if (said != null) message = Message(said, undo = slip)
        slip = s
        touched = marks
        settings.saveSlip(s, customerId)
    }

    fun undo(to: Slip) { put(to); message = null }

    /** Spoken or typed words onto the slip. False if there was nothing in them. */
    suspend fun write(text: String): Boolean {
        val r = slip.write(parser().parse(text), ::item)
        if (r.added + r.removed == 0) return false
        put(r.slip, if (r.added > 0) words.added(r.added) else words.removed, r.touched)
        return true
    }

    fun add(i: Item) {
        val r = slip.add(i)
        put(r.slip, words.addedItem(nameOf(i)), r.touched)
    }

    fun change(l: Line) = put(slip.replace(l), marks = setOf(l.id))
    fun remove(l: Line) { put(slip.remove(l.id), words.removed); sheet = null }

    /** The owner picked the right item for a row. */
    fun setItem(l: Line, i: Item) {
        val newWord = l.itemId == null && l.options.isEmpty()
        var n = l.copy(itemId = i.id, name = i.ta, options = emptyList())
        if (n.unit.base != i.base && l.qty == 1000L) n = n.copy(unit = Unit_.of(i.base)) // no quantity was said
        l.unclearPrice?.let { n = n.withSpokenPrice(it, false, i) }
        change(n)
        if (newWord) viewModelScope.launch { shop.learnName(i.id, l.heard) }
    }

    /** From the row sheet: a price is remembered unless it is for this bill only. */
    fun saveRow(l: Line, price: Long?, thisBillOnly: Boolean) {
        val i = l.itemId?.let(::item)
        val keep = i != null && price != null && !thisBillOnly && price != i.price
        change(l.copy(checked = true, unclearPrice = null, rate = if (price == null || (i != null && (keep || price == i.price))) null else price))
        if (keep) items = items?.plus(i.id to i.copy(price = price)) // so the row is not yellow until the database answers
        if (keep) viewModelScope.launch { shop.setPrice(i.id, price) }
        sheet = null
    }

    fun setCustomer(id: Long?) { customerId = id; settings.saveSlip(slip, id) }
    fun newCustomer(name: String, mobile: String?, then: (Long) -> Unit = ::setCustomer) = viewModelScope.launch {
        val id = shop.addCustomer(name.trim(), mobile)
        shop.customers.first { list -> list.any { it.customer.id == id } }.let { customers = it }
        then(id)
    }

    // ---- items

    fun found(why: Finding, i: Item) {
        sheet = null
        when (why) {
            Finding.ToAdd -> add(i)
            is Finding.ForRow -> setItem(why.line, i)
            is Finding.ForBarcode -> { add(i); viewModelScope.launch { shop.learnBarcode(why.code, i.id) } }
        }
    }

    fun newItem(name: String, base: Base, price: Long?, why: Finding?) = viewModelScope.launch {
        val id = shop.addItem(name.trim(), base, price)
        items = shop.items.first { l -> l.any { it.id == id } }.associateBy { it.id }
        if (why == null) sheet = null else found(why, item(id)!!)
    }

    fun saveItem(i: Item) = viewModelScope.launch { shop.changeItem(i); sheet = null }
    fun hideItem(i: Item) = viewModelScope.launch { shop.hide(i.id); sheet = null }

    fun scanned(code: String) {
        if (sheet != null || items == null) return
        viewModelScope.launch {
            val i = shop.byBarcode(code)?.let(::item)
            if (i != null) add(i) else sheet = Sheet.Find(Finding.ForBarcode(code))
        }
    }

    // ---- listening

    private val recorder = Recorder()
    private var listening by mutableStateOf(false)
    private var writing by mutableIntStateOf(0)
    private var earsState by mutableStateOf(Mic.OPENING)
    private var ears: SpeechToText? = null
    val mic by derivedStateOf {
        when { listening -> Mic.LISTENING; earsState != Mic.READY -> earsState; writing > 0 -> Mic.WRITING; else -> Mic.READY }
    }

    /** Opened when the slip is first shown, so the first press is as quick as the rest. */
    fun openEars() {
        if (ears != null || opening) return
        opening = true
        viewModelScope.launch {
            earsState = try { ears = home.ears(); Mic.READY } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                Log.e("Desk", "speech engine", e) // a missing library is an Error, not an Exception
                Mic.BROKEN
            }
            opening = false
        }
    }
    private var opening = false

    fun startListening() {
        if (listening || ears == null) return
        message = null
        // onFull comes from the recording thread
        if (recorder.start { viewModelScope.launch { stopListening() } }) listening = true else message = Message(words.micBusy)
    }

    fun stopListening() {
        if (!listening) return
        val sound = recorder.stop() // here, not later: the owner may press again at once
        listening = false
        val engine = ears ?: return
        writing++
        viewModelScope.launch {
            try {
                val expect = items.orEmpty().values.sortedWith(compareByDescending<Item> { it.sold }.thenBy { it.id }).take(SpeechToText.MAX_EXPECTED).map { it.ta }
                val text = if (sound.size < SpeechToText.SAMPLE_RATE / 3) "" else withContext(Dispatchers.Default) { engine.hear(sound, expect) }
                if (!write(text)) message = Message(words.heardNothing)
            } catch (e: IllegalStateException) {
                Log.e("Desk", "hear", e)
                message = Message(words.heardNothing)
            } finally { writing-- }
        }
    }

    override fun onCleared() {
        if (listening) recorder.stop()
        ears?.close()
    }

    // ---- paying

    fun finish(tendered: Long?, restBy: PayKind?) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                val bill = shop.makeBill(slip, items.orEmpty(), customer?.customer, Settlement(total, tendered, restBy), System.currentTimeMillis())
                customerId = null
                message = null
                put(Slip())
                page = Page.Receipt(bill, fromBook = false)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Log.e("Desk", "save bill", e)
                message = Message(words.saveFailed)
            } finally { saving = false }
        }
    }

    fun openBill(no: Long) = viewModelScope.launch { shop.bill(no)?.let { page = Page.Receipt(it, fromBook = true) } }
    fun cancelBill(p: Page.Receipt) = viewModelScope.launch {
        shop.cancel(p.bill.bill.no, System.currentTimeMillis())
        shop.bill(p.bill.bill.no)?.let { page = p.copy(bill = it) }
    }

    // ---- the owner

    fun signedIn(mobile: String) {
        settings.mobile = mobile
        page = if (settings.shopName.isEmpty()) Page.ShopDetails(true) else Page.Slip
    }
    /** The shop's book stays on the phone. */
    fun signOut() { settings.mobile = ""; page = Page.SignIn }

    fun back(): Boolean {
        if (sheet != null) { sheet = null; return true }
        if (scanning) { scanning = false; return true }
        page = when (val p = page) {
            Page.SignIn, Page.Slip -> return false
            is Page.ShopDetails -> if (p.first) return false else Page.Book
            is Page.Receipt -> if (p.fromBook) Page.Book else Page.Slip
            is Page.Account, Page.Prices -> Page.Book
            Page.Pay, Page.Book -> Page.Slip
        }
        return true
    }
}
