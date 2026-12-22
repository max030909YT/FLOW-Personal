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
    val selected=remember { mutableStateListOf(true,false,false) }
    val opening=remember { mutableStateListOf("0","0","0") }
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
            Text("Тестовая версия. База не зашифрована, блокировка отсутствует. Используйте вымышленные данные. Автоучёт уведомлений поддерживает RUB.",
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
@Composable fun PeriodPicker(period: String,set: (String)->Unit) {
    val scale=LocalDensity.current.fontScale
    if(scale>1.3f) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("День","Неделя","Месяц","Год").forEach { FlowChip(period==it,{set(it)},it) }
        }
        return
    }
    val shape=RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(subColor).padding(4.dp)) {
        listOf("День","Неделя","Месяц","Год").forEach { p ->
            Box(Modifier.weight(1f).heightIn(min=44.dp).clip(RoundedCornerShape(14.dp))
                .background(if(period==p) cardColor else Color.Transparent)
                .selectable(selected=period==p,role=Role.RadioButton,onClick={ set(p) })
                .padding(horizontal=3.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
                Text(p,color=if(period==p) textColor else muted,fontSize=14.sp,
                    fontWeight=if(period==p) FontWeight.SemiBold else FontWeight.Medium)
            }
        }
    }
}
@Composable fun Overview(d: FlowData,period: String,setPeriod: (String)->Unit,open: (String)->Unit,profile: ()->Unit) {
    val upcoming=d.recurring.filter { !it.income && !it.paused && it.next >= startOf("День") && it.next < System.currentTimeMillis()+30L*86400000 }
    val free=total(d)-reserved(d)-upcoming.sumOf { it.amount }
    val recent=d.entries.filter { !it.hidden }.sortedByDescending { it.date }.take(if(d.compact) 1 else 3)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(horizontal=20.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Общий баланс",color=muted,fontSize=15.sp,fontWeight=FontWeight.Medium)
            Text(display(d,total(d)),fontSize=40.sp,fontWeight=FontWeight.Medium,color=textColor,letterSpacing=(-1).sp)
            TextButton(onClick={open("Счета")},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) {
                Text("Расчётный · ${d.accounts.size} сч.",color=muted,fontSize=14.sp)
                Spacer(Modifier.width(4.dp)); FlowSymbol("Далее",muted,Modifier.size(16.dp))
            }
            BalanceChart(d,period)
            PeriodPicker(period,setPeriod)
        }
        DestinationGrid(open)
        CardBox {
            Text("Свободные средства",fontSize=16.sp,fontWeight=FontWeight.Medium,color=textColor)
            Text(display(d,free),fontSize=26.sp,fontWeight=FontWeight.Medium,color=textColor)
            Text("После резерва и платежей на 30 дней",color=muted,fontSize=14.sp)
            TextButton(onClick={open("Планы")},contentPadding=PaddingValues(horizontal=0.dp,vertical=4.dp)) { Text("Бюджеты и платежи  ›") }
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
                    Text(display(d,balance(account,d.entries)),fontSize=25.sp)
                }
            }
        } else {
            TextButton(onClick={select("")}) { Text("‹  Все счета") }
            CardBox {
                Label(a.name)
                Text(display(d,balance(a,d.entries)),fontSize=30.sp)
                BalanceChart(d,"Месяц",a)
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
        Box(Modifier.size(40.dp).background(subColor,RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center) {
            Text(when(e.kind) { "IN","REFUND" -> "↓"; "TRANSFER" -> "↔"; else -> "↑" },fontSize=20.sp,color=textColor)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title,fontWeight=FontWeight.Medium,fontSize=16.sp,maxLines=2,color=textColor)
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
    kind: String,setKind: (String)->Unit,edit: (Entry)->Unit) {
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
        item { Heading("Операции") }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Selector("Банк",bank,listOf("Все банки")+d.accounts.map { it.name },setBank)
                Selector("Категория",cat,listOf("Все категории")+d.categories,setCat)
                Selector("Тип",kind,listOf("Все типы","На проверке","Доход","Расход","Перевод","Возврат","Удержание","Отмена"),setKind)
                Selector("Период",period,listOf("Всё время","7 дней","Месяц","Год")) { period=it }
                Selector("Сумма",range,listOf("Любая сумма","До 1 000","От 1 000")) { range=it }
            }
        }
        if(entries.isEmpty()) item { Text("Операций пока нет. Подключите банковские уведомления в профиле.",color=Color.Gray) }
        entries.groupBy { dateText(it.date) }.forEach { (day,list) ->
            item { Label(day) }
            items(list,key={it.id}) { e -> EntryRow(d,e) { edit(e) } }
        }
    }
}
fun kindNameLocal(k: String) = mapOf("IN" to "Доход","OUT" to "Расход","TRANSFER" to "Перевод","HOLD" to "Удержание",
    "REFUND" to "Возврат","CANCEL" to "Отмена","UNKNOWN" to "На проверке")[k] ?: k
@Composable fun AnalyticsView(d: FlowData,period: String,setPeriod: (String)->Unit) {
    val entries=d.entries.filter { !it.hidden && it.date>=startOf(period) }
    val income=entries.filter { it.kind=="IN" }.sumOf { it.amount }
    val expense=entries.filter { it.kind=="OUT" || it.kind=="HOLD" }.sumOf { it.amount }-entries.filter { it.kind=="REFUND" }.sumOf { it.amount }
    val groups=entries.filter { it.kind=="OUT" || it.kind=="HOLD" }.groupBy { it.category }.mapValues { it.value.sumOf { e -> e.amount } }.toList().sortedByDescending { it.second }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        PeriodPicker(period,setPeriod)
        CardBox {
            Label("ФИНАНСОВЫЙ РЕЗУЛЬТАТ")
            Text(display(d,income-expense),fontSize=28.sp)
            Text("Доходы  ·  "+display(d,income))
            Text("Чистые расходы  ·  "+display(d,expense))
            BalanceChart(d,period)
        }
        CardBox {
            Heading("Расходы по категориям")
            if(groups.isEmpty()) Text("Нет данных",color=Color.Gray)
            groups.forEach { (cat,n) ->
                Text(cat+"  ·  "+display(d,n))
                if(!d.hideAmounts) LinearProgressIndicator(progress={ (n.toFloat()/(groups.firstOrNull()?.second ?: 1L).coerceAtLeast(1)).coerceIn(0f,1f) },
                    modifier=Modifier.fillMaxWidth())
            }
        }
        CardBox {
            Label("ПРОГНОЗ")
            val days=LocalDate.now().dayOfMonth.toLong()
            val month=d.entries.filter { !it.hidden && it.date>=startOf("Месяц") && it.kind=="OUT" }.sumOf { it.amount }
            listOf(7,30,90).forEach { Text("$it дн.  ·  "+display(d,month/days*it)) }
            Text("Оценка по среднему расходу текущего месяца.",color=Color.Gray,fontSize=12.sp)
        }
        CardBox {
            Heading("Финансовый помощник")
            val recent=d.entries.filter { !it.hidden && it.date>=startOf("Месяц") }
            val income=recent.filter { it.kind=="IN" }.sumOf { it.amount }
            val expense=recent.filter { it.kind=="OUT" }.sumOf { it.amount }-recent.filter { it.kind=="REFUND" }.sumOf { it.amount }
            Text(if(recent.isEmpty()) "Для прогноза нужны операции за текущий месяц." else if(expense>income)
                "Расходы месяца превышают доходы. Проверьте крупнейшие категории." else "Доходы месяца покрывают учтённые расходы.",
                color=muted,fontSize=15.sp)
        }
    }
}
@Composable fun PlansView(d: FlowData,addBudget: ()->Unit,addRecurring: ()->Unit,editBudget: (Budget)->Unit,toggle: (Recurring)->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading("Бюджеты")
        Button(onClick=addBudget) { Text("Установить бюджет") }
        d.budgets.forEach { b ->
            val spent=d.entries.filter { !it.hidden && it.date>=startOf("Месяц") && (it.kind=="OUT" || it.kind=="HOLD") &&
                (b.category=="Общий" || it.category==b.category) }.sumOf { it.amount }
            CardBox(Modifier.clickable { editBudget(b) }) {
                Heading(b.category)
                Text(display(d,spent)+" / "+display(d,b.limit))
                if(!d.hideAmounts) LinearProgressIndicator(progress={ (spent.toFloat()/b.limit).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
            }
        }
        Heading("Регулярные платежи")
        Button(onClick=addRecurring) { Text("Добавить платёж") }
        d.recurring.sortedBy { it.next }.forEach { r ->
            CardBox {
                Text(r.name,fontSize=19.sp)
                Text((if(r.income) "Поступление" else "Списание")+" · "+dateText(r.next))
                Text(display(d,r.amount))
                TextButton(onClick={toggle(r)}) { Text(if(r.paused) "Возобновить в плане" else "Пауза в плане") }
            }
        }
        Text("Пауза меняет только план в FLOW.",color=Color.Gray,fontSize=12.sp)
    }
}
@Composable fun GoalsView(d: FlowData,add: ()->Unit,contribute: (Goal)->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading("Цели накоплений")
        Text("Взносы учитываются внутри FLOW и не переводят деньги.",color=Color.Gray)
        Button(onClick=add) { Text("Новая цель") }
        d.goals.forEach { g ->
            CardBox {
                Heading(g.name)
                Text(display(d,g.saved)+" / "+display(d,g.target))
                if(!d.hideAmounts) LinearProgressIndicator(progress={ (g.saved.toFloat()/g.target).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                if(g.due>0) Text("До "+dateText(g.due),color=Color.Gray)
                TextButton(onClick={contribute(g)}) { Text("Учесть взнос") }
            }
        }
    }
}
@Composable fun ProfileView(d: FlowData,access: ()->Unit,export: ()->Unit,light: ()->Unit,compact: ()->Unit,
    reserve: ()->Unit,category: ()->Unit,rule: ()->Unit,privacy: ()->Unit,addBank: ()->Unit,exportExcel: ()->Unit,
    glassSettings: ()->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=navClearance()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        CardBox { Heading(d.name); Text("${d.age} · ${d.currency}") }
        CardBox {
            Heading("Подключение")
            Text("Для учёта разрешите FLOW читать системные уведомления выбранных банков.",color=muted,fontSize=15.sp)
            Button(onClick=access) { Text("Доступ к уведомлениям") }
            TextButton(onClick=addBank) { Text("Добавить банк") }
        }
        CardBox {
            Heading("Оформление")
            SettingRow("Тема",if(d.light) "Светлая" else "Тёмная",light)
            HorizontalDivider(color=muted.copy(alpha=.18f))
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("Компактный обзор",Modifier.weight(1f),fontSize=16.sp)
                Switch(checked=d.compact,onCheckedChange={ compact() })
            }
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
            SettingRow("Экспорт CSV","",export)
            HorizontalDivider(color=muted.copy(alpha=.18f))
            SettingRow("Экспорт Excel","",exportExcel)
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

