package com.mat.shop

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(indices = [Index(value = ["name"], unique = true)])
data class Shop(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
  val person: String = "", val phone: String = "", val address: String = "",
  val location: String = "", val active: Boolean = true,
  val created: String, val updated: String = created)

@Entity(primaryKeys = ["date", "shopId"], indices = [Index("shopId")],
  foreignKeys = [ForeignKey(entity = Shop::class, parentColumns = ["id"], childColumns = ["shopId"])])
data class Entry(
  val date: String, val shopId: Long,
  val rent: Long = 0, val coolie: Long = 0, val received: Long = 0,
  val rentExpr: String = "", val coolieExpr: String = "", val receivedExpr: String = "",
  /** Moved to the set list: kept for the record, left out of every total. */
  @ColumnInfo(defaultValue = "0") val inSet: Boolean = false,
  /** Amount given up on each charge. */
  @ColumnInfo(defaultValue = "0") val rentLess: Long = 0,
  @ColumnInfo(defaultValue = "0") val coolieLess: Long = 0,
  /** The day this pending entry was last continued to. Empty = never. */
  @ColumnInfo(defaultValue = "''") val carried: String = "",
  /** The part of [received] that came by GPay. */
  @ColumnInfo(defaultValue = "0") val gpay: Long = 0,
  /** Wallet money to collect on top of rent and coolie. [depositGpay] is no longer used. */
  @ColumnInfo(defaultValue = "0") val deposit: Long = 0,
  @ColumnInfo(defaultValue = "0") val depositGpay: Long = 0)

/** Permanent history of every change. */
@Entity data class Log(@PrimaryKey(autoGenerate = true) val id: Long = 0,
  val date: String, val shopId: Long, val time: Long, val text: String)

@Dao abstract class Store {
  @Query("SELECT * FROM Shop ORDER BY name") abstract fun shops(): Flow<List<Shop>>
  @Query("SELECT * FROM Entry WHERE date=:d") abstract fun entries(d: String): Flow<List<Entry>>
  @Query("SELECT * FROM Log ORDER BY id DESC") abstract fun logs(): Flow<List<Log>>
  @Query("SELECT * FROM Entry WHERE date=:d") abstract suspend fun day(d: String): List<Entry>
  @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addShop(s: Shop): Long
  @Update(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun editShop(s: Shop)
  @Upsert abstract suspend fun put(e: Entry)
  @Delete abstract suspend fun remove(e: Entry)
  @Insert abstract suspend fun log(l: Log)

  @Query("SELECT * FROM Shop") abstract suspend fun allShops(): List<Shop>
  @Query("SELECT * FROM Entry") abstract suspend fun allEntries(): List<Entry>
  @Query("SELECT * FROM Log") abstract suspend fun allLogs(): List<Log>
  @Query("SELECT * FROM Entry") abstract fun everyEntry(): Flow<List<Entry>>
  @Query("DELETE FROM Entry") abstract suspend fun clearEntries()
  @Query("DELETE FROM Log") abstract suspend fun clearLogs()
  @Query("DELETE FROM Shop") abstract suspend fun clearShops()
  @Insert abstract suspend fun insertShops(l: List<Shop>)
  @Insert abstract suspend fun insertEntries(l: List<Entry>)
  @Insert abstract suspend fun insertLogs(l: List<Log>)
  /** All or nothing: any error keeps the old data. */
  @Transaction open suspend fun replaceAll(s: List<Shop>, e: List<Entry>, l: List<Log>) {
    clearEntries(); clearLogs(); clearShops()
    insertShops(s); insertEntries(e); insertLogs(l)
  }

  private suspend fun note(e: Entry, action: String) {
    log(Log(date = e.date, shopId = e.shopId, time = System.currentTimeMillis(),
      text = "$action: rent ₹${e.rent}, coolie ₹${e.coolie}, received ₹${e.received}${gpayNote(e.gpayMoney)}, ${if (e.less > 0) "less ₹${e.less}, " else ""}wallet ₹${e.walletAmount}"))
  }
  // a less can never be more than its charge
  @Transaction open suspend fun save(entry: Entry) {
    val e = entry.copy(rentLess = minOf(entry.rentLess, entry.rent), coolieLess = minOf(entry.coolieLess, entry.coolie),
      gpay = entry.gpay.coerceIn(0L, entry.received), depositGpay = 0)
    put(e); note(e, "Saved")
  }
  @Transaction open suspend fun saveAll(list: List<Entry>) { list.forEach { save(it) } }
  @Transaction open suspend fun carry(list: List<Entry>, to: String) {
    list.forEach { val e = it.copy(carried = to); put(e); note(e, "Continued to $to") }
  }
  @Transaction open suspend fun move(list: List<Entry>, toSet: Boolean) {
    list.forEach { val e = it.copy(inSet = toSet); put(e); note(e, if (toSet) "Moved to set list" else "Moved back from set list") }
  }
  /** Changes one charge on the latest stored row. A zero never creates a new row. */
  @Transaction open suspend fun setCharge(date: String, shopId: Long, isRent: Boolean, value: Long, expr: String) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && value == 0L) return
    val e = old ?: Entry(date, shopId)
    val new = if (isRent) e.copy(rent = value, rentExpr = expr) else e.copy(coolie = value, coolieExpr = expr)
    if (new != old) save(new)
  }
  /** Sets the wallet of one shop on one day. A zero never creates a new row. */
  @Transaction open suspend fun setWallet(date: String, shopId: Long, value: Long) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && value == 0L) return
    val e = old ?: Entry(date, shopId)
    val new = withWallet(e, value)
    if (new != e) save(new)
  }
  @Transaction open suspend fun delete(e: Entry) { remove(e); note(e, "Deleted") }
  @Transaction open suspend fun copyDay(from: String, to: String) {
    val have = day(to).map { it.shopId }.toSet()
    day(from).filter { it.shopId !in have }.forEach {
      save(it.copy(date = to, received = 0, receivedExpr = "", inSet = false, rentLess = 0, coolieLess = 0, carried = "", gpay = 0, deposit = 0, depositGpay = 0,
        rent = if (filled(it.rentExpr)) 0 else it.rent, rentExpr = if (filled(it.rentExpr)) "" else it.rentExpr,
        coolie = if (filled(it.coolieExpr)) 0 else it.coolie, coolieExpr = if (filled(it.coolieExpr)) "" else it.coolieExpr))
    }
  }
}

@Database(entities = [Shop::class, Entry::class, Log::class], version = 5, exportSchema = false)
abstract class Db : RoomDatabase() {
  abstract fun store(): Store
  companion object {
    /** Adds the set list flag; every existing row stays as it is. */
    private val addSet = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) =
        db.execSQL("ALTER TABLE Entry ADD COLUMN inSet INTEGER NOT NULL DEFAULT 0")
    }
    private val addLess = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Entry ADD COLUMN rentLess INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Entry ADD COLUMN coolieLess INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Entry ADD COLUMN carried TEXT NOT NULL DEFAULT ''")
      }
    }
    private val addGpay = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        listOf("gpay", "deposit", "depositGpay").forEach { db.execSQL("ALTER TABLE Entry ADD COLUMN $it INTEGER NOT NULL DEFAULT 0") }
      }
    }
    /** The wallet used to count as received money. It is now an amount to collect. Where a shop had
     *  already paid something, that money moves into received, so nothing collected is lost. */
    private val walletIsDue = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE Entry SET received = received + deposit, gpay = gpay + depositGpay, receivedExpr = '' WHERE deposit > 0 AND received > 0")
        db.execSQL("UPDATE Entry SET depositGpay = 0")
      }
    }
    @Volatile private var db: Db? = null
    fun get(c: Context) = db ?: synchronized(this) {
      db ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "shop.db").addMigrations(addSet, addLess, addGpay, walletIsDue).build().also { db = it }
    }
  }
}

fun totals(list: List<Entry>) = list.fold(Totals()) { a, e ->
  Totals(a.rent + e.netRent, a.coolie + e.netCoolie, a.received + e.money,
    a.pending + pending(e.due, e.received), a.wallet + e.walletAmount, a.less + e.less, a.gpay + e.gpayMoney, a.walletDue + e.deposit)
}
