package com.lexico.app

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

private val skillNames=mapOf("comprehension" to "Compreensão", "listening" to "Escuta", "production" to "Produção", "dictation" to "Ditado", "grammar" to "Gramática")
private val modeNames=mapOf("read" to "Leitura","listen" to "Escuta","build" to "Montagem","write" to "Produção","dictation" to "Ditado","dialogue" to "Diálogo")
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LearningHub(lang:String,level:String,openLesson:(String,String)->Unit,openReview:()->Unit,openImmersion:(String)->Unit,openDeck:(String)->Unit,applyLevel:(String)->Unit){
    val scope=rememberCoroutineScope()
    var section by remember(lang){mutableStateOf("plan")}
    var plan by remember(lang){mutableStateOf<TrainingPlan?>(null)}
    var session by remember(lang){mutableStateOf<DailySession?>(null)}
    var grammar by remember(lang){mutableStateOf<List<GrammarTopic>>(emptyList())}
    var errors by remember(lang){mutableStateOf<List<TrainingError>>(emptyList())}
    var topic by remember(lang){mutableStateOf<GrammarTopic?>(null)}
    var grammarLevel by remember(lang,level){mutableStateOf(level)}
    var selected by remember{mutableStateOf("")}
    var feedback by remember{mutableStateOf<GrammarFeedback?>(null)}
    var questions by remember(lang){mutableStateOf<List<QuizQuestion>>(emptyList())}
    var answers by remember(lang){mutableStateOf<Map<String,String>>(emptyMap())}
    var index by remember(lang){mutableIntStateOf(0)}
    var report by remember(lang){mutableStateOf<JSONObject?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    suspend fun refresh(){plan=LearningApi.plan(lang,level);grammar=LearningApi.grammar(lang);errors=LearningApi.errors(lang);session=LearningApi.session(lang)}
    fun run(action:suspend ()->Unit){if(busy)return;scope.launch{busy=true;error=null;try{action()}catch(e:Exception){error=e.message?:"Falha ao carregar treino."}finally{busy=false}}}
    fun showTopic(t:GrammarTopic){section="grammar";topic=t;selected="";feedback=null;grammarLevel=t.level}
    LaunchedEffect(lang,level){busy=true;try{refresh();report=LocalApi.get("/diagnostic/latest?language=$lang").optJSONObject("report")}catch(e:Exception){error=e.message}finally{busy=false}}
    Heading("Seu treino.", "Estruturas, compreensão e resposta rápida · ${lang.uppercase()} $level")
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        FilterChip(section=="plan",{section="plan"},label={Text("Plano")})
        FilterChip(section=="grammar",{section="grammar";topic=null},label={Text("Gramática")})
        FilterChip(section=="errors",{section="errors"},label={Text("Erros")})
    }
    Outline("Diagnóstico de nível"){section="diagnostic"}
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let{CardBox{Text(it,color=MaterialTheme.colorScheme.error);Outline("Atualizar"){run{refresh()}}}}
    when(section){
        "plan"->{
            Section("Hoje")
            val p=plan
            if(p!=null){
                val daily=session
                if(daily==null)Primary("Iniciar sessão de hoje",enabled=!busy){run{session=LearningApi.startSession(lang,level)}}
                else CardBox{
                    Text("Sessão de ${daily.day} · ${daily.level}",fontWeight=FontWeight.Bold)
                    Text("${daily.completed} de ${daily.total} atividades registradas")
                    LinearProgressIndicator(progress={daily.completed.toFloat()/daily.total.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())
                }
                (daily?.tasks?:p.tasks).filter{!it.unavailable}.forEach{t->ActionRow((if(t.done)"✓ " else "")+t.title,"${t.detail} · ~${t.minutes} min",Icons.Outlined.ArrowForward){
                    when(t.kind){"review"->openReview();"grammar"->grammar.firstOrNull{it.id==t.id}?.let{showTopic(it)};"lesson"->openLesson(t.lesson,t.mode);"immersion"->openImmersion(t.id);"deck"->openDeck(t.level.ifBlank{level})}
                }}
                Text(daily?.note?:p.note,style=MaterialTheme.typography.bodySmall)
                Section("Habilidades")
                p.skills.forEach{s->CardBox{
                    Text(skillNames[s.skill]?:s.skill,fontWeight=FontWeight.Bold)
                    Text(if(s.attempts==0)"Sem registros" else "${s.accuracy}% · ${s.attempts} respostas recentes")
                    if(s.accuracy!=null) LinearProgressIndicator(progress={s.accuracy/100f},modifier=Modifier.fillMaxWidth())
                    s.averageSeconds?.let{Text("Tempo médio nos acertos: $it s",style=MaterialTheme.typography.bodySmall)}
                }}
            }
        }
        "grammar"->{
            val t=topic
            if(t==null){
                Section("Gramática")
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    listOf("A1","A2","B1","B2","C1","C2").forEach{l->FilterChip(grammarLevel==l,{grammarLevel=l},label={Text(l)})}
                }
                grammar.filter{it.level==grammarLevel}.forEach{g->ActionRow(g.title,when(g.status){"correct"->"Última resposta reconhecida";"review"->"Retomar";else->"Nova estrutura"},Icons.Outlined.MenuBook){showTopic(g)}}
            }else{
                Outline("Todas as estruturas"){topic=null}
                Section(t.title)
                CardBox{Text(t.explanation);t.examples.forEach{Text(it,fontWeight=FontWeight.SemiBold)}}
                Text(t.question.prompt,fontWeight=FontWeight.Bold)
                t.question.options.forEach{choice->OutlinedCard(onClick={if(feedback==null)selected=choice}){
                    Row(Modifier.fillMaxWidth().padding(10.dp)){RadioButton(selected==choice,{if(feedback==null)selected=choice},enabled=feedback==null);Text(choice,Modifier.weight(1f))}
                }}
                feedback?.let{f->CardBox{Text(if(f.correct)"Correto!" else "Compare com o modelo",fontWeight=FontWeight.Bold);Text(f.expected);Text(f.explanation)}}
                if(feedback==null)Primary("Verificar",enabled=selected.isNotBlank()&&!busy){run{feedback=LearningApi.check(t.id,selected);refresh()}}
                else Outline("Tentar novamente"){selected="";feedback=null}
            }
        }
        "errors"->{
            Section("Caderno de erros")
            Text("Últimas dificuldades por lição e modo. Um novo acerto retira a dificuldade da lista.")
            if(errors.isEmpty())CardBox{Text("Nenhuma dificuldade pendente.")}
            errors.forEach{e->CardBox{
                Text("${e.title} · ${modeNames[e.mode]?:e.mode}",fontWeight=FontWeight.Bold)
                Text("Sua resposta: ${e.answer}");Text("Modelo: ${e.expected}")
                Primary("Praticar de novo"){openLesson(e.lesson,e.mode)}
            }}
        }
        "diagnostic"->{
            Section("Diagnóstico inicial")
            Text("12 questões de gramática e registro. Não avalia fala, audição nem certifica CEFR.")
            val r=report
            if(r!=null){
                CardBox{
                    Text("Ponto de partida sugerido: ${r.getString("recommended")}",fontWeight=FontWeight.Bold)
                    Text("${r.getInt("correct")} de ${r.getInt("total")} respostas reconhecidas")
                    Text(r.getString("note"))
                    Primary("Usar nível sugerido"){applyLevel(r.getString("recommended"))}
                }
                r.getJSONArray("gaps").objects().forEach{g->ActionRow(g.getString("title"),g.getString("level")+" · estrutura a revisar",Icons.Outlined.MenuBook){grammar.firstOrNull{it.id==g.getString("id")}?.let{showTopic(it)}}}
                Outline("Refazer diagnóstico"){questions=emptyList();answers=emptyMap();index=0;report=null}
            }else if(questions.isEmpty()){
                Primary("Começar",enabled=!busy){run{questions=LearningApi.questions(lang);answers=emptyMap();index=0}}
            }else{
                val q=questions[index]
                LinearProgressIndicator(progress={(index+1f)/questions.size},modifier=Modifier.fillMaxWidth())
                Text("Questão ${index+1} de ${questions.size} · ${q.level}")
                Text(q.prompt,fontWeight=FontWeight.Bold)
                q.options.forEach{choice->OutlinedCard(onClick={answers=answers+(q.id to choice)}){
                    Row(Modifier.fillMaxWidth().padding(10.dp)){RadioButton(answers[q.id]==choice,{answers=answers+(q.id to choice)});Text(choice,Modifier.weight(1f))}
                }}
                Primary(if(index==questions.lastIndex)"Ver resultado" else "Próxima",enabled=answers.containsKey(q.id)&&!busy){
                    if(index<questions.lastIndex)index++ else run{report=LearningApi.assess(lang,answers);refresh()}
                }
                if(index>0) Outline("Anterior"){index--}
            }
        }
    }
}
