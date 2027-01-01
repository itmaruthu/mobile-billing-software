package com.vaaikanakku.app.data

import android.content.Context
import androidx.room.*
import com.vaaikanakku.core.Base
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
)

/** Another name for an item: from the starter list, or learned when the owner corrects a row. */
@Entity(tableName = "alias", primaryKeys = ["itemId", "text"])
data class AliasRow(val itemId: Long, val text: String)

@Entity(tableName = "barcode", indices = [Index("itemId")])
data class BarcodeRow(@PrimaryKey val code: String, val itemId: Long)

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
    val rate: Long,
    val amount: Long,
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

data class CustomerOwes(@Embedded val customer: CustomerRow, val owes: Long)
data class KindTotal(val kind: PayKind, val paise: Long)
data class FullBill(
    @Embedded val bill: BillRow,
    @Relation(parentColumn = "no", entityColumn = "billNo") val lines: List<BillLineRow>,
    @Relation(parentColumn = "no", entityColumn = "billNo") val payments: List<PaymentRow>,
)
data class ItemWithNames(
    @Embedded val item: ItemRow,
    @Relation(parentColumn = "id", entityColumn = "itemId") val names: List<AliasRow>,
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
    @Query("UPDATE item SET price = :price WHERE id = :id") suspend fun setPrice(id: Long, price: Long)
    @Query("UPDATE item SET hidden = 1 WHERE id = :id") suspend fun hideItem(id: Long)
    @Query("UPDATE item SET sold = sold + 1 WHERE id = :id") suspend fun countSale(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addNames(a: List<AliasRow>)

    @Query("SELECT i.id FROM barcode b JOIN item i ON i.id = b.itemId WHERE b.code = :code AND i.hidden = 0") suspend fun itemByBarcode(code: String): Long?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addBarcode(b: BarcodeRow)

    @Query("SELECT c.*, $OWES AS owes FROM customer c ORDER BY owes DESC, c.name") fun customers(): Flow<List<CustomerOwes>>
    @Query("SELECT $OWES FROM customer c WHERE c.id = :id") suspend fun owes(id: Long): Long?
    @Insert suspend fun addCustomer(c: CustomerRow): Long
    @Query("SELECT p.* FROM payment p LEFT JOIN bill b ON b.no = p.billNo WHERE p.customerId = :id AND (p.billNo IS NULL OR (p.kind = 'CREDIT' AND b.cancelledAt IS NULL)) ORDER BY p.at DESC")
    fun account(id: Long): Flow<List<PaymentRow>>

    @Insert suspend fun addBill(b: BillRow): Long
    @Insert suspend fun addLines(l: List<BillLineRow>)
    @Insert suspend fun addPayments(p: List<PaymentRow>)
    @Transaction @Query("SELECT * FROM bill WHERE no = :no") suspend fun bill(no: Long): FullBill?
    @Query("SELECT COALESCE(MAX(no), 0) FROM bill") fun lastBillNo(): Flow<Long>
    @Query("SELECT * FROM bill WHERE at >= :from ORDER BY no DESC") fun billsSince(from: Long): Flow<List<BillRow>>
    @Query("SELECT p.kind AS kind, SUM(p.paise) AS paise FROM payment p JOIN bill b ON b.no = p.billNo WHERE b.at >= :from AND b.cancelledAt IS NULL GROUP BY p.kind")
    fun takingsSince(from: Long): Flow<List<KindTotal>>
    @Query("UPDATE bill SET cancelledAt = :at WHERE no = :no AND cancelledAt IS NULL") suspend fun cancelBill(no: Long, at: Long)
}

@Database(
    entities = [ItemRow::class, AliasRow::class, BarcodeRow::class, CustomerRow::class, BillRow::class, BillLineRow::class, PaymentRow::class],
    version = 1,
)
abstract class ShopDb : RoomDatabase() {
    abstract fun dao(): ShopDao

    companion object {
        const val FILE = "shop.db"
        fun open(c: Context) = Room.databaseBuilder(c, ShopDb::class.java, FILE).build()
    }
}
