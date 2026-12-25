const DK={lang:null,level:null,overview:[],queue:null,revealed:false,answer:'',busy:false,error:''};
const CARD_LABELS={recognition:'Reconhecer expressão',production:'Produzir expressão',listening:'Escuta ativa',sentence:'Construir frase',cloze:'Completar lacuna',comprehension:'Compreensão',grammar:'Gramática',dialogue:'Responder em contexto'};
async function openDeck(level=S.level){
  if(DK.busy)return;
  DK.lang=S.lang;DK.level=level;DK.queue=null;DK.busy=true;DK.error='';DK.revealed=false;DK.answer='';S.page='deck';render();
  try{[DK.queue,DK.overview]=await Promise.all([api('/deck/queue?language='+S.lang+'&level='+DK.level),api('/decks?language='+S.lang)])}catch(e){DK.error=e.message}finally{DK.busy=false;render();scrollTo(0,0)}
}
function deck(){
  let html='<h1>Baralhos.</h1><p class="subtle">Recuperação ativa offline. Compare sua resposta e avalie a dificuldade.</p><div class="level-row">'+levels.map(l=>b(l,'deckLevel:'+l,'pill '+(l===DK.level?'active':''))).join('')+'</div>';
  if(DK.error)html+='<div class="feedback">'+esc(DK.error)+'</div>';
  let overview=DK.overview.find(x=>x.level===DK.level);
  if(overview)html+='<div class="card"><h3>'+overview.total+' cartões no nível</h3><p>'+overview.due+' para revisar · '+overview.new+' novos · '+(DK.queue?.new_remaining_today??0)+' novos disponíveis hoje</p></div>';
  let c=DK.queue?.cards?.[0];
  if(!c)return html+'<div class="empty">'+(DK.busy?'Carregando…':'Nenhum cartão disponível agora. Selecione outro nível ou aguarde o intervalo.')+'</div>'+b('Atualizar','deckOpen','button outline block');
  html+='<div class="card"><small>'+esc(CARD_LABELS[c.kind])+' · '+esc(c.source)+'</small>'+(['comprehension','dialogue','cloze'].includes(c.kind)?'<p>'+esc(c.context)+'</p>':'')+'<h2>'+esc(c.front)+'</h2>'+((DK.revealed||['listening','recognition','comprehension'].includes(c.kind))&&c.speak?b('Ouvir','deckSpeak','button blue block','volume'):'');
  if(!DK.revealed)return html+'<textarea id="deckAnswer" class="field" placeholder="Sua resposta (opcional)">'+esc(DK.answer)+'</textarea>'+b('Revelar resposta','deckReveal','button lime block')+'</div>';
  return html+'<hr><h2>'+esc(c.back)+'</h2>'+(DK.answer?'<p>Você respondeu: '+esc(DK.answer)+'</p>':'')+(c.kind==='grammar'?'<p>'+esc(c.context)+'</p>':'')+'</div><p class="subtle">Como foi recuperar a resposta?</p><div class="rate-buttons">'+[['again','Não lembrei'],['hard','Difícil'],['good','Bom'],['easy','Fácil']].map(([k,t])=>b(t,'deckRate:'+k,'')).join('')+'</div>';
}
document.addEventListener('input',e=>{if(e.target.id==='deckAnswer')DK.answer=e.target.value});
document.addEventListener('click',async e=>{
  const el=e.target.closest('button[data-act]');if(!el||el.disabled)return;const [k,v]=el.dataset.act.split(':');
  if(!k.startsWith('deck')||DK.busy)return;
  try{
    if(k==='deckOpen'||k==='deckLevel'){await openDeck(v||DK.level||S.level);return}
    if(k==='deckSpeak'){voiceSpeak(DK.queue.cards[0].speak);return}
    if(k==='deckReveal'){DK.revealed=true;render()}
    if(k==='deckRate'){DK.busy=true;await api('/deck/review',{language:S.lang,level:DK.level,id:DK.queue.cards[0].id,rating:v});DK.busy=false;await openDeck(DK.level)}
  }catch(err){DK.busy=false;toast(err.message)}
});
