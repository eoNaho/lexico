"""Deterministic flashcards derived from local, authored learning material.
This is an original spaced repetition implementation, not an Anki clone or FSRS.
"""
import datetime
import hashlib
import json
import re
import time
from .curriculum import LEVELS
from .learning import TOPICS, Invalid, require_lang, CONVERSATIONS, question

SCHEMA="""
CREATE TABLE IF NOT EXISTS deck_progress (
 card TEXT PRIMARY KEY, language TEXT NOT NULL, level TEXT NOT NULL,
 due INTEGER NOT NULL, interval_days REAL NOT NULL, streak INTEGER NOT NULL,
 created INTEGER NOT NULL, last_review INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS deck_reviews (
 id INTEGER PRIMARY KEY, card TEXT NOT NULL, language TEXT NOT NULL,
 level TEXT NOT NULL, rating TEXT NOT NULL, created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS deck_reviews_language ON deck_reviews(language,id);
CREATE INDEX IF NOT EXISTS deck_progress_due ON deck_progress(language,level,due);
"""
NEW_DAILY=10
def now():return int(time.time())
def day_start():return int(datetime.datetime.combine(datetime.date.today(),datetime.time()).timestamp())
def make(lang,level,source,kind,front,back,speak="",context=""):
    raw=json.dumps([lang,level,source,kind,front,back,speak,context],ensure_ascii=False)
    return {"id":hashlib.sha256(raw.encode()).hexdigest()[:32],"language":lang,"level":level,"kind":kind,
            "front":front,"back":back,"speak":speak,"context":context,"source":source}

def all_cards(db,lang,level=None):
    require_lang(lang)
    if level is not None and level not in LEVELS:raise Invalid("Nível inválido.")
    out=[]
    for r in db.execute("SELECT data FROM lessons WHERE language=? AND active=1 ORDER BY level,id",(lang,)):
        l=json.loads(r[0]);lv=l["level"];src=l["title"]
        if level and lv!=level:continue
        for w in l["words"]:
            word,meaning=w["word"],w["meaning"]
            out.extend([make(lang,lv,src,"recognition",word,meaning,word),make(lang,lv,src,"production",meaning,word,word),make(lang,lv,src,"listening","Escute e recupere o significado",meaning+" · "+word,word)])
        out.append(make(lang,lv,src,"sentence",l["prompt"],l["target"],l["target"]))
        tokens=list(re.finditer(r"[^\W\d_]+(?:[’'][^\W\d_]+)*",l["target"],re.UNICODE))
        eligible=[m for m in tokens if len(m.group())>=4]
        if eligible:
            m=eligible[-1]
            out.append(make(lang,lv,src,"cloze",l["target"][:m.start()]+"____"+l["target"][m.end():],m.group(),l["target"],l["prompt"]))
        out.append(make(lang,lv,src,"comprehension",l["question"],l["answers"][l["correct"]],l["passage"],l["passage"]))
    for t in TOPICS.values():
        if t["language"]==lang and (level is None or t["level"]==level):
            q,expected=question(t,"practice")
            out.append(make(lang,t["level"],t["title"],"grammar",q["prompt"],expected,"",t["explanation"]))
    for s in CONVERSATIONS.values():
        if s["language"]==lang and (level is None or s["level"]==level):
            for prompt,goal,models in s["turns"]:
                out.append(make(lang,s["level"],s["title"],"dialogue",goal,models[0],models[0],prompt))
    # Duplicate content/IDs are deliberately merged.
    return list({c["id"]:c for c in out}.values())
def progress(db,lang):
    return {r["card"]:r for r in db.execute("SELECT * FROM deck_progress WHERE language=?",(lang,))}
def overview(db,lang):
    records=progress(db,lang);out=[]
    for lv in LEVELS:
        cards=all_cards(db,lang,lv)
        out.append({"level":lv,"total":len(cards),"new":sum(c["id"] not in records for c in cards),"due":sum(c["id"] in records and records[c["id"]]["due"]<=now() for c in cards)})
    return out
def queue(db,lang,level):
    cards=all_cards(db,lang,level);records=progress(db,lang)
    due=sorted([c for c in cards if c["id"] in records and records[c["id"]]["due"]<=now()],key=lambda c:records[c["id"]]["due"])
    today_new=db.execute("SELECT count(*) FROM deck_progress WHERE language=? AND created>=?",(lang,day_start())).fetchone()[0]
    new=[c for c in cards if c["id"] not in records]
    # Interleave types and lessons to avoid presenting an entire vocabulary list in order.
    new.sort(key=lambda c:(c["kind"],c["id"]))
    ordered=[]
    buckets={}
    for c in new:buckets.setdefault(c["kind"],[]).append(c)
    while buckets:
        for k in list(buckets):
            ordered.append(buckets[k].pop(0))
            if not buckets[k]:del buckets[k]
    allowed=max(0,NEW_DAILY-today_new)
    return {"cards":(due[:30]+ordered[:allowed])[:30],"due":len(due),"new":len(new),"new_remaining_today":allowed,"new_daily_limit":NEW_DAILY}

def review(db,obj):
    lang=require_lang(obj.get("language"));level=obj.get("level")
    if level not in LEVELS:raise Invalid("Nível inválido.")
    id=obj.get("id");rating=obj.get("rating")
    if rating not in ("again","hard","good","easy"):raise Invalid("Avaliação inválida.")
    card=next((x for x in all_cards(db,lang,level) if x["id"]==id),None)
    if card is None:raise Invalid("Cartão não encontrado no baralho.")
    db.execute("BEGIN IMMEDIATE")
    row=db.execute("SELECT * FROM deck_progress WHERE card=?",(id,)).fetchone()
    if row and row["due"]>now():raise Invalid("Este cartão já foi revisado. Atualize o baralho.")
    if row is None:
        count=db.execute("SELECT count(*) FROM deck_progress WHERE language=? AND created>=?",(lang,day_start())).fetchone()[0]
        if count>=NEW_DAILY:raise Invalid("Limite de cartões novos de hoje atingido.")
    interval=row["interval_days"] if row else 0.0
    streak=row["streak"] if row else 0
    if rating=="again":interval=10/1440;streak=0
    elif rating=="hard":interval=max(1,interval*1.2);streak=max(0,streak-1)
    elif rating=="good":interval=max(1,interval*2.2 if streak else 1);streak+=1
    else:interval=max(3,interval*3 if streak else 3);streak+=1
    interval=min(interval,120);due=now()+round(interval*86400)
    db.execute("""INSERT INTO deck_progress(card,language,level,due,interval_days,streak,created,last_review)
               VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(card) DO UPDATE SET due=excluded.due,interval_days=excluded.interval_days,streak=excluded.streak,last_review=excluded.last_review""",
               (id,lang,level,due,interval,streak,now(),now()))
    db.execute("INSERT INTO deck_reviews(card,language,level,rating,created) VALUES(?,?,?,?,?)",(id,lang,level,rating,now()))
    return {"id":id,"due":due,"interval_days":interval,"rating":rating}
