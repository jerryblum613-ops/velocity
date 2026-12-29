package dev.velocity

import android.app.Application
import androidx.lifecycle.*
import androidx.room.*
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Entity data class Record(@PrimaryKey val time:Long,val json:String)
@Dao interface Tests {
    @Query("SELECT * FROM Record ORDER BY time DESC") fun all():Flow<List<Record>>
    @Query("SELECT * FROM Record ORDER BY time DESC LIMIT 1") fun newest():Flow<Record?>
    @Query("SELECT * FROM Record ORDER BY time DESC LIMIT 24") suspend fun recent():List<Record>
    @Insert suspend fun add(item:Record)
    @Query("DELETE FROM Record") suspend fun clear()
}
@Database(entities=[Record::class],version=1,exportSchema=false)
abstract class Archive:RoomDatabase() { abstract fun tests():Tests }

val gson=Gson()
class Model(val app:Application):AndroidViewModel(app) {
    val prefs=app.getSharedPreferences("velocity",0)
    private val db=Room.databaseBuilder(app,Archive::class.java,"results.db").build()
    init {
        // Cancellation is asynchronous. A Room query can still own a cursor in onCleared.
        // Wait for every child of this scope to finish before releasing SQLite.
        viewModelScope.coroutineContext.job.invokeOnCompletion {
            db.queryExecutor.execute { db.close() }
        }
    }
    private val cache=mutableMapOf<Long,Result>()
    val results=db.tests().all().map { rows ->
        cache.keys.retainAll(rows.mapTo(hashSetOf()){it.time})
        rows.mapNotNull { row -> cache[row.time] ?: runCatching {
            gson.fromJson(row.json,Result::class.java).also { cache[row.time]=it }
        }.getOrNull() }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    val latest=db.tests().newest().map {row->row?.let {gson.fromJson(it.json,Result::class.java)}}
        .flowOn(Dispatchers.IO).stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),null)
    val live=MutableStateFlow(Live())
    val running=MutableStateFlow(false)
    val result=MutableStateFlow<Result?>(null)
    val notice=MutableStateFlow("")
    val gaming=MutableStateFlow(false)
    private var engine:Engine?=null
    private var job:Job?=null
    private var network:android.net.Network?=null
    @Volatile private var sequence=0L

    fun clear() {
        viewModelScope.launch {
            db.tests().clear()
            app.getSharedPreferences("rooms",0).edit().clear().apply()
            result.value=null
            if(!running.value)live.value=Live()
            withContext(Dispatchers.IO){ widget(app,null) }
            notice.value="Saved results cleared"
        }
    }
    fun networkChanged(current:android.net.Network?) {
        if(running.value && network!=null && current!=network)
            cancel(if(current==null)Problem.OFFLINE else Problem.SWITCHED)
    }
    fun cancel(reason:Problem=Problem.CANCELLED) {
        if(!running.value)return
        sequence++
        val active=engine
        engine=null
        job?.cancel()
        running.value=false
        live.value=Live(reason.title,problem=reason)
        viewModelScope.launch(Dispatchers.IO){active?.stop()}
    }
    fun start(server:String,low:Boolean,save:Boolean,gaming:Boolean,expectUnmetered:Boolean=false) {
        if(running.value)return
        val ticket=++sequence
        this.gaming.value=gaming
        network=app.manager().activeNetwork
        running.value=true
        result.value=null
        notice.value=""
        live.value=Live("Connecting")
        job=viewModelScope.launch {
            val net=network
            val watchdog=launch {
                var last=live.value.bytes
                var lastPhase=live.value.phase
                var probes=0
                while(isActive){
                    delay(3500)
                    val state=live.value
                    if(ticket==sequence && state.bytes==last && state.phase==lastPhase && state.timing.size==probes)
                        live.compareAndSet(state,state.copy(slow=true))
                    probes=state.timing.size
                    last=state.bytes
                    lastPhase=state.phase
                }
            }
            try {
                if(net==null)throw java.io.IOException()
                val link=withContext(Dispatchers.IO){app.link()}
                val quick=low || (expectUnmetered && !link.preferFull)
                val test=Engine(server,quick,{app.manager().activeNetwork==net},gaming) { update ->
                    if(ticket==sequence)live.update { previous ->
                        if(ticket!=sequence) previous else update.copy(slow=previous.slow &&
                            previous.bytes==update.bytes && previous.phase==update.phase && previous.timing.size==update.timing.size)
                    }
                }
                engine=test
                val r=test.run(link.name,link.kind=="Cellular"){
                    if(link.kind=="Wi-Fi")routerSample(app.manager(),net) else null
                }.copy(transport=link.kind,gaming=gaming,signal=link.dbm,lowData=quick)
                ensureActive()
                if(ticket!=sequence)return@launch
                result.value=r
                live.value=Live("Complete",r.down.rate,r.down.samples,1f,r.down.rate,r.ping,r.bytes)
                running.value=false
                watchdog.cancel()
                if(save) {
                    try {
                        withContext(Dispatchers.IO) {
                            db.tests().add(Record(r.time,gson.toJson(r)))
                            widget(app,r,db.tests().recent().asReversed().mapNotNull {row->runCatching {gson.fromJson(row.json,Result::class.java).down.rate}.getOrNull()})
                        }
                    } catch(e:Exception) {
                        if(isActive && ticket==sequence)notice.value="Test complete. Check History before leaving this result."
                    }
                }
            } catch(e:Exception) {
                if(ticket==sequence && isActive) {
                    val now=app.manager().activeNetwork
                    val issue=failureFor(e,now!=null,now!=net)
                    live.value=Live(issue.title,problem=issue)
                }
            } finally {
                watchdog.cancel()
                if(ticket==sequence){running.value=false;engine=null;network=null}
            }
        }
    }
    override fun onCleared() { job?.cancel();engine?.stop() }
}
