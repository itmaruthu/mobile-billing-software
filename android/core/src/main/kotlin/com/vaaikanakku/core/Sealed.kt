package com.vaaikanakku.core

import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A file only the password opens: AES-256-GCM in blocks, so that a big book does not have to fit in memory.
 * Each block's number and whether it is the last are part of its nonce: blocks cannot be moved, dropped or cut off.
 *
 * Layout: magic, rounds (4), salt (16), nonce start (7), then blocks of up to [BLOCK] bytes, each followed by a 16-byte tag.
 */
object Sealed {
    class WrongPassword : IOException("Wrong password, or the file is damaged at the start")
    class Damaged(why: String) : IOException(why)

    private val MAGIC = "KNOTE1\r\n".toByteArray()
    private const val BLOCK = 1 shl 16
    private const val TAG = 16
    private const val ROUNDS = 310_000

    private fun key(password: String, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(java.text.Normalizer.normalize(password, java.text.Normalizer.Form.NFC).toCharArray(), salt, rounds, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    private class Blocks(private val mode: Int, private val key: SecretKeySpec, private val start: ByteArray, private val head: ByteArray) {
        private var n = 0
        fun next(data: ByteArray, size: Int, last: Boolean): ByteArray {
            val nonce = ByteBuffer.allocate(12).put(start).putInt(n++).put(if (last) 1 else 0).array()
            return Cipher.getInstance("AES/GCM/NoPadding").run { init(mode, key, GCMParameterSpec(TAG * 8, nonce)); updateAAD(head); doFinal(data, 0, size) }
        }
    }

    /** Close the stream to finish the file. */
    fun write(to: OutputStream, password: String): OutputStream {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val start = ByteArray(7).also(SecureRandom()::nextBytes)
        val head = ByteBuffer.allocate(MAGIC.size + 27).put(MAGIC).putInt(ROUNDS).put(salt).put(start).array()
        val blocks = Blocks(Cipher.ENCRYPT_MODE, key(password, salt, ROUNDS), start, head)
        to.write(head)
        return object : OutputStream() {
            private val buf = ByteArray(BLOCK)
            private var at = 0
            private var closed = false
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                var from = off
                while (from < off + len) {
                    if (at == BLOCK) { to.write(blocks.next(buf, at, false)); at = 0 }
                    val n = minOf(BLOCK - at, off + len - from)
                    b.copyInto(buf, at, from, from + n); at += n; from += n
                }
            }
            override fun close() {
                if (closed) return
                closed = true
                to.use { it.write(blocks.next(buf, at, true)) }
            }
        }
    }

    /** Nothing is handed out before it is checked. A stream read to its end was complete. */
    fun read(from: InputStream, password: String): InputStream {
        val input = DataInputStream(from.buffered(BLOCK))
        val head = ByteArray(MAGIC.size + 27)
        try { input.readFully(head) } catch (_: EOFException) { throw Damaged("Not a backup") }
        if (!head.copyOf(MAGIC.size).contentEquals(MAGIC)) throw Damaged("Not a backup")
        val b = ByteBuffer.wrap(head, MAGIC.size, 27)
        val rounds = b.int
        if (rounds !in 100_000..5_000_000) throw Damaged("Not a backup")
        val salt = ByteArray(16).also(b::get)
        val start = ByteArray(7).also(b::get)
        val blocks = Blocks(Cipher.DECRYPT_MODE, key(password, salt, rounds), start, head)
        return object : InputStream() {
            private val sealed = ByteArray(BLOCK + TAG)
            private var open = ByteArray(0)
            private var at = 0
            private var ended = false
            private var first = true
            private fun fill(): Boolean {
                while (at == open.size) {
                    if (ended) return false
                    var n = 0
                    while (n < sealed.size) { val r = input.read(sealed, n, sealed.size - n); if (r < 0) break; n += r }
                    input.mark(1)
                    ended = input.read() < 0
                    if (!ended) input.reset()
                    if (n < TAG) throw Damaged("Cut short")
                    open = try { blocks.next(sealed, n, ended) } catch (e: AEADBadTagException) { throw if (first) WrongPassword() else Damaged("Damaged") }
                    first = false
                    at = 0
                }
                return true
            }
            override fun read() = if (fill()) open[at++].toInt() and 255 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (!fill()) return -1
                val n = minOf(len, open.size - at)
                open.copyInto(b, off, at, at + n); at += n
                return n
            }
            override fun close() = input.close()
        }
    }
}

/** One row of a file for Excel. A name cannot start a formula. */
fun csvRow(vararg cells: Any?): String = cells.joinToString(",", postfix = "\r\n") { c ->
    val s = c?.toString().orEmpty()
    val safe = if (c is String && s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
    if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}
