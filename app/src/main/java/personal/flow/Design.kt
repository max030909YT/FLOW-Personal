package personal.flow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable fun FlowSymbol(name: String, ink: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val s=size.minDimension
        val x=(size.width-s)/2
        val y=(size.height-s)/2
        fun p(a: Float,b: Float) = Offset(x+s*a,y+s*b)
        val stroke=Stroke(s*.075f,cap=StrokeCap.Round,join=StrokeJoin.Round)
        fun path(vararg points: Pair<Float,Float>) {
            val q=Path()
            points.forEachIndexed { i,(a,b) -> val v=p(a,b); if(i==0) q.moveTo(v.x,v.y) else q.lineTo(v.x,v.y) }
            drawPath(q,ink,style=stroke)
        }
        when(name) {
            "Счета" -> {
                drawRoundRect(ink,p(.12f,.25f),Size(s*.76f,s*.52f),androidx.compose.ui.geometry.CornerRadius(s*.10f),style=stroke)
                path(.14f to .41f,.86f to .41f)
            }
            "Операции" -> {
                path(.15f to .32f,.82f to .32f,.66f to .16f)
                path(.85f to .68f,.18f to .68f,.34f to .84f)
            }
            "Аналитика", "Финансы" -> {
                path(.13f to .73f,.37f to .48f,.54f to .62f,.86f to .24f)
            }
            "Планы" -> {
                drawRoundRect(ink,p(.18f,.22f),Size(s*.64f,s*.61f),androidx.compose.ui.geometry.CornerRadius(s*.09f),style=stroke)
                path(.34f to .13f,.34f to .31f); path(.66f to .13f,.66f to .31f)
                path(.20f to .43f,.80f to .43f)
            }
            "Накопления" -> {
                drawCircle(ink,s*.34f,p(.5f,.5f),style=stroke)
                drawCircle(ink,s*.13f,p(.5f,.5f),style=stroke)
            }
            "Профиль" -> {
                drawCircle(ink,s*.15f,p(.5f,.31f),style=stroke)
                val q=Path().apply {
                    val a=p(.19f,.81f); val b=p(.23f,.55f); val c=p(.77f,.55f); val d=p(.81f,.81f)
                    moveTo(a.x,a.y); cubicTo(b.x,b.y,c.x,c.y,d.x,d.y)
                }
                drawPath(q,ink,style=stroke)
            }
            "Назад" -> path(.63f to .20f,.34f to .50f,.63f to .80f)
            "Далее" -> path(.38f to .22f,.66f to .50f,.38f to .78f)
        }
    }
}

@Composable fun ScreenTopBar(title: String, back: (() -> Unit)?, hidden: Boolean, toggleHidden: ()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        if(back!=null) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role=Role.Button,onClick=back)
                .semantics { contentDescription="Назад" },contentAlignment=Alignment.Center) { FlowSymbol("Назад",textColor) }
        } else {
            Box(Modifier.size(40.dp),contentAlignment=Alignment.Center) { FlowMark(textColor) }
        }
        Spacer(Modifier.width(8.dp))
        Text(title,Modifier.weight(1f),fontSize=28.sp,fontWeight=FontWeight.SemiBold,color=textColor)
        VisibilityButton(hidden,muted,toggleHidden)
    }
}

@Composable fun DestinationGrid(open: (String)->Unit) {
    val names=listOf("Счета","Операции","Аналитика","Планы")
    val scale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns=if(maxWidth>=600.dp && scale<1.3f) 4 else 2
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            names.chunked(columns).forEach { row ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    row.forEach { name ->
                        val shape=RoundedCornerShape(18.dp)
                        Row(Modifier.weight(1f).heightIn(min=56.dp).clip(shape).background(cardColor)
                            .border(1.dp,muted.copy(alpha=.12f),shape).clickable(role=Role.Button) { open(name) }
                            .padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FlowSymbol(name,textColor.copy(alpha=.86f))
                            Text(name,Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.Medium,color=textColor)
                        }
                    }
                }
            }
        }
    }
}

private data class ChartPoint(val time: Long, val value: Long)
private fun balancePoints(d: FlowData, since: Long, account: Account?): List<ChartPoint> {
    val accounts=if(account==null) d.accounts else listOf(account)
    val now=System.currentTimeMillis()
    val entries=d.entries.filter { !it.hidden && it.date<=now }.sortedBy { it.date }
    fun change(e: Entry) = accounts.sumOf { delta(e,it.id) }
    var value=accounts.sumOf { it.opening }+entries.filter { it.date<since }.sumOf { change(it) }
    val points=mutableListOf(ChartPoint(since,value))
    entries.filter { it.date>=since }.forEach {
        val change=change(it)
        if(change!=0L) { value+=change; points.add(ChartPoint(it.date,value)) }
    }
    points.add(ChartPoint(now,value))
    return points
}
private fun shortDate(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM",Locale.forLanguageTag("ru-RU")))

@Composable fun BalanceChart(d: FlowData, period: String, account: Account? = null) {
    val points=balancePoints(d,startOf(period),account)
    val changed=points.any { it.value!=points.first().value }
    val neutral=if(d.light) Color(0xFF575A61) else Color(0xFFCFD1D5)
    val summary=if(d.hideAmounts) "График скрыт" else if(!changed) "Нет изменений баланса за период" else
        "Баланс за период: с ${money(points.first().value,d.currency)} до ${money(points.last().value,d.currency)}"
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(116.dp).semantics { contentDescription=summary },contentAlignment=Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w=size.width; val h=size.height
                for(i in 1..3) drawLine(neutral.copy(alpha=.14f),Offset(0f,h*i/4),Offset(w,h*i/4),1.dp.toPx())
                if(changed && !d.hideAmounts) {
                    val low=points.minOf { it.value }.toDouble()
                    val span=(points.maxOf { it.value }.toDouble()-low).coerceAtLeast(1.0)
                    val t0=points.first().time
                    val dt=(points.last().time-t0).coerceAtLeast(1)
                    fun pos(v: ChartPoint) = Offset((w*(v.time-t0).toDouble()/dt).toFloat().coerceIn(0f,w),
                        (h*.88-(v.value-low)/span*h*.76).toFloat())
                    var lineColor=neutral
                    points.zipWithNext().forEach { (a,b) ->
                        val from=pos(a)
                        val to=pos(b)
                        val corner=Offset(to.x,from.y)
                        // Balances stay constant between transactions.
                        drawLine(lineColor,from,corner,2.dp.toPx(),cap=StrokeCap.Round)
                        if(a.value!=b.value) {
                            lineColor=if(b.value>a.value) Color(0xFF50D48A) else Color(0xFFFF625B)
                            drawLine(lineColor,corner,to,2.dp.toPx(),cap=StrokeCap.Round)
                        }
                    }
                    drawCircle(neutral,3.dp.toPx(),pos(points.last()))
                }
            }
            if(!changed || d.hideAmounts) Text(if(d.hideAmounts) "Суммы скрыты" else "Нет изменений за период",
                color=muted,fontSize=13.sp)
        }
        if(!d.hideAmounts) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(shortDate(points.first().time),color=muted,fontSize=13.sp)
            Text("Сегодня",color=muted,fontSize=13.sp)
        }
    }
}
