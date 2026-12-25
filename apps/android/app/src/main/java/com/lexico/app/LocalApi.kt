package com.lexico.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class LessonSummary(val id:String,val language:String,val level:String,val title:String,val theme:String,val completed:Boolean) {
    companion object { fun from(j:JSONObject)=LessonSummary(j.getString("id"),j.getString("language"),j.getString("level"),j.getString("title"),j.getString("theme"),j.optBoolean("completed")) }
}
data class Term(val word:String,val meaning:String) {
    companion object {fun from(j:JSONObject)=Term(j.getString("word"),j.getString("meaning"))}
}
data class SavedWord(val id:Int,val word:String,val meaning:String,val isDue:Boolean) {
    companion object {fun from(j:JSONObject)=SavedWord(j.getInt("id"),j.getString("word"),j.getString("meaning"),j.optBoolean("is_due"))}
}
data class Lesson(
    val id:String,val language:String,val level:String,val title:String,val theme:String,
    val passage:String,val translation:String,val question:String,val answers:List<String>,
    val prompt:String,val target:String,val words:List<Term>,val dialogue:String,val reply:String,val timeGoal:Int
) {
    companion object { fun from(j:JSONObject)=Lesson(j.getString("id"),j.getString("language"),j.getString("level"),j.getString("title"),j.getString("theme"),j.getString("passage"),j.getString("translation"),j.getString("question"),
        j.getJSONArray("answers").strings(),j.getString("prompt"),j.getString("target"),j.getJSONArray("words").objects().map{ Term.from(it) },j.getString("dialogue"),j.getString("reply"),j.getInt("time_goal"))}
}
data class LevelProgress(val level:String,val label:String,val total:Int,val completed:Int) {
    companion object {fun from(j:JSONObject)=LevelProgress(j.getString("level"),j.getString("label"),j.getInt("total"),j.getInt("completed"))}
}
data class Summary(val attempts:Int=0,val accuracy:Int?=null,val minutes:Double=0.0,val today:Double=0.0,val completed:Int=0,val words:Int=0,val due:Int=0,val levels:List<LevelProgress> = emptyList()) {
    companion object {fun from(j:JSONObject)=Summary(j.getInt("attempts"),if(j.isNull("accuracy"))null else j.getInt("accuracy"),j.getDouble("minutes"),j.getDouble("today_minutes"),j.getInt("lessons_completed"),j.getInt("words"),j.getInt("due"),j.getJSONArray("levels").objects().map{ LevelProgress.from(it) })}
}
data class Settings(val name:String="Estudante",val lang:String="fr",val frLevel:String="A1",val enLevel:String="A1",val goal:Int=20,val rate:Float=.9f) {
    fun level(l:String)=if(l=="fr")frLevel else enLevel
    companion object {fun from(j:JSONObject)=Settings(j.getString("name"),j.getString("language"),j.getString("fr_level"),j.getString("en_level"),j.getInt("goal"),j.getDouble("speech_rate").toFloat())}
}
data class Result(val correct:Boolean,val expected:String,val feedback:String,val seconds:Double,val goal:Int,val selfAssessed:Boolean) {
    companion object {fun from(j:JSONObject)=Result(j.getBoolean("correct"),j.getString("expected"),j.getString("feedback"),j.getDouble("seconds"),j.getInt("time_goal"),j.optBoolean("self_assessed"))}
}
internal fun JSONArray.objects()=(0 until length()).map{getJSONObject(it)}
internal fun JSONArray.strings()=(0 until length()).map{getString(it)}
internal fun obj(vararg fields:Pair<String,Any?>)=JSONObject().apply{fields.forEach{(k,v)->put(k,v)}}
object LocalApi {
    const val BASE="http://127.0.0.1:8765/api"
    private suspend fun raw(path:String,body:JSONObject?=null,timeout:Int=6000):String=withContext(Dispatchers.IO) {
        val c=URL(BASE+path).openConnection() as HttpURLConnection
        c.connectTimeout=3000;c.readTimeout=timeout
        c.instanceFollowRedirects=false
        try {
            c.setRequestProperty("Accept","application/json")
            if(body!=null){
                c.requestMethod="POST";c.doOutput=true
                c.setRequestProperty("Content-Type","application/json; charset=utf-8")
                c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
            }
            val code=c.responseCode
            val stream=if(code in 200..299)c.inputStream else c.errorStream
            val text=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?:""
            if(code !in 200..299)throw IllegalStateException(runCatching{JSONObject(text).optString("error")}.getOrNull().takeUnless{it.isNullOrBlank()}?:"Erro HTTP $code")
            text
        } catch(e:java.net.ConnectException){throw IllegalStateException("Servidor local indisponível. Abra o Termux e execute bash start-termux.sh.")}
        finally{c.disconnect()}
    }
    internal suspend fun get(path:String)=JSONObject(raw(path))
    internal suspend fun post(path:String,body:JSONObject,timeout:Int=6000)=JSONObject(raw(path,body,timeout))
    internal suspend fun list(path:String)=JSONArray(raw(path)).objects()
    suspend fun transcribe(file:java.io.File,lang:String):String=withContext(Dispatchers.IO){
        require(lang=="fr"||lang=="en")
        val c=URL(BASE+"/speech/transcribe?language=$lang").openConnection() as HttpURLConnection
        c.connectTimeout=3000;c.readTimeout=200000;c.instanceFollowRedirects=false
        try{
            c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","audio/wav")
            c.setFixedLengthStreamingMode(file.length())
            c.outputStream.use{out->file.inputStream().use{it.copyTo(out)}}
            val code=c.responseCode
            val raw=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?:""
            val j=JSONObject(raw)
            if(code !in 200..299)throw IllegalStateException(j.optString("error","Falha na transcrição."))
            j.getString("text")
        }finally{c.disconnect()}
    }
    suspend fun synthesize(lang:String,text:String,rate:Float,file:java.io.File)=withContext(Dispatchers.IO){
        require(lang=="fr"||lang=="en")
        val c=URL(BASE+"/tutor/tts").openConnection() as HttpURLConnection
        c.connectTimeout=3000;c.readTimeout=100000;c.instanceFollowRedirects=false
        try{
            c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json")
            c.outputStream.use{it.write(obj("language" to lang,"text" to text,"rate" to rate).toString().toByteArray(Charsets.UTF_8))}
            if(c.responseCode !in 200..299)throw IllegalStateException("Voz neural indisponível.")
            c.inputStream.use{input->file.outputStream().use{out->
                val buffer=ByteArray(8192);var total=0
                while(true){val n=input.read(buffer);if(n<0)break;total+=n;check(total<=10_000_000);out.write(buffer,0,n)}
            }}
        }finally{c.disconnect()}
    }
    suspend fun settings()=Settings.from(get("/settings"))
    suspend fun update(body:JSONObject)=Settings.from(post("/settings",body))
    suspend fun catalog(lang:String,level:String)=JSONArray(raw("/catalog?language=$lang&level=$level")).objects().map{ LessonSummary.from(it) }
    suspend fun lesson(id:String)=Lesson.from(get("/lesson/$id"))
    suspend fun summary(lang:String)=Summary.from(get("/summary?language=$lang"))
    suspend fun words(lang:String,due:Boolean=false)=JSONArray(raw("/words?language=$lang"+if(due)"&due=1" else "")).objects().map{ SavedWord.from(it) }
    suspend fun saveWord(id:String,word:String)=SavedWord.from(post("/words",obj("lesson" to id,"word" to word)))
    suspend fun saveCustomWord(lang:String,word:String,meaning:String)=SavedWord.from(post("/words/custom",obj("language" to lang,"word" to word,"meaning" to meaning)))
    suspend fun attempt(id:String,mode:String,answer:String,seconds:Double)=Result.from(post("/attempt",obj("lesson" to id,"mode" to mode,"answer" to answer,"seconds" to seconds.coerceIn(0.0,3600.0))))
    suspend fun complete(id:String){post("/complete",obj("lesson" to id))}
    suspend fun review(id:Int,rating:String){post("/review",obj("id" to id,"rating" to rating))}
}
