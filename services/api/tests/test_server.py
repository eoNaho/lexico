import json, sqlite3, tempfile, threading, unittest, urllib.request, urllib.error
from pathlib import Path
from server.server import LocalServer

class API(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp=tempfile.TemporaryDirectory()
        cls.path=Path(cls.temp.name)/"db.sqlite3"
        cls.server=LocalServer(0,cls.path)
        cls.thread=threading.Thread(target=cls.server.serve_forever,daemon=True);cls.thread.start()
        cls.url=f"http://127.0.0.1:{cls.server.server_port}"
    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown();cls.server.server_close();cls.thread.join();cls.temp.cleanup()
    def request(self,path,body=None,status=200,headers=None):
        req=urllib.request.Request(self.url+path,data=json.dumps(body).encode() if body is not None else None,headers={"Content-Type":"application/json"} | (headers or {}))
        try: response=urllib.request.urlopen(req)
        except urllib.error.HTTPError as e: response=e
        with response:
            self.assertEqual(response.status,status)
            return json.loads(response.read())
    def test_01_catalog_content(self):
        self.assertTrue(self.request("/api/health")["ok"])
        items=self.request("/api/catalog");self.assertEqual(len(items),36)
        for lang in ("fr","en"):
            for level in ("A1","A2","B1","B2","C1","C2"):
                self.assertEqual(len(self.request(f"/api/catalog?language={lang}&level={level}")),3)
        for x in items:
            l=self.request("/api/lesson/"+x["id"])
            self.assertEqual(len(l["answers"]),3);self.assertTrue(l["words"]);self.assertTrue(l["target"])
    def test_02_attempts_and_completion(self):
        l=self.request("/api/lesson/fr-a1-01")
        self.request("/api/complete",{"lesson":l["id"]},400)
        r=self.request("/api/attempt",{"lesson":l["id"],"mode":"listen","answer":l["answers"][l["correct"]],"seconds":16},201)
        self.assertTrue(r["correct"])
        r=self.request("/api/attempt",{"lesson":l["id"],"mode":"write","answer":"incorrect","seconds":11},201)
        self.assertFalse(r["correct"])
        r=self.request("/api/attempt",{"lesson":l["id"],"mode":"write","answer":l["target"].replace("'", "’"),"seconds":7},201)
        self.assertTrue(r["correct"]);self.assertTrue(r["within_goal"])
        self.assertTrue(self.request("/api/complete",{"lesson":l["id"]})["completed"])
        s=self.request("/api/summary?language=fr");self.assertEqual(s["attempts"],3);self.assertEqual(s["accuracy"],67);self.assertEqual(s["lessons_completed"],1)
    def test_03_words(self):
        w=self.request("/api/words",{"lesson":"fr-a1-01","word":"je voudrais"},201)
        self.assertEqual(self.request("/api/words",{"lesson":"fr-a1-01","word":"je voudrais"},201)["id"],w["id"])
        self.assertEqual(len(self.request("/api/words?language=fr&due=1")),1)
        self.assertGreater(self.request("/api/review",{"id":w["id"],"rating":"good"})["due"],w["due"])
        self.assertEqual(self.request("/api/words?language=fr&due=1"),[])
    def test_04_settings_and_admin(self):
        s=self.request("/api/settings",{"goal":25,"en_level":"A2"});self.assertEqual(s["goal"],25)
        l=self.request("/api/lesson/en-a1-01");l["id"]="en-a1-custom-test";l["title"]="Test content"
        self.request("/api/admin/lesson",l,201)
        self.assertEqual(len(self.request("/api/catalog?language=en&level=A1")),4)
        self.request("/api/admin/active",{"id":l["id"],"active":False})
        self.assertEqual(len(self.request("/api/catalog?language=en&level=A1")),3)
        self.request("/api/lesson/"+l["id"],status=404)
        self.assertEqual(self.request("/api/lesson/"+l["id"]+"?admin=1")["title"],"Test content")
    def test_05_security_and_backup(self):
        self.request("/api/settings",{"goal":88},400,{"Origin":"https://example.com"})
        self.request("/api/settings",{"goal":-1},400)
        self.request("/api/attempt",{"lesson":"fr-a1-01","mode":"write","answer":"x","seconds":-1},400)
        with urllib.request.urlopen(self.url+"/api/backup") as r: raw=r.read()
        backup=Path(self.temp.name)/"backup.sqlite3";backup.write_bytes(raw)
        with sqlite3.connect(backup) as db:
            self.assertEqual(db.execute("PRAGMA integrity_check").fetchone()[0],"ok")
            self.assertEqual(db.execute("SELECT count(*) FROM completions").fetchone()[0],1)
if __name__=="__main__":unittest.main()
