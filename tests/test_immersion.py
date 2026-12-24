import json, sqlite3, tempfile, threading, unittest, urllib.request, urllib.error
from pathlib import Path
from server.server import LocalServer, seed

class ImmersionAPI(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.db=Path(self.tmp.name)/"db.sqlite3"
        self.s=LocalServer(0,self.db);self.t=threading.Thread(target=self.s.serve_forever,daemon=True);self.t.start()
        self.url=f"http://127.0.0.1:{self.s.server_port}/api"
    def tearDown(self):
        self.s.shutdown();self.s.server_close();self.t.join();self.tmp.cleanup()
    def request(self,p,body=None,status=200,headers=None,method=None,raw=False):
        data=(body if isinstance(body,bytes) else json.dumps(body).encode()) if body is not None else None
        req=urllib.request.Request(self.url+p,data=data,headers={"Content-Type":"application/json"} | (headers or {}),method=method)
        try:r=urllib.request.urlopen(req)
        except urllib.error.HTTPError as e:r=e
        with r:
            self.assertEqual(r.status,status)
            return (r.read(),dict(r.headers)) if raw else json.loads(r.read())
    def create(self,kind='text',text='First line.\nSecond line.',translation='Primeira linha.\nSegunda linha.'):
        return self.request('/immersion',{'language':'en','level':'A1','title':'Sample test','kind':kind,'text':text,'translation':translation},201)['id']
    def test_text_resume_marks_and_restore(self):
        self.assertEqual(len(self.request('/immersion?language=en')),2)
        id=self.create()
        d=self.request('/immersion/'+id);self.assertEqual(d['segments'][1]['translation'],'Segunda linha.')
        self.request('/immersion/state',{'id':id,'segment':1,'action':'resume'})
        self.request('/immersion/state',{'id':id,'segment':1,'action':'bookmark','value':True})
        self.request('/immersion/state',{'id':id,'segment':1,'action':'note','note':'Expressão importante'})
        self.request('/immersion/state',{'id':id,'segment':1,'action':'complete'})
        self.request('/immersion/state',{'id':id,'segment':1,'action':'complete'})
        d=self.request('/immersion/'+id);self.assertEqual(d['resume'],1)
        self.assertTrue(d['segments'][1]['completed']);self.assertTrue(d['segments'][1]['bookmarked'])
        self.assertEqual(d['segments'][1]['note'],'Expressão importante')
        with sqlite3.connect(self.db) as db:self.assertEqual(db.execute('SELECT count(*) FROM immersion_events').fetchone()[0],1)
        seed(self.db)
        self.assertEqual(self.request('/immersion/'+id)['resume'],1)
        self.request('/immersion/archive',{'id':id,'active':False});self.request('/immersion/'+id,status=400)
        self.assertFalse(self.request('/immersion/'+id+'?admin=1')['active'])
    def test_srt_validates_alignment_and_overlap(self):
        id=self.create('srt','1\n00:00:00,250 --> 00:00:01,500\nHello!\n\n2\n00:00:02,000 --> 00:00:04,000\nGood morning.')
        s=self.request('/immersion/'+id)['segments'];self.assertEqual(s[0]['start_ms'],250);self.assertEqual(s[1]['end_ms'],4000)
        self.request('/immersion',{'title':'bad','language':'en','kind':'srt','text':'1\n00:00:02,000 --> 00:00:01,500\nBad'},400)
        self.request('/immersion',{'title':'bad','language':'en','text':'one\ntwo','translation':'one'},400)
    def test_audio_binary_range_and_backup(self):
        id=self.create()
        # Container signature fixture, NOT a playable audio recording.
        fixture=b'ID3'+b'\x00'*61
        self.request('/immersion/audio/'+id,b'not audio but long enough',400,{'Content-Type':'application/octet-stream'})
        self.request('/immersion/audio/'+id,fixture,400,{'Content-Type':'audio/mpeg','Origin':'https://external.example'})
        r=self.request('/immersion/audio/'+id,fixture,201,{'Content-Type':'audio/mpeg'});self.assertEqual(r['bytes'],64)
        raw,h=self.request('/immersion/audio/'+id,status=206,headers={'Range':'bytes=2-7'},raw=True)
        self.assertEqual(raw,fixture[2:8]);self.assertEqual(h['Content-Range'],'bytes 2-7/64')
        raw,_=self.request('/immersion/audio/'+id,status=206,headers={'Range':'bytes=-4'},raw=True);self.assertEqual(raw,fixture[-4:])
        raw,h=self.request('/immersion/audio/'+id,status=416,headers={'Range':'bytes=100-'},raw=True);self.assertEqual(h['Content-Range'],'bytes */64')
        raw,h=self.request('/immersion/audio/'+id,method='HEAD',raw=True);self.assertEqual(raw,b'');self.assertEqual(h['Content-Length'],'64')
        self.request('/immersion/audio/'+id,fixture,400,{'Content-Type':'audio/mpeg'})
        raw,_=self.request('/backup',raw=True);backup=Path(self.tmp.name)/'backup.sqlite3';backup.write_bytes(raw)
        with sqlite3.connect(backup) as db:self.assertEqual(db.execute('SELECT data FROM immersion_audio WHERE document=?',(id,)).fetchone()[0],fixture)
    def test_local_lookup(self):
        res=self.request('/immersion/lookup?language=fr&word=je%20voudrais')
        self.assertTrue(any(r['meaning']=='eu gostaria' for r in res))
        self.request('/words/custom',{'language':'en','word':'under the weather','meaning':'indisposto'},201)
        self.assertEqual(self.request('/immersion/lookup?language=en&word=under%20the%20weather')[0]['meaning'],'indisposto')
    def test_upgrade_v3_schema_preserves_prior_data(self):
        self.request('/settings',{'name':'Teste migração'})
        self.request('/words/custom',{'language':'en','word':'hello','meaning':'olá'},201)
        # Simulate the previous schema by removing only new empty feature tables.
        with sqlite3.connect(self.db) as db:
            for tab in ("immersion_events","immersion_marks","immersion_state","immersion_audio","immersion_documents","daily_sessions","deck_progress","deck_reviews"):
                db.execute("DROP TABLE "+tab)
            db.execute("PRAGMA user_version=3")
        seed(self.db)
        self.assertEqual(self.request('/settings')['name'],'Teste migração')
        self.assertEqual(self.request('/words?language=en')[0]['meaning'],'olá')
        self.assertEqual(len(self.request('/immersion?language=en')),2)
        with sqlite3.connect(self.db) as db:self.assertEqual(db.execute('PRAGMA user_version').fetchone()[0],4)
    def test_session_snapshot_and_new_events(self):
        self.assertIsNone(self.request('/session?language=en')['session'])
        s=self.request('/session/start',{'language':'en','level':'A1'},201);self.assertEqual(s['completed'],0)
        self.assertEqual(self.request('/session/start',{'language':'en','level':'C2'},201)['id'],s['id'])
        task=next(t for t in s['tasks'] if t['kind']=='immersion')
        self.request('/immersion/state',{'id':task['id'],'segment':0,'action':'complete'})
        listen=next(t for t in s['tasks'] if t.get('mode')=='listen')
        l=self.request('/lesson/'+listen['lesson'])
        self.request('/attempt',{'lesson':l['id'],'mode':'listen','answer':l['answers'][l['correct']],'seconds':12},201)
        after=self.request('/session?language=en')['session']
        self.assertEqual(after['completed'],2);self.assertEqual(after['level'],'A1')
        self.assertEqual(after['total'],s['total'])
        self.assertIsNone(self.request('/session?language=fr')['session'])
if __name__=='__main__':unittest.main()
