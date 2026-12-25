// Local training module shared by the temporary browser client.
const T={tab:'plan',lang:null,plan:null,session:null,grammar:[],errors:[],topic:null,level:null,selected:'',feedback:null,questions:[],index:0,answers:{},report:null,busy:false,error:''};
const SKILLS={comprehension:'Compreensão',listening:'Escuta',production:'Produção',dictation:'Ditado',grammar:'Gramática'};
const MODE_NAMES={read:'Leitura',listen:'Escuta',build:'Montagem de frase',write:'Produção',dictation:'Ditado',dialogue:'Diálogo'};
async function loadTraining(){
  if(T.lang!==S.lang){Object.assign(T,{tab:'plan',lang:S.lang,topic:null,selected:'',feedback:null,questions:[],index:0,answers:{},report:null,level:S.level})}
  T.busy=true;T.error='';S.page='training';render();
  try{[T.plan,T.grammar,T.errors,T.session]=await Promise.all([api('/plan?language='+S.lang+'&level='+S.level),api('/grammar?language='+S.lang),api('/errors?language='+S.lang),api('/session?language='+S.lang).then(x=>x.session)]);if(!T.report&&!T.questions.length)T.report=(await api('/diagnostic/latest?language='+S.lang)).report}
  catch(e){T.error=e.message}finally{T.busy=false;render()}
}
function planTask(t){
  let action=t.kind==='review'?'startReview':t.kind==='grammar'?'trTopic:'+t.id:t.kind==='immersion'?'imOpen:'+t.id:t.kind==='deck'?'deckOpen:'+t.level:'quick:'+t.mode+':'+t.lesson;
  return '<button class="mode-item" data-act="'+esc(action)+'"><span class="mode-icon">'+ico(t.kind==='review'?'words':t.kind==='grammar'?'book':'head')+'</span><span><strong>'+esc((t.done?'✓ ':'')+t.title)+'</strong><small>'+esc(t.detail)+' · ~'+t.minutes+' min</small></span>'+ico('arrow')+'</button>';
}
function training(){
  let tabs='<div class="level-row">'+[['plan','Plano'],['grammar','Gramática'],['errors','Erros'],['diagnostic','Diagnóstico']].map(([k,n])=>b(n,'trTab:'+k,'pill '+(T.tab===k?'active':''))).join('')+'</div>';
  let html='<h1>Seu treino.</h1>'+tabs;
  if(T.error)html+='<div class="feedback"><p>'+esc(T.error)+'</p>'+b('Recarregar','training','button outline block')+'</div>';
  if(T.busy)html+='<p class="subtle" role="status">Carregando treino...</p>';
  if(T.tab==='plan'){
    if(!T.plan)return html;
    html+='<h2>Hoje</h2>'+(T.session?'<div class="card"><h3>Sessão de '+esc(T.session.day)+'</h3><p>'+T.session.completed+' de '+T.session.total+' atividades registradas · '+T.session.level+'</p><progress max="'+Math.max(1,T.session.total)+'" value="'+T.session.completed+'"></progress></div>':b('Iniciar sessão de hoje','trStartSession','button blue block'))+'<div class="mode-list">'+(T.session?T.session.tasks.filter(x=>!x.unavailable):T.plan.tasks).map(planTask).join('')+'</div><p class="note">'+esc(T.session?T.session.note:T.plan.note)+'</p><h2>Habilidades</h2>';
    html+=T.plan.skills.map(s=>'<div class="card"><h3>'+esc(SKILLS[s.skill])+'</h3><div class="metric"><strong>'+(s.accuracy===null?'—':s.accuracy+'%')+'</strong><small>'+s.attempts+' respostas recentes</small></div>'+(s.average_seconds===null?'':'<small>Tempo médio nos acertos: '+s.average_seconds+' s</small>')+'</div>').join('');
  }else if(T.tab==='grammar'){
    let t=T.grammar.find(x=>x.id===T.topic);
    if(!t){
      html+='<h2>Gramática</h2><div class="level-row">'+levels.map(l=>b(l,'trLevel:'+l,'pill '+(T.level===l?'active':''))).join('')+'</div>';
      html+=T.grammar.filter(g=>g.level===T.level).map(g=>'<button class="lesson-item" data-act="trTopic:'+esc(g.id)+'"><span class="level">'+g.level+'</span><span class="grow"><strong>'+esc(g.title)+'</strong><small>'+({new:'Nova estrutura',correct:'Última resposta reconhecida',review:'Retomar'})[g.status]+'</small></span>'+ico('arrow')+'</button>').join('');
    }else{
      html+=b('Todas as estruturas','trBack','button outline block')+'<h2>'+esc(t.title)+'</h2><div class="card"><p>'+esc(t.explanation)+'</p>'+t.examples.map(x=>'<p><b>'+esc(x)+'</b></p>').join('')+'</div><h3>'+esc(t.question.prompt)+'</h3>';
      html+=t.question.options.map((x,i)=>choice(x,i,T.selected,T.feedback,'trChoose')).join('');
      html+=T.feedback?'<div class="feedback '+(T.feedback.correct?'good':'')+'"><h3>'+(T.feedback.correct?'Correto!':'Compare com o modelo')+'</h3><strong>'+esc(T.feedback.expected)+'</strong><p>'+esc(T.feedback.explanation)+'</p></div>'+b('Tentar novamente','trRetry','button outline block'):b('Verificar','trCheck','button blue block');
    }
  }else if(T.tab==='errors'){
    html+='<h2>Caderno de erros</h2><p class="subtle">Última dificuldade por lição e modo. Um novo acerto retira a dificuldade da lista.</p>';
    html+=T.errors.length?T.errors.map(e=>'<div class="card"><h3>'+esc(e.title)+' · '+esc(MODE_NAMES[e.mode])+'</h3><p>Sua resposta: '+esc(e.answer)+'</p><p>Modelo: <b>'+esc(e.expected)+'</b></p>'+b('Praticar de novo','quick:'+e.mode+':'+e.lesson,'button blue block')+'</div>').join(''):'<div class="empty">Nenhuma dificuldade pendente.</div>';
  }else{
    html+='<h2>Diagnóstico de nível</h2><p class="subtle">12 questões de estruturas e registro; não avalia fala, escuta nem certifica CEFR.</p>';
    if(T.report){
      let r=T.report;html+='<div class="card"><h3>Ponto de partida sugerido</h3><div class="metric"><strong>'+esc(r.recommended)+'</strong><small>'+r.correct+' de '+r.total+' respostas</small></div><p>'+esc(r.note)+'</p>'+b('Usar nível sugerido','trApply','button blue block')+'</div>';
      html+=r.gaps.map(g=>'<button class="lesson-item" data-act="trTopic:'+esc(g.id)+'"><span class="level">'+g.level+'</span><span class="grow"><strong>'+esc(g.title)+'</strong><small>Estrutura a revisar</small></span>'+ico('arrow')+'</button>').join('')+b('Refazer diagnóstico','trRestart','button outline block');
    }else if(!T.questions.length)html+=b('Começar diagnóstico','trStart','button blue block');
    else{let q=T.questions[T.index];html+='<p class="subtle">Questão '+(T.index+1)+' de '+T.questions.length+' · '+q.level+'</p><progress max="'+T.questions.length+'" value="'+(T.index+1)+'"></progress><h3>'+esc(q.prompt)+'</h3>'+q.options.map((x,i)=>choice(x,i,T.answers[q.id],false,'trAnswer')).join('')+b(T.index===T.questions.length-1?'Ver resultado':'Próxima','trNext','button blue block')+(T.index?b('Anterior','trPrev','button outline block'):'')}
  }
  return html;
}
function choice(x,i,selected,disabled,action){return '<button class="choice '+(selected===x?'selected':'')+'" data-act="'+action+':'+i+'" '+(disabled?'disabled':'')+'><i class="radio"></i>'+esc(x)+'</button>'}
document.addEventListener('click',async e=>{
  const el=e.target.closest('button[data-act]');if(!el||el.disabled)return;
  const [k,v]=el.dataset.act.split(':');if(k!=='training'&&!/^tr[A-Z]/.test(k))return;
  if(T.busy)return;
  try{
    if(k==='training'){await loadTraining();return}
    if(k==='trStartSession'){T.busy=true;render();T.session=await api('/session/start',{language:S.lang,level:S.level})}
    else if(k==='trTab'){T.tab=v;T.topic=null}
    else if(k==='trLevel'){T.level=v}
    else if(k==='trTopic'){T.tab='grammar';T.topic=v;T.selected='';T.feedback=null}
    else if(k==='trBack'){T.topic=null}
    else if(k==='trChoose'){T.selected=T.grammar.find(x=>x.id===T.topic).question.options[+v]}
    else if(k==='trRetry'){T.selected='';T.feedback=null}
    else if(k==='trCheck'){
      if(!T.selected)return toast('Selecione uma opção.');
      T.busy=true;render();T.feedback=await api('/grammar/answer',{id:T.topic,answer:T.selected});T.grammar=await api('/grammar?language='+S.lang);T.plan=await api('/plan?language='+S.lang+'&level='+S.level);T.session=(await api('/session?language='+S.lang)).session;
    }else if(k==='trStart'){
      T.busy=true;render();T.questions=(await api('/diagnostic?language='+S.lang)).questions;T.answers={};T.index=0;T.report=null;
    }else if(k==='trAnswer'){let q=T.questions[T.index];T.answers[q.id]=q.options[+v]}
    else if(k==='trPrev'){T.index=Math.max(0,T.index-1)}
    else if(k==='trNext'){
      if(!T.answers[T.questions[T.index].id])return toast('Selecione uma opção.');
      if(T.index<T.questions.length-1)T.index++;
      else{T.busy=true;render();T.report=await api('/diagnostic',{language:S.lang,answers:T.answers})}
    }else if(k==='trApply'){await changeLang(S.lang,T.report.recommended);return}
    else if(k==='trRestart'){T.questions=[];T.report=null;T.index=0;T.answers={}}
  }catch(err){toast(err.message)}finally{T.busy=false;render()}
});
