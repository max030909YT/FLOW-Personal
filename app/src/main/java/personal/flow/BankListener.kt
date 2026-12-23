package personal.flow

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class Parsed(val title: String, val amount: Long, val kind: String, val review: Boolean)
fun parseNotification(text: String): Parsed? {
    val match = Regex("""(\d[\d \u00a0]*[,.]?\d{0,2})\s*(?:₽|руб\.?|RUB)(?![A-Za-zА-Яа-я])""", RegexOption.IGNORE_CASE).find(text) ?: return null
    val amount = minor(match.groupValues[1]) ?: return null
    if(amount <= 0) return null
    val lower = text.lowercase()
    val kind = when {
        "возврат" in lower -> "REFUND"
        "отмен" in lower -> "CANCEL"
        "удерж" in lower || "холд" in lower -> "HOLD"
        "поступлен" in lower || "зачислен" in lower || "пополнение" in lower -> "IN"
        "покупка" in lower || "оплата" in lower || "списание" in lower -> "OUT"
        else -> "UNKNOWN"
    }
    return Parsed(text.take(160),amount,kind,kind == "UNKNOWN" || kind == "HOLD" || kind == "CANCEL")
}
class BankListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val bank = when {
            sbn.packageName.contains("tinkoff",true) -> banks[0]
            sbn.packageName.contains("sberbank",true) -> banks[1]
            sbn.packageName.contains("alfabank",true) -> banks[2]
            else -> return
        }
        val extras = sbn.notification.extras
        val text = listOfNotNull(extras.getCharSequence("android.title"),extras.getCharSequence("android.text"),
            extras.getCharSequence("android.bigText")).distinct().joinToString(" ")
        val parsed = parseNotification(text) ?: return
        val store = Store.get(this)
        store.update { d ->
            val account = d.accounts.firstOrNull { it.name == bank } ?: return@update d
            if(d.currency != "RUB") return@update d
            val source = sbn.key + "|" + text
            if(d.entries.any { it.source == source }) return@update d
            val duplicate = d.entries.any { it.account == account.id && it.amount == parsed.amount &&
                it.kind == parsed.kind && kotlin.math.abs(it.date - sbn.postTime) < 60_000 && it.title == parsed.title }
            val entry = Entry(account=account.id,title=parsed.title,amount=parsed.amount,kind=parsed.kind,
                category=classify(text,d.rules),date=sbn.postTime,review=parsed.review || duplicate,source=source,hidden=duplicate)
            d.copy(entries=d.entries + entry)
        }
    }
}
