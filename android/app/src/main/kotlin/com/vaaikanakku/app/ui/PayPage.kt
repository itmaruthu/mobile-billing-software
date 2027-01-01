package com.vaaikanakku.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.Desk
import com.vaaikanakku.app.print.qrPicture
import com.vaaikanakku.core.*

@Composable
fun PayPage(d: Desk) {
    val w = LocalWords.current
    val total = d.total
    // How they pay; after some cash, how they pay the rest.
    var by by rememberSaveable { mutableStateOf<PayKind?>(null) }
    var restBy by rememberSaveable { mutableStateOf<PayKind?>(null) }
    var received by rememberSaveable { mutableStateOf("") }
    val cash = if (by == PayKind.CASH) paise(received) else null
    val left = maxOf(0, total - (cash ?: 0))
    val how = if (by == PayKind.CASH) restBy else by
    fun back() { if (restBy != null) restBy = null else if (by != null) by = null else d.back() }
    androidx.activity.compose.BackHandler(by != null && d.sheet == null) { back() }

    Column(Modifier.fillMaxSize()) {
        PageTop(how?.let(w::pay) ?: by?.let(w::pay) ?: w.makeBill, ::back, d.customer?.customer?.name)
        Column(Modifier.weight(1f).padding(16.dp)) {
            when (how) {
                null -> if (by == null) Choose(d, total) { by = it } else Cash(d, total, received, { received = it }) { restBy = it }
                PayKind.UPI -> Upi(d, left, cash)
                PayKind.CARD -> Card(d, left, cash)
                PayKind.CREDIT -> Credit(d, left, cash)
                PayKind.CASH -> Unit
            }
        }
    }
}

@Composable
private fun ColumnScope.Choose(d: Desk, total: Long, pick: (PayKind) -> Unit) = Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
    val w = LocalWords.current
    Text(w.total, size = 18.sp, color = Pencil)
    Text(rupees(total), size = 52.sp, weight = FontWeight.Bold)
    Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (d.saved > 0) w.youSave(rupees(d.saved)) else "", Modifier.weight(1f), 19.sp, weight = FontWeight.SemiBold)
        TextLink(w.discount, { d.sheet = com.vaaikanakku.app.Sheet.Discount() })
    }
    LineButton(w.cash, { pick(PayKind.CASH) }, Modifier.fillMaxWidth(), w.cashWhat)
    LineButton(w.upi, { pick(PayKind.UPI) }, Modifier.fillMaxWidth(), w.upiWhat)
    LineButton(w.card, { pick(PayKind.CARD) }, Modifier.fillMaxWidth(), w.cardWhat)
    LineButton(w.credit, { pick(PayKind.CREDIT) }, Modifier.fillMaxWidth(), w.creditWhat, Night)
}

@Composable
private fun ColumnScope.Cash(d: Desk, total: Long, received: String, onReceived: (String) -> Unit, rest: (PayKind) -> Unit) {
    val w = LocalWords.current
    val got = paise(received)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Side(w.total, rupees(total), 28.sp)
        Field(received, { onReceived(it.take(9)) }, w.received, before = "₹", size = 32.sp, keyboard = KeyboardType.Decimal)
        // Right under the box, so that the keyboard never covers the change.
        when {
            received.isBlank() -> Text(w.enterReceived, size = 18.sp, color = Pencil)
            got == null -> Note(w.badNumberField)
            got == total -> Text(w.exact, size = 20.sp, weight = FontWeight.SemiBold)
            got > total -> Side(w.changeToGive, rupees(got - total), 38.sp)
            else -> {
                Side(w.stillToPay, rupees(total - got), 38.sp, marked = true)
                Text(w.howRest, size = 18.sp, weight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in listOf(PayKind.UPI, PayKind.CARD, PayKind.CREDIT)) LineButton(w.pay(k), { rest(k) }, Modifier.weight(1f).heightIn(min = 64.dp), color = if (k == PayKind.CREDIT) Night else Ink)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
            for (q in quickCash(total)) Chip(rupees(q), q == got, { onReceived(plainRupees(q)) }, Modifier.weight(1f))
        }
    }
    if (got == null || got >= total) BigButton(w.makeBill, { d.finish(got, null) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = got != null && !d.saving)
}

@Composable
private fun Side(label: String, amount: String, size: androidx.compose.ui.unit.TextUnit, marked: Boolean = false) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), 19.sp)
    if (marked) Marked(amount, size) else Text(amount, size = size, weight = FontWeight.Bold)
}

@Composable
private fun ColumnScope.Upi(d: Desk, amount: Long, cash: Long?) {
    val w = LocalWords.current
    val id = d.settings.upiId
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Text(rupees(amount), size = 48.sp, weight = FontWeight.Bold)
        if (id.isEmpty()) {
            Text(w.upiSetup, size = 18.sp, align = TextAlign.Center)
            LineButton(w.setUp, { d.page = com.vaaikanakku.app.Page.ShopDetails(false) }, Modifier.fillMaxWidth())
        } else {
            val qr = remember(id, amount) { qrPicture(upiLink(id, d.settings.shopName, amount, d.nextBill)).asImageBitmap() }
            Image(qr, "UPI QR", Modifier.size(260.dp), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
            Text(id, size = 17.sp, color = Pencil)
        }
        Text(w.upiCheck, size = 18.sp, align = TextAlign.Center)
    }
    BigButton(w.upiDone, { d.finish(cash, PayKind.UPI) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !d.saving)
}

@Composable
private fun ColumnScope.Card(d: Desk, amount: Long, cash: Long?) {
    val w = LocalWords.current
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text(w.cardEnter, size = 20.sp)
        Text(rupees(amount), Modifier.padding(top = 8.dp), 54.sp, weight = FontWeight.Bold)
    }
    BigButton(w.cardDone, { d.finish(cash, PayKind.CARD) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !d.saving)
}

@Composable
private fun ColumnScope.Credit(d: Desk, amount: Long, cash: Long?) {
    val w = LocalWords.current
    val c = d.customer
    if (c == null) {
        Text(w.whose, Modifier.padding(bottom = 10.dp), 22.sp, weight = FontWeight.Bold)
        CustomerPicker(d, Modifier.weight(1f)) { d.setCustomer(it) }
        return
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.customer.name, Modifier.weight(1f), 24.sp, weight = FontWeight.Bold)
            TextLink(w.change, { d.setCustomer(null) })
        }
        Text(rupees(amount), Modifier.padding(vertical = 6.dp), 52.sp, weight = FontWeight.Bold)
        if (c.owes > 0) { Text(w.oldDue(rupees(c.owes)), size = 19.sp); Text(w.afterThis(rupees(c.owes + amount)), size = 19.sp, weight = FontWeight.SemiBold) }
    }
    BigButton(w.addTo(c.customer.name), { d.finish(cash, PayKind.CREDIT) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !d.saving, fill = Night)
}
