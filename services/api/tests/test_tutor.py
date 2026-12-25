import json, os, sqlite3, tempfile, threading, unittest, urllib.request, urllib.error, subprocess
from pathlib import Path
from unittest.mock import patch
from http.server import BaseHTTPRequestHandler, HTTPServer
from server import tutor, learning, tts
from server.server import LocalServer, seed

class TutorTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.db=Path(self.tmp.name)/"test.sqlite3"
        self.server=LocalServer(0,self.db)
        self.thread=threading.Thread(target=self.server.serve_forever,daemon=True);self.thread.start()
        self.url=f"http://127.0.0.1:{self.server.server_port}"
    def tearDown(self):
        self.server.shutdown();self.server.server_close();self.thread.join();self.tmp.cleanup()
    def req(self,path,obj=None,code=200):
        req=urllib.request.Request(self.url+"/api"+path,data=json.dumps(obj).encode() if obj is not None else None,headers={"Content-Type":"application/json"})
        try:r=urllib.request.urlopen(req,timeout=5)
        except urllib.error.HTTPError as e:r=e
        with r:
            self.assertEqual(r.status,code)
            return json.loads(r.read())
    def start(self,lang="fr",auto=True):
        scenario=self.req("/tutor?language="+lang)["guided"][0]
        return self.req("/tutor/start",{"language":lang,"level":scenario["level"],"mode":"guided","scenario":scenario["id"],"auto_cards":auto},201)
    def test_guided_persistence_and_retry(self):
        s=self.start()
        answer={"session":s["id"],"turn":0,"answer":"Texte sans rapport","seconds":3.1,"source":"whisper"}
        u=self.req("/tutor/answer",answer)
        self.assertEqual(u["turn_count"],1)
        self.assertIsNotNone(u["history"][0]["card_id"]);self.assertFalse(u["history"][0]["recognized"])
        self.assertEqual(self.req("/tutor/answer",answer)["turn_count"],1)
        self.assertEqual(len(self.req("/words?language=fr")),1)
        self.assertEqual(self.req("/tutor/stats?language=fr")["turns"],1)
        self.assertEqual(self.req("/tutor/stats?language=en")["turns"],0)
        self.assertEqual(self.req("/tutor/session/"+s["id"])["history"],u["history"])
        self.assertTrue(self.req("/tutor/finish",{"session":s["id"]})["finished"])
    def test_guided_recognized_and_completion(self):
        s=self.start("en",False);sc=learning.CONVERSATIONS[s["scenario"]]
        for i,step in enumerate(sc["turns"]):
            s=self.req("/tutor/answer",{"session":s["id"],"turn":i,"answer":step[2][0]})
            self.assertTrue(s["history"][-1]["recognized"])
        self.assertTrue(s["finished"]);self.assertEqual(self.req("/words?language=en"),[])
    def test_no_ai_and_wrong_language(self):
        with patch.dict(os.environ,{"LEXICO_LLM_URL":""}):
            self.req("/tutor/start",{"language":"en","level":"A1","mode":"ai","topic":"daily"},400)
        fr=self.req("/tutor?language=fr")["guided"][0]
        self.req("/tutor/start",{"language":"en","level":"A1","mode":"guided","scenario":fr["id"]},400)
        self.req("/tutor/session/unknown",code=400)
    def test_ai_http_integration(self):
        calls=[]
        class Fake(BaseHTTPRequestHandler):
            def do_POST(self):
                calls.append((self.path,self.headers.get("Authorization"),json.loads(self.rfile.read(int(self.headers["Content-Length"])))))
                data={"choices":[{"message":{"content":json.dumps({"reply":"What do you like?","feedback":"Use o verbo no presente.","correction":"I like reading.","meaning":"Gosto de ler."})}}]}
                body=json.dumps(data).encode();self.send_response(200);self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body)
            def log_message(self,*args):pass
        model=HTTPServer(("127.0.0.1",0),Fake);thread=threading.Thread(target=model.serve_forever,daemon=True);thread.start()
        try:
            with patch.dict(os.environ,{"LEXICO_LLM_URL":f"http://127.0.0.1:{model.server_port}/v1","LEXICO_LLM_API_KEY":"test-private"}):
                s=self.req("/tutor/start",{"language":"en","level":"B2","mode":"ai","topic":"culture"},201)
                s=self.req("/tutor/answer",{"session":s["id"],"turn":0,"answer":"I like read."})
                self.assertIsNone(s["history"][0]["recognized"])
                self.assertEqual(s["prompt"],"What do you like?")
                self.assertEqual(calls[0][0],"/v1/chat/completions");self.assertEqual(calls[0][1],"Bearer test-private")
                self.assertIn("response_format",calls[0][2])
                self.assertNotIn("test-private",json.dumps(self.req("/tutor/status")))
        finally:model.shutdown();model.server_close();thread.join()
    def test_remote_transport(self):
        for bad in ("http://example.org:8766","https://user:secret@example.org","https://example.org/other","http://[bad"):
            with patch.dict(os.environ,{"LEXICO_LLM_URL":bad,"LEXICO_LLM_API_KEY":"k"}):
                with self.assertRaises(learning.Invalid):tutor.config()
        with patch.dict(os.environ,{"LEXICO_LLM_URL":"https://pc.example.org","LEXICO_LLM_API_KEY":""}):
            with self.assertRaises(learning.Invalid):tutor.config()
        with patch.dict(os.environ,{"LEXICO_LLM_URL":"https://pc.example.org","LEXICO_LLM_API_KEY":"k"}):
            self.assertEqual(tutor.config()[2],"pc-remoto")
    def test_v4_migration_and_static_allowlist(self):
        with sqlite3.connect(self.db) as db:
            db.executescript("DROP TABLE tutor_turns;DROP TABLE tutor_sessions;PRAGMA user_version=4;")
        self.req("/settings",{"name":"Teste"})
        seed(self.db);self.assertEqual(self.req("/health")["schema"],5)
        self.assertEqual(self.req("/settings")["name"],"Teste")
        for path in ("/android/app/build.gradle.kts","/admin/%2e%2e/android/app/build.gradle.kts","/mobile/%2e%2e/admin/app.js","/services/api/server/server.py"):
            with self.assertRaises(urllib.error.HTTPError) as ex:urllib.request.urlopen(self.url+path)
            self.assertEqual(ex.exception.code,404)
        for path in ("/","/mobile/tutor.html","/mobile/tutor.js","/mobile/tutor.css"):
            with urllib.request.urlopen(self.url+path) as r:self.assertEqual(r.status,200)
    def test_tts_disabled_and_invalid(self):
        with patch.dict(os.environ,{"LEXICO_TTS_PYTHON":"","LEXICO_TTS_MODEL":""}):
            self.req("/tutor/tts",{"language":"fr","text":"Bonjour"},400)
            self.req("/tutor/tts",{"language":"fr","text":""},400)
            self.assertFalse(self.req("/tutor/status")["tts"]["available"])
    def test_proot_worker_contract(self):
        root=Path(self.tmp.name)
        worker=root/"wrapper";worker.touch()
        for f in tts.FILES:(root/f).touch()
        with patch.dict(os.environ,{"LEXICO_TTS_PYTHON":str(worker),"LEXICO_TTS_MODEL":str(root),"LEXICO_TTS_PROOT":"1"}),patch("server.tts.shutil.which",return_value="/bin/bash"),patch("server.tts.subprocess.run",side_effect=subprocess.CalledProcessError(1,[])) as run:
            self.assertTrue(tts.status()["available"])
            with self.assertRaises(learning.Invalid):tts.synthesize({"language":"fr","text":"Bonjour","rate":1})
            args=run.call_args.args[0]
            self.assertEqual(args[:2],["/bin/bash",str(worker)])
            self.assertEqual(json.loads(run.call_args.kwargs["input"])["language"],"fr")
            self.assertFalse(tts.LOCK.locked())
