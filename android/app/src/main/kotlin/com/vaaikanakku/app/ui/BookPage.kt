package com.vaaikanakku.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.*
import com.vaaikanakku.core.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val WEEK = 7 * 24 * 3600_000L
private fun startOfToday() = Calendar.getInstance().apply { for (f in listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND)) set(f, 0) }.timeInMillis
private fun time(at: Long, how: String) = SimpleDateFormat(how, Locale.ENGLISH).format(Date(at))

@Composable
private fun Heading(t: String, right: String? = null) = Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 4.dp), Arrangement.SpaceBetween) {
    Text(t, size = 20.sp, weight = FontWeight.Bold)
    if (right != null) Text(right, size = 20.sp, weight = FontWeight.Bold)
}

@Composable
fun BookPage(d: Desk) {
    val w = LocalWords.current
    val today = remember { startOfToday() }
    val bills by remember { d.shop.billsSince(today) }.onScreen(null)
    val takings by remember { d.shop.takingsSince(today) }.onScreen(emptyList())
    val unsaved by remember(d.backedUpAt) { d.shop.billsAfter(d.backedUpAt) }.onScreen(0)
    val owing = d.customers.filter { it.owes > 0 }
    Column(Modifier.fillMaxSize()) {
        PageTop(w.book, { d.back() }, d.settings.shopName)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(w.salesToday, Modifier.padding(top = 16.dp), 18.sp, Pencil)
                Text(rupees(takings.sumOf { it.paise }), size = 48.sp, weight = FontWeight.Bold)
                for (t in takings.sortedBy { it.kind }) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), Arrangement.SpaceBetween) { Text(w.pay(t.kind), size = 18.sp); Text(rupees(t.paise), size = 18.sp, weight = FontWeight.SemiBold) }
                Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
                    LineButton(w.prices, { d.page = Page.Prices }, Modifier.weight(1f))
                    LineButton(w.shopDetails, { d.page = Page.ShopDetails(false) }, Modifier.weight(1f))
                }
                val late = unsaved >= 30 || (unsaved > 0 && d.backedUpAt > 0 && System.currentTimeMillis() - d.backedUpAt > WEEK)
                if (late) Choice(w.backUpNow(unsaved), { d.page = Page.Safe }, Modifier.fillMaxWidth().padding(top = 10.dp))
                else LineButton(w.safe, { d.page = Page.Safe }, Modifier.fillMaxWidth().padding(top = 8.dp), small = if (d.backedUpAt == 0L) w.neverBacked else w.lastBacked(whenText(d.backedUpAt)), center = true)
                Heading(w.toCollect, if (owing.isEmpty()) null else rupees(owing.sumOf { it.owes }))
                if (owing.isEmpty()) Text(w.noDues, size = 18.sp, color = Pencil)
            }
            items(owing, { "c${it.customer.id}" }) { c -> TwoSides(c.customer.name, c.customer.mobile, rupees(c.owes)) { d.page = Page.Account(c.customer.id) } }
            item { Heading(w.billsToday); if (bills?.isEmpty() == true) Text(w.noBills, size = 18.sp, color = Pencil) }
            items(bills.orEmpty(), { "b${it.no}" }) { b ->
                TwoSides(listOfNotNull(w.bill(b.no), b.customerName).joinToString("  "), time(b.at, "h:mm a") + if (b.cancelledAt != null) "  ${w.cancelled}" else "", rupees(b.total)) { d.openBill(b.no) }
            }
            item { Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.SpaceBetween) { TextLink(w.otherLanguage, d::switchLanguage); TextLink(w.signOut, { d.sheet = Sheet.SignOut }, color = Night) } }
        }
    }
}

@Composable
fun AccountPage(d: Desk, id: Long) {
    val w = LocalWords.current
    val scope = rememberCoroutineScope()
    val c = d.customers.firstOrNull { it.customer.id == id } ?: return
    val history by remember(id) { d.shop.account(id) }.onScreen(emptyList())
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val amount = paise(text)?.takeIf { it > 0 }
    fun take(k: PayKind) {
        val a = amount ?: return
        if (busy || a > c.owes) return
        busy = true
        scope.launch { d.shop.repay(id, k, a, System.currentTimeMillis()); text = ""; busy = false }
    }
    Column(Modifier.fillMaxSize()) {
        PageTop(c.customer.name, { d.back() }, c.customer.mobile)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(w.toCollect, Modifier.padding(top = 16.dp), 18.sp, Pencil)
                Text(rupees(c.owes), size = 48.sp, weight = FontWeight.Bold)
                if (c.owes > 0) Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                    Field(text, { text = it.take(9) }, w.received, before = "₹", size = 28.sp, keyboard = KeyboardType.Decimal)
                    if (amount != null && amount > c.owes) Note(w.tooMuch)
                    val ok = amount != null && amount <= c.owes && !busy
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (k in listOf(PayKind.CASH, PayKind.UPI, PayKind.CARD)) BigButton(w.pay(k), { take(k) }, Modifier.weight(1f), enabled = ok, size = 18.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            items(history, { it.id }) { p ->
                val took = p.billNo != null
                TwoSides(if (took) "${w.tookCredit}  ${w.bill(p.billNo!!)}" else "${w.paidBack}  ${w.pay(p.kind)}", time(p.at, "dd/MM/yyyy h:mm a"), (if (took) "+" else "−") + rupees(p.paise), onClick = if (took) ({ d.openBill(p.billNo!!); Unit }) else null)
            }
        }
    }
}

@Composable
fun PricesPage(d: Desk) {
    val w = LocalWords.current
    var q by remember { mutableStateOf("") }
    val hits = remember(q, d.items) { search(d.items.orEmpty().values, q, 1000) }
    Column(Modifier.fillMaxSize()) {
        PageTop(w.prices, { d.back() })
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                Field(q, { q = it }, w.find, Modifier.weight(1f), showLabel = false)
                LineButton(w.addNew, { d.sheet = Sheet.NewItem(q.trim(), null) })
            }
            LineButton(w.discount, { d.page = Page.Offers }, Modifier.fillMaxWidth().padding(bottom = 8.dp), small = d.shopOff?.let { "${w.wholeShop}: ${percentText(it)}" }, center = true)
            LazyColumn(Modifier.weight(1f)) { items(hits, { it.id }) { i -> ItemRow(d, i) { d.sheet = Sheet.EditItem(i) } } }
        }
    }
}
