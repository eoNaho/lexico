package com.lexico.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Paper=Color(0xFFF4F1E9)
private val Ink=Color(0xFF141112)
private val Blue=Color(0xFF2036F4)
private val Lime=Color(0xFFDAF840)
private val Coral=Color(0xFFFF5737)
private val Lavender=Color(0xFFC8BBFF)
private val Light=lightColorScheme(primary=Blue,onPrimary=Color.White,primaryContainer=Lavender,onPrimaryContainer=Ink,secondary=Lime,onSecondary=Ink,secondaryContainer=Lime,onSecondaryContainer=Ink,background=Paper,onBackground=Ink,surface=Paper,onSurface=Ink,surfaceVariant=Color(0xFFE9E3D9),onSurfaceVariant=Color(0xFF655F59),outline=Color(0xFF9E978E),outlineVariant=Color(0xFFD8D4CA))
private val Dark=darkColorScheme(primary=Color(0xFFB5BFFF),onPrimary=Color(0xFF162BC4),primaryContainer=Color(0xFF344599),onPrimaryContainer=Color.White,secondary=Lime,onSecondary=Ink,secondaryContainer=Lime,onSecondaryContainer=Ink,background=Color(0xFF191719),onBackground=Paper,surface=Color(0xFF201D20),onSurface=Paper,surfaceVariant=Color(0xFF302C30),onSurfaceVariant=Color(0xFFD0C9C4),outline=Color(0xFF746C6C),outlineVariant=Color(0xFF474145))
private val Display=FontFamily(Font(R.font.display_bold,FontWeight.Bold))
private val levels=listOf("A1","A2","B1","B2","C1","C2")
private fun langName(l:String)=if(l=="fr")"Francês" else "Inglês"
private fun accent(l:String)=if(l=="fr")Blue else Coral
private fun accentInk(l:String)=if(l=="fr")Color.White else Ink
private enum class Screen(val label:String,val icon:ImageVector) {
    Home("Hoje",Icons.Outlined.Home), Explore("Explorar",Icons.Outlined.Search), Words("Palavras",Icons.Outlined.Style), Tutor("Tutor",Icons.Outlined.ChatBubbleOutline),
    Profile("Perfil",Icons.Outlined.PersonOutline), Learning("Treinamento",Icons.Outlined.School), Immersion("Imersão",Icons.Outlined.LibraryBooks), Deck("Baralhos",Icons.Outlined.Style), Voice("Voz",Icons.Outlined.Mic), Lesson("Lição",Icons.Outlined.MenuBook), Practice("Prática",Icons.Outlined.Edit), Review("Revisão",Icons.Outlined.CheckCircleOutline)
}
private val nav=listOf(Screen.Home,Screen.Explore,Screen.Words,Screen.Tutor)
private enum class Mode(val key:String,val label:String,val info:String,val icon:ImageVector) {
    Read("read","Ler e compreender","Identifique a ideia central do texto.",Icons.Outlined.MenuBook),
    Listen("listen","Escutar sem traduzir","Ouça primeiro; responda no idioma.",Icons.Outlined.Headphones),
    Build("build","Montar frases","Organize os blocos de sentido.",Icons.Outlined.Style),
    Write("write","Responder com rapidez","Produza a frase antes do modelo.",Icons.Outlined.Edit),
    Dictation("dictation","Ditado","Escute a frase e escreva o que ouviu.",Icons.Outlined.GraphicEq),
    Shadow("shadow","Repetição em voz alta","Imite o ritmo; autoavaliação.",Icons.Outlined.RecordVoiceOver),
    Dialogue("dialogue","Diálogo guiado","Responda à situação no idioma.",Icons.Outlined.ChatBubbleOutline)
}
class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);enableEdgeToEdge()
        setContent{MaterialTheme(colorScheme=if(isSystemInDarkTheme())Dark else Light){Lexico()}}
    }
}
@Composable internal fun Heading(title:String,desc:String?=null){
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text(title,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=48.sp,lineHeight=47.sp)
        if(desc!=null)Text(desc,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun Section(text:String){Text(text,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=29.sp,lineHeight=29.sp)}
@Composable internal fun Primary(text:String,modifier:Modifier=Modifier,icon:ImageVector?=null,color:Color=Blue,content:Color=Color.White,enabled:Boolean=true,click:()->Unit){
    Button(onClick=click,modifier=modifier.fillMaxWidth().heightIn(min=48.dp),enabled=enabled,
        colors=ButtonDefaults.buttonColors(containerColor=color,contentColor=content),shape=CircleShape) {
        if(icon!=null){Icon(icon,null);Spacer(Modifier.width(8.dp))}
        Text(text,fontWeight=FontWeight.Bold,fontSize=16.sp)
    }
}
@Composable internal fun Outline(text:String,modifier:Modifier=Modifier,click:()->Unit){
    OutlinedButton(onClick=click,modifier=modifier.fillMaxWidth().heightIn(min=48.dp),shape=CircleShape){Text(text,fontWeight=FontWeight.SemiBold)}
}
@Composable internal fun CardBox(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    OutlinedCard(modifier=modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}
@Composable internal fun ActionRow(title:String,info:String,icon:ImageVector,click:()->Unit){
    OutlinedCard(onClick=click,shape=RoundedCornerShape(15.dp),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Row(Modifier.fillMaxWidth().padding(13.dp),horizontalArrangement=Arrangement.spacedBy(13.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Lavender),contentAlignment=Alignment.Center){Icon(icon,null,tint=Ink)}
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(title,fontWeight=FontWeight.Bold);Text(info,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            Icon(Icons.Outlined.ChevronRight,null)
        }
    }
}
@Composable private fun Artwork(art:ImageBitmap?,lang:String,modifier:Modifier){
    Canvas(modifier.background(accent(lang))){
        if(art!=null && size.width>0&&size.height>0){
            val half=art.width/2
            val ratio=size.width/size.height
            val cropWidth=if(ratio>=1)half else (art.height*ratio).roundToInt().coerceIn(1,half)
            val cropHeight=if(ratio>=1)(half/ratio).roundToInt().coerceIn(1,art.height) else art.height
            val startX=(if(lang=="fr")0 else half)+(half-cropWidth)/2
            val startY=(art.height-cropHeight)/2
            drawImage(art,srcOffset=IntOffset(startX,startY),srcSize=IntSize(cropWidth,cropHeight),dstSize=IntSize(size.width.roundToInt().coerceAtLeast(1),size.height.roundToInt().coerceAtLeast(1)))
        }
    }
}
@Composable private fun Cover(lang:String,art:ImageBitmap?,title:String,description:String,action:String,click:()->Unit){
    Box(Modifier.fillMaxWidth().heightIn(min=310.dp).clip(RoundedCornerShape(22.dp)).background(accent(lang))){
        Artwork(art,lang,Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Surface(color=accent(lang),shape=RoundedCornerShape(9.dp)){
                Text(description,Modifier.padding(7.dp),color=accentInk(lang),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.labelLarge)
            }
            Surface(color=accent(lang),shape=RoundedCornerShape(8.dp),modifier=Modifier.fillMaxWidth(.74f)){
                Text(title.uppercase(),Modifier.padding(7.dp),fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=49.sp,lineHeight=47.sp,color=accentInk(lang))
            }
            Spacer(Modifier.height(65.dp))
            Button(onClick=click,colors=ButtonDefaults.buttonColors(containerColor=Ink,contentColor=Color.White),modifier=Modifier.heightIn(min=48.dp)){
                Text(action,fontWeight=FontWeight.Bold);Spacer(Modifier.width(6.dp));Icon(Icons.Outlined.ArrowForward,null)
            }
        }
    }
}
@Composable private fun Daily(s:Summary,settings:Settings){
    CardBox{
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Text("${s.today} / ${settings.goal} min",fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=31.sp)
            Text("Prática de hoje",style=MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            repeat(14){i->Box(Modifier.weight(1f).height(15.dp).clip(RoundedCornerShape(5.dp)).background(if(i<((s.today/settings.goal)*14).roundToInt().coerceIn(0,14))Lime else MaterialTheme.colorScheme.surfaceVariant))}
        }
        Text("Tempo medido até o envio das respostas.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable private fun Lexico(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val snack=remember{SnackbarHostState()}
    val notify:(String)->Unit={msg->scope.launch{snack.showSnackbar(msg)}}
    val speech=remember{DeviceSpeech(ctx,notify)}
    DisposableEffect(Unit){onDispose{speech.close()}}
    val art=remember{runCatching{ctx.assets.open("editorial.png").use{BitmapFactory.decodeStream(it).asImageBitmap()}}.getOrNull()}
    var settings by remember{mutableStateOf<Settings?>(null)}
    var summary by remember{mutableStateOf(Summary())}
    var catalog by remember{mutableStateOf<List<LessonSummary>>(emptyList())}
    var vocabulary by remember{mutableStateOf<List<SavedWord>>(emptyList())}
    var screen by remember{mutableStateOf(Screen.Home)}
    var immersionId by remember{mutableStateOf<String?>(null)}
    var deckLevel by remember{mutableStateOf<String?>(null)}
    var lesson by remember{mutableStateOf<Lesson?>(null)}
    var mode by remember{mutableStateOf(Mode.Read)}
    var answer by remember{mutableStateOf("")}
    var tokens by remember{mutableStateOf<List<String>>(emptyList())}
    var ordered by remember{mutableStateOf<List<Int>>(emptyList())}
    var result by remember{mutableStateOf<Result?>(null)}
    var translate by remember{mutableStateOf(false)}
    var started by remember{mutableLongStateOf(0L)}
    var elapsed by remember{mutableIntStateOf(0)}
    var rate by remember{mutableFloatStateOf(.9f)}
    var term by remember{mutableStateOf<Term?>(null)}
    var wordFilter by remember{mutableStateOf("Todas")}
    var query by remember{mutableStateOf("")}
    var personalWord by remember{mutableStateOf("")}
    var personalMeaning by remember{mutableStateOf("")}
    var review by remember{mutableStateOf<SavedWord?>(null)}
    var reviewShown by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(true)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted){speech.recognize(settings?.lang?:"fr"){answer=it}}else notify("Microfone não autorizado. Você ainda pode digitar a resposta.")
    }
    fun mic(){
        if(!speech.canRecognize()){notify("Reconhecimento offline indisponível. Digite a resposta ou pratique em voz alta.");return}
        val l=settings?.lang?:"fr"
        if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)speech.recognize(l){answer=it}
        else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
    suspend fun refresh(s:Settings){
        catalog=LocalApi.catalog(s.lang,s.level(s.lang));summary=LocalApi.summary(s.lang);vocabulary=LocalApi.words(s.lang)
    }
    fun run(block:suspend ()->Unit){
        if(busy)return
        scope.launch{
            busy=true
            try{block();error=null}catch(e:Exception){notify(e.message?:"Falha ao comunicar com o servidor local");if(settings==null)error=e.message}
            finally{busy=false;loading=false}
        }
    }
    fun reload(){
        loading=settings==null
        run{val s=LocalApi.settings();refresh(s);settings=s;rate=s.rate}
    }
    fun go(s:Screen){speech.stop();term=null;screen=s}
    fun openImmersion(id:String?=null){immersionId=id;go(Screen.Immersion)}
    fun openDeck(lvl:String?=null){deckLevel=lvl;go(Screen.Deck)}
    fun launchMode(m:Mode){
        speech.stop();mode=m;answer="";result=null;translate=false;ordered=emptyList()
        tokens=lesson?.target?.split(Regex("\\s+"))?.shuffled()?:emptyList()
        started=SystemClock.elapsedRealtime();elapsed=0;screen=Screen.Practice
    }
    fun open(id:String,m:Mode?=null)=run{lesson=LocalApi.lesson(id);if(m==null)go(Screen.Lesson)else launchMode(m)}
    fun change(lang:String,lvl:String?=null,to:Screen=Screen.Home)=run{
        val level=lvl?:settings!!.level(lang)
        val s=LocalApi.update(obj("language" to lang,("${lang}_level") to level))
        refresh(s);settings=s;rate=s.rate;go(to)
    }
    fun submit(){
        val l=lesson?:return
        val a=if(mode==Mode.Build)ordered.joinToString(" "){tokens[it]}else answer
        if(a.isBlank()){notify("Escolha ou escreva uma resposta.");return}
        if(result!=null)return
        run{result=LocalApi.attempt(l.id,mode.key,a,(SystemClock.elapsedRealtime()-started)/1000.0);settings?.let{refresh(it)}}
    }
    fun save(w:Term)=run{LocalApi.saveWord(lesson!!.id,w.word);settings?.let{refresh(it)};term=null;notify("Palavra guardada.")}
    fun beginReview()=run{review=LocalApi.words(settings!!.lang,true).firstOrNull();reviewShown=false;go(Screen.Review)}
    LaunchedEffect(Unit){reload()}
    LaunchedEffect(screen,started,result){
        while(screen==Screen.Practice&&result==null){elapsed=((SystemClock.elapsedRealtime()-started)/1000).toInt().coerceAtLeast(0);delay(500)}
    }
    BackHandler(screen!=Screen.Home){go(when(screen){Screen.Practice->Screen.Lesson;Screen.Review->Screen.Words;else->Screen.Home})}
    val active=settings
    val selected=when(screen){Screen.Lesson,Screen.Practice,Screen.Learning,Screen.Immersion,Screen.Deck,Screen.Voice->Screen.Explore;Screen.Review->Screen.Words;else->screen}
    val focus=screen in listOf(Screen.Lesson,Screen.Practice,Screen.Review,Screen.Learning,Screen.Immersion,Screen.Deck,Screen.Voice)
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
        val expanded=maxWidth>=600.dp
        Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={SnackbarHost(snack)},
            topBar={TopAppBar(
                title={if(focus)Text(screen.label,fontWeight=FontWeight.Bold)else Text("léxico.",fontSize=31.sp,fontWeight=FontWeight.Black,letterSpacing=(-2).sp)},
                navigationIcon={if(focus)IconButton(onClick={go(if(screen==Screen.Practice)Screen.Lesson else if(screen==Screen.Review)Screen.Words else Screen.Explore)}){Icon(Icons.Outlined.ArrowBack,"Voltar")}},
                actions={if(active!=null)OutlinedButton(onClick={go(Screen.Profile)},modifier=Modifier.padding(end=12.dp)){Text(active.lang.uppercase()+" · "+active.level(active.lang),fontWeight=FontWeight.Bold);Icon(Icons.Outlined.ExpandMore,null)}},
                colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))},
            bottomBar={if(!expanded&&!focus&&active!=null)NavigationBar(containerColor=Ink,modifier=Modifier.clip(RoundedCornerShape(topStart=23.dp,topEnd=23.dp))){
                nav.forEach{n->NavigationBarItem(selected=selected==n,onClick={go(n)},icon={Icon(n.icon,null)},label={Text(n.label)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Ink,selectedTextColor=Color.White,indicatorColor=Lime,unselectedIconColor=Color.White,unselectedTextColor=Color.White))}
            }}
        ){pad->
            Row(Modifier.fillMaxSize().padding(pad)){
                if(expanded&&active!=null)NavigationRail(containerColor=Ink){
                    nav.forEach{n->NavigationRailItem(selected=selected==n,onClick={go(n)},icon={Icon(n.icon,null)},label={Text(n.label)},colors=NavigationRailItemDefaults.colors(selectedIconColor=Ink,selectedTextColor=Color.White,indicatorColor=Lime,unselectedIconColor=Color.White,unselectedTextColor=Color.White))}
                }
                Box(Modifier.weight(1f).fillMaxHeight(),contentAlignment=Alignment.TopCenter){
                    if(active==null){
                        Column(Modifier.fillMaxWidth().padding(23.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                            Heading("Seu idioma. Seu ritmo.")
                            if(loading||busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Conectando ao Termux…")}
                            else{Text(error?:"Servidor local indisponível.");Text("Execute bash start-termux.sh no Termux e tente novamente.");Primary("Reconectar"){reload()}}
                        }
                    }else{
                        val lang=active.lang;val lvl=active.level(lang);val next=catalog.firstOrNull{!it.completed}?:catalog.firstOrNull()
                        key(screen,lesson?.id,mode,lang){
                            Column(Modifier.widthIn(max=690.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=17.dp).padding(bottom=26.dp),verticalArrangement=Arrangement.spacedBy(15.dp)){
                                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                                when(screen){
                                Screen.Home->{
                                    Heading((if(lang=="fr")"Bonjour" else "Hello")+", ${active.name}.")
                                    if(next!=null)Cover(lang,art,next.title,"${langName(lang)} · $lvl","Continuar"){open(next.id)} else Text("Sem lições neste nível.")
                                    Daily(summary,active)
                                    ActionRow("Seu treino de hoje","Plano adaptado aos erros, gramática e diagnóstico",Icons.Outlined.School){go(Screen.Learning)}
                                    ActionRow("Laboratório de voz","Grave, escute e transcreva offline",Icons.Outlined.Mic){go(Screen.Voice)}
                                    ActionRow("Baralhos offline","Palavras, frases, lacunas e escuta por repetição espaçada",Icons.Outlined.Style){openDeck()}
                                    ActionRow("Biblioteca de imersão","Textos, áudios, legendas e anotações",Icons.Outlined.LibraryBooks){openImmersion()}
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                        QuickTile("Escutar",Icons.Outlined.Headphones,Coral,Modifier.weight(1f)){if(next!=null)open(next.id,Mode.Listen)}
                                        QuickTile("Revisar\n${summary.due} palavras",Icons.Outlined.Style,Lime,Modifier.weight(1f)){beginReview()}
                                    }
                                    Section("Forme frases.")
                                    CardBox{Text("Resposta rápida",fontWeight=FontWeight.Bold);Text("Recupere expressões em blocos de sentido.",color=MaterialTheme.colorScheme.onSurfaceVariant);Primary("Praticar agora",icon=Icons.Outlined.Timer){if(next!=null)open(next.id,Mode.Build)}}
                                    Section("Seu progresso")
                                    CardBox{Text("${summary.completed} lições praticadas",fontWeight=FontWeight.Bold);Text("Acerto objetivo: "+(summary.accuracy?.let{"$it%"}?:"sem dados ainda"))}
                                }
                                Screen.Explore->{
                                    Heading("Explore o "+langName(lang).lowercase()+".")
                                    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                        levels.forEach{level->FilterChip(selected=lvl==level,onClick={change(lang,level,Screen.Explore)},label={Text(level)})}
                                    }
                                    CardBox{Section(summary.levels.firstOrNull{it.level==lvl}?.label?:lvl);Text("Trilha inicial de prática · $lvl",color=MaterialTheme.colorScheme.onSurfaceVariant)}
                                    ActionRow("Gramática e diagnóstico","Encontre lacunas e treine estruturas",Icons.Outlined.School){go(Screen.Learning)}
                                    catalog.forEachIndexed{i,l->
                                        val c=listOf(Lime,Lavender,Coral)[i%3]
                                        Card(onClick={open(l.id)},shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=c,contentColor=Ink)){
                                            Row(Modifier.fillMaxWidth().padding(18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(l.title,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=31.sp,lineHeight=28.sp);Text(l.theme+(if(l.completed)" · praticada" else " · 7 modos"),style=MaterialTheme.typography.bodyMedium)}
                                                Icon(Icons.Outlined.ArrowForward,null)
                                            }
                                        }
                                    }
                                }
                                Screen.Learning->{
                                    LearningHub(
                                        lang=lang,level=lvl,
                                        openLesson={id,modeKey->open(id,Mode.entries.firstOrNull{it.key==modeKey})},
                                        openReview={beginReview()},
                                        openImmersion={openImmersion(it)},
                                        openDeck={openDeck(it)},
                                        applyLevel={change(lang,it,Screen.Explore)}
                                    )
                                }
                                Screen.Voice->{VoiceLab(lang,rate,speech,next?.id)}
                                Screen.Deck->{DeckHub(lang,deckLevel?:lvl,rate,speech)}
                                Screen.Immersion->{ImmersionHub(lang,immersionId,rate,speech){run{refresh(active)}}}
                                Screen.Lesson->{
                                    val l=lesson
                                    if(l!=null){
                                        Heading(l.title,l.level+" · "+l.theme)
                                        Mode.entries.forEach{m->ActionRow(m.label,m.info,m.icon){launchMode(m)}}
                                        Section("Vocabulário")
                                        l.words.forEach{w->ActionRow(w.word,w.meaning,Icons.Outlined.Add){term=w}}
                                        Primary("Marcar lição praticada",icon=Icons.Outlined.Check){run{LocalApi.complete(l.id);refresh(active);go(Screen.Home);notify("Lição registrada como praticada.")}}
                                        Text("Faça uma atividade de compreensão e uma de produção. A conclusão indica prática, não domínio.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Screen.Practice->{
                                    val l=lesson
                                    if(l!=null){
                                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                                            Text(mode.label,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                                            Text((elapsed/60).toString()+":"+(elapsed%60).toString().padStart(2,'0'),fontWeight=FontWeight.Bold)
                                        }
                                        Heading(l.title)
                                        when(mode){
                                            Mode.Read,Mode.Listen->{
                                                if(mode==Mode.Read){
                                                    Passage(l){term=it}
                                                    AudioStrip(rate,{rate=it}){speech.speak(l.passage,lang,rate)}
                                                    Outline(if(translate)"Ocultar tradução" else "Mostrar tradução"){translate=!translate}
                                                    if(translate)CardBox{Text(l.translation,style=MaterialTheme.typography.bodyLarge)}
                                                }else{
                                                    AudioStrip(rate,{rate=it}){speech.speak(l.passage,lang,rate)}
                                                    Outline(if(translate)"Ocultar transcrição" else "Ver transcrição"){translate=!translate}
                                                    if(translate)Passage(l){term=it}
                                                }
                                                Text(l.question,fontWeight=FontWeight.Bold,fontSize=20.sp)
                                                l.answers.forEach{a->OutlinedCard(onClick={if(result==null)answer=a},colors=CardDefaults.outlinedCardColors(containerColor=if(answer==a)Lavender else MaterialTheme.colorScheme.surface,contentColor=if(answer==a)Ink else MaterialTheme.colorScheme.onSurface),shape=RoundedCornerShape(13.dp)){
                                                    Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                                                        RadioButton(selected=answer==a,onClick={if(result==null)answer=a},enabled=result==null);Text(a,Modifier.weight(1f))
                                                    }
                                                }}
                                            }
                                            Mode.Build->{
                                                CardBox{Text("Monte a frase em "+langName(lang).lowercase(),fontWeight=FontWeight.Bold);Text(l.prompt,fontSize=19.sp);Text("Toque nos blocos na ordem correta.",color=MaterialTheme.colorScheme.onSurfaceVariant)}
                                                CardBox{
                                                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                                        if(ordered.isEmpty())Text("Sua frase aparece aqui.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                                                        ordered.forEach{ i->AssistChip(onClick={if(result==null)ordered=ordered.filter{it!=i}},label={Text(tokens[i])}) }
                                                    }
                                                }
                                                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                                    tokens.forEachIndexed{i,t->FilterChip(selected=i in ordered,enabled=i !in ordered&&result==null,onClick={ordered=ordered+i},label={Text(t)})}
                                                }
                                            }
                                            Mode.Shadow->{
                                                CardBox{Section("Repita em voz alta.");Text("Escute, acompanhe o ritmo e tente repetir sem o áudio.")}
                                                AudioStrip(rate,{rate=it}){speech.speak(l.target,lang,rate)}
                                                Text(l.target,fontSize=23.sp,lineHeight=32.sp)
                                                Text(l.prompt,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                                if(result==null){
                                                    Primary("Pratiquei",color=Lime,content=Ink,enabled=!busy){answer="pratiquei";submit()}
                                                    Outline("Preciso repetir"){answer="repetir";submit()}
                                                }
                                                Text("Autoavaliação; não é uma nota de pronúncia.",style=MaterialTheme.typography.bodySmall)
                                            }
                                            Mode.Write,Mode.Dictation,Mode.Dialogue->{
                                                CardBox{Text(when(mode){Mode.Dictation->"Escute e escreva.";Mode.Dialogue->"Responda à conversa.";else->"Responda no idioma."},fontWeight=FontWeight.Bold);Text(when(mode){Mode.Dictation->"Escreva exatamente a frase que ouviu.";Mode.Dialogue->l.dialogue;else->l.prompt},fontSize=19.sp,lineHeight=25.sp)}
                                                if(mode==Mode.Dictation||mode==Mode.Dialogue)AudioStrip(rate,{rate=it}){speech.speak(if(mode==Mode.Dictation)l.target else l.dialogue,lang,rate)}
                                                OutlinedTextField(value=answer,onValueChange={answer=it},modifier=Modifier.fillMaxWidth(),label={Text("Sua resposta")},minLines=3,enabled=result==null)
                                                if(result==null)Outline("Falar e transcrever localmente"){mic()}
                                                Text("Meta indicativa: ${l.timeGoal}s. Transcrição disponível apenas com reconhecimento on-device; a correção compara modelos de frase, não avalia pronúncia.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        val r=result
                                        if(r==null&&mode!=Mode.Shadow)Primary("Verificar resposta",icon=Icons.Outlined.Check,enabled=!busy){submit()}
                                        if(r!=null){
                                            Card(colors=CardDefaults.cardColors(containerColor=if(r.correct)Lime else Lavender,contentColor=Ink),shape=RoundedCornerShape(16.dp)){
                                                Column(Modifier.fillMaxWidth().padding(17.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                                                    Text(if(r.selfAssessed)"Prática registrada" else if(r.correct)"Resposta reconhecida!" else "Vamos comparar.",fontWeight=FontWeight.Bold,fontSize=20.sp)
                                                    Text(r.feedback)
                                                    if(!r.selfAssessed)Text(r.expected,fontWeight=FontWeight.Bold,fontSize=19.sp)
                                                    Text("${r.seconds} s · meta indicativa de ${r.goal} s",style=MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            Primary("Próxima prática",color=Lime,content=Ink){val i=Mode.entries.indexOf(mode);if(i+1<Mode.entries.size)launchMode(Mode.entries[i+1])else go(Screen.Lesson)}
                                            Outline("Tentar de novo"){launchMode(mode)}
                                            Outline("Todas as práticas"){go(Screen.Lesson)}
                                        }
                                    }
                                }
                                Screen.Words->{
                                    Heading("Suas palavras.")
                                    CardBox{
                                        Text("Adicionar uma expressão",fontWeight=FontWeight.Bold)
                                        OutlinedTextField(personalWord,{personalWord=it},modifier=Modifier.fillMaxWidth(),label={Text("Palavra ou frase")},singleLine=true)
                                        OutlinedTextField(personalMeaning,{personalMeaning=it},modifier=Modifier.fillMaxWidth(),label={Text("Significado em português")},singleLine=true)
                                        Primary("Guardar e revisar",enabled=personalWord.isNotBlank()&&personalMeaning.isNotBlank()&&!busy){
                                            run{LocalApi.saveCustomWord(lang,personalWord,personalMeaning);personalWord="";personalMeaning="";refresh(active);notify("Expressão guardada.")}
                                        }
                                    }
                                    OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),placeholder={Text("Buscar palavra ou significado")},leadingIcon={Icon(Icons.Outlined.Search,null)},singleLine=true)
                                    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp)){listOf("Todas","Para revisar","Agendadas").forEach{f->FilterChip(selected=wordFilter==f,onClick={wordFilter=f},label={Text(f)})}}
                                    CardBox{Text("${vocabulary.size} palavras · ${summary.due} pendentes",fontFamily=Display,fontSize=29.sp)}
                                    val filtered=vocabulary.filter{(wordFilter=="Todas"||(wordFilter=="Para revisar"&&it.isDue)||(wordFilter=="Agendadas"&&!it.isDue))&&(it.word+" "+it.meaning).contains(query,ignoreCase=true)}
                                    if(filtered.isEmpty())Text("Nenhuma palavra neste filtro. Guarde termos nas lições.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    filtered.forEach{w->CardBox{
                                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                            Column(Modifier.weight(1f)){Text(w.word,fontFamily=Display,fontSize=29.sp,lineHeight=29.sp);Text(w.meaning);Text(if(w.isDue)"Para revisar" else "Agendada",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                                            OutlinedIconButton(onClick={speech.speak(w.word,lang,rate)}){Icon(Icons.Outlined.VolumeUp,"Ouvir palavra")}
                                        }
                                    }}
                                    Primary("Começar revisão",color=Lime,content=Ink){beginReview()}
                                }
                                Screen.Review->{
                                    val w=review
                                    if(w==null){Heading("Revisão concluída.");CardBox{Text("Não há palavras pendentes agora. Salve termos nas lições e volte quando forem agendados.")};Primary("Voltar às palavras"){go(Screen.Words)}}
                                    else{Heading("Revisão.");Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=Lime,contentColor=Ink)){
                                        Column(Modifier.fillMaxWidth().heightIn(min=240.dp).padding(22.dp),verticalArrangement=Arrangement.spacedBy(15.dp)){
                                            Text(langName(lang)+" · recupere o significado",style=MaterialTheme.typography.labelLarge)
                                            Text(w.word,fontFamily=Display,fontSize=if(w.word.length>24)42.sp else 57.sp,fontWeight=FontWeight.Bold,lineHeight=54.sp)
                                            OutlinedIconButton(onClick={speech.speak(w.word,lang,rate)}){Icon(Icons.Outlined.VolumeUp,"Ouvir")}
                                            if(reviewShown)Text(w.meaning,fontWeight=FontWeight.Bold,fontSize=24.sp)
                                        }
                                    }
                                    if(!reviewShown)Primary("Revelar significado",color=Ink){reviewShown=true}
                                    else{Text("Como foi lembrar?",fontWeight=FontWeight.Bold);listOf("again" to "Não lembrei","hard" to "Difícil","good" to "Bom","easy" to "Fácil").forEach{(k,t)->Outline(t){run{LocalApi.review(w.id,k);refresh(active);review=LocalApi.words(lang,true).firstOrNull();reviewShown=false}}}}
                                    }
                                }
                                Screen.Tutor->{
                                    Heading("Tutor.")
                                    Cover(lang,art,if(lang=="fr")"On parle ?" else "Let's talk.","Diálogo guiado","Começar situação"){if(next!=null)open(next.id,Mode.Dialogue)}
                                    Text("Os diálogos desta versão usam situações locais e modelos de resposta. Uma IA de conversa livre ainda não está conectada.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    ConversationHub(lang,rate,speech)
                                }
                                Screen.Profile->{
                                    Heading("Seu ritmo.",active.name)
                                    listOf("fr","en").forEach{l->
                                        Card(onClick={change(l)},shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=accent(l),contentColor=accentInk(l))){
                                            Row(Modifier.fillMaxWidth().padding(17.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                                Column(Modifier.weight(1f)){Text(if(l=="fr")"FRANÇAIS" else "ENGLISH",fontFamily=Display,fontSize=39.sp,lineHeight=36.sp);Text(active.level(l)+" · trilha");if(lang==l)Text("Ativo",fontWeight=FontWeight.Bold)}
                                                Box(Modifier.size(90.dp).clip(RoundedCornerShape(11.dp))){Artwork(art,l,Modifier.fillMaxSize())}
                                            }
                                        }
                                    }
                                    Section("Alterar nível de "+langName(lang).lowercase())
                                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){levels.forEach{level->FilterChip(selected=lvl==level,onClick={change(lang,level,Screen.Profile)},label={Text(level)})}}
                                    CardBox{
                                        Text("Meta diária",fontWeight=FontWeight.Bold)
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                            OutlinedButton(onClick={run{val s=LocalApi.update(obj("goal" to (active.goal-5).coerceAtLeast(5)));settings=s;refresh(s)}}){Text("−5")}
                                            Text("${active.goal} min",fontWeight=FontWeight.Bold)
                                            OutlinedButton(onClick={run{val s=LocalApi.update(obj("goal" to (active.goal+5).coerceAtMost(180)));settings=s;refresh(s)}}){Text("+5")}
                                        }
                                    }
                                    Daily(summary,active)
                                    Text("Servidor: 127.0.0.1:8765 · progresso e palavras são persistidos no Termux.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                    Outline("Recarregar dados"){reload()}
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val currentTerm=term
    if(currentTerm!=null&&active!=null){
        ModalBottomSheet(onDismissRequest={term=null},containerColor=Ink,contentColor=Color.White){
            Column(Modifier.fillMaxWidth().padding(horizontal=22.dp).padding(bottom=27.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                Text(currentTerm.word,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=42.sp,lineHeight=42.sp)
                Text(currentTerm.meaning,fontSize=24.sp)
                Primary("Ouvir palavra",icon=Icons.Outlined.VolumeUp,color=Color.White,content=Ink){speech.speak(currentTerm.word,active.lang,rate)}
                Primary("Guardar palavra",icon=Icons.Outlined.BookmarkBorder,color=Lime,content=Ink,enabled=!busy){save(currentTerm)}
            }
        }
    }
}
@Composable private fun QuickTile(title:String,icon:ImageVector,color:Color,modifier:Modifier,click:()->Unit){
    Card(onClick=click,modifier=modifier.heightIn(min=130.dp),shape=RoundedCornerShape(17.dp),colors=CardDefaults.cardColors(containerColor=color,contentColor=Ink)){
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Icon(icon,null);Text(title,fontFamily=Display,fontWeight=FontWeight.Bold,fontSize=29.sp,lineHeight=28.sp)
            Icon(Icons.Outlined.ArrowForward,null,Modifier.align(Alignment.End))
        }
    }
}
@Composable private fun AudioStrip(rate:Float,onRate:(Float)->Unit,speak:()->Unit){
    var menu by remember{mutableStateOf(false)}
    CardBox{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            FilledIconButton(onClick=speak,colors=IconButtonDefaults.filledIconButtonColors(containerColor=Blue,contentColor=Color.White),modifier=Modifier.size(49.dp)){Icon(Icons.Outlined.PlayArrow,"Ouvir voz local")}
            // Visual motif, not a recorded waveform or playback timer.
            Row(Modifier.weight(1f).height(40.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                val heights=listOf(8,16,23,11,32,20,26,15,31,10,22,14,30,8,19,12)
                heights.forEachIndexed{i,h->Box(Modifier.weight(1f).height(h.dp).clip(CircleShape).background(if(i<7)Blue else MaterialTheme.colorScheme.outlineVariant))}
            }
            Box{OutlinedButton(onClick={menu=true}){Text("${rate}×")};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){listOf(.6f,.75f,.9f,1f,1.15f,1.3f).forEach{v->DropdownMenuItem(text={Text("${v}×")},onClick={onRate(v);menu=false})}}}
        }
        Text("Voz offline do sistema, quando disponível.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun Passage(lesson:Lesson,select:(Term)->Unit){
    val text=lesson.passage
    val matches=lesson.words.flatMap{ w->Regex(Regex.escape(w.word),RegexOption.IGNORE_CASE).findAll(text).map{it.range to w}.toList()}.sortedBy{it.first.first}
    val content=buildAnnotatedString{
        var end=0
        matches.forEach{(range,w)->
            if(range.first>=end){
                append(text.substring(end,range.first));pushStringAnnotation("term",w.word)
                withStyle(SpanStyle(background=Lime,color=Ink,fontWeight=FontWeight.Bold)){append(text.substring(range.first,range.last+1))}
                pop();end=range.last+1
            }
        }
        append(text.substring(end))
    }
    @Suppress("DEPRECATION")
    ClickableText(content,style=MaterialTheme.typography.bodyLarge.copy(color=MaterialTheme.colorScheme.onSurface,fontSize=21.sp,lineHeight=32.sp),onClick={i->content.getStringAnnotations("term",i,i).firstOrNull()?.let{a->lesson.words.firstOrNull{it.word==a.item}?.let(select)}})
    Text("Toque nas palavras destacadas para ver o significado. O vocabulário completo está na lição.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
}
