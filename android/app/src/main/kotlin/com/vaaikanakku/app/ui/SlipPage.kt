package com.vaaikanakku.app.ui

import android.Manifest
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vaaikanakku.app.*
import com.vaaikanakku.app.scan.Scanner
import com.vaaikanakku.core.*

private val MARGIN = 100.dp
private val ROW = 58.dp

@Composable
fun SlipPage(d: Desk) {
    val w = LocalWords.current
    LaunchedEffect(Unit) { d.openEars() }
    Beeps(d)
    val scan = withPermission(d, Manifest.permission.CAMERA, w.cameraDenied) { d.message = null; d.openCatalogue(); d.scanning = true }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().ruleBelow(Ink, 2).padding(start = 14.dp, end = 6.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(role = Role.Button) { d.sheet = Sheet.Who }.heightIn(min = 60.dp), Arrangement.Center) {
                Text(d.customer?.customer?.name ?: w.walkIn, size = 19.sp, weight = FontWeight.Bold, maxLines = 1)
                val owes = d.customer?.owes ?: 0
                if (owes > 0) Text(w.oldDue(rupees(owes)), size = 16.sp, weight = FontWeight.SemiBold) else Text(w.bill(d.nextBill), size = 16.sp, color = Pencil)
            }
            IconButton(Icons.pen, w.typeItem, { d.sheet = Sheet.Find(Finding.ToAdd) })
            IconButton(Icons.book, w.book, { d.scanning = false; d.page = Page.Book })
        }
        if (d.scanning) Box(Modifier.fillMaxWidth().height(210.dp).background(Night)) {
            var torch by remember { mutableStateOf(false) }
            var hasTorch by remember { mutableStateOf(false) }
            Scanner(Modifier.fillMaxSize().clipToBounds(), torch, { hasTorch = it }, d::scanned)
            Row(Modifier.align(Alignment.TopStart).padding(8.dp), Arrangement.spacedBy(8.dp)) {
                if (hasTorch) OnCamera(Icons.light, w.torch, torch) { torch = !torch }
                OnCamera(Icons.keys, w.typeCode) { d.sheet = Sheet.TypeCode }
            }
            Text(w.point, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Night.copy(alpha = .75f)).padding(12.dp, 8.dp), 16.sp, Paper)
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { OnCamera(Icons.close, w.close) { d.scanning = false } }
        }
        Box(Modifier.weight(1f)) {
            Rows(d)
            MessageBar(d, Modifier.align(Alignment.BottomCenter).padding(12.dp))
        }
        Column(Modifier.fillMaxWidth().drawBehind { drawLine(Ink, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx()) }.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
            Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(w.items(d.slip.lines.size), size = 16.sp, color = Pencil)
                    Text(rupees(d.total), size = 33.sp, weight = FontWeight.Bold)
                }
                val doubt = d.doubt
                BigButton(
                    if (doubt != null) w.fixYellow else w.makeBill,
                    { if (doubt != null) ask(d, doubt) else { d.scanning = false; d.message = null; d.page = Page.Pay } },
                    Modifier.widthIn(max = 200.dp), enabled = doubt != null || (d.total > 0 && d.mic != Mic.LISTENING && d.mic != Mic.WRITING), fill = Night,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeakButton(d, Modifier.weight(1f))
                Box(
                    Modifier.size(68.dp).clip(Corner).background(if (d.scanning) Wash else Paper).border(2.dp, Ink, Corner)
                        .clickable(role = Role.Button) { if (d.scanning) d.scanning = false else scan() }, Alignment.Center,
                ) { Icon(Icons.scan, w.scan) }
            }
        }
    }
}

@Composable
private fun OnCamera(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.clip(Corner).background(if (on) Mark else Night.copy(alpha = .75f)).size(48.dp).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, if (on) Night else Paper) }

/** The owner looks at the packet, not the phone: one short beep when it is on the slip, two when the app has a question. */
@Composable
private fun Beeps(d: Desk) {
    val buzz = LocalHapticFeedback.current
    LaunchedEffect(d) {
        val tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 80) } catch (e: RuntimeException) { null } // no free sound channel
        try { d.beeps.collect { added -> tone?.startTone(if (added) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_BEEP2); buzz.performHapticFeedback(HapticFeedbackType.LongPress) } } finally { tone?.release() }
    }
}

/** Opens the way to answer a yellow row. */
private fun ask(d: Desk, l: Line) { d.keepRows(); d.sheet = if (l.options.isEmpty()) Sheet.Row(l) else Sheet.Find(Finding.ForRow(l)) }

/** Quantity left of the margin line, item, then amount, as on a hand-written list. */
@Composable
private fun Rows(d: Desk) = BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawLine(Margin, Offset(MARGIN.toPx(), 0f), Offset(MARGIN.toPx(), size.height), 2.dp.toPx()) }) {
    val w = LocalWords.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var written by remember { mutableIntStateOf(0) }
    val room = constraints.maxHeight
    LaunchedEffect(d.touched, written) {
        if (d.touched.isNotEmpty() && d.touched.last() == d.slip.lines.lastOrNull()?.id) scroll.animateScrollTo(maxOf(0, written - room + with(density) { 76.dp.roundToPx() }))
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Column(Modifier.fillMaxWidth().onSizeChanged { written = it.height }) {
            if (d.items != null) for (l in d.slip.lines) key(l.id) { SlipRow(d, l) }
            if (d.mic == Mic.LISTENING || d.mic == Mic.WRITING) Row(Modifier.fillMaxWidth().height(ROW).ruleBelow(), verticalAlignment = Alignment.CenterVertically) {
                PenStroke(Modifier.width(MARGIN).padding(horizontal = 14.dp).height(26.dp))
                Text(when { d.micOpen -> w.listening; d.mic == Mic.LISTENING -> w.gettingReady; else -> w.writing }, Modifier.padding(start = 10.dp), 19.sp, Ink)
            }
            else if (d.items != null && d.slip.lines.isEmpty()) Text(w.hint, Modifier.padding(start = MARGIN + 10.dp, top = 24.dp, end = 16.dp, bottom = 16.dp), 18.sp, Pencil)
        }
        val blank = with(density) { maxOf(76.dp, (room - written).toDp()) }
        Spacer(Modifier.fillMaxWidth().height(blank).drawBehind {
            var y = ROW.toPx()
            while (y < size.height) { drawLine(Rule, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += ROW.toPx() }
        })
    }
}

@Composable
private fun SlipRow(d: Desk, l: Line) {
    val w = LocalWords.current
    val item = l.itemId?.let(d::item)
    val doubt = l.doubt(item)
    Column(Modifier.fillMaxWidth().then(if (l.id in d.touched) Modifier.background(Wash.copy(alpha = .8f)) else Modifier).drawBehind {
        drawLine(Margin, Offset(MARGIN.toPx(), 0f), Offset(MARGIN.toPx(), size.height), 2.dp.toPx())
    }.ruleBelow()) {
        Row(Modifier.fillMaxWidth().heightIn(min = ROW).clickable(role = Role.Button) { ask(d, l) }, verticalAlignment = Alignment.CenterVertically) {
            Text(if (l.worth != null) rupees(l.worth!!) else if (doubt == Doubt.SMALL_OR_BIG_UNIT) quantity(l.qty) else "${quantity(l.qty)} ${w.unit(l.unit)}".trim(), Modifier.width(MARGIN).padding(start = 12.dp, end = 6.dp), 18.sp, Ink, FontWeight.SemiBold, family = AnekNarrow)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp)) {
                if (doubt == null) Text(d.nameOf(l), size = 19.sp, color = Ink) else Marked(d.nameOf(l), 19.sp)
                val small = when {
                    doubt != null -> null
                    l.worth != null -> l.worthQty(item)?.let { q -> if (q < 1000 && l.unit.base != Base.PC) "$q ${w.unit(if (l.unit.base == Base.KG) Unit_.G else Unit_.ML)}" else "${quantity(q)} ${w.unit(Unit_.of(l.unit.base))}" }
                    l.rate != null -> "${rupees(l.rate!!)} / ${w.base(l.unit.base)}" + if (item?.price != null) ", ${w.saidPrice}" else ""
                    else -> null
                }
                if (small != null) Text(small, size = 15.sp, color = Pencil)
            }
            if (doubt == null) Text(rupees(l.amount(item)), Modifier.padding(end = 14.dp), 19.sp, weight = FontWeight.SemiBold)
        }
        if (doubt != null) FlowRow(Modifier.fillMaxWidth().padding(start = MARGIN + 10.dp, end = 10.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            when (doubt) {
                Doubt.WHICH_ITEM -> {
                    for (i in l.options.mapNotNull(d::item)) Choice(d.nameOf(i), { d.setItem(l, i) })
                    Choice(w.somethingElse, { d.sheet = Sheet.Find(Finding.ForRow(l)) })
                }
                Doubt.PRICE_FOR_ONE_OR_ALL -> l.unclearPrice?.let { p ->
                    Choice(w.forAll(rupees(p)), { d.change(l.settlePrice(true)) })
                    Choice(w.forOne(rupees(p)), { d.change(l.settlePrice(false)) })
                }
                Doubt.NO_PRICE -> {
                    Choice(w.priceAsk, { d.sheet = Sheet.Row(l) })
                    if (l.itemId == null) Choice(w.whichItem, { d.sheet = Sheet.Find(Finding.ForRow(l)) })
                }
                Doubt.WRONG_UNIT -> Choice(w.unitAsk, { d.sheet = Sheet.Row(l) })
                Doubt.SMALL_OR_BIG_UNIT -> for (u in if (l.unit.base == Base.KG) listOf(Unit_.G, Unit_.KG) else listOf(Unit_.ML, Unit_.L))
                    Choice("${quantity(l.qty)} ${w.unit(u)}", { d.change(l.copy(unit = u, noUnit = false, checked = true)) })
                Doubt.ABOVE_MRP -> {
                    val mrp = item!!.mrp!!
                    val p = l.price(item)!!
                    Choice(w.atMrp(rupees(mrp)), { d.change(l.copy(rate = if (item.price == mrp) null else mrp)) })
                    Choice(w.newMrp(rupees(p)), { d.newMrp(l, p) })
                }
                Doubt.UNUSUAL -> {
                    Choice(w.yes("${quantity(l.qty)} ${w.unit(l.unit)}".trim()), { d.change(l.copy(checked = true)) })
                    Choice(w.change, { d.sheet = Sheet.Row(l) })
                }
            }
        }
    }
}

/** Ink running along a line while the app listens. */
@Composable
private fun PenStroke(modifier: Modifier) {
    val run by rememberInfiniteTransition(label = "pen").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "ink")
    Canvas(modifier) {
        val p = Path().apply {
            moveTo(0f, size.height * .6f)
            val step = size.width / 4
            for (i in 0 until 4) relativeCubicTo(step * .3f, -size.height * .8f * (1 - i * .15f), step * .5f, size.height * .8f * (1 - i * .15f), step, 0f)
        }
        val length = PathMeasure().apply { setPath(p, false) }.length
        drawPath(p, Ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(length, length), length * (1 - 2 * run))))
    }
}

/** Tap to start, say the whole list, tap again when done. A finger slipping off does not matter. */
@Composable
private fun SpeakButton(d: Desk, modifier: Modifier) {
    val w = LocalWords.current
    val buzz = LocalHapticFeedback.current
    val start = withPermission(d, Manifest.permission.RECORD_AUDIO, w.micDenied) { d.startListening() }
    LaunchedEffect(d.micOpen) { if (d.micOpen) buzz.performHapticFeedback(HapticFeedbackType.LongPress) } // speak now
    val on = d.mic == Mic.LISTENING
    val usable = d.mic != Mic.OPENING && d.mic != Mic.BROKEN
    val view = LocalView.current
    DisposableEffect(on) { view.keepScreenOn = on; onDispose { view.keepScreenOn = false } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { d.stopListening() } // Android gives a hidden app no sound
    DisposableEffect(Unit) { onDispose { d.stopListening() } }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).clip(Corner).background(if (on) InkPressed else if (usable) Ink else Pencil)
                .clickable(enabled = usable, role = Role.Button) { if (on) { d.stopListening(); buzz.performHapticFeedback(HapticFeedbackType.LongPress) } else start() },
            Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
        ) {
            if (on) Box(Modifier.size(20.dp).clip(RoundedCornerShape(3.dp)).background(Paper)) else Icon(Icons.mic, null, Paper, Modifier.size(30.dp))
            Text(when { on -> w.tapWhenDone; d.mic == Mic.OPENING -> w.gettingReady; else -> w.speak }, size = 23.sp, color = Paper, weight = FontWeight.Bold)
        }
        if (d.mic == Mic.BROKEN) Text(w.noEars, Modifier.padding(top = 6.dp), 16.sp, weight = FontWeight.SemiBold)
    }
}
