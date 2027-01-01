package com.vaaikanakku.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.vaaikanakku.app.Desk
import com.vaaikanakku.app.Page
import com.vaaikanakku.app.Sheet
import kotlinx.coroutines.delay

@Composable
fun Counter(d: Desk) = CompositionLocalProvider(LocalWords provides d.words) {
    val page = d.page
    val blue = page is Page.SignIn || page is Page.ChangeNumber
    BackHandler(d.sheet != null || d.scanning || !(page is Page.Slip || page is Page.SignIn || (page is Page.ShopDetails && page.first))) { d.back() }
    LaunchedEffect(d.message) { if (d.message != null) { delay(6000); d.message = null } }
    val window = androidx.activity.compose.LocalActivity.current?.window
    LaunchedEffect(blue) {
        window?.let { WindowCompat.getInsetsController(it, it.decorView) }?.run { isAppearanceLightStatusBars = !blue; isAppearanceLightNavigationBars = !blue }
    }
    Box(Modifier.fillMaxSize().background(if (blue) Ink else Paper).safeDrawingPadding()) {
        when (page) {
            Page.SignIn -> SignInPage(d)
            is Page.ShopDetails -> ShopDetailsPage(d, page.first)
            Page.Slip -> SlipPage(d)
            Page.Pay -> PayPage(d)
            is Page.Receipt -> ReceiptPage(d, page)
            Page.Book -> BookPage(d)
            is Page.Account -> AccountPage(d, page.customer)
            Page.Prices -> PricesPage(d)
            Page.Offers -> OffersPage(d)
            Page.Safe -> SafePage(d)
            Page.ChangeNumber -> SignInPage(d, changing = true)
        }
        if (page != Page.Slip) d.message?.let { MessageBar(d, Modifier.align(Alignment.BottomCenter).padding(12.dp)) }
        d.sheet?.takeIf { it != Sheet.Printers }?.let { s -> SheetFrame(d) { SheetContent(d, s) } }
    }
}

@Composable
private fun SheetContent(d: Desk, s: Sheet) = key(s) {
    when (s) {
        is Sheet.Row -> RowSheet(d, s.line)
        is Sheet.Find -> FindSheet(d, s.why)
        is Sheet.NewItem -> NewItemSheet(d, s)
        is Sheet.EditItem -> EditItemSheet(d, s.item)
        Sheet.Who -> WhoSheet(d)
        is Sheet.Discount -> DiscountSheet(d, s)
        Sheet.TypeCode -> TypeCodeSheet(d)
        Sheet.SignOut -> SignOutSheet(d)
        is Sheet.Restore -> RestoreSheet(d, s)
        Sheet.Licences -> LicencesSheet()
        Sheet.Printers -> Unit // shown by the receipt, which knows what to print
    }
}

@Composable
fun SheetFrame(d: Desk, content: @Composable () -> Unit) = Box(
    Modifier.fillMaxSize().background(Night.copy(alpha = .6f)).pointerInput(Unit) { detectTapGestures { d.sheet = null } }, Alignment.BottomCenter,
) {
    Box(
        Modifier.fillMaxWidth().fillMaxHeight(.92f).wrapContentHeight(Alignment.Bottom).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(Paper).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 14.dp, vertical = 14.dp),
    ) { content() }
}

@Composable
fun MessageBar(d: Desk, modifier: Modifier = Modifier) {
    val m = d.message ?: return
    val w = LocalWords.current
    Row(modifier.fillMaxWidth().clip(Corner).background(Night).padding(start = 16.dp, end = 6.dp).heightIn(min = 52.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        Text(m.text, Modifier.weight(1f).padding(vertical = 8.dp), 17.sp, Paper)
        m.undo?.let { old -> TextLink(w.undo, { d.undo(old) }, Modifier.padding(start = 8.dp), color = Mark) }
        m.action?.let { (t, go) -> TextLink(t, go, Modifier.padding(start = 8.dp), color = Mark) }
    }
}

@Composable
fun PageTop(title: String, onBack: (() -> Unit)?, small: String? = null) = Row(
    Modifier.fillMaxWidth().ruleBelow(Ink, 2).padding(start = if (onBack == null) 16.dp else 4.dp, end = 14.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) IconButton(Icons.back, LocalWords.current.back, onBack)
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Text(title, size = 21.sp, weight = FontWeight.Bold)
        if (small != null) Text(small, size = 15.sp, color = Pencil)
    }
}

fun Modifier.ruleBelow(color: androidx.compose.ui.graphics.Color = Rule, width: Int = 1) = drawBehind {
    val w = width.dp.toPx()
    drawLine(color, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
}

/** Runs the action once the permission is there. If refused, says why it is needed and how to allow it. */
@Composable
fun withPermission(d: Desk, permission: String?, why: String, action: () -> Unit): () -> Unit {
    val c = LocalContext.current
    val allow = LocalWords.current.allow
    val go by rememberUpdatedState(action)
    val ask = rememberLauncherForActivityResult(RequestPermission()) { ok ->
        if (ok) go() else d.message = com.vaaikanakku.app.Message(why, action = allow to {
            c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null)))
        })
    }
    return { if (permission == null || ContextCompat.checkSelfPermission(c, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) go() else ask.launch(permission) }
}
