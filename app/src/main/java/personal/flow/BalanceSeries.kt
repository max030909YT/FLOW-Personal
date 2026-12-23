package personal.flow

internal data class ChartPoint(val time:Long,val value:Long)
internal class BalanceSeries(val points:List<ChartPoint>) {
    val low=points.minOf { it.value }.toDouble()
    val span=(points.maxOf { it.value }.toDouble()-low).coerceAtLeast(1.0)
}

internal fun balanceSeries(d:FlowData,since:Long,account:Account?,now:Long=System.currentTimeMillis()):BalanceSeries {
    val accounts=if(account==null) d.accounts else listOf(account)
    val ids=accounts.mapTo(hashSetOf()) { it.id }
    var value=accounts.sumOf { it.opening }
    val changes=ArrayList<ChartPoint>()
    for(e in d.entries) {
        if(e.hidden || e.date>now) continue
        var change=if(e.account in ids) delta(e,e.account) else 0L
        if(e.kind=="TRANSFER" && e.to!=e.account && e.to in ids) change+=delta(e,e.to)
        if(change==0L) continue
        if(e.date<since) value+=change else changes.add(ChartPoint(e.date,change))
    }
    changes.sortBy { it.time }
    val points=ArrayList<ChartPoint>(changes.size+1)
    points.add(ChartPoint(changes.firstOrNull()?.time ?: since,value))
    for(c in changes) {
        value+=c.value
        points.add(ChartPoint(c.time,value))
    }
    return BalanceSeries(points)
}

// Keep chronological extrema per horizontal bucket. Touch lookup always uses the full series.
internal fun chartIndices(points:List<ChartPoint>,pixels:Int):IntArray {
    val buckets=pixels.coerceAtLeast(1)
    if(points.size<=2*buckets+2) return IntArray(points.size) { it }
    val result=IntArray(buckets*2+2)
    var count=1
    val inner=points.size-2L
    for(i in 0 until buckets) {
        val first=1+(i*inner/buckets).toInt()
        val end=1+((i+1)*inner/buckets).toInt()
        var lo=first
        var hi=first
        for(j in first+1 until end) {
            if(points[j].value<points[lo].value) lo=j
            if(points[j].value>points[hi].value) hi=j
        }
        result[count++]=minOf(lo,hi)
        if(lo!=hi) result[count++]=maxOf(lo,hi)
    }
    result[count++]=points.lastIndex
    return result.copyOf(count)
}
