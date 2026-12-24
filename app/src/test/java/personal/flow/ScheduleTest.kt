package personal.flow

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ScheduleTest {
    private val zone=ZoneId.of("Europe/Moscow")
    private val date=LocalDate.of(2028,1,31)
    private val now=date.atTime(12,0).atZone(zone)
    private val bill=Recurring("r","Платёж",1000,date.stamp(zone),cadence=Cadence.MONTH,anchorDay=date.toEpochDay())
    private val data=FlowData("QA",accounts=listOf(Account("a","Банк",10000)),recurring=listOf(bill))
    private fun dates(r:Recurring=bill,n:Long=90)=r.occurrences(date,date.plusDays(n),zone).map { it.next.localDay(zone) }.toList()
    @Test fun monthEndDoesNotDrift() {
        assertEquals(listOf(date,date.plusMonths(1),date.plusMonths(2),date.plusMonths(3)),dates())
        assertEquals(31,dates()[2].dayOfMonth)
    }
    @Test fun februaryLeapAnniversary() {
        val leap=date.plusMonths(1)
        val r=bill.copy(anchorDay=leap.toEpochDay(),cadence=Cadence.YEAR)
        assertEquals(28,r.firstDue(leap.plusDays(1),zone)!!.next.localDay(zone).dayOfMonth)
        assertEquals(29,r.firstDue(leap.plusYears(4),zone)!!.next.localDay(zone).dayOfMonth)
    }
    @Test fun quarterly() {
        assertEquals(listOf(date,date.plusMonths(3)),dates(bill.copy(cadence=Cadence.QUARTER)))
    }
    @Test fun weekAndFortnightIncludeEnd() {
        assertEquals(5,dates(bill.copy(cadence=Cadence.WEEK),28).size)
        assertEquals(3,dates(bill.copy(cadence=Cadence.FORTNIGHT),28).size)
    }
    @Test fun excludedPausedAndEnd() {
        val r=bill.copy(excluded=setOf(date.toEpochDay()),endDay=date.plusMonths(1).toEpochDay())
        assertEquals(listOf(date.plusMonths(1)),dates(r))
        assertNull(r.firstDue(date.plusMonths(2),zone))
        assertTrue(dates(bill.copy(paused=true)).isEmpty())
    }
    @Test fun localDaySurvivesTravelAndDst() {
        val ny=ZoneId.of("America/New_York")
        val march=LocalDate.of(2028,3,6)
        val weekly=bill.copy(cadence=Cadence.WEEK,anchorDay=march.toEpochDay())
        val stamps=weekly.occurrences(march,march.plusDays(7),ny).map { it.next }.toList()
        assertEquals(march,stamps.first().localDay(ny))
        assertEquals(167L,Duration.ofMillis(stamps.last()-stamps.first()).toHours())
    }
    @Test fun oldDataStaysOneTime() {
        val old=org.json.JSONObject(encode(data))
        val r=old.getJSONArray("recurring").getJSONObject(0)
        listOf("cadence","anchorDay","endDay","excluded").forEach { r.remove(it) }
        val restored=readArchive(old.toString())
        assertEquals(Cadence.ONCE,restored.recurring.single().cadence)
        assertEquals(1,restored.calendar(date,date.plusYears(1),zone).size)
        assertNull(restored.recurring.single().firstDue(date.plusDays(1),zone))
    }
    @Test fun scheduleArchive() {
        val r=bill.copy(excluded=setOf(date.toEpochDay()),endDay=date.plusYears(2).toEpochDay())
        val x=data.copy(recurring=listOf(r))
        val key="test-only-secret"
        assertEquals(r,readArchive(Archive.unpack(key,Archive.pack(key,encode(x)))).recurring.single())
    }
    @Test fun monthWidgetAndAnalyticsAgree() {
        val feb=now.plusDays(1)
        assertEquals(1000L,MonthlyPlan(data,feb).due)
        assertEquals(1000L,Spending(data,feb).scheduled(29))
        assertEquals(0L,Spending(data,feb).scheduled(28))
        assertEquals(money(1000,"RUB"),widgetText(Tile.PAYMENT,data,true,feb).value)
        assertEquals(9000L,Outlook(data,feb,29).closing)
    }
    @Test fun shortfallBeforePayday() {
        val salary=bill.copy(id="pay",income=true,amount=60000,anchorDay=date.plusDays(5).toEpochDay())
        val x=data.copy(recurring=listOf(bill.copy(amount=13000),salary))
        val o=Outlook(x,now,7)
        assertEquals(date,o.shortage?.day)
        assertEquals(57000L,o.closing)
        assertEquals(0L,o.safeDaily)
        assertEquals(-3000L,Outlook(x,now,7,includeIncome=false).closing)
    }
    @Test fun safeRateBoundedByEarlyBalance() {
        val salary=bill.copy(income=true,amount=90000,anchorDay=date.plusDays(5).toEpochDay())
        val x=data.copy(recurring=listOf(salary))
        assertEquals(2000L,Outlook(x,now,7).safeDaily)
        assertNull(Outlook(x,now,7,2000).shortage)
        assertNotNull(Outlook(x,now,7,2001).shortage)
    }
    @Test fun scenarioDoesNotChangeBalance() {
        val x=data.copy(reserve=2000,goals=listOf(Goal(name="Цель",target=5000,saved=1000)))
        val o=Outlook(x,now,7,100,900,date.plusDays(1))
        assertEquals(4400L,o.closing)
        assertEquals(7000L,o.opening)
        assertEquals(10000L,total(x))
        assertEquals(0,x.entries.size)
    }
    @Test fun goalRounding() {
        val g=Goal(name="Цель",target=10001,due=date.plusMonths(2).stamp(zone))
        assertEquals(3334L,monthlyGoal(g,date,zone))
        assertNull(monthlyGoal(g,date.plusMonths(3),zone))
    }
    @Test fun futureTransactionsDoNotChangeOpening() {
        val x=data.copy(entries=listOf(Entry(account="a",title="Доход",amount=555,kind="IN",date=date.plusDays(1).stamp(zone))))
        assertEquals(10000L,Outlook(x,now,30).opening)
    }
}
