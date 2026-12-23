package personal.flow

import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class Tile(val title:String,val section:String) {
    BALANCE("Баланс","Счета"),
    DAILY("Свободно сегодня","Обзор"),
    EXPENSE("Расходы за месяц","Аналитика"),
    SAVINGS("Накопления","Накопления"),
    PAYMENT("Ближайший платёж","Планы"),
    RESERVE("Резерв","Обзор"), ADD("Операция","Операции")
}

internal data class WidgetText(val value:String,val note:String,val visible:Boolean=true)

internal fun widgetText(tile:Tile,d:FlowData,show:Boolean,now:ZonedDateTime):WidgetText {
    if(d.name.isBlank()) return WidgetText("FLOW","Открыть приложение",false)
    if(tile==Tile.ADD) return WidgetText("＋","Добавить операцию",false)
    if(!show || d.hideAmounts) return WidgetText("••••","Суммы скрыты",false)
    fun format(n:Long)=money(n,d.currency)
    return when(tile) {
        Tile.RESERVE -> WidgetText(format(reserved(d)),"Защищённая сумма")
        Tile.ADD -> WidgetText("＋","Добавить операцию",false)
        Tile.BALANCE -> WidgetText(format(total(d)),"Все счета")
        Tile.DAILY -> {
            val plan=MonthlyPlan(d,now)
            WidgetText(format(plan.daily),"До конца месяца · "+plan.days+"\u00A0дн.")
        }
        Tile.EXPENSE -> {
            val month=PeriodComparison(d.entries,"Месяц",now).current
            WidgetText(format(month.expense),"С учётом возвратов")
        }
        Tile.SAVINGS -> {
            val goal=d.goals.sumOf { it.target }
            val saved=d.goals.sumOf { it.saved }
            if(goal<=0) WidgetText("—","Создать цель")
            else WidgetText(format(saved), (saved*100.0/goal).toInt().toString()+"% из "+format(goal))
        }
        Tile.PAYMENT -> {
            val today=now.toLocalDate()
            val start=today.atStartOfDay(now.zone).toInstant().toEpochMilli()
            val next=d.recurring.filter { !it.paused && !it.income && it.next>=start }.minByOrNull { it.next }
                ?: return WidgetText("—","Нет платежей")
            val day=Instant.ofEpochMilli(next.next).atZone(now.zone).toLocalDate()
            val date=when(day) {
                today -> "Сегодня"
                today.plusDays(1) -> "Завтра"
                else -> day.format(DateTimeFormatter.ofPattern("d MMM",Locale.forLanguageTag("ru")))
            }
            WidgetText(format(next.amount),date+" · "+next.name)
        }
    }
}

internal fun widgetsChanged(old:FlowData,new:FlowData):Boolean {
    if(old.light!=new.light || old.hideAmounts!=new.hideAmounts || old.name.isBlank()!=new.name.isBlank()) return true
    if(new.hideAmounts) return false
    return old.entries!=new.entries || old.accounts!=new.accounts || old.currency!=new.currency ||
        old.goals!=new.goals || old.recurring!=new.recurring || old.budgets!=new.budgets ||
        old.reserve!=new.reserve || old.reservePercent!=new.reservePercent
}
