package personal.flow

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.time.*

private const val channel="payment_reminders"
private const val permission=android.Manifest.permission.POST_NOTIFICATIONS

internal fun remindAt(r:Recurring,zone:ZoneId)=Instant.ofEpochMilli(r.next).atZone(zone)
    .toLocalDate().minusDays(3).atTime(9,0).atZone(zone).toInstant().toEpochMilli()

class PaymentReminder: BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        schedule(context,Store.get(context).data)
    }
    companion object {
        @Synchronized fun schedule(c:Context,d:FlowData) {
            val prefs=c.getSharedPreferences(channel,Context.MODE_PRIVATE)
            val alarm=c.getSystemService(AlarmManager::class.java)
            val pending=PendingIntent.getBroadcast(c,0,Intent(c,PaymentReminder::class.java),PendingIntent.FLAG_IMMUTABLE)
            alarm.cancel(pending)
            if(!prefs.getBoolean("enabled",false) || c.checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED) return
            val manager=c.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(channel,"Предстоящие списания",NotificationManager.IMPORTANCE_DEFAULT))
            val now=System.currentTimeMillis()
            var earliest=Long.MAX_VALUE
            val zone=ZoneId.systemDefault()
            val today=now.localDay(zone)
            for(item in d.recurring) {
                if(item.paused || item.income) continue
                val sent=prefs.getLong(item.id,Long.MIN_VALUE)
                val r=item.occurrences(today.plusDays(1),LocalDate.MAX,zone).firstOrNull { it.next!=sent } ?: continue
                val at=remindAt(r,ZoneId.systemDefault())
                if(at>now) { earliest=minOf(earliest,at); continue }
                val text=if(d.hideAmounts) "Запланировано списание" else r.name+" · "+display(d,r.amount)
                manager.notify(r.id,2,Notification.Builder(c,channel).setSmallIcon(R.drawable.flow_mark)
                    .setContentTitle("Платёж "+dateText(r.next)).setContentText(text)
                    .setContentIntent(PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE))
                    .setAutoCancel(true).build())
                prefs.edit().putLong(r.id,r.next).apply()
                item.firstDue(r.next.localDay(zone).plusDays(1),zone)?.let { next ->
                    earliest=minOf(earliest,remindAt(next,zone))
                }
            }
            if(earliest<Long.MAX_VALUE) alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,earliest,pending)
        }
    }
}

@Composable internal fun SubscriptionPanel(d:FlowData,accept:(Subscription)->Unit) {
    val context=LocalContext.current
    val prefs=context.getSharedPreferences(channel,Context.MODE_PRIVATE)
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",false) &&
        context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED) }
    fun toggle(value:Boolean) {
        enabled=value
        prefs.edit().putBoolean("enabled",value).apply()
        PaymentReminder.schedule(context,d)
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { toggle(it) }
    ChartGlass(d) {
        Heading("Подписки")
        Text("Напомнить за три дня до списания")
        Switch(enabled,onCheckedChange={ if(it) request.launch(permission) else toggle(false) })
        val suggestions=remember(d,LocalDate.now()) { subscriptions(d) }
        if(suggestions.isEmpty()) Text("Для распознавания нужны три ежемесячных списания.",color=muted)
        for(s in suggestions) {
            val existing=d.recurring.find { !it.income && it.name.equals(s.name,true) }
            Text(s.name+" · "+display(d,s.amount))
            if(s.old!=s.amount) {
                val diff=s.amount-s.old
                Text(if(d.hideAmounts) "Стоимость изменилась" else
                    "Было "+display(d,s.old)+" · "+(if(diff>0) "+" else "")+display(d,diff)+" в месяц",color=muted)
                if(!d.hideAmounts && diff>0) Label("За год дополнительно "+display(d,diff*12))
            }
            Text("Следующее списание · "+dateText(s.next),color=muted)
            if(existing==null || existing.next!=s.next || existing.amount!=s.amount)
                OutlinedButton(onClick={accept(s)}) { Text(if(existing==null) "Добавить в план" else "Обновить в плане") }
        }
    }
}
