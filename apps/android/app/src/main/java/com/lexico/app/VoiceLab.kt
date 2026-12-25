package com.lexico.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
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
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File

@Composable internal fun VoiceLab(lang:String,rate:Float,speech:DeviceSpeech,referenceId:String?){
    val ctx=LocalContext.current;val scope=rememberCoroutineScope()
    val recorder=remember{VoiceRecorder(ctx)}
    var clip by remember{mutableStateOf<File?>(null)}
    var player by remember{mutableStateOf<MediaPlayer?>(null)}
    var recording by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var available by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf<String?>(null)}
    var transcript by remember{mutableStateOf("")}
    var reference by remember(lang){mutableStateOf<Lesson?>(null)}
    var pending by remember{mutableStateOf("record")}
    fun stopPlayer(){player?.release();player=null}
    fun record(){
        if(recording||busy)return
        stopPlayer();speech.stop();clip?.delete();clip=null;transcript="";status=null
        recorder.begin();recording=true
        scope.launch{
            try{clip=recorder.capture();status=if(clip==null)"Nenhuma gravação capturada." else "Gravação pronta. Ouça ou transcreva."}
            catch(e:Exception){status=e.message?:"Falha na gravação."}
            finally{recording=false}
        }
    }
    fun recognize(){if(!recording&&!busy){stopPlayer();speech.recognize(lang){transcript=it}}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        if(ok){if(pending=="record")record()else recognize()}else status="Permissão de microfone negada."
    }
    fun ask(action:String){
        pending=action
        if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){if(action=="record")record()else recognize()}
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(lang,referenceId){try{available=LocalApi.get("/speech/status").optBoolean("available");if(referenceId!=null)reference=LocalApi.lesson(referenceId)}catch(e:Exception){status=e.message}}
    DisposableEffect(Unit){onDispose{recorder.close();player?.release();clip?.delete();speech.stop()}}
    Heading("Laboratório de voz.","Escute, repita e compare sua fala.")
    reference?.let{l->CardBox{
        Text("Frase de referência",fontWeight=FontWeight.Bold)
        Text(l.target,fontSize=25.sp,lineHeight=33.sp)
        Text(l.prompt)
        Primary("Ouvir referência",icon=Icons.Outlined.VolumeUp,enabled=!recording&&!busy){stopPlayer();speech.speak(l.target,lang,rate)}
    }}
    CardBox{
        Text("Sua gravação",fontWeight=FontWeight.Bold)
        Text("Até 30 segundos, armazenados temporariamente no aparelho. Não é enviada a serviços externos.")
        if(recording)Primary("Parar gravação"){recorder.stop()}
        else Primary("Gravar minha voz",icon=Icons.Outlined.Mic,enabled=!busy){ask("record")}
        val f=clip
        if(f!=null&&!recording){
            Outline("Ouvir minha gravação"){
                try{speech.stop();stopPlayer();val p=MediaPlayer();player=p;p.setDataSource(f.absolutePath);p.setOnCompletionListener{if(player===p)stopPlayer()};p.prepare();p.start()}
                catch(_:Exception){stopPlayer();status="Não foi possível reproduzir a gravação."}
            }
            Outline("Parar reprodução"){stopPlayer()}
            Outline("Descartar gravação"){stopPlayer();f.delete();clip=null;transcript=""}
            Text(if(available)"Whisper local configurado" else "Whisper opcional não configurado")
            Primary("Transcrever com Whisper",enabled=available&&!busy){
                stopPlayer();busy=true
                scope.launch{try{transcript=LocalApi.transcribe(f,lang);status="Transcrição concluída. Revise possíveis erros."}catch(e:Exception){status=e.message}finally{busy=false}}
            }
        }
    }
    CardBox{
        Text("Reconhecimento offline do Android",fontWeight=FontWeight.Bold)
        Text("Alternativa ao Whisper, se o pacote local do idioma estiver instalado.")
        Primary("Falar e transcrever",enabled=!recording&&!busy&&speech.canRecognize()){ask("android")}
    }
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    status?.let{Text(it)}
    if(transcript.isNotBlank())CardBox{
        Text("Transcrição",fontWeight=FontWeight.Bold);Text(transcript,fontSize=20.sp)
        reference?.let{Text("Modelo: "+it.target)}
        Text("Compare as palavras; transcrição incorreta pode ocorrer mesmo com pronúncia correta. Sem pontuação fonética.")
    }
}
