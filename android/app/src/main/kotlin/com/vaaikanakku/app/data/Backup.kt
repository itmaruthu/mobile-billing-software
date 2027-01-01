package com.vaaikanakku.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.vaaikanakku.core.Sealed
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The whole book in one file that only the owner's password opens: the database and the shop's details.
 * A restore is prepared beside the book and put in place by [finish] when the app next starts, so a phone that dies half way loses nothing.
 */
class Backup(private val c: Context, private val db: ShopDb, private val settings: Settings) {
    /** What is inside a backup that was opened and found whole. */
    data class Inside(val shop: String, val at: Long, val bills: Long, val items: Long, val customers: Long)
    class TooNew : IOException("Made by a newer version of the app")

    private val temp get() = File(c.cacheDir, "backup").apply { mkdirs() }
    private val waiting = File(c.noBackupFilesDir, WAITING)

    fun write(to: OutputStream, password: String, at: Long) {
        val copy = File(temp, "copy.db")
        try {
            copyDb(copy)
            ZipOutputStream(Sealed.write(to, password)).use { z ->
                z.putNextEntry(ZipEntry(DETAILS)); z.write(settings.export().put("at", at).toString().toByteArray())
                z.putNextEntry(ZipEntry(ShopDb.FILE)); copy.inputStream().use { it.copyTo(z) }
            }
        } finally { copy.delete() }
    }

    /** Recent rows wait in a second file. Bring them in, then copy while nobody can write. */
    private fun copyDb(to: File) {
        val from = c.getDatabasePath(ShopDb.FILE)
        val d = db.openHelper.writableDatabase
        repeat(20) {
            d.query("PRAGMA wal_checkpoint(TRUNCATE)").use { q -> q.moveToFirst() }
            d.beginTransaction()
            try {
                if (File(from.path + "-wal").length() == 0L) { from.copyTo(to, overwrite = true); return }
            } finally { d.endTransaction() }
        }
        throw IOException("The book is busy")
    }

    /** Opens a backup, checks all of it and keeps it ready for [accept]. */
    fun open(from: InputStream, password: String): Inside {
        discard()
        waiting.mkdirs()
        try {
            ZipInputStream(Sealed.read(from, password)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.name == DETAILS || e.name == ShopDb.FILE) File(waiting, e.name).outputStream().use { z.copyTo(it) }
                }
            }
            val s = JSONObject(File(waiting, DETAILS).readText())
            return look(File(waiting, ShopDb.FILE)).copy(shop = s.optString("name"), at = s.getLong("at"))
        } catch (e: Exception) {
            discard()
            throw when (e) { is IOException -> e; is SQLiteException, is JSONException -> Sealed.Damaged(e.toString()); else -> e }
        }
    }

    private fun look(f: File): Inside {
        if (!f.exists()) throw Sealed.Damaged("No book inside")
        // writable: a file in WAL mode cannot be opened for reading only everywhere
        return SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READWRITE) { throw Sealed.Damaged("Not a book") }.use { d ->
            fun one(q: String) = d.rawQuery(q, null).use { it.moveToFirst(); it.getString(0) }
            if (d.version > ShopDb.VERSION) throw TooNew()
            if (d.version < 1 || one("PRAGMA quick_check") != "ok") throw Sealed.Damaged("Not a book")
            fun count(t: String) = one("SELECT COUNT(*) FROM $t").toLong()
            Inside("", 0, count("bill"), count("item WHERE hidden = 0"), count("customer"))
        }.also { for (x in EXTRA) File(f.path + x).delete() }
    }

    fun discard() { waiting.deleteRecursively() }

    /** The owner said yes: from now on [finish] puts it in place, whatever happens. */
    fun accept() { check(File(waiting, ShopDb.FILE).exists()); File(waiting, YES).writeText("") }

    companion object {
        private const val WAITING = "restore"
        private const val DETAILS = "shop.json"
        private const val YES = "yes"
        private val EXTRA = listOf("-wal", "-shm", "-journal")

        /** Before the database is opened. Safe to run again if it was stopped in the middle. */
        fun finish(c: Context, settings: Settings) {
            val dir = File(c.noBackupFilesDir, WAITING)
            if (!dir.exists()) return
            val new = File(dir, ShopDb.FILE)
            if (File(dir, YES).exists()) {
                settings.restore(JSONObject(File(dir, DETAILS).readText()))
                if (new.exists()) {
                    val book = c.getDatabasePath(ShopDb.FILE).apply { parentFile!!.mkdirs() }
                    for (x in EXTRA) File(book.path + x).delete()
                    if (!new.renameTo(book)) new.copyTo(book, overwrite = true)
                }
            }
            dir.deleteRecursively()
        }
    }
}
