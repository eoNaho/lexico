// Temporary browser client's file-based speech lab; native Android records directly.
const VL={lang:null,status:null,ref:null,file:null,url:null,transcript:'',busy:false,error:''};
function releaseVoiceFile(){if(VL.url)URL.revokeObjectURL(VL.url);VL.file=null;VL.url=null;VL.transcript=''}
async function openVoice(){
  if(VL.busy)return;VL.lang=S.lang;VL.error='';VL.busy=true;S.page='voice';releaseVoiceFile();render();
  try{VL.status=await api('/speech/status');let l=nextLesson();VL.ref=l?await api('/lesson/'+l.id):null}
  catch(e){VL.error=e.message}finally{VL.busy=false;render()}
}
function voice(){
  let html='<h1>Laboratório de voz.</h1><p class="subtle">Escute e compare. O cliente web aceita uma gravação WAV já existente; o app Android tem gravação direta.</p>';
  if(VL.ref)html+='<div class="card"><h3>Frase de referência</h3><p class="reading">'+esc(VL.ref.target)+'</p><p>'+esc(VL.ref.prompt)+'</p>'+b('Ouvir referência','voiceReference','button blue block','volume')+'</div>';
  html+='<div class="card"><h3>Whisper local</h3><p class="subtle">'+(VL.status?.available?'Configurado no Termux.':'Não configurado. Use o script opcional do projeto.')+'</p><p>Gravação própria em WAV PCM, mono, 16 kHz, 16 bits, até 30 s.</p><input type="file" id="voiceFile" class="field" accept=".wav,audio/wav,audio/x-wav">';
  if(VL.file)html+='<p>'+esc(VL.file.name)+'</p><audio controls style="width:100%" src="'+esc(VL.url)+'"></audio>'+b('Descartar','voiceDiscard','button outline block')+(VL.status?.available?b('Transcrever localmente','voiceSubmit','button lime block'):'');
  html+='</div>';
  if(VL.busy)html+='<p role="status">Processando localmente...</p>';
  if(VL.error)html+='<div class="feedback">'+esc(VL.error)+'</div>';
  if(VL.transcript)html+='<div class="card"><h3>Transcrição</h3><p>'+esc(VL.transcript)+'</p><p class="note">Compare com o modelo; uma transcrição não é uma avaliação fonética.</p></div>';
  return html;
}
document.addEventListener('change',e=>{if(e.target.id!=='voiceFile')return;let f=e.target.files[0];if(!f)return;if(f.size>1040000)return toast('Arquivo acima do limite.');releaseVoiceFile();VL.file=f;VL.url=URL.createObjectURL(f);render()});
document.addEventListener('click',async e=>{
  const el=e.target.closest('button[data-act]');if(!el)return;const k=el.dataset.act;
  if(k==='voiceOpen'){await openVoice();return}
  if(!k.startsWith('voice')||VL.busy)return;
  try{
    if(k==='voiceReference')voiceSpeak(VL.ref.target);
    else if(k==='voiceDiscard'){releaseVoiceFile();render()}
    else if(k==='voiceSubmit'){
      if(!VL.file||!VL.status?.available)return;
      VL.busy=true;VL.error='';render();
      let r=await fetch('/api/speech/transcribe?language='+S.lang,{method:'POST',headers:{'Content-Type':'audio/wav'},body:VL.file});
      let j=await r.json();if(!r.ok)throw Error(j.error||'Falha na transcrição.');VL.transcript=j.text;VL.busy=false;render()
    }
  }catch(err){VL.busy=false;VL.error=err.message;render()}
});
addEventListener('pagehide',releaseVoiceFile);
