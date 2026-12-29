package dev.velocity

import kotlin.math.*

data class Insight(val title:String,val explanation:String)

// Compare only prior completed tests from the same visible route and measurement profile.
fun Result.insight(history:List<Result>):Insight {
    if(gaming && probeLog?.any {it==null}==true)
        return Insight("Some replies were missed","Repeat the test on a quieter connection. An HTTP timeout alone cannot establish packet loss.")
    val load=listOfNotNull(down.loaded?.let{"downloads" to it},up.loaded?.let{"uploads" to it})
        .maxByOrNull {it.second}
    if(load!=null && load.second-ping>=50)
        return Insight("Delay rises during ${load.first}",
            "Latency rose from ${ping.ms()} to ${load.second.ms()}. Pause other transfers before calls or games.")
    if(jitter>25) return Insight("Timing varied between probes",
        "Jitter was ${jitter.ms()}. Try a quieter connection and compare again.")
    if(ping>100) return Insight("Responses took ${ping.ms()}",
        "This path may feel slow in calls and games. Compare another server or network.")
    if(gaming) return if(ping<=60 && jitter<=15 && down.rate>=5 && up.rate>=2)
        Insight("Responsive at idle","This test meets our gaming targets. Your game server and busy networks can behave differently.")
        else Insight("Games may feel uneven",reason(Use("Gaming",5,2,60,15))+". Try another connection before playing.")
    if(up.rate<5) return Insight("Uploads may limit calls","Below 5 Mbps up. Pause cloud backups and test again.")
    val prior=if(network.isBlank() || network==transport) emptyList() else history.asSequence()
        .filter {it.time<time && it.time>=time-30L*86400000 && it.network==network &&
            it.transport==transport && it.server==server && it.gaming==gaming && it.lowData==lowData && it.down.rate>0}
        .toList()
    if(prior.size>=3) {
        val week=prior.filter {time-it.time<=7L*86400000}
        if(week.size>=3 && down.rate>week.maxOf {it.down.rate}*1.01)
            return Insight("Fastest download in seven days",
                "Ahead of ${week.size} earlier tests on $network using this server.")
        val typical=median(prior.map {it.down.rate})!!
        val diff=100*(down.rate/typical-1)
        if(abs(diff)>=10 && abs(diff)<10000)
            return Insight("Download ${abs(diff).roundToInt()}% ${if(diff>0)"above" else "below"} median",
                "Compared with ${prior.size} earlier tests on $network using this server in the last 30 days.")
    }
    return when {
        down.rate>=25 -> Insight("Enough bandwidth for 4K","This test cleared our 25 Mbps streaming target. Other devices share that capacity.")
        down.rate>=5 -> Insight("Enough bandwidth for calls","Both directions cleared 5 Mbps. Video quality also depends on the service.")
        else -> Insight("Limited download capacity","Try a lower streaming quality or compare another network.")
    }
}

enum class Problem(val title:String,val help:String) {
    OFFLINE("Offline","Connect to Wi-Fi or mobile data to test. Saved results are available in History."),
    CANCELLED("Stopped","Test stopped. No partial result was saved."),
    SWITCHED("New network","Your connection changed. Start again to measure just the current network."),
    TIMEOUT("Timed out","The server took too long to respond. Retry or choose another server in Settings."),
    LOOKUP("No response","We couldn’t find the server. Check your connection and DNS settings."),
    BUSY("Server limit","The server asked us to slow down or is unavailable. Wait before retrying or choose an authorized alternative in Settings."),
    SERVER("Interrupted","The server didn’t complete the transfer. Retry or choose a different server in Settings.")
}
fun failureFor(error:Throwable,online:Boolean,changed:Boolean)=when {
    !online -> Problem.OFFLINE
    changed -> Problem.SWITCHED
    error is ServerBusy -> Problem.BUSY
    error is java.net.UnknownHostException -> Problem.LOOKUP
    error is java.io.InterruptedIOException -> Problem.TIMEOUT
    else -> Problem.SERVER
}
