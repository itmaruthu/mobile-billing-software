package com.vaaikanakku.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.*
import com.vaaikanakku.app.data.Source
import com.vaaikanakku.app.data.What
import com.vaaikanakku.core.*
import java.text.SimpleDateFormat
import java.util.Locale

/** The rates in force since September 2025, in hundredths of a percent. */
private val GST = listOf(0, 500, 1800, 4000)

/**
 * An item, new or being changed. A packet has a size and an MRP; anything loose has a unit it is sold by.
 * [useOther] is offered when the shop already has something of the same name.
 */
@Composable
private fun ItemForm(
    d: Desk, title: String, start: Item, packet: Packet?, useOther: ((Item) -> Unit)?, hint: @Composable () -> Unit = {}, extra: @Composable () -> Unit = {}, below: @Composable () -> Unit = {}, onSave: (Item) -> Unit,
) {
    val w = LocalWords.current
    val tamil = w.lang == Lang.TA
    var name by remember { mutableStateOf(packet?.name ?: d.nameOf(start)) }
    var size by remember { mutableStateOf(packet?.pack?.let { plain(it.qty) } ?: "") }
    var sizeUnit by remember { mutableStateOf(packet?.pack?.unit ?: Unit_.G) }
    var brand by remember { mutableStateOf(packet?.brand ?: "") }
    var category by remember { mutableStateOf(packet?.category) }
    var base by remember { mutableStateOf(start.base) }
    var mrp by remember { mutableStateOf(start.mrp?.let(::plainRupees) ?: "") }
    var price by remember { mutableStateOf(start.price?.let(::plainRupees) ?: "") }
    var other by remember { mutableStateOf(start.otherPrice?.let(::plainRupees) ?: "") }
    var ownPrice by remember { mutableStateOf(start.price != null) } // until then the price follows the MRP
    var hsn by remember { mutableStateOf(start.hsn) }
    var gst by remember { mutableStateOf(start.gst) }
    var more by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var same by remember { mutableStateOf<Pair<Item, Item>?>(null) } // the one the shop has, and this one

    fun money(t: String) = if (t.isBlank()) null else paise(t)?.takeIf { it > 0 }
    fun save() {
        same = null
        val p = money(price)
        val m = if (base == Base.PC) money(mrp) else null
        val second = when { packet != null -> null; base == Base.KG -> Base.PC; base == Base.PC -> Base.KG; else -> null }
        val o = if (second == null) null else money(other)
        val pack = if (packet == null || size.isBlank()) null else milli(size)?.let { Pack(it, sizeUnit) }
        error = when {
            name.isBlank() -> w.needItemName
            (p == null && price.isNotBlank()) || (second != null && o == null && other.isNotBlank()) || (base == Base.PC && money(mrp) == null && mrp.isNotBlank()) || (packet != null && pack == null && size.isNotBlank()) -> w.badNumberField
            p != null && m != null && p > m -> w.overMrp(rupees(m))
            hsn.isNotEmpty() && hsn.length !in setOf(4, 6, 8) -> w.badHsn
            else -> null
        }
        if (error != null) return
        val facts = packet?.let { Packet(name.trim(), pack, brand.trim(), category) }
        val called = facts?.title ?: name.trim()
        val one = facts != null || start.ta == start.en // an item the owner added has one name for both languages
        val i = start.copy(ta = if (tamil || one) called else start.ta, en = if (!tamil || one) called else start.en, base = base, price = p, mrp = m, packet = facts, hsn = hsn, gst = gst, otherBase = if (o == null) null else second, otherPrice = o)
        val other = d.sameName(i)
        if (other != null) same = other to i else onSave(i)
    }

    val scroll = rememberScrollState()
    LaunchedEffect(error, same) { if (error != null || same != null) { withFrameNanos { }; scroll.animateScrollTo(scroll.maxValue) } } // the answer is asked for at the bottom
    Column(Modifier.verticalScroll(scroll), Arrangement.spacedBy(14.dp)) {
        Text(title, size = 22.sp, weight = FontWeight.Bold)
        hint()
        Field(name, { name = it.take(60); error = null; same = null }, w.name)
        if (packet != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Field(size, { size = it.take(7); error = null; same = null }, w.packSize, Modifier.width(104.dp), keyboard = KeyboardType.Decimal)
                    Row(Modifier.weight(1f).height(56.dp), Arrangement.spacedBy(5.dp)) {
                        for (u in listOf(Unit_.G, Unit_.KG, Unit_.ML, Unit_.L, Unit_.PC)) Chip(w.packUnit(u), u == sizeUnit, { sizeUnit = u }, Modifier.weight(1f).fillMaxHeight(), tight = true)
                    }
                }
                if (size.isBlank()) Note(w.checkSize)
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(w.soldBy, size = 17.sp); ChipRow(Base.entries, base, w::base) { base = it } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            if (packet != null) Field(mrp, { mrp = it.take(9); if (!ownPrice) price = mrp; error = null }, "MRP", Modifier.weight(1f), before = "₹", keyboard = KeyboardType.Decimal)
            Field(price, { price = it.take(9); ownPrice = price.isNotEmpty(); error = null }, if (packet != null) w.yourPrice else w.priceFor(base), Modifier.weight(1f), before = "₹", keyboard = KeyboardType.Decimal, onDone = ::save)
            if (packet == null && base != Base.L) Field(other, { other = it.take(9); error = null }, w.priceFor(if (base == Base.KG) Base.PC else Base.KG), Modifier.weight(1f), before = "₹", keyboard = KeyboardType.Decimal, onDone = ::save)
        }
        if (packet == null && base != Base.L) Text(w.twoPrices, size = 16.sp, color = Pencil)
        TextLink(if (more) w.less else w.more, { more = !more })
        if (more) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (packet != null) {
                Field(brand, { brand = it.take(30) }, w.brand)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(w.kind, size = 17.sp)
                    for (three in Category.entries.chunked(3)) ChipRow(three, category, w::category, tight = true) { category = if (category == it) null else it }
                }
            } else if (base == Base.PC) Field(mrp, { mrp = it.take(9); error = null }, "MRP", before = "₹", keyboard = KeyboardType.Decimal)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(w.gst, size = 17.sp)
                ChipRow(GST, gst, { "${it / 100}%" }) { gst = if (gst == it) null else it }
            }
            Field(hsn, { v -> hsn = v.filter(Char::isDigit).take(8); error = null }, w.hsn, keyboard = KeyboardType.Number)
            Text(w.gstNote, size = 16.sp, color = Pencil)
        }
        below()
        Note(error)
        same?.let { (other, this_) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(w.already(d.nameOf(other) + (other.price?.let { ", " + rupees(it) } ?: "")), size = 18.sp, weight = FontWeight.SemiBold)
                if (useOther != null) Choice(w.useThat, { useOther(other) }, Modifier.fillMaxWidth())
                Choice(w.keepBoth, { onSave(this_) }, Modifier.fillMaxWidth())
            }
        }
        if (same == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { extra(); BigButton(w.save, ::save, Modifier.weight(1f)) }
    }
}

@Composable
fun NewItemSheet(d: Desk, s: Sheet.NewItem) {
    val w = LocalWords.current
    val row = (s.why as? Finding.ForRow)?.line
    val packet = s.packet ?: if (s.code == null) null else splitPack(s.name).let { (n, p) -> Packet(n, p) }
    val start = Item(0, s.name, s.name, if (packet != null) Base.PC else row?.unit?.base ?: Base.PC)
    ItemForm(d, if (packet != null) w.newPacket else w.addNew, start, packet, useOther = if (s.why == null) null else ({ d.useInstead(it, s.why, s.code) }), hint = {
        if (s.code != null) Text(s.code, size = 16.sp, color = Pencil)
        if (s.packet != null) Text(w.checkPacket, size = 17.sp)
        if (s.why is Finding.ForBarcode) TextLink(w.haveIt, { d.sheet = Sheet.Find(s.why) })
    }) { d.newItem(it, s.why, s.code, if (s.packet != null) Source.CATALOGUE else Source.OWNER) }
}

@Composable
fun EditItemSheet(d: Desk, i: Item) {
    val w = LocalWords.current
    val codes = remember { d.shop.barcodes(i.id) }.onScreen(null).value ?: return
    val changes by remember { d.shop.changes(i.id) }.onScreen(emptyList())
    // a packet added before the app kept sizes and MRP
    val packet = i.packet ?: if (i.base == Base.PC && i.ta == i.en && codes.isNotEmpty()) splitPack(i.ta).let { (n, p) -> Packet(n, p) } else null
    ItemForm(d, d.nameOf(i), i, remember { packet }, useOther = null, extra = { LineButton(w.hide, { d.hideItem(i) }, Modifier.width(150.dp), color = Night) }, below = {
        for (c in codes) Row(Modifier.fillMaxWidth().ruleBelow(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${w.barcode} ${c.trimStart('0')}", Modifier.weight(1f), 17.sp)
            TextLink(w.remove, { d.removeBarcode(c, i) }, color = Night)
        }
        for (c in changes.filter { it.what == What.PRICE || it.what == What.MRP }.take(3)) Text(
            "${SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(c.at)}  ${if (c.what == What.MRP) "MRP" else w.price}  ${c.before?.let { rupees(it.toLong()) } ?: w.none} → ${c.after?.let { rupees(it.toLong()) } ?: w.none}", size = 16.sp, color = Pencil)
    }) { d.saveItem(it) }
}

/** For a torn label, a dark shop or a phone without a good camera. */
@Composable
fun TypeCodeSheet(d: Desk) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val w = LocalWords.current
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun go() {
        // a shop's own short label has no check digit
        if (code.length < 3 || (code.length in setOf(8, 12, 13, 14) && !validGtin(code))) error = w.badCode else { d.sheet = null; d.scanned(code) }
    }
    Text(w.typeCode, size = 22.sp, weight = FontWeight.Bold)
    Field(code, { v -> code = v.filter(Char::isDigit).take(14); error = null }, w.typeCode, size = 26.sp, keyboard = KeyboardType.Number, showLabel = false, hint = false, focus = true, onDone = ::go)
    Note(error)
    BigButton(w.find, ::go, Modifier.fillMaxWidth(), enabled = code.isNotEmpty())
}
