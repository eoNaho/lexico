package com.lexico.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable internal fun ConversationHub(lang:String,rate:Float,speech:DeviceSpeech){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var items by remember(lang){mutableStateOf<List<JSONObject>>(emptyList())}
    var scenario by remember(lang){mutableStateOf<JSONObject?>(null)}
    var turn by remember(lang){mutableIntStateOf(0)}
    var answer by remember(lang){mutableStateOf("")}
    var feedback by remember(lang){mutableStateOf<JSONObject?>(null)}
    var finished by remember(lang){mutableStateOf(false)}
    var start by remember(lang){mutableLongStateOf(0)}
    var showTranscript by remember(lang){mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var results by remember(lang){mutableStateOf<List<Boolean>>(emptyList())}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        if(ok)speech.recognize(lang){answer=it}else error="Microfone não autorizado; use o teclado."
    }
    fun mic(){if(!speech.canRecognize()){error="Reconhecimento offline indisponível.";return}
        if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)speech.recognize(lang){answer=it}
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    suspend fun refresh(){items=LocalApi.list("/conversations?language=$lang")}
    fun run(block:suspend ()->Unit){if(busy)return;scope.launch{busy=true;error=null;try{block()}catch(e:Exception){error=e.message}finally{busy=false}}}
    fun resetTurn(){feedback=null;answer="";showTranscript=false;start=SystemClock.elapsedRealtime()}
    LaunchedEffect(lang){busy=true;try{refresh()}catch(e:Exception){error=e.message}finally{busy=false}}
    DisposableEffect(Unit){onDispose{speech.stop()}}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    val s=scenario
    if(s==null){
        Section("Conversas em situações reais")
        Text("Treine três turnos consecutivos, escutando e respondendo. Os diálogos são roteirizados; o corretor usa modelos previstos.")
        items.forEach{c->ActionRow(c.getString("title"),c.getString("level")+" · "+c.getInt("recognized_turns")+"/"+c.getInt("turn_count")+" turnos reconhecidos",Icons.Outlined.ChatBubbleOutline){
            run{scenario=LocalApi.get("/conversation/"+c.getString("id"));turn=0;results=emptyList();finished=false;resetTurn()}
        }}
        if(items.isEmpty())Outline("Atualizar"){run{refresh()}}
    }else{
        Outline("Outras conversas"){speech.stop();scenario=null;run{refresh()}}
        Section(s.getString("title"))
        if(finished){
            CardBox{Text("Conversa praticada",fontWeight=FontWeight.Bold);Text("${results.count{it}} de ${results.size} respostas reconhecidas nesta sessão. Não é uma nota de fluência.")}
            Primary("Repetir conversa"){turn=0;results=emptyList();finished=false;resetTurn()}
        }else{
            val turns=s.getJSONArray("turns")
            val prompt=turns.getJSONObject(turn)
            LinearProgressIndicator(progress={(turn+1f)/turns.length()},modifier=Modifier.fillMaxWidth())
            Text("Turno ${turn+1} de ${turns.length()}")
            CardBox {
                Text("Escute seu interlocutor",fontWeight=FontWeight.Bold)
                Primary("Ouvir",icon=Icons.Outlined.VolumeUp){speech.speak(prompt.getString("prompt"),lang,rate)}
                Outline(if(showTranscript)"Ocultar transcrição" else "Ver transcrição"){showTranscript=!showTranscript}
                if(showTranscript)Text(prompt.getString("prompt"),fontWeight=FontWeight.SemiBold)
                Text(prompt.getString("goal"))
            }
            OutlinedTextField(value=answer,onValueChange={answer=it},enabled=feedback==null,modifier=Modifier.fillMaxWidth(),label={Text("Sua resposta no idioma")})
            Outline("Responder falando"){if(feedback==null&&!busy)mic()}
            val f=feedback
            if(f==null)Primary("Enviar resposta",enabled=answer.isNotBlank()&&!busy){
                speech.stop();run{feedback=LocalApi.post("/conversation/answer",obj("id" to s.getString("id"),"turn" to turn,"answer" to answer,"seconds" to ((SystemClock.elapsedRealtime()-start)/1000.0).coerceIn(0.0,3600.0)));results=results+feedback!!.getBoolean("correct")}
            }
            else{
                CardBox{Text(f.getString("feedback"),fontWeight=FontWeight.Bold);Text(f.getString("expected"));Text("${f.getDouble("seconds")} s · tempo até a resposta")}
                Primary(if(turn==turns.length()-1)"Concluir" else "Próximo turno"){speech.stop();if(turn==turns.length()-1){finished=true;run{refresh()}}else{turn++;resetTurn()}}
            }
        }
    }
}
