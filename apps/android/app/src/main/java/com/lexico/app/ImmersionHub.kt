package com.lexico.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URLEncoder

@Composable internal fun ImmersionHub(lang:String,initialId:String?,rate:Float,speech:DeviceSpeech,onWordSaved:()->Unit){
    val scope=rememberCoroutineScope()
    var docs by remember(lang){mutableStateOf<List<JSONObject>>(emptyList())}
    var doc by remember(lang){mutableStateOf<JSONObject?>(null)}
    var index by remember(lang){mutableIntStateOf(0)}
    var visible by remember{mutableStateOf(true)}
    var translation by remember{mutableStateOf(false)}
    var repeat by remember{mutableStateOf(false)}
    var word by remember{mutableStateOf("")}
    var meaning by remember{mutableStateOf("")}
    var note by remember{mutableStateOf("")}
    var matches by remember{mutableStateOf<List<JSONObject>>(emptyList())}
    var onlyMarks by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf<String?>(null)}
    val media=remember{LocalMediaPlayer{status=it}}
    DisposableEffect(Unit){onDispose{media.stop();speech.stop()}}
    fun stop(){media.stop();speech.stop()}
    fun current():JSONObject=doc!!.getJSONArray("segments").getJSONObject(index)
    fun reset(){visible=true;translation=false;word="";meaning="";matches=emptyList();note=current().optString("note")}
    suspend fun loadList(){docs=LocalApi.list("/immersion?language=$lang")}
    suspend fun open(id:String){stop();doc=LocalApi.get("/immersion/$id");index=doc!!.getInt("resume");reset()}
    suspend fun mark(action:String,vararg fields:Pair<String,Any?>){
        val base=obj("id" to doc!!.getString("id"),"segment" to index,"action" to action)
        fields.forEach{(k,v)->base.put(k,v)}
        doc=LocalApi.post("/immersion/state",base)
    }
    fun run(block:suspend ()->Unit){if(busy)return;scope.launch{busy=true;status=null;try{block()}catch(e:Exception){status=e.message?:"Falha local."}finally{busy=false}}}
    LaunchedEffect(lang,initialId){busy=true;try{loadList();if(!initialId.isNullOrBlank())open(initialId)}catch(e:Exception){status=e.message}finally{busy=false}}
    Heading("Imersão.","Textos, áudios e expressões da sua biblioteca")
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    status?.let{Text(it,style=MaterialTheme.typography.bodyMedium)}
    val d=doc
    if(d==null){
        Text("Adicione textos ou legendas SRT com áudio autorizado pelo dashboard. Os exemplos iniciais já estão disponíveis.")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(!onlyMarks,{onlyMarks=false},label={Text("Todos")})
            FilterChip(onlyMarks,{onlyMarks=true},label={Text("Marcados")})
        }
        docs.filter{!onlyMarks||it.getInt("bookmarked")>0}.forEach{x->
            ActionRow(x.getString("title"),x.getString("level")+" · "+x.getInt("completed")+"/"+x.getInt("segments_count")+" trechos · "+(if(x.getBoolean("has_audio"))"Áudio" else "Texto"),Icons.Outlined.MenuBook){run{open(x.getString("id"))}}
        }
        Outline("Atualizar biblioteca"){run{loadList()}}
    }else{
        val segs=d.getJSONArray("segments");val s=segs.getJSONObject(index)
        Outline("Voltar à biblioteca"){stop();doc=null;run{loadList()}}
        Section(d.getString("title"))
        Text("Trecho ${index+1} de ${segs.length()} · "+d.getString("level"))
        LinearProgressIndicator(progress={segs.objects().count{it.getBoolean("completed")}.toFloat()/segs.length()},modifier=Modifier.fillMaxWidth())
        if(d.getBoolean("has_audio")){
            CardBox{
                val start=if(s.isNull("start_ms"))null else s.getInt("start_ms")
                val end=if(s.isNull("end_ms"))null else s.getInt("end_ms")
                Primary(if(start==null)"Reproduzir áudio" else "Escutar trecho",icon=Icons.Outlined.PlayArrow){
                    speech.stop();media.play(d.getString("id"),start,end,rate,repeat)
                }
                Outline("Parar áudio"){stop()}
                if(start!=null)Row{Checkbox(repeat,{repeat=it});Text("Repetir o trecho",Modifier.padding(top=12.dp))}
                else Text("Áudio sem intervalos SRT. Reproduz a partir do início.",style=MaterialTheme.typography.bodySmall)
            }
        }
        Outline(if(visible)"Ocultar texto" else "Mostrar texto"){visible=!visible}
        if(visible)SelectionContainer{Text(s.getString("text"),fontSize=23.sp,lineHeight=34.sp)}
        Primary("Ouvir com voz do dispositivo",icon=Icons.Outlined.VolumeUp){media.stop();speech.speak(s.getString("text"),lang,rate)}
        if(s.optString("translation").isNotBlank()){
            Outline(if(translation)"Ocultar tradução" else "Ver tradução"){translation=!translation}
            if(translation)CardBox{Text(s.getString("translation"),fontSize=18.sp)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton(onClick={if(index>0)run{stop();index--;mark("resume");reset()}},enabled=index>0&&!busy,modifier=Modifier.weight(1f)){Text("Anterior")}
            OutlinedButton(onClick={if(index<segs.length()-1)run{stop();index++;mark("resume");reset()}},enabled=index<segs.length()-1&&!busy,modifier=Modifier.weight(1f)){Text("Próximo")}
        }
        Primary(if(s.getBoolean("completed"))"Trecho praticado" else "Marcar como praticado",enabled=!s.getBoolean("completed")&&!busy){run{mark("complete");status="Trecho registrado."}}
        Outline(if(s.getBoolean("bookmarked"))"Remover marcação" else "Marcar trecho"){run{mark("bookmark","value" to !s.getBoolean("bookmarked"))}}
        CardBox{
            Text("Consultar expressão",fontWeight=FontWeight.Bold)
            OutlinedTextField(word,{word=it},modifier=Modifier.fillMaxWidth(),label={Text("Palavra ou frase")},singleLine=true)
            Primary("Buscar no dicionário local",enabled=word.isNotBlank()&&!busy){run{
                val q=URLEncoder.encode(word,"UTF-8");matches=LocalApi.list("/immersion/lookup?language=$lang&word=$q")
                meaning=matches.firstOrNull()?.optString("meaning")?:""
                if(matches.isEmpty())status="Sem correspondência local. Você pode informar o significado."
            }}
            matches.forEach{m->Text(m.getString("word")+" — "+m.getString("meaning"))}
            OutlinedTextField(meaning,{meaning=it},modifier=Modifier.fillMaxWidth(),label={Text("Significado em português")})
            Primary("Guardar para revisão",enabled=word.isNotBlank()&&meaning.isNotBlank()&&!busy){run{LocalApi.saveCustomWord(lang,word,meaning);word="";meaning="";matches=emptyList();onWordSaved();status="Expressão guardada."}}
        }
        CardBox{
            Text("Minha anotação",fontWeight=FontWeight.Bold)
            OutlinedTextField(note,{note=it},modifier=Modifier.fillMaxWidth(),label={Text("Anotação")})
            Primary("Salvar anotação",enabled=!busy){run{mark("note","note" to note);status="Anotação salva."}}
        }
        val marked=segs.objects().filter{it.getBoolean("bookmarked")}
        if(marked.isNotEmpty()){
            Section("Trechos marcados")
            marked.forEach{x->ActionRow("Trecho "+(x.getInt("index")+1),x.getString("text").take(60),Icons.Outlined.BookmarkBorder){run{stop();index=x.getInt("index");mark("resume");reset()}}}
        }
    }
}
