package personal.flow

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private val guard by lazy { Guard(this) }
    internal var archiveBytes:ByteArray?=null
    internal val openBackup=registerForActivityResult(ActivityResultContracts.OpenDocument()) { guard.restoreUri=it }
    internal val saveBackup=registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val bytes=archiveBytes
        archiveBytes=null
        if(uri!=null) guard.notice=runCatching {
            val payload=requireNotNull(bytes)
            requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { it.write(payload) }
            "Копия сохранена"
        }.getOrDefault("Ошибка записи. Создайте копию заново.")
    }
    override fun onStart() { super.onStart(); guard.start() }
    override fun onStop() { guard.stop(); super.onStop() }
    private val store by lazy { Store.get(this) }
    private val exportExcel = registerForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if(uri != null) runCatching { contentResolver.openOutputStream(uri)?.use { writeWorkbook(it,store.data) } }
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if(uri != null) {
            val d = store.data
            fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
            val csv = buildString {
                append("\uFEFFДата;Счёт;Название;Категория;Тип;Сумма;Валюта\n")
                d.entries.filter { !it.hidden }.forEach { e ->
                    append(listOf(dateText(e.date),d.accounts.find { it.id == e.account }?.name ?: "",e.title,e.category,
                        e.kind,inputMoney(e.amount),d.currency).joinToString(";") { q(it) }); append('\n')
                }
            }
            runCatching { contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) } }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PaymentReminder.schedule(this,store.data)
        setRecentsScreenshotEnabled(false)
        setContent { SecureRoot(guard,store) { FlowApp(store, intent.getBooleanExtra("showBrief",false), { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            { export.launch("FLOW-operations.csv") }, { exportExcel.launch("FLOW-operations.xlsx") }) } }
    }
}
fun dateText(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
fun dateValue(s: String): Long? = try {
    LocalDate.parse(s,DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
} catch (_: Exception) { null }
fun today() = dateText(System.currentTimeMillis())
private val bg = Color(0xFF090A0C)
private val panel = Color(0xFF17181B)
private val surface = Color(0xFF25262A)
private var isLight = false
internal val muted get() = if(isLight) Color(0xFF575A61) else Color(0xFFA3A6AD)
internal val pageColor get() = if(isLight) Color(0xFFF2F3F4) else bg
internal val cardColor get() = if(isLight) Color.White else panel
internal val subColor get() = if(isLight) Color(0xFFE5E8EA) else surface
internal val textColor get() = if(isLight) Color(0xFF15171A) else Color(0xFFF5F5F7)
private val accent get() = if(isLight) Color(0xFF242529) else Color.White
private fun amount(d: FlowData, n: Long) = if(d.hideAmounts) "••••••" else money(n,d.currency)
private fun kindName(k: String) = mapOf("IN" to "Доход","OUT" to "Расход","TRANSFER" to "Перевод",
    "HOLD" to "Удержание","REFUND" to "Возврат","CANCEL" to "Отмена","UNKNOWN" to "На проверке")[k] ?: k

data class Field(val label: String, val initial: String = "", val options: List<String> = emptyList(), val number: Boolean = false)
data class Form(val title: String, val fields: List<Field>, val save: (List<String>)->String?)
@Composable fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().clip(FlowStyle.card).background(cardColor)
        .border(.5.dp,muted.copy(alpha=.10f),FlowStyle.card)
        .padding(FlowStyle.inset), verticalArrangement=Arrangement.spacedBy(10.dp), content=content)
}
@Composable fun Label(s: String) { Text(s,color=muted,fontSize=14.sp,fontWeight=FontWeight.Medium) }
@Composable fun Heading(s: String) { Text(s,color=textColor,fontSize=19.sp,letterSpacing=(-.4).sp,fontWeight=FontWeight.SemiBold) }
@Composable fun FlowChip(selected: Boolean, click: ()->Unit, label: String, compact: Boolean = false) {
    val shape=RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(if(selected) subColor else Color.Transparent)
        .border(1.dp,if(selected) muted.copy(alpha=.38f) else Color.Transparent,shape)
        .heightIn(min=48.dp).clickable(onClick=click).padding(horizontal=if(compact) 8.dp else 14.dp,vertical=7.dp),
        contentAlignment=Alignment.Center) {
        Text(label,color=if(selected) textColor else textColor.copy(alpha=.62f),
            fontSize=if(compact) 12.sp else 13.sp,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}
internal fun flowColors(d:FlowData):ColorScheme {
    isLight=d.light
    val ink=textColor
    return (if(d.light) lightColorScheme() else darkColorScheme()).copy(
        primary=accent,onPrimary=if(d.light) Color.White else bg,primaryContainer=subColor,onPrimaryContainer=ink,
        secondary=accent,onSecondary=if(d.light) Color.White else bg,secondaryContainer=subColor,onSecondaryContainer=ink,
        tertiary=accent,onTertiary=if(d.light) Color.White else bg,tertiaryContainer=subColor,onTertiaryContainer=ink,
        background=pageColor,onBackground=ink,surface=cardColor,onSurface=ink,
        surfaceVariant=subColor,onSurfaceVariant=ink.copy(alpha=.72f),outline=muted,outlineVariant=muted.copy(alpha=.32f),
        surfaceTint=Color.Transparent,surfaceDim=pageColor,surfaceBright=subColor,
        surfaceContainerLowest=pageColor,surfaceContainerLow=cardColor,surfaceContainer=cardColor,
        surfaceContainerHigh=subColor,surfaceContainerHighest=subColor,
        error=ink,errorContainer=subColor,onError=pageColor,onErrorContainer=ink,
        inverseSurface=ink,inverseOnSurface=pageColor,inversePrimary=pageColor)
}

@Composable fun FlowApp(store: Store, showBrief:Boolean, openAccess: ()->Unit, export: ()->Unit, exportExcel: ()->Unit) {
    val d=store.data
    val colors=flowColors(d)
    var tab by LocalGuard.current.tabState
    val widgetIntent=LocalGuard.current.host.intent
    val tile=remember { Tile.entries.find { it.name==widgetIntent.getStringExtra("widget") } }
    LaunchedEffect(widgetIntent) { widgetIntent.removeExtra("widget") }
    var section by remember { mutableStateOf(if(showBrief) "Аналитика" else if(tile==Tile.SAVINGS) "Обзор" else tile?.section ?: "Обзор") }
    LaunchedEffect(tile) { if(tile==Tile.SAVINGS) tab="Накопления" }
    var form by remember { mutableStateOf<Form?>(null) }
    LaunchedEffect(tile) { if(tile==Tile.ADD && d.accounts.isNotEmpty()) { tab="Финансы"; form=quickEntry(d,store) } }
    var action by remember { mutableStateOf<Entry?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var selectedAccount by remember { mutableStateOf("") }
    var filterBank by remember { mutableStateOf("Все банки") }
    var filterCat by remember { mutableStateOf("Все категории") }
    var filterKind by remember { mutableStateOf("Все типы") }
    var period by remember { mutableStateOf("Месяц") }
    var glassEditor by remember { mutableStateOf(false) }
    val goBack = {
        if(tab!="Финансы") { tab="Финансы"; section="Обзор" }
        else if(selectedAccount.isNotBlank()) selectedAccount=""
        else section="Обзор"
    }
    val nested=tab=="Финансы" && section!="Обзор"
    BackHandler(enabled=nested || tab!="Финансы",onBack=goBack)
    fun change(f: (FlowData)->FlowData) = store.update(f)
    fun positive(s: String) = minor(s)?.takeIf { it > 0 && it <= 100_000_000_000L }
    fun addGoal() {
        form=Form("Новая цель",listOf(Field("Название"),Field("Сумма",number=true),Field("Дата (дд.мм.гггг), необязательно"))) { v ->
            val n=positive(v[1]); val date=if(v[2].isBlank()) 0L else dateValue(v[2])
            if(v[0].isBlank() || n==null || date==null) "Проверьте название, сумму и дату"
            else { change { it.copy(goals=it.goals+Goal(name=v[0].trim(),target=n,due=date)) }; null }
        }
    }
    fun editEntry(e: Entry) {
        val kinds=listOf("OUT","IN","TRANSFER","HOLD","REFUND","CANCEL","UNKNOWN")
        val accounts=d.accounts
        form=Form("Изменить операцию",listOf(Field("Название",e.title),Field("Сумма",inputMoney(e.amount),number=true),
            Field("Категория",e.category,d.categories),Field("Дата",dateText(e.date)),
            Field("Тип",kindName(e.kind),kinds.map(::kindName)),
            Field("Счёт назначения",accounts.find { it.id==e.to }?.name ?: "Не выбран",listOf("Не выбран")+accounts.map { it.name }),
            Field("Счёт операции или отправителя",accounts.first { it.id==e.account }.name,accounts.map { it.name }),
            Field("Запомнить категорию продавца","Нет",listOf("Нет","Да")))) { v ->
            val n=positive(v[1]); val date=dateValue(v[3]); val k=kinds.first { kindName(it)==v[4] }
            val from=accounts.first { it.name==v[6] }.id
            val to=if(k=="TRANSFER") accounts.find { it.name==v[5] }?.id ?: "" else ""
            if(n==null || date==null || v[0].isBlank() || (k=="TRANSFER" && (to.isBlank() || to==from))) "Проверьте сумму, дату и счёт назначения"
            else if(v[7]=="Да" && (k!="OUT" || learnedRule(e.title)==null)) "Правило доступно для покупки с названием продавца"
            else { change {
                val key=learnedRule(e.title)
                val rules=if(v[7]=="Да" && key!=null) it.rules.filterKeys { old -> !old.equals(key,true) }+(key to v[2]) else it.rules
                it.copy(rules=rules,entries=it.entries.map { x -> if(x.id==e.id) x.copy(account=from,title=v[0],amount=n,category=if(k=="TRANSFER") "Переводы" else v[2],
                date=if(v[3]==dateText(e.date)) e.date else date,kind=k,to=to,review=k=="UNKNOWN") else x }) }; null }
        }
    }
    fun addBudget() {
        form=Form("Месячный бюджет",listOf(Field("Категория","Общий",listOf("Общий")+d.categories),Field("Лимит",number=true),Field("Перенос остатка","Нет",listOf("Нет","Да")))) { v ->
            val n=positive(v[1])
            when {
                n==null -> "Введите положительную сумму"
                d.budgets.any { it.category==v[0] } -> "Бюджет уже есть. Нажмите «Изменить» в его карточке."
                else -> {
                    val start = if(v[2]=="Да") java.time.YearMonth.now().toString() else ""
                    change { it.copy(budgets=it.budgets+Budget(category=v[0],limit=n,rollFrom=start)) }
                    null
                }
            }
        }
    }
    fun scheduleForm(old:Recurring?) {
        val zone=ZoneId.systemDefault()
        val anchor=old?.anchorDay?.let { LocalDate.ofEpochDay(it).stamp(zone) } ?: old?.next
        form=Form(if(old==null) "Новый план" else "Изменить план",listOf(
            Field("Название",old?.name.orEmpty()),
            Field("Сумма",old?.let { inputMoney(it.amount) }.orEmpty(),number=true),
            Field("Первая дата",anchor?.let(::dateText) ?: today()),
            Field("Тип",if(old?.income==true) "Поступление" else "Списание",listOf("Списание","Поступление")),
            Field("Повтор",old?.cadence?.label ?: Cadence.ONCE.label,Cadence.entries.map { it.label }),
            Field("До включительно · необязательно",old?.endDay?.let { dateText(LocalDate.ofEpochDay(it).stamp(zone)) }.orEmpty())
        )) { v ->
            val n=positive(v[1])
            val first=dateValue(v[2])
            val last=dateValue(v[5])
            val repeat=Cadence.entries.first { it.label==v[4] }
            when {
                v[0].isBlank() || n==null -> "Введите название и положительную сумму"
                first==null || first.localDay(zone).year !in 1900..9999 -> "Укажите первую дату в формате дд.мм.гггг"
                v[5].isNotBlank() && (last==null || last<first) -> "Проверьте конечную дату"
                else -> {
                    val item=Recurring(old?.id ?: uid(),v[0].trim(),n,first,v[3]=="Поступление",
                        old?.paused ?: false,repeat,first.localDay(zone).toEpochDay(),
                        if(repeat==Cadence.ONCE) null else last?.localDay(zone)?.toEpochDay(),old?.excluded.orEmpty())
                    change { x -> x.copy(recurring=if(old==null) x.recurring+item else
                        x.recurring.map { if(it.id==old.id) item else it }) }
                    null
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAutoQuality provides effectiveQuality(GlassSettings())) {
    MaterialTheme(colorScheme=colors) {
        Surface(
            modifier = Modifier.fillMaxSize()
                .background(bg)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
            color = pageColor
        ) {
            if(d.name.isBlank()) Onboarding { name,age,currency,accounts ->
                change { it.copy(name=name,age=age,currency=currency,accounts=accounts+Account(name="Наличные",opening=0),mainAccount=accounts.firstOrNull()?.id ?: "") }
                info="Добро пожаловать! В разделе «Финансы» доступны счета, операции и планы. Подключите уведомления в профиле. Баланс рассчитывается по полученным операциям."
            } else {
                val screenBackdrop=rememberGraphicsLayer()
                var screenOrigin by remember { mutableStateOf(Offset.Zero) }
                Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().onGloballyPositioned { screenOrigin=it.positionInRoot() }
                    .drawWithContent {
                        screenBackdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(screenBackdrop)
                    }
                    .background(pageColor)) {
                ScreenTopBar(if(nested) section else tab,if(nested) goBack else null,d.hideAmounts) {
                    change { it.copy(hideAmounts=!it.hideAmounts) }
                }
                PageEntrance(Triple(tab,section,selectedAccount),Modifier.weight(1f)) {
                    when(tab) {
                        "Финансы" -> Column {
                            when(section) {
                                "Обзор" -> Overview(d,period,{period=it},{ section=it; selectedAccount="" },{ tab="Профиль" })
                                "Счета" -> AccountsView(d,selectedAccount,{selectedAccount=it},{
                                    val a=it
                                    form=Form("Сверка баланса",listOf(Field("Фактический баланс",inputMoney(balance(a,d.entries)),number=true))) { v ->
                                        val n=minor(v[0]); if(n==null) "Введите сумму" else {
                                            if(n !in -100_000_000_000L..100_000_000_000L) "Проверьте сумму" else { change { x -> x.reconcile(a.id,n) }; null }
                                        }
                                    }
                                },{ a ->
                                    form=Form("Пополнение наличных",listOf(Field("Сумма",number=true))) { v ->
                                        val n=positive(v[0]); if(n==null) "Введите сумму" else {
                                            change { it.copy(entries=it.entries+Entry(account=a.id,title="Пополнение наличных",amount=n,kind="IN",category="Прочее")) }; null
                                        }
                                    }
                                },{ a -> change { it.copy(mainAccount=a.id) } },{ action=it })
                                "Операции" -> OperationsView(d,filterBank,{filterBank=it},filterCat,{filterCat=it},filterKind,{filterKind=it},
                                    { action=it },{ form=quickEntry(d,store) })
                                "Аналитика" -> AnalyticsView(d,period,{period=it})
                                "Планы" -> PlansView(d,{ s ->
                                    change { x ->
                                        val old=x.recurring.firstOrNull { !it.income && it.name.equals(s.name,true) }
                                        val items=if(old==null) x.recurring+Recurring(name=s.name,amount=s.amount,next=s.next,cadence=Cadence.MONTH,anchorDay=s.next.localDay(ZoneId.systemDefault()).toEpochDay())
                                            else x.recurring.map { if(it.id==old.id) it.copy(amount=s.amount,next=s.next,anchorDay=s.next.localDay(ZoneId.systemDefault()).toEpochDay(),cadence=Cadence.MONTH,endDay=null) else it }
                                        x.copy(recurring=items)
                                    }
                                },::addBudget,::scheduleForm,{
                                    val b=it
                                    form=Form("Изменить бюджет",listOf(Field("Лимит",inputMoney(b.limit),number=true),Field("Перенос остатка",if(b.rollFrom.isEmpty()) "Нет" else "Да",listOf("Нет","Да")))) { v ->
                                        val n=positive(v[0]); if(n==null) "Введите сумму" else {
                                            change { x -> x.copy(budgets=x.budgets.map { if(it.id==b.id) it.copy(limit=n,rollFrom=if(v[1]=="Да") java.time.YearMonth.now().toString() else "",carry=if(v[1]=="Да") it.carry.coerceAtMost(Long.MAX_VALUE-n) else 0L) else it }) }; null
                                        }
                                    }
                                },{ r -> change { x -> x.copy(recurring=x.recurring.map { if(it.id==r.id) r else it }) } })
                            }
                        }
                        "Накопления" -> GoalsView(d,::addGoal,{ goal ->
                            val levels=listOf("Низкий","Средний","Высокий")
                            form=Form("Настроить накопления",listOf(
                                Field("Процент поступлений (0 — выкл.)",goal.percent.toString(),number=true),
                                Field("Приоритет",levels[goal.priority-1],levels))) { v ->
                                val pct=v[0].toIntOrNull()
                                val max=100-d.goals.filter { it.id!=goal.id && it.saved<it.target }.sumOf { it.percent }
                                if(pct==null || pct !in 0..max) "Доступно от 0 до $max%" else {
                                    change { x -> x.copy(goals=x.goals.map {
                                        if(it.id==goal.id) it.copy(percent=pct,priority=levels.indexOf(v[1])+1) else it
                                    }) }
                                    null
                                }
                            }
                        }) { g ->
                            form=Form("Взнос в цель",listOf(Field("Сумма",number=true))) { v ->
                                val n=positive(v[0]); if(n==null) "Введите сумму" else if(n>g.target-g.saved) "Сумма превышает остаток цели" else if(n > (total(d)-reserved(d)-d.goals.sumOf { it.saved }).coerceAtLeast(0)) "Недостаточно свободных средств" else {
                                    change { x -> x.copy(goals=x.goals.map { if(it.id==g.id) it.copy(saved=it.saved+n) else it }) }; null
                                }
                            }
                        }
                        else -> ProfileView(d,openAccess,export,
                            { change { it.copy(light=!it.light) } },{ change { it.copy(compact=!it.compact) } },{
                                form=Form("Защищённый резерв",listOf(Field("Способ",if(d.reservePercent) "Процент" else "Сумма",listOf("Сумма","Процент")),
                                    Field("Значение",if(d.reservePercent) d.reserve.toString() else inputMoney(d.reserve),number=true))) { v ->
                                    val n=if(v[0]=="Процент") v[1].toLongOrNull()?.takeIf { it in 0..100 } else minor(v[1])?.takeIf { it>=0 }
                                    if(n==null) "Проверьте значение" else { change { it.copy(reserve=n,reservePercent=v[0]=="Процент") }; null }
                                }
                            },{
                                form=Form("Новая категория",listOf(Field("Название"))) { v ->
                                    if(v[0].isBlank() || v[0] in d.categories) "Введите новое название" else { change { it.copy(categories=it.categories+v[0].trim()) }; null }
                                }
                            },{
                                form=Form("Правило категории",listOf(Field("Слово в названии"),Field("Категория",d.categories.first(),d.categories))) { v ->
                                    if(v[0].isBlank()) "Введите слово" else { change { it.copy(rules=it.rules+(v[0].trim() to v[1])) }; null }
                                }
                            },{ info="Приложение хранит данные на устройстве. Финансовые данные зашифрованы. PIN и биометрию можно настроить в профиле. Экспорт CSV и Excel не зашифрован." },{
                                val available=banks.filter { bank -> d.accounts.none { it.name==bank } }
                                if(available.isEmpty()) info="Все поддерживаемые банки уже добавлены."
                                else form=Form("Добавить банк",listOf(Field("Банк",available.first(),available),Field("Начальный баланс",number=true))) { v ->
                                    val n=minor(v[1])
                                    if(n==null) "Введите баланс" else { change { it.copy(accounts=it.accounts+Account(name=v[0],opening=n)) }; null }
                                }
                            },exportExcel,{ glassEditor=true })
                    }
                }
                }
                Box(Modifier.align(Alignment.BottomCenter)) {
                                GlassNavigation(tab,d.light,d.glass,screenBackdrop,screenOrigin) {
                                    if(it=="Финансы" && tab==it) { section="Обзор"; selectedAccount="" }
                                    tab=it
                                }
                }
                }
            }
        }
        action?.let { e -> OperationActions(d,e,store,{action=null},{editEntry(e)},{form=it}) }
        form?.let { FormSheet(d,it) { form=null } }
        if(glassEditor) GlassSettingsDialog(d.glass,{ glassEditor=false }) { settings ->
            change { it.copy(glass=settings) }; glassEditor=false
        }
        info?.let { AlertDialog(onDismissRequest={info=null},containerColor=cardColor,text={Text(it,color=textColor)},
            confirmButton={TextButton(onClick={info=null}) { Text("Понятно") }}) }
    }
}
}
