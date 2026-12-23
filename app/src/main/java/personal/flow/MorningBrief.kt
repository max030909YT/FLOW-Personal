package personal.flow

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import java.time.*

private const val channel="morning_brief"
private const val permission=android.Manifest.permission.POST_NOTIFICATIONS
private const val deliver="personal.flow.MORNING"

class MorningBrief: BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        schedule(context)
        if(intent.action!=deliver) return
        val local=ZonedDateTime.now(moscow)
        val prefs=context.getSharedPreferences(channel,Context.MODE_PRIVATE)
        val date=local.toLocalDate().toEpochDay()
        if(!prefs.getBoolean("enabled",false) || local.hour !in 6..11 ||
            prefs.getLong("sent",-1)==date || context.checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED) return
        val d=Store.get(context).data
        if(d.name.isBlank()) return
        val manager=context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel,"Утренняя сводка",NotificationManager.IMPORTANCE_DEFAULT))
        val text=Advisor(d).summary(d)+reportSuffix(d,local.toLocalDate(),local.zone)
        val open=Intent(context,MainActivity::class.java).putExtra("showBrief",true)
        val note=Notification.Builder(context,channel).setSmallIcon(R.drawable.flow_mark)
            .setContentTitle("FLOW · Утренняя сводка").setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text)).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(context,60,open,PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"Добавить операцию",
                PendingIntent.getActivity(context,61,Intent(context,MainActivity::class.java)
                    .putExtra("widget",Tile.ADD.name).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE)).build())
            .setAutoCancel(true).build()
        manager.notify(60,note)
        prefs.edit().putLong("sent",date).apply()
    }

    companion object {
        fun schedule(c:Context) {
            val alarm=c.getSystemService(AlarmManager::class.java)
            val action=PendingIntent.getBroadcast(c,60,Intent(c,MorningBrief::class.java).setAction(deliver),
                PendingIntent.FLAG_IMMUTABLE)
            if(!c.getSharedPreferences(channel,Context.MODE_PRIVATE).getBoolean("enabled",false)) {
                alarm.cancel(action)
                c.getSystemService(NotificationManager::class.java).cancel(60)
                return
            }
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,nextBrief(Instant.now()).toEpochMilli(),action)
        }
    }
}

@Composable internal fun AdvisorCard(d:FlowData) {
    val context=LocalContext.current
    val prefs=context.getSharedPreferences(channel,Context.MODE_PRIVATE)
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",false) &&
        context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED) }
    fun toggle(value:Boolean) {
        enabled=value
        prefs.edit().putBoolean("enabled",value).apply()
        MorningBrief.schedule(context)
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { toggle(it) }
    val a=remember(d,LocalDate.now()) { Advisor(d) }
    ChartGlass(d) {
        Heading("Финансовый помощник")
        Label("ТЕКУЩИЙ МЕСЯЦ")
        Text(a.advice)
        Text("Свободно сегодня · "+display(d,a.plan.daily),fontSize=19.sp)
        Text("Результат месяца · "+display(d,a.result))
        if(!d.hideAmounts && a.ratio!=null) Text("Расходы от доходов · "+a.ratio)
        Text("Поступления за три полных месяца · "+a.incomeMonths+" из 3 мес.",color=muted,fontSize=13.sp)
        Text("Резерв · "+display(d,a.plan.reserve))
        Text("К оплате · "+display(d,a.plan.due))
        if(a.reserveGap>0) Text("Не хватает на резерв и цели · "+display(d,a.reserveGap))
        Label("БАЛАНС К КОНЦУ МЕСЯЦА")
        Text("Только по плану списаний · "+display(d,a.afterBills))
        if(a.trend!=null) Text("По темпу расходов · "+display(d,a.trend))
        else Text("Для оценки темпа нужно 7 дней истории расходов.",color=muted)
        Text("Два отдельных сценария без будущих доходов. Темп рассчитан по тратам за последние 30 дней и применяется с завтрашнего дня.",color=muted,fontSize=13.sp)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Утренняя сводка · 06:00 МСК",Modifier.weight(1f))
            Switch(enabled,onCheckedChange={ if(it) request.launch(permission) else toggle(false) })
        }
        Text("Android может задержать доставку.",color=muted,fontSize=12.sp)
    }
}
