package personal.flow

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class Parsed(val title: String, val amount: Long, val kind: String, val review: Boolean)
private val rub=Regex("""(?<!\d)(\d+(?:[ \u00a0\u202f]\d{3})*(?:[,.]\d{1,2})?)\s*(?:₽|руб(?:лей|ля|ль)?\.?|rub|р\.)(?![a-zа-я])""")
private val promo=Regex("""\b(?:до \d[\d ]* ?₽ за|за первую покупку|за перевод|сделайте|пригласите|успейте|выгодный перевод|кешбэк до|кэшбэк до|без комиссии до|подтвердите|запрос на перевод|перенесите|оформите|подключите|получите|переведите|пополните|оплатите|купите|потратьте|совершите|выиграйте|предлагаем|предложение|реклама|акция|скидка|промокод|одобрен[а-я]*|доступен кредит|кредитный лимит|вернём|вернем|можете получить|при покупке|при оплате|за покупки от|в месяц|будет списано|предстоящ[а-я]*|не выполнен|не прошла|отклон[её]н[а-я]*|код подтверждения)\b""")
private val outgoing=Regex("""\b(?:вы перевели|вы отправили|перевели (?:себе|на|в)|перевод по сбп выполнен|перевод (?:выполнен|отправлен|успешен|на|в|себе|получателю)|исходящий перевод|отправлено|списано|списали|списание|покупка|оплата|оплачено)\b""")
private val incoming=Regex("""\b(?:вам перевели|вам отправили|входящий перевод|перевод от|получен перевод|получили перевод|поступил[аои]?|поступление|зачислен[аоы]?|зачисление|пополнение|пополнили)\b""")
private val movement=Regex("""\b(?:перевод|перевели|перевёл|перевел|сбп)\b""")
private val own=Regex("""\b(?:себе|от себя|между своими счетами|со своего сч[её]та|на свой сч[её]т|своих средств)\b""")
private fun normalized(text:String)=text.lowercase().replace('\u202f',' ').replace('\u00a0',' ').replace(Regex("""\s+""")," ")
fun parseNotification(text: String): Parsed? {
    val lower=normalized(text)
    if(promo.containsMatchIn(lower)) return null
    val match=rub.findAll(lower).firstOrNull {
        !Regex("""(?:баланс|остаток|доступно|лимит|комиссия)[:\s]*$""").containsMatchIn(lower.take(it.range.first))
    } ?: return null
    val amount=minor(match.groupValues[1])?.takeIf { it>0 } ?: return null
    val transfer=movement.containsMatchIn(lower)
    val sign=lower.take(match.range.first).trimEnd().lastOrNull()
    val kind=when {
        "возврат" in lower -> "REFUND"
        "отмен" in lower -> "CANCEL"
        "удерж" in lower || "холд" in lower -> "HOLD"
        transfer && sign in listOf('-','−','–') -> "OUT"
        transfer && sign=='+' -> "IN"
        incoming.containsMatchIn(lower) -> "IN"
        outgoing.containsMatchIn(lower) -> "OUT"
        transfer && Regex("""\bперевод\b.{0,45}\sв (?:т[ -]?банк|альфа[ -]?банк|сбер)\b""").containsMatchIn(lower) -> "OUT"
        transfer -> "UNKNOWN"
        else -> return null
    }
    return Parsed(text.take(160),amount,kind,kind !in listOf("IN","OUT","REFUND"))
}

private val names=listOf(Regex("""\b(?:т[ -]?банк\w*|тинькофф)\b"""),Regex("""\bсбер(?:банк)?[а-я]*\b"""),Regex("""\bальфа[ -]?банк[а-я]*\b"""))
private fun peer(d:FlowData,account:String,text:String)=d.accounts.singleOrNull {
    val i=banks.indexOf(it.name)
    it.id!=account && i>=0 && names[i].containsMatchIn(text)
}

// A matching amount alone cannot establish ownership.
internal fun recordSignal(d:FlowData,e:Entry):FlowData {
    val t=normalized(e.title)
    val other=peer(d,e.account,t)
    val self=own.containsMatchIn(t)
    val isMove=movement.containsMatchIn(t) || self || "пополнение" in t
    if((!isMove && e.kind!="IN") || e.kind !in listOf("IN","OUT","UNKNOWN")) return d.copy(entries=d.entries+e)
    val candidates=d.entries.filter { x ->
        !x.hidden && x.source.isNotBlank() && x.amount==e.amount &&
        kotlin.math.abs(x.date-e.date)<=120000 && x.kind in listOf("IN","OUT","UNKNOWN","TRANSFER") &&
        (if(x.kind=="TRANSFER") x.pairedSource.isEmpty() && e.account in listOf(x.account,x.to)
         else x.account!=e.account && x.kind!=e.kind && (other==null || other.id==x.account))
    }
    val x=candidates.singleOrNull()
    if(x!=null) {
        val prev=normalized(x.title)
        val linked=peer(d,x.account,prev)?.id==e.account
        val both=other?.id==x.account && linked
        val evidence=self || own.containsMatchIn(prev) || both
        val previousMove=movement.containsMatchIn(prev) || own.containsMatchIn(prev) || "пополнение" in prev || x.kind=="IN"
        if(x.kind=="TRANSFER" && evidence && (e.kind=="IN" && x.to==e.account || e.kind=="OUT" && x.account==e.account)) {
            return d.copy(entries=d.entries.map { if(it.id==x.id) x.copy(pairedSource=e.source) else it })
        }
        if(x.kind!="TRANSFER" && previousMove && evidence && (peer(d,x.account,prev)==null || linked)) {
            val from=if(e.kind=="OUT" || x.kind=="IN") e.account else x.account
            val to=if(from==x.account) e.account else x.account
            val merged=x.copy(account=from,to=to,kind="TRANSFER",category="Переводы",review=false,pairedSource=e.source)
            return d.copy(entries=d.entries.map { if(it.id==x.id) merged else it })
        }
    }
    if(self && other!=null && candidates.isEmpty() && e.kind!="UNKNOWN") {
        val out=e.kind=="OUT"
        return d.copy(entries=d.entries+e.copy(account=if(out)e.account else other.id,
            to=if(out)other.id else e.account,kind="TRANSFER",category="Переводы"))
    }
    return d.copy(entries=d.entries+e.copy(review=e.review || self || candidates.isNotEmpty()))
}
class BankListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val bank = when {
            sbn.packageName.contains("tinkoff",true) -> banks[0]
            sbn.packageName.contains("sberbank",true) -> banks[1]
            sbn.packageName.contains("alfabank",true) -> banks[2]
            else -> return
        }
        if(sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = sbn.notification.extras
        val text = listOfNotNull(extras.getCharSequence("android.title"),extras.getCharSequence("android.text"),
            extras.getCharSequence("android.bigText")).distinct().joinToString(" ")
        val parsed = parseNotification(text) ?: return
        val store = Store.get(this)
        store.update { d ->
            val account = d.accounts.firstOrNull { it.name == bank } ?: return@update d
            if(d.currency != "RUB") return@update d
            val source = sbn.key + "|" + text
            if(d.entries.any { (it.source == source || it.pairedSource == source) && kotlin.math.abs(it.date-sbn.postTime)<300000 }) return@update d
            val repeatedPair=d.entries.any { it.kind=="TRANSFER" && it.amount==parsed.amount &&
                account.id in listOf(it.account,it.to) && kotlin.math.abs(it.date-sbn.postTime)<120000 &&
                (it.source.endsWith("|"+text) || it.pairedSource.endsWith("|"+text)) }
            val duplicate = repeatedPair || d.entries.any { it.account == account.id && it.amount == parsed.amount &&
                it.kind == parsed.kind && kotlin.math.abs(it.date - sbn.postTime) < 60_000 && it.title == parsed.title }
            val entry = Entry(account=account.id,title=parsed.title,amount=parsed.amount,kind=parsed.kind,
                category=classify(text,d.rules),date=sbn.postTime,review=parsed.review || duplicate,source=source,hidden=duplicate)
            if(duplicate) d.copy(entries=d.entries+entry) else recordSignal(d,entry)
        }
    }
}


