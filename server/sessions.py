"""One persistent daily plan per language. Completion requires new local events.
This records practice, not correctness or proficiency.
"""
import json
import time
from datetime import date
from . import learning, immersion, decks

SCHEMA="""
CREATE TABLE IF NOT EXISTS daily_sessions (
 id INTEGER PRIMARY KEY, language TEXT NOT NULL, day TEXT NOT NULL,
 level TEXT NOT NULL, tasks TEXT NOT NULL, baseline TEXT NOT NULL, created INTEGER NOT NULL,
 UNIQUE(language,day)
);
"""
TABLES=("attempts","grammar_attempts","reviews","immersion_events","deck_reviews")

def active(db,lang):
    learning.require_lang(lang)
    row=db.execute("SELECT * FROM daily_sessions WHERE language=? AND day=?",(lang,date.today().isoformat())).fetchone()
    if row is None:return None
    base=json.loads(row["baseline"]);tasks=json.loads(row["tasks"])
    result=[]
    for i,t in enumerate(tasks):
        kind=t["kind"]
        unavailable=False
        if kind=="lesson":
            done=db.execute("SELECT 1 FROM attempts WHERE id>? AND lesson=? AND mode=?",(base["attempts"],t["lesson"],t["mode"])).fetchone() is not None
            lesson=db.execute("SELECT active FROM lessons WHERE id=?",(t["lesson"],)).fetchone()
            unavailable=not lesson or not lesson[0]
        elif kind=="grammar":
            done=db.execute("SELECT 1 FROM grammar_attempts WHERE id>? AND topic=?",(base["grammar_attempts"],t["id"])).fetchone() is not None
        elif kind=="review":
            done=db.execute("SELECT 1 FROM reviews r JOIN words w ON w.id=r.word_id WHERE r.id>? AND w.language=?",(base["reviews"],lang)).fetchone() is not None
        elif kind=="deck":
            done=db.execute("SELECT 1 FROM deck_reviews WHERE id>? AND language=? AND level=?",(base.get("deck_reviews",0),lang,t["level"])).fetchone() is not None
        elif kind=="immersion":
            done=db.execute("SELECT 1 FROM immersion_events WHERE id>? AND document=? AND kind='complete'",(base["immersion_events"],t["id"])).fetchone() is not None
            doc=db.execute("SELECT active FROM immersion_documents WHERE id=?",(t["id"],)).fetchone()
            unavailable=not doc or not doc[0]
        else:done=False;unavailable=True
        result.append(t|{"index":i,"done":done,"unavailable":unavailable})
    available=[t for t in result if not t["unavailable"]]
    return {"id":row["id"],"day":row["day"],"level":row["level"],"language":lang,
            "tasks":result,"completed":sum(t["done"] for t in available),"total":len(available),
            "note":"A sessão conta atividades registradas depois de começar, inclusive tentativas incorretas. Não certifica domínio."}

def start(db,lang,level):
    learning.require_lang(lang)
    db.execute("BEGIN IMMEDIATE")
    existing=active(db,lang)
    if existing:return existing
    p=learning.plan(db,lang,level)
    tasks=p["tasks"][:]
    document=next((x for x in immersion.list_docs(db,lang) if x["completed"]<x["segments_count"]),None)
    if document:tasks.insert(1,{"kind":"immersion","id":document["id"],"title":"Imersão pessoal","detail":document["title"],"minutes":5})
    q=decks.queue(db,lang,level)
    if q["cards"]:tasks.insert(0,{"kind":"deck","level":level,"title":"Baralho de recuperação","detail":"Cartões novos e revisões","minutes":5})
    # A remediation item may match the suggested listening/production item.
    unique=[];seen=set()
    for t in tasks:
        key=(t["kind"],t.get("id"),t.get("lesson"),t.get("mode"))
        if key not in seen:unique.append(t);seen.add(key)
    base={table:db.execute(f"SELECT coalesce(max(id),0) FROM {table}").fetchone()[0] for table in TABLES}
    db.execute("INSERT INTO daily_sessions(language,day,level,tasks,baseline,created) VALUES(?,?,?,?,?,?)",(lang,date.today().isoformat(),level,json.dumps(unique,ensure_ascii=False),json.dumps(base),int(time.time())))
    return active(db,lang)
