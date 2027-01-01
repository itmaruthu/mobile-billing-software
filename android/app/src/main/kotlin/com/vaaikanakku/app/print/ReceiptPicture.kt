package com.vaaikanakku.app.print

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.vaaikanakku.app.R
import com.vaaikanakku.app.data.FullBill
import com.vaaikanakku.app.ui.Words
import com.vaaikanakku.core.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The width of a 58 mm printer. The same picture is shown, printed and sent, so all three always agree. */
const val PRINT_DOTS = 384

fun receiptPicture(c: Context, shop: String, place: String, b: FullBill, w: Words): Bitmap {
    val regular = ResourcesCompat.getFont(c, R.font.anek_regular)
    val bold = ResourcesCompat.getFont(c, R.font.anek_semibold)
    val pad = 4f
    val inside = (PRINT_DOTS - 2 * pad).toInt()
    val draw = mutableListOf<Pair<Float, (Canvas) -> Unit>>() // height, how to draw it

    fun paint(size: Float, heavy: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = if (heavy) bold else regular; color = Color.BLACK }
    fun block(t: String, p: TextPaint, width: Int, a: Layout.Alignment) = StaticLayout.Builder.obtain(t, 0, t.length, p, width).setAlignment(a).setIncludePad(false).build()
    fun center(t: String, size: Float, heavy: Boolean = false) = block(t, paint(size, heavy), inside, Layout.Alignment.ALIGN_CENTER).let { l -> draw += l.height + 2f to { it.drawText(l) } }
    fun row(left: String, right: String = "", size: Float = 25f, heavy: Boolean = false) {
        val p = paint(size, heavy)
        val rw = if (right.isEmpty()) 0f else p.measureText(right)
        val l = block(left, p, (inside - rw - if (rw > 0) 10 else 0).toInt().coerceAtLeast(60), Layout.Alignment.ALIGN_NORMAL)
        draw += l.height + 3f to { cv -> cv.drawText(l); if (rw > 0) cv.drawText(right, inside - rw, l.getLineBaseline(0).toFloat(), p) }
    }
    fun rule() {
        val p = Paint().apply { color = Color.BLACK; strokeWidth = 2f }
        draw += 18f to { cv -> var x = 0f; while (x < inside) { cv.drawLine(x, 9f, x + 6, 9f, p); x += 12 } }
    }

    val bill = b.bill
    center(shop, 36f, true)
    if (place.isNotEmpty()) center(place, 24f)
    rule()
    if (bill.cancelledAt != null) center(w.cancelled, 32f, true)
    row(w.bill(bill.no), SimpleDateFormat("dd/MM/yyyy h:mm a", Locale.ENGLISH).format(Date(bill.at)), 22f)
    bill.customerName?.let { row(it, bill.customerMobile.orEmpty()) }
    rule()
    // on bills from before the app kept the actual price there is nothing to compare
    val compare = b.lines.all { it.actualRate != null }
    val ends = listOf(.27f, .5f, .74f, 1f).map { it * inside }
    fun columns(cells: List<String>, size: Float, heavy: Boolean = false, struck: Boolean = false) {
        val ps = cells.mapIndexed { n, t ->
            val room = ends[n] - (if (n == 0) 0f else ends[n - 1]) - 6
            paint(size, heavy || n == 3).apply { if (struck && n == 1) isStrikeThruText = true; if (measureText(t) > room) textScaleX = room / measureText(t) }
        }
        draw += size * 1.35f to { cv -> cells.forEachIndexed { n, t -> cv.drawText(t, if (n == 0) 0f else ends[n] - ps[n].measureText(t), size, ps[n]) } }
    }
    if (compare) { columns(listOf(w.quantity, w.actual, w.ours, w.amount), 21f); rule() }
    for (l in b.lines) {
        row(if (w.lang == com.vaaikanakku.app.ui.Lang.TA) l.name else l.nameEn)
        val q = if (l.unit == Unit_.PC) w.pieces(quantity(l.qty)) else "${quantity(l.qty)} ${w.unit(l.unit)}"
        if (compare) columns(listOf(q, rupees(l.actualRate!!), rupees(l.rate), rupees(l.amount)), 24f, struck = l.actualRate > l.rate)
        else row("  $q × ${rupees(l.rate)}", rupees(l.amount))
    }
    rule()
    val saved = if (compare) b.lines.sumOf { it.actualAmount!! - it.amount } else 0
    if (saved > 0) row(w.actual, rupees(bill.total + saved), 25f)
    row(w.total, rupees(bill.total), 38f, true)
    if (saved > 0) center(w.youSave(rupees(saved)), 28f, true)
    val credit = b.payments.firstOrNull { it.kind == PayKind.CREDIT }?.paise ?: 0
    for (p in b.payments) row(w.pay(p.kind), rupees(if (p.kind == PayKind.CASH) bill.tendered ?: p.paise else p.paise))
    bill.tendered?.let { if (it > bill.total) row(w.changeToGive, rupees(it - bill.total)) }
    if (credit > 0) { row(w.oldDue("").trim(), rupees(bill.owedBefore)); row(w.toCollect, rupees(bill.owedBefore + credit), heavy = true) }
    rule()
    center(if (w.lang == com.vaaikanakku.app.ui.Lang.TA) "நன்றி, மீண்டும் வருக" else "Thank you, come again", 24f)

    val height = (draw.sumOf { it.first.toDouble() } + 16).toInt()
    return Bitmap.createBitmap(PRINT_DOTS, height, Bitmap.Config.ARGB_8888).also { bmp ->
        val cv = Canvas(bmp)
        cv.drawColor(Color.WHITE)
        cv.translate(pad, 8f)
        for ((h, d) in draw) { cv.save(); d(cv); cv.restore(); cv.translate(0f, h) }
    }
}

private fun Canvas.drawText(l: StaticLayout) = l.draw(this)

/** Printer commands for the picture: thin Tamil strokes stay solid because anything darker than light grey prints. */
fun Bitmap.toPrinter(): ByteArray {
    val px = IntArray(width * height)
    getPixels(px, 0, width, 0, 0, width, height)
    return escPosPicture(width, height) { x, y -> Color.red(px[y * width + x]) < 170 }
}
