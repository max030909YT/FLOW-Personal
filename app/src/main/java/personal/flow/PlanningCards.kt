package personal.flow

import android.Manifest
import android.app.*
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*

private const val channel = "monthly_limits"
private const val permission = Manifest.permission.POST_NOTIFICATIONS

internal fun notifyLimits(context: Context, data: FlowData, plan: MonthlyPlan) {
    val prefs = context.getSharedPreferences(channel,Context.MODE_PRIVATE)
    if (!prefs.getBoolean("enabled",false) || context.checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel(channel,"Лимиты бюджета",NotificationManager.IMPORTANCE_DEFAULT))
    for (state in plan.limits) {
        val key = state.budget.id
        val level = state.threshold
        val last = prefs.getString(key,"").orEmpty().split("/")
        if (level==0 || (last.first()==plan.month.toString() && level <= (last.last().toIntOrNull() ?: 0))) continue
        val message = if(data.hideAmounts) "Достигнут порог бюджета" else state.budget.category+" · использовано "+level+"% бюджета"
        val intent = android.content.Intent(context,MainActivity::class.java)
        manager.notify(key,1,Notification.Builder(context,channel)
            .setSmallIcon(R.drawable.flow_mark).setContentTitle("FLOW Personal").setContentText(message)
            .setContentIntent(PendingIntent.getActivity(context,0,intent,PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true).build())
        prefs.edit().putString(key,plan.month.toString()+"/"+level).apply()
    }
}

@Composable internal fun Alerts(d: FlowData, plan: MonthlyPlan) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences(channel,Context.MODE_PRIVATE)
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",false) &&
        context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED) }
    fun set(value:Boolean) {
        enabled=value
        prefs.edit().putBoolean("enabled",value).apply()
        if(value) notifyLimits(context,d,plan)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(it) }
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Text("Уведомления при 50, 80 и 100%",Modifier.weight(1f),fontSize=14.sp)
        Switch(enabled,onCheckedChange={ if(it) request.launch(permission) else set(false) })
    }
}

@Composable internal fun DailyCard(d:FlowData, plan:MonthlyPlan) {
    ChartGlass(d) {
        Label("СВОБОДНО СЕГОДНЯ")
        Text(display(d,plan.daily),fontSize=28.sp)
        Text("До конца месяца, включая сегодня · "+plan.days+" дн.",color=muted,fontSize=13.sp)
        Text("Предстоящие списания · "+display(d,plan.due))
        Text("Защищённый резерв · "+display(d,plan.reserve))
        if(d.goals.isNotEmpty()) Text("На цели · "+display(d,d.goals.sumOf { it.saved }))
        if(plan.limits.any { it.budget.category=="Общий" })
            Text("С учётом остатка общего бюджета",color=muted,fontSize=13.sp)
    }
}
