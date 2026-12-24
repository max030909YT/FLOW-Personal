package personal.flow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable internal fun ExpenseCalendar(d: FlowData, stats: Spending?, today: LocalDate) {
    var selected by remember(today) { mutableStateOf(today) }
    val month = YearMonth.from(selected)
    val zone=ZoneId.systemDefault()
    val payments=remember(d.recurring,month,zone,stats==null) {
        if(stats==null) d.calendar(month.atDay(1),month.atEndOfMonth(),zone).groupBy { it.next.localDay(zone) }
        else emptyMap()
    }
    val amounts = (1..month.lengthOfMonth()).map { day ->
        if(stats==null) payments[month.atDay(day)].orEmpty().sumOf { it.amount } else stats.daily[month.atDay(day)].orEmpty().sumOf { it.amount }
    }
    val maximum = amounts.max().coerceAtLeast(1)
    val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru")))
    CardBox {
        Heading(if(stats==null) "Календарь платежей" else "Календарь расходов")
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={ selected=selected.minusMonths(1) }) { Text("‹",fontSize=24.sp) }
            Text(title.replaceFirstChar { it.uppercase() })
            TextButton(enabled=stats==null || month<YearMonth.from(today),onClick={ selected=if(stats==null) selected.plusMonths(1) else minOf(today,selected.plusMonths(1)) }) { Text("›",fontSize=24.sp) }
        }
        if (stats!=null && !d.hideAmounts) {
            Row(Modifier.fillMaxWidth().height(76.dp),verticalAlignment=Alignment.Bottom) {
                amounts.forEachIndexed { index, amount ->
                    val date = month.atDay(index+1)
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled=date<=today) { selected=date },
                        contentAlignment=Alignment.BottomCenter) {
                        if (amount>0) Box(Modifier.fillMaxWidth(.65f).height((72f*amount/maximum).coerceAtLeast(2f).dp)
                            .clip(CircleShape).background(if(date==selected) textColor else muted.copy(alpha=.55f)))
                    }
                }
            }
        }
        Row {
            listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach {
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) { Text(it,color=muted,fontSize=12.sp) }
            }
        }
        val offset = month.atDay(1).dayOfWeek.value-1
        repeat((offset+amounts.size+6)/7) { week ->
            Row {
                repeat(7) { column ->
                    val index = week*7+column-offset
                    val cell = Modifier.weight(1f).height(42.dp)
                    if(index !in amounts.indices) Spacer(cell)
                    else {
                        val date = month.atDay(index+1)
                        val heat=if(stats!=null && !d.hideAmounts && amounts[index]>0)
                            textColor.copy(alpha=.06f+.24f*kotlin.math.sqrt(amounts[index].toFloat()/maximum)) else cardColor
                        Box(cell.clip(CircleShape).background(if(date==selected) textColor else heat)
                            .clickable(enabled=stats==null || date<=today) { selected=date },contentAlignment=Alignment.Center) {
                            val ink = if(date==selected) cardColor else if(stats!=null && date>today) muted.copy(alpha=.45f) else textColor
                            Text((index+1).toString(),color=ink,fontSize=14.sp)
                            if(!d.hideAmounts && amounts[index]>0) Box(Modifier.align(Alignment.BottomCenter).padding(bottom=4.dp).size(3.dp).background(ink,CircleShape))
                        }
                    }
                }
            }
        }
        if(stats==null) {
            Text(dateText(selected.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
            val items = payments[selected].orEmpty()
            if(items.isEmpty()) Text("Нет платежей",color=muted)
            items.forEach { Text(it.name+" · "+(if(d.hideAmounts) "" else if(it.income) "+" else "−")+display(d,it.amount)) }
            return@CardBox
        }
        Text(dateText(selected.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())+"  ·  "+display(d,amounts[selected.dayOfMonth-1]))
        val items = stats.daily[selected].orEmpty()
        if(items.isEmpty()) Text("Нет расходов",color=muted)
        items.groupBy { it.category }.forEach { (category, entries) ->
            Text(category+"  ·  "+display(d,entries.sumOf { it.amount }),color=muted,fontSize=14.sp)
        }
    }
}
