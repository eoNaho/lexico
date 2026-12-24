import json, os, tempfile, threading, unittest, urllib.request, urllib.error
from pathlib import Path
from unittest.mock import patch
from server.server import LocalServer
from server import speech

class DeckAPI(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.path=Path(self.tmp.name)/"db.sqlite3"
        self.s=LocalServer(0,self.path);self.t=threading.Thread(target=self.s.serve_forever,daemon=True);self.t.start()
        self.url=f"http://127.0.0.1:{self.s.server_port}/api"
    def tearDown(self):
        self.s.shutdown();self.s.server_close();self.t.join();self.tmp.cleanup()
    def req(self,p,body=None,status=200,headers=None):
        raw=(body if isinstance(body,bytes) else json.dumps(body).encode()) if body is not None else None
        req=urllib.request.Request(self.url+p,data=raw,headers={"Content-Type":"application/json"} | (headers or {}))
        try:r=urllib.request.urlopen(req)
        except urllib.error.HTTPError as e:r=e
        with r:self.assertEqual(r.status,status);return json.loads(r.read())
    def test_deck_content_counts_and_review(self):
        for lang in ('fr','en'):
            stats=self.req('/decks?language='+lang)
            self.assertEqual(len(stats),6);self.assertGreater(sum(x['total'] for x in stats),200)
            q=self.req('/deck/queue?language='+lang+'&level=A1')
            self.assertEqual(len(q['cards']),10)
            self.assertEqual(len({x['id'] for x in q['cards']}),10)
            self.assertGreaterEqual(len({x['kind'] for x in q['cards']}),6)
            c=q['cards'][0]
            r=self.req('/deck/review',{'language':lang,'level':c['level'],'id':c['id'],'rating':'good'},201)
            self.assertGreater(r['due'],0)
            self.req('/deck/review',{'language':lang,'level':c['level'],'id':c['id'],'rating':'good'},400)
            q2=self.req('/deck/queue?language='+lang+'&level=A1')
            self.assertNotIn(c['id'],{x['id'] for x in q2['cards']})
            self.assertEqual(q2['new_remaining_today'],9)
    def test_deck_session_event_and_new_limit(self):
        s=self.req('/session/start',{'language':'fr','level':'A1'},201)
        self.assertTrue(any(t['kind']=='deck' for t in s['tasks']))
        q=self.req('/deck/queue?language=fr&level=A1')
        for c in q['cards']:self.req('/deck/review',{'language':'fr','level':'A1','id':c['id'],'rating':'again'},201)
        self.assertEqual(self.req('/deck/queue?language=fr&level=A1')['new_remaining_today'],0)
        active=self.req('/session?language=fr')['session']
        self.assertTrue(next(t for t in active['tasks'] if t['kind']=='deck')['done'])
    def test_whisper_is_optional(self):
        with patch.dict(os.environ,{"LEXICO_WHISPER_BIN":"","LEXICO_WHISPER_MODEL":""}):
            q=self.req('/speech/status');self.assertFalse(q['available'])
            self.req('/speech/transcribe?language=fr',b'not a recording but sufficiently long payload for validation',400,{'Content-Type':'audio/wav'})
    def test_whisper_bridge_contract_without_running_model(self):
        # Test the subprocess argument contract and cleanup with a mock, not real inference.
        seen={}
        def fake_run(args,**kwargs):
            self.assertFalse(kwargs["shell"]);self.assertEqual(kwargs["timeout"],180)
            self.assertEqual(args[args.index("-l")+1],"fr")
            target=Path(args[args.index("-of")+1]).with_suffix(".txt");seen["dir"]=target.parent
            self.assertTrue(Path(args[args.index("-f")+1]).exists())
            target.write_text("Bonjour.",encoding="utf-8")
        with patch.object(speech,"configuration",return_value=(Path("/mock/whisper-cli"),Path("/mock/model.bin"))), patch.object(speech,"validate_wav",return_value=1.0), patch.object(speech.subprocess,"run",side_effect=fake_run):
            result=speech.transcribe(b"mock upload, not audio","fr")
        self.assertEqual(result["text"],"Bonjour.")
        self.assertFalse(seen["dir"].exists())
    def test_invalid_wav_rejected(self):
        with self.assertRaises(speech.Invalid):speech.validate_wav(b'not a wav file')
if __name__=='__main__':unittest.main()
