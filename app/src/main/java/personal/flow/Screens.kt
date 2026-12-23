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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId

@Composable fun Onboarding(done: (String,Int,String,List<Account>)->Unit) {
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("RUB") }
    val selected=remember { mutableStateListOf(true,false,false) }
    val opening=remember { mutableStateListOf("0","0","0") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(24.dp))
        Text("FLOW",color=Color.White,fontSize=34.sp,fontWeight=FontWeight.Bold,letterSpacing=5.sp)
        Label("PERSONAL FINANCE")
        Heading("Настройка профиля")
        Text("Данные остаются на устройстве. Укажите начальные балансы и подключите уведомления банков после настройки.",color=Color.Gray)
        Text("Тестовая версия. База не зашифрована, блокировка приложения пока отсутствует. Используйте вымышленные данные. Автоучёт уведомлений поддерживает RUB.",color=Color.Gray,fontSize=13.sp)
        OutlinedTextField(name,{name=it},label={Text("Имя")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(age,{age=it.filter(Char::isDigit).take(3)},label={Text("Возраст")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        Label("ВАЛЮТА")
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("RUB","UAH","USD","EUR").forEach { FlowChip(currency==it,{currency=it},it) }
        }
        Label("СЧЕТА")
        banks.forEachIndexed { i,b ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(selected[i],{selected[i]=it})
                Text(b,color=Color.White)
            }
            if(selected[i]) OutlinedTextField(opening[i],{opening[i]=it},label={Text("Начальный баланс · $currency")},
                modifier=Modifier.fillMaxWidth(),singleLine=true)
        }
        error.takeIf { it.isNotBlank() }?.let { Text(it,color=Color.White) }
        Button(onClick={
            val a=age.toIntOrNull()
            val chosen=banks.indices.filter { selected[it] }
            if(name.isBlank() || a==null || a !in 1..120 || chosen.isEmpty() || chosen.any { minor(opening[it])==null }) error="Проверьте профиль и балансы"
            else done(name.trim(),a,currency,chosen.map { Account(name=banks[it],opening=minor(opening[it])!!) })
        },modifier=Modifier.fillMaxWidth()) { Text("Начать") }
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
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf("День","Неделя","Месяц","Год").forEach { FlowChip(period==it,{set(it)},it) }
    }
}
@Composable fun Overview(d: FlowData,period: String,setPeriod: (String)->Unit,accounts: ()->Unit,plans: ()->Unit,analytics: ()->Unit) {
    val upcoming=d.recurring.filter { !it.income && !it.paused && it.next >= startOf("День") && it.next < System.currentTimeMillis()+30L*86400000 }
    val free=total(d)-reserved(d)-upcoming.sumOf { it.amount }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=96.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text("Обзор финансов",fontSize=28.sp,fontWeight=FontWeight.SemiBold)
        GlassHero(d.light) {
            Label("РАСЧЁТНЫЙ БАЛАНС")
            Text(display(d,total(d)),fontSize=38.sp,fontWeight=FontWeight.Medium,color=Color.Unspecified,letterSpacing=(-1).sp)
            TextButton(onClick=accounts) { Text("Все счета  ›") }
            if(!d.hideAmounts) LineChart(chartValues(d,startOf(period)))
            PeriodPicker(period,setPeriod)
        }
        CardBox {
            Label("СВОБОДНЫЕ СРЕДСТВА")
            Text(display(d,free),fontSize=27.sp,fontWeight=FontWeight.Medium)
            Text("После резерва и платежей на 30 дней",color=Color.Gray,fontSize=13.sp)
            TextButton(onClick=plans) { Text("Бюджеты и платежи  ›") }
        }
        if(!d.compact) {
            CardBox {
                Label("СЧЕТА")
                d.accounts.forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable { accounts() }.padding(vertical=5.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(a.name); Text(display(d,balance(a,d.entries)),fontWeight=FontWeight.Medium)
                    }
                }
            }
        }
        CardBox {
            Label("ФИНАНСОВЫЙ ПОМОЩНИК")
            val recent=d.entries.filter { !it.hidden && it.date>=startOf("Месяц") }
            val income=recent.filter { it.kind=="IN" }.sumOf { it.amount }
            val expense=recent.filter { it.kind=="OUT" }.sumOf { it.amount }-recent.filter { it.kind=="REFUND" }.sumOf { it.amount }
            Text(if(recent.isEmpty()) "Для прогноза нужны операции за текущий месяц." else if(expense>income)
                "Расходы месяца превышают доходы. Проверьте крупнейшие категории." else "Доходы месяца покрывают учтённые расходы.")
            TextButton(onClick=analytics) { Text("Открыть аналитику  ›") }
        }
    }
}
@Composable fun AccountsView(d: FlowData,selected: String,select: (String)->Unit,reconcile: (Account)->Unit,cash: (Account)->Unit,primary: (Account)->Unit) {
    val a=d.accounts.find { it.id==selected }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=96.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(a==null) {
            Heading("Банковские счета")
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
                if(!d.hideAmounts) LineChart(chartValues(d,startOf("Месяц"),a))
                TextButton(onClick={reconcile(a)}) { Text("Сверить баланс") }
                if(a.name=="Наличные") TextButton(onClick={cash(a)}) { Text("Пополнить наличными") }
                if(a.id!=d.mainAccount) TextButton(onClick={primary(a)}) { Text("Сделать основным") }
            }
            Heading("История")
            d.entries.filter { !it.hidden && (it.account==a.id || it.to==a.id) }.sortedByDescending { it.date }.forEach { EntryRow(d,it) {} }
        }
    }
}
@Composable fun EntryRow(d: FlowData,e: Entry,click: ()->Unit) {
    Row(Modifier.fillMaxWidth().background(if(d.light) Color.White else Color(0xFF25272A),RoundedCornerShape(16.dp))
        .clickable(onClick=click).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(Color.Gray.copy(alpha=.18f),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center) {
            Text(when(e.kind) { "IN","REFUND" -> "↓"; "TRANSFER" -> "↔"; else -> "↑" },fontSize=20.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title,fontWeight=FontWeight.Medium,maxLines=2)
            Text((if(e.hidden) "Дубль · " else if(e.review) "Проверка · " else "")+e.category+" · "+(d.accounts.find { it.id==e.account }?.name ?: ""),
                color=Color.Gray,fontSize=12.sp,maxLines=2)
        }
        Text((if(e.kind=="IN" || e.kind=="REFUND") "+ " else if(e.kind=="OUT" || e.kind=="HOLD") "− " else "")+display(d,e.amount),fontSize=14.sp)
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
        (bank=="Все банки" || d.accounts.find { a -> a.id==it.account }?.name==bank) &&
        (cat=="Все категории" || it.category==cat) &&
        (kind=="Все типы" || kind=="На проверке" && (it.review || it.hidden) || kindNameLocal(it.kind)==kind) &&
        (!it.hidden || kind=="На проверке") && it.date>=since &&
        (range=="Любая сумма" || range=="До 1 000" && it.amount<=100000 || range=="От 1 000" && it.amount>=100000)
    }.sortedByDescending { it.date }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp),contentPadding=PaddingValues(bottom=96.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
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
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=96.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading("Аналитика")
        PeriodPicker(period,setPeriod)
        CardBox {
            Label("ФИНАНСОВЫЙ РЕЗУЛЬТАТ")
            Text(display(d,income-expense),fontSize=28.sp)
            Text("Доходы  ·  "+display(d,income))
            Text("Чистые расходы  ·  "+display(d,expense))
            if(!d.hideAmounts) LineChart(chartValues(d,startOf(period)))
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
    }
}
@Composable fun PlansView(d: FlowData,addBudget: ()->Unit,addRecurring: ()->Unit,editBudget: (Budget)->Unit,toggle: (Recurring)->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=96.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading("Бюджеты и платежи")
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
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=96.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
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
    reserve: ()->Unit,category: ()->Unit,rule: ()->Unit,privacy: ()->Unit,addBank: ()->Unit,exportExcel: ()->Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=96.dp).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading("Профиль")
        CardBox { Heading(d.name); Text("${d.age} · ${d.currency}") }
        CardBox {
            Label("ПОДКЛЮЧЕНИЕ")
            Text("Для учёта разрешите FLOW читать системные уведомления выбранных банков.")
            Button(onClick=access) { Text("Доступ к уведомлениям") }
            TextButton(onClick=addBank) { Text("Добавить банк") }
        }
        CardBox {
            Label("НАСТРОЙКИ")
            TextButton(onClick=light) { Text(if(d.light) "Тёмная тема" else "Светлая тема") }
            TextButton(onClick=compact) { Text(if(d.compact) "Обычный обзор" else "Компактный обзор") }
            TextButton(onClick=reserve) { Text("Защищённый резерв") }
            TextButton(onClick=category) { Text("Создать категорию") }
            TextButton(onClick=rule) { Text("Правило категории") }
        }
        CardBox {
            Label("ДАННЫЕ")
            TextButton(onClick=export) { Text("Экспорт CSV") }
            TextButton(onClick=exportExcel) { Text("Экспорт Excel") }
            TextButton(onClick=privacy) { Text("О хранении данных") }
        }
    }
}
