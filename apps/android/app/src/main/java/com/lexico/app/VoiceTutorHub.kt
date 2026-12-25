package com.lexico.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.media.MediaPlayer
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable private fun TutorPortrait(lang:String,state:String){
    val animation=rememberInfiniteTransition(label="tutor")
    val motion by animation.animateFloat(.18f,1f,infiniteRepeatable(tween(240),RepeatMode.Reverse),label="mouth")
    val color=if(lang=="fr")Color(0xFF2338F4) else Color(0xFFFF5838)
    Row(Modifier.fillMaxWidth().background(color,RoundedCornerShape(24.dp)).padding(18.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Canvas(Modifier.size(104.dp)){
            val w=size.width;val h=size.height;val ink=Color(0xFF171416);val skin=Color(0xFFF4EFE4)
            drawCircle(Color(0xFFDAF840),w*.49f,Offset(w*.5f,h*.5f))
            drawOval(ink,Offset(w*.11f,h*.53f),Size(w*.78f,h*.55f))
            drawOval(ink,Offset(w*.22f,h*.08f),Size(w*.56f,h*.70f))
            drawOval(skin,Offset(w*.29f,h*.21f),Size(w*.42f,h*.51f))
            drawOval(ink,Offset(w*.22f,h*.08f),Size(w*.56f,h*.23f))
            drawCircle(ink,w*.025f,Offset(w*.41f,h*.42f));drawCircle(ink,w*.025f,Offset(w*.59f,h*.42f))
            val mouth=if(state=="Falando")h*(.03f+.07f*motion) else h*.025f
            drawOval(ink,Offset(w*.43f,h*.58f),Size(w*.14f,mouth))
        }
        Column(Modifier.weight(1f)){
            Text(if(lang=="fr")"Camille." else "Alex.",fontSize=32.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text(state,color=Color.White,fontWeight=FontWeight.Medium)
        }
    }
}

@Composable internal fun VoiceTutorHub(lang:String,level:String,rate:Float,speech:DeviceSpeech){
    val ctx=LocalContext.current;val scope=rememberCoroutineScope()
    val recorder=remember(lang){VoiceRecorder(ctx)}
    var catalog by remember(lang){mutableStateOf<JSONObject?>(null)}
    var session by remember(lang){mutableStateOf<JSONObject?>(null)}
    var status by remember(lang){mutableStateOf("")}
    var state by remember(lang){mutableStateOf("Pronto")}
    var mode by remember(lang){mutableStateOf("guided")}
    var selected by remember(lang){mutableStateOf("")}
    var aiTopic by remember(lang){mutableStateOf("daily")}
    var autoCards by remember(lang){mutableStateOf(true)}
    var autoTurn by remember(lang){mutableStateOf(false)}
    var showPrompt by remember(lang){mutableStateOf(true)}
    var voiceAvailable by remember(lang){mutableStateOf(false)}
    var neuralAvailable by remember(lang){mutableStateOf(false)}
    var player by remember(lang){mutableStateOf<MediaPlayer?>(null)}
    var playingFile by remember(lang){mutableStateOf<File?>(null)}
    var playbackToken by remember(lang){mutableIntStateOf(0)}
    fun stopPlayback(){playbackToken++;speech.stop();player?.release();player=null;playingFile?.delete();playingFile=null}
    var answer by remember(lang){mutableStateOf("")}
    var source by remember(lang){mutableStateOf("typed")}
    var started by remember(lang){mutableStateOf(SystemClock.elapsedRealtime())}
    var legacy by remember(lang){mutableStateOf(false)}
    var recording by remember(lang){mutableStateOf(false)}
    var busy by remember(lang){mutableStateOf(false)}
    var pending by remember(lang){mutableStateOf(false)}
    var androidPending by remember(lang){mutableStateOf(false)}
    var alive by remember(lang){mutableStateOf(true)}
    fun fail(e:Exception){if(e is CancellationException)throw e;status=e.message?:"Falha no tutor."}
    fun load(){scope.launch{try{catalog=LocalApi.get("/tutor?language=$lang");val engines=LocalApi.get("/tutor/status");voiceAvailable=engines.optJSONObject("stt")?.optBoolean("available")==true;neuralAvailable=engines.optJSONObject("tts")?.optBoolean("available")==true;val options=catalog?.optJSONArray("guided")?.objects().orEmpty();if(selected.isBlank())selected=(options.firstOrNull{it.optString("level")==level}?:options.firstOrNull())?.optString("id").orEmpty()}catch(e:Exception){fail(e)}}}
    lateinit var capture:()->Unit
    lateinit var play:()->Unit
    fun submit(text:String,kind:String){
        val current=session?:return
        if(busy||recording||text.isBlank()||current.optBoolean("finished"))return
        stopPlayback();busy=true;state="Pensando";status=""
        scope.launch{
            try{
                session=LocalApi.post("/tutor/answer",obj("session" to current.getString("id"),"turn" to current.getInt("turn_count"),"answer" to text,"source" to kind,"seconds" to ((SystemClock.elapsedRealtime()-started)/1000.0).coerceIn(0.0,3600.0)),120000)
                answer="";source="typed";busy=false;state="Pronto";started=SystemClock.elapsedRealtime()
                if(autoTurn&&alive)play()
            }catch(e:Exception){fail(e)}finally{busy=false;if(state=="Pensando")state="Pronto"}
        }
    }
    capture={
        if(!busy&&!recording&&session?.optBoolean("finished")==false&&alive){
            stopPlayback();recording=true;state="Ouvindo";status="";recorder.begin()
            scope.launch{
                var file:java.io.File?=null
                var submitAfter=false
                try{
                    file=recorder.capture(true)
                    recording=false
                    if(file!=null){busy=true;state="Transcrevendo";val text=LocalApi.transcribe(file,lang);answer=text;source="whisper";status="Transcrição pronta; revise se necessário.";busy=false;state="Pronto";submitAfter=autoTurn&&alive&&text.isNotBlank()}
                    else status="Não detectei fala. Toque no microfone para tentar novamente."
                }catch(e:Exception){fail(e)}finally{file?.delete();recording=false;busy=false;if(state=="Ouvindo"||state=="Transcrevendo")state="Pronto"}
                if(submitAfter)submit(answer,"whisper")
            }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        if(ok&&pending)capture() else if(ok&&androidPending)speech.recognize(lang){answer=it;source="android"} else if(!ok){autoTurn=false;status="Permita o microfone para conversar."};pending=false;androidPending=false
    }
    fun ask(){if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)capture() else {pending=true;permission.launch(Manifest.permission.RECORD_AUDIO)}}
    // Keep asynchronous TTS callbacks bound to the latest session/state.
    val latestCapture by rememberUpdatedState(newValue={ask()})
    play={
        val s=session
        if(s!=null&&!busy&&!recording){
            stopPlayback();val token=playbackToken;val text=s.optString("prompt")
            fun complete(ok:Boolean){
                if(alive&&token==playbackToken){state="Pronto";started=SystemClock.elapsedRealtime();if(ok&&autoTurn&&voiceAvailable&&session?.optBoolean("finished")==false)latestCapture()}
            }
            fun fallback(){state="Falando";speech.speak(text,lang,rate){ok->complete(ok)}}
            if(!neuralAvailable)fallback()
            else{
                busy=true;state="Preparando voz"
                scope.launch{
                    var file:File?=null
                    try{
                        val clip=File.createTempFile("lexico-tts-",".wav",ctx.cacheDir);file=clip
                        LocalApi.synthesize(lang,text,rate,clip);busy=false
                        if(alive&&token==playbackToken){
                            val p=MediaPlayer();player=p;playingFile=clip;file=null
                            p.setDataSource(clip.absolutePath)
                            p.setOnCompletionListener{if(player===p){p.release();player=null;playingFile?.delete();playingFile=null;complete(true)}}
                            p.setOnErrorListener{_,_,_->if(player===p){p.release();player=null;playingFile?.delete();playingFile=null;complete(false)};true}
                            p.prepare();state="Falando";p.start()
                        }
                    }catch(e:Exception){
                        if(e is CancellationException)throw e
                        if(alive&&token==playbackToken){player?.release();player=null;playingFile?.delete();playingFile=null;busy=false;status="Voz neural indisponível; tentando voz offline do Android.";fallback()}
                    }finally{file?.delete();busy=false}
                }
            }
        }
    }
    LaunchedEffect(lang){load()}
    DisposableEffect(lang){alive=true;onDispose{alive=false;recorder.close();stopPlayback()}}
    Heading("Tutor.","Conversa real, no seu ritmo.")
    TutorPortrait(lang,state)
    if(legacy){Outline("Voltar à conversa"){legacy=false};ConversationHub(lang,rate,speech);return}
    status.takeIf{it.isNotBlank()}?.let{Text(it,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    val current=session
    if(current==null){
        CardBox{
            Text("Como quer conversar?",fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                FilterChip(selected=mode=="guided",onClick={mode="guided"},label={Text("Guiado")})
                FilterChip(selected=mode=="ai",onClick={mode="ai"},label={Text("IA local")},enabled=catalog?.optJSONObject("ai")?.optBoolean("configured")==true)
            }
            if(mode=="guided"){
                val options=catalog?.optJSONArray("guided")?.objects().orEmpty()
                options.sortedBy{it.optString("level")!=level}.forEach{opt->
                    Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=selected==opt.optString("id"),onClick={selected=opt.optString("id")});Text(opt.optString("level")+" · "+opt.optString("title"))}
                }
            }else catalog?.optJSONArray("topics")?.objects()?.forEach{opt->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=aiTopic==opt.optString("id"),onClick={aiTopic=opt.optString("id")});Text(opt.optString("title"))}}
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=autoCards,onCheckedChange={autoCards=it});Text("Salvar sugestões no baralho")}
            Primary("Começar diálogo",enabled=!busy&&(mode=="ai"||selected.isNotBlank())){
                busy=true;scope.launch{try{session=LocalApi.post("/tutor/start",obj("language" to lang,"level" to level,"mode" to mode,"scenario" to selected,"topic" to aiTopic,"auto_cards" to autoCards));started=SystemClock.elapsedRealtime();status=""}catch(e:Exception){fail(e)}finally{busy=false}}
            }
            Text(if(voiceAvailable)"Whisper local disponível" else "Whisper não configurado · teclado e fala offline do Android")
            Text(if(neuralAvailable)"Voz neural multilíngue configurada" else "Voz offline do sistema")
        }
        val recent=catalog?.optJSONArray("sessions")?.objects().orEmpty()
        if(recent.isNotEmpty()){Section("Continuar");recent.take(5).forEach{s->Outline(s.optString("topic")+" · "+s.optInt("turn_count")+" turnos"){scope.launch{try{session=LocalApi.get("/tutor/session/"+s.getString("id"));answer="";started=SystemClock.elapsedRealtime()}catch(e:Exception){fail(e)}}}}}
        Outline("Exercícios de diálogo anteriores"){legacy=true}
        Outline("Atualizar motores"){load()}
    }else{
        val done=current.optBoolean("finished")
        CardBox{
            Text(current.optString("topic")+" · "+current.optString("level")+" · "+current.optInt("turn_count")+" turnos",fontWeight=FontWeight.Bold)
            if(showPrompt||done)Text(current.optString("prompt"),fontSize=25.sp,lineHeight=31.sp)
            else Text("Escute sem ler a frase.")
            Primary(if(state=="Falando")"Repetir" else "Ouvir",enabled=!busy&&!recording){play()}
            if(!done)Outline(if(showPrompt)"Ocultar texto" else "Mostrar texto"){showPrompt=!showPrompt}
            if(!done&&current.optString("goal").isNotBlank())Text(current.optString("goal"))
            if(!done)Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=autoTurn,onCheckedChange={autoTurn=it},enabled=voiceAvailable&&!busy&&!recording);Text("Mãos livres: ouvir e enviar voz automaticamente")}
        }
        if(!done)CardBox{
            if(recording)Primary("Encerrar gravação"){recorder.stop()}
            else Primary("Falar com "+if(lang=="fr")"Camille" else "Alex",enabled=voiceAvailable&&!busy){ask()}
            if(!voiceAvailable)Outline("Transcrição offline do Android"){if(!busy){if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)speech.recognize(lang){answer=it;source="android"} else {androidPending=true;permission.launch(Manifest.permission.RECORD_AUDIO)}}}
            OutlinedTextField(value=answer,onValueChange={answer=it;source="typed"},label={Text("Sua resposta")},modifier=Modifier.fillMaxWidth(),enabled=!busy&&!recording,maxLines=4)
            Primary("Enviar resposta",enabled=answer.isNotBlank()&&!busy&&!recording){autoTurn=false;submit(answer,source)}
            Outline("Pausar voz"){autoTurn=false;recorder.stop();stopPlayback();state="Pronto"}
        }
        val history=current.optJSONArray("history")?.objects().orEmpty()
        if(history.isNotEmpty()){Section("Sua conversa");history.asReversed().forEach{turn->CardBox{
            Text(turn.optString("prompt"),fontWeight=FontWeight.Bold);Text("Você: "+turn.optString("answer"));Text(turn.optString("feedback"))
            if(turn.optString("correction").isNotBlank()){Text(turn.optString("correction"),fontWeight=FontWeight.Bold);Text(turn.optString("meaning"));if(!turn.isNull("card_id"))Text("No baralho de revisão")}
            Text("Resposta: "+turn.optString("seconds")+" s · motor: "+turn.optLong("latency_ms")+" ms",fontSize=12.sp)
        }}}
        if(!done)Primary("Encerrar sessão",enabled=!busy&&!recording){autoTurn=false;stopPlayback();scope.launch{try{session=LocalApi.post("/tutor/finish",obj("session" to current.getString("id")))}catch(e:Exception){fail(e)}}}
        if(!busy&&!recording)Outline("Voltar às situações"){autoTurn=false;recorder.stop();stopPlayback();session=null;answer="";load()}
    }
}
