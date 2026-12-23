package personal.flow

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReleaseSevenTest {
    private val a=Account("a","Альфа-Банк",15000)
    private val b=Account("b","Т-Банк",5000)
    private val out=Entry("1","a","Вы перевели себе 25 ₽ в Т-Банк",2500,"OUT",date=1000,source="s")
    private val into=Entry("2","b","Пополнение 25 ₽",2500,"IN",date=601000,source="t")
    private val d=FlowData("Тест",accounts=listOf(a,b))
    private val shop=out.copy(title="Покупка 25 ₽ Магнит",category="Продукты")
    @Test fun delayedPairEitherOrder() {
        for(order in listOf(listOf(out,into),listOf(into,out))) {
            val paired=order.fold(d,::recordSignal)
            val e=paired.entries.single()
            assertEquals("TRANSFER",e.kind)
            assertEquals(20000L,total(paired))
            assertEquals(12500L,balance(a,paired.entries))
            assertEquals(7500L,balance(b,paired.entries))
            assertEquals(setOf(out,into),paired.undo(e).entries.toSet())
        }
    }
    @Test fun ambiguousAmountsStaySeparate() {
        val x=recordSignal(recordSignal(d,shop),into.copy(date=5000))
        assertEquals(2,x.entries.size)
        assertFalse(x.entries.any { it.kind=="TRANSFER" })
    }
    @Test fun exactReplayIgnored() {
        val x=recordSignal(d,out)
        assertEquals(x,recordSignal(x,out))
    }
    @Test fun manualMatchAndUndo() {
        val x=d.copy(entries=listOf(shop,into))
        assertEquals(listOf(into),x.matches(shop))
        val merged=x.pair(shop,into)
        assertEquals(x,merged.undo(merged.entries.single()))
        assertEquals(x,x.pair(shop,into.copy(amount=1)))
    }
    @Test fun splitKeepsEveryKopeck() {
        val x=d.copy(entries=listOf(shop))
        val y=x.split(shop,123,"Транспорт")
        assertEquals(listOf(2377L,123L),y.entries.map { it.amount })
        assertEquals(total(x),total(y))
        assertEquals(x,y.undo(y.entries.first()))
        assertEquals(x,x.split(shop,2500,"Транспорт"))
    }
    @Test fun verificationDoesNotRewriteHistory() {
        val x=d.copy(entries=listOf(shop)).reconcile("a",12000,5000)
        assertEquals(15000L,x.accounts.first().opening)
        assertEquals(12500L,balanceSeries(x,0,a,2000).points.last().value)
        assertEquals(12000L,balance(a,x.entries))
        assertEquals(0L,x.checkpoint(a)?.difference)
        assertEquals(2500L,PeriodTotals(x.entries).expense)
        assertEquals(0L,PeriodTotals(x.entries).income)
    }
    @Test fun reportedBalanceIsIndependent() {
        val p=requireNotNull(parseNotification("Покупка 25 ₽ Магнит. Баланс: 120 ₽"))
        assertEquals(12000L,p.balance)
        val x=d.copy(entries=listOf(shop.copy(reported=p.balance)))
        assertEquals(500L,x.checkpoint(a)?.difference)
        assertEquals(12500L,balance(a,x.entries))
    }
    @Test fun moreBanks() {
        assertEquals("ВТБ",bankFor("ru.vtb24.mobilebanking.android"))
        assertEquals("Газпромбанк",bankFor("ru.gazprombank.android.mobilebank.app"))
        assertEquals("Райффайзенбанк",bankFor("ru.raiffeisennews"))
        assertNull(bankFor("org.fake.sberbank"))
    }
    @Test fun rejectsAdsAndFailures() {
        listOf("Оформите карту. Покупка от 200 ₽","Не удалось списать. Оплата 80 ₽",
            "Перевод 500 ₽ в подарок","Оплата 500 ₽ — получите кешбэк").forEach { assertNull(it,parseNotification(it)) }
    }
    @Test fun kindsAndBalanceFirst() {
        assertEquals(4200L,parseNotification("Баланс 150 ₽. Списано 42 ₽")?.amount)
        assertEquals("HOLD",parseNotification("Заблокировано 100 ₽")?.kind)
        assertEquals("REFUND",parseNotification("Возвращено 100 ₽")?.kind)
        assertEquals("CANCEL",parseNotification("Отмена покупки 100 ₽")?.kind)
    }
    @Test fun legacyAndEncryptedRoundTrip() {
        val old=encode(d.copy(entries=listOf(shop)))
        val json=org.json.JSONObject(old)
        val e=json.getJSONArray("entries").getJSONObject(0)
        listOf("originals","splitId","confirmed","reported").forEach { e.remove(it) }
        val migrated=readArchive(json.toString())
        assertEquals(shop,migrated.entries.single())
        val x=migrated.split(shop,101,"Покупки").reconcile("a",8300,5000)
        val key="test-only-credential"
        val restored=readArchive(Archive.unpack(key,Archive.pack(key,encode(x))))
        assertEquals(x.entries,restored.entries)
        assertEquals(total(x),total(restored))
        assertEquals(shop,restored.undo(restored.entries.first()).entries.last())
    }
    @Test fun invalidRestoreFails() {
        assertTrue(runCatching { readArchive(encode(d.copy(entries=listOf(shop,shop)))) }.isFailure)
        assertTrue(runCatching { readArchive(encode(d.copy(entries=listOf(shop.copy(account="other"))))) }.isFailure)
    }
    @Test fun merchantAndOverride() {
        assertEquals("Магнит",merchantName(shop.title))
        assertEquals("Продукты",classify("MAGNIT",emptyMap()))
        assertEquals("Покупки",classify(shop.title,mapOf(learnedRule(shop.title)!! to "Покупки")))
    }
    @Test fun reserveAndReports() {
        val zone=ZoneOffset.UTC
        val jan=LocalDate.of(2026,1,1)
        val x=d.copy(reserve=5000,entries=listOf(shop.copy(date=jan.atStartOfDay(zone).toInstant().toEpochMilli())))
        assertEquals(2.0,Cushion(x,jan.plusMonths(1),zone).coverage!!,0.001)
        assertEquals(2500L,periodReport(x,jan,jan,zone).expense)
        assertEquals(0L,periodReport(x,jan.plusDays(1),jan.plusDays(3),zone).expense)
    }
    @Test fun strictDates() {
        assertNull(dateValue("31.02.2026"))
        assertNotNull(dateValue("29.02.2024"))
    }
    @Test fun holdIsCountedOnlyOnce() {
        val hold=shop.copy(kind="HOLD",review=true)
        val x=d.copy(entries=listOf(hold))
        assertEquals(total(x),total(x.releaseHold(hold,true)))
        assertEquals(total(d),total(x.releaseHold(hold,false)))
        assertEquals("CANCEL",x.releaseHold(hold,false).entries.single().kind)
    }
    @Test fun noPrivateReports() {
        val day=LocalDate.of(2026,1,5)
        val zone=ZoneOffset.UTC
        val x=d.copy(entries=listOf(shop.copy(date=day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())))
        assertTrue(reportSuffix(x,day,zone).contains("неделю"))
        assertEquals("",reportSuffix(x.copy(hideAmounts=true),day,zone))
        assertTrue(reportSuffix(x,day.plusMonths(1).withDayOfMonth(1),zone).contains("месяц"))
    }
    @Test fun invalidFaceAndTimestamp() {
        val vector=FloatArray(128) { 0.1f }
        val f=FaceMatch(listOf(vector))
        repeat(4) { assertFalse(f.accept(FaceSample(Float.NaN,vector))) }
        val gate=FrameGate()
        assertFalse(gate.accept(-1))
        assertTrue(gate.accept(0))
        assertFalse(gate.accept(0))
    }
    @Test fun balanceAloneIsNotIncome() {
        assertNull(parseNotification("Пополнение отклонено. Баланс: −150 ₽"))
        assertNull(parseNotification("Списание. Остаток: −150 ₽"))
    }
    @Test fun legacyPendingTransferDoesNotDoubleCredit() {
        val old=out.copy(kind="TRANSFER",to=b.id,category="Переводы")
        val x=recordSignal(d.copy(entries=listOf(old)),into)
        assertEquals(20000L,total(x))
        assertEquals(into.source,x.entries.single().pairedSource)
        assertTrue(x.entries.single().originals.isEmpty())
    }
    @Test fun reversiblePairSurvivesRestart() {
        val x=recordSignal(recordSignal(d,out),into)
        val y=decode(encode(x))
        assertEquals(setOf(out,into),y.undo(y.entries.single()).entries.toSet())
    }
}
