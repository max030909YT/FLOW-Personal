package personal.flow

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

private fun qualityName(q: GlassQuality) = when(q) {
    GlassQuality.AUTO -> "Авто"
    GlassQuality.ECO -> "Экономный"
    GlassQuality.BALANCED -> "Обычный"
    GlassQuality.HIGH -> "Высокий"
}

@Composable fun GlassSettingsDialog(initial: GlassSettings, close: ()->Unit, save: (GlassSettings)->Unit) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var expanded by remember { mutableStateOf("Оптика") }
    val format=remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("ru-RU")).apply {
        maximumFractionDigits=2; isGroupingUsed=false
    } }
    AlertDialog(onDismissRequest=close,containerColor=cardColor,
        title={ Text("Жидкое стекло",color=textColor) },
        text={ Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("Качество",color=textColor,fontWeight=FontWeight.SemiBold,fontSize=16.sp)
            GlassQuality.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    row.forEach { q ->
                        FlowChip(draft.quality==q,{ draft=draft.copy(quality=q) },qualityName(q))
                    }
                }
            }
            Text("Авто учитывает режим энергосбережения и объём памяти устройства.",color=muted,fontSize=13.sp)
            listOf("Оптика","Движение").forEach { group ->
                HorizontalDivider(color=muted.copy(alpha=.2f))
                SettingRow(group,if(expanded==group) "Свернуть" else "Развернуть") {
                    expanded=if(expanded==group) "" else group
                }
                if(expanded==group) GlassParameter.entries.filter { it.group==group }.forEach { p ->
                    Column {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text(p.label,Modifier.weight(1f),color=textColor,fontSize=14.sp)
                            Text(format.format(draft[p].toDouble())+(if(p.unit.isBlank()) "" else " ${p.unit}"),
                                color=muted,fontSize=13.sp)
                        }
                        Slider(value=draft[p],onValueChange={ draft=draft.with(p,it) },valueRange=p.min..p.max,
                            modifier=Modifier.semantics { contentDescription=p.label })
                    }
                }
            }
            TextButton(onClick={ draft=GlassSettings() }) { Text("Сбросить параметры") }
        } },
        confirmButton={ TextButton(onClick={ save(draft) }) { Text("Сохранить") } },
        dismissButton={ TextButton(onClick=close) { Text("Отмена") } })
}
