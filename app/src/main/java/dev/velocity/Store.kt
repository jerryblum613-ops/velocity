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
    @Insert suspend fun add(item:Record)
    @Query("DELETE FROM Record") suspend fun clear()
}
@Database(entities=[Record::class],version=1,exportSchema=false)
abstract class Archive:RoomDatabase() { abstract fun tests():Tests }

val gson=Gson()
class Model(val app:Application):AndroidViewModel(app) {
    val prefs=app.getSharedPreferences("velocity",0)
    private val db=Room.databaseBuilder(app,Archive::class.java,"results.db").build()
    val results=db.tests().all().map { rows -> rows.map { gson.fromJson(it.json,Result::class.java) } }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    val live=MutableStateFlow(Live())
    val running=MutableStateFlow(false)
    val result=MutableStateFlow<Result?>(null)
    private var engine:Engine?=null
    private var job:Job?=null
    fun clear() {
        viewModelScope.launch {
            db.tests().clear()
            result.value=null
            widget(app,null)
        }
    }
    fun cancel() {
        job?.cancel()
        engine?.stop()
    }
    fun start(server:String,low:Boolean,save:Boolean,gaming:Boolean) {
        if(running.value) return
        running.value=true
        result.value=null
        job=viewModelScope.launch {
            val net=app.manager().activeNetwork
            try {
                if(net==null) throw java.io.IOException("Offline • connect to a network")
                val link=app.link()
                val test=Engine(server,low,{ app.manager().activeNetwork==net },gaming) { live.value=it }
                engine=test
                val r=test.run(link.name,link.kind=="Cellular").copy(transport=link.kind,gaming=gaming)
                if(save) {
                    db.tests().add(Record(r.time,gson.toJson(r)))
                    widget(app,r)
                }
                result.value=r
                live.value=Live("Complete",r.down.rate,r.down.samples,1f,r.down.rate,r.ping,r.bytes)
            } catch(e:Exception) {
                live.value=Live(if(!isActive || e is CancellationException) "Test stopped"
                    else e.message?.take(100) ?: "Test interrupted")
            } finally { running.value=false; engine=null }
        }
    }
    override fun onCleared() { cancel(); db.close() }
}
