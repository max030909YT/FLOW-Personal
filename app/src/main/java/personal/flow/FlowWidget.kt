package personal.flow

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.graphics.Color
import android.os.Bundle

import android.view.View
import android.widget.RemoteViews
import java.time.ZonedDateTime

class ReserveWidget:FlowWidget()
class AddWidget:FlowWidget()
class BalanceWidget:FlowWidget()
class DailyWidget:FlowWidget()
class ExpenseWidget:FlowWidget()
class SavingsWidget:FlowWidget()
class PaymentWidget:FlowWidget()

open class FlowWidget:AppWidgetProvider() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action==HIDE) {
            visibility(context,false)
            return
        }
        when(intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> refresh(context,javaClass)
            else -> super.onReceive(context,intent)
        }
    }
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray) = refresh(c,javaClass)
    override fun onAppWidgetOptionsChanged(c:Context,m:AppWidgetManager,id:Int,opts:Bundle) = refresh(c,javaClass)

    companion object {
        private const val HIDE="personal.flow.HIDE_WIDGETS"
        private val providers=mapOf(
            BalanceWidget::class.java to Tile.BALANCE, DailyWidget::class.java to Tile.DAILY,
            ExpenseWidget::class.java to Tile.EXPENSE, SavingsWidget::class.java to Tile.SAVINGS,
            PaymentWidget::class.java to Tile.PAYMENT, ReserveWidget::class.java to Tile.RESERVE,
            AddWidget::class.java to Tile.ADD)
        fun visible(c:Context)=c.getSharedPreferences("widgets",0).getBoolean("visible",false)
        fun visibility(c:Context,show:Boolean) {
            c.getSharedPreferences("widgets",0).edit().putBoolean("visible",show).apply()
            refresh(c)
        }
        fun refresh(c:Context,only:Class<out FlowWidget>?=null) {
            val manager=AppWidgetManager.getInstance(c) ?: return
            val now=ZonedDateTime.now()
            val data by lazy { Store.get(c).data }
            val show=visible(c)
            for((provider,tile) in providers) {
                if(only!=null && provider!=only) continue
                val ids=manager.getAppWidgetIds(ComponentName(c,provider))
                if(ids.isEmpty()) continue
                val d=data
                manager.updateAppWidget(ids,render(c,tile,widgetText(tile,d,show,now),d.light))
            }
        }
        internal fun render(c:Context,tile:Tile,content:WidgetText,light:Boolean):RemoteViews {
            val ink=if(light) Color.rgb(22,23,26) else Color.WHITE
            val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open=Intent(c,MainActivity::class.java).putExtra("widget",tile.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val hide=Intent(c,BalanceWidget::class.java).setAction(HIDE)
            return RemoteViews(c.packageName,R.layout.flow_widget).apply {
                setInt(android.R.id.background,"setBackgroundResource",if(light) R.drawable.widget_frost else R.drawable.widget_glass)
                setTextViewText(R.id.widgetTitle,tile.title)
                setTextViewText(R.id.widgetAmount,content.value)
                setTextViewText(R.id.widgetNote,content.note)
                for(id in listOf(R.id.widgetTitle,R.id.widgetAmount,R.id.widgetNote)) setTextColor(id,ink)
                setInt(R.id.widgetMark,"setColorFilter",ink)
                setInt(R.id.widgetHide,"setColorFilter",ink)
                setViewVisibility(R.id.widgetHide,if(content.visible) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widgetMark,if(content.visible) View.INVISIBLE else View.VISIBLE)
                setOnClickPendingIntent(android.R.id.background,PendingIntent.getActivity(c,800+tile.ordinal,open,flags))
                setOnClickPendingIntent(R.id.widgetHide,PendingIntent.getBroadcast(c,810,hide,flags))
            }
        }
    }
}
