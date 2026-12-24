// User-owned / authorized local media and reader. No external URLs or network services.
const IM={lang:null,docs:[],doc:null,index:0,show:true,translation:false,note:'',word:'',meaning:'',matches:[],busy:false,error:'',segmentPlayback:false,onlyBookmarks:false};
async function loadImmersion(id=null){
  if(IM.busy)return;IM.busy=true;IM.error='';S.page='immersion';
  try{
    if(IM.lang!==S.lang){IM.lang=S.lang;IM.docs=[];IM.doc=null;IM.onlyBookmarks=false}
    if(id){IM.doc=await api('/immersion/'+encodeURIComponent(id));IM.index=IM.doc.resume;resetReader()}
    else{IM.docs=await api('/immersion?language='+S.lang);IM.doc=null}
  }catch(e){IM.error=e.message}finally{IM.busy=false;render();scrollTo(0,0)}
}
function resetReader(){let seg=IM.doc.segments[IM.index];IM.show=true;IM.translation=false;IM.note=seg.note;IM.word='';IM.meaning='';IM.matches=[];IM.segmentPlayback=false}
function immersion(){
  let html='<h1>Imersão.</h1>';
  if(IM.error)html+='<div class="feedback">'+esc(IM.error)+'</div>';
  if(!IM.doc){
    html+='<p class="subtle">Seus textos, legendas e áudios. Adicione materiais pelo dashboard.</p><div class="level-row">'+b('Todos','imFilter:all','pill '+(!IM.onlyBookmarks?'active':''))+b('Com marcações','imFilter:bookmarks','pill '+(IM.onlyBookmarks?'active':''))+'</div>';
    const list=IM.docs.filter(d=>!IM.onlyBookmarks||d.bookmarked>0);
    html+=list.length?list.map(d=>'<button class="lesson-item" data-act="imOpen:'+esc(d.id)+'"><span class="level">'+esc(d.level)+'</span><span class="grow"><strong>'+esc(d.title)+'</strong><small>'+d.completed+'/'+d.segments_count+' trechos · '+(d.has_audio?'Áudio local':'Texto')+(d.bookmarked?' · '+d.bookmarked+' marcados':'')+'</small></span>'+ico('arrow')+'</button>').join(''):'<div class="empty">Nenhum material neste filtro.</div>';
    return html+b('Atualizar biblioteca','immersion','button outline block');
  }
  let d=IM.doc,s=d.segments[IM.index],timed=s.start_ms!==null;
  html+=b('Voltar à biblioteca','imList','button outline block')+'<h2>'+esc(d.title)+'</h2><div class="row between"><span class="pill">'+(IM.index+1)+'/'+d.segments.length+' trechos</span>'+b(s.bookmarked?'Desmarcar':'Marcar trecho','imBookmark','pill')+'</div><progress max="'+d.segments.length+'" value="'+d.segments.filter(x=>x.completed).length+'"></progress>';
  if(d.has_audio){
    html+='<div class="card"><audio id="imAudio" controls preload="metadata" style="width:100%" src="/api/immersion/audio/'+esc(d.id)+'"></audio>'+(timed?b('Ouvir este trecho','imPlaySegment','button blue block','play')+'<label><input type="checkbox" id="imLoop"> Repetir trecho</label>':'<p class="note">Áudio sem marcação temporal; use o player para navegar.</p>')+'</div>';
  }
  html+=b(IM.show?'Ocultar texto para ouvir':'Mostrar texto','imShow','button outline block')+(IM.show?'<p class="reading">'+esc(s.text)+'</p>':'<div class="empty">Escute e tente compreender.</div>')+b('Ouvir com voz do dispositivo','imTts','button plain block','volume');
  if(s.translation)html+=b(IM.translation?'Ocultar tradução':'Ver tradução','imTranslation','button outline block')+(IM.translation?'<div class="translation">'+esc(s.translation)+'</div>':'');
  html+='<div class="grid">'+b('Anterior','imPrev','button outline')+b('Próximo','imNext','button outline','arrow')+'</div>'+b(s.completed?'Trecho praticado':'Marcar como praticado','imDone','button lime block','check');
  html+='<div class="card"><h3>Consultar expressão</h3><form id="imLookup"><input class="field" name="word" value="'+esc(IM.word)+'" placeholder="Palavra ou frase" maxlength="250" required><button class="button blue block">Buscar no dicionário local</button></form>'+IM.matches.map(m=>'<p><b>'+esc(m.word)+'</b> · '+esc(m.meaning)+'</p>').join('')+'<form id="imWord"><input class="field" name="word" value="'+esc(IM.word)+'" placeholder="Expressão a guardar" required maxlength="250"><input class="field" name="meaning" value="'+esc(IM.meaning)+'" placeholder="Significado em português" required maxlength="250"><button class="button lime block">Guardar no vocabulário</button></form></div>';
  html+='<form id="imNote" class="card"><h3>Minha anotação</h3><textarea class="field" name="note" maxlength="3000">'+esc(IM.note)+'</textarea><button class="button blue block">Salvar anotação</button></form>';
  const marks=d.segments.filter(x=>x.bookmarked);
  if(marks.length)html+='<h2>Trechos marcados</h2>'+marks.map(x=>b('Trecho '+(x.index+1)+': '+esc(x.text.slice(0,55)),'imJump:'+x.index,'button outline block')).join('');
  return html;
}
async function markReader(action,extras={}){
  IM.doc=await api('/immersion/state',{id:IM.doc.id,segment:IM.index,action,...extras});
}
function currentAudio(){return $('#imAudio')}
function stopImmersionAudio(){let a=currentAudio();if(a)a.pause();IM.segmentPlayback=false}
function playSegment(){
  const a=currentAudio(),s=IM.doc.segments[IM.index];if(!a||s.start_ms===null)return;
  IM.segmentPlayback=true;
  const start=()=>{a.currentTime=s.start_ms/1000;a.play().catch(()=>toast('Toque no player para iniciar o áudio.'))};
  if(a.readyState>=1)start();else a.addEventListener('loadedmetadata',start,{once:true});
}
document.addEventListener('timeupdate',e=>{
  if(e.target.id!=='imAudio'||!IM.segmentPlayback||!IM.doc)return;
  const s=IM.doc.segments[IM.index];
  if(s.end_ms!==null&&e.target.currentTime>=s.end_ms/1000){
    if($('#imLoop')?.checked)e.target.currentTime=s.start_ms/1000;else{e.target.pause();IM.segmentPlayback=false}
  }
},true);
document.addEventListener('click',async e=>{
  let el=e.target.closest('button[data-act]');if(!el||el.disabled)return;let [k,v]=el.dataset.act.split(':');
  if(k==='immersion'){await loadImmersion();return}
  if(!/^im[A-Z]/.test(k)||IM.busy)return;
  try{
    if(k==='imOpen'){await loadImmersion(v);return}
    if(k==='imList'){stopImmersionAudio();await loadImmersion();return}
    if(k==='imFilter')IM.onlyBookmarks=v==='bookmarks';
    else if(k==='imPlaySegment'){playSegment();return}
    else if(k==='imTts'){stopImmersionAudio();voiceSpeak(IM.doc.segments[IM.index].text);return}
    else if(k==='imShow')IM.show=!IM.show;
    else if(k==='imTranslation')IM.translation=!IM.translation;
    else if(k==='imBookmark'){await markReader('bookmark',{value:!IM.doc.segments[IM.index].bookmarked})}
    else if(k==='imDone'){await markReader('complete');toast('Trecho registrado.')}
    else if(k==='imNext'||k==='imPrev'||k==='imJump'){
      stopImmersionAudio();IM.index=k==='imJump'?+v:Math.max(0,Math.min(IM.doc.segments.length-1,IM.index+(k==='imNext'?1:-1)));
      await markReader('resume');resetReader();scrollTo(0,0);
    }
    render();
  }catch(err){toast(err.message)}
});
document.addEventListener('submit',async e=>{
  const f=e.target;if(!['imNote','imLookup','imWord'].includes(f.id))return;e.preventDefault();
  const data=Object.fromEntries(new FormData(f));
  try{
    if(f.id==='imNote'){IM.note=data.note;await markReader('note',{note:IM.note});toast('Anotação salva.')}
    else if(f.id==='imLookup'){IM.word=data.word;IM.matches=await api('/immersion/lookup?language='+S.lang+'&word='+encodeURIComponent(IM.word));IM.meaning=IM.matches[0]?.meaning||'';if(!IM.matches.length)toast('Sem correspondência no dicionário local; informe o significado.')}
    else{await api('/words/custom',{language:S.lang,word:data.word,meaning:data.meaning});IM.word='';IM.meaning='';IM.matches=[];await refresh();toast('Expressão guardada para revisão.')}
    render();
  }catch(err){toast(err.message)}
});
