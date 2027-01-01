package com.vaaikanakku.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.*
import com.vaaikanakku.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QUICK = mapOf(
    Base.KG to listOf(100 to Unit_.G, 250 to Unit_.G, 500 to Unit_.G, 1 to Unit_.KG, 2 to Unit_.KG, 5 to Unit_.KG, 10 to Unit_.KG, 25 to Unit_.KG),
    Base.L to listOf(100 to Unit_.ML, 200 to Unit_.ML, 500 to Unit_.ML, 1 to Unit_.L, 2 to Unit_.L, 3 to Unit_.L, 5 to Unit_.L, 15 to Unit_.L),
    Base.PC to listOf(1 to Unit_.PC, 2 to Unit_.PC, 3 to Unit_.PC, 4 to Unit_.PC, 5 to Unit_.PC, 6 to Unit_.PC, 10 to Unit_.PC, 1 to Unit_.DOZEN),
)

@Composable
private fun <T> ChipRow(options: List<T>, chosen: T?, label: (T) -> String, onPick: (T) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (o in options) Chip(label(o), o == chosen, { onPick(o) }, Modifier.weight(1f))
}

@Composable
fun RowSheet(d: Desk, l: Line) {
    val w = LocalWords.current
    val item = l.itemId?.let(d::item)
    val base = item?.base ?: l.unit.base
    val first = remember { if (l.worth != null) plain(l.worthQty(item) ?: 1000) else plain(l.qty) }
    var unit by remember { mutableStateOf(if (item != null && l.unit.base != item.base) null else l.unit) }
    var qty by remember { mutableStateOf(if (unit == null) "" else first) }
    var price by remember { mutableStateOf(l.price(item)?.let(::plainRupees) ?: "") }
    var once by remember { mutableStateOf(l.rate != null && item?.price != null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun done() {
        val q = milli(qty)
        val p = if (price.isBlank()) null else paise(price)?.takeIf { it > 0 }
        val u = unit
        if (q == null || u == null || (p == null && (price.isNotBlank() || item?.price == null))) { error = w.badNumberField; return }
        val sameWorth = l.worth != null && qty == first && u == l.unit
        d.saveRow(if (sameWorth) l else l.copy(qty = q, unit = u, worth = null), p ?: item?.price, once)
    }

    Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.nameOf(l), Modifier.weight(1f), 23.sp, weight = FontWeight.Bold)
            TextLink(w.otherItem, { d.sheet = Sheet.Find(Finding.ForRow(l)) })
        }
        for (four in QUICK.getValue(unit?.base ?: base).chunked(4)) ChipRow(four, four.firstOrNull { it.second == unit && milli(qty) == it.first * 1000L }, { (n, u) -> "$n ${w.unit(u)}".trim() }) { (n, u) -> qty = "$n"; unit = u; error = null }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Field(qty, { qty = it.take(8); error = null }, w.quantity, Modifier.width(120.dp), keyboard = KeyboardType.Decimal)
            Row(Modifier.weight(1f).height(56.dp), Arrangement.spacedBy(6.dp)) {
                val units = if (item != null) Unit_.entries.filter { it.base == base } else listOf(Unit_.KG, Unit_.L, Unit_.PC)
                for (u in units) Chip(if (u == Unit_.PC) w.base(Base.PC) else w.unit(u), u == unit, { unit = u; error = null }, Modifier.weight(1f).fillMaxHeight())
            }
        }
        Field(price, { price = it.take(9); error = null }, w.priceFor(unit?.base ?: base), before = "₹", keyboard = KeyboardType.Decimal, onDone = ::done)
        if (item?.price != null) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { once = !once }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(if (once) Ink else Paper).border(2.dp, Ink, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)), Alignment.Center) {
                if (once) Icon(Icons.tick, null, Paper, Modifier.size(20.dp))
            }
            Text(w.onlyThisBill, size = 17.sp)
        }
        Note(error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton(w.remove, { d.remove(l) }, Modifier.weight(1f).heightIn(min = 60.dp), color = Night)
            BigButton(w.done, ::done, Modifier.weight(1.4f))
        }
    }
}

@Composable
fun FindSheet(d: Desk, why: Finding) {
    val w = LocalWords.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf(if (why is Finding.ForRow && why.line.itemId == null && why.line.options.isEmpty()) why.line.heard else "") }
    val all = d.items.orEmpty().values
    val likely = (why as? Finding.ForRow)?.line?.options.orEmpty().mapNotNull(d::item)
    val hits by produceState(emptyList<Item>(), q, d.items) {
        value = withContext(Dispatchers.Default) { if (q.isBlank()) (likely + search(all, q)).distinctBy { it.id } else search(all, q) }
    }
    LaunchedEffect(Unit) { d.openCatalogue() }
    val cat = d.catalogue
    // thirty thousand names: off the screen's thread, and only the last thing typed
    val packets by produceState(emptyList<Catalogue.Product>(), hits, cat) {
        value = if (cat == null || q.isBlank() || why is Finding.ForBarcode) emptyList() else { delay(120); withContext(Dispatchers.Default) { cat.search(q, hits) } }
    }
    Column(Modifier.fillMaxHeight()) {
        Text(when (why) { Finding.ToAdd -> w.typeItem; is Finding.ForRow -> w.whichItem; is Finding.ForBarcode -> w.newBarcode }, Modifier.padding(bottom = 10.dp), 22.sp, weight = FontWeight.Bold)
        // "sugar 2 kg" typed whole goes the same way as speech
        Field(q, { q = it }, w.find, showLabel = false, onDone = { if (why == Finding.ToAdd && q.isNotBlank()) scope.launch { if (d.write(q)) d.sheet = null } })
        LazyColumn(Modifier.weight(1f).padding(top = 6.dp)) {
            items(hits, { it.id }) { i -> ItemRow(d, i) { d.found(why, i) } }
            if (packets.isNotEmpty()) item { Text(w.packets, Modifier.padding(top = 18.dp, bottom = 4.dp), 17.sp, Pencil, FontWeight.SemiBold) }
            items(packets, { it.code }) { p ->
                Text(p.name, Modifier.fillMaxWidth().ruleBelow().clickable(role = Role.Button) { d.sheet = Sheet.NewItem(p.name, why, p.code) }.heightIn(min = 56.dp).wrapContentHeight().padding(vertical = 8.dp), 18.sp)
            }
            if (q.isNotBlank()) item { TextLink(w.addNamed(q.trim()), { d.sheet = Sheet.NewItem(q.trim(), why) }, Modifier.padding(vertical = 6.dp)) }
        }
    }
}

@Composable
fun ItemRow(d: Desk, i: Item, onClick: () -> Unit) {
    val w = LocalWords.current
    TwoSides(d.nameOf(i), if (w.lang == Lang.TA) i.en else i.ta, i.price?.let { "${rupees(it)} / ${w.base(i.base)}" }, w.noPriceYet, onClick)
}

/** A row in any list: name and detail on the left, an amount on the right. */
@Composable
fun TwoSides(left: String, small: String?, right: String?, none: String = "", onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().ruleBelow().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 60.dp).padding(vertical = 6.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(left, size = 19.sp)
        if (small != null && small != left) Text(small, size = 15.sp, color = Pencil)
    }
    if (right != null) Text(right, size = 18.sp, weight = FontWeight.SemiBold) else if (none.isNotEmpty()) Text(none, size = 16.sp, color = Pencil)
}

@Composable
private fun ItemForm(title: String, startName: String, startBase: Base, startPrice: Long?, extra: @Composable () -> Unit = {}, hint: @Composable () -> Unit = {}, onSave: (String, Base, Long?) -> Unit) {
    val w = LocalWords.current
    var name by remember { mutableStateOf(startName) }
    var base by remember { mutableStateOf(startBase) }
    var price by remember { mutableStateOf(startPrice?.let(::plainRupees) ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        val p = if (price.isBlank()) null else paise(price)?.takeIf { it > 0 }
        if (name.isBlank() || (p == null && price.isNotBlank())) error = w.badNumberField else onSave(name.trim(), base, p)
    }
    Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
        Text(title, size = 22.sp, weight = FontWeight.Bold)
        hint()
        Field(name, { name = it.take(60) }, w.name)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(w.soldBy, size = 17.sp); ChipRow(Base.entries, base, w::base) { base = it } }
        Field(price, { price = it.take(9); error = null }, w.priceFor(base), before = "₹", keyboard = KeyboardType.Decimal, onDone = ::save)
        Note(error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { extra(); BigButton(w.save, ::save, Modifier.weight(1f)) }
    }
}

@Composable
fun NewItemSheet(d: Desk, s: Sheet.NewItem) {
    val row = (s.why as? Finding.ForRow)?.line
    val w = LocalWords.current
    ItemForm(w.addNew, s.name, row?.unit?.base ?: Base.PC, null, hint = {
        if (s.why is Finding.ForBarcode && s.code != null) {
            Text(w.checkPacket, size = 17.sp)
            if (!hasSize(s.name)) Text(w.checkSize, size = 17.sp, weight = FontWeight.SemiBold)
            TextLink(w.haveIt, { d.sheet = Sheet.Find(s.why) })
        }
    }) { n, b, p -> d.newItem(n, b, p, s.why, s.code) }
}

@Composable
fun EditItemSheet(d: Desk, i: Item) {
    val w = LocalWords.current
    val tamil = w.lang == Lang.TA
    ItemForm(d.nameOf(i), d.nameOf(i), i.base, i.price, extra = { LineButton(w.hide, { d.hideItem(i) }, Modifier.width(150.dp), color = Night) }) { n, b, p ->
        // An item the owner added has one name for both languages.
        val same = i.ta == i.en
        d.saveItem(i.copy(ta = if (tamil || same) n else i.ta, en = if (!tamil || same) n else i.en, base = b, price = p))
    }
}

@Composable
fun WhoSheet(d: Desk) = Column {
    val w = LocalWords.current
    Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(w.whose, Modifier.weight(1f), 22.sp, weight = FontWeight.Bold)
        if (d.customer != null) TextLink(w.walkIn, { d.setCustomer(null); d.sheet = null })
    }
    CustomerPicker(d, Modifier.weight(1f, fill = false)) { d.setCustomer(it); d.sheet = null }
}

@Composable
fun CustomerPicker(d: Desk, modifier: Modifier = Modifier, onPick: (Long) -> Unit) {
    val w = LocalWords.current
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(d.customers.isEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    if (adding) Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Field(name, { name = it.take(40) }, w.customerName)
        Field(mobile, { v -> mobile = v.filter(Char::isDigit).take(10); error = null }, w.mobileMaybe, before = "+91", keyboard = KeyboardType.Phone)
        Note(error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (d.customers.isNotEmpty()) LineButton(w.back, { adding = false }, Modifier.weight(1f).heightIn(min = 60.dp))
            BigButton(w.save, { if (mobile.isNotEmpty() && !validMobile(mobile)) error = w.badNumber else d.newCustomer(name, mobile.ifEmpty { null }, onPick) }, Modifier.weight(2f), enabled = name.isNotBlank())
        }
    } else Column(modifier) {
        Field(name, { name = it }, w.find, showLabel = false)
        val hits = d.customers.filter { c -> name.isBlank() || c.customer.name.contains(name.trim(), true) || c.customer.mobile?.contains(name.trim()) == true }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(hits, { it.customer.id }) { c -> TwoSides(c.customer.name, c.customer.mobile, if (c.owes > 0) rupees(c.owes) else null) { onPick(c.customer.id) } }
        }
        LineButton(w.newCustomer, { adding = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
fun LicencesSheet() {
    val c = androidx.compose.ui.platform.LocalContext.current
    val lines = remember { c.assets.open("licences.txt").bufferedReader().use { it.readLines() } }
    LazyColumn { items(lines) { Text(it, size = 15.sp) } }
}
