package personal.flow

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

@Composable internal fun GuardPage(g:Guard) {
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
        CardBox {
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
    var choosing by remember { mutableStateOf(false) }
    val delays=linkedMapOf(0 to "Сразу",30 to "30 секунд",300 to "5 минут")
    CardBox {
        Heading("Способы входа")
        SettingSwitch("FlowID",g.face) { enable ->
            confirm(if(enable) "Настроить FlowID" else "Удалить шаблон лица",true) {
                if(enable) g.scanning=true
                else if(g.prefs.edit().remove("face").commit()) { g.face=false; g.clearFaceTries() }
            }
        }
        HorizontalDivider(color=muted.copy(alpha=.18f))
        SettingSwitch("Биометрия Android",g.biometric) { enable ->
            confirm("Биометрия Android") {
                if(enable) g.authenticate(true) { issue=it }
                else { g.biometric=false; g.prefs.edit().putBoolean("bio",false).apply() }
            }
        }
        if(issue.isNotEmpty()) Text(issue,color=muted,fontSize=14.sp)
        Text("FlowID автоматически включает камеру при входе. Шаблон лица хранится на устройстве в зашифрованном виде. Защита от подмены фото или видео не проверена.",color=muted,fontSize=12.sp,lineHeight=17.sp)
    }
    CardBox {
        Heading("Защита")
        SettingRow("Автоблокировка",delays.getValue(g.delay)) { choosing=true }
        HorizontalDivider(color=muted.copy(alpha=.18f))
        SettingRow("Отключить PIN","") {
            confirm("Отключить защиту",true) { g.set(""); g.panel="" }
        }
        Text("Отключение PIN удалит шаблон FlowID и отключит вход по биометрии.",color=muted,fontSize=12.sp,lineHeight=17.sp)
    }
    if(choosing) AlertDialog(
        onDismissRequest={ choosing=false },
        title={ Heading("Автоблокировка") },
        text={
            Column {
                Text("Когда запрашивать вход после выхода из FLOW",color=muted,fontSize=14.sp)
                delays.forEach { (seconds,label) ->
                    TextButton(onClick={
                        choosing=false
                        if(seconds!=g.delay) confirm("Изменить автоблокировку") {
                            g.delay=seconds
                            g.prefs.edit().putInt("delay",seconds).apply()
                        }
                    },modifier=Modifier.fillMaxWidth()) {
                        Text(label,Modifier.weight(1f),fontSize=16.sp)
                        if(seconds==g.delay) Text("✓")
                    }
                }
            }
        },
        confirmButton={ TextButton(onClick={choosing=false}) { Text("Отмена") } }
    )
}
