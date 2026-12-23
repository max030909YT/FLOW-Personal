package personal.flow

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable internal fun PeriodPicker(d:FlowData,period:String,set:(String)->Unit) {
    val periods=listOf("День","Неделя","Месяц","Год")
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val width=maxOf(maxWidth/4,59.dp*LocalDensity.current.fontScale)
        val overflow=width*4>maxWidth
        val scroll=rememberScrollState()
        val step=with(LocalDensity.current){width.toPx()}
        LaunchedEffect(period,step) {
            if(overflow) scroll.animateScrollTo(((periods.indexOf(period)-1)*step).toInt().coerceAtLeast(0))
        }
        Box(Modifier.horizontalScroll(scroll,enabled=overflow)) {
            Box(Modifier.width(width*4)) {
                GlassNavigation(period,d.light,d.glass,null,Offset.Zero,periods,overflow,set)
            }
        }
    }
}
