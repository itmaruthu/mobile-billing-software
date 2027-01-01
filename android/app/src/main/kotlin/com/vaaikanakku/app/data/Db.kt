package com.vaaikanakku.app.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.vaaikanakku.core.Base
import com.vaaikanakku.core.Category
import com.vaaikanakku.core.barcodeKey
import com.vaaikanakku.core.PayKind
import com.vaaikanakku.core.Unit_
import kotlinx.coroutines.flow.Flow

/** All money is whole paise; all quantities are thousandths of their unit. */
@Entity(tableName = "item")
data class ItemRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ta: String,
    val en: String,
    val base: Base,
    val price: Long?,
    val sold: Int = 0,
    val hidden: Boolean = false,
    val mrp: Long? = null,
    /** When the price was last set. */
    val priceAt: Long? = null,
    val productId: Long? = null,
    @ColumnInfo(defaultValue = "") val hsn: String = "",
    val gst: Int? = null,
    val otherBase: Base? = null,
    val otherPrice: Long? = null,
    val off: Int? = null,
)

/** What a packet is, apart from any shop: nothing private and no prices, so that it can be shared between shops later. */
@Entity(tableName = "product")
data class ProductRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String,
    val packQty: Long?,
    val packUnit: Unit_?,
    val category: Category?,
    val source: Source,
    /** When an owner last compared it with the packet. */
    val checkedAt: Long,
)
enum class Source { CATALOGUE, OWNER }

/** What was changed about an item, and from what. Never edited. */
@Entity(tableName = "change", indices = [Index("itemId")])
data class ChangeRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val itemId: Long, val at: Long, val what: What, val before: String?, val after: String?)
enum class What { PRICE, MRP, NAME, BARCODE, OTHER_PRICE, DISCOUNT }

/** Another name for an item: from the starter list, or learned when the owner corrects a row. */
@Entity(tableName = "alias", primaryKeys = ["itemId", "text"])
data class AliasRow(val itemId: Long, val text: String)

@Entity(tableName = "barcode", indices = [Index("itemId")])
data class BarcodeRow(/** As made by [barcodeKey]. */ @PrimaryKey val code: String, val itemId: Long)

@Entity(tableName = "customer")
data class CustomerRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val mobile: String?)

/** A bill is never edited. A wrong one is cancelled and stays in the book under its number. */
@Entity(tableName = "bill", indices = [Index("at"), Index("customerId")])
data class BillRow(
    @PrimaryKey(autoGenerate = true) val no: Long = 0,
    val at: Long,
    val customerId: Long?,
    val customerName: String?,
    val total: Long,
    val tendered: Long?,
    /** What the customer owed before this bill, as printed on it. */
    val owedBefore: Long,
    val cancelledAt: Long? = null,
    val customerMobile: String? = null,
)

/** Names and prices are copied, so an old bill stays as it was when the item changes. */
@Entity(tableName = "bill_line", indices = [Index("billNo")])
data class BillLineRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billNo: Long,
    val itemId: Long?,
    val name: String,
    val nameEn: String,
    val qty: Long,
    val unit: Unit_,
    /** What the customer paid for one, after any discount. */
    val rate: Long,
    val amount: Long,
    /** MRP or the usual price, for one and for the row. Null on bills from before the app kept them. */
    val actualRate: Long? = null,
    val actualAmount: Long? = null,
)

/** With a bill: how that bill was settled. Without one: money a customer paid towards their credit. */
@Entity(tableName = "payment", indices = [Index("billNo"), Index("customerId")])
data class PaymentRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billNo: Long?,
    val customerId: Long?,
    val kind: PayKind,
    val paise: Long,
    val at: Long,
)

data class CustomerOwes(@Embedded val customer: CustomerRow, val owes: Long, val bills: Int, val lastAt: Long?)
data class KindTotal(val kind: PayKind, val paise: Long)
data class FullBill(
    @Embedded val bill: BillRow,
    @Relation(parentColumn = "no", entityColumn = "billNo") val lines: List<BillLineRow>,
    @Relation(parentColumn = "no", entityColumn = "billNo") val payments: List<PaymentRow>,
)
data class ItemWithNames(
    @Embedded val item: ItemRow,
    @Relation(parentColumn = "id", entityColumn = "itemId") val names: List<AliasRow>,
    @Relation(parentColumn = "productId", entityColumn = "id") val product: ProductRow?,
)

private const val OWES = """(SELECT COALESCE(SUM(CASE WHEN p.billNo IS NULL THEN -p.paise WHEN p.kind = 'CREDIT' AND b.cancelledAt IS NULL THEN p.paise ELSE 0 END), 0)
    FROM payment p LEFT JOIN bill b ON b.no = p.billNo WHERE p.customerId = c.id)"""

@Dao
interface ShopDao {
    @Transaction @Query("SELECT * FROM item WHERE hidden = 0") fun items(): Flow<List<ItemWithNames>>
    @Query("SELECT COUNT(*) FROM item") suspend fun itemCount(): Int
    /** Removed items count too: what the owner took out stays out. */
    @Query("SELECT ta FROM item UNION SELECT en FROM item UNION SELECT text FROM alias") suspend fun allNames(): List<String>
    @Query("SELECT COALESCE(MAX(id), 0) FROM item") suspend fun lastItemId(): Long
    @Insert suspend fun addItem(i: ItemRow): Long
    @Insert suspend fun addItems(i: List<ItemRow>)
    @Update suspend fun updateItem(i: ItemRow)
    @Query("SELECT * FROM item WHERE id = :id") suspend fun item(id: Long): ItemRow?
    @Insert suspend fun addProduct(p: ProductRow): Long
    @Update suspend fun updateProduct(p: ProductRow)
    @Query("SELECT * FROM product WHERE id = :id") suspend fun product(id: Long): ProductRow?
    @Insert suspend fun addChange(c: ChangeRow)
    @Query("SELECT * FROM change WHERE itemId = :item ORDER BY id DESC LIMIT 5") fun changes(item: Long): Flow<List<ChangeRow>>
    @Query("UPDATE item SET hidden = 1 WHERE id = :id") suspend fun hideItem(id: Long)
    @Query("UPDATE item SET sold = sold + 1 WHERE id = :id") suspend fun countSale(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addNames(a: List<AliasRow>)

    @Query("SELECT i.id FROM barcode b JOIN item i ON i.id = b.itemId WHERE b.code = :code AND i.hidden = 0") suspend fun itemByBarcode(code: String): Long?
    /** The item that has this barcode, also if it was taken off the list. */
    @Query("SELECT i.* FROM barcode b JOIN item i ON i.id = b.itemId WHERE b.code = :code") suspend fun barcodeOwner(code: String): ItemRow?
    @Insert suspend fun addBarcode(b: BarcodeRow)
    @Query("DELETE FROM barcode WHERE code = :code") suspend fun removeBarcode(code: String)
    @Query("SELECT code FROM barcode WHERE itemId = :item ORDER BY code") fun barcodes(item: Long): Flow<List<String>>

    @Query("SELECT c.*, $OWES AS owes, (SELECT COUNT(*) FROM bill v WHERE v.customerId = c.id AND v.cancelledAt IS NULL) AS bills, (SELECT MAX(v.at) FROM bill v WHERE v.customerId = c.id AND v.cancelledAt IS NULL) AS lastAt FROM customer c ORDER BY owes DESC, c.name") fun customers(): Flow<List<CustomerOwes>>
    @Query("SELECT $OWES FROM customer c WHERE c.id = :id") suspend fun owes(id: Long): Long?
    @Insert suspend fun addCustomer(c: CustomerRow): Long
    @Update suspend fun updateCustomer(c: CustomerRow)
    @Query("SELECT c.* FROM customer c WHERE c.mobile = :mobile ORDER BY $OWES DESC, c.id LIMIT 1") suspend fun customerByMobile(mobile: String): CustomerRow?
    @Query("SELECT p.* FROM payment p LEFT JOIN bill b ON b.no = p.billNo WHERE p.customerId = :id AND (p.billNo IS NULL OR (p.kind = 'CREDIT' AND b.cancelledAt IS NULL)) ORDER BY p.at DESC")
    fun account(id: Long): Flow<List<PaymentRow>>

    @Insert suspend fun addBill(b: BillRow): Long
    @Insert suspend fun addLines(l: List<BillLineRow>)
    @Insert suspend fun addPayments(p: List<PaymentRow>)
    @Transaction @Query("SELECT * FROM bill WHERE no = :no") suspend fun bill(no: Long): FullBill?
    @Query("SELECT COUNT(*) FROM bill") suspend fun billCount(): Long
    @Query("SELECT COUNT(*) FROM bill WHERE at > :from") fun billsAfter(from: Long): Flow<Long>
    @Transaction @Query("SELECT * FROM bill WHERE no > :after ORDER BY no LIMIT 500") suspend fun billsFrom(after: Long): List<FullBill>
    @Query("SELECT COALESCE(MAX(no), 0) FROM bill") fun lastBillNo(): Flow<Long>
    @Query("SELECT * FROM bill WHERE at >= :from ORDER BY no DESC") fun billsSince(from: Long): Flow<List<BillRow>>
    @Query("SELECT p.kind AS kind, SUM(p.paise) AS paise FROM payment p JOIN bill b ON b.no = p.billNo WHERE b.at >= :from AND b.cancelledAt IS NULL GROUP BY p.kind")
    fun takingsSince(from: Long): Flow<List<KindTotal>>
    @Query("UPDATE bill SET cancelledAt = :at WHERE no = :no AND cancelledAt IS NULL") suspend fun cancelBill(no: Long, at: Long)
}

@Database(
    entities = [ItemRow::class, AliasRow::class, BarcodeRow::class, ProductRow::class, ChangeRow::class, CustomerRow::class, BillRow::class, BillLineRow::class, PaymentRow::class],
    version = ShopDb.VERSION,
    autoMigrations = [AutoMigration(1, 2, spec = Barcodes::class), AutoMigration(2, 3, spec = ByWeight::class)],
)
abstract class ShopDb : RoomDatabase() {
    abstract fun dao(): ShopDao

    companion object {
        const val VERSION = 3
        const val FILE = "shop.db"
        fun open(c: Context) = Room.databaseBuilder(c, ShopDb::class.java, FILE).build()
    }
}

/** Version 1 kept barcodes as the camera read them, so one packet could be there twice. The first one stays. */
class Barcodes : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        val old = db.query("SELECT code, itemId FROM barcode ORDER BY rowid").use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getLong(1)) } }
        db.execSQL("DELETE FROM barcode")
        for ((code, item) in old) db.execSQL("INSERT OR IGNORE INTO barcode (code, itemId) VALUES (?, ?)", arrayOf<Any>(barcodeKey(code), item))
    }
}

/** These were sold by the piece until version 3. Only where the owner has not yet given a price. */
class ByWeight : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) =
        db.execSQL("UPDATE item SET base = 'KG' WHERE en IN ('Coconut', 'Banana', 'Red banana', 'Pineapple') AND base = 'PC' AND price IS NULL AND productId IS NULL")
}
