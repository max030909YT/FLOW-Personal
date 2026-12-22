package personal.flow

import java.time.*

internal val moscow = ZoneId.of("Europe/Moscow")

internal fun nextBrief(now: Instant): Instant {
    val local = now.atZone(moscow)
    val today = local.toLocalDate().atTime(6,0).atZone(moscow)
    return (if (local < today) today else today.plusDays(1)).toInstant()
}

internal class Advisor(d: FlowData, now: ZonedDateTime = ZonedDateTime.now()) {
    val plan = MonthlyPlan(d,now)
    private val current = d.copy(entries=d.entries.filter { !it.hidden && it.date<=now.toInstant().toEpochMilli() })
    private val month = PeriodComparison(current.entries,"Месяц",now).current
    private val spending = Spending(current,now)
    val balance = total(current)
    val afterBills = balance-plan.due
    val trend = when {
        plan.days==1 -> balance
        spending.days<7 -> null
        else -> balance-spending.estimate(plan.days-1)
    }
    val incomeMonths = current.entries.asSequence().filter { it.kind=="IN" && !it.review }
        .map { YearMonth.from(it.day(now.zone)) }
        .filter { it>=plan.month.minusMonths(3) && it<plan.month }.distinct().count()
    val result = month.result
    val ratio = if(month.income>0 && month.expense>=0)
        "%.0f%%".format(month.expense*100.0/month.income) else null
    val unusual = spending.unusual(month.entries).firstOrNull()?.first
    val reserveGap = (plan.reserve+current.goals.sumOf { it.saved }-afterBills).coerceAtLeast(0)
    val advice = when {
        d.accounts.isEmpty() -> "Добавьте счёт, чтобы оценить доступный остаток."
        afterBills<0 -> "Баланса не хватит на списания. Проверьте даты в календаре платежей."
        reserveGap>0 -> "После списаний не хватит средств на резерв и цели. Проверьте план платежей."
        plan.limits.any { it.spent>=it.cap } -> "Лимит исчерпан. Откройте «Планы» и проверьте бюджеты."
        unusual!=null -> "Проверьте необычное списание в разделе «Необычные расходы»."
        trend!=null && trend<0 -> "При таком темпе баланс станет отрицательным. Сверяйте расходы с дневным лимитом."
        month.entries.isEmpty() -> "В этом месяце пока нет операций для анализа."
        result<0 -> "Расходы выше поступлений. Начните с самой крупной категории месяца."
        plan.reserve==0L -> "Резерв не задан. Его можно настроить в профиле."
        else -> "Текущий баланс покрывает запланированные списания, резерв и цели."
    }

    fun summary(d:FlowData):String = if(d.hideAmounts) "Утренняя сводка готова. Откройте FLOW."
        else "На сегодня "+display(d,plan.daily)+" · к оплате до конца месяца "+display(d,plan.due)+". "+advice
}
