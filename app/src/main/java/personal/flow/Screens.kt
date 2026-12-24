package personal.flow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.activity.compose.BackHandler
import androidx.compose.material3.*
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId

@Composable private fun navClearance() = (96 + ((LocalDensity.current.fontScale-1f).coerceAtLeast(0f)*40).toInt()).dp

@Composable fun Onboarding(done: (String,Int,String,List<Account>)->Unit) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("RUB") }
    val selected=remember { banks.indices.map { it==0 }.toMutableStateList() }
    val opening=remember { banks.map { "0" }.toMutableStateList() }
    var error by remember { mutableStateOf("") }
    val focus=LocalFocusManager.current
    BackHandler(enabled=step>0) { step=0; error=""; focus.clearFocus() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            FlowMark(textColor)
            Text("FLOW Personal",color=textColor,fontSize=20.sp,fontWeight=FontWeight.SemiBold)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            for(i in 0..1) Spacer(Modifier.weight(1f).height(3.dp).background(
                if(i<=step) textColor else subColor,RoundedCornerShape(4.dp)))
        }
        Text("Шаг ${step+1} из 2",color=muted,fontSize=14.sp)
        Text(if(step==0) "Создайте профиль" else "Добавьте счета",color=textColor,fontSize=30.sp,fontWeight=FontWeight.SemiBold)
        val guard=LocalGuard.current
        if(step==0) TextButton(onClick={guard.panel="restore"}) { Text("Восстановить из копии") }
        if(step==0) {
            Text("Профиль хранится на этом устройстве.",color=muted,fontSize=16.sp)
            OutlinedTextField(name,{name=it},label={Text("Имя")},modifier=Modifier.fillMaxWidth(),singleLine=true,
                shape=RoundedCornerShape(16.dp))
            OutlinedTextField(age,{age=it.filter(Char::isDigit).take(3)},label={Text("Возраст")},modifier=Modifier.fillMaxWidth(),
                singleLine=true,shape=RoundedCornerShape(16.dp))
        } else {
            Text("Выберите валюту и укажите начальный баланс каждого счёта.",color=muted,fontSize=16.sp)
            Heading("Валюта")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("RUB","UAH","USD","EUR").forEach { FlowChip(currency==it,{currency=it},it) }
            }
            Heading("Банки")
            banks.forEachIndexed { i,b ->
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp)
                        .toggleable(value=selected[i],role=Role.Checkbox,onValueChange={selected[i]=it}),
                        verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(selected[i],onCheckedChange=null)
                        Spacer(Modifier.width(12.dp))
                        Text(b,color=textColor,fontSize=16.sp)
                    }
                    if(selected[i]) OutlinedTextField(opening[i],{opening[i]=it},label={Text("Баланс · $currency")},
                        modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(16.dp))
                }
            }
            Text("Данные хранятся на устройстве в зашифрованном виде. PIN можно включить в профиле. Автоучёт уведомлений работает для RUB.",
                color=muted,fontSize=14.sp)
        }
        error.takeIf { it.isNotBlank() }?.let { Text(it,color=textColor,fontSize=14.sp,fontWeight=FontWeight.Medium) }
        Button(onClick={
            val a=age.toIntOrNull()
            val chosen=banks.indices.filter { selected[it] }
            if(step==0) {
                if(name.isBlank() || a==null || a !in 1..120) error="Введите имя и возраст от 1 до 120."
                else { error=""; focus.clearFocus(); step=1 }
            } else if(a==null || chosen.isEmpty() || chosen.any { minor(opening[it])==null }) error="Выберите банк и проверьте балансы."
            else done(name.trim(),a,currency,chosen.map { Account(name=banks[it],opening=minor(opening[it])!!) })
        },modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text(if(step==0) "Продолжить" else "Начать") }
        if(step>0) TextButton(onClick={step=0; error=""; focus.clearFocus()},modifier=Modifier.fillMaxWidth()) { Text("Назад") }
    }
}
fun startOf(period: String): Long {
    val now=LocalDate.now()
    val date=when(period) { "День" -> now; "Неделя" -> now.minusDays(6); "Год" -> now.withDayOfYear(1); else -> now.withDayOfMonth(1) }
    return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
fun chartValues(d: FlowData, since: Long, account: Account? = null): List<Long> {
    val accounts=if(account==null) d.accounts else listOf(account)
    val entries=d.entries.sortedBy { it.date }
    var v=accounts.sumOf { it.opening } + entries.filter { it.date < since }.sumOf { e -> accounts.sumOf { delta(e,it.id) } }
    val result=mutableListOf(v)
    entries.filter { it.date >= since }.forEach { e -> v+=accounts.sumOf { delta(e,it.id) }; result.add(v) }
    return if(result.size>150) result.takeLast(150) else result
}
fun display(d: FlowData,n: Long) = if(d.hideAmounts) "••••••" else money(n,d.currency)
@Composable fun Overview(d: FlowData,period: String,setPeriod: (String)->Unit,open: (String)->Unit,profile: ()->Unit) {
    val today=LocalDate.now()
    val upcoming=remember(d.recurring,today) { d.calendar(today,today.plusDays(29),ZoneId.systemDefault()).filterNot { it.income } }
    val free=total(d)-reserved(d)-d.goals.sumOf { it.saved }-upcoming.sumOf { it.amount }
    val recent=d.entries.filter { !it.hidden }.sortedByDescending { it.date }.take(if(d.compact) 1 else 3)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(horizontal=20.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(20.dp)) {
        BalanceHero(d,free,open)
        DestinationGrid(d,open)
        DailyCard(d,MonthlyPlan(d))
        ChartGlass(d) {
            Heading("Динамика баланса")
            PeriodPicker(d,period,setPeriod)
            BalanceChart(d,period)
        }
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Heading("Последние операции")
                Spacer(Modifier.weight(1f))
                if(recent.isNotEmpty()) TextButton(onClick={open("Операции")}) { Text("Все") }
            }
            if(recent.isEmpty()) CardBox {
                Text("Пока нет операций",fontSize=16.sp,fontWeight=FontWeight.Medium)
                Text("Подключите уведомления банка в профиле, чтобы видеть операции здесь.",color=muted,fontSize=14.sp)
                TextButton(onClick=profile,contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) { Text("Открыть профиль  ›") }
            } else recent.forEach { EntryRow(d,it) { open("Операции") } }
        }
    }
}
@Composable fun AccountsView(d: FlowData,selected: String,select: (String)->Unit,reconcile: (Account)->Unit,cash: (Account)->Unit,
    primary: (Account)->Unit,edit: (Entry)->Unit) {
    val a=d.accounts.find { it.id==selected }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(a==null) {
            Text("Все подключённые счета",color=muted,fontSize=15.sp)
            d.accounts.sortedBy { if(it.id==d.mainAccount) 0 else 1 }.forEach { account ->
                CardBox(Modifier.clickable { select(account.id) }) {
                    Label(if(account.id==d.mainAccount) "ОСНОВНОЙ СЧЁТ" else "СЧЁТ")
                    Text(account.name+"  ›",fontSize=20.sp,fontWeight=FontWeight.Medium)
                    Text(key(account.id) { animatedAmount(d,balance(account,d.entries)) },fontSize=25.sp)
                }
            }
        } else {
            TextButton(onClick={select("")}) { Text("‹  Все счета") }
            ChartGlass(d) {
                Label(a.name)
                Text(key(a.id) { animatedAmount(d,balance(a,d.entries)) },fontSize=30.sp)
                BalanceChart(d,"Месяц",a)
                val point=remember(d.entries,a) { d.checkpoint(a) }
                if(point==null) Label("Расчётный баланс · без сверки") else {
                    Label((if(point.manual) "Сверено" else "По уведомлению")+" · "+dateText(point.time))
                    Text(display(d,point.amount))
                    if(point.difference!=0L) Text("Расхождение на дату сверки  "+display(d,point.difference))
                    else if(System.currentTimeMillis()-point.time>7L*86400000) Label("Сверка старше недели")
                }
                TextButton(onClick={reconcile(a)}) { Text("Сверить баланс") }
                if(a.name=="Наличные") TextButton(onClick={cash(a)}) { Text("Пополнить наличными") }
                if(a.id!=d.mainAccount) TextButton(onClick={primary(a)}) { Text("Сделать основным") }
            }
            Heading("История")
            val entries=d.entries.filter { !it.hidden && (it.account==a.id || it.to==a.id) }.sortedByDescending { it.date }
            if(entries.isEmpty()) Text("Операций по этому счёту пока нет.",color=muted,fontSize=15.sp)
            entries.forEach { EntryRow(d,it) { edit(it) } }
        }
    }
}
@Composable fun EntryRow(d: FlowData,e: Entry,click: (()->Unit)?) {
    val base=Modifier.fillMaxWidth().background(cardColor,RoundedCornerShape(16.dp))
    Row((if(click!=null) base.clickable(onClick=click) else base).padding(12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(subColor,RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
            Text(when(e.kind) { "ADJUST" -> "≡"; "OUT" -> merchantName(e.title).take(1).uppercase().ifEmpty { "↑" }; "IN","REFUND" -> "↓"; "TRANSFER" -> "↔"; else -> "↑" },fontSize=20.sp,color=textColor)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if(d.hideAmounts) e.category else e.title,fontWeight=FontWeight.Medium,fontSize=16.sp,maxLines=2,color=textColor)
            Text((if(e.hidden) "Дубль · " else if(e.review) "Проверка · " else "")+e.category+" · "+(d.accounts.find { it.id==e.account }?.name ?: "")+(if(e.kind=="TRANSFER") " → "+d.accounts.find { it.id==e.to }?.name else ""),
                color=muted,fontSize=14.sp,maxLines=2)
        }
        Text((if(e.kind=="IN" || e.kind=="REFUND") "+ " else if(e.kind=="OUT" || e.kind=="HOLD") "− " else "")+display(d,e.amount),
            fontSize=15.sp,fontWeight=FontWeight.Medium,color=textColor)
    }
}
@Composable fun Selector(label: String,value: String,options: List<String>,set: (String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={expanded=true}) { Text(value) }
        DropdownMenu(expanded,{expanded=false}) {
            options.forEach { DropdownMenuItem(text={Text(it)},onClick={set(it); expanded=false}) }
        }
    }
}
@Composable fun OperationsView(d: FlowData,bank: String,setBank: (String)->Unit,cat: String,setCat: (String)->Unit,
    kind: String,setKind: (String)->Unit,edit: (Entry)->Unit,add:()->Unit) {
    var period by remember { mutableStateOf("Всё время") }
    var range by remember { mutableStateOf("Любая сумма") }
    val since=when(period) { "7 дней" -> startOf("Неделя"); "Месяц" -> startOf("Месяц"); "Год" -> startOf("Год"); else -> 0L }
    val entries=d.entries.filter {
        (bank=="Все банки" || d.accounts.find { a -> a.name==bank && (a.id==it.account || a.id==it.to) }!=null) &&
        (cat=="Все категории" || it.category==cat) &&
        (kind=="Все типы" || kind=="На проверке" && (it.review || it.hidden) || kindNameLocal(it.kind)==kind) &&
        (!it.hidden || kind=="На проверке") && it.date>=since &&
        (range=="Любая сумма" || range=="До 1 000" && it.amount<=100000 || range=="От 1 000" && it.amount>=100000)
    }.sortedByDescending { it.date }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp),contentPadding=PaddingValues(bottom=navClearance()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { Heading("Операции"); TextButton(onClick=add) { Text("＋ Добавить") } } }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Selector("Банк",bank,listOf("Все банки")+d.accounts.map { it.name },setBank)
                Selector("Категория",cat,listOf("Все категории")+d.categories,setCat)
                Selector("Тип",kind,listOf("Все типы","На проверке","Доход","Расход","Перевод","Возврат","Удержание","Отмена","Сверка"),setKind)
                Selector("Период",period,listOf("Всё время","7 дней","Месяц","Год")) { period=it }
                Selector("Сумма",range,listOf("Любая сумма","До 1 000","От 1 000")) { range=it }
            }
        }
        if(entries.isEmpty()) item { Text("Операций пока нет. Подключите банковские уведомления в профиле.",color=muted) }
        entries.groupBy { dateText(it.date) }.forEach { (day,list) ->
            item { Label(day) }
            items(list,key={it.id}) { e -> EntryRow(d,e) { edit(e) } }
        }
    }
}
fun kindNameLocal(k: String) = mapOf("ADJUST" to "Сверка","IN" to "Доход","OUT" to "Расход","TRANSFER" to "Перевод","HOLD" to "Удержание",
    "REFUND" to "Возврат","CANCEL" to "Отмена","UNKNOWN" to "На проверке")[k] ?: k
@Composable fun AnalyticsView(d: FlowData,period: String,setPeriod: (String)->Unit) {
    val comparison = remember(d.entries,period,LocalDate.now()) { PeriodComparison(d.entries,period) }
    val entries = comparison.current.entries
    val income = comparison.current.income
    val expense = comparison.current.expense
    val groups=entries.filter { it.kind=="OUT" || it.kind=="HOLD" }.groupBy { it.category }.mapValues { it.value.sumOf { e -> e.amount } }.toList().sortedByDescending { it.second }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(FlowStyle.inset),verticalArrangement=Arrangement.spacedBy(FlowStyle.gap)) {
        AdvisorCard(d)
        InsightCard(d)
        PeriodPicker(d,period,setPeriod)
        ChartGlass(d) {
            Label("ФИНАНСОВЫЙ РЕЗУЛЬТАТ")
            Text(display(d,income-expense),fontSize=28.sp)
            Text("Доходы  ·  "+display(d,income))
            Text("Чистые расходы  ·  "+display(d,expense))
            BalanceChart(d,period)
        }
        CardBox {
            Heading("Сравнение периодов")
            val previous = comparison.previous
            Text("Прошлый период · " + comparison.previousLabel, color=muted, fontSize=12.sp)
            if (previous.entries.isEmpty()) {
                Text("За прошлый период нет операций для сравнения.", color=muted)
            } else {
                listOf(
                    Triple("Доходы", previous.income, income),
                    Triple("Чистые расходы", previous.expense, expense),
                    Triple("Результат", previous.result, income-expense)
                ).forEach { (label, old, current) ->
                    val diff = current - old
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label)
                            Text("Было " + display(d,old), color=muted, fontSize=12.sp)
                        }
                        Text((if (!d.hideAmounts && diff>0) "+" else "") + display(d,diff))
                    }
                }
            }
        }
        CardBox {
            Heading("Расходы по категориям")
            if(groups.isEmpty()) Text("Нет данных",color=muted)
            groups.forEach { (cat,n) ->
                Text(cat+"  ·  "+display(d,n))
                if(!d.hideAmounts) LinearProgressIndicator(progress={ (n.toFloat()/(groups.firstOrNull()?.second ?: 1L).coerceAtLeast(1)).coerceIn(0f,1f) },
                    modifier=Modifier.fillMaxWidth())
            }
        }
        val today = LocalDate.now()
        val stats = remember(d, today) { Spending(d, java.time.ZonedDateTime.now()) }
        ExpenseCalendar(d, stats, today)
        CardBox {
            Heading("Необычные расходы")
            Text("От трёх медианных сумм по 5–20 предыдущим покупкам в категории.",color=muted,fontSize=13.sp)
            val unusual = stats.unusual(entries)
            if (unusual.isEmpty()) Text("Нет совпадений за период",color=muted)
            unusual.forEach { (entry, median) ->
                Text(entry.category+" · "+dateText(entry.date))
                Text(display(d,entry.amount)+"  ·  обычно "+display(d,median),color=muted)
            }
        }
        CardBox {
            Heading("Прогноз расходов")
            Text(if(stats.days==0L) "Нет расходов за последние 30 дней." else
                "Среднее за ${stats.days} дн. с учётом удержаний. Платежи показаны отдельно и не прибавлены к оценке.",
                color=muted,fontSize=13.sp)
            listOf(7,30,90).forEach { days ->
                Text("$days дн.  ·  "+if(stats.days==0L) "Нет оценки" else display(d,stats.estimate(days)))
                Text("Ближайшие списания  ·  "+display(d,stats.scheduled(days)),color=muted,fontSize=13.sp)
            }
        }
    }
}
@Composable internal fun PlansView(d: FlowData,accept:(Subscription)->Unit,addBudget: ()->Unit,schedule: (Recurring?)->Unit,editBudget: (Budget)->Unit,updatePlan: (Recurring)->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(FlowStyle.inset),verticalArrangement=Arrangement.spacedBy(FlowStyle.gap)) {
        val plan = MonthlyPlan(d)
        ForecastCard(d,plan.today)
        DailyCard(d,plan)
        ChartGlass(d) {
            Heading("Бюджеты")
            Alerts(d,plan)
            OutlinedButton(onClick=addBudget) { Text("Установить бюджет") }
        }
        plan.limits.forEach { state ->
            val b = state.budget
            ChartGlass(d) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Heading(b.category) }
                    TextButton(onClick={editBudget(b)}) { Text("Изменить") }
                }
                Text(display(d,state.spent)+" / "+display(d,state.cap))
                if(!d.hideAmounts) LinearProgressIndicator(progress={ (state.spent.toFloat()/state.cap).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                if (b.rollFrom.isNotEmpty()) Text("Перенесено · "+display(d,b.carry),color=muted)
                Text(if(state.spent>state.cap) "Превышение · "+display(d,state.spent-state.cap)
                    else "Осталось · "+display(d,state.cap-state.spent))
            }
        }
        SubscriptionPanel(d,accept)
        ExpenseCalendar(d,null,plan.today)
        Heading("Платежи и поступления")
        Button(onClick={schedule(null)}) { Text("Добавить в план") }
        val zone=ZoneId.systemDefault()
        d.recurring.sortedBy { it.firstDue(plan.today,zone)?.next ?: Long.MAX_VALUE }.forEach { r ->
            key(r.id) { ScheduleRow(d,r,plan.today,{schedule(r)},updatePlan) }
        }
        Text("Пауза меняет только план в FLOW.",color=muted,fontSize=12.sp)
    }
}
@Composable fun GoalsView(d: FlowData,add: ()->Unit,configure:(Goal)->Unit,contribute: (Goal)->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(FlowStyle.inset),verticalArrangement=Arrangement.spacedBy(FlowStyle.gap)) {
        ReserveCard(d)
        Label("Всего накоплено")
        Text(display(d,d.goals.sumOf { it.saved }),fontSize=34.sp,lineHeight=40.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1).sp)
        Text("Взносы учитываются внутри FLOW и не переводят деньги.",color=muted)
        Button(onClick=add) { Text("Новая цель") }
        d.goals.sortedByDescending { it.priority }.forEach { g ->
            CardBox {
                Heading(g.name)
                Text(display(d,g.saved)+" / "+display(d,g.target))
                if(!d.hideAmounts) LinearProgressIndicator(progress={ (g.saved.toFloat()/g.target).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                if(g.due>0) Text("До "+dateText(g.due),color=muted)
                monthlyGoal(g,LocalDate.now(),ZoneId.systemDefault())?.let {
                    Text("Взнос для цели в срок · "+display(d,it)+" в месяц")
                }
                Text("Приоритет · "+listOf("Низкий","Средний","Высокий")[g.priority-1])
                Text("Автовзнос · "+g.percent+"% новых поступлений")
                if(!d.hideAmounts && g.saved<g.target && g.percent>0) {
                    val forecast=goalForecast(d,g)
                    Text(if(forecast==null) "Недостаточно данных для прогноза" else
                        "Ориентир · "+dateText(forecast)+" по доходам за 90 дней",color=muted)
                }
                OutlinedButton(onClick={configure(g)}) { Text("Настроить накопления") }
                if(g.saved<g.target) TextButton(onClick={contribute(g)}) { Text("Учесть взнос") }
            }
        }
    }
}
@Composable fun ProfileView(d: FlowData,access: ()->Unit,export: ()->Unit,light: ()->Unit,compact: ()->Unit,
    reserve: ()->Unit,category: ()->Unit,rule: ()->Unit,privacy: ()->Unit,addBank: ()->Unit,exportExcel: ()->Unit,
    glassSettings: ()->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(FlowStyle.inset),verticalArrangement=Arrangement.spacedBy(FlowStyle.gap)) {
        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(64.dp).background(textColor,RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                Text(d.name.take(1).uppercase(),fontSize=26.sp,color=pageColor)
            }
            Column { Heading(d.name); Label("Личный профиль · "+d.currency) }
        }
        val guard=LocalGuard.current
        var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
        fun sensitive(action:()->Unit) {
            if(guard.faceSession) pending=action else action()
        }
        pending?.let { action ->
            PinConfirm(guard,"Подтвердите действие",onClose={pending=null}) { pending=null; action() }
        }
        CardBox {
            Heading("Безопасность")
            SettingRow("Настройки входа",when { guard.face -> "FlowID"; guard.biometric -> "Биометрия"; guard.active -> "PIN"; else -> "Настроить" }) { guard.panel="pin" }
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Создать копию","") { sensitive { guard.panel="backup" } }
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Восстановить из копии","") { sensitive { guard.panel="restore" } }
            Text("CSV и Excel сохраняются без шифрования.",color=muted,fontSize=12.sp)
        }
        CardBox {
            Heading("Подключение")
            Text("Для учёта разрешите FLOW читать системные уведомления выбранных банков.",color=muted,fontSize=15.sp)
            Button(onClick=access) { Text("Доступ к уведомлениям") }
            TextButton(onClick=addBank) { Text("Добавить банк") }
        }
        CardBox {
            Heading("Виджеты")
            val prefs=guard.host.getSharedPreferences("widgets",0)
            var show by remember { mutableStateOf(FlowWidget.visible(guard.host)) }
            DisposableEffect(prefs) {
                val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> show=FlowWidget.visible(guard.host) }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            SettingSwitch("Суммы на рабочем столе",show) { enable ->
                if(enable) sensitive { FlowWidget.visibility(guard.host,true) }
                else FlowWidget.visibility(guard.host,false)
            }
            Text(if(d.hideAmounts) "Суммы скрыты в FLOW и на виджетах." else
                "Добавьте виджет FLOW через меню рабочего стола. Суммы видны без входа в приложение. Нажмите глаз, чтобы скрыть их на всех виджетах.",color=muted,fontSize=13.sp,lineHeight=18.sp)
        }
        CardBox {
            Heading("Оформление")
            SettingRow("Тема",if(d.light) "Светлая" else "Тёмная",light)
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingSwitch("Компактный обзор",d.compact) { compact() }
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Жидкое стекло",when(d.glass.quality) {
                GlassQuality.AUTO -> "Авто"; GlassQuality.ECO -> "Экономный";
                GlassQuality.BALANCED -> "Обычный"; GlassQuality.HIGH -> "Высокий"
            },glassSettings)
        }
        CardBox {
            Heading("Настройки учёта")
            SettingRow("Защищённый резерв","",reserve)
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Создать категорию","",category)
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Правило категории","",rule)
        }
        CardBox {
            Heading("Данные")
            SettingRow("Экспорт CSV","") { sensitive(export) }
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Экспорт Excel","") { sensitive(exportExcel) }
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("О хранении данных","",privacy)
        }
    }
}
@Composable fun SettingRow(title: String, value: String, action: ()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(onClick=action).padding(vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),fontSize=16.sp,color=textColor)
        if(value.isNotEmpty()) Text(value,color=muted,fontSize=14.sp)
        FlowSymbol("Далее",muted,Modifier.size(20.dp))
    }
}



@Composable internal fun SettingSwitch(title:String,checked:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),fontSize=16.sp,color=textColor)
        Switch(checked=checked,onCheckedChange=change)
    }
}
