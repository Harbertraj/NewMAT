package com.mat.shop

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(indices = [Index(value = ["name"], unique = true)])
data class Shop(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
  val person: String = "", val phone: String = "", val address: String = "",
  val location: String = "", val active: Boolean = true,
  val created: String, val updated: String = created)

@Entity(primaryKeys = ["date", "shopId", "page"], indices = [Index("shopId")],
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
  @ColumnInfo(defaultValue = "0") val depositGpay: Long = 0,
  /** 0 = the day's running account; 1, 2, ... = the settlement it was closed in. */
  @ColumnInfo(defaultValue = "0") val page: Int = 0,
  /** Rent and coolie owed from earlier weeks. */
  @ColumnInfo(defaultValue = "0") val oldRent: Long = 0,
  @ColumnInfo(defaultValue = "0") val oldCoolie: Long = 0,
  @ColumnInfo(defaultValue = "''") val note: String = "",
  /** The later day whose set list holds this entry. Empty = its own day. */
  @ColumnInfo(defaultValue = "''") val setOn: String = "",
  /** The later day the money came in, whose Paid list and settlement take it. Empty = its own day. */
  @ColumnInfo(defaultValue = "''") val paidOn: String = "",
  /** Which day each carried amount of [oldRent] and [oldCoolie] came from: see [readParts]. */
  @ColumnInfo(defaultValue = "''") val oldParts: String = "",
  /** Moved back by hand on this day, so it does not move on by itself until the next one. */
  @ColumnInfo(defaultValue = "''") val heldOn: String = "",
  /** What was still to collect when the paid part of this entry was split from the rest. */
  @ColumnInfo(defaultValue = "0") val balance: Long = 0,
  /** The freight charge. It is part of [rent] (one amount to collect), shown in a box of its own. */
  @ColumnInfo(defaultValue = "0") val freight: Long = 0,
  /** The part of [rentLess] given up on the freight. */
  @ColumnInfo(defaultValue = "0") val freightLess: Long = 0,
  /** Given to this worker: set aside like the set list, but listed under the worker. 0 = no worker. */
  @ColumnInfo(defaultValue = "0") val workerId: Long = 0)

/** What was handed over for one settlement. Page 0 is no settlement: it marks a day with an undone one,
 *  and [amount] is the [typedDifference] to use when that day is settled again. */
@Entity(primaryKeys = ["date", "page"])
data class Settlement(val date: String, val page: Int, val amount: Long)

/** Someone who works for us. */
@Entity(indices = [Index(value = ["name"], unique = true)])
data class Worker(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
  val active: Boolean = true)

/** Money a worker took on one day. It comes out of that day's cash. [page] works as in [Entry]. */
@Entity(primaryKeys = ["date", "workerId", "page"])
data class Advance(val date: String, val workerId: Long, val amount: Long, val page: Int = 0)

/** Permanent history of every change. A worker's rows carry the worker id as a negative [shopId]. */
@Entity data class Log(@PrimaryKey(autoGenerate = true) val id: Long = 0,
  val date: String, val shopId: Long, val time: Long, val text: String)

/** One balance moved to a later day, with what is needed to undo it. */
data class Moved(val before: Entry, val oldTarget: Entry?, val source: Entry?, val target: Entry)
/** Every row of the shops and days in [keys], before and after a set list move. [moved] is how many
 *  balances went on to a later day. */
data class Change(val keys: List<Pair<String, Long>>, val before: List<Entry>, val after: List<Entry>, val moved: Int = 0)

@Dao abstract class Store {
  @Query("SELECT * FROM Shop ORDER BY name") abstract fun shops(): Flow<List<Shop>>
  @Query("SELECT * FROM Log ORDER BY id DESC") abstract fun logs(): Flow<List<Log>>
  /** Saves and deletes of shops, oldest first: what the time order is read from. */
  @Query("SELECT * FROM Log WHERE shopId>0 AND (text LIKE 'Saved:%' OR text LIKE 'Deleted:%') ORDER BY id")
  abstract fun saveLogs(): Flow<List<Log>>
  /** The day's running account. */
  @Query("SELECT * FROM Entry WHERE date=:d AND page=0") abstract suspend fun day(d: String): List<Entry>
  /** The running account and every settlement of the day. */
  @Query("SELECT * FROM Entry WHERE date=:d") abstract suspend fun allDay(d: String): List<Entry>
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
  @Transaction open suspend fun replaceAll(s: List<Shop>, e: List<Entry>, l: List<Log>, w: List<Worker>, a: List<Advance>,
                                          t: List<Settlement>) {
    clearEntries(); clearLogs(); clearShops(); clearWorkers(); clearAdvances()
    insertShops(s); insertEntries(e); insertLogs(l); insertWorkers(w); insertAdvances(a)
    clearSettlements(); insertSettlements(t)
  }

  @Query("SELECT * FROM Settlement") abstract fun everySettlement(): Flow<List<Settlement>>
  @Query("SELECT * FROM Settlement") abstract suspend fun allSettlements(): List<Settlement>
  @Upsert abstract suspend fun putSettlement(s: Settlement)
  @Query("DELETE FROM Settlement WHERE date=:d AND page=:page") abstract suspend fun removeSettlement(d: String, page: Int)
  @Query("DELETE FROM Settlement") abstract suspend fun clearSettlements()
  @Insert abstract suspend fun insertSettlements(l: List<Settlement>)

  @Query("SELECT * FROM Worker ORDER BY name") abstract fun workers(): Flow<List<Worker>>
  @Query("SELECT * FROM Advance") abstract fun everyAdvance(): Flow<List<Advance>>
  @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addWorker(w: Worker): Long
  @Update(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun editWorker(w: Worker)
  @Delete abstract suspend fun removeWorker(w: Worker)
  @Query("SELECT * FROM Advance WHERE date=:d") abstract suspend fun advances(d: String): List<Advance>
  @Upsert abstract suspend fun putAdvance(a: Advance)
  @Delete abstract suspend fun removeAdvance(a: Advance)
  @Query("SELECT * FROM Worker") abstract suspend fun allWorkers(): List<Worker>
  @Query("SELECT * FROM Advance") abstract suspend fun allAdvances(): List<Advance>
  @Query("DELETE FROM Worker") abstract suspend fun clearWorkers()
  @Query("DELETE FROM Advance") abstract suspend fun clearAdvances()
  @Insert abstract suspend fun insertWorkers(l: List<Worker>)
  @Insert abstract suspend fun insertAdvances(l: List<Advance>)

  /** Sets what a worker took on a day, in the running account. Zero removes it. */
  @Transaction open suspend fun setAdvance(date: String, workerId: Long, amount: Long) {
    val old = advances(date).firstOrNull { it.workerId == workerId && it.page == 0 }
    if (amount == (old?.amount ?: 0L)) return
    if (amount == 0L) removeAdvance(old!!) else putAdvance(Advance(date, workerId, amount))
    log(Log(date = date, shopId = -workerId, time = System.currentTimeMillis(), text = "Worker took ₹$amount"))
  }

  private suspend fun note(e: Entry, action: String) {
    log(Log(date = e.date, shopId = e.shopId, time = System.currentTimeMillis(),
      text = "$action: rent ₹${e.baseRent}${if (e.freight > 0) ", freight ₹${e.freight}" else ""}, coolie ₹${e.coolie}${oldNote(e.oldRent, e.oldCoolie)}, received ₹${e.received}${gpayNote(e.gpayMoney)}, ${if (e.less > 0) "less ₹${e.less}, " else ""}earnings ₹${e.walletAmount}"))
  }
  // a less can never be more than its charge
  private suspend fun write(entry: Entry) {
    val e = withFreightInRange(entry).copy(coolieLess = minOf(entry.coolieLess, entry.coolie),
      gpay = entry.gpay.coerceIn(0L, entry.received), depositGpay = 0)
    put(e); note(e, "Saved")
  }
  /** Saves a change; new money is booked on the day it comes in. */
  @Transaction open suspend fun save(entry: Entry) {
    val stored = allDay(entry.date).firstOrNull { it.shopId == entry.shopId && it.page == entry.page }
    write(entry.copy(paidOn = paidDay(entry, stored, LocalDate.now().toString())))
  }
  @Transaction open suspend fun saveAll(list: List<Entry>) { list.forEach { save(it) } }
  /** Undo: puts entries back exactly as they were, payment day included. */
  @Transaction open suspend fun restore(list: List<Entry>) { list.forEach { write(it) } }
  /** Moves each balance into the old rent and old coolie of [to]. The stored row is read again,
   *  so running this twice never adds the same money twice. */
  @Transaction open suspend fun carry(list: List<Entry>, to: String): List<Moved> {
    val moves = mutableListOf<Moved>()
    for (item in list) {
      val before = running(item.date, item.shopId) ?: continue
      if (before.date >= to || before.inSet || pending(before.due, before.received) == 0L) continue
      val old = running(to, before.shopId)
      // a shop set aside on that day would hide the money, so it stays where it is
      if (old?.inSet == true) continue
      val rolled = rollOver(before, old, to)
      // moved by hand to a day already past, so it stays there for the rest of today
      val now = LocalDate.now().toString()
      val r = if (to < now) rolled.copy(target = rolled.target.copy(heldOn = now)) else rolled
      if (r.source == null) remove(before) else put(r.source)
      put(r.target)
      note(before, "Balance moved to old of $to")
      note(r.target, "Old balance added")
      moves += Moved(before, old, r.source, r.target)
    }
    return moves
  }
  private suspend fun running(date: String, shopId: Long) = day(date).firstOrNull { it.shopId == shopId }
  /** Sends the carried balance of [e] back to the day before it. Undone with [uncarry]. */
  @Transaction open suspend fun carryBack(e: Entry, today: String): Moved? {
    val before = running(e.date, e.shopId) ?: return null
    val prior = running(LocalDate.parse(e.date).minusDays(1).toString(), e.shopId)
    if (before.inSet || prior?.inSet == true) return null
    val r = rollBack(before, prior, today) ?: return null
    if (r.source == null) remove(before) else put(r.source)
    put(r.target)
    note(r.target, "Old balance moved back")
    return Moved(before, prior, r.source, r.target)
  }
  /** Undo of [carry]. A row changed since then is left alone. */
  @Transaction open suspend fun uncarry(moves: List<Moved>) {
    for (m in moves.asReversed()) {
      if (running(m.target.date, m.target.shopId) != m.target || running(m.before.date, m.before.shopId) != m.source) continue
      put(m.before)
      if (m.oldTarget == null) remove(m.target) else put(m.oldTarget)
      note(m.before, "Move undone")
    }
  }
  /** Saves a cleared payment and, for an earlier day, moves its balance to [today]. */
  @Transaction open suspend fun reopen(after: Entry, today: String): List<Moved> {
    save(after)
    return carry(listOf(after), today)
  }
  private suspend fun rows(keys: List<Pair<String, Long>>) =
    keys.distinct().flatMap { (date, shopId) -> allDay(date).filter { it.shopId == shopId } }
  /** [on] is the day whose set list takes them; an entry of that day or later stays on its own.
   *  A shop paid in part leaves what it paid where it is, so only the pending money is set aside. */
  @Transaction open suspend fun setAside(list: List<Entry>, on: String = ""): Change {
    val keys = list.map { it.date to it.shopId }
    val before = rows(keys)
    for (item in list) {
      val all = allDay(item.date).filter { it.shopId == item.shopId }
      val e = all.firstOrNull { it.page == item.page } ?: continue
      val day = if (on > e.date) on else ""
      val parts = splitForSet(e, minOf(all.minOf { it.page }, 0) - 1, day)
      val aside = parts?.second ?: e.copy(inSet = true, setOn = day)
      parts?.let { put(it.first) }
      put(aside); note(aside, "Moved to set list of ${setDay(aside)}")
    }
    return Change(keys, before, rows(keys))
  }
  /** Gives what is pending to a worker. Like [setAside] it leaves the lists and totals, and what was
   *  already paid stays where it is. It always gets a row below page zero, so the shop can be written
   *  again on that day. [on] is the day it was given. */
  @Transaction open suspend fun assign(list: List<Entry>, worker: Worker, on: String): Change {
    val keys = list.map { it.date to it.shopId }
    val before = rows(keys)
    for (item in list) {
      val all = allDay(item.date).filter { it.shopId == item.shopId }
      val e = all.firstOrNull { it.page == item.page } ?: continue
      if (e.inSet || pending(e.due, e.received) == 0L) continue
      val day = if (on > e.date) on else ""
      val page = minOf(all.minOf { it.page }, 0) - 1
      val parts = splitForSet(e, page, day)
      if (parts == null) remove(e) else put(parts.first)
      val given = (parts?.second ?: e.copy(page = page, inSet = true, setOn = day)).copy(workerId = worker.id)
      put(given); note(given, "Moved to worker ${worker.name}")
    }
    return Change(keys, before, rows(keys))
  }
  /** Changes the amounts of one set list or worker entry. */
  @Transaction open suspend fun editAside(entry: Entry, x: AsideEdit) {
    val e = allDay(entry.date).firstOrNull { it.shopId == entry.shopId && it.page == entry.page } ?: return
    if (e.inSet && x != AsideEdit()) write(editAsideEntry(e, x))
  }
  /** Moves a worker's shops to the set list of the day they are already on. */
  @Transaction open suspend fun workerToSet(list: List<Entry>): Change {
    val keys = list.map { it.date to it.shopId }
    val before = rows(keys)
    for (item in list) {
      val e = allDay(item.date).firstOrNull { it.shopId == item.shopId && it.page == item.page } ?: continue
      if (e.workerId == 0L) continue
      val aside = e.copy(workerId = 0)
      put(aside); note(aside, "Moved from worker to set list of ${setDay(aside)}")
    }
    return Change(keys, before, rows(keys))
  }
  /** Hands set list entries to a worker, on the day they are already on. As with [assign], a worker's row
   *  is always below page zero, so the shop can be written again on that day. */
  @Transaction open suspend fun setToWorker(list: List<Entry>, worker: Worker): Change {
    val keys = list.map { it.date to it.shopId }
    val before = rows(keys)
    for (item in list) {
      val all = allDay(item.date).filter { it.shopId == item.shopId }
      val e = all.firstOrNull { it.page == item.page } ?: continue
      if (!e.inSet || e.workerId != 0L) continue
      val page = if (e.page < 0) e.page else minOf(all.minOf { it.page }, 0) - 1
      if (page != e.page) remove(e)
      val given = e.copy(page = page, workerId = worker.id)
      put(given); note(given, "Moved from set list to worker ${worker.name}")
    }
    return Change(keys, before, rows(keys))
  }
  /** Hands one worker's entries to another, on the day they are already on. */
  @Transaction open suspend fun workerToWorker(list: List<Entry>, worker: Worker): Change {
    val keys = list.map { it.date to it.shopId }
    val before = rows(keys)
    for (item in list) {
      val e = allDay(item.date).firstOrNull { it.shopId == item.shopId && it.page == item.page } ?: continue
      if (e.workerId == 0L || e.workerId == worker.id) continue
      val given = e.copy(workerId = worker.id)
      put(given); note(given, "Moved to worker ${worker.name}")
    }
    return Change(keys, before, rows(keys))
  }
  /** Takes entries out of the set list and puts what is pending on [to]. */
  @Transaction open suspend fun unsetTo(list: List<Entry>, to: String): Change {
    val keys = list.flatMap { listOf(it.date to it.shopId, to to it.shopId) }
    val before = rows(keys)
    for (e in list) {
      val back = if (e.page < 0) { remove(e); mergeBack(running(e.date, e.shopId), e) } else e.copy(inSet = false, setOn = "")
      put(back); note(back, if (e.workerId > 0) "Moved back from worker" else "Moved back from set list")
    }
    val moves = carry(list.filter { it.page <= 0 }.map { it.date to it.shopId }.distinct()
      .mapNotNull { running(it.first, it.second) }.sortedBy { it.date }, to)
    return Change(keys, before, rows(keys), moves.size)
  }
  /** Undo of [setAside] and [unsetTo]. Rows changed since then are all left alone. */
  @Transaction open suspend fun undo(change: Change) {
    val now = rows(change.keys)
    if (now.toSet() != change.after.toSet()) return
    now.forEach { remove(it) }
    change.before.forEach { put(it); note(it, "Move undone") }
  }
  /** Money still pending from earlier days moves on to [today] by itself. */
  @Transaction open suspend fun carryPending(today: String) {
    carry(toAsk(allEntries(), today).filter { it.page == 0 }.sortedBy { it.date }, today)
  }
  /** Changes one charge on the latest stored row. A zero never creates a new row. */
  @Transaction open suspend fun setCharge(date: String, shopId: Long, isRent: Boolean, value: Long, expr: String) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && value == 0L) return
    val e = old ?: Entry(date, shopId)
    val new = if (isRent) e.copy(rent = value + e.freight, rentExpr = expr) else e.copy(coolie = value, coolieExpr = expr)
    if (new != old) save(new)
  }
  /** Changes the freight on the latest stored row. A zero never creates a new row. */
  @Transaction open suspend fun setFreight(date: String, shopId: Long, value: Long) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && value == 0L) return
    val e = old ?: Entry(date, shopId)
    val new = withFreight(e, value)
    if (new != e) save(new)
  }
  /** Sets the wallet of one shop on one day. A zero never creates a new row. */
  @Transaction open suspend fun setWallet(date: String, shopId: Long, value: Long) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && value == 0L) return
    val e = old ?: Entry(date, shopId)
    val new = withWallet(e, value)
    if (new != e) save(new)
  }
  /** Changes one old amount. A zero never creates a new row. */
  @Transaction open suspend fun setOld(date: String, shopId: Long, isRent: Boolean, value: Long) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && value == 0L) return
    val e = old ?: Entry(date, shopId)
    val new = if (isRent) e.copy(oldRent = value) else e.copy(oldCoolie = value)
    if (new != e) save(new)
  }
  @Transaction open suspend fun setNote(date: String, shopId: Long, text: String) {
    val old = day(date).firstOrNull { it.shopId == shopId }
    if (old == null && text.isEmpty()) return
    val e = old ?: Entry(date, shopId)
    if (e.note != text) save(e.copy(note = text))
  }
  /** Closes what has been collected into the next settlement. A shop paid in part closes with what it
   *  paid, and its balance stays in To collect. Without [split] only fully paid shops close. */
  @Transaction open suspend fun settle(date: String, split: Boolean = true, amount: Long? = null): Int {
    val all = allEntries()
    val taken = advances(date)
    val closing = closingEntries(all, date, split)
    // not typed, it records the cash it had, or what it was before an undo
    val remembered = allSettlements().firstOrNull { it.date == date && it.page == 0 }
    val handed = amount ?: settleAmount(cashToSettle(closing, taken.filter { it.page == 0 }.sumOf { it.amount }), remembered?.amount ?: 0L)
    removeSettlement(date, 0)
    val page = nextPage(all, date, closing, taken.maxOfOrNull { it.page } ?: 0)
    // the workers' money was paid out of this account, so it closes with it
    taken.filter { it.page == 0 }.forEach { removeAdvance(it); putAdvance(it.copy(page = page)) }
    val (full, part) = closing.partition { it.settled }
    full.forEach {
      remove(it); val e = it.copy(page = page); put(e); note(e, "Settlement $page")
    }
    part.forEach { remove(it) }
    for (e in part.sortedBy { it.date }) {
      val target = running(date, e.shopId)
      // a shop set aside on that day would hide the balance, so it is left as it is
      if (target?.inSet == true) { put(e); continue }
      val r = rollOver(e, target, date)
      val closed = r.source!!.copy(page = page)
      put(closed); put(r.target)
      note(closed, "Settlement $page")
      note(r.target, "Balance left to collect")
    }
    putSettlement(Settlement(date, page, maxOf(0L, handed)))
    return page
  }
  /** Settles every day from [from] up to the day before [today] that was left with fully paid shops.
   *  Days before [from] were handled earlier, so an undone settlement is not closed again. */
  @Transaction open suspend fun settlePast(from: String, today: String) {
    allEntries().filter { it.page == 0 && !it.inSet && it.settled && it.bookDay >= from && it.bookDay < today }
      .map { it.bookDay }.distinct().sorted().forEach { settle(it, split = false) }
  }
  /** Brings a settlement back. A shop already written again stays where it is. */
  @Transaction open suspend fun unsettle(date: String, page: Int) {
    val money = advances(date)
    val all = allEntries()
    val saved = allSettlements()
    // remembered for the next settlement of this day; several undone together add up
    val cash = cashToSettle(all.filter { it.bookDay == date && it.page == page }, money.filter { it.page == page }.sumOf { it.amount })
    val difference = saved.firstOrNull { it.date == date && it.page == page }?.let { typedDifference(it.amount, cash) } ?: 0L
    val before = saved.firstOrNull { it.date == date && it.page == 0 }?.amount ?: 0L
    putSettlement(Settlement(date, 0, (before + difference).coerceIn(-SETTLE_MARGIN, SETTLE_MARGIN)))
    removeSettlement(date, page)
    money.filter { it.page == page }.forEach { a ->
      val open = advances(date).firstOrNull { it.workerId == a.workerId && it.page == 0 }?.amount ?: 0L
      removeAdvance(a); putAdvance(a.copy(page = 0, amount = a.amount + open))
    }
    all.filter { it.bookDay == date && it.page == page }.forEach { part ->
      val rest = running(part.date, part.shopId)
      val e = when {
        rest == null -> part.copy(page = 0)
        part.balance > 0 && !rest.inSet -> joinBack(part, rest, all.any {
          it.date == part.date && it.shopId == part.shopId && it.page in 1 until page })
        else -> return@forEach // written again since, so it stays where it is
      }
      remove(part); put(e); note(e, "Settlement $page undone")
    }
  }
  @Transaction open suspend fun delete(e: Entry) { remove(e); note(e, "Deleted") }
}

@Database(entities = [Shop::class, Entry::class, Log::class, Worker::class, Advance::class, Settlement::class], version = 13, exportSchema = false)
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
    /** A page number joins the key, so a shop can have a second account on a day after a settlement.
     *  SQLite cannot change a key, so the table is copied into a new one. */
    private val addPages = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        val kept = "date, shopId, rent, coolie, received, rentExpr, coolieExpr, receivedExpr, inSet, rentLess, coolieLess, carried, gpay, deposit, depositGpay"
        fun number(name: String) = "$name INTEGER NOT NULL DEFAULT 0"
        db.execSQL("CREATE TABLE EntryNew (date TEXT NOT NULL, shopId INTEGER NOT NULL, rent INTEGER NOT NULL, coolie INTEGER NOT NULL, " +
          "received INTEGER NOT NULL, rentExpr TEXT NOT NULL, coolieExpr TEXT NOT NULL, receivedExpr TEXT NOT NULL, " +
          "${number("inSet")}, ${number("rentLess")}, ${number("coolieLess")}, carried TEXT NOT NULL DEFAULT '', " +
          "${number("gpay")}, ${number("deposit")}, ${number("depositGpay")}, ${number("page")}, ${number("oldRent")}, ${number("oldCoolie")}, " +
          "note TEXT NOT NULL DEFAULT '', PRIMARY KEY(date, shopId, page), " +
          "FOREIGN KEY(shopId) REFERENCES Shop(id) ON UPDATE NO ACTION ON DELETE NO ACTION)")
        db.execSQL("INSERT INTO EntryNew ($kept) SELECT $kept FROM Entry")
        db.execSQL("DROP TABLE Entry")
        db.execSQL("ALTER TABLE EntryNew RENAME TO Entry")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_Entry_shopId ON Entry (shopId)")
      }
    }
    private val addWorkers = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS Worker (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, active INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_Worker_name ON Worker (name)")
        db.execSQL("CREATE TABLE IF NOT EXISTS Advance (date TEXT NOT NULL, workerId INTEGER NOT NULL, amount INTEGER NOT NULL, page INTEGER NOT NULL, PRIMARY KEY(date, workerId, page))")
      }
    }
    private val addSetDay = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) =
        db.execSQL("ALTER TABLE Entry ADD COLUMN setOn TEXT NOT NULL DEFAULT ''")
    }
    /** Adds the payment day. Older entries already paid on the day they were continued to are booked there. */
    private val addPaidDay = object : Migration(8, 9) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Entry ADD COLUMN paidOn TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE Entry SET paidOn = carried WHERE carried > date AND carried <= date('now', 'localtime') AND received > 0 AND page = 0")
      }
    }
    private val addOldDays = object : Migration(9, 10) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Entry ADD COLUMN oldParts TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Entry ADD COLUMN heldOn TEXT NOT NULL DEFAULT ''")
      }
    }
    private val addBalance = object : Migration(10, 11) {
      override fun migrate(db: SupportSQLiteDatabase) =
        db.execSQL("ALTER TABLE Entry ADD COLUMN balance INTEGER NOT NULL DEFAULT 0")
    }
    private val addFreight = object : Migration(11, 12) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Entry ADD COLUMN freight INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE Entry ADD COLUMN freightLess INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS Settlement (date TEXT NOT NULL, page INTEGER NOT NULL, amount INTEGER NOT NULL, PRIMARY KEY(date, page))")
      }
    }
    private val addWorkerList = object : Migration(12, 13) {
      override fun migrate(db: SupportSQLiteDatabase) =
        db.execSQL("ALTER TABLE Entry ADD COLUMN workerId INTEGER NOT NULL DEFAULT 0")
    }
    @Volatile private var db: Db? = null
    fun get(c: Context) = db ?: synchronized(this) {
      db ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "shop.db").addMigrations(addSet, addLess, addGpay, walletIsDue, addPages, addWorkers, addSetDay, addPaidDay, addOldDays, addBalance, addFreight, addWorkerList).build().also { db = it }
    }
  }
}

fun totals(list: List<Entry>) = list.fold(Totals()) { a, e ->
  Totals(a.rent + e.netRent, a.coolie + e.netCoolie, a.received + e.money,
    a.pending + pending(e.due, e.received), a.wallet + e.walletAmount, a.less + e.less, a.gpay + e.gpayMoney, a.walletDue + e.deposit, a.old + e.old,
    a.earned + e.paidWallet, a.earnedGpay + e.paidWalletGpay, freight = a.freight + e.netFreight)
}
