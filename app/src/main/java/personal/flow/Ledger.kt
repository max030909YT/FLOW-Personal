package personal.flow

import java.time.*

internal data class Merchant(val name:String,val category:String,val tokens:List<String>)
internal val merchants=listOf(
    Merchant("Пятёрочка","Продукты",listOf("пятёр","пятероч","pyateroch","pyatyoro")),
    Merchant("ВкусВилл","Продукты",listOf("вкусвилл","vkusvill")),
    Merchant("Магнит","Продукты",listOf("магнит","magnit")),
    Merchant("Перекрёсток","Продукты",listOf("перекр","perekrestok")),
    Merchant("Ozon","Покупки",listOf("ozon","озон")),
    Merchant("Wildberries","Покупки",listOf("wildberries","вайлдберриз")),
    Merchant("Яндекс Go","Транспорт",listOf("yandex go","яндекс go","yandex taxi","яндекс такси")),
    Merchant("Яндекс Плюс","Подписки",listOf("yandex plus","яндекс плюс")),
    Merchant("Лента","Продукты",listOf("lenta","гипер лента")),
    Merchant("Аптека","Здоровье",listOf("apteka","аптека"))
)
private val noise=Regex("""(?iu)\b(?:покупка|оплата|списание|списано|карт[аеы]|по|в|руб|rub|rur|₽|р)\b|[\d*.,:₽•+−/]+""")
private val tail=Regex("""(?iu)\b(?:баланс|доступно|остаток|комиссия)\b.*""")
private val spaces=Regex("""\s+""")
internal fun merchantName(title:String):String {
    val clean=title.substringBefore('\n').replace(tail,"").trim()
    merchants.firstOrNull { m -> m.tokens.any { clean.contains(it,true) } }?.let { return it.name }
    return clean.replace(noise," ").replace(spaces," ").trim().take(48)
}
internal fun learnedRule(title:String):String? {
    val key=merchantName(title)
    return key.takeIf { it.length>=3 && title.contains(it,true) }
        ?: merchants.find { it.name==key }?.tokens?.find { title.contains(it,true) }
}
internal fun FlowData.reconcile(id:String,value:Long,time:Long=System.currentTimeMillis()):FlowData {
    val a=accounts.singleOrNull { it.id==id } ?: return this
    val current=balance(a,entries.filter { it.date<=time })
    val correction=Math.subtractExact(value,current)
    return copy(entries=entries+Entry(account=id,kind="ADJUST",amount=correction,title="Сверка баланса",
        category="Корректировка",date=time,confirmed=value))
}
internal fun FlowData.pair(first:Entry,second:Entry):FlowData {
    if(first !in entries || second !in entries || first.id==second.id || first.account==second.account ||
        first.amount!=second.amount || first.amount<=0 || setOf(first.kind,second.kind)!=setOf("IN","OUT") ||
        listOf(first,second).any { it.hidden || it.splitId.isNotBlank() || it.originals.isNotEmpty() }) return this
    val out=if(first.kind=="OUT") first else second
    val into=if(out==first) second else first
    val merged=out.copy(to=into.account,kind="TRANSFER",category="Переводы",review=false,
        pairedSource=into.source,originals=listOf(out,into),reported=null)
    return copy(entries=entries.filterNot { it.id==into.id }.map { if(it.id==out.id) merged else it })
}
internal fun FlowData.undo(e:Entry):FlowData {
    if(e !in entries || e.originals.isEmpty()) return this
    val keep=entries.filterNot { it.id==e.id || e.splitId.isNotBlank() && it.splitId==e.splitId }
    if(keep.any { x -> e.originals.any { it.id==x.id } }) return this
    return copy(entries=keep+e.originals)
}
internal fun FlowData.split(e:Entry,part:Long,category:String):FlowData {
    if(e !in entries || e.kind!="OUT" || e.hidden || e.splitId.isNotEmpty() || e.originals.isNotEmpty() ||
        part<=0 || part>=e.amount || category==e.category || category !in categories) return this
    val first=e.copy(amount=e.amount-part,splitId=e.id,originals=listOf(e),review=false)
    val second=e.copy(id=uid(),amount=part,category=category,source="",splitId=e.id,reported=null,review=false)
    return copy(entries=entries.flatMap { if(it.id==e.id) listOf(first,second) else listOf(it) })
}
internal fun FlowData.matches(e:Entry):List<Entry> {
    if(e.kind !in listOf("IN","OUT") || e.splitId.isNotEmpty() || e.hidden) return emptyList()
    return entries.filter { it.account!=e.account && it.amount==e.amount && !it.hidden && it.splitId.isBlank() &&
        it.kind==(if(e.kind=="IN") "OUT" else "IN") && kotlin.math.abs(it.date-e.date)<=86_400_000 }
        .sortedBy { kotlin.math.abs(it.date-e.date) }
}
internal data class Checkpoint(val time:Long,val amount:Long,val difference:Long,val manual:Boolean)
internal fun FlowData.checkpoint(a:Account):Checkpoint? {
    val latest=entries.asReversed().filter { !it.hidden && it.account==a.id && (it.confirmed!=null || it.reported!=null) }.maxByOrNull { it.date }
        ?: return null
    val value=latest.confirmed ?: latest.reported ?: return null
    val at=balance(a,entries.filter { it.date<=latest.date })
    return Checkpoint(latest.date,value,at-value,latest.confirmed!=null)
}

internal fun FlowData.releaseHold(e:Entry,paid:Boolean):FlowData {
    if(e.kind!="HOLD" || e.hidden || e !in entries) return this
    return copy(entries=entries.map {
        if(it==e) it.copy(kind=if(paid) "OUT" else "CANCEL",review=false) else it
    })
}
