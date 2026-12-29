package dev.velocity

import kotlin.math.*

data class Factor(val name:String,val weight:Int,val raw:String,val points:Double?)
data class Score(val value:Int,val factors:List<Factor>,val limit:Int?) {
    val rating get()=grade(value)
    fun dimensions()=listOf("Throughput" to factors.take(2),"Responsiveness" to factors.subList(2,5),
        "Stability" to factors.drop(5)).map { (title,group)->
        val valid=group.filter{it.points!=null}
        val points=if(valid.isEmpty())null else (valid.sumOf{it.points!!*it.weight}/valid.sumOf{it.weight}).roundToInt()
        title to if(points==null)"Unavailable" else grade(points)+" · "+points+(if(valid.size<group.size)"*" else "")
    }
    private fun grade(value:Int)=when {
        value>=90->"Excellent"
        value>=75->"Very good"
        value>=60->"Good"
        value>=40->"Fair"
        else->"Poor"
    }
    val partial get()=factors.any{it.points==null}
}

fun Result.replyRate():Double?=probeLog?.takeIf{it.size>=8}?.let { log->
    100.0*log.count {it!=null}/log.size
}
fun Result.loadedPeak()=listOfNotNull(down.loaded,up.loaded).maxOrNull()

fun Result.score()=qualityScore(down.rate,up.rate,ping,down.loaded,up.loaded,jitter,replyRate(),probeLog?.count{it==null}?:0)

fun stabilityScore(log:List<Double?>):Score {
    val times=log.filterNotNull()
    val variation=typicalJitter(log)
    return qualityScore(null,null,median(times),null,null,variation,
        if(log.size>=8)100.0*times.size/log.size else null,log.count{it==null})
}

private fun qualityScore(download:Double?,upload:Double?,idle:Double?,busyDown:Double?,busyUp:Double?,
                         variation:Double?,replies:Double?,misses:Int):Score {
    fun rate(v:Double,full:Int)=100*ln(1+v)/ln(1.0+full)
    fun lower(v:Double,good:Int,bad:Int)=100*(bad-v)/(bad-good)
    val loaded=listOfNotNull(busyDown,busyUp).maxOrNull()
    val ping=idle?:0.0
    val factors=listOf(
        Factor("Download",25,download?.let{it.f()+" Mbps"}?:"Unavailable",download?.let{rate(it,100)}),
        Factor("Upload",15,upload?.let{it.f()+" Mbps"}?:"Unavailable",upload?.let{rate(it,20)}),
        Factor("Idle delay",15,idle.ms(),idle?.let{lower(it,20,200)}),
        Factor("Busy downloading",10,busyDown.ms(),busyDown?.let{lower(it,40,300)}),
        Factor("Busy uploading",10,busyUp.ms(),busyUp?.let{lower(it,40,300)}),
        Factor("Idle jitter",10,variation.ms(),variation?.let{lower(it,5,60)}),
        Factor("HTTP replies",15,replies?.let{it.f()+"%"}?:"Unavailable",replies?.let{(it-80)*5})
    ).map {it.copy(points=it.points?.coerceIn(0.0,100.0))}
    val available=factors.filter{it.points!=null}.sumOf{it.weight}
    require(available>0)
    val mean=factors.sumOf{(it.points?:0.0)*it.weight}/available
    // A single failed HTTP exchange is evidence, but not a reliable outage rate.
    val repeatedMisses=replies?.takeIf{misses>=2}?:100.0
    val cap=when {
        repeatedMisses<90 || (download?:100.0)<2 || (upload?:20.0)<.5 || ping>=250 || (loaded?:0.0)>=500 ->39
        repeatedMisses<97 || ping>=150 || (loaded?:0.0)>=250 || (download?:100.0)<5 || (upload?:20.0)<2 ->59
        ping>=90 || (loaded?:0.0)>=150 || ((loaded?:ping)-ping)>=100 ->74
        else -> null
    }
    return Score(mean.roundToInt().coerceAtMost(cap?:100),factors,cap)
}

fun Result.comparable(history:List<Result>)=history.filter {
    it.time<time && it.transport==transport && it.network==network && sameEndpoint(it) &&
        it.gaming==gaming && it.lowData==lowData
}.sortedByDescending{it.time}
fun Result.typical(prior:List<Result>,upload:Boolean=false)=prior.filter{it.time>=time-30L*86400000}
    .takeIf{it.size>=3}?.let{median(it.map {r->if(upload)r.up.rate else r.down.rate})}

fun Result.takeaway(history:List<Result>):Insight {
    if(edgeSet().size>1)return Insight("The serving edge changed","Repeat the test on the same route before comparing timings.")
    val local=router?.jitter
    if(local!=null && jitter>=20 && local<=5)
        return Insight("Steadier timing to the router","Router jitter was ${local.ms()} and server jitter was ${jitter.ms()}. Try another server to check whether the route matters.")
    if(local!=null && local>=20 && jitter>=20)
        return Insight("Timing varied on both paths","Try again near the router. Local congestion or how the router handles echo could affect the reading.")
    if((probeLog?.count{it==null}?:0)>=2 && (replyRate()?:100.0)<97) return Insight("Some requests went unanswered",
        "Only ${replyRate()!!.f()}% of HTTP checks returned. Repeat on a different connection to see if it persists.")
    if((penalty()?:0.0)>=50 || ping>100 || jitter>25)return insight(history)
    if((changes(idleLog?:idle).maxOrNull()?:0.0)>max(80.0,4*jitter))
        return Insight("A brief delay stood out","Typical jitter was ${jitter.ms()}, but one change exceeded 80 ms. Try Stability to see if delays repeat.")
    if(transport=="Wi-Fi" && signal!=null && signal< -75)
        return Insight(if(down.rate>=25)"Fast download, weak Wi-Fi signal" else "Weak Wi-Fi signal",
            "Signal was $signal dBm at the start. Try the same test near your router.")
    val typical=typical(comparable(history))
    if(typical!=null && typical>0 && down.rate<typical*.75)
        return Insight("Download is ${(100*(1-down.rate/typical)).roundToInt()}% below usual",
            "Your 30-day median was ${typical.f()} Mbps. Pause other transfers and try again.")
    if(up.rate<5)return Insight("Backups may take a while","Upload measured ${up.rate.f()} Mbps. Schedule large backups outside calls.")
    if(!gaming && down.rate>=62.5 && ping<=120 && jitter<=30)
        return Insight("Room for multiple 4K streams","At 25 Mbps each, about ${floor(down.rate*.8/25).toInt().coerceAtLeast(1)} could fit with 20% of capacity left for other traffic.")
    return insight(history)
}

data class ActivityFit(val title:String,val icon:Int,val rating:String,val explanation:String)
fun Result.activities():List<ActivityFit> {
    val replies=replyRate()
    val busy=loadedPeak()
    fun fit(name:String,icon:Int,d:Int,u:Int=0,delay:Int=0,variation:Int=0,busyLimit:Int=0):ActivityFit {
        val notes=mutableListOf<String>()
        var grade=2
        fun check(title:String,v:Double?,limit:Int,suffix:String,minimum:Boolean=false){
            if(limit==0)return
            if(v==null){notes+="$title unavailable";return}
            val ratio=if(minimum)v/limit else limit/v.coerceAtLeast(.001)
            if(ratio<1)grade=min(grade,if(ratio<.65)0 else 1)
            notes+="$title ${v.f()} $suffix (aim for ${if(minimum)"≥" else "≤"}$limit)"
        }
        check("Download",down.rate,d,"Mbps",true)
        check("Upload",up.rate,u,"Mbps",true)
        check("Idle",ping,delay,"ms")
        check("Jitter",jitter,variation,"ms")
        check("Busy",busy,busyLimit,"ms")
        if(delay>0){
            check("Replies",replies,98,"%",true)
            if((replies?:100.0)<95 && (probeLog?.count{it==null}?:0)>=2)grade=0
            if(replies==null || down.loaded==null || up.loaded==null)notes+="Partial timing assessment"
        }
        return ActivityFit(name,icon,listOf("Limited","Borderline","Good fit")[grade],notes.joinToString("  ·  "))
    }
    return listOf(fit("Online gaming",22,5,2,60,15,100),fit("4K streaming",23,25),
        fit("Video calls",24,5,5,120,30,200),fit("Large downloads",25,100),
        fit("Cloud backups",26,0,20),fit("Several users",27,100,20,100,25,180))
}

fun durationLabel(seconds:Double):String {
    if(!seconds.isFinite() || seconds<=0)return "Unavailable"
    val s=ceil(seconds).toLong()
    return when {
        s>=86400 -> "${s/86400} d ${s/3600%24} h"
        s>=3600 -> "${s/3600} h ${s/60%60} min"
        s>=60 -> "${s/60} min ${s%60} s"
        else -> "$s s"
    }
}
