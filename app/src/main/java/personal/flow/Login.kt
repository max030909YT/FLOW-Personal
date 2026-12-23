package personal.flow

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

@Composable internal fun Login(g:Guard, name:String) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(g.foreground) {
        if(g.foreground) { pin=""; error=""; g.beginFace() }
    }
    if(g.loginScan) LoginCamera(g) { error=it }
    val ink=Color(0xFFF6F6F7)
    val quiet=Color(0xFFAAAAAF)
    val bg=Color(0xFF101113)
    fun digit(key:String) {
        if(!g.locked || PinPolicy.complete(pin)) return
        error=""
        g.loginScan=false
        pin+=key
        if(PinPolicy.complete(pin)) {
            val issue=g.verify(pin)
            pin=""
            if(issue==null) { g.faceSession=false; g.locked=false } else error=issue
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(bg).safeDrawingPadding()) {
        val keyHeight=(maxHeight*.073f).coerceIn(48.dp,76.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=maxHeight)
            .padding(vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.background(Color(0xFF2A2B2E),CircleShape).padding(horizontal=10.dp,vertical=4.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(17.dp)) { FlowMark(ink) }
                Text("FLOW",color=ink,fontSize=11.sp,lineHeight=14.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Text(name.trim().ifBlank { "Введите PIN" },Modifier.padding(horizontal=24.dp),maxLines=1,
                overflow=TextOverflow.Ellipsis,color=ink,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.clearAndSetSemantics { contentDescription="PIN. Введено цифр: "+pin.length },
                horizontalArrangement=Arrangement.spacedBy(24.dp)) {
                repeat(PinPolicy.length) { index ->
                    val tint by animateColorAsState(if(index<pin.length) ink else Color(0xFF37383B),label="PIN")
                    Box(Modifier.size(16.dp).background(tint,CircleShape))
                }
            }
            Box(Modifier.heightIn(min=44.dp).padding(horizontal=20.dp),contentAlignment=Alignment.Center) {
                if(error.isNotBlank()) Text(error,Modifier.semantics { liveRegion=LiveRegionMode.Polite },
                    color=quiet,fontSize=14.sp,textAlign=TextAlign.Center)
            }
            Spacer(Modifier.weight(1.05f))
            Column(Modifier.widthIn(max=320.dp).fillMaxWidth(.77f)) {
                repeat(4) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(3) { col ->
                            val key=when(val index=row*3+col) {
                                9 -> "ВЫЙТИ"
                                10 -> "0"
                                11 -> "Удалить цифру"
                                else -> (index+1).toString()
                            }
                            Box(Modifier.weight(1f).height(keyHeight).clip(CircleShape)
                                .clickable(role=Role.Button) {
                                    when(key) {
                                        "ВЫЙТИ" -> g.host.finishAndRemoveTask()
                                        "Удалить цифру" -> { pin=pin.dropLast(1); error="" }
                                        else -> digit(key)
                                    }
                                },contentAlignment=Alignment.Center) {
                                when(key) {
                                    "ВЫЙТИ" -> Text(key,color=quiet,fontSize=13.sp,maxLines=1)
                                    "Удалить цифру" -> Canvas(Modifier.size(26.dp).semantics { contentDescription=key }) {
                                        val u=size.width/26f
                                        drawPath(Path().apply {
                                            moveTo(u,13*u);lineTo(7*u,4*u);lineTo(24*u,4*u)
                                            lineTo(24*u,22*u);lineTo(7*u,22*u);close()
                                        },quiet)
                                        for(s in listOf(-1,1)) drawLine(bg,Offset(11*u,(13+s*4)*u),
                                            Offset(19*u,(13-s*4)*u),1.8f*u)
                                    }
                                    else -> Text(key,color=ink,fontSize=32.sp,lineHeight=36.sp)
                                }
                            }
                        }
                    }
                }
            }
            if(g.loginScan) TextButton(onClick={g.loginScan=false}) {
                Text("FlowID · Отменить",color=quiet)
            } else if(g.face && !g.faceSession && g.panel.isEmpty() && g.faceTries<3) TextButton(onClick={
                pin=""; error=""; g.beginFace()
                if(!g.loginScan) error="Проверьте доступ к камере или введите PIN"
            }) { Text("Войти с FlowID",color=ink) }
            else if(g.face) Text("Подтвердите вход по PIN",color=quiet,fontSize=13.sp)
            if(g.biometric) TextButton(onClick={ g.loginScan=false; pin=""; g.authenticate { error=it } }) {
                Text("Войти по биометрии",color=ink)
            }
        }
    }
}
