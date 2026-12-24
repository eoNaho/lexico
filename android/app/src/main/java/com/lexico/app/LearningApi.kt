package com.lexico.app

import org.json.JSONObject

internal data class QuizQuestion(val id:String,val level:String,val prompt:String,val options:List<String>){
    companion object { fun from(j:JSONObject)=QuizQuestion(j.getString("id"),j.getString("level"),j.getString("prompt"),j.getJSONArray("options").strings()) }
}
internal data class GrammarTopic(val id:String,val level:String,val title:String,val explanation:String,val examples:List<String>,val question:QuizQuestion,val status:String){
    companion object{fun from(j:JSONObject)=GrammarTopic(j.getString("id"),j.getString("level"),j.getString("title"),j.getString("explanation"),j.getJSONArray("examples").strings(),QuizQuestion.from(j.getJSONObject("question")),j.getString("status"))}
}
internal data class GrammarFeedback(val correct:Boolean,val expected:String,val explanation:String)
internal data class TrainingTask(val kind:String,val id:String,val lesson:String,val mode:String,val title:String,val detail:String,val minutes:Int,val done:Boolean=false,val unavailable:Boolean=false,val level:String=""){
    companion object{fun from(j:JSONObject)=TrainingTask(j.getString("kind"),j.optString("id"),j.optString("lesson"),j.optString("mode"),j.getString("title"),j.getString("detail"),j.getInt("minutes"),j.optBoolean("done"),j.optBoolean("unavailable"),j.optString("level"))}
}
internal data class TrainingError(val lesson:String,val title:String,val level:String,val mode:String,val answer:String,val expected:String){
    companion object{fun from(j:JSONObject)=TrainingError(j.getString("lesson"),j.getString("title"),j.getString("level"),j.getString("mode"),j.getString("answer"),j.getString("expected"))}
}
internal data class SkillStat(val skill:String,val attempts:Int,val accuracy:Int?,val averageSeconds:Double?){
    companion object{fun from(j:JSONObject)=SkillStat(j.getString("skill"),j.getInt("attempts"),if(j.isNull("accuracy"))null else j.getInt("accuracy"),if(j.isNull("average_seconds"))null else j.getDouble("average_seconds"))}
}
internal data class TrainingPlan(val tasks:List<TrainingTask>,val skills:List<SkillStat>,val errors:Int,val note:String){
    companion object{fun from(j:JSONObject)=TrainingPlan(j.getJSONArray("tasks").objects().map{TrainingTask.from(it)},j.getJSONArray("skills").objects().map{SkillStat.from(it)},j.getInt("errors"),j.getString("note"))}
}
internal data class DailySession(val day:String,val level:String,val total:Int,val completed:Int,val tasks:List<TrainingTask>,val note:String){
    companion object{fun from(j:JSONObject)=DailySession(j.getString("day"),j.getString("level"),j.getInt("total"),j.getInt("completed"),j.getJSONArray("tasks").objects().map{TrainingTask.from(it)},j.getString("note"))}
}
internal object LearningApi{
    suspend fun session(lang:String)=LocalApi.get("/session?language=$lang").optJSONObject("session")?.let{DailySession.from(it)}
    suspend fun startSession(lang:String,level:String)=DailySession.from(LocalApi.post("/session/start",obj("language" to lang,"level" to level)))

    suspend fun grammar(lang:String)=LocalApi.list("/grammar?language=$lang").map{GrammarTopic.from(it)}
    suspend fun plan(lang:String,level:String)=TrainingPlan.from(LocalApi.get("/plan?language=$lang&level=$level"))
    suspend fun errors(lang:String)=LocalApi.list("/errors?language=$lang").map{TrainingError.from(it)}
    suspend fun questions(lang:String)=LocalApi.get("/diagnostic?language=$lang").getJSONArray("questions").objects().map{QuizQuestion.from(it)}
    suspend fun check(id:String,answer:String):GrammarFeedback{
        val j=LocalApi.post("/grammar/answer",obj("id" to id,"answer" to answer))
        return GrammarFeedback(j.getBoolean("correct"),j.getString("expected"),j.getString("explanation"))
    }
    suspend fun assess(lang:String,answers:Map<String,String>)=LocalApi.post("/diagnostic",obj("language" to lang,"answers" to JSONObject(answers)))
}
