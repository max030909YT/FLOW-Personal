package personal.flow

import org.junit.Assert.*
import org.junit.Test

class ModelTest {
    @Test fun offersAreIgnored() {
        assertNull(parseNotification("Связь за 171 ₽ в месяц Перенесите номер в Т-Банк"))
        assertNull(parseNotification("Получите 500 ₽ за перевод"))
        assertNull(parseNotification("Баланс 500 ₽"))
    }
    @Test fun ownTransferInEitherOrder() {
        val a=Account("a","Альфа-Банк",200000)
        val b=Account("b","Т-Банк",0)
        fun signal(id:String,text:String):Entry {
            val p=requireNotNull(parseNotification(text))
            return Entry(account=id,title=text,amount=p.amount,kind=p.kind,source=id)
        }
        val out=signal("a","Вы перевели себе 1 000 ₽ в Т-Банк")
        val incoming=signal("b","Пополнение 1 000 ₽ из Альфа-Банка")
        assertEquals("OUT",out.kind)
        for(pair in listOf(listOf(out,incoming),listOf(incoming,out))) {
            val d=pair.fold(FlowData(accounts=listOf(a,b)),::recordSignal)
            assertEquals("TRANSFER",d.entries.single().kind)
            assertEquals(100000L,balance(a,d.entries))
            assertEquals(100000L,balance(b,d.entries))
            assertEquals(200000L,total(d))
        }
    }
    @Test fun monetaryParsing() {
        assertEquals(123456L, minor("1 234,56"))
        assertEquals(123456L, minor("1\u00a0234,56"))
        assertNull(minor("12.345"))
        assertNull(minor("abc"))
    }
    @Test fun transferPreservesTotal() {
        val a=Account("a","Т-Банк",10000)
        val b=Account("b","Сбербанк",20000)
        val e=Entry(account="a",title="Перевод",amount=5000,kind="TRANSFER",to="b")
        val d=FlowData(accounts=listOf(a,b),entries=listOf(e))
        assertEquals(5000L,balance(a,d.entries))
        assertEquals(25000L,balance(b,d.entries))
        assertEquals(30000L,total(d))
    }
    @Test fun hiddenAndCancelledDoNotChangeBalance() {
        val a=Account("a","Т-Банк",10000)
        val e=Entry(account="a",title="Покупка",amount=1000,kind="OUT")
        assertEquals(10000L,balance(a,listOf(e.copy(hidden=true),e.copy(kind="CANCEL"))))
        assertEquals(9000L,balance(a,listOf(e)))
    }
    @Test fun notificationParsing() {
        assertEquals(12550L,parseNotification("Покупка 125,50 ₽")?.amount)
        assertEquals("OUT",parseNotification("Покупка 125,50 ₽")?.kind)
        assertNull(parseNotification("Добро пожаловать"))
    }
}
