package personal.flow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val compactDate=DateTimeFormatter.ofPattern("dd.MM")
private data class Trial(val daily:Long=0,val purchase:Long=0,val day:LocalDate,val income:Boolean=true)

@Composable internal fun ForecastCard(d:FlowData,today:LocalDate) {
    var horizon by remember { mutableIntStateOf(30) }
    var trial by remember(today) { mutableStateOf(Trial(day=today)) }
    var editor by remember { mutableStateOf(false) }
    val zone=ZoneId.systemDefault()
    val outlook=remember(d,today,horizon,trial,zone) {
        Outlook(d,ZonedDateTime.now(zone),horizon,trial.daily,
            if(trial.day<today.plusDays(horizon.toLong())) trial.purchase else 0L,trial.day,trial.income)
    }
    val selected=remember(outlook,d.hideAmounts) { mutableIntStateOf(horizon-1) }
    val point=outlook.days[selected.intValue]
    ChartGlass(d) {
        Label("СВОБОДНЫЙ ОСТАТОК · ПРОГНОЗ")
        val options=listOf("7 дней","30 дней","90 дней")
        GlassNavigation("$horizon дней",d.light,d.glass,null,Offset.Zero,options,false) {
            horizon=it.substringBefore(" ").toInt()
        }
        Text(display(d,point.free),fontSize=28.sp)
        Label(point.day.format(compactDate)+" · на конец дня")
        if(!d.hideAmounts) {
            ForecastLine(d,outlook,selected.intValue) { selected.intValue=it }
            Text("За день   +"+display(d,point.income)+"   −"+display(d,point.expense),fontSize=13.sp)
            val shortage=outlook.shortage
            if(shortage!=null) {
                Heading("Не хватит средств с "+shortage.day.format(compactDate))
                Text("Максимальный дефицит "+display(d,-outlook.lowest.free)+" · "+outlook.lowest.day.format(compactDate))
            } else {
                Text("Минимум "+display(d,outlook.lowest.free)+" · "+outlook.lowest.day.format(compactDate))
            }
            if(outlook.safeDaily==0L) Label("Свободных средств на ежедневные траты нет")
            else Text("Можно тратить до "+display(d,outlook.safeDaily)+" в день")
            if(trial.purchase>0 && outlook.purchase==0L) Label("Покупка за пределами периода")
            if(trial!=Trial(day=today)) {
                Label("Сценарий · "+display(d,trial.daily)+" в день"+
                    (if(trial.purchase>0) " · покупка "+display(d,trial.purchase)+" "+trial.day.format(compactDate) else "")+
                    (if(!trial.income) " · без поступлений" else ""))
            }
        }
        Text("Учитываются планы, текущий резерв и взносы в цели. Повседневные траты задаются в сценарии. Лимиты бюджетов показаны отдельно.",
            color=muted,fontSize=13.sp,lineHeight=18.sp)
        if(!d.hideAmounts) Row(verticalAlignment=Alignment.CenterVertically) {
            OutlinedButton(onClick={editor=true}) { Text("Что, если…") }
            if(trial!=Trial(day=today)) TextButton(onClick={trial=Trial(day=today)}) { Text("Сбросить") }
        }
    }
    if(editor) {
        val form=remember(trial,today) {
            Form("Сценарий без записи в баланс",listOf(
                Field("Траты в день",inputMoney(trial.daily),number=true),
                Field("Разовая покупка",inputMoney(trial.purchase),number=true),
                Field("Дата покупки",dateText(trial.day.stamp(zone))),
                Field("Учитывать поступления",if(trial.income) "Да" else "Нет",listOf("Да","Нет"))
            )) { v ->
                val daily=minor(v[0]); val purchase=minor(v[1])
                val day=dateValue(v[2])?.localDay(zone)
                when {
                    daily==null || purchase==null || daily !in 0..100_000_000_000L || purchase !in 0..100_000_000_000L -> "Проверьте суммы"
                    purchase>0 && (day==null || day !in today..today.plusDays(89)) -> "Дата покупки должна быть в ближайшие 90 дней"
                    else -> {
                        val target=if(purchase>0) requireNotNull(day) else today
                        if(target>=today.plusDays(horizon.toLong())) horizon=90
                        trial=Trial(daily,purchase,target,v[3]=="Да")
                        null
                    }
                }
            }
        }
        FormSheet(d,form) { editor=false }
    }
}

@Composable private fun ForecastLine(d:FlowData,o:Outlook,index:Int,pick:(Int)->Unit) {
    val ink=textColor
    val values=remember(o) { o.days.map { it.free.toDouble() } }
    val low=values.min()
    val high=values.max()
    val span=(high-low).coerceAtLeast(1.0)
    val color=if(low<0) (if(d.light) Color(0xFFD41937) else Color(0xFFFF304D))
        else if(d.light) Color(0xFF00834B) else Color(0xFF00ED83)
    Canvas(Modifier.fillMaxWidth().height(116.dp).semantics {
        contentDescription="Остаток по дням"
        progressBarRangeInfo=ProgressBarRangeInfo(index.toFloat(),0f..values.lastIndex.toFloat(),values.size-2)
        setProgress { pick(it.roundToInt().coerceIn(values.indices));true }
    }.pointerInput(o) {
        detectTapGestures { pick((it.x/size.width*values.lastIndex).roundToInt().coerceIn(values.indices)) }
    }) {
        val margin=6.dp.toPx()
        val step=(size.width-2*margin)/values.lastIndex
        fun y(n:Double)=if(high==low) size.height/2 else margin+((high-n)/span).toFloat()*(size.height-2*margin)
        fun p(i:Int)=Offset(margin+i*step,y(values[i]))
        for(i in 1..3) drawLine(ink.copy(alpha=.08f),Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
        if(low<0 && high>0) drawLine(ink.copy(alpha=.5f),Offset(0f,y(0.0)),Offset(size.width,y(0.0)),1.dp.toPx())
        val path=Path().apply {
            moveTo(p(0).x,p(0).y)
            for(i in 1..values.lastIndex) {
                val a=p(i-1);val b=p(i);val mid=(a.x+b.x)/2
                cubicTo(mid,a.y,mid,b.y,b.x,b.y)
            }
        }
        drawPath(path,color,style=Stroke(2.6.dp.toPx(),cap=StrokeCap.Round))
        val at=p(index)
        drawLine(ink.copy(alpha=.35f),Offset(at.x,0f),Offset(at.x,size.height))
        drawCircle(color,5.dp.toPx(),at)
        drawCircle(ink,2.dp.toPx(),at)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Label("Сегодня"); Label(o.end.format(compactDate))
    }
}

@Composable internal fun ScheduleRow(d:FlowData,r:Recurring,today:LocalDate,edit:()->Unit,update:(Recurring)->Unit) {
    val zone=ZoneId.systemDefault()
    val due=r.firstDue(today,zone)
    CardBox {
        Label(if(r.paused) "ПАУЗА" else if(due==null) "ЗАВЕРШЕНО" else r.cadence.label)
        Heading(r.name)
        Text((if(r.income) "Поступление  " else "Списание  ")+display(d,r.amount))
        if(due!=null) Text("Следующая дата · "+dateText(due.next))
        if(r.endDay!=null) Label("До "+dateText(LocalDate.ofEpochDay(r.endDay).stamp(zone)))
        Row {
            TextButton(onClick=edit) { Text("Изменить") }
            if(r.paused || due!=null) TextButton(onClick={update(r.copy(paused=!r.paused))}) {
                Text(if(r.paused) "Возобновить" else "Пауза")
            }
        }
        if(due!=null) TextButton(onClick={
            update(r.copy(excluded=r.excluded+due.next.localDay(zone).toEpochDay()))
        }) { Text("Пропустить "+dateText(due.next)) }
        val skip=r.excluded.filter { it>=today.toEpochDay() }.minOrNull()
        if(skip!=null) TextButton(onClick={update(r.copy(excluded=r.excluded-skip))}) {
            Text("Вернуть "+dateText(LocalDate.ofEpochDay(skip).stamp(zone)))
        }
    }
}
