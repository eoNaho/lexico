"""Pedagogical services. No external network calls; pure content and SQLite."""
import hashlib
import json
import time
from datetime import datetime
from .content.grammar import ROWS
from .curriculum import LEVELS

SCHEMA = """
CREATE TABLE IF NOT EXISTS grammar_attempts (
    id INTEGER PRIMARY KEY, topic TEXT NOT NULL, language TEXT NOT NULL,
    answer TEXT NOT NULL, correct INTEGER NOT NULL, created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS grammar_attempts_topic ON grammar_attempts(topic,created);
CREATE TABLE IF NOT EXISTS diagnostics (
    id INTEGER PRIMARY KEY, language TEXT NOT NULL, report TEXT NOT NULL,
    created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS diagnostics_language ON diagnostics(language,id);
"""
class Invalid(ValueError):
    """An invalid pedagogical request."""

def require_lang(lang):
    if lang not in ("en", "fr"):
        raise Invalid("Idioma inválido.")
    return lang

def topics():
    for lang, level, slug, title, explanation, examples, practice, diagnostic in ROWS:
        yield dict(id=f"{lang}-{level.lower()}-{slug}", language=lang, level=level,
                   title=title, explanation=explanation, examples=examples,
                   practice=practice, diagnostic=diagnostic)
TOPICS={t["id"]:t for t in topics()}

def question(t, kind):
    prompt, options = t[kind]
    correct=options[0]
    # Reproducible, varied option order, without returning the answer.
    ranked=sorted(options,key=lambda opt:hashlib.sha256(f"{t['id']}:{kind}:{opt}".encode()).digest())
    return {"id":t["id"],"level":t["level"],"prompt":prompt,"options":ranked},correct

def grammar(db,lang,level=None):
    require_lang(lang)
    if level is not None and level not in LEVELS:
        raise Invalid("Nível inválido.")
    results=[]
    for t in TOPICS.values():
        if t["language"]!=lang or (level and t["level"]!=level): continue
        row=db.execute("SELECT correct FROM grammar_attempts WHERE topic=? ORDER BY id DESC LIMIT 1",(t["id"],)).fetchone()
        q,_=question(t,"practice")
        results.append({k:t[k] for k in ("id","level","title","explanation","examples")}|{"question":q,"status":"new" if row is None else ("correct" if row[0] else "review")})
    return results

def grammar_answer(db,obj):
    t=TOPICS.get(obj.get("id")) if isinstance(obj.get("id"),str) else None
    if t is None: raise Invalid("Tópico desconhecido.")
    q,expected=question(t,"practice")
    answer=obj.get("answer")
    if answer not in q["options"]:raise Invalid("Resposta inválida.")
    correct=answer==expected
    db.execute("INSERT INTO grammar_attempts(topic,language,answer,correct,created) VALUES(?,?,?,?,?)",(t["id"],t["language"],answer,int(correct),int(time.time())))
    return {"correct":correct,"expected":expected,"explanation":t["explanation"]}

def diagnostic(lang):
    require_lang(lang)
    return {"language":lang,"questions":[question(t,"diagnostic")[0] for t in TOPICS.values() if t["language"]==lang],"note":"Triagem inicial de estruturas gramaticais e registro; não mede compreensão oral ou fluência CEFR."}

def diagnostic_grade(db,obj):
    lang=require_lang(obj.get("language"))
    answers=obj.get("answers")
    items=[t for t in TOPICS.values() if t["language"]==lang]
    if not isinstance(answers,dict) or set(answers)!={t["id"] for t in items}:
        raise Invalid("Responda todas as questões do diagnóstico.")
    by_level={lvl:{"level":lvl,"correct":0,"total":0} for lvl in LEVELS}
    gaps=[]
    for t in items:
        q,expected=question(t,"diagnostic")
        ans=answers[t["id"]]
        if ans not in q["options"]:raise Invalid("Opção inválida.")
        stats=by_level[t["level"]];stats["total"]+=1
        if ans==expected:stats["correct"]+=1
        else:gaps.append({"id":t["id"],"title":t["title"],"level":t["level"],"expected":expected,"answer":ans,"explanation":t["explanation"]})
    # Recommend the first level whose sampled structures were not all demonstrated.
    # Do not automatically modify settings or claim verified proficiency.
    recommended=next((lvl for lvl in LEVELS if by_level[lvl]["correct"]<by_level[lvl]["total"]),"C2")
    report={"language":lang,"recommended":recommended,"correct":sum(x["correct"] for x in by_level.values()),"total":len(items),"levels":list(by_level.values()),"gaps":gaps,"note":"Recomendação provisória: o primeiro nível com lacuna nesta pequena amostra. Não é um teste CEFR oficial nem mede fala."}
    db.execute("INSERT INTO diagnostics(language,report,created) VALUES(?,?,?)",(lang,json.dumps(report,ensure_ascii=False),int(time.time())))
    return report

def latest_diagnostic(db,lang):
    require_lang(lang)
    row=db.execute("SELECT report,created FROM diagnostics WHERE language=? ORDER BY id DESC LIMIT 1",(lang,)).fetchone()
    return None if row is None else json.loads(row[0])|{"created":row[1]}

def error_notebook(db,lang):
    require_lang(lang)
    # Only the latest objective result per lesson and mode is actionable.
    rows=db.execute("""SELECT a.*,l.data FROM attempts a JOIN lessons l ON l.id=a.lesson
        WHERE a.language=? AND a.mode!='shadow' AND a.correct=0 AND l.active=1
        AND NOT EXISTS (SELECT 1 FROM attempts b WHERE b.lesson=a.lesson AND b.mode=a.mode AND b.id>a.id)
        ORDER BY a.id DESC LIMIT 50""",(lang,)).fetchall()
    out=[]
    for row in rows:
        l=json.loads(row["data"])
        expected=l["answers"][l["correct"]] if row["mode"] in ("read","listen") else l["reply"] if row["mode"]=="dialogue" else l["target"]
        out.append({"lesson":row["lesson"],"title":l["title"],"level":l["level"],"mode":row["mode"],"answer":row["answer"],"expected":expected,"seconds":row["seconds"],"created":row["created"]})
    return out

def skills(db,lang):
    require_lang(lang)
    out=[]
    for key, modes in (("comprehension",("read","listen")),("listening",("listen",)),("production",("build","write","dialogue")),("dictation",("dictation",))):
        marks=",".join("?" for _ in modes)
        rows=db.execute(f"SELECT correct,seconds FROM attempts WHERE language=? AND mode IN ({marks}) ORDER BY id DESC LIMIT 30",(lang,*modes)).fetchall()
        correct=sum(r[0] for r in rows); times=[r[1] for r in rows if r[0] and r[1]>0]
        out.append({"skill":key,"attempts":len(rows),"accuracy":round(correct*100/len(rows)) if rows else None,"average_seconds":round(sum(times)/len(times),1) if times else None})
    entries=db.execute("SELECT correct FROM grammar_attempts WHERE language=? ORDER BY id DESC LIMIT 30",(lang,)).fetchall()
    out.append({"skill":"grammar","attempts":len(entries),"accuracy":round(sum(x[0] for x in entries)*100/len(entries)) if entries else None,"average_seconds":None})
    return out

def plan(db,lang,level):
    require_lang(lang)
    if level not in LEVELS:raise Invalid("Nível inválido.")
    errors=error_notebook(db,lang)
    due=db.execute("SELECT count(*) FROM words WHERE language=? AND due<=?",(lang,int(time.time()))).fetchone()[0]
    selected=db.execute("""SELECT l.id,l.data, c.created FROM lessons l LEFT JOIN completions c ON c.lesson=l.id
        WHERE l.active=1 AND l.language=? AND l.level=? ORDER BY c.created IS NOT NULL,l.id LIMIT 1""",(lang,level)).fetchone()
    queue=[]
    if due:queue.append({"kind":"review","title":"Revisar vocabulário","detail":f"{due} palavras pendentes","minutes":4})
    if errors:
        e=errors[0];queue.append({"kind":"lesson","lesson":e["lesson"],"mode":e["mode"],"title":"Retomar uma dificuldade","detail":e["title"],"minutes":4})
    gs=grammar(db,lang,level)
    pending=next((g for g in gs if g["status"]=="review"),None) or next((g for g in gs if g["status"]=="new"),None)
    if pending:queue.append({"kind":"grammar","id":pending["id"],"title":"Gramática em contexto","detail":pending["title"],"minutes":4})
    if selected:
        l=json.loads(selected["data"])
        for mode,title in (("listen","Compreensão auditiva"),("write","Produção rápida")):
            queue.append({"kind":"lesson","lesson":selected["id"],"mode":mode,"title":title,"detail":l["title"],"minutes":5})
        queue.append({"kind":"lesson","lesson":selected["id"],"mode":"shadow","title":"Repetir em voz alta","detail":l["title"],"minutes":3})
    return {"language":lang,"level":level,"date":datetime.now().date().isoformat(),"tasks":queue,"skills":skills(db,lang),"errors":len(errors),"due":due,"note":"Sugestão dinâmica baseada no nível, revisões, erros recentes e lições praticadas. Minutos são estimativas."}

from .content.scenarios import SCENARIOS
CONVERSATION_SCHEMA="""
CREATE TABLE IF NOT EXISTS conversation_attempts (
    id INTEGER PRIMARY KEY, scenario TEXT NOT NULL, language TEXT NOT NULL,
    turn INTEGER NOT NULL, answer TEXT NOT NULL, correct INTEGER NOT NULL,
    seconds REAL NOT NULL, created INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS conversation_attempts_turn ON conversation_attempts(scenario,turn,id);
"""
CONVERSATIONS={f"{lang}-{level.lower()}-{slug}":dict(id=f"{lang}-{level.lower()}-{slug}",language=lang,level=level,title=title,turns=turns) for lang,level,slug,title,turns in SCENARIOS}

def conversations(db,lang):
    require_lang(lang)
    out=[]
    for s in CONVERSATIONS.values():
        if s["language"]!=lang:continue
        practiced=db.execute("SELECT count(DISTINCT turn) FROM conversation_attempts WHERE scenario=? AND correct=1",(s["id"],)).fetchone()[0]
        out.append({k:s[k] for k in ("id","level","title")}|{"turn_count":len(s["turns"]),"recognized_turns":practiced})
    return out

def conversation(id):
    s=CONVERSATIONS.get(id)
    if not s:raise Invalid("Situação desconhecida.")
    return {k:s[k] for k in ("id","level","title","language")}|{"turns":[{"index":i,"prompt":v[0],"goal":v[1]} for i,v in enumerate(s["turns"])]}

def conversation_answer(db,obj,normalize):
    id=obj.get("id");s=CONVERSATIONS.get(id) if isinstance(id,str) else None
    turn=obj.get("turn");answer=obj.get("answer");seconds=obj.get("seconds",0)
    if not s or type(turn) is not int or not 0<=turn<len(s["turns"]):raise Invalid("Turno desconhecido.")
    if not isinstance(answer,str) or not 1<=len(answer.strip())<=1500:raise Invalid("Digite ou transcreva a resposta.")
    if type(seconds) not in (int,float) or not 0<=seconds<=3600:raise Invalid("Tempo inválido.")
    models=s["turns"][turn][2];correct=normalize(answer) in {normalize(x) for x in models}
    db.execute("INSERT INTO conversation_attempts(scenario,language,turn,answer,correct,seconds,created) VALUES(?,?,?,?,?,?,?)",(id,s["language"],turn,answer,int(correct),round(seconds,1),int(time.time())))
    return {"correct":correct,"expected":models[0],"alternatives":models[1:],"seconds":round(seconds,1),"feedback":"Resposta reconhecida." if correct else "Compare com o modelo. Outras respostas podem estar corretas; este exercício usa frases previstas.", "final":turn==len(s["turns"])-1}
