'use strict';
const $=id=>document.getElementById(id);
let catalog, engines, session=null, busy=false, capturing=false, audio=null, micStop=null, playback=0, started=performance.now(), source='typed', hidden=false;
const state=s=>{$('state').textContent=s;document.querySelector('.portrait').classList.toggle('speaking',s==='Falando')};
const notice=t=>$('notice').textContent=t;
const language=()=>$('language').value;
async function api(path,data){const r=await fetch('/api'+path,data===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data)});let j=await r.json();if(!r.ok)throw Error(j.error||'Falha na API');return j}
function option(value,label){const o=document.createElement('option');o.value=value;o.textContent=label;return o}
function choices(){const mode=$('mode').value, level=$('level').value;let items=mode==='ai'?catalog?.topics:catalog?.guided?.slice().sort((a,b)=>(a.level!==level)-(b.level!==level));$('topic').replaceChildren(...(items||[]).map(x=>option(x.id,(x.level?x.level+' · ':'')+x.title)))}
async function load(){
  pause();session=null;render();notice('');
  try{
    const lang=language();const [c,e]=await Promise.all([api('/tutor?language='+lang),api('/tutor/status')]);if(lang!==language())return;catalog=c;engines=e;
    $('person').textContent=c.person.name+'.';document.querySelector('.hero').classList.toggle('en',lang==='en');
    $('mode').options[1].disabled=!c.ai.configured;if(!c.ai.configured)$('mode').value='guided';
    $('engines').textContent='Whisper: '+(e.stt.available?'configurado':'não configurado')+' · IA: '+(e.llm.configured?'configurada':'desativada')+' · Voz neural: '+(e.tts.available?'configurada':'voz local do navegador');
    $('recent').replaceChildren(...c.sessions.map(s=>{let b=document.createElement('button');b.textContent=s.topic+' · '+s.turn_count+' turnos'+(s.finished?' · concluído':'');b.onclick=()=>run(async()=>{session=await api('/tutor/session/'+s.id);started=performance.now()});return b}));
    choices();render();
  }catch(e){notice(e.message)}
}
function render(){
  $('setup').hidden=!!session;$('dialogue').hidden=!session;$('history').hidden=!session?.history?.length;
  $('start').disabled=busy||!$('topic').value;
  if(!session)return;
  $('topicLabel').textContent=session.topic+' · '+session.level+' · '+session.turn_count+' turnos';
  $('prompt').textContent=hidden&&!session.finished?'Escute sem ler a frase.':session.prompt;
  $('goal').textContent=session.goal||'';$('reply').hidden=session.finished;$('toggleText').hidden=session.finished;
  $('toggleText').textContent=hidden?'Mostrar texto':'Ocultar texto';
  $('mic').disabled=busy||!engines?.stt?.available;$('mic').textContent=capturing?'Encerrar gravação':'Falar';
  $('handsfree').disabled=!engines?.stt?.available||busy||capturing;
  for(const id of ['send','speak','back','finish'])$(id).disabled=busy||capturing;
  $('answer').disabled=busy||capturing;
  $('turns').replaceChildren(...session.history.slice().reverse().map(t=>{
    const card=document.createElement('article');card.className='turn';
    const add=(tag,txt,cls='')=>{let n=document.createElement(tag);n.textContent=txt;n.className=cls;card.append(n)};
    add('strong',t.prompt);add('p','Você: '+t.answer);add('p',t.feedback);
    if(t.correction){add('p',t.correction+' — '+t.meaning,'correction');if(t.card_id!=null)add('p','Salvo no baralho','muted')}
    add('p',t.seconds+' s para responder · '+t.latency_ms+' ms do motor','muted');return card
  }));
}
async function run(fn){
    if(busy||capturing)return;busy=true;notice('');render();
    try{await fn()}catch(e){notice(e.message)}finally{busy=false;state('Pronto');render()}
}
function stopAudio(){playback++;if('speechSynthesis' in window)speechSynthesis.cancel();if(audio){audio.pause();if(audio.src.startsWith('blob:'))URL.revokeObjectURL(audio.src);audio=null}}
function pause(){ $('handsfree').checked=false;stopAudio();if(micStop)micStop(false);state('Pronto')}
function afterVoice(id){
  if(id!==playback)return;state('Pronto');started=performance.now();if($('handsfree').checked&&!session?.finished)record()
}
async function speak(){
  if(!session||busy||capturing)return;stopAudio();let id=playback,text=session.prompt;
  state('Falando');
  try{
    if(engines?.tts?.available){
      const r=await fetch('/api/tutor/tts',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({text,language:session.language,rate:1})});
      if(!r.ok)throw Error((await r.json()).error);const blob=await r.blob();if(id!==playback)return;
      audio=new Audio(URL.createObjectURL(blob));audio.onended=()=>{if(id===playback){URL.revokeObjectURL(audio.src);audio=null;afterVoice(id)}};audio.onerror=()=>{if(id===playback){notice('Falha na reprodução.');pause()}};await audio.play()
    }else{
      if(!('speechSynthesis' in window))throw Error('Sem voz local. Instale o motor neural ou use o texto.');
      const voices=speechSynthesis.getVoices().filter(v=>v.localService&&v.lang.toLowerCase().startsWith(session.language));
      if(!voices.length)throw Error('Nenhuma voz offline do idioma disponível. Instale uma voz local.');
      const u=new SpeechSynthesisUtterance(text);u.voice=voices[0];u.lang=voices[0].lang;u.onend=()=>afterVoice(id);u.onerror=()=>{if(id===playback){notice('Voz indisponível.');pause()}};speechSynthesis.speak(u)
    }
  }catch(e){if(id===playback){notice(e.message);pause()}}
}
async function submit(auto=false){
  const text=$('answer').value.trim();if(!text||!session||session.finished)return;
  stopAudio();let ok=false;
  await run(async()=>{state('Pensando');session=await api('/tutor/answer',{session:session.id,turn:session.turn_count,answer:text,source,seconds:Math.min(3600,(performance.now()-started)/1000)});$('answer').value='';source='typed';started=performance.now();ok=true});
  if(ok&&auto&&$('handsfree').checked)speak()
}
function wav(chunks,rate){
  const n=chunks.reduce((a,c)=>a+c.length,0), samples=new Float32Array(n);let off=0;for(const c of chunks){samples.set(c,off);off+=c.length}
  const count=Math.min(480000,Math.floor(n*16000/rate)),out=new ArrayBuffer(44+count*2),v=new DataView(out);
  const str=(p,t)=>[...t].forEach((c,i)=>v.setUint8(p+i,c.charCodeAt(0)));str(0,'RIFF');v.setUint32(4,36+count*2,true);str(8,'WAVE');str(12,'fmt ');v.setUint32(16,16,true);v.setUint16(20,1,true);v.setUint16(22,1,true);v.setUint32(24,16000,true);v.setUint32(28,32000,true);v.setUint16(32,2,true);v.setUint16(34,16,true);str(36,'data');v.setUint32(40,count*2,true);
  for(let i=0;i<count;i++){let a=Math.floor(i*rate/16000),b=Math.max(a+1,Math.floor((i+1)*rate/16000)),sum=0;for(let j=a;j<b&&j<n;j++)sum+=samples[j];v.setInt16(44+2*i,Math.max(-1,Math.min(1,sum/(b-a)))*32767,true)}
  return new Blob([out],{type:'audio/wav'})
}
async function record(){
  if(capturing){micStop?.(true);return}if(busy||!session||session.finished||!engines?.stt?.available)return;
  stopAudio();capturing=true;state('Ouvindo');render();let stream,context,processor,finished=false,timer;
  try{
    stream=await navigator.mediaDevices.getUserMedia({audio:{channelCount:1,echoCancellation:true,noiseSuppression:true},video:false});
    if(!capturing){stream.getTracks().forEach(t=>t.stop());return}
    context=new AudioContext();await context.resume();const input=context.createMediaStreamSource(stream);processor=context.createScriptProcessor(4096,1,1);const mute=context.createGain();mute.gain.value=0;input.connect(processor);processor.connect(mute);mute.connect(context.destination);
    let chunks=[],frames=0,voiced=0,quiet=0,detected=false;const rate=context.sampleRate;
    micStop=async(send)=>{
      if(finished)return;finished=true;clearTimeout(timer);micStop=null;processor.disconnect();input.disconnect();stream.getTracks().forEach(t=>t.stop());await context.close();capturing=false;state('Pronto');render();if(!send)return;
      if(!detected){notice('Nenhuma fala detectada. Tente novamente.');return}
      let ok=false;
      await run(async()=>{state('Transcrevendo');let r=await fetch('/api/speech/transcribe?language='+session.language,{method:'POST',headers:{'Content-Type':'audio/wav'},body:wav(chunks,rate)}),j=await r.json();if(!r.ok)throw Error(j.error);$('answer').value=j.text;source='whisper';ok=true});
      if(ok&&$('handsfree').checked)submit(true)
    };
    processor.onaudioprocess=e=>{
      if(finished)return;const c=new Float32Array(e.inputBuffer.getChannelData(0));chunks.push(c);frames+=c.length;const rms=Math.sqrt(c.reduce((s,x)=>s+x*x,0)/c.length);
      if(rms>.014){voiced+=c.length;quiet=0;if(voiced>=rate*.2)detected=true}else quiet+=c.length;
      if(frames>=rate*30||(detected&&quiet>=rate)||(!detected&&frames>=rate*5))micStop(true)
    };timer=setTimeout(()=>micStop?.(true),30000)
  }catch(e){stream?.getTracks().forEach(t=>t.stop());if(context&&context.state!=='closed')context.close();capturing=false;state('Pronto');render();notice('Microfone indisponível: '+e.message)}
}
$('language').onchange=load;$('level').onchange=choices;$('mode').onchange=choices;
$('start').onclick=()=>run(async()=>{session=await api('/tutor/start',{language:language(),level:$('level').value,mode:$('mode').value,topic:$('topic').value,scenario:$('topic').value,auto_cards:$('cards').checked});hidden=false;$('answer').value='';started=performance.now()});
$('speak').onclick=speak;$('mic').onclick=record;$('pause').onclick=()=>{if(capturing&&!micStop){capturing=false;render()}pause()};$('answer').oninput=()=>source='typed';$('send').onclick=()=>{ $('handsfree').checked=false;submit()};$('back').onclick=load;
$('finish').onclick=()=>{pause();run(async()=>{session=await api('/tutor/finish',{session:session.id})})};
$('toggleText').onclick=()=>{hidden=!hidden;render()};addEventListener('pagehide',pause);
if('speechSynthesis' in window)speechSynthesis.getVoices();
api('/settings').then(s=>{$('language').value=s.language;$('level').value=s[s.language+'_level'];return load()}).catch(()=>load());
