package com.vaaikanakku.core

/**
 * A receipt picture as printer commands. The bill is sent as a picture because these printers have no Tamil letters.
 * [dark] tells whether the dot at x, y is black. Sent in short bands, since cheap printers have little memory.
 */
fun escPosPicture(width: Int, height: Int, dark: (x: Int, y: Int) -> Boolean): ByteArray {
    require(width % 8 == 0)
    val out = java.io.ByteArrayOutputStream()
    out.write(byteArrayOf(0x1b, 0x40))                               // start fresh
    var top = 0
    while (top < height) {
        val h = minOf(BAND, height - top)
        val w = width / 8
        out.write(byteArrayOf(0x1d, 0x76, 0x30, 0, (w and 255).toByte(), (w shr 8).toByte(), (h and 255).toByte(), (h shr 8).toByte()))
        for (y in top until top + h) for (b in 0 until w) {
            var v = 0
            for (i in 0..7) if (dark(b * 8 + i, y)) v = v or (0x80 shr i)
            out.write(v)
        }
        top += h
    }
    out.write(byteArrayOf(0x1b, 0x64, 4))                            // feed four lines, clear of the tear bar
    return out.toByteArray()
}

private const val BAND = 64
