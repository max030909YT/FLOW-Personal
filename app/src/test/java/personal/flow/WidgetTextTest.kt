package personal.flow

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class WidgetTextTest {
    private val now=ZonedDateTime.parse("2026-03-30T12:00:00+03:00")
    private val stamp=now.toInstant().toEpochMilli()
    private val d=FlowData(name="Test",accounts=listOf(Account("a","A",100000)),
        goals=listOf(Goal(name="B",saved=20000,target=40000)))
    @Test fun hiddenOnEveryTile() {
        for(tile in Tile.entries) {
            assertFalse(widgetText(tile,d,false,now).visible)
            assertEquals(if(tile==Tile.ADD) "＋" else "••••",widgetText(tile,d.copy(hideAmounts=true),true,now).value)
        }
    }
    @Test fun availableAndGoals() {
        assertEquals(money(40000,d.currency),widgetText(Tile.DAILY,d,true,now).value)
        assertTrue(widgetText(Tile.SAVINGS,d,true,now).note.contains("50%"))
    }
    @Test fun nextBill() {
        val bill=Recurring(name="Test",amount=1000,next=stamp)
        val data=d.copy(recurring=listOf(bill.copy(paused=true,amount=20),bill.copy(income=true,amount=30),bill))
        assertEquals(money(1000,d.currency),widgetText(Tile.PAYMENT,data,true,now).value)
    }
    @Test fun expenseExclusions() {
        val entry=Entry(account="a",amount=1000,title="x",date=stamp,kind="OUT")
        val data=d.copy(entries=listOf(entry,entry.copy(kind="TRANSFER"),entry.copy(hidden=true),entry.copy(kind="REFUND",amount=100)))
        assertEquals(money(900,d.currency),widgetText(Tile.EXPENSE,data,true,now).value)
    }
}
