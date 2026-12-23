package personal.flow

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun quickEntry(d:FlowData,store:Store):Form {
    val accounts=d.accounts
    val preferred=accounts.find { it.id==d.mainAccount } ?: accounts.first()
    return Form("Новая операция",listOf(
        Field("Сумма",number=true),Field("Название"),
        Field("Счёт",preferred.name,accounts.map { it.name }),
        Field("Тип","Расход",listOf("Расход","Доход")),
        Field("Категория","Автоматически",listOf("Автоматически")+d.categories),
        Field("Дата",today())
    )) { v ->
        val n=minor(v[0])
        val day=dateValue(v[5])
        val name=v[1].trim()
        if(n==null || n !in 1..100_000_000_000L || name.isBlank() || day==null || day>System.currentTimeMillis())
            "Укажите название, положительную сумму и дату не позднее сегодняшней"
        else {
            store.update { x ->
                val e=Entry(account=accounts.first { it.name==v[2] }.id,title=name,amount=n,
                    kind=if(v[3]=="Расход") "OUT" else "IN",
                    category=if(v[4]=="Автоматически") classify(name,x.rules) else v[4],
                    date=if(v[5]==today()) System.currentTimeMillis() else day)
                x.copy(entries=x.entries+e)
            }
            null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun OperationActions(d:FlowData,e:Entry,store:Store,close:()->Unit,
    edit:()->Unit,show:(Form)->Unit) {
    val parent=d.entries.find { it.id==e.splitId } ?: e
    val matches=remember(d.entries,e) { d.matches(e) }
    ModalBottomSheet(onDismissRequest=close,containerColor=cardColor,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Label(dateText(e.date)+" · "+(d.accounts.find { it.id==e.account }?.name.orEmpty()))
            Heading(if(d.hideAmounts) e.category else e.title)
            Text(display(d,e.amount))
            when {
                e.kind=="ADJUST" -> {
                    Text("Подтверждено  "+display(d,e.confirmed ?: 0))
                    Text("Сверка меняет остаток с этой даты и не входит в доходы или расходы.",color=muted)
                    if(d.entries.lastOrNull { it.account==e.account && it.kind=="ADJUST" }==e)
                        TextButton(onClick={store.update { x -> x.copy(entries=x.entries.filterNot { it==e }) };close()}) { Text("Отменить последнюю сверку") }
                }
                parent.originals.isNotEmpty() -> {
                    val split=e.splitId.isNotBlank()
                    Text(if(split) "Части покупки учитываются по категориям." else
                        "При отмене вернутся исходные операции. Проверьте остатки по счетам.",color=muted)
                    TextButton(onClick={store.update { it.undo(parent) };close()}) {
                        Text(if(split) "Восстановить покупку" else "Отменить объединение")
                    }
                }
                e.hidden -> TextButton(onClick={
                    store.update { x -> x.copy(entries=x.entries.map { if(it==e) it.copy(hidden=false,review=true) else it }) }
                    close()
                }) { Text("Это отдельная операция · восстановить") }
                else -> {
                    TextButton(onClick={close();edit()}) { Text("Изменить операцию") }
                    if(e.kind=="HOLD") {
                        TextButton(onClick={
                            store.update { x -> x.releaseHold(e,true) };close()
                        }) { Text("Подтвердить списание") }
                        TextButton(onClick={
                            store.update { x -> x.releaseHold(e,false) };close()
                        }) { Text("Снять удержание") }
                    }
                    if(e.kind=="OUT") TextButton(onClick={
                        close()
                        val choices=d.categories.filterNot { it==e.category }
                        show(Form("Разделить покупку",listOf(Field("Сумма второй части",number=true),
                            Field("Вторая категория",choices.first(),choices))) { v ->
                            val part=minor(v[0])
                            if(part==null || part<=0 || part>=e.amount) "Введите сумму меньше стоимости покупки"
                            else {store.update { it.split(e,part,v[1]) };null}
                        })
                    },enabled=d.categories.any { it!=e.category } && e.amount>1) { Text("Разделить по категориям") }
                    if(matches.isNotEmpty()) {
                        Heading("Свой перевод")
                        Text("Выберите встречную операцию той же суммы за 24 часа.",color=muted)
                        matches.forEach { other ->
                            val bank=d.accounts.find { it.id==other.account }?.name.orEmpty()
                            TextButton(onClick={store.update { it.pair(e,other) };close()}) {
                                Text(bank+" · "+dateText(other.date)+" · "+if(d.hideAmounts) other.category else other.title)
                            }
                        }
                    }
                    TextButton(onClick={
                        store.update { x -> x.copy(entries=x.entries.map { if(it==e) it.copy(hidden=true,review=true) else it }) }
                        close()
                    }) { Text("Исключить как дубль") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
