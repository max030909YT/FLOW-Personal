package personal.flow

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.pointerInput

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
import androidx.compose.ui.layout.onSizeChanged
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
        Text(if(title=="Финансы") "FLOW" else title,Modifier.weight(1f),letterSpacing=if(title=="Финансы") 2.sp else (-.5).sp,fontSize=if(title=="Финансы") 18.sp else 25.sp,fontWeight=FontWeight.SemiBold,color=textColor)
        VisibilityButton(hidden,muted,toggleHidden)
    }
}

@Composable fun DestinationGrid(d:FlowData,open: (String)->Unit) {
    val large=LocalDensity.current.fontScale>1.15f
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns=if(large || maxWidth<324.dp) 2 else 4
        Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
            listOf("Счета","Операции","Аналитика","Планы").chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth()) {
                    group.forEach { name ->
                        GlassShortcut(name,d,Modifier.weight(1f)) { open(name) }

                    }
                }
            }
        }
    }
}

@Composable fun BalanceHero(d:FlowData,free:Long,open:(String)->Unit) {
    val ink=textColor
    val shape=RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(androidx.compose.ui.graphics.Brush.linearGradient(
        if(d.light) listOf(Color.White,Color(0xFFE0E3E9)) else listOf(Color(0xFF292B30),Color(0xFF121315))))
        .border(.7.dp,ink.copy(alpha=.12f),shape)) {
        Canvas(Modifier.matchParentSize()) {
            val w=size.width
            val h=size.height
            repeat(38) { i ->
                val t=i/37f
                val wave=Path().apply {
                    moveTo(w*.22f,h*(1.18f+t*.3f))
                    cubicTo(w*.78f,h*(.78f-t*.32f),w*.74f,h*(1.07f-t*.95f),w*1.1f,h*(.18f+t*.54f))
                }
                drawPath(wave,ink.copy(alpha=.035f+.155f*t*t),style=Stroke(.65.dp.toPx()))
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(role=Role.Button){open("Счета")},
                verticalAlignment=Alignment.CenterVertically) {
                Text("Расчётный баланс",Modifier.weight(1f),fontSize=15.sp,color=ink.copy(alpha=.8f))
                FlowSymbol("Далее",ink,Modifier.size(17.dp))
            }
            val value=animatedAmount(d,total(d))
            Text(value,fontSize=when { value.length>15 -> 24.sp; value.length>10 -> 31.sp; else -> 40.sp },
                lineHeight=46.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.SemiBold,color=ink)
            Spacer(Modifier.height(9.dp))
            Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(role=Role.Button){open("Планы")}
                .background(cardColor.copy(alpha=.80f)).padding(horizontal=13.dp,vertical=9.dp)) {
                Text("Свободно на 30 дней",fontSize=12.sp,lineHeight=16.sp,color=muted)
                Text(animatedAmount(d,free),fontSize=17.sp,fontWeight=FontWeight.Medium,color=ink)
            }
        }
    }
}
private fun shortDate(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM",Locale.forLanguageTag("ru-RU")))

@Composable fun BalanceChart(d: FlowData, period: String, account: Account? = null) {
    val since=startOf(period)
    var clock by remember(d.entries) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(d.entries,clock) {
        val next=d.entries.asSequence().map { it.date }.filter { it>clock }.minOrNull()
        if(next!=null) {
            kotlinx.coroutines.delay((next-System.currentTimeMillis()).coerceAtLeast(1L))
            clock=System.currentTimeMillis()
        }
    }
    val series=remember(d.entries,d.accounts,since,account,clock) { balanceSeries(d,since,account,clock) }
    val points=series.points
    var pixels by remember { mutableIntStateOf(1) }
    val indices=remember(series,pixels) { chartIndices(points,pixels) }
    val changed=points.size>1
    var focus by remember(points,period,account?.id,d.hideAmounts) { mutableIntStateOf(-1) }
    var held by remember(points,period,account?.id,d.hideAmounts) { mutableStateOf(false) }
    val inspect=if(!changed || d.hideAmounts) Modifier else Modifier.pointerInput(points) {
        awaitEachGesture {
            val down=awaitFirstDown(false)
            val width=(size.width-3.8.dp.toPx()).coerceAtLeast(1f)
            fun select(x:Float) { focus=chartIndex(x,width,points.lastIndex) }
            held=true
            select(down.position.x)
            var horizontal=false
            while(true) {
                val c=awaitPointerEvent().changes.firstOrNull { it.id==down.id } ?: break
                if(c.isConsumed) { focus=-1; break }
                if(!c.pressed) break
                val delta=c.position-down.position
                if(!horizontal && delta.getDistance()>viewConfiguration.touchSlop) {
                    if(kotlin.math.abs(delta.y)>kotlin.math.abs(delta.x)) { focus=-1; break }
                    horizontal=true
                }
                if(horizontal) { c.consume(); select(c.position.x) }
            }
            held=false
        }
    }

    LaunchedEffect(focus,held) { if(focus>=0 && !held) { kotlinx.coroutines.delay(2400); focus=-1 } }
    val animate=motionEnabled()
    val segments=key(period,account?.id,points.first().time) {
        animateFloatAsState(points.lastIndex.coerceAtLeast(1).toFloat(),
            if(animate) tween(360) else snap(),label="Balance spacing")
    }
    val neutral=if(d.light) Color(0xFF575A61) else Color(0xFFCFD1D5)
    val summary=if(d.hideAmounts) "График скрыт" else if(!changed) "Нет изменений баланса за период" else
        "Баланс за период: с ${money(points.first().value,d.currency)} до ${money(points.last().value,d.currency)}"
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(116.dp).onSizeChanged { pixels=it.width.coerceAtLeast(1) }.then(inspect).semantics { contentDescription=summary },contentAlignment=Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w=size.width; val h=size.height
                for(i in 1..3) drawLine(neutral.copy(alpha=.08f),Offset(0f,h*i/4),Offset(w,h*i/4),1.dp.toPx())
                if(changed && !d.hideAmounts) {
                    val low=series.low
                    val span=series.span
                    // Each balance change occupies one interval, including simultaneous entries.
                    val count=segments.value.coerceAtMost(points.lastIndex.toFloat())
                    fun pos(index:Int,v: ChartPoint) = Offset((w-3.8.dp.toPx())*(index/count).coerceAtMost(1f),
                        (h*.88-(v.value-low)/span*h*.76).toFloat())
                    // Monotone cubic interpolation, with level tangents at turning points.
                    val xy=indices.map { pos(it,points[it]) }
                    fun slope(i:Int):Float {
                        val dx=xy[i+1].x-xy[i].x
                        return if(dx<=0f) 0f else (xy[i+1].y-xy[i].y)/dx
                    }
                    fun tangent(i:Int):Float {
                        if(i==0 || i==xy.lastIndex) return 0f
                        val left=slope(i-1)
                        val right=slope(i)
                        return if(left*right<=0f) 0f else 2f*left*right/(left+right)
                    }
                    val curve=Path()
                    val stroke=Stroke(3.4.dp.toPx(),cap=StrokeCap.Round)
                    var lineColor=neutral
                    for(i in 0 until xy.lastIndex) {
                        val p=xy[i]
                        val q=xy[i+1]
                        val dx=(q.x-p.x)/3f
                        if(q.y!=p.y) lineColor=if(q.y<p.y) (if(d.light) Color(0xFF00834B) else Color(0xFF00ED83)) else (if(d.light) Color(0xFFD41937) else Color(0xFFFF304D))
                        curve.reset()
                        curve.moveTo(p.x,p.y)
                        curve.cubicTo(p.x+dx,p.y+dx*tangent(i),q.x-dx,q.y-dx*tangent(i+1),q.x,q.y)
                        drawPath(curve,lineColor,style=stroke)
                    }
                    drawCircle(lineColor,3.8.dp.toPx(),xy.last())
                }
            }
            if(changed && !d.hideAmounts) Canvas(Modifier.fillMaxSize()) {
                val index=focus
                val point=points.getOrNull(index) ?: return@Canvas
                val x=(size.width-3.8.dp.toPx())*(index/segments.value.coerceAtMost(points.lastIndex.toFloat())).coerceAtMost(1f)
                val y=(size.height*.88-(point.value-series.low)/series.span*size.height*.76).toFloat()
                val dot=Offset(x,y)
                drawLine(textColor.copy(alpha=.36f),Offset(x,0f),Offset(x,size.height),1.dp.toPx())
                drawCircle(textColor,5.dp.toPx(),dot)
                drawCircle(cardColor,2.5.dp.toPx(),dot)
            }
            if(!changed || d.hideAmounts) Text(if(d.hideAmounts) "Суммы скрыты" else "Нет изменений за период",
                color=muted,fontSize=13.sp)
        }
        if(!d.hideAmounts) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            val point=points.getOrNull(focus)
            if(point==null) {
                Text(shortDate(points.first().time),color=muted,fontSize=13.sp)
                Text("Сегодня",color=muted,fontSize=13.sp)
            } else {
                val time=Instant.ofEpochMilli(point.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
                Text(if(focus==0) "До операций" else shortDate(point.time)+" · "+time,Modifier.weight(1f),color=muted,fontSize=13.sp)
                Text(display(d,point.value),color=textColor,fontWeight=FontWeight.SemiBold,fontSize=13.sp)
            }
        }
    }
}
