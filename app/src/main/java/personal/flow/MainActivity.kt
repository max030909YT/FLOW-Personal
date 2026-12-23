package personal.flow

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max

class MainActivity : ComponentActivity() {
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
        setContent { FlowApp(store, { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            { export.launch("FLOW-operations.csv") }, { exportExcel.launch("FLOW-operations.xlsx") }) }
    }
}
fun dateText(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
fun dateValue(s: String): Long? = try {
    LocalDate.parse(s,DateTimeFormatter.ofPattern("dd.MM.yyyy")).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
} catch (_: Exception) { null }
fun today() = dateText(System.currentTimeMillis())
private val bg = Color(0xFF1C1D20)
private val panel = Color(0xFF25272A)
private val surface = Color(0xFF303236)
private val muted = Color(0xFFA3A5AA)
private var isLight = false
private val pageColor get() = if(isLight) Color(0xFFF2F3F4) else bg
private val cardColor get() = if(isLight) Color.White else panel
private val subColor get() = if(isLight) Color(0xFFE5E8EA) else surface
private val textColor get() = if(isLight) Color(0xFF15171A) else Color.White
private val accent get() = if(isLight) Color(0xFF242529) else Color.White
private fun amount(d: FlowData, n: Long) = if(d.hideAmounts) "••••••" else money(n,d.currency)
private fun kindName(k: String) = mapOf("IN" to "Доход","OUT" to "Расход","TRANSFER" to "Перевод",
    "HOLD" to "Удержание","REFUND" to "Возврат","CANCEL" to "Отмена","UNKNOWN" to "На проверке")[k] ?: k

data class Field(val label: String, val initial: String = "", val options: List<String> = emptyList(), val number: Boolean = false)
data class Form(val title: String, val fields: List<Field>, val save: (List<String>)->String?)
@Composable fun FormDialog(form: Form, close: ()->Unit) {
    val values = remember(form) { mutableStateListOf(*form.fields.map { it.initial }.toTypedArray()) }
    var error by remember(form) { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest=close, containerColor=cardColor, title={ Text(form.title,color=textColor) },
        text={ Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement=Arrangement.spacedBy(12.dp)) {
            form.fields.forEachIndexed { i, f ->
                if(f.options.isNotEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick={ expanded=true }, modifier=Modifier.fillMaxWidth()) { Text("${f.label}  ·  ${values[i]}",color=textColor) }
                        DropdownMenu(expanded=expanded,onDismissRequest={ expanded=false }) {
                            f.options.forEach { option -> DropdownMenuItem(text={ Text(option) }, onClick={ values[i]=option; expanded=false }) }
                        }
                    }
                } else OutlinedTextField(value=values[i],onValueChange={ values[i]=it },label={ Text(f.label) },
                    singleLine=true, modifier=Modifier.fillMaxWidth(),
                    keyboardOptions=KeyboardOptions(keyboardType=if(f.number) KeyboardType.Decimal else KeyboardType.Text))
            }
            error?.let { Text(it,color=textColor,fontSize=13.sp) }
        }},
        confirmButton={ TextButton(onClick={ val e=form.save(values.toList()); if(e==null) close() else error=e }) { Text("Сохранить") } },
        dismissButton={ TextButton(onClick=close) { Text("Отмена") } })
}
@Composable fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(cardColor)
        .border(1.dp, if(isLight) Color(0xFFD8DDE0) else Color(0xFF282B30),RoundedCornerShape(24.dp))
        .padding(18.dp), verticalArrangement=Arrangement.spacedBy(10.dp), content=content)
}
@Composable fun Label(s: String) { Text(s,color=muted,fontSize=12.sp,letterSpacing=1.sp,fontWeight=FontWeight.Medium) }
@Composable fun Heading(s: String) { Text(s,color=textColor,fontSize=22.sp,fontWeight=FontWeight.SemiBold) }
@Composable fun LineChart(values: List<Long>, modifier: Modifier = Modifier) {
    val neutral=if(isLight) Color(0xFF55575B) else Color(0xFFDBDDE0)
    Canvas(modifier.fillMaxWidth().height(100.dp)) {
        for(i in 1..3) drawLine(neutral.copy(alpha=.10f),Offset(0f,size.height*i/4),
            Offset(size.width,size.height*i/4),1.dp.toPx())
        if(values.size < 2) {
            drawLine(neutral.copy(alpha=.55f),Offset(0f,size.height*.65f),Offset(size.width,size.height*.65f),1.5.dp.toPx())
        } else {
            val low=values.minOrNull()!!.toDouble()
            val span=max(1.0,values.maxOrNull()!!.toDouble()-low)
            val points=values.mapIndexed { i,v -> Offset(size.width*i/(values.size-1),size.height*.9f-((v-low)/span*size.height*.75).toFloat()) }
            for(i in 1 until points.size) {
                val a=values[i-1].toDouble()
                val b=values[i].toDouble()
                val color=when {
                    a>0 && (a-b)/a>0.15 -> Color(0xFFFF625B)
                    b>a -> Color(0xFF50D48A)
                    else -> neutral
                }
                val p=Path().apply { moveTo(points[i-1].x,points[i-1].y); lineTo(points[i].x,points[i].y) }
                drawPath(p,color,style=Stroke(width=2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
    }
}
@Composable fun FlowChip(selected: Boolean, click: ()->Unit, label: String, compact: Boolean = false) {
    val shape=RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(if(selected) subColor else Color.Transparent)
        .border(1.dp,if(selected) muted.copy(alpha=.38f) else Color.Transparent,shape)
        .clickable(onClick=click).padding(horizontal=if(compact) 8.dp else 14.dp,vertical=7.dp)) {
        Text(label,color=if(selected) textColor else textColor.copy(alpha=.62f),
            fontSize=if(compact) 12.sp else 13.sp,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}
@Composable fun FlowApp(store: Store, openAccess: ()->Unit, export: ()->Unit, exportExcel: ()->Unit) {
    val d=store.data
    isLight=d.light
    val ink=textColor
    val colors=(if(d.light) lightColorScheme() else darkColorScheme()).copy(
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
    var tab by remember { mutableStateOf("Финансы") }
    var section by remember { mutableStateOf("Обзор") }
    var form by remember { mutableStateOf<Form?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var selectedAccount by remember { mutableStateOf("") }
    var filterBank by remember { mutableStateOf("Все банки") }
    var filterCat by remember { mutableStateOf("Все категории") }
    var filterKind by remember { mutableStateOf("Все типы") }
    var period by remember { mutableStateOf("Месяц") }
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
            Field("Счёт назначения",accounts.find { it.id==e.to }?.name ?: "Не выбран",listOf("Не выбран")+accounts.map { it.name }))) { v ->
            val n=positive(v[1]); val date=dateValue(v[3]); val k=kinds.first { kindName(it)==v[4] }
            val to=accounts.find { it.name==v[5] }?.id ?: ""
            if(n==null || date==null || v[0].isBlank() || (k=="TRANSFER" && (to.isBlank() || to==e.account))) "Проверьте сумму, дату и счёт назначения"
            else { change { it.copy(entries=it.entries.map { x -> if(x.id==e.id) x.copy(title=v[0],amount=n,category=v[2],
                date=date,kind=k,to=to,review=k=="UNKNOWN") else x }) }; null }
        }
    }
    fun addBudget() {
        form=Form("Месячный бюджет",listOf(Field("Категория","Общий",listOf("Общий")+d.categories),Field("Лимит",number=true))) { v ->
            val n=positive(v[1]); if(n==null) "Введите положительную сумму" else {
                change { it.copy(budgets=it.budgets.filterNot { b -> b.category==v[0] }+Budget(category=v[0],limit=n)) }; null
            }
        }
    }
    fun addRecurring() {
        form=Form("Регулярный платёж",listOf(Field("Название"),Field("Сумма",number=true),Field("Следующая дата",today()),
            Field("Тип","Списание",listOf("Списание","Поступление")))) { v ->
            val n=positive(v[1]); val date=dateValue(v[2])
            if(v[0].isBlank() || n==null || date==null) "Проверьте поля" else {
                change { it.copy(recurring=it.recurring+Recurring(name=v[0],amount=n,next=date,income=v[3]=="Поступление")) }; null
            }
        }
    }
    MaterialTheme(colorScheme=colors) {
        Surface(Modifier.fillMaxSize(),color=pageColor) {
            if(d.name.isBlank()) Onboarding { name,age,currency,accounts ->
                change { it.copy(name=name,age=age,currency=currency,accounts=accounts+Account(name="Наличные",opening=0),mainAccount=accounts.firstOrNull()?.id ?: "") }
                info="Добро пожаловать! В разделе «Финансы» доступны счета, операции и планы. Подключите уведомления в профиле. Баланс рассчитывается по полученным операциям."
            } else {
                val backdrop=rememberGraphicsLayer()
                var origin by remember { mutableStateOf(Offset.Zero) }
                Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().onGloballyPositioned { origin=it.positionInRoot() }
                    .background(Brush.verticalGradient(listOf(if(d.light) pageColor else Color(0xFF242529),pageColor)))
                    .drawWithContent {
                        backdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(backdrop)
                    }) {
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    FlowMark(textColor)
                    Spacer(Modifier.width(10.dp))
                    Text("FLOW",color=textColor,fontSize=23.sp,fontWeight=FontWeight.SemiBold,letterSpacing=2.sp)
                    Text(" / PERSONAL",color=muted,fontSize=11.sp,letterSpacing=2.sp)
                    Spacer(Modifier.weight(1f))
                    VisibilityButton(d.hideAmounts,muted) { change { it.copy(hideAmounts=!it.hideAmounts) } }
                }
                Box(Modifier.weight(1f)) {
                    when(tab) {
                        "Финансы" -> Column {
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                listOf("Обзор","Счета","Операции","Аналитика","Планы").forEach { s ->
                                    FlowChip(section==s,{ section=s; selectedAccount="" },s,compact=true)
                                }
                            }
                            when(section) {
                                "Обзор" -> Overview(d,period,{period=it},{ section="Счета" },{ section="Планы" },{ section="Аналитика" })
                                "Счета" -> AccountsView(d,selectedAccount,{selectedAccount=it},{
                                    val a=it
                                    form=Form("Сверка баланса",listOf(Field("Фактический баланс",inputMoney(balance(a,d.entries)),number=true))) { v ->
                                        val n=minor(v[0]); if(n==null) "Введите сумму" else {
                                            change { x -> x.copy(accounts=x.accounts.map { if(it.id==a.id) it.copy(opening=n-(balance(it,x.entries)-it.opening)) else it }) }; null
                                        }
                                    }
                                },{ a ->
                                    form=Form("Пополнение наличных",listOf(Field("Сумма",number=true))) { v ->
                                        val n=positive(v[0]); if(n==null) "Введите сумму" else {
                                            change { it.copy(entries=it.entries+Entry(account=a.id,title="Пополнение наличных",amount=n,kind="IN",category="Прочее")) }; null
                                        }
                                    }
                                },{ a -> change { it.copy(mainAccount=a.id) } })
                                "Операции" -> OperationsView(d,filterBank,{filterBank=it},filterCat,{filterCat=it},filterKind,{filterKind=it},
                                    { e -> if(e.hidden) change { x -> x.copy(entries=x.entries.map { if(it.id==e.id) it.copy(hidden=false,review=true) else it }) } else editEntry(e) })
                                "Аналитика" -> AnalyticsView(d,period,{period=it})
                                "Планы" -> PlansView(d,::addBudget,::addRecurring,{
                                    val b=it
                                    form=Form("Изменить бюджет",listOf(Field("Лимит",inputMoney(b.limit),number=true))) { v ->
                                        val n=positive(v[0]); if(n==null) "Введите сумму" else {
                                            change { x -> x.copy(budgets=x.budgets.map { if(it.id==b.id) it.copy(limit=n) else it }) }; null
                                        }
                                    }
                                },{ r -> change { x -> x.copy(recurring=x.recurring.map { if(it.id==r.id) it.copy(paused=!it.paused) else it }) } })
                            }
                        }
                        "Накопления" -> GoalsView(d,::addGoal) { g ->
                            form=Form("Взнос в цель",listOf(Field("Сумма",number=true))) { v ->
                                val n=positive(v[0]); if(n==null) "Введите сумму" else if(n > (total(d)-d.goals.sumOf { it.saved }).coerceAtLeast(0)) "Недостаточно свободных средств" else {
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
                            },{ info="Приложение хранит данные на устройстве. Текущая версия не шифрует базу и не имеет PIN или биометрической блокировки. Используйте тестовые данные." },{
                                val available=banks.filter { bank -> d.accounts.none { it.name==bank } }
                                if(available.isEmpty()) info="Все поддерживаемые банки уже добавлены."
                                else form=Form("Добавить банк",listOf(Field("Банк",available.first(),available),Field("Начальный баланс",number=true))) { v ->
                                    val n=minor(v[1])
                                    if(n==null) "Введите баланс" else { change { it.copy(accounts=it.accounts+Account(name=v[0],opening=n)) }; null }
                                }
                            },exportExcel)
                    }
                }
                }
                Box(Modifier.align(Alignment.BottomCenter)) {
                    GlassNavigation(backdrop,origin,tab,d.light) { tab=it }
                }
                }
            }
        }
        form?.let { FormDialog(it) { form=null } }
        info?.let { AlertDialog(onDismissRequest={info=null},containerColor=cardColor,text={Text(it,color=textColor)},
            confirmButton={TextButton(onClick={info=null}) { Text("Понятно") }}) }
    }
}
