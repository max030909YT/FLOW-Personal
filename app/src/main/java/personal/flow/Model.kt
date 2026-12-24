package personal.flow

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

val banks = listOf("Т-Банк", "Сбербанк", "Альфа-Банк", "ВТБ", "Газпромбанк", "Райффайзенбанк")
val defaults = listOf("Продукты", "Транспорт", "Развлечения", "Покупки", "Подписки", "Рестораны и кафе", "Здоровье", "Образование", "Жильё", "Переводы", "Прочее")
fun uid() = UUID.randomUUID().toString()
fun minor(s: String): Long? = try {
    BigDecimal(s.trim().replace(" ", "").replace("\u00a0", "").replace(',', '.')).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
} catch (_: Exception) { null }
fun money(n: Long, currency: String): String {
    val f = NumberFormat.getNumberInstance(Locale.forLanguageTag("ru-RU"))
    f.minimumFractionDigits = if (n % 100 == 0L) 0 else 2
    f.maximumFractionDigits = 2
    return f.format(BigDecimal.valueOf(n, 2)) + " " + when(currency) { "RUB" -> "₽"; "USD" -> "$"; "EUR" -> "€"; "UAH" -> "₴"; else -> currency }
}
fun inputMoney(n: Long) = BigDecimal.valueOf(n, 2).stripTrailingZeros().toPlainString()
data class Account(val id: String = uid(), val name: String, val opening: Long)
data class Entry(val id: String = uid(), val account: String, val title: String, val amount: Long,
    val kind: String, val category: String = "Прочее", val date: Long = System.currentTimeMillis(),
    val review: Boolean = false, val source: String = "", val to: String = "", val hidden: Boolean = false, val pairedSource:String = "",
    val confirmed:Long? = null, val originals:List<Entry> = emptyList(), val splitId:String = "", val reported:Long? = null)
data class Budget(val id: String = uid(), val category: String, val limit: Long, val rollFrom: String = "", val carry: Long = 0)
data class Goal(val id: String = uid(), val name: String, val target: Long, val saved: Long = 0, val due: Long = 0, val percent:Int=0, val priority:Int=2, val credits:Map<String,Long> = emptyMap())
data class Recurring(val id: String = uid(), val name: String, val amount: Long, val next: Long, val income: Boolean = false, val paused: Boolean = false,
    val cadence:Cadence=Cadence.ONCE, val anchorDay:Long?=null, val endDay:Long?=null, val excluded:Set<Long> = emptySet())
data class FlowData(val name: String = "", val age: Int = 0, val currency: String = "RUB",
    val accounts: List<Account> = emptyList(), val entries: List<Entry> = emptyList(),
    val budgets: List<Budget> = emptyList(), val goals: List<Goal> = emptyList(),
    val recurring: List<Recurring> = emptyList(), val reserve: Long = 0,
    val reservePercent: Boolean = false, val categories: List<String> = defaults,
    val light: Boolean = false, val compact: Boolean = false, val hideAmounts: Boolean = false,
    val mainAccount: String = "", val rules: Map<String,String> = emptyMap(), val glass: GlassSettings = GlassSettings())

fun delta(e: Entry, account: String): Long {
    if (e.hidden || e.kind == "CANCEL") return 0
    if (e.kind == "TRANSFER") return (if (e.to == account) e.amount else 0L) - (if (e.account == account) e.amount else 0L)
    if (e.account != account) return 0
    return when (e.kind) { "ADJUST" -> e.amount; "IN", "REFUND" -> e.amount; "OUT", "HOLD" -> -e.amount; else -> 0 }
}
fun balance(a: Account, entries: List<Entry>) = a.opening + entries.sumOf { delta(it, a.id) }
fun total(d: FlowData) = d.accounts.sumOf { balance(it, d.entries) }
fun reserved(d: FlowData) = if (d.reservePercent) share(total(d).coerceAtLeast(0),d.reserve.coerceIn(0,100).toInt()) else d.reserve
fun classify(title: String, rules: Map<String,String>): String {
    rules.entries.filter { it.key.isNotBlank() && title.contains(it.key, ignoreCase = true) }.maxByOrNull { it.key.length }?.let { return it.value }
    val t = title.lowercase()
    merchants.firstOrNull { m -> m.tokens.any { it in t } }?.let { return it.category }
    return when {
        listOf("яндекс плюс", "yandex plus", "подписка", "spotify").any { it in t } -> "Подписки"
        listOf("wildberries", "вайлдберриз", "озон", "ozon", "lamoda").any { it in t } -> "Покупки"
        listOf("кинотеатр", "cinema", "боулинг").any { it in t } -> "Развлечения"
        listOf("жкх", "квартплата", "электроэнергия").any { it in t } -> "Жильё"
        listOf("репетитор", "skillbox", "учебный центр").any { it in t } -> "Образование"
        listOf("пятёр", "пятер", "магнит", "вкусвилл", "продукт", "lenta", "перекр").any { it in t } -> "Продукты"
        listOf("такси", "метро", "uber", "транспорт").any { it in t } -> "Транспорт"
        listOf("кафе", "кофе", "ресторан", "coffee").any { it in t } -> "Рестораны и кафе"
        listOf("аптек", "клиник").any { it in t } -> "Здоровье"
        else -> "Прочее"
    }
}
private fun obj(vararg pairs: Pair<String,Any>) = JSONObject().apply { pairs.forEach { put(it.first,it.second) } }
private fun <T> arr(items: List<T>, f: (T)->JSONObject) = JSONArray().apply { items.forEach { put(f(it)) } }
private fun <T> JSONObject.list(key: String, f: (JSONObject)->T): List<T> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).map { f(a.getJSONObject(it)) }
}
private fun entryJson(it:Entry):JSONObject = obj("id" to it.id,"account" to it.account,"title" to it.title,"amount" to it.amount,
        "kind" to it.kind,"category" to it.category,"date" to it.date,"review" to it.review,"source" to it.source,"to" to it.to,"hidden" to it.hidden,"pairedSource" to it.pairedSource,
        "confirmed" to (it.confirmed ?: JSONObject.NULL), "reported" to (it.reported ?: JSONObject.NULL),
        "splitId" to it.splitId, "originals" to arr(it.originals,::entryJson))
private fun readEntry(it:JSONObject, nested:Boolean=false):Entry = Entry(it.getString("id"),it.getString("account"),it.getString("title"),it.getLong("amount"),
            it.getString("kind"),it.optString("category","Прочее"),it.getLong("date"),it.optBoolean("review"),
            it.optString("source"),it.optString("to"),it.optBoolean("hidden"),it.optString("pairedSource"),
            it.optLong("confirmed").takeUnless { _ -> it.isNull("confirmed") },
            if(nested) emptyList() else it.list("originals") { original -> readEntry(original,true) },
            it.optString("splitId"),it.optLong("reported").takeUnless { _ -> it.isNull("reported") })
fun encode(d: FlowData): String = obj(
    "name" to d.name, "age" to d.age, "currency" to d.currency, "reserve" to d.reserve,
    "percent" to d.reservePercent, "light" to d.light, "compact" to d.compact, "hide" to d.hideAmounts,
    "main" to d.mainAccount, "categories" to JSONArray(d.categories), "rules" to JSONObject(d.rules), "glass" to d.glass.json(),
    "accounts" to arr(d.accounts) { obj("id" to it.id,"name" to it.name,"opening" to it.opening) },
    "entries" to arr(d.entries) { entryJson(it) },
    "budgets" to arr(d.budgets) { obj("id" to it.id,"category" to it.category,"limit" to it.limit,"rollFrom" to it.rollFrom,"carry" to it.carry) },
    "goals" to arr(d.goals) { obj("id" to it.id,"name" to it.name,"target" to it.target,"saved" to it.saved,"due" to it.due,"percent" to it.percent,"priority" to it.priority,"credits" to JSONObject(it.credits)) },
    "recurring" to arr(d.recurring) { obj("id" to it.id,"name" to it.name,"amount" to it.amount,"next" to it.next,"income" to it.income,"paused" to it.paused,
        "cadence" to it.cadence.name,"anchorDay" to (it.anchorDay ?: JSONObject.NULL),
        "endDay" to (it.endDay ?: JSONObject.NULL),"excluded" to JSONArray(it.excluded.toList())) }
).toString()
fun decode(s: String): FlowData {
    val j = JSONObject(s)
    val cats = j.optJSONArray("categories")
    val rules = j.optJSONObject("rules") ?: JSONObject()
    return FlowData(j.optString("name"),j.optInt("age"),j.optString("currency","RUB"),
        j.list("accounts") { Account(it.getString("id"),it.getString("name"),it.getLong("opening")) },
        j.list("entries") { readEntry(it) }.filterNot {
                it.kind=="UNKNOWN" && it.review && it.source.isNotBlank() && it.title.contains("Перенесите номер",true) && it.title.contains("в месяц",true)
            },
        j.list("budgets") { Budget(it.getString("id"),it.getString("category"),it.getLong("limit"),it.optString("rollFrom"),it.optLong("carry")) },
        j.list("goals") { Goal(it.getString("id"),it.getString("name"),it.getLong("target"),it.optLong("saved"),it.optLong("due"),it.optInt("percent"),it.optInt("priority",2),it.optJSONObject("credits")?.let { c -> c.keys().asSequence().associateWith { key -> c.getLong(key) } }.orEmpty()) },
        j.list("recurring") { Recurring(it.getString("id"),it.getString("name"),it.getLong("amount"),it.getLong("next"),it.optBoolean("income"),it.optBoolean("paused"),
            Cadence.valueOf(it.optString("cadence","ONCE")),if(it.isNull("anchorDay")) null else it.getLong("anchorDay"),
            if(it.isNull("endDay")) null else it.getLong("endDay"),
            it.optJSONArray("excluded")?.let { a -> (0 until a.length()).map { i -> a.getLong(i) }.toSet() }.orEmpty()) },
        j.optLong("reserve"),j.optBoolean("percent"),
        if(cats == null) defaults else (0 until cats.length()).map { cats.getString(it) },
        j.optBoolean("light"),j.optBoolean("compact"),j.optBoolean("hide"),j.optString("main"),
        rules.keys().asSequence().associateWith { rules.getString(it) },GlassSettings.read(j.optJSONObject("glass"),j.optBoolean("simpleGlass")))
}
class Store private constructor(context: Context): SQLiteOpenHelper(context.applicationContext,"flow.db",null,1) {
    private val app = context.applicationContext
    var data by mutableStateOf(FlowData())
        private set
    init {
        val raw=readPayload()
        if(raw!=null) {
            if(raw.startsWith("F1:")) data=decode(Vault.decrypt(raw))
            else {
                val legacy=decode(raw)
                val sealed=Vault.encrypt(raw)
                check(Vault.decrypt(sealed)==raw)
                writableDatabase.rawQuery("PRAGMA secure_delete=ON",null).use { it.moveToFirst() }
                write(sealed)
                data=legacy
            }
        }
    }
    // A single encrypted history can exceed Android's cursor window.
    private fun readPayload():String? {
        val db=readableDatabase
        val length=db.rawQuery("SELECT length(payload) FROM state WHERE id=1",null).use {
            if(!it.moveToFirst()) return null
            it.getInt(0)
        }
        val step=256*1024
        return buildString(length) {
            for(offset in 1..length step step) {
                db.rawQuery("SELECT substr(payload,?,?) FROM state WHERE id=1",
                    arrayOf(offset.toString(),step.toString())).use {
                    check(it.moveToFirst())
                    append(it.getString(0))
                }
            }
        }
    }
    private fun write(payload:String) {
        val v=ContentValues().apply { put("id",1); put("payload",payload) }
        check(writableDatabase.insertWithOnConflict("state",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1L)
    }
    @Synchronized fun restore(snapshot:FlowData) {
        write(Vault.encrypt(encode(snapshot)))
        data=snapshot
        runCatching { FlowWidget.visibility(app,false) }
        runCatching { PaymentReminder.schedule(app,snapshot) }
    }
    override fun onCreate(db: SQLiteDatabase) { db.execSQL("CREATE TABLE state (id INTEGER PRIMARY KEY, payload TEXT NOT NULL)") }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { error("Unsupported database version") }
    @Synchronized fun update(f: (FlowData)->FlowData) {
        val current = if(data.budgets.none { it.rollFrom.isNotEmpty() }) data
            else data.copy(budgets=MonthlyPlan(data).limits.map { it.budget })
        val next = allocate(current,f(current))
        if(next==data) return
        write(Vault.encrypt(encode(next)))
        val reschedule = next.recurring != data.recurring
        data = next
        if(widgetsChanged(current,next)) runCatching { FlowWidget.refresh(app) }
        if(reschedule) runCatching { PaymentReminder.schedule(app,next) }
        if(next.budgets.isNotEmpty()) runCatching { notifyLimits(app,next,MonthlyPlan(next)) }
    }
    companion object {
        @Volatile private var instance: Store? = null
        fun get(c: Context): Store = instance ?: synchronized(this) { instance ?: Store(c).also { instance = it } }
    }
}

