package com.lexico.app

import androidx.compose.foundation.layout.*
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

private val cardTypes=mapOf("recognition" to "Reconhecer expressão","production" to "Produzir expressão","listening" to "Escuta ativa","sentence" to "Construir frase","cloze" to "Completar lacuna","comprehension" to "Compreensão","grammar" to "Gramática","dialogue" to "Responder em contexto")
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun DeckHub(lang:String,initialLevel:String,rate:Float,speech:DeviceSpeech){
    val scope=rememberCoroutineScope()
    var level by remember(lang,initialLevel){mutableStateOf(initialLevel)}
    var overview by remember(lang){mutableStateOf<List<JSONObject>>(emptyList())}
    var q by remember(lang){mutableStateOf<JSONObject?>(null)}
    var revealed by remember{mutableStateOf(false)}
    var typed by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    val card=q?.optJSONArray("cards")?.optJSONObject(0)
    suspend fun refresh(){q=LocalApi.get("/deck/queue?language=$lang&level=$level");overview=LocalApi.list("/decks?language=$lang");revealed=false;typed=""}
    fun run(block:suspend ()->Unit){if(busy)return;scope.launch{busy=true;error=null;try{block()}catch(e:Exception){error=e.message}finally{busy=false}}}
    LaunchedEffect(lang,level){busy=true;try{refresh()}catch(e:Exception){error=e.message}finally{busy=false}}
    DisposableEffect(Unit){onDispose{speech.stop()}}
    Heading("Baralhos.","Recuperação ativa · sem IA ou internet")
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("A1","A2","B1","B2","C1","C2").forEach{l->FilterChip(level==l,{if(!busy){speech.stop();level=l}},label={Text(l)})}
    }
    overview.firstOrNull{it.getString("level")==level}?.let{x->CardBox{
        Text("${x.getInt("total")} cartões no nível",fontWeight=FontWeight.Bold)
        Text("${x.getInt("due")} para revisar · ${x.getInt("new")} novos · "+(q?.optInt("new_remaining_today")?:0)+" novos disponíveis hoje")
    }}
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    if(card==null){
        CardBox{Text("Nenhum cartão disponível agora. Volte quando houver revisões ou selecione outro nível.")}
        Outline("Atualizar"){run{refresh()}}
    }else{
        val kind=card.getString("kind")
        CardBox{
            Text(cardTypes[kind]?:kind,fontWeight=FontWeight.Bold)
            Text(card.getString("source"),style=MaterialTheme.typography.bodySmall)
            if(kind=="comprehension"||kind=="dialogue"||kind=="cloze")Text(card.optString("context"),style=MaterialTheme.typography.bodyLarge)
            Text(card.getString("front"),fontSize=27.sp,lineHeight=34.sp,fontWeight=FontWeight.SemiBold)
            val voice=card.optString("speak")
            if(voice.isNotBlank()&&(revealed||kind=="listening"||kind=="recognition"||kind=="comprehension")){
                Primary("Ouvir",icon=Icons.Outlined.VolumeUp){speech.speak(voice,lang,rate)}
            }
            if(!revealed){
                OutlinedTextField(typed,{typed=it},modifier=Modifier.fillMaxWidth(),label={Text("Sua resposta (opcional)")})
                Primary("Revelar resposta"){revealed=true}
            }else{
                HorizontalDivider()
                Text(card.getString("back"),fontSize=24.sp,fontWeight=FontWeight.Bold)
                if(typed.isNotBlank())Text("Você respondeu: $typed")
                if(kind=="grammar")Text(card.optString("context"))
                Text("Compare com seu próprio entendimento. Outras formulações podem ser válidas.")
            }
        }
        if(revealed){
            Text("Como foi recuperar a resposta?",fontWeight=FontWeight.Bold)
            listOf("again" to "Não lembrei", "hard" to "Difícil", "good" to "Bom", "easy" to "Fácil").forEach{(k,label)->
                Outline(label){run{speech.stop();LocalApi.post("/deck/review",obj("language" to lang,"level" to level,"id" to card.getString("id"),"rating" to k));refresh()}}
            }
        }
    }
}
