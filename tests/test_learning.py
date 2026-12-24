import json, sqlite3, tempfile, threading, unittest, urllib.request, urllib.error
from pathlib import Path
from server.server import LocalServer, seed
from server.learning import TOPICS, question, CONVERSATIONS

class LearningAPI(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.db=Path(self.tmp.name)/"db.sqlite3"
        self.s=LocalServer(0,self.db)
        self.t=threading.Thread(target=self.s.serve_forever,daemon=True);self.t.start()
        self.url=f"http://127.0.0.1:{self.s.server_port}"
    def tearDown(self):
        self.s.shutdown();self.s.server_close();self.t.join();self.tmp.cleanup()
    def req(self,p,body=None,status=200):
        req=urllib.request.Request(self.url+"/api"+p,data=json.dumps(body).encode() if body is not None else None,headers={"Content-Type":"application/json"})
        try:r=urllib.request.urlopen(req)
        except urllib.error.HTTPError as e:r=e
        with r:
            self.assertEqual(r.status,status)
            return json.loads(r.read())
    def test_grammar_and_plan(self):
        for lang in ('fr','en'):
            topics=self.req('/grammar?language='+lang)
            self.assertEqual(len(topics),12)
            self.assertEqual(len({x['level'] for x in topics}),6)
            t=topics[0];self.assertNotIn('correct',t['question'])
            _,expected=question(TOPICS[t['id']],"practice")
            wrong=next(x for x in t['question']['options'] if x!=expected)
            self.assertFalse(self.req('/grammar/answer',{'id':t['id'],'answer':wrong},201)['correct'])
            self.assertEqual(self.req('/grammar?language='+lang)[0]['status'],'review')
            self.assertTrue(self.req('/grammar/answer',{'id':t['id'],'answer':expected},201)['correct'])
            self.assertEqual(self.req('/grammar?language='+lang)[0]['status'],'correct')
            plan=self.req('/plan?language='+lang+'&level=A1')
            self.assertTrue(any(t['kind']=='grammar' for t in plan['tasks']))
            self.assertTrue(any(t.get('mode')=='listen' for t in plan['tasks']))
            self.assertEqual(next(x for x in plan['skills'] if x['skill']=='grammar')['accuracy'],50)
    def test_diagnostics_no_auto_level_change(self):
        for lang in ('fr','en'):
            qs=self.req('/diagnostic?language='+lang)['questions'];self.assertEqual(len(qs),12)
            self.assertIsNone(self.req('/diagnostic/latest?language='+lang)['report'])
            answers={q['id']:question(TOPICS[q['id']], 'diagnostic')[1] for q in qs}
            self.req('/diagnostic',{'language':lang,'answers':{}},400)
            report=self.req('/diagnostic',{'language':lang,'answers':answers},201)
            self.assertEqual(report['recommended'],'C2');self.assertEqual(report['correct'],12)
            self.assertEqual(self.req('/settings')[lang+'_level'],'A1')
            self.assertEqual(self.req('/diagnostic/latest?language='+lang)['report']['correct'],12)
            q=qs[2];answers[q['id']]=next(o for o in q['options'] if o!=answers[q['id']])
            report=self.req('/diagnostic',{'language':lang,'answers':answers},201)
            self.assertEqual(report['recommended'],q['level'])
    def test_errors_and_custom_words(self):
        l=self.req('/lesson/fr-a1-01')
        self.req('/attempt',{'lesson':l['id'],'mode':'write','answer':'pas de réponse','seconds':10},201)
        e=self.req('/errors?language=fr')
        self.assertEqual(e[0]['expected'],l['target'])
        self.assertTrue(any(t.get('lesson')==l['id'] and t.get('mode')=='write' for t in self.req('/plan?language=fr')['tasks']))
        self.req('/attempt',{'lesson':l['id'],'mode':'write','answer':l['target'],'seconds':9},201)
        self.assertEqual(self.req('/errors?language=fr'),[])
        w=self.req('/words/custom',{'language':'fr','word':'ça marche','meaning':'combinado'},201)
        self.assertEqual(self.req('/words/custom',{'language':'fr','word':'ça marche','meaning':'funciona'},201)['id'],w['id'])
        self.assertEqual(self.req('/words?language=fr&due=1')[0]['meaning'],'combinado')
    def test_conversation_turns(self):
        for lang in ('fr','en'):
            items=self.req('/conversations?language='+lang);self.assertEqual(len(items),6)
            s=self.req('/conversation/'+items[0]['id'])
            self.assertEqual(len(s['turns']),3);self.assertNotIn('expected',s['turns'][0])
            self.req('/conversation/answer',{'id':s['id'],'turn':10,'answer':'x'},400)
            for i in range(3):
                model=CONVERSATIONS[s['id']]['turns'][i][2][0]
                r=self.req('/conversation/answer',{'id':s['id'],'turn':i,'answer':model,'seconds':12},201)
                self.assertTrue(r['correct']);self.assertEqual(r['final'],i==2)
            self.assertEqual(self.req('/conversations?language='+lang)[0]['recognized_turns'],3)
    def test_atomic_import_export(self):
        p=self.req('/admin/export?language=en');self.assertEqual(len(p['lessons']),18)
        original=p['lessons'][0];new=dict(original,id='en-a1-unit-test')
        self.req('/admin/import',{'format':p['format'],'lessons':[new,original]},400)
        self.req('/lesson/en-a1-unit-test',status=404)
        imported=self.req('/admin/import',{'format':p['format'],'lessons':[new]},201)
        self.assertEqual(imported['imported'],1)
        self.assertEqual(self.req('/lesson/en-a1-unit-test')['title'],new['title'])
    def test_seed_preserves_data(self):
        self.req('/settings',{'name':'Perfil de teste'})
        self.req('/words/custom',{'language':'en','word':'hello','meaning':'olá'},201)
        seed(self.db)
        self.assertEqual(self.req('/settings')['name'],'Perfil de teste')
        self.assertEqual(len(self.req('/words?language=en')),1)
        with sqlite3.connect(self.db) as db:self.assertEqual(db.execute('PRAGMA user_version').fetchone()[0],4)
    def test_static_files(self):
        for p in ('/','/mobile/','/admin/app.js','/mobile/app.js','/mobile/training.js','/mobile/conversations.js','/mobile/immersion.js','/mobile/deck.js','/mobile/voice.js','/admin/immersion-admin.js'):
            with urllib.request.urlopen(self.url+p) as r:self.assertEqual(r.status,200);self.assertTrue(r.read())
        with self.assertRaises(urllib.error.HTTPError):urllib.request.urlopen(self.url+'/server/server.py')
if __name__=='__main__':unittest.main()
