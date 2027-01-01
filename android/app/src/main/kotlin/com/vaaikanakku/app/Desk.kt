package com.vaaikanakku.app

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vaaikanakku.app.data.Backup
import com.vaaikanakku.app.data.CustomerOwes
import com.vaaikanakku.app.data.FullBill
import com.vaaikanakku.app.data.Source
import com.vaaikanakku.app.ui.Lang
import com.vaaikanakku.app.ui.Words
import com.vaaikanakku.core.*
import com.vaaikanakku.speech.SpeechToText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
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
    data object Safe : Page
    data object Offers : Page
    data object ChangeNumber : Page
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
    data class NewItem(val name: String, val why: Finding?, val code: String? = null, val packet: Packet? = null) : Sheet
    data class EditItem(val item: Item) : Sheet
    data object Who : Sheet
    /** [only]: opened from one row. */
    data class Discount(val only: Long? = null) : Sheet
    data object Licences : Sheet
    data object TypeCode : Sheet
    data object SignOut : Sheet
    data class Restore(val file: Uri) : Sheet
    data object Printers : Sheet
}

data class Message(val text: String, val undo: Slip? = null, val action: Pair<String, () -> Unit>? = null)
/** What can be taken out for Excel. */
enum class Table { BILLS, PRICES, DUES }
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
    /** How much less than the actual prices. */
    val saved by derivedStateOf { slip.actualTotal(::item) - total }
    val doubt by derivedStateOf { if (items == null) null else slip.firstDoubt(::item) }

    /** A discount on the whole shop rides along on every item. */
    var shopOff by mutableStateOf(settings.shopOff); private set
    private fun withShopOff(i: Item) = i.copy(shopOff = shopOff)

    fun item(id: Long): Item? = items?.get(id)
    fun nameOf(l: Line) = l.itemId?.let(::item)?.let(::nameOf) ?: l.name
    fun nameOf(i: Item) = if (words.lang == Lang.TA) i.ta else i.en

    /** Packets known by barcode. Read when first needed, so that it does not slow down opening the app. */
    var catalogue by mutableStateOf<Catalogue?>(null); private set
    private val reading by lazy { viewModelScope.async { withContext(Dispatchers.Default) { Catalogue.open() }.also { catalogue = it } } }
    fun openCatalogue() { reading }

    init {
        if (settings.owner.isEmpty()) settings.owner = settings.mobile // from a version that did not note it
        settings.loadSlip().let { (s, c) -> slip = s; customerId = c }
        viewModelScope.launch {
            settings.starterItems = shop.stockNames(settings.starterItems)
            launch { shop.items.collect { list -> items = list.associateBy({ it.id }, ::withShopOff); parser = null } }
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

    private fun put(s: Slip, said: String? = null, marks: Set<Long> = emptySet(), before: Slip = slip) {
        if (said != null) message = Message(said, undo = before)
        slip = s
        spoken = null // a change by hand: what is said next goes on from here
        touched = marks
        settings.saveSlip(s, customerId)
    }

    fun undo(to: Slip) { put(to); message = null }

    /** Typed words onto the slip. False if there was nothing in them. */
    suspend fun write(text: String): Boolean {
        val p = parser()
        val r = slip.write(withContext(Dispatchers.Default) { p.parse(text, typed = true) }, ::item)
        if (r.added + r.removed == 0) return false
        put(r.slip, if (r.added > 0) words.added(r.added) else words.removed, r.touched)
        return true
    }

    private class Spoken(val before: Slip, val text: String)
    private var spoken: Spoken? = null

    /**
     * Writes the next stretch of a list being spoken. The whole list so far is read again each time,
     * because "சர்க்கரை" and "ரெண்டு கிலோ" may come in different breaths.
     */
    private suspend fun writeSpoken(text: String): Boolean {
        val p = parser()
        var all: Spoken
        var heard: List<Heard>
        do { // again if the owner changed the slip meanwhile
            val s = spoken
            all = Spoken(s?.before ?: slip, if (s == null) text else s.text + "\n" + text)
            heard = withContext(Dispatchers.Default) { p.parse(all.text) }
        } while (spoken !== s || all.before !== (s?.before ?: slip))
        val r = all.before.write(heard, ::item)
        if (r.added + r.removed > 0) put(r.slip, if (r.added > 0) words.added(r.added) else words.removed, r.touched, all.before)
        spoken = all
        return r.added + r.removed > 0
    }

    /** The owner is about to answer a row: the list goes on after it, and does not write over it. */
    fun keepRows() { spoken = null }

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
        val own = l.unit.base == i?.base
        val saved = l.savedPrice(i)
        val overMrp = own && i?.mrp != null && price != null && price > i.mrp!! // the row asks; it is not remembered before the answer
        val keep = i != null && price != null && !thisBillOnly && price != saved && !overMrp
        change(l.copy(checked = true, noUnit = false, unclearPrice = null, rate = if (price == null || (i != null && (keep || price == saved))) null else price))
        if (keep) items = items?.plus(i.id to if (own) i.copy(price = price) else i.copy(otherBase = l.unit.base, otherPrice = price)) // so the row is not yellow until the database answers
        if (keep) viewModelScope.launch { if (own) shop.setPrice(i.id, price) else shop.setOtherPrice(i.id, l.unit.base, price) }
        sheet = null
    }

    // ---- discount

    fun discount(s: Slip) { put(s, words.discountDone); sheet = null }

    /** On every bill from now on. [which] null: the whole shop. */
    fun keepDiscount(off: Int?, which: Set<Long>?) {
        if (which == null) { settings.shopOff = off; shopOff = off; items = items?.mapValues { withShopOff(it.value) } }
        else { items = items?.mapValues { (id, i) -> if (id in which) i.copy(off = off) else i }; viewModelScope.launch { shop.setDiscount(which, off) } }
        message = Message(if (off == null) words.discountGone else words.discountKept(com.vaaikanakku.app.ui.percentText(off)))
    }

    fun setCustomer(id: Long?) { customerId = id; settings.saveSlip(slip, id) }
    fun saveCustomer(known: Long?, name: String, mobile: String?, then: (Long) -> Unit = ::setCustomer) = viewModelScope.launch {
        val id = shop.saveCustomer(known, name.trim(), mobile)
        shop.customers.first { list -> list.any { it.customer.id == id } }.let { customers = it }
        then(id)
    }

    // ---- items

    fun found(why: Finding, i: Item) {
        sheet = null
        when (why) {
            Finding.ToAdd -> add(i)
            is Finding.ForRow -> setItem(why.line, i)
            is Finding.ForBarcode -> viewModelScope.launch {
                if (shop.learnBarcode(why.code, i.id)) add(i) else message = Message(words.codeTaken)
            }
        }
    }

    /** Something else in the shop that goes by the same name. */
    fun sameName(i: Item): Item? = nameKey(i.ta).let { k -> if (k.isEmpty()) null else items.orEmpty().values.firstOrNull { it.id != i.id && (nameKey(it.ta) == k || nameKey(it.en) == k) } }

    /** The shop has it already: no second entry, but this packet's barcode is worth knowing. */
    fun useInstead(i: Item, why: Finding, code: String?) {
        found(why, i)
        if (code != null && why !is Finding.ForBarcode) viewModelScope.launch { shop.learnBarcode(code, i.id) }
    }

    private var adding = false
    fun newItem(i: Item, why: Finding?, code: String?, source: Source = Source.OWNER) {
        if (adding) return // a second tap while the first is being saved
        adding = true
        viewModelScope.launch {
            try {
                val id = shop.addItem(i, code, source)
                items = shop.items.first { l -> l.any { it.id == id } }.associateBy({ it.id }, ::withShopOff)
                if (why == null) sheet = null else found(why, item(id)!!)
            } catch (e: IllegalStateException) {
                if (e is CancellationException) throw e
                message = Message(words.codeTaken); sheet = null
            } finally { adding = false }
        }
    }

    fun saveItem(i: Item) = viewModelScope.launch { shop.changeItem(i); sheet = null }
    fun hideItem(i: Item) = viewModelScope.launch { shop.hide(i.id); sheet = null }
    fun removeBarcode(code: String, i: Item) = viewModelScope.launch { shop.removeBarcode(code, i.id) }

    /** New stock came with a higher MRP. */
    fun newMrp(l: Line, mrp: Long) {
        val i = l.itemId?.let(::item) ?: return
        items = items?.plus(i.id to i.copy(mrp = mrp, price = mrp))
        change(l.copy(rate = null))
        viewModelScope.launch { shop.setMrp(i.id, mrp, mrp) }
    }

    /** True: on the slip. False: the app has a question. */
    val beeps = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    private val scans = Mutex()

    /** Packets seen close together wait for each other. While the owner answers about one, others are not read. */
    fun scanned(code: String) {
        if (sheet != null || items == null) return
        viewModelScope.launch {
            scans.withLock {
                if (sheet != null) return@withLock
                val i = shop.byBarcode(code)?.let(::item)
                if (i == null) ask(reading.await().byBarcode(code)?.packet(), Finding.ForBarcode(code), code)
                else {
                    add(i)
                    val n = slip.lines.firstOrNull { it.id in touched }?.takeIf { it.unit == Unit_.PC }?.qty ?: 0
                    if (n > 1000) message = message?.copy(text = words.addedItem("${nameOf(i)} × ${quantity(n)}"))
                    beeps.emit(true)
                }
            }
        }
    }
    private suspend fun ask(p: Packet?, why: Finding, code: String) {
        sheet = if (p != null) Sheet.NewItem(p.title, why, code, p) else Sheet.Find(why)
        beeps.emit(false)
    }

    /** A packet from the big list: the shop's own item if its barcode is known here, else a new one. */
    fun pick(p: Catalogue.Product, why: Finding) = viewModelScope.launch {
        val own = shop.byBarcode(p.code)?.let(::item)
        if (own != null) found(why, own) else sheet = Sheet.NewItem(p.name, why, p.code, p.packet())
    }

    // ---- keeping the book safe

    var busy by mutableStateOf(false); private set
    var backedUpAt by mutableLongStateOf(settings.backedUpAt); private set
    var opened by mutableStateOf<Backup.Inside?>(null); private set
    var billsHere by mutableLongStateOf(0); private set
    var backupError by mutableStateOf<String?>(null)
    private val files get() = getApplication<App>().contentResolver

    /** Saves the book and opens the file again: a backup that cannot be read is worse than none. */
    fun backUp(to: Uri, password: String) = work({ message = Message(words.backupFailed) }) {
        val at = System.currentTimeMillis()
        val n = withContext(Dispatchers.IO) {
            home.backup.write(files.openOutputStream(to, "wt") ?: throw IOException("No file"), password, at)
            try { home.backup.open(files.openInputStream(to) ?: throw IOException("No file"), password).bills } finally { home.backup.discard() }
        }
        settings.backedUpAt = at
        backedUpAt = at
        message = Message(words.backedUp(n))
    }

    fun openBackup(from: Uri, password: String) = work({ e ->
        backupError = when (e) { is Sealed.WrongPassword -> words.wrongPassword; is Backup.TooNew -> words.newerBackup; else -> words.notBackup }
    }) {
        backupError = null
        billsHere = shop.billCount()
        val found = withContext(Dispatchers.IO) { home.backup.open(files.openInputStream(from) ?: throw IOException("No file"), password) }
        if (sheet is Sheet.Restore) opened = found else withContext(Dispatchers.IO) { home.backup.discard() } // closed meanwhile
    }

    fun closeBackup() { if (opened != null) home.backup.discard(); opened = null; backupError = null }
    fun acceptBackup() { home.backup.accept(); opened = null; home.restart() }

    fun export(t: Table, to: Uri) = work({ message = Message(words.backupFailed) }) {
        withContext(Dispatchers.IO) {
            (files.openOutputStream(to, "wt") ?: throw IOException("No file")).bufferedWriter().use { o ->
                when (t) { Table.BILLS -> shop.billsCsv(o); Table.PRICES -> shop.pricesCsv(o); Table.DUES -> shop.duesCsv(o) }
            }
        }
        message = Message(words.exported)
    }

    private fun work(failed: (Exception) -> Unit, what: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { what() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.e("Desk", "backup", e); failed(e) } finally { busy = false }
        }
    }

    // ---- listening

    private val recorder = home.recorder()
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

    private var hearing: Job? = null

    /** Listens until [stopListening], through any pause. Rows appear on the slip after each short pause. */
    fun startListening() {
        val engine = ears
        if (listening || engine == null) return
        message = null
        val sound = Channel<FloatArray>(Channel.UNLIMITED)
        listening = true
        mine = sound
        stopMic = recorder.start(
            onReady = { viewModelScope.launch { if (mine === sound) micOpen = true } },
            onSound = { sound.trySend(it) },
            onEnd = { ok -> sound.close(if (ok) null else MicBusy()) },
        )
        writing++
        val before = hearing
        hearing = viewModelScope.launch {
            var wrote = false
            var silent = 0 // samples since something was last heard
            suspend fun take(text: String) {
                if (text.isEmpty()) return
                silent = 0
                if (writeSpoken(text)) wrote = true
                if (mine === sound && saysDone(text)) stopListening()
            }
            try {
                before?.join() // the list before this one comes first on the slip
                spoken = null
                val known = items.orEmpty().values
                withContext(Dispatchers.Default) { engine.listen(SpeechToText.expected(known)) }.use { l ->
                    for (first in sound) {
                        // a slow phone falls behind while it writes: then take all that is waiting
                        val parts = mutableListOf(first)
                        while (parts.size < 100) parts += sound.tryReceive().getOrNull() ?: break
                        val part = FloatArray(parts.sumOf { it.size }).also { all -> parts.fold(0) { at, p -> p.copyInto(all, at); at + p.size } }
                        silent += part.size
                        take(withContext(Dispatchers.Default) { l.feed(part) })
                        if (mine === sound && silent > FORGOTTEN) stopListening()
                    }
                    take(withContext(Dispatchers.Default) { l.finish() })
                }
                if (!wrote) message = Message(words.heardNothing)
            } catch (e: MicBusy) {
                if (mine === sound) stopListening()
                message = Message(words.micBusy)
            } catch (e: IllegalStateException) {
                if (e is CancellationException) throw e
                Log.e("Desk", "hear", e)
                if (mine === sound) stopListening()
                message = Message(words.heardNothing)
            } finally { spoken = null; writing-- }
        }
    }
    private var mine: Channel<FloatArray>? = null
    private var stopMic = {}
    private class MicBusy : Exception()
    /** The microphone is really on, a moment after the tap. */
    var micOpen by mutableStateOf(false); private set

    fun stopListening() {
        if (!listening) return
        stopMic()
        mine = null
        listening = false
        micOpen = false
    }

    private companion object { const val FORGOTTEN = SpeechToText.SAMPLE_RATE * 60 }

    override fun onCleared() {
        stopMic()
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

    /** One phone holds one shop's book, and only its owner's number opens it. */
    fun belongsToOther(mobile: String) = settings.owner.isNotEmpty() && settings.owner != mobile

    fun signedIn(mobile: String) {
        if (belongsToOther(mobile)) return
        settings.owner = mobile
        settings.mobile = mobile
        page = if (settings.shopName.isEmpty()) Page.ShopDetails(true) else Page.Slip
    }
    /** The shop's book stays on the phone. */
    fun numberChanged(mobile: String) { settings.owner = mobile; settings.mobile = mobile; page = Page.Book; message = Message(words.numberChanged) }
    fun signOut() { settings.mobile = ""; page = Page.SignIn }

    fun back(): Boolean {
        if (sheet != null) { sheet = null; return true }
        if (scanning) { scanning = false; return true }
        page = when (val p = page) {
            Page.SignIn, Page.Slip -> return false
            is Page.ShopDetails -> if (p.first) return false else Page.Book
            is Page.Receipt -> if (p.fromBook) Page.Book else Page.Slip
            is Page.Account, Page.Prices, Page.Safe, Page.ChangeNumber -> Page.Book
            Page.Offers -> Page.Prices
            Page.Pay, Page.Book -> Page.Slip
        }
        return true
    }
}
