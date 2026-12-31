package com.vaaikanakku.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.Desk
import com.vaaikanakku.app.Message
import com.vaaikanakku.app.Page
import com.vaaikanakku.app.Sheet
import com.vaaikanakku.app.print.*
import com.vaaikanakku.core.rupees
import kotlinx.coroutines.launch

@Composable
fun ReceiptPage(d: Desk, p: Page.Receipt) {
    val w = LocalWords.current
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val b = p.bill
    val picture = remember(b, w) { receiptPicture(c, d.settings.shopName, d.settings.place, b, w) }
    val printer = remember { Printer(c) }
    var printing by remember { mutableStateOf(false) }
    var asking by remember(b) { mutableStateOf(false) }

    fun printTo(address: String) {
        if (printing) return
        printing = true
        d.message = Message(w.printing)
        scope.launch {
            val ok = printer.print(address, picture)
            if (ok) d.settings.printer = address
            d.message = if (ok) null else Message(w.printFailed, action = w.otherPrinter to { d.message = null; d.sheet = Sheet.Printers })
            printing = false
        }
    }
    val nearby = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null
    val print = withPermission(d, nearby, w.choosePrinter) { if (d.settings.printer.isEmpty()) d.sheet = Sheet.Printers else printTo(d.settings.printer) }

    Column(Modifier.fillMaxSize()) {
        PageTop(w.bill(b.bill.no), { d.back() }, if (b.bill.cancelledAt != null) w.cancelled else null)
        Column(Modifier.weight(1f).background(Wash).verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val change = (b.bill.tendered ?: 0) - b.bill.total
            if (change > 0 && !p.fromBook) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(w.changeToGive, size = 19.sp); Text(rupees(change), size = 34.sp, weight = FontWeight.Bold)
            }
            Image(picture.asImageBitmap(), "${w.bill(b.bill.no)}, ${w.total} ${rupees(b.bill.total)}", Modifier.widthIn(max = 320.dp).fillMaxWidth().background(Paper).border(1.dp, Rule).padding(10.dp), contentScale = ContentScale.FillWidth)
            if (b.bill.cancelledAt == null) {
                if (!asking) TextLink(w.cancelBill, { asking = true }, Modifier.padding(top = 10.dp), color = Night)
                else Column(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                    Text(w.cancelAsk, size = 18.sp, weight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LineButton(w.keep, { asking = false }, Modifier.weight(1f))
                        LineButton(w.cancelBill, { d.cancelBill(p) }, Modifier.weight(1f), color = Night)
                    }
                }
            }
        }
        Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton(w.print, print, Modifier.weight(1f))
                LineButton(w.send, { scope.launch { sendPicture(c, picture, b.bill.no) } }, Modifier.weight(1.5f))
            }
            if (!p.fromBook) BigButton(w.nextBill, { d.back() }, Modifier.fillMaxWidth())
        }
    }
    if (d.sheet == Sheet.Printers) SheetFrame(d) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val found = remember { printer.paired() }
            Text(w.choosePrinter, Modifier.padding(bottom = 6.dp), 22.sp, weight = FontWeight.Bold)
            for (f in found) TwoSides(f.name, null, null) { d.sheet = null; printTo(f.address) }
            if (found.isEmpty()) Text(w.noPrinter, Modifier.padding(vertical = 10.dp), 18.sp)
            LineButton(w.openBluetooth, { d.sheet = null; c.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}
