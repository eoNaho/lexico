"""Private, local-only text/transcript library. Audio bytes belong to the user.
Uploads are stored in SQLite to keep backup/restore consistent. No fetching,
transcription, generation, codec conversion or external service calls.
"""
import json
import re
import time
import uuid
from .content.immersion import SAMPLES
from .curriculum import LEVELS
from .learning import Invalid, require_lang

MAX_AUDIO = 24 * 1024 * 1024
MAX_SEGMENTS = 300
MAX_TEXT = 120_000

SCHEMA = """
CREATE TABLE IF NOT EXISTS immersion_documents (
 id TEXT PRIMARY KEY, language TEXT NOT NULL, level TEXT NOT NULL,
 title TEXT NOT NULL, segments TEXT NOT NULL, kind TEXT NOT NULL,
 active INTEGER NOT NULL DEFAULT 1, created INTEGER NOT NULL, builtin INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS immersion_audio (
 document TEXT PRIMARY KEY REFERENCES immersion_documents(id) ON DELETE CASCADE,
 mime TEXT NOT NULL, data BLOB NOT NULL
);
CREATE TABLE IF NOT EXISTS immersion_state (
 document TEXT PRIMARY KEY REFERENCES immersion_documents(id) ON DELETE CASCADE,
 segment INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS immersion_marks (
 document TEXT NOT NULL REFERENCES immersion_documents(id) ON DELETE CASCADE,
 segment INTEGER NOT NULL, completed INTEGER NOT NULL DEFAULT 0,
 bookmarked INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '',
 PRIMARY KEY(document,segment)
);
CREATE TABLE IF NOT EXISTS immersion_events (
 id INTEGER PRIMARY KEY, document TEXT NOT NULL REFERENCES immersion_documents(id),
 language TEXT NOT NULL, segment INTEGER NOT NULL, kind TEXT NOT NULL, created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS immersion_events_language ON immersion_events(language,id);
"""
def now(): return int(time.time())

def text(obj,key,lo=1,hi=120000):
    value=obj.get(key)
    if not isinstance(value,str) or not lo<=len(value.strip())<=hi:raise Invalid(f"Campo inválido: {key}.")
    return value.strip()

def ts(value):
    m=re.fullmatch(r'(\d{2}):(\d{2}):(\d{2})[,.](\d{3})',value)
    if not m: raise Invalid("Tempo SRT inválido; use HH:MM:SS,mmm.")
    h,mn,s,ms=map(int,m.groups())
    if mn>=60 or s>=60: raise Invalid("Tempo SRT inválido.")
    return ((h*60+mn)*60+s)*1000+ms

def split_srt(raw):
    raw=raw.lstrip('\ufeff').replace('\r\n','\n').replace('\r','\n').strip()
    chunks=re.split(r'\n\s*\n',raw)
    segments=[]
    previous=0
    for block in chunks:
        lines=block.strip().splitlines()
        if lines and lines[0].strip().isdigit():lines=lines[1:]
        if not lines or '-->' not in lines[0] or len(lines)<2:raise Invalid("SRT inválido: cada bloco precisa de intervalo e legenda.")
        a,b=map(str.strip,lines[0].split('-->',1))
        start,end=ts(a),ts(b)
        if start<previous or end<=start or end>24*60*60*1000:raise Invalid("Intervalos SRT devem ser ordenados, positivos e não sobrepostos.")
        previous=end
        body=' '.join(line.strip() for line in lines[1:] if line.strip())
        if not body or len(body)>4000:raise Invalid("Legenda vazia ou muito longa.")
        segments.append({"text":body,"translation":"","start_ms":start,"end_ms":end})
    return segments

def split_text(raw):
    # One non-empty line = one readable segment. Split long lines at word boundaries.
    out=[]
    for line in raw.lstrip('\ufeff').replace('\r','').splitlines():
        line=line.strip()
        while len(line)>1800:
            split=line.rfind(' ',0,1800)
            if split<=0:split=1800
            out.append({"text":line[:split],"translation":"","start_ms":None,"end_ms":None})
            line=line[split:].strip()
        if line:out.append({"text":line,"translation":"","start_ms":None,"end_ms":None})
    return out

def parsed_segments(obj):
    kind=obj.get("kind","text")
    raw=text(obj,"text",1,MAX_TEXT)
    if kind not in ("text","srt"):raise Invalid("Use texto ou legenda SRT.")
    segs=split_text(raw) if kind=="text" else split_srt(raw)
    if not 1<=len(segs)<=MAX_SEGMENTS:raise Invalid(f"Use entre 1 e {MAX_SEGMENTS} trechos.")
    translation=obj.get("translation","")
    if not isinstance(translation,str) or len(translation)>MAX_TEXT:raise Invalid("Tradução inválida.")
    if translation.strip():
        rows=[x.strip() for x in translation.replace('\r','').splitlines() if x.strip()]
        if len(rows)!=len(segs):raise Invalid("A tradução opcional deve ter uma linha por trecho/legenda.")
        for seg,tr in zip(segs,rows):seg["translation"]=tr
    return kind,segs

def seed(db):
    for lang,level,id,title,segments in SAMPLES:
        data=[{"text":a,"translation":b,"start_ms":None,"end_ms":None} for a,b in segments]
        db.execute("INSERT OR IGNORE INTO immersion_documents(id,language,level,title,segments,kind,created,builtin) VALUES(?,?,?,?,?,'text',?,1)",(id,lang,level,title,json.dumps(data,ensure_ascii=False),now()))

def get_doc(db,id,include_archived=False):
    r=db.execute("SELECT * FROM immersion_documents WHERE id=?",(id,)).fetchone()
    if r is None or (not include_archived and not r["active"]):raise Invalid("Material não encontrado ou arquivado.")
    return r

def list_docs(db,lang=None,admin=False):
    clauses=[];args=[]
    if lang: clauses.append("d.language=?");args.append(require_lang(lang))
    if not admin:clauses.append("d.active=1")
    sql="""SELECT d.*, EXISTS(SELECT 1 FROM immersion_audio a WHERE a.document=d.id) AS has_audio,
      COALESCE(s.segment,0) AS resume,
      (SELECT count(*) FROM immersion_marks m WHERE m.document=d.id AND m.completed=1) AS completed,
      (SELECT count(*) FROM immersion_marks m WHERE m.document=d.id AND m.bookmarked=1) AS bookmarked
      FROM immersion_documents d LEFT JOIN immersion_state s ON s.document=d.id"""
    if clauses: sql+=" WHERE "+" AND ".join(clauses)
    sql+=" ORDER BY COALESCE(s.updated,0) DESC, d.builtin ASC, d.created DESC, d.id"
    result=[]
    for r in db.execute(sql,args):
        result.append({k:r[k] for k in ("id","language","level","title","kind","resume","completed","bookmarked","created")}|{"active":bool(r["active"]),"has_audio":bool(r["has_audio"]),"builtin":bool(r["builtin"]),"segments_count":len(json.loads(r["segments"]))})
    return result

def create(db,obj):
    lang=require_lang(obj.get("language"));level=obj.get("level","A1")
    if level not in LEVELS:raise Invalid("Nível inválido.")
    title=text(obj,"title",1,150)
    kind,segs=parsed_segments(obj)
    id=f"{lang}-imm-{uuid.uuid4().hex}"
    db.execute("INSERT INTO immersion_documents(id,language,level,title,segments,kind,created) VALUES(?,?,?,?,?,?,?)",(id,lang,level,title,json.dumps(segs,ensure_ascii=False),kind,now()))
    return {"id":id,"segments_count":len(segs)}

def detail(db,id,admin=False):
    r=get_doc(db,id,admin);segments=json.loads(r["segments"])
    rows={m["segment"]:dict(m) for m in db.execute("SELECT * FROM immersion_marks WHERE document=?",(id,))}
    for i,x in enumerate(segments):
        mark=rows.get(i,{})
        x.update(index=i,completed=bool(mark.get("completed",0)),bookmarked=bool(mark.get("bookmarked",0)),note=mark.get("note",""))
    current=db.execute("SELECT segment FROM immersion_state WHERE document=?",(id,)).fetchone()
    audio=db.execute("SELECT mime,length(data) AS bytes FROM immersion_audio WHERE document=?",(id,)).fetchone()
    return {k:r[k] for k in ("id","language","level","title","kind")}|{"segments":segments,"resume":current[0] if current else 0,"has_audio":audio is not None,"audio_bytes":audio["bytes"] if audio else 0,"active":bool(r["active"])}

def state_change(db,obj):
    id=text(obj,"id",1,80);r=get_doc(db,id);i=obj.get("segment")
    if type(i) is not int or not 0<=i<len(json.loads(r["segments"])):raise Invalid("Trecho inválido.")
    action=obj.get("action")
    if action not in ("resume","complete","bookmark","note"):raise Invalid("Ação inválida.")
    db.execute("INSERT INTO immersion_state(document,segment,updated) VALUES(?,?,?) ON CONFLICT(document) DO UPDATE SET segment=excluded.segment,updated=excluded.updated",(id,i,now()))
    if action!="resume":
        db.execute("INSERT OR IGNORE INTO immersion_marks(document,segment) VALUES(?,?)",(id,i))
        if action=="complete":
            old=db.execute("SELECT completed FROM immersion_marks WHERE document=? AND segment=?",(id,i)).fetchone()[0]
            if not old:
                db.execute("UPDATE immersion_marks SET completed=1 WHERE document=? AND segment=?",(id,i))
                db.execute("INSERT INTO immersion_events(document,language,segment,kind,created) VALUES(?,?,?,'complete',?)",(id,r["language"],i,now()))
        elif action=="bookmark":
            value=obj.get("value")
            if type(value) is not bool:raise Invalid("Marcação inválida.")
            db.execute("UPDATE immersion_marks SET bookmarked=? WHERE document=? AND segment=?",(int(value),id,i))
        elif action=="note":
            note=obj.get("note")
            if not isinstance(note,str) or len(note)>3000:raise Invalid("Nota inválida; máximo 3000 caracteres.")
            db.execute("UPDATE immersion_marks SET note=? WHERE document=? AND segment=?",(note.strip(),id,i))
    return detail(db,id)

def archive(db,obj):
    id=text(obj,"id",1,80);get_doc(db,id,True)
    active=obj.get("active")
    if type(active) is not bool:raise Invalid("Estado inválido.")
    db.execute("UPDATE immersion_documents SET active=? WHERE id=?",(int(active),id))
    return {"id":id,"active":active}

def audio_mime(raw):
    # Container signature check, not full decoding/codec verification.
    if raw.startswith(b"RIFF") and raw[8:12]==b"WAVE":return "audio/wav"
    if raw.startswith(b"OggS"):return "audio/ogg"
    if raw.startswith(b"fLaC"):return "audio/flac"
    if raw[4:8]==b"ftyp":return "audio/mp4"
    if raw.startswith(b"ID3") or (len(raw)>=2 and raw[0]==255 and raw[1]&0xe0==0xe0):return "audio/mpeg"
    raise Invalid("Formato não reconhecido. Use MP3, WAV, OGG, FLAC ou M4A compatível.")

def attach(db,id,raw):
    get_doc(db,id)
    if not 16<=len(raw)<=MAX_AUDIO:raise Invalid("Áudio deve ter entre 16 bytes e 24 MiB.")
    if db.execute("SELECT 1 FROM immersion_audio WHERE document=?",(id,)).fetchone():raise Invalid("Este material já possui áudio. Crie uma nova entrada para outra versão.")
    mime=audio_mime(raw)
    db.execute("INSERT INTO immersion_audio(document,mime,data) VALUES(?,?,?)",(id,mime,raw))
    return {"id":id,"mime":mime,"bytes":len(raw)}

def media_range(value,size):
    if not value:return (0,size-1,False)
    m=re.fullmatch(r"bytes=(\d*)-(\d*)",value.strip())
    if not m or not any(m.groups()):return None
    a,b=m.groups()
    if not a:
        n=int(b)
        if n<=0:return None
        return max(0,size-n),size-1,True
    start=int(a);end=min(int(b),size-1) if b else size-1
    if start>=size or end<start:return None
    return start,end,True

def lookup(db,lang,word,normalize):
    require_lang(lang)
    if not isinstance(word,str) or not 1<=len(word.strip())<=250:raise Invalid("Informe uma expressão para consultar.")
    n=normalize(word)
    if not n:return []
    out=[];seen=set()
    def add(w,m,source):
        key=(normalize(w),normalize(m))
        if key not in seen:out.append({"word":w,"meaning":m,"source":source});seen.add(key)
    for w in db.execute("SELECT word,meaning FROM words WHERE language=?",(lang,)):
        if normalize(w["word"])==n:add(w["word"],w["meaning"],"saved")
    for row in db.execute("SELECT data FROM lessons WHERE language=? AND active=1",(lang,)):
        for w in json.loads(row[0])["words"]:
            if normalize(w["word"])==n:add(w["word"],w["meaning"],"lesson")
    return out[:20]
