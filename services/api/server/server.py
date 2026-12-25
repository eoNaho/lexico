#!/usr/bin/env python3
"""Single-user local learning API and static admin/mobile clients (stdlib only)."""
from __future__ import annotations
import argparse
from contextlib import contextmanager, closing
import json
import mimetypes
import os
import re
import sqlite3
import shutil
import tempfile
import time
import unicodedata
from datetime import datetime, timezone
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit, unquote
try:
    from .curriculum import lessons, LEVELS, LEVEL_LABELS
    from . import learning, immersion, sessions, decks, speech, tutor, tts
except ImportError:
    from curriculum import lessons, LEVELS, LEVEL_LABELS
    from server import learning, immersion, sessions, decks, speech, tutor, tts

ROOT = Path(__file__).resolve().parents[3]
WEB = ROOT / "apps"
DATA = ROOT / "data"
DEFAULT_DB = DATA / "lexico.sqlite3"
LANGUAGES = ("fr", "en")
MAX_BODY = 256 * 1024
SCHEMA = """
CREATE TABLE IF NOT EXISTS lessons (
  id TEXT PRIMARY KEY, language TEXT NOT NULL CHECK(language IN ('fr','en')),
  level TEXT NOT NULL, data TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS attempts (
  id INTEGER PRIMARY KEY, lesson TEXT NOT NULL REFERENCES lessons(id),
  language TEXT NOT NULL, mode TEXT NOT NULL,
  answer TEXT NOT NULL, correct INTEGER NOT NULL, seconds REAL NOT NULL,
  created INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS completions (
  lesson TEXT PRIMARY KEY REFERENCES lessons(id), language TEXT NOT NULL, created INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS words (
  id INTEGER PRIMARY KEY, language TEXT NOT NULL, word TEXT NOT NULL,
  meaning TEXT NOT NULL, lesson TEXT REFERENCES lessons(id), created INTEGER NOT NULL,
  due INTEGER NOT NULL, streak INTEGER NOT NULL DEFAULT 0, interval_days REAL NOT NULL DEFAULT 0,
  last_review INTEGER, UNIQUE(language,word)
);
CREATE TABLE IF NOT EXISTS reviews (
  id INTEGER PRIMARY KEY, word_id INTEGER NOT NULL REFERENCES words(id) ON DELETE CASCADE,
  rating TEXT NOT NULL, created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS attempts_language ON attempts(language,created);
CREATE INDEX IF NOT EXISTS words_due ON words(language,due);
"""
class BadRequest(Exception): pass
class NotFound(Exception): pass

def now(): return int(time.time())
def day_start(ts=None):
    d=datetime.fromtimestamp(ts if ts is not None else now())
    return int(d.replace(hour=0,minute=0,second=0,microsecond=0).timestamp())
def text_norm(s):
    # Accept case, punctuation, whitespace and typographic apostrophe variants.
    # Do not remove accents; mistakes in spelling are useful learner feedback.
    return " ".join(re.findall(r"[\w]+(?:'[\w]+)*",unicodedata.normalize("NFC",str(s)).lower().replace("’","'").replace("œ","oe"),re.UNICODE))
def str_field(obj,key,lo=1,hi=3000):
    v=obj.get(key)
    if not isinstance(v,str) or not lo<=len(v.strip())<=hi: raise BadRequest(f"Campo inválido: {key}")
    return v.strip()
def lang_field(value):
    if value not in LANGUAGES: raise BadRequest("Idioma inválido: use fr ou en.")
    return value
def integer(v,low,high,field):
    if type(v) is not int or not low<=v<=high: raise BadRequest(f"Campo inválido: {field}")
    return v
def seconds_field(v):
    if type(v) not in (int,float) or not 0<=v<=3600: raise BadRequest("seconds deve estar entre 0 e 3600.")
    return round(float(v),1)
def connect(path):
    db=sqlite3.connect(path,timeout=6)
    db.row_factory=sqlite3.Row
    db.execute("PRAGMA foreign_keys=ON")
    return db
@contextmanager
def transaction(path):
    with closing(connect(path)) as db:
        with db:
            yield db
def seed(path):
    path=Path(path);path.parent.mkdir(parents=True,exist_ok=True)
    with transaction(path) as db:
        version=db.execute("PRAGMA user_version").fetchone()[0]
        if version>5:raise RuntimeError("Banco de uma versão mais recente do Léxico. Não foi alterado.")
        db.execute("PRAGMA journal_mode=WAL")
        db.executescript(SCHEMA + learning.SCHEMA + learning.CONVERSATION_SCHEMA + immersion.SCHEMA + sessions.SCHEMA + decks.SCHEMA + tutor.SCHEMA)
        db.execute("PRAGMA user_version=5")
        immersion.seed(db)
        for l in lessons():
            db.execute("INSERT OR IGNORE INTO lessons(id,language,level,data) VALUES(?,?,?,?)",(l["id"],l["language"],l["level"],json.dumps(l,ensure_ascii=False)))
        for k,v in {"name":"Estudante","language":"fr","fr_level":"A1","en_level":"A1","goal":20,"speech_rate":0.9}.items():
            db.execute("INSERT OR IGNORE INTO settings(key,value) VALUES(?,?)",(k,json.dumps(v,ensure_ascii=False)))
def settings(db):
    return {r["key"]:json.loads(r["value"]) for r in db.execute("SELECT key,value FROM settings")}
def update_settings(db, obj):
    allsettings=settings(db); allowed=set(allsettings)
    if not obj or not set(obj)<=allowed: raise BadRequest("Configuração desconhecida.")
    for k,v in obj.items():
        if k=="name": v=str_field(obj,k,1,60)
        elif k=="language": v=lang_field(v)
        elif k in ("fr_level","en_level"):
            if v not in LEVELS: raise BadRequest("Nível inválido.")
        elif k=="goal": v=integer(v,5,180,k)
        elif k=="speech_rate":
            if type(v) not in (int,float) or not .5<=v<=1.5: raise BadRequest("Velocidade inválida.")
        db.execute("UPDATE settings SET value=? WHERE key=?",(json.dumps(v,ensure_ascii=False),k))
    return settings(db)
def load_lesson(db,id,active=True):
    r=db.execute("SELECT * FROM lessons WHERE id=?",(id,)).fetchone()
    if r is None or (active and not r["active"]): raise NotFound("Lição não encontrada.")
    l=json.loads(r["data"]);l["active"]=bool(r["active"])
    return l
def catalog(db,language=None,level=None,admin=False):
    clauses=[];args=[]
    if not admin: clauses.append("l.active=1")
    if language: clauses.append("l.language=?");args.append(lang_field(language))
    if level:
        if level not in LEVELS: raise BadRequest("Nível desconhecido.")
        clauses.append("l.level=?");args.append(level)
    q="SELECT l.*, c.created AS completed FROM lessons l LEFT JOIN completions c ON c.lesson=l.id"
    if clauses:q+=" WHERE "+" AND ".join(clauses)
    q+=" ORDER BY l.language,l.level,l.id"
    out=[]
    for r in db.execute(q,args):
        l=json.loads(r["data"])
        out.append({k:l[k] for k in ("id","language","level","title","theme","time_goal")} | {"active":bool(r["active"]),"completed":r["completed"] is not None,"word_count":len(l["words"])})
    return out
def detail(l):
    # The correct choice is returned for local client operation. The server
    # still grades all submissions from the authoritative lesson.
    # Rotate correct distractors deterministically per lesson.
    answers=l["answers"][:]
    idx=sum(map(ord,l["id"]))%len(answers)
    correct=answers[l["correct"]]
    answers.remove(correct);answers.insert(idx,correct)
    x=dict(l);x["answers"]=answers;x["correct"]=idx
    return x
def grade(db,obj):
    l=load_lesson(db,str_field(obj,"lesson",1,64))
    mode=str_field(obj,"mode",1,24)
    if mode not in ("listen","read","build","write","dictation","dialogue","shadow"):raise BadRequest("Modo não disponível.")
    answer=str_field(obj,"answer",0,1500);elapsed=seconds_field(obj.get("seconds",0))
    if mode=="shadow":
        # The learner's own self-assessment, not speech recognition or
        # pronunciation scoring. Persist as practice only.
        if answer not in ("pratiquei","repetir"): raise BadRequest("Autoavaliação inválida.")
        correct=answer=="pratiquei";expected="Autoavaliação";feedback="Prática registrada. O áudio da sua fala não foi avaliado."
    elif mode in ("listen","read"):
        expected=l["answers"][l["correct"]]
        correct=text_norm(answer)==text_norm(expected)
        feedback="Compreensão correta." if correct else "Escute ou releia o trecho e procure a ideia principal."
    else:
        choices=[l["reply"]] if mode=="dialogue" else [l["target"]]+l.get("alternatives",[])
        # Dictation checks the exact spoken model rather than equivalent meanings.
        if mode=="dictation": choices=[l["target"]]
        expected=choices[0]
        correct=text_norm(answer) in {text_norm(x) for x in choices}
        feedback=("Resposta reconhecida." if correct else "Esta resposta não corresponde aos modelos aceitos. Outras formas podem estar corretas; compare com a frase sugerida.")
    db.execute("INSERT INTO attempts(lesson,language,mode,answer,correct,seconds,created) VALUES(?,?,?,?,?,?,?)",(l["id"],l["language"],mode,answer,int(correct),elapsed,now()))
    return dict(correct=correct,expected=expected,feedback=feedback,seconds=elapsed,time_goal=l["time_goal"],within_goal=elapsed>0 and elapsed<=l["time_goal"],self_assessed=mode=="shadow")
def complete(db,obj):
    l=load_lesson(db,str_field(obj,"lesson",1,64))
    # At least one comprehension and one explicit production attempt.
    # Completion marks practice, not mastery.
    modes={r[0] for r in db.execute("SELECT DISTINCT mode FROM attempts WHERE lesson=?",(l["id"],))}
    if not modes.intersection(("read","listen")) or not modes.intersection(("build","write","dictation","dialogue")):
        raise BadRequest("Conclua pelo menos uma atividade de compreensão e uma de produção.")
    db.execute("INSERT OR IGNORE INTO completions(lesson,language,created) VALUES(?,?,?)",(l["id"],l["language"],now()))
    return {"completed":True}
def save_word(db,obj):
    l=load_lesson(db,str_field(obj,"lesson",1,64))
    word=str_field(obj,"word",1,250)
    match=next((w for w in l["words"] if w["word"]==word),None)
    if match is None:raise BadRequest("A palavra não faz parte do vocabulário desta lição.")
    db.execute("INSERT OR IGNORE INTO words(language,word,meaning,lesson,created,due) VALUES(?,?,?,?,?,?)",(l["language"],word,match["meaning"],l["id"],now(),now()))
    return dict(db.execute("SELECT * FROM words WHERE language=? AND word=?",(l["language"],word)).fetchone())
def vocab(db,language=None,due=False):
    q="SELECT * FROM words";clauses=[];args=[]
    if language:clauses.append("language=?");args.append(lang_field(language))
    if due:clauses.append("due<=?");args.append(now())
    if clauses:q+=" WHERE "+" AND ".join(clauses)
    q+=" ORDER BY due,word"
    return [dict(r)|{"is_due":r["due"]<=now()} for r in db.execute(q,args)]
def review(db,obj):
    id=integer(obj.get("id"),1,10**9,"id")
    rating=obj.get("rating")
    if rating not in ("again","hard","good","easy"):raise BadRequest("Avaliação inválida.")
    row=db.execute("SELECT * FROM words WHERE id=?",(id,)).fetchone()
    if not row:raise NotFound("Palavra não encontrada.")
    # Local, transparent heuristic. Not SM-2 or FSRS.
    streak=row["streak"]
    interval=row["interval_days"]
    if rating=="again": interval=10/1440;streak=0
    elif rating=="hard": interval=max(1,interval*1.2);streak=max(0,streak-1)
    elif rating=="good": interval=max(1,interval*2.2 if streak else 1);streak+=1
    else: interval=max(3,interval*3 if streak else 3);streak+=1
    interval=min(interval,120);due=now()+round(interval*86400)
    db.execute("UPDATE words SET due=?, streak=?,interval_days=?,last_review=? WHERE id=?",(due,streak,interval,now(),id))
    db.execute("INSERT INTO reviews(word_id,rating,created) VALUES(?,?,?)",(id,rating,now()))
    return dict(db.execute("SELECT * FROM words WHERE id=?",(id,)).fetchone())
def summary(db,language=None):
    cond=" WHERE language=?" if language else "";args=[lang_field(language)] if language else []
    a=db.execute("SELECT count(*) AS count,coalesce(sum(correct),0) AS correct,coalesce(sum(seconds),0) AS seconds FROM attempts"+cond,args).fetchone()
    past=now()-7*86400;today=day_start()
    today_sql=" AND created>=?" if language else " WHERE created>=?"
    # Mode shadow uses self-assessment and is not counted in objective accuracy.
    obj=db.execute("SELECT count(*) AS count,coalesce(sum(correct),0) AS correct FROM attempts"+cond+(" AND " if language else " WHERE ")+"mode!='shadow'",args).fetchone()
    today_seconds=db.execute("SELECT coalesce(sum(seconds),0) FROM attempts"+cond+today_sql,args+[today]).fetchone()[0]
    completed=db.execute("SELECT count(*) FROM completions"+cond,args).fetchone()[0]
    words=vocab(db,language)
    levels=[]
    for lvl in LEVELS:
        items=catalog(db,language,lvl)
        levels.append({"level":lvl,"label":LEVEL_LABELS[lvl],"total":len(items),"completed":sum(x["completed"] for x in items)})
    timeline=[]
    for i in reversed(range(7)):
        d=today-i*86400
        r=db.execute("SELECT coalesce(sum(seconds),0),count(*) FROM attempts"+cond+(" AND " if language else " WHERE ")+"created>=? AND created<?",args+[d,d+86400]).fetchone()
        timeline.append({"date":datetime.fromtimestamp(d).strftime("%Y-%m-%d"),"seconds":r[0],"attempts":r[1]})
    speeds=[]
    for mode in ("listen","read","build","write","dictation","dialogue"):
        r=db.execute("SELECT count(*),avg(seconds) FROM attempts"+cond+(" AND " if language else " WHERE ")+"mode=? AND correct=1",args+[mode]).fetchone()
        speeds.append({"mode":mode,"correct":r[0],"average_seconds":round(r[1],1) if r[1] is not None else None})
    return dict(attempts=a["count"],accuracy=round(100*obj["correct"]/obj["count"]) if obj["count"] else None,objective_attempts=obj["count"],
        minutes=round(a["seconds"]/60,1),today_minutes=round(today_seconds/60,1),lessons_completed=completed,words=len(words),due=sum(w["is_due"] for w in words),levels=levels,week=timeline,speed=speeds)
def validate_lesson(obj):
    l={k:str_field(obj,k,1,5000 if k in ("passage","translation") else 500) for k in ("id","language","level","title","theme","passage","translation","question","prompt","target","dialogue","reply")}
    if not re.fullmatch(r"(fr|en)-[a-z0-9-]{2,60}",l["id"]) or not l["id"].startswith(l["language"]+"-"):raise BadRequest("ID inválido. Ex.: fr-a1-custom.")
    lang_field(l["language"])
    if l["level"] not in LEVELS:raise BadRequest("Nível inválido.")
    answers=obj.get("answers")
    if not isinstance(answers,list) or len(answers)!=3 or not all(isinstance(a,str) and 1<=len(a.strip())<=800 for a in answers) or len(set(map(text_norm,answers)))!=3:raise BadRequest("São necessárias três respostas diferentes.")
    l["answers"]=answers;l["correct"]=integer(obj.get("correct"),0,2,"correct")
    alts=obj.get("alternatives",[])
    if not isinstance(alts,list) or len(alts)>12 or any(not isinstance(x,str) or not 1<=len(x)<=800 for x in alts):raise BadRequest("Alternativas inválidas.")
    l["alternatives"]=alts;words=obj.get("words")
    if not isinstance(words,list) or not 1<=len(words)<=30 or not all(isinstance(w,dict) for w in words):raise BadRequest("Vocabulário deve conter 1–30 palavras.")
    l["words"]=[{"word":str_field(w,"word",1,250),"meaning":str_field(w,"meaning",1,250)} for w in words]
    l["time_goal"]=integer(obj.get("time_goal"),5,180,"time_goal")
    return l
def export_pack(db,language=None):
    if language:lang_field(language)
    sql="SELECT data FROM lessons"+(" WHERE language=?" if language else "")+" ORDER BY id"
    return {"format":"lexico-lessons-v1","lessons":[json.loads(r[0]) for r in db.execute(sql,(language,) if language else ())]}
def import_pack(db,obj):
    if obj.get("format")!="lexico-lessons-v1":raise BadRequest("Formato de pacote não reconhecido.")
    items=obj.get("lessons")
    if not isinstance(items,list) or not 1<=len(items)<=120 or not all(isinstance(x,dict) for x in items):raise BadRequest("O pacote precisa conter entre 1 e 120 lições.")
    db.execute("BEGIN IMMEDIATE")
    validated=[validate_lesson(x) for x in items]
    ids=[l["id"] for l in validated]
    if len(set(ids))!=len(ids):raise BadRequest("IDs repetidos no pacote.")
    collisions=[id for id in ids if db.execute("SELECT 1 FROM lessons WHERE id=?",(id,)).fetchone()]
    if collisions:raise BadRequest("IDs já existentes; renomeie antes da importação: "+", ".join(collisions[:8]))
    for l in validated:
        db.execute("INSERT INTO lessons(id,language,level,data,active) VALUES(?,?,?,?,1)",(l["id"],l["language"],l["level"],json.dumps(l,ensure_ascii=False)))
    return {"imported":len(validated),"ids":ids}
def add_custom_word(db,obj):
    lang=lang_field(obj.get("language"));word=str_field(obj,"word",1,250);meaning=str_field(obj,"meaning",1,250)
    db.execute("INSERT OR IGNORE INTO words(language,word,meaning,lesson,created,due) VALUES(?,?,?,NULL,?,?)",(lang,word,meaning,now(),now()))
    return dict(db.execute("SELECT * FROM words WHERE language=? AND word=?",(lang,word)).fetchone())
class Handler(BaseHTTPRequestHandler):
    server_version="LexicoLocal/0.4"
    def end_headers(self):
        self.send_header("X-Content-Type-Options","nosniff")
        self.send_header("X-Frame-Options","DENY")
        self.send_header("Referrer-Policy","no-referrer")
        self.send_header("Cache-Control","no-store")
        super().end_headers()
    def log_message(self,fmt,*args):
        # Never log user responses or auth data; only normal request line/status.
        super().log_message(fmt,*args)
    def json(self,obj,status=200):
        body=json.dumps(obj,ensure_ascii=False,allow_nan=False).encode()
        self.send_response(status);self.send_header("Content-Type","application/json; charset=utf-8");self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body)
    def permitted(self):
        host=self.headers.get("Host","").lower()
        if host not in (f"127.0.0.1:{self.server.server_port}",f"localhost:{self.server.server_port}"):
            raise BadRequest("Servidor local. Use 127.0.0.1 ou localhost.")
        origin=self.headers.get("Origin")
        if origin and origin not in ("http://"+host,):
            raise BadRequest("Origem externa não autorizada.")
    def body(self):
        if self.headers.get_content_type()!="application/json":raise BadRequest("Envie application/json.")
        try: length=int(self.headers.get("Content-Length","0"))
        except ValueError:raise BadRequest("Tamanho inválido.")
        if not 1<=length<=MAX_BODY:raise BadRequest("Corpo vazio ou grande demais.")
        try: v=json.loads(self.rfile.read(length))
        except (ValueError,UnicodeError):raise BadRequest("JSON inválido.")
        if not isinstance(v,dict):raise BadRequest("Esperado objeto JSON.")
        return v
    def static(self,p):
        # Only serve dedicated frontend directory, never data or source.
        if p in ("/","/admin","/mobile"):
            self.send_response(302);self.send_header("Location","/mobile/" if p=="/mobile" else "/admin/");self.send_header("Content-Length","0");self.end_headers();return
        elif p.endswith("/"):p+="index.html"
        parts=p.lstrip("/").split("/",1)
        if len(parts)!=2 or parts[0] not in ("admin","mobile"):raise NotFound("Página não encontrada.")
        root=(WEB / ("admin" if parts[0]=="admin" else "study")).resolve()
        f=(root / parts[1]).resolve()
        if not f.is_relative_to(root) or not f.is_file():raise NotFound("Página não encontrada.")
        raw=f.read_bytes();self.send_response(200)
        self.send_header("Content-Type",mimetypes.guess_type(f.name)[0] or "application/octet-stream")
        self.send_header("Content-Length",str(len(raw)));self.end_headers();self.wfile.write(raw)
    def media_upload(self,db,id):
        ctype=self.headers.get_content_type()
        if not (ctype.startswith("audio/") or ctype=="application/octet-stream"):raise BadRequest("Envie um arquivo de áudio local.")
        try:size=int(self.headers.get("Content-Length","0"))
        except ValueError:raise BadRequest("Tamanho inválido.")
        if not 16<=size<=immersion.MAX_AUDIO:raise BadRequest("Limite: 24 MiB por arquivo.")
        self.connection.settimeout(30)
        raw=self.rfile.read(size)
        if len(raw)!=size:raise BadRequest("Arquivo incompleto.")
        result=immersion.attach(db,id,raw);db.commit()
        return self.json(result,201)
    def media(self,db,id,head=False):
        immersion.get_doc(db,id)
        row=db.execute("SELECT mime,length(data) FROM immersion_audio WHERE document=?",(id,)).fetchone()
        if not row:raise NotFound("Áudio não anexado.")
        mime,size=row
        span=immersion.media_range(self.headers.get("Range"),size)
        if span is None:
            self.send_response(416);self.send_header("Content-Range",f"bytes */{size}");self.send_header("Content-Length","0");self.end_headers();return
        start,end,partial=span
        self.send_response(206 if partial else 200)
        self.send_header("Content-Type",mime);self.send_header("Accept-Ranges","bytes")
        self.send_header("Content-Length",str(end-start+1))
        if partial:self.send_header("Content-Range",f"bytes {start}-{end}/{size}")
        self.end_headers()
        if not head:
            # Slice in bounded chunks instead of materializing an entire media library.
            for pos in range(start,end+1,64*1024):
                n=min(64*1024,end-pos+1)
                chunk=db.execute("SELECT substr(data,?,?) FROM immersion_audio WHERE document=?",(pos+1,n,id)).fetchone()[0]
                self.wfile.write(chunk)
    def route(self,method):
        self.permitted()
        url=urlsplit(self.path);p=unquote(url.path);params=parse_qs(url.query)
        q=lambda k:params.get(k,[None])[0]
        if not p.startswith("/api/"):
            if method!="GET":raise NotFound("Rota não encontrada.")
            return self.static(p)
        with transaction(self.server.db_path) as db:
            if method=="POST" and p=="/api/speech/transcribe":
                if self.headers.get_content_type() not in ("audio/wav","audio/x-wav","application/octet-stream"):raise BadRequest("Envie WAV PCM.")
                try:n=int(self.headers.get("Content-Length","0"))
                except ValueError:raise BadRequest("Tamanho inválido.")
                if not 44<=n<=speech.MAX_WAV:raise BadRequest("Gravação fora do limite.")
                self.connection.settimeout(30);raw=self.rfile.read(n)
                if len(raw)!=n:raise BadRequest("Gravação incompleta.")
                return self.json(speech.transcribe(raw,q("language")))
            if p.startswith("/api/immersion/audio/"):
                id=p.split("/")[-1]
                if method in ("GET","HEAD"):return self.media(db,id,method=="HEAD")
                if method=="POST":return self.media_upload(db,id)
            if method=="GET":
                if p=="/api/health":return self.json({"ok":True,"version":"0.5","local":True,"schema":5})
                if p=="/api/immersion":return self.json(immersion.list_docs(db,q("language"),q("admin")=="1"))
                if p=="/api/immersion/lookup":return self.json(immersion.lookup(db,q("language"),q("word"),text_norm))
                if p.startswith("/api/immersion/"):return self.json(immersion.detail(db,p.split("/")[-1],q("admin")=="1"))
                if p=="/api/speech/status":return self.json(speech.status())
                if p=="/api/tutor/status":return self.json({"llm":tutor.status(),"stt":speech.status(),"tts":tts.status()})
                if p=="/api/tutor":return self.json(tutor.catalog(db,q("language")))
                if p=="/api/tutor/stats":return self.json(tutor.stats(db,q("language")))
                if p.startswith("/api/tutor/session/"):return self.json(tutor.get(db,p.split("/")[-1]))
                if p=="/api/decks":return self.json(decks.overview(db,q("language")))
                if p=="/api/deck/queue":return self.json(decks.queue(db,q("language"),q("level")))
                if p=="/api/session":return self.json({"session":sessions.active(db,q("language"))})
                if p=="/api/grammar":return self.json(learning.grammar(db,q("language"),q("level")))
                if p=="/api/diagnostic":return self.json(learning.diagnostic(q("language")))
                if p=="/api/diagnostic/latest":return self.json({"report":learning.latest_diagnostic(db,q("language"))})
                if p=="/api/conversations":return self.json(learning.conversations(db,q("language")))
                if p.startswith("/api/conversation/"):return self.json(learning.conversation(p.split("/")[-1]))
                if p=="/api/errors":return self.json(learning.error_notebook(db,q("language")))
                if p=="/api/skills":return self.json(learning.skills(db,q("language")))
                if p=="/api/plan":
                    lang=lang_field(q("language"));return self.json(learning.plan(db,lang,q("level") or settings(db)[lang+"_level"]))
                if p=="/api/settings":return self.json(settings(db))
                if p=="/api/catalog":return self.json(catalog(db,q("language"),q("level"),q("admin")=="1"))
                if p=="/api/admin/export":return self.json(export_pack(db,q("language")))
                if p.startswith("/api/lesson/"):return self.json(detail(load_lesson(db,p.split("/")[-1],q("admin")!="1")))
                if p=="/api/summary":return self.json(summary(db,q("language")))
                if p=="/api/words":return self.json(vocab(db,q("language"),q("due")=="1"))
                if p=="/api/backup":
                    # Consistent SQLite snapshot, including WAL changes.
                    with tempfile.TemporaryDirectory() as d:
                        out=Path(d)/"lexico.sqlite3"
                        dest=sqlite3.connect(out)
                        try: db.backup(dest)
                        finally: dest.close()
                        size=out.stat().st_size
                        self.send_response(200);self.send_header("Content-Type","application/octet-stream");self.send_header("Content-Disposition",'attachment; filename="lexico.sqlite3"');self.send_header("Content-Length",str(size));self.end_headers()
                        with out.open("rb") as stream:shutil.copyfileobj(stream,self.wfile,64*1024)
                        return
                raise NotFound("Rota não encontrada.")
            if method=="POST":
                obj=self.body();status=200
                if p=="/api/tutor/tts":
                    audio=tts.synthesize(obj)
                    self.send_response(200);self.send_header("Content-Type","audio/wav");self.send_header("Content-Length",str(len(audio)));self.end_headers();self.wfile.write(audio);return
                if p=="/api/tutor/start":result=tutor.start(db,obj);status=201
                elif p=="/api/tutor/answer":result=tutor.answer(db,obj,text_norm)
                elif p=="/api/tutor/finish":result=tutor.finish(db,obj)
                elif p=="/api/settings":result=update_settings(db,obj)
                elif p=="/api/immersion":result=immersion.create(db,obj);status=201
                elif p=="/api/immersion/state":result=immersion.state_change(db,obj)
                elif p=="/api/immersion/archive":result=immersion.archive(db,obj)
                elif p=="/api/deck/review":result=decks.review(db,obj);status=201
                elif p=="/api/session/start":
                    lang=lang_field(obj.get("language"));result=sessions.start(db,lang,obj.get("level") or settings(db)[lang+"_level"]);status=201
                elif p=="/api/grammar/answer":result=learning.grammar_answer(db,obj);status=201
                elif p=="/api/diagnostic":result=learning.diagnostic_grade(db,obj);status=201
                elif p=="/api/conversation/answer":result=learning.conversation_answer(db,obj,text_norm);status=201
                elif p=="/api/attempt":result=grade(db,obj);status=201
                elif p=="/api/complete":result=complete(db,obj)
                elif p=="/api/words":result=save_word(db,obj);status=201
                elif p=="/api/words/custom":result=add_custom_word(db,obj);status=201
                elif p=="/api/admin/import":result=import_pack(db,obj);status=201
                elif p=="/api/review":result=review(db,obj)
                elif p=="/api/admin/lesson":
                    l=validate_lesson(obj);existing=db.execute("SELECT language,level FROM lessons WHERE id=?",(l["id"],)).fetchone()
                    if existing and existing["language"]!=l["language"]:raise BadRequest("Idioma não pode ser alterado.")
                    db.execute("INSERT INTO lessons(id,language,level,data,active) VALUES(?,?,?,?,1) ON CONFLICT(id) DO UPDATE SET level=excluded.level,data=excluded.data",(l["id"],l["language"],l["level"],json.dumps(l,ensure_ascii=False)))
                    result={"id":l["id"],"saved":True};status=201
                elif p=="/api/admin/active":
                    id=str_field(obj,"id",1,64);active=obj.get("active")
                    if type(active) is not bool:raise BadRequest("Estado inválido.")
                    load_lesson(db,id,False);db.execute("UPDATE lessons SET active=? WHERE id=?",(int(active),id));result={"id":id,"active":active}
                else:raise NotFound("Rota não encontrada.")
                db.commit()
                return self.json(result,status)
            raise NotFound("Método não disponível.")
    def run_route(self,method):
        try:self.route(method)
        except (BadRequest,learning.Invalid) as e:self.json({"error":str(e)},400)
        except NotFound as e:self.json({"error":str(e)},404)
        except (BrokenPipeError,ConnectionResetError):pass
        except Exception as e:
            print("Erro interno:",type(e).__name__,flush=True)
            self.json({"error":"Erro interno no servidor local."},500)
    def do_GET(self):self.run_route("GET")
    def do_POST(self):self.run_route("POST")
    def do_HEAD(self):self.run_route("HEAD")
class LocalServer(ThreadingHTTPServer):
    daemon_threads=True
    allow_reuse_address=True
    def __init__(self,port,db_path):
        self.db_path=Path(db_path);seed(self.db_path);super().__init__(("127.0.0.1",port),Handler)
def main():
    parser=argparse.ArgumentParser(description="Léxico local")
    parser.add_argument("--port",type=int,default=8765);parser.add_argument("--db",type=Path,default=DEFAULT_DB)
    args=parser.parse_args();server=LocalServer(args.port,args.db)
    print(f"Painel: http://127.0.0.1:{server.server_port}/\nCliente de teste: http://127.0.0.1:{server.server_port}/mobile/\nBanco: {server.db_path}",flush=True)
    try:server.serve_forever()
    except KeyboardInterrupt:pass
    finally:server.server_close()
if __name__=="__main__":main()
