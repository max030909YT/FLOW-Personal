package personal.flow

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.temporal.ChronoUnit

internal fun periodReport(d:FlowData,start:LocalDate,end:LocalDate,zone:ZoneId=ZoneId.systemDefault()):PeriodTotals {
    val from=start.atStartOfDay(zone).toInstant().toEpochMilli()
    val exclusiveEnd=end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return PeriodTotals(d.entries.filter { !it.hidden && it.date in from until exclusiveEnd &&
        it.kind in setOf("IN","OUT","HOLD","REFUND") })
}
internal class Cushion(d:FlowData,today:LocalDate,zone:ZoneId=ZoneId.systemDefault()) {
    private val start=today.withDayOfMonth(1)
    private val prior=periodReport(d,start.minusMonths(3),start.minusDays(1),zone)
    val months=prior.entries.filter { it.kind=="OUT" || it.kind=="HOLD" }.map { YearMonth.from(it.day(zone)) }.distinct().size
    val average=prior.expense.coerceAtLeast(0)/months.coerceAtLeast(1)
    val funded=minOf(reserved(d),total(d).coerceAtLeast(0))
    val gap=(average*3-funded).coerceAtLeast(0)
    val coverage=if(average>0) funded.toDouble()/average else null
}
@Composable internal fun ReserveCard(d:FlowData) {
    val today=LocalDate.now()
    val c=remember(d,today) { Cushion(d,today) }
    ChartGlass(d) {
        Label("ФИНАНСОВАЯ ПОДУШКА")
        Text(display(d,c.funded),fontSize=28.sp)
        if(c.funded<reserved(d)) Label("На счетах меньше запланированного резерва")
        if(c.coverage==null) Label("Для оценки нужны расходы за прошлые месяцы")
        else if(!d.hideAmounts) {
            Heading("%.1f мес. без поступлений".format(c.coverage))
            Label("Средние расходы за "+c.months+" мес. с операциями из трёх последних завершённых")
            Text(display(d,c.average)+" в месяц")
            Text(if(c.gap==0L) "Резерв покрывает три месяца" else "До трёх месяцев  "+display(d,c.gap))
        }
        Label("Размер резерва меняется в профиле")
    }
}
@Composable internal fun InsightCard(d:FlowData) {
    val today=LocalDate.now()
    var start by remember { mutableStateOf(today.minusDays(6)) }
    var end by remember { mutableStateOf(today) }
    var custom by remember { mutableStateOf(false) }
    var priorFrom by remember { mutableStateOf<LocalDate?>(null) }
    var priorTo by remember { mutableStateOf<LocalDate?>(null) }
    fun date(x:LocalDate)=dateText(x.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    val days=ChronoUnit.DAYS.between(start,end)+1
    val report=remember(d.entries,start,end) { periodReport(d,start,end) }
    val previousStart=priorFrom ?: start.minusDays(days)
    val previousEnd=priorTo ?: start.minusDays(1)
    val prev=remember(d.entries,previousStart,previousEnd) { periodReport(d,previousStart,previousEnd) }
    val sellers=remember(report) { report.entries.filter { it.kind=="OUT" }.groupBy { merchantName(it.title).ifBlank { "Без названия" } }
        .map { (name,list) -> name to list.sumOf { it.amount } }.sortedByDescending { it.second }.take(5) }
    CardBox {
        Heading("Отчёт за период")
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick={ start=today.minusDays(6);end=today;priorFrom=null;priorTo=null }) { Text("7 дней") }
            TextButton(onClick={ start=today.withDayOfMonth(1);end=today;priorFrom=null;priorTo=null }) { Text("Месяц") }
            TextButton(onClick={custom=true}) { Text("Выбрать даты") }
        }
        Label(date(start)+" — "+date(end))
        Text("Доходы  "+display(d,report.income))
        Text("Расходы  "+display(d,report.expense))
        Label("Сравнение с "+date(previousStart)+" — "+date(previousEnd))
        if(prev.entries.isEmpty()) Label("Нет операций для сравнения")
        else {
            Text("Изменение расходов  "+display(d,report.expense-prev.expense))
            Text("Изменение доходов  "+display(d,report.income-prev.income))
        }
        if(sellers.isNotEmpty() && !d.hideAmounts) {
            Heading("Где вы тратите больше")
            sellers.forEach { (name,value) ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1f),maxLines=1)
                    Text(display(d,value))
                }
            }
        }
        val frequent=remember(report) { report.entries.filter { it.kind=="OUT" }.groupBy { it.day(ZoneId.systemDefault()).dayOfWeek }
            .maxByOrNull { it.value.size } }
        if(frequent!=null && frequent.value.size>=3 && !d.hideAmounts)
            Label("Больше всего покупок · "+frequent.key.getDisplayName(java.time.format.TextStyle.FULL,java.util.Locale.forLanguageTag("ru")))
    }
    if(custom) FormSheet(d,Form("Период отчёта",listOf(Field("С",date(start)),Field("По",date(end)),
        Field("Сравнить с · начало",priorFrom?.let(::date).orEmpty()),
        Field("Сравнить с · конец",priorTo?.let(::date).orEmpty()))) { v ->
        fun parse(s:String)=dateValue(s)?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        val a=parse(v[0]);val b=parse(v[1])
        val c=parse(v[2]);val last=parse(v[3])
        val manual=v[2].isNotBlank() || v[3].isNotBlank()
        if(a==null || b==null || a>b || b>today || a.year<1900 ||
            manual && (c==null || last==null || c>last || last>today || c.year<1900)) "Проверьте даты в формате дд.мм.гггг"
        else {start=a;end=b;priorFrom=c;priorTo=last;null}
    }) { custom=false }
}

internal fun reportSuffix(d:FlowData,day:LocalDate,zone:ZoneId):String {
    if(d.hideAmounts) return ""
    val monthly=day.dayOfMonth==1
    if(!monthly && day.dayOfWeek!=DayOfWeek.MONDAY) return ""
    val from=if(monthly) day.minusMonths(1) else day.minusDays(7)
    val period=periodReport(d,from,day.minusDays(1),zone)
    if(period.entries.isEmpty()) return ""
    return (if(monthly) " За прошлый месяц" else " За прошлую неделю")+
        " поступило "+display(d,period.income)+", расходы "+display(d,period.expense)+"."
}
