package personal.flow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*

@Composable internal fun PinConfirm(g:Guard,title:String,onClose:()->Unit,action:()->Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=onClose,title={Heading(title)},text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Secret("PIN · 4 цифры",pin,true) { pin=it; error="" }
            if(error.isNotEmpty()) Text(error,color=muted)
        }
    },confirmButton={
        Button(enabled=PinPolicy.complete(pin),onClick={
            val issue=g.verify(pin)
            pin=""
            if(issue==null) action() else error=issue
        }) { Text("Подтвердить") }
    },dismissButton={ TextButton(onClick=onClose) { Text("Отмена") } })
}

@Composable internal fun GuardPage(g:Guard,d:FlowData) {
    var issue by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Pair<String,()->Unit>?>(null) }
    fun confirm(title:String,always:Boolean=false,action:()->Unit) {
        issue=""
        if(always || g.faceSession) pending=title to action else action()
    }
    pending?.let { (title,action) ->
        PinConfirm(g,title,{pending=null}) { pending=null; action() }
    }
    if(!g.active) {
        var pin by remember { mutableStateOf("") }
        var repeat by remember { mutableStateOf("") }
        ChartGlass(d) {
            Heading("Создайте PIN")
            Text("Четыре цифры для входа в FLOW и настройки биометрии.",color=muted)
            Secret("Новый PIN",pin,true) { pin=it; issue="" }
            Secret("Повторите PIN",repeat,true) { repeat=it; issue="" }
            if(issue.isNotBlank()) Text(issue)
            Button(modifier=Modifier.fillMaxWidth(),enabled=PinPolicy.complete(pin) && PinPolicy.complete(repeat),
                onClick={ if(pin!=repeat) issue="PIN не совпадает" else g.set(pin) }) { Text("Установить PIN") }
        }
        Text("Забытый PIN нельзя восстановить. Сохраните резервную копию с отдельным паролем.",color=muted,fontSize=13.sp)
        return
    }
    ChartGlass(d) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(54.dp).background(Color(0xff08090b),CircleShape),contentAlignment=Alignment.Center) {
                ScanGlyph(0f,false)
            }
            Column(Modifier.weight(1f)) {
                Heading("FlowID")
                Text(if(g.face) "Включён" else "Вход по лицу",color=muted,fontSize=14.sp)
            }
            Switch(g.face,onCheckedChange={ enable ->
                confirm(if(enable) "Настроить FlowID" else "Удалить шаблон лица",true) {
                    if(enable) g.scanning=true
                    else if(g.prefs.edit().remove("face").commit()) { g.face=false; g.clearFaceTries() }
                }
            })
        }
        Text("При входе камера запускается автоматически. Шаблон лица зашифрован и хранится на устройстве. Защита от подмены фото или видео не проверена.",color=muted,fontSize=13.sp,lineHeight=18.sp)
        HorizontalDivider(color=muted.copy(alpha=.2f))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Биометрия Android",fontSize=16.sp)
                Text("Отпечаток или совместимый сканер лица",fontSize=13.sp,lineHeight=18.sp,color=muted)
            }
            Switch(g.biometric,onCheckedChange={ enable ->
                confirm("Биометрия Android") {
                    if(enable) g.authenticate(true) { issue=it }
                    else { g.biometric=false; g.prefs.edit().putBoolean("bio",false).apply() }
                }
            })
        }
        if(issue.isNotEmpty()) Text(issue,color=muted,fontSize=13.sp)
    }
    ChartGlass(d) {
        Heading("Автоблокировка")
        Text("Когда запрашивать вход после выхода из FLOW",color=muted,fontSize=14.sp)
        val options=linkedMapOf("Сразу" to 0,"30 сек" to 30,"5 мин" to 300)
        val selected=options.entries.first { it.value==g.delay }.key
        key(g.delay,pending!=null) {
            GlassNavigation(selected,d.light,d.glass,null,Offset.Zero,options.keys.toList()) { choice ->
                if(choice!=selected) confirm("Изменить автоблокировку") {
                    g.delay=options.getValue(choice)
                    g.prefs.edit().putInt("delay",g.delay).apply()
                }
            }
        }
    }
    ChartGlass(d) {
        Heading("PIN-код")
        Text("При отключении PIN удалится шаблон FlowID и отключится вход по биометрии.",color=muted,fontSize=14.sp)
        OutlinedButton(modifier=Modifier.fillMaxWidth(),onClick={
            confirm("Отключить защиту",true) { g.set(""); g.panel="" }
        }) { Text("Отключить PIN") }
    }
}
