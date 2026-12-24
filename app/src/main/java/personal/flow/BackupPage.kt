package personal.flow

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

internal fun readArchive(text:String):FlowData {
    val root=org.json.JSONObject(text)
    for(field in listOf("accounts","entries","goals","budgets","recurring","categories")) root.getJSONArray(field)
    val d=decode(text)
    require(d.name.isNotBlank() && d.accounts.isNotEmpty())
    val ids=d.accounts.map { it.id }.toSet()
    require(ids.size==d.accounts.size && ids.none { it.isBlank() })
    require(d.entries.distinctBy { it.id }.size==d.entries.size)
    require(d.entries.all { e ->
        e.account in ids && (e.kind!="TRANSFER" || e.to in ids && e.to!=e.account) &&
            (if(e.kind=="ADJUST") e.confirmed!=null else e.amount>0) &&
            e.originals.size<=2 && e.originals.all { it.account in ids && it.amount>0 }
    })
    require(d.recurring.distinctBy { it.id }.size==d.recurring.size)
    require(d.recurring.all { r ->
        r.amount in 1..100_000_000_000L && r.id.isNotBlank() && r.name.isNotBlank() &&
            listOfNotNull(r.anchorDay,r.endDay).all { java.time.LocalDate.ofEpochDay(it).year in 1..9999 } &&
            (r.anchorDay==null || r.endDay==null || r.anchorDay<=r.endDay)
    })
    require(d.goals.all { it.priority in 1..3 && it.percent in 0..100 && it.target>0 })
    require(d.budgets.all { it.limit>0 && it.carry in 0..Long.MAX_VALUE-it.limit })
    MonthlyPlan(d)
    return d
}

@Composable internal fun SecureRoot(g:Guard,store:Store,content:@Composable ()->Unit) {
    CompositionLocalProvider(LocalGuard provides g) {
        Box(Modifier.fillMaxSize()) {
            if(g.scanning) FlowId(g)
            else if(g.locked) Login(g,store.data.name)
            else if(g.panel.isEmpty()) content()
            else MaterialTheme(colorScheme=flowColors(store.data)) {
                fun close() { g.panel=""; g.restoreUri=null; g.notice="" }
                BackHandler(!g.locked) { close() }
                Surface(Modifier.fillMaxSize(),color=pageColor) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=8.dp),
                        verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                            IconButton(onClick={close()},modifier=Modifier.semantics { contentDescription="Назад" }) {
                                FlowSymbol("Назад",textColor)
                            }
                            if(g.panel=="pin") Text("Настройки входа",fontSize=24.sp,
                                fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold)
                        }
                        key(g.locked,g.panel) {
                            if(g.panel=="pin") GuardPage(g)
                            else BackupPage(g,store)
                        }
                    }
                }
            }
            FlowIsland(g.loginScan,g.showMatch && !g.locked,g.locked && !g.scanning) { g.showMatch=false }
        }
    }
}

@Composable private fun BackupPage(g:Guard,store:Store) {
    val restore=g.panel=="restore"
    var pass by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<FlowData?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    Text(if(restore) "Восстановление" else "Резервная копия",style=MaterialTheme.typography.headlineSmall)
    Text("Файл FLOW содержит профиль, счета, операции, планы и цели. PIN и разрешения остаются на устройстве.")
    if(g.notice.isNotBlank()) Text(g.notice)
    val snapshot=preview
    if(snapshot!=null) {
        Text("Счетов · "+snapshot.accounts.size+"   Операций · "+snapshot.entries.size+"   Целей · "+snapshot.goals.size)
        Text("Все текущие данные будут заменены. Отменить замену нельзя.")
        Button(onClick={
            runCatching { store.restore(snapshot) }.onSuccess {
                preview=null; g.restoreUri=null; g.panel=""; g.notice=""
                android.widget.Toast.makeText(g.host,"Данные восстановлены",android.widget.Toast.LENGTH_LONG).show()
            }.onFailure { g.notice="Не удалось записать данные" }
        }) { Text("Заменить текущие данные") }
        return
    }
    if(restore && g.restoreUri==null) {
        Button(onClick={ g.host.openBackup.launch(arrayOf("*/*")) }) { Text("Выбрать файл FLOW") }
        return
    }
    Secret("Пароль копии",pass) { pass=it }
    if(!restore) {
        Secret("Подтвердите пароль",repeat) { repeat=it }
        Text("Минимум 12 символов. Без пароля копию открыть нельзя.")
    }
    Button(enabled=!busy && pass.length>=12 && (restore || pass==repeat),onClick={
        busy=true
        val password=pass
        val uri=g.restoreUri
        val data=store.data
        g.notice=""
        scope.launch {
            try {
                if(restore) {
                    preview=withContext(Dispatchers.IO) {
                        val bytes=g.host.contentResolver.openInputStream(requireNotNull(uri))!!.use { it.readNBytes(Archive.maxSize+1) }
                        readArchive(Archive.unpack(password,bytes))
                    }
                } else {
                    g.host.archiveBytes=withContext(Dispatchers.Default) { Archive.pack(password,encode(data)) }
                    g.host.saveBackup.launch("FLOW-"+java.time.LocalDate.now()+".flow")
                }
                pass=""; repeat=""
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                g.notice=if(restore) "Проверьте пароль и файл. Данные не изменены." else "Не удалось создать копию. Лимит файла 32 МБ."
            } finally { busy=false }
        }
    }) { Text(if(busy) "Обработка…" else if(restore) "Проверить копию" else "Сохранить копию") }
}
