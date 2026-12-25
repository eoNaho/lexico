const C={lang:null,items:[],active:null,turn:0,answer:'',result:null,answers:[],started:0,transcript:false,finished:false,busy:false,error:''};
async function loadConversations(){
  if(C.lang!==S.lang)Object.assign(C,{lang:S.lang,items:[],active:null,turn:0,result:null,answer:'',answers:[],finished:false});
  C.busy=true;C.error='';render();
  try{C.items=await api('/conversations?language='+S.lang)}catch(e){C.error=e.message}finally{C.busy=false;render()}
}
function conversationView(){
  if(C.lang!==S.lang||!C.items.length&&!C.active)return '<h2>Conversas em situações reais</h2><p class="subtle">'+esc(C.error||'Pratique situações com três turnos, escutando e respondendo.')+'</p>'+b('Carregar conversas','convLoad','button blue block');
  if(!C.active)return '<h2>Conversas em situações reais</h2><p class="note">Roteiros locais, com modelos de resposta; não são IA livre.</p>'+C.items.map(c=>'<button class="lesson-item" data-act="convOpen:'+esc(c.id)+'"><span class="level">'+c.level+'</span><span class="grow"><strong>'+esc(c.title)+'</strong><small>'+c.recognized_turns+'/'+c.turn_count+' turnos reconhecidos</small></span>'+ico('arrow')+'</button>').join('');
  const s=C.active,t=s.turns[C.turn];let html=b('Outras conversas','convBack','button outline block')+'<h2>'+esc(s.title)+'</h2>';
  if(C.finished)return html+'<div class="card"><h3>Conversa praticada</h3><p>'+C.answers.filter(Boolean).length+' de '+C.answers.length+' respostas reconhecidas. Não é uma nota de fluência.</p></div>'+b('Repetir conversa','convRepeat','button blue block');
  html+='<p class="subtle">Turno '+(C.turn+1)+' de '+s.turns.length+'</p><progress max="'+s.turns.length+'" value="'+(C.turn+1)+'"></progress><div class="card blue-card">'+b('Ouvir interlocutor','convSpeak','button lime block','volume')+b(C.transcript?'Ocultar transcrição':'Ver transcrição','convTranscript','button plain block')+(C.transcript?'<h3>'+esc(t.prompt)+'</h3>':'')+'<p>'+esc(t.goal)+'</p></div><textarea id="convAnswer" class="field" placeholder="Sua resposta no idioma" '+(C.result?'disabled':'')+'>'+esc(C.answer)+'</textarea>';
  if(!C.result)return html+b('Enviar resposta','convSubmit','button blue block');
  return html+'<div class="feedback '+(C.result.correct?'good':'')+'"><h3>'+esc(C.result.feedback)+'</h3><strong>'+esc(C.result.expected)+'</strong><small>'+C.result.seconds+' s</small></div>'+b(C.turn===s.turns.length-1?'Concluir':'Próximo turno','convNext','button lime block');
}
function resetConversationTurn(){C.answer='';C.result=null;C.transcript=false;C.started=Date.now()}
document.addEventListener('input',e=>{if(e.target.id==='convAnswer')C.answer=e.target.value});
document.addEventListener('click',async e=>{
  const el=e.target.closest('button[data-act]');if(!el||el.disabled)return;const [k,v]=el.dataset.act.split(':');
  if(k==='tutor'){if(C.lang!==S.lang||!C.items.length)await loadConversations();return}
  if(!k.startsWith('conv')||C.busy)return;
  try{
    if(k==='convLoad'){await loadConversations();return}
    if(k==='convOpen'){C.busy=true;C.active=await api('/conversation/'+encodeURIComponent(v));C.turn=0;C.answers=[];C.finished=false;resetConversationTurn()}
    else if(k==='convSpeak')voiceSpeak(C.active.turns[C.turn].prompt);
    else if(k==='convTranscript')C.transcript=!C.transcript;
    else if(k==='convSubmit'){if(!C.answer.trim())return toast('Digite sua resposta.');C.busy=true;C.result=await api('/conversation/answer',{id:C.active.id,turn:C.turn,answer:C.answer,seconds:Math.min(3600,(Date.now()-C.started)/1000)});C.answers.push(C.result.correct)}
    else if(k==='convNext'){if(C.turn===C.active.turns.length-1){C.finished=true;C.items=await api('/conversations?language='+S.lang)}else{C.turn++;resetConversationTurn()}}
    else if(k==='convRepeat'){C.turn=0;C.answers=[];C.finished=false;resetConversationTurn()}
    else if(k==='convBack'){C.active=null;C.items=await api('/conversations?language='+S.lang)}
  }catch(e){toast(e.message)}finally{C.busy=false;render()}
});
