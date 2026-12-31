package com.vaaikanakku.core

enum class PayKind { CASH, UPI, CARD, CREDIT }
data class Paid(val kind: PayKind, val paise: Long)

/** How a bill was settled. [tendered] is the cash handed over, before change. */
data class Settlement(val total: Long, val tendered: Long?, val restBy: PayKind?) {
    init {
        require(total > 0 && (tendered ?: 0) >= 0)
        require(left == 0L || restBy != null) { "The unpaid part needs a way to pay" }
        require(restBy != PayKind.CASH)
    }
    val left: Long get() = maxOf(0, total - (tendered ?: 0))
    val change: Long get() = maxOf(0, (tendered ?: 0) - total)
    val credit: Long get() = if (restBy == PayKind.CREDIT) left else 0

    /** What actually settled the bill: cash is counted without the change given back. */
    val parts: List<Paid> get() = listOfNotNull(
        tendered?.let { minOf(it, total) }?.takeIf { it > 0 }?.let { Paid(PayKind.CASH, it) },
        restBy?.takeIf { left > 0 }?.let { Paid(it, left) },
    )
}

/** "1,000.50" to paise; null unless it is a plain amount. */
fun paise(text: String): Long? {
    val t = text.replace(",", "").trim()
    if (!Regex("\\d{1,8}(\\.\\d{1,2})?").matches(t)) return null
    return t.toBigDecimal().movePointRight(2).toLong()
}

/** The exact amount, then the notes a customer is likely to hand over. */
fun quickCash(total: Long): List<Long> =
    (listOf(total) + listOf(50, 100, 200, 500, 1000, 2000).map { n -> val p = n * 100L; (total + p - 1) / p * p })
        .distinct().sorted().take(6)

/** Payment link that every UPI app reads from a QR code. */
fun upiLink(upiId: String, shop: String, paise: Long, billNo: Long): String {
    fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    return "upi://pay?pa=${upiId.trim()}&pn=${enc(shop)}&am=${paise / 100}.${"%02d".format(java.util.Locale.ROOT, paise % 100)}&cu=INR&tn=${enc("Bill $billNo")}"
}

fun validUpiId(s: String) = Regex("[A-Za-z0-9._-]{2,}@[A-Za-z][A-Za-z0-9.-]+").matches(s.trim())
fun validMobile(digits: String) = Regex("[6-9]\\d{9}").matches(digits)
