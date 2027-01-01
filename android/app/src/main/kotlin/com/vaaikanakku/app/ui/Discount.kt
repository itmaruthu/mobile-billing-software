package com.vaaikanakku.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.*
import com.vaaikanakku.core.*

/** "12.5" to 1250. Null unless it is above 0 and below 100. */
fun percent(text: String): Int? = paise(text)?.toInt()?.takeIf { it in 1..9999 }
fun percentText(p: Int) = "${plainRupees(p.toLong())}%"

@Composable
fun TickBox(on: Boolean) = Box(Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)).background(if (on) Ink else Paper).border(2.dp, Ink, RoundedCornerShape(4.dp)), Alignment.Center) {
    if (on) Icon(Icons.tick, null, Paper, Modifier.size(20.dp))
}

@Composable
private fun TickRow(on: Boolean, name: String, small: String?, right: String?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().ruleBelow().clickable(role = Role.Checkbox, onClick = onClick).semantics { selected = on }.heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    TickBox(on)
    Column(Modifier.weight(1f)) { Text(name, size = 18.sp); if (small != null) Text(small, size = 15.sp, color = Pencil) }
    if (right != null) Text(right, size = 18.sp, weight = FontWeight.SemiBold)
}

/** Off this bill: all of it, some rows or one. */
@Composable
fun DiscountSheet(d: Desk, s: Sheet.Discount) = Column {
    val w = LocalWords.current
    val rows = d.slip.lines
    var chosen by remember { mutableStateOf(s.only?.let(::setOf) ?: rows.map { it.id }.toSet()) }
    var inRupees by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val all = rows.all { it.id in chosen }
    val next = remember(text, inRupees, chosen, rows) {
        if (chosen.isEmpty()) null else if (inRupees) paise(text)?.let { d.slip.discountRupees(it, chosen, d::item) } else percent(text)?.let { d.slip.discount(it, chosen) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(w.discount, Modifier.weight(1f), 22.sp, weight = FontWeight.Bold)
        if (rows.any { it.less > 0 || it.percentOff(it.itemId?.let(d::item)) > 0 }) TextLink(w.noDiscount, { d.discount(d.slip.discount(0, rows.map { it.id }.toSet())) }, color = Night)
    }
    LazyColumn(Modifier.weight(1f, fill = false)) {
        item {
            Column(Modifier.padding(top = 8.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(text, { text = it.take(8); error = null }, w.discount, Modifier.weight(1f), before = if (inRupees) "₹" else "%", size = 26.sp, keyboard = KeyboardType.Decimal, showLabel = false, hint = false)
                    Chip("%", !inRupees, { inRupees = false; text = "" }, Modifier.width(64.dp).height(60.dp))
                    Chip("₹", inRupees, { inRupees = true; text = "" }, Modifier.width(64.dp).height(60.dp))
                }
                ChipRow(if (inRupees) listOf("5", "10", "20", "50") else listOf("2", "5", "10", "20"), text.ifEmpty { null }, { if (inRupees) "₹$it" else "$it%" }) { text = it; error = null }
            }
        }
        item { TickRow(all, w.everything, null, null) { error = null; chosen = if (all) emptySet() else rows.map { it.id }.toSet() } }
        items(rows, { it.id }) { l ->
            val item = l.itemId?.let(d::item)
            val now = l.amount(item)
            val then = next?.lines?.first { it.id == l.id }?.amount(item) ?: now
            TickRow(l.id in chosen, d.nameOf(l), if (then != now) "${rupees(now)} → ${rupees(then)}" else null, rupees(then)) { error = null; chosen = if (l.id in chosen) chosen - l.id else chosen + l.id }
        }
        item { TextLink(w.keepDiscount, { d.sheet = null; d.scanning = false; d.page = Page.Offers }, Modifier.padding(top = 4.dp)) }
    }
    Note(error)
    BigButton(if (next == null) w.apply else "${w.apply}  ${rupees(next.total(d::item))}", {
        if (chosen.isEmpty()) error = w.chooseItems else if (next == null) error = if (inRupees && paise(text) != null) w.tooMuchOff else w.badNumberField else d.discount(next)
    }, Modifier.fillMaxWidth().padding(top = 10.dp))
}

/** A discount that stays on every bill until the owner takes it off: on the whole shop, a list of items or one. */
@Composable
fun OffersPage(d: Desk) {
    val w = LocalWords.current
    var text by remember { mutableStateOf("") }
    var whole by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    var q by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val all = d.items.orEmpty().values
    val hits = remember(q, d.items, chosen) { // with nothing typed: what has a discount and what is ticked come first
        if (q.isNotBlank()) search(all, q, 60) else (all.filter { it.off != null || it.id in chosen } + search(all, "", 40)).distinctBy { it.id }
    }
    fun save(p: Int?) {
        error = when { !whole && chosen.isEmpty() -> w.chooseItems; p == null -> w.badNumberField; else -> null }
        if (error == null) { d.keepDiscount(p, if (whole) null else chosen); text = ""; chosen = emptySet() }
    }
    Column(Modifier.fillMaxSize()) {
        PageTop(w.discount, { d.back() }, w.onEveryBill)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Column(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
                ChipRow(listOf(false, true), whole, { if (it) w.wholeShop else w.someItems }) { whole = it; error = null }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(text, { text = it.take(5); error = null }, w.discount, Modifier.width(120.dp), before = "%", size = 24.sp, keyboard = KeyboardType.Decimal, showLabel = false, hint = false)
                    ChipRow(listOf("2", "5", "10"), text, { "$it%" }, Modifier.weight(1f)) { text = it; error = null }
                }
                d.shopOff?.let { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("${w.wholeShop}: ${percentText(p)}", Modifier.weight(1f), 19.sp, weight = FontWeight.SemiBold); TextLink(w.remove, { d.keepDiscount(null, null) }, color = Night) }
                }
                if (!whole) Field(q, { q = it }, w.find, showLabel = false)
            }
            if (!whole) LazyColumn(Modifier.weight(1f)) {
                items(hits, { it.id }) { i -> TickRow(i.id in chosen, d.nameOf(i), i.price?.let { "${rupees(it)} / ${w.base(i.base)}" }, i.off?.let(::percentText)) { error = null; chosen = if (i.id in chosen) chosen - i.id else chosen + i.id } }
            } else Text(w.wholeShopWhat, size = 18.sp)
        }
        Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
            Note(error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!whole && all.any { it.id in chosen && it.off != null }) LineButton(w.remove, { d.keepDiscount(null, chosen); chosen = emptySet() }, Modifier.weight(1f).heightIn(min = 60.dp), color = Night)
                BigButton(if (!whole && chosen.isNotEmpty()) "${w.save}  (${w.items(chosen.size)})" else w.save, { save(percent(text)) }, Modifier.weight(1.6f))
            }
        }
    }
}
