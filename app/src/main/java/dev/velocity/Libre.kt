package dev.velocity

import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

const val DIRECTORY="https://librespeed.org/backend-servers/servers.php"
const val LIBRE="libre:"
const val MIB=1_048_576
data class Station(val name:String,val base:String,val community:Boolean=true)
data class StationReport(val name:String?,val trials:List<RouteTrial>)

fun pool(value:String):List<Station> {
    if(!value.startsWith(LIBRE))return emptyList()
    return gson.fromJson(value.removePrefix(LIBRE),Array<Station>::class.java)
        .distinctBy{it.base}.take(3)
}
fun pack(stations:List<Station>):String {
    require(stations.size in 1..3)
    return LIBRE+gson.toJson(stations)
}
fun backend(input:String):String {
    val url=input.trim().toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
        url.query==null && url.fragment==null && url.encodedPath.matches(Regex("/[a-zA-Z0-9_./-]*")))
    return url.toString().trimEnd('/')
}

// Only recognize the standard PHP layout. Never accept an absolute or
// cross-host endpoint supplied in a directory field.
fun parseStations(json:String):List<Station> =
    JsonParser.parseString(json).asJsonArray.take(150).mapNotNull { entry ->
        runCatching {
            val obj=entry.asJsonObject
            val name=obj["name"].asString
            require(name.length in 1..90 && name.none{it.isISOControl()})
            val path=when(obj["dlURL"].asString){
                "backend/garbage.php" -> "backend/"
                "garbage.php" -> ""
                else -> error("Unsupported layout")
            }
            require(listOf("pingURL","ulURL").all{obj[it].asString==path+"empty.php"})
            val base=backend(obj["server"].asString)+path.removeSuffix("/").let{if(it.isEmpty())"" else "/$it"}
            val host=base.toHttpUrl()
            require(host.port==443 && host.host.matches(Regex("[a-z0-9.-]+[.][a-z]{2,}")))
            Station(name,base)
        }.getOrNull()
    }.distinctBy{it.base}.sortedBy{it.name}

private val directoryClient=OkHttpClient.Builder().followRedirects(false)
    .callTimeout(4,TimeUnit.SECONDS).retryOnConnectionFailure(false).build()

suspend fun directory():List<Station> = withContext(Dispatchers.IO) {
    val call=directoryClient.newCall(Request.Builder().url(DIRECTORY).build())
    call.execute().use { response ->
        if(!response.isSuccessful)throw IOException("Directory unavailable")
        val source=response.body!!.source()
        if(source.request(128*1024L))throw IOException("Unexpected directory size")
        try { parseStations(source.readUtf8()).ifEmpty{throw IOException("No compatible servers")} }
        catch(e:RuntimeException){throw IOException("Invalid directory",e)}
    }
}

fun librePath(bytes:Int,upload:Boolean):String {
    if(upload || bytes==0)return "empty.php?cors=true"
    require(bytes>0 && bytes%MIB==0)
    return "garbage.php?ckSize=${bytes/MIB}"
}

fun serverLabel(server:String)=when {
    server==EDGE -> "Auto · Cloudflare"
    server.startsWith(LIBRE) -> pool(server).singleOrNull()?.name?:"LibreSpeed · Auto"
    else -> server.removePrefix("https://")
}
