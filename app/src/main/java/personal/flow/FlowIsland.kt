package personal.flow

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable internal fun FlowIsland(scanning:Boolean, success:Boolean, locked:Boolean, done:()->Unit) {
    val motion=motionEnabled()
    val open=remember { Animatable(0f) }
    val tick=remember { Animatable(0f) }
    val finish by rememberUpdatedState(done)
    LaunchedEffect(scanning,success,motion) {
        if(!success) tick.snapTo(0f)
        if(scanning || success) {
            if(motion) open.animateTo(1f,spring(.83f,460f)) else open.snapTo(1f)
        }
        if(success) {
            if(motion) tick.animateTo(1f,tween(240,easing=FastOutSlowInEasing)) else tick.snapTo(1f)
            kotlinx.coroutines.delay(360)
        }
        if(!scanning || success) {
            if(motion) open.animateTo(0f,tween(265,easing=FastOutSlowInEasing)) else open.snapTo(0f)
            if(success) { tick.snapTo(0f); finish() }
        }
    }
    val f=open.value
    if(!locked && f<=0f && !success) return
    val expansion=f.coerceIn(0f,1f)
    val opacity=if(locked) 1f else (expansion*3f).coerceAtMost(1f)
    val state=when { success -> "FlowID. Вход выполнен"; scanning -> "FlowID. Сканирование"; else -> "FLOW" }
    val edge=remember { Brush.linearGradient(listOf(Color(0x55FFFFFF),Color(0x08FFFFFF),Color(0x26FFFFFF))) }
    Box(Modifier.fillMaxWidth().safeDrawingPadding().padding(top=12.dp),contentAlignment=Alignment.TopCenter) {
        Box(Modifier.size((76+108*f).dp,(25+45*f).dp).alpha(opacity)
            .shadow((14*expansion).dp,CircleShape).background(lerp(Color(0xff2a2b2e),Color(0xff050506),expansion),CircleShape)
            .border(.75.dp,edge,CircleShape).clip(CircleShape)
            .clearAndSetSemantics { contentDescription=state; liveRegion=LiveRegionMode.Polite },
            contentAlignment=Alignment.Center) {
            if(locked && f<.5f) Row(Modifier.alpha(1f-2*f),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(17.dp)) { FlowMark(Color.White) }
                Text("FLOW",color=Color.White,fontSize=11.sp,lineHeight=14.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
            }
            if(f>.35f) Row(Modifier.alpha(((f-.35f)/.65f).coerceIn(0f,1f)),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                ScanGlyph(tick.value,motion && scanning)
                Text("FlowID",color=Color.White,fontSize=17.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
            }
        }
    }
}

@Composable internal fun ScanGlyph(tick:Float, sweep:Boolean) {
    val phase=remember { Animatable(0f) }
    LaunchedEffect(sweep) {
        if(sweep) phase.animateTo(1f,infiniteRepeatable(tween(840,easing=FastOutSlowInEasing),RepeatMode.Reverse))
    }
    Canvas(Modifier.size(38.dp)) {
        val u=size.minDimension/40
        val white=Color.White
        val pen=Stroke(2.35f*u,cap=StrokeCap.Round,join=StrokeJoin.Round)
        fun p(x:Float,y:Float)=Offset(x*u,y*u)
        val fade=(1f-3*tick).coerceAtLeast(0f)
        if(fade>0) {
            val ink=white.copy(alpha=fade*.9f)
            repeat(4) { i -> rotate(90f*i) {
                val corner=Path().apply {
                    moveTo(3*u,12*u); lineTo(3*u,9*u)
                    quadraticTo(3*u,3*u,9*u,3*u); lineTo(12*u,3*u)
                }
                drawPath(corner,ink,style=pen)
            } }
            for(x in listOf(12f,28f)) drawLine(ink,p(x,13f),p(x,16f),pen.width,StrokeCap.Round)
            drawPath(Path().apply { moveTo(20*u,14*u); lineTo(20*u,21*u); lineTo(18*u,22*u) },ink,style=pen)
            drawArc(ink,35f,110f,false,p(11f,17f),Size(18*u,13*u),style=pen)
            if(sweep) {
                val y=4+32*phase.value
                drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.White.copy(.28f),Color.Transparent),
                    (y-6)*u,(y+6)*u),p(1f,y-6),Size(38*u,12*u))
                drawLine(Brush.horizontalGradient(listOf(Color.Transparent,white,Color.Transparent)),
                    p(0f,y),p(40f,y),1.6f*u)
            }
        }
        if(tick>0) {
            drawArc(white,-90f,360f*tick,false,p(3f,3f),Size(34*u,34*u),style=pen)
            val a=p(12f,20f); val b=p(18f,26f); val c=p(29f,14f)
            val t=((tick-.18f)/.82f).coerceIn(0f,1f)
            if(t>0) drawLine(white,a,a+(b-a)*minOf(1f,t*3),pen.width,StrokeCap.Round)
            if(t>1f/3) drawLine(white,b,b+(c-b)*((t*3-1)/2),pen.width,StrokeCap.Round)
        }
    }
}
