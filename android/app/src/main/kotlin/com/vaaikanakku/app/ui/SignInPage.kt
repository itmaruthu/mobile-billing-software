package com.vaaikanakku.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.Desk
import com.vaaikanakku.app.login.Otp.Result
import com.vaaikanakku.core.validMobile
import com.vaaikanakku.core.validUpiId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The closed account book with its name plate. */
@Composable
fun SignInPage(d: Desk, changing: Boolean = false) {
    val w = LocalWords.current
    val scope = rememberCoroutineScope()
    val screen = androidx.activity.compose.LocalActivity.current!!
    var mobile by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var wait by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun enter() = if (changing) d.numberChanged(mobile) else d.signedIn(mobile)
    fun ask(what: suspend () -> Result, ok: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            when (what()) {
                Result.OK -> ok()
                Result.VERIFIED -> enter()
                Result.EXPIRED -> { error = w.otpExpired; code = "" }
                Result.TOO_MANY -> error = w.otpTooMany
                Result.WRONG_CODE -> { error = w.wrongOtp; code = "" }
                Result.NO_INTERNET -> error = w.otpOffline
                Result.NOT_READY -> error = w.otpNotReady
            }
            busy = false
        }
    }
    fun send() = if (validMobile(mobile) && !changing && d.belongsToOther(mobile)) error = w.otherBook(d.settings.owner.takeLast(4))
    else if (validMobile(mobile)) ask({ d.otp.send(screen, mobile) }) { sent = true; code = ""; wait = 30 } else error = w.badNumber
    fun check(c: String) = ask({ d.otp.check(mobile, c) }, ::enter)
    // the phone read the SMS: no typing
    val arrived by d.otp.arrived.onScreen(null)
    LaunchedEffect(arrived, sent) { arrived?.let { if (sent) { code = it; check(it) } } }
    LaunchedEffect(sent, wait) { if (wait > 0) { delay(1000); wait-- } }

    Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Box(Modifier.align(Alignment.End).height(48.dp).clickable { d.switchLanguage() }.padding(horizontal = 10.dp), Alignment.Center) {
            Text(w.other, size = 18.sp, color = Paper, weight = FontWeight.SemiBold)
        }
        Text("கணக்கு\nநோட்டு", Modifier.padding(top = 40.dp, bottom = 28.dp), 42.sp, Paper, FontWeight.Bold)
        Column(Modifier.fillMaxWidth().border(2.dp, Paper, RoundedCornerShape(10.dp)).padding(6.dp).background(Paper, RoundedCornerShape(6.dp)).padding(16.dp)) {
            if (!sent) {
                Text(if (changing) w.newNumber else w.yourNumber, size = 23.sp, weight = FontWeight.Bold)
                Text(w.whyNumber, Modifier.padding(bottom = 12.dp), 17.sp, Pencil)
                Field(mobile, { v -> mobile = v.filter(Char::isDigit).let { if (it.length > 10) it.takeLast(10) else it }; error = null }, w.yourNumber,
                    before = "+91", size = 26.sp, keyboard = KeyboardType.Phone, showLabel = false, hint = false, onDone = ::send)
                Spacer(Modifier.height(10.dp)); Note(error); Spacer(Modifier.height(10.dp))
                BigButton(w.sendOtp, ::send, Modifier.fillMaxWidth(), enabled = !busy)
                if (changing) TextLink(w.back, { d.back() }, Modifier.padding(top = 6.dp))
            } else {
                Text(w.enterOtp, size = 23.sp, weight = FontWeight.Bold)
                Text(w.sentTo("+91 $mobile"), Modifier.padding(bottom = 12.dp), 17.sp, Pencil)
                Field(code, { v -> code = v.filter(Char::isDigit).take(6); error = null; if (code.length == 6) check(code) }, w.enterOtp,
                    size = 32.sp, keyboard = KeyboardType.Number, align = TextAlign.Center, showLabel = false, hint = false, focus = true)
                Spacer(Modifier.height(10.dp)); Note(error); Spacer(Modifier.height(10.dp))
                BigButton(w.signIn, { check(code) }, Modifier.fillMaxWidth(), enabled = code.length == 6 && !busy)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
                    TextLink(w.changeNumber, { sent = false; error = null })
                    TextLink(if (wait > 0) w.againIn(wait) else w.sendAgain, ::send, enabled = wait == 0)
                }
            }
        }
        if (!d.otp.real) Text(w.otpTest, Modifier.padding(top = 20.dp), 17.sp, Paper)
    }
}

@Composable
fun ShopDetailsPage(d: Desk, first: Boolean) {
    val w = LocalWords.current
    var name by rememberSaveable { mutableStateOf(d.settings.shopName) }
    var place by rememberSaveable { mutableStateOf(d.settings.place) }
    var upi by rememberSaveable { mutableStateOf(d.settings.upiId) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        error = when { name.isBlank() -> w.needName; upi.isNotBlank() && !validUpiId(upi) -> w.badUpi; else -> null }
        if (error != null) return
        d.settings.shopName = name; d.settings.place = place; d.settings.upiId = upi
        d.page = if (first) com.vaaikanakku.app.Page.Slip else com.vaaikanakku.app.Page.Book
    }
    Column(Modifier.fillMaxSize()) {
        PageTop(w.yourShop, if (first) null else ({ d.back() }), w.onBill)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            Field(name, { name = it.take(40); error = null }, w.shopName)
            Field(place, { place = it.take(40) }, w.place)
            Field(upi, { upi = it.trim(); error = null }, w.upiId, keyboard = KeyboardType.Email, onDone = ::save)
            Note(error)
            if (!first) TextLink(w.licences, { d.sheet = com.vaaikanakku.app.Sheet.Licences })
        }
        if (first) TextLink(w.oldPhone, pickBackup(d), Modifier.padding(horizontal = 14.dp))
        BigButton(if (first) w.startBilling else w.save, ::save, Modifier.fillMaxWidth().padding(14.dp))
    }
}
