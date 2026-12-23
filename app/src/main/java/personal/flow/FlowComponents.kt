package personal.flow

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.roundToLong
import kotlin.math.roundToInt

internal object FlowStyle {
    val inset=16.dp
    val gap=14.dp
    val card=RoundedCornerShape(26.dp)
    val field=RoundedCornerShape(18.dp)
    val sheet=RoundedCornerShape(topStart=30.dp,topEnd=30.dp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FormSheet(d:FlowData,form:Form,close:()->Unit) {
    val values=remember(form) { mutableStateListOf(*form.fields.map { it.initial }.toTypedArray()) }
    var error by remember(form) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val state=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    val scope=rememberCoroutineScope()
    val feedback=LocalHapticFeedback.current
    fun dismiss() {
        scope.launch { state.hide() }.invokeOnCompletion { if(!state.isVisible) close() }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=state,containerColor=pageColor,
        contentColor=textColor,shape=FlowStyle.sheet,dragHandle={
            BottomSheetDefaults.DragHandle(color=muted.copy(alpha=.55f))
        }) {
        Column(Modifier.fillMaxWidth().padding(horizontal=FlowStyle.inset).padding(bottom=12.dp),
            verticalArrangement=Arrangement.spacedBy(FlowStyle.gap)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Heading(form.title) }
                TextButton(onClick={dismiss()}) { Text("Отмена",color=muted) }
            }
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                ChartGlass(d) {
                    form.fields.forEachIndexed { i,f ->
                        if(f.options.isEmpty()) {
                            OutlinedTextField(value=values[i],onValueChange={ values[i]=it; error=null },
                                label={Text(f.label)},singleLine=true,shape=FlowStyle.field,
                                colors=OutlinedTextFieldDefaults.colors(unfocusedBorderColor=muted.copy(alpha=.48f),
                                    focusedBorderColor=textColor,unfocusedLabelColor=muted),
                                modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(
                                    keyboardType=if(f.number) KeyboardType.Decimal else KeyboardType.Text))
                        } else {
                            var expanded by remember { mutableStateOf(false) }
                            Box {
                                Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable { expanded=true },
                                    verticalAlignment=Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(f.label,color=muted,fontSize=13.sp)
                                        Text(values[i],color=textColor,fontSize=16.sp)
                                    }
                                    FlowSymbol("Далее",muted,Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},
                                    shape=FlowStyle.field,containerColor=cardColor) {
                                    f.options.forEach { option ->
                                        DropdownMenuItem(text={ Text(option) },onClick={
                                            values[i]=option; expanded=false; error=null
                                        },trailingIcon={ if(option==values[i]) Text("✓") })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            error?.let { Text(it,Modifier.semantics { liveRegion=LiveRegionMode.Polite },color=textColor,fontSize=14.sp) }
            Button(enabled=!saving,onClick={
                if(!saving) {
                    error=form.save(values.toList())
                    if(error==null) {
                        saving=true
                        feedback.performHapticFeedback(HapticFeedbackType.Confirm)
                        dismiss()
                    }
                }
            },modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text("Сохранить",fontSize=16.sp) }
        }
    }
}

@Composable internal fun PageEntrance(route:Any,modifier:Modifier,content:@Composable BoxScope.()->Unit) {
    val animate=motionEnabled()
    val progress=remember(route,animate) { Animatable(if(animate) 0f else 1f) }
    LaunchedEffect(progress) { if(animate) progress.animateTo(1f,tween(230,easing=LinearOutSlowInEasing)) }
    Box(modifier.graphicsLayer {
        alpha=progress.value
        translationY=(1-progress.value)*10.dp.toPx()
    },content=content)
}

internal fun interpolateAmount(start:Long,end:Long,t:Float):Long = when {
    t<=0f -> start
    t>=1f -> end
    else -> (start.toDouble()*(1.0-t)+end.toDouble()*t).roundToLong()
}

@Composable internal fun animatedAmount(d:FlowData,target:Long):String {
    if(d.hideAmounts || !motionEnabled()) return display(d,target)
    var amount by remember(d.currency) { mutableLongStateOf(target) }
    LaunchedEffect(target,d.currency) {
        val start=amount
        if(start!=target) animate(0f,1f,animationSpec=tween(390,easing=FastOutSlowInEasing)) { progress,_ ->
            amount=interpolateAmount(start,target,progress)
        }
    }
    return display(d,amount)
}

internal fun chartIndex(x:Float,width:Float,last:Int):Int =
    (x.coerceIn(0f,width)/width*last).roundToInt()
