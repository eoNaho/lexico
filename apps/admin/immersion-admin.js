const IA={items:[],loaded:false,busy:false,error:''};
async function loadImmersionAdmin(){IA.busy=true;IA.error='';render();try{IA.items=await api('/immersion?admin=1');IA.loaded=true}catch(e){IA.error=e.message}finally{IA.busy=false;render()}}
function immersionAdmin(){
  const form='<form id="immImport" class="panel form-grid"><h2 class="wide">Adicionar material</h2><label class="field-wrap">Título<input name="title" class="field" maxlength="150" required></label><label class="field-wrap">Idioma<select name="language" class="field"><option value="fr">Francês</option><option value="en">Inglês</option></select></label><label class="field-wrap">Nível<select name="level" class="field">'+['A1','A2','B1','B2','C1','C2'].map(l=>'<option>'+l+'</option>').join('')+'</select></label><label class="field-wrap">Formato<select name="kind" id="immKind" class="field"><option value="text">Texto (um trecho por linha)</option><option value="srt">Legendas SRT (com tempos)</option></select></label><label class="field-wrap wide">Importar arquivo de texto/legenda (opcional)<input type="file" id="immTextFile" class="field" accept=".txt,.srt,text/plain,application/x-subrip"></label><label class="field-wrap wide">Texto ou legenda<textarea class="field" id="immText" name="text" required rows="8" maxlength="120000"></textarea></label><label class="field-wrap wide">Tradução opcional (uma linha por trecho/legenda)<textarea class="field" name="translation" rows="4" maxlength="120000"></textarea></label><label class="field-wrap wide">Áudio autorizado (opcional, até 24 MiB)<input type="file" id="immAudioFile" class="field" accept="audio/*,.mp3,.m4a,.wav,.ogg,.flac"></label><p class="muted wide">Use apenas textos e áudios próprios ou autorizados. Nenhum conteúdo é buscado na internet. Áudio sincronizado exige SRT produzido separadamente.</p><div class="wide"><button class="btn blue" '+(IA.busy?'disabled':'')+'>Importar material</button></div></form>';
  let list='<h2 class="section-title">Materiais locais</h2>';
  if(IA.error)list+='<p class="muted">'+esc(IA.error)+'</p>';
  if(!IA.loaded)list+='<button class="btn outline" data-act="immAdminLoad">Carregar materiais</button>';
  list+=IA.items.map(d=>'<div class="panel" style="margin-bottom:12px"><div class="section"><div><h3>'+esc(d.title)+'</h3><p class="muted">'+d.language.toUpperCase()+' · '+d.level+' · '+d.kind.toUpperCase()+' · '+d.segments_count+' trechos · '+d.completed+' praticados · '+(d.has_audio?'com áudio':'sem áudio')+'</p></div><button class="btn outline" data-act="immAdminArchive:'+esc(d.id)+':'+(!d.active)+'">'+(d.active?'Arquivar':'Reativar')+'</button></div>'+(!d.has_audio&&d.active?'<form class="immAttach row" data-id="'+esc(d.id)+'"><input type="file" class="field" name="audio" required accept="audio/*,.m4a,.mp3,.wav,.ogg,.flac"><button class="btn">Anexar áudio</button></form>':'')+'</div>').join('');
  return intro('Biblioteca de imersão.','Gerencie seus textos, legendas e áudios locais. Estude pelo aplicativo.')+form+list;
}
async function attachImmersionAudio(id,file){
  if(!file||!file.size)return;
  if(file.size>24*1024*1024)throw Error('Áudio acima de 24 MiB.');
  const type=file.type.startsWith('audio/')?file.type:'application/octet-stream';
  const r=await fetch('/api/immersion/audio/'+encodeURIComponent(id),{method:'POST',headers:{'Content-Type':type},body:file});
  const data=await r.json();if(!r.ok)throw Error(data.error||'Falha ao anexar áudio.');
  return data;
}
document.addEventListener('click',async e=>{
  let el=e.target.closest('button[data-act]');if(!el)return;
  const [k,id,active]=el.dataset.act.split(':');
  if(k==='immersion'||k==='immAdminLoad'){if(!IA.busy)await loadImmersionAdmin();return}
  if(k==='immAdminArchive'){try{await api('/immersion/archive',{id,active:active==='true'});await loadImmersionAdmin();toast('Estado alterado.')}catch(err){toast(err.message)}}
});
document.addEventListener('change',async e=>{
  if(e.target.id!=='immTextFile')return;
  const f=e.target.files[0];if(!f)return;
  try{if(f.size>200*1024)throw Error('Arquivo de texto acima de 200 KiB.');$('#immText').value=await f.text();$('#immKind').value=f.name.toLowerCase().endsWith('.srt')?'srt':'text'}catch(err){toast(err.message)}
});
document.addEventListener('submit',async e=>{
  const form=e.target;if(form.id!=='immImport'&&!form.classList.contains('immAttach'))return;e.preventDefault();
  if(IA.busy)return;IA.busy=true;
  let created=null;
  try{
    if(form.id==='immImport'){
      const data=Object.fromEntries(new FormData(form));const audio=$('#immAudioFile').files[0];
      if(audio&&audio.size>24*1024*1024)throw Error('Áudio acima de 24 MiB.');
      created=await api('/immersion',data);
      if(audio)await attachImmersionAudio(created.id,audio);
      toast('Material importado.');
    }else{await attachImmersionAudio(form.dataset.id,form.elements.audio.files[0]);toast('Áudio anexado.')}
    IA.busy=false;await loadImmersionAdmin();
  }catch(err){IA.busy=false;if(created){await loadImmersionAdmin();toast('Texto salvo, mas o áudio não foi anexado: '+err.message)}else toast(err.message)}
});
