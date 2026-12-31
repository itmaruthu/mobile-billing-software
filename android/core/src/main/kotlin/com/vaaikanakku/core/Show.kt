package com.vaaikanakku.core

/** 12,34,567 with the Indian grouping; paise only when there are any. */
fun rupees(paise: Long): String {
    val r = (kotlin.math.abs(paise) / 100).toString()
    val head = r.dropLast(3)
    val grouped = if (head.isEmpty()) r else head.reversed().chunked(2).joinToString(",").reversed() + "," + r.takeLast(3)
    val p = kotlin.math.abs(paise) % 100
    return (if (paise < 0) "-" else "") + "₹" + grouped + if (p > 0) "." + p.toString().padStart(2, '0') else ""
}

/** 1500 -> 1½, 250 -> ¼, 1234 -> 1.234 */
fun quantity(milli: Long): String {
    val whole = milli / 1000
    val f = when (milli % 1000) { 0L -> ""; 250L -> "¼"; 500L -> "½"; 750L -> "¾"; else -> return milli.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString() }
    return if (whole == 0L && f.isNotEmpty()) f else "$whole$f"
}
