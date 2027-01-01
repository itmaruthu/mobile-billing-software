package com.vaaikanakku.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.Desk
import com.vaaikanakku.app.data.CustomerOwes
import com.vaaikanakku.core.rupees
import com.vaaikanakku.core.validMobile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WhoSheet(d: Desk) = Column {
    val w = LocalWords.current
    Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(w.whoBuys, Modifier.weight(1f), 22.sp, weight = FontWeight.Bold)
        if (d.customer != null) TextLink(w.walkIn, { d.setCustomer(null); d.sheet = null })
    }
    CustomerPicker(d, Modifier.weight(1f, fill = false)) { d.setCustomer(it); d.sheet = null }
}

/** The mobile number says who it is: a known one brings the customer back, a new one is saved with the name. */
@Composable
fun CustomerPicker(d: Desk, modifier: Modifier = Modifier, onPick: (Long) -> Unit) {
    val w = LocalWords.current
    var mobile by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val known = if (mobile.length == 10) d.customers.firstOrNull { it.customer.mobile == mobile } else null
    var broughtBack by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(known?.customer?.id) {
        // the name that came with one number does not stay for the next number typed
        if (known != null) { name = known.customer.name; broughtBack = name } else { if (name == broughtBack) name = ""; broughtBack = null }
    }
    fun save() {
        error = when { mobile.isNotEmpty() && !validMobile(mobile) -> w.badNumber; name.isBlank() -> w.needCustomerName; else -> null }
        if (error == null) d.saveCustomer(known?.customer?.id, name, mobile.ifEmpty { null }, onPick)
    }
    Column(modifier) {
        Column(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(12.dp)) {
            // numbers pasted from contacts start with +91 or 0
            Field(mobile, { v -> mobile = v.filter(Char::isDigit).let { if (it.length > 10) it.takeLast(10) else it }; error = null }, w.customerMobile, before = "+91", size = 24.sp, keyboard = KeyboardType.Phone)
            Field(name, { name = it.take(40); error = null }, w.customerName, onDone = ::save)
            if (known != null) Known(known)
            Note(error)
            BigButton(if (known != null) w.useCustomer else w.saveCustomer, ::save, Modifier.fillMaxWidth(), enabled = name.isNotBlank() || mobile.isNotEmpty())
        }
        val hits = if (known != null) emptyList() else d.customers.filter { c ->
            (mobile.isEmpty() || c.customer.mobile?.contains(mobile) == true || (c.customer.mobile == null && name.isNotBlank())) && (name.isBlank() || c.customer.name.contains(name.trim(), true))
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(hits, { it.customer.id }) { c ->
                // one the shop knew only by name: the number just typed is theirs
                val add = mobile.takeIf { c.customer.mobile == null && validMobile(it) }
                TwoSides(c.customer.name, c.customer.mobile ?: add?.let { w.addNumber(it) }, if (c.owes > 0) rupees(c.owes) else null) {
                    if (add != null) d.saveCustomer(c.customer.id, c.customer.name, add, onPick) else onPick(c.customer.id)
                }
            }
        }
    }
}

@Composable
private fun Known(c: CustomerOwes) = Column(Modifier.fillMaxWidth().clip(Corner).background(Wash).padding(14.dp, 10.dp)) {
    val w = LocalWords.current
    Text(w.knownCustomer, size = 16.sp, color = Pencil)
    Text(c.customer.name, size = 21.sp, weight = FontWeight.Bold)
    if (c.bills > 0) Text(w.visits(c.bills, SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(c.lastAt ?: 0))), size = 17.sp)
    Text(if (c.owes > 0) w.oldDue(rupees(c.owes)) else w.noDue, size = 17.sp, weight = FontWeight.SemiBold)
}
