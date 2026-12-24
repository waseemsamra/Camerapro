import base64
import io
import json
import os
import re
import unittest
from pathlib import Path
from unittest.mock import MagicMock, patch
import style_service as s

LEGACY={"natural","luxury","glow","timeless","fashion","cinematic","arabian","travel"}

class CatalogTests(unittest.TestCase):
    def test_catalog_is_complete_and_unique(self):
        self.assertEqual(len(s.STYLE_CATALOG),50)
        self.assertEqual(len(s.STYLES),50)
        self.assertEqual(len({row["name"] for row in s.STYLE_CATALOG}),50)
        self.assertEqual(len(set(s.STYLES.values())),50)
        self.assertEqual(len({row["category"] for row in s.STYLE_CATALOG}),6)
        self.assertTrue(LEGACY.issubset(s.STYLES))
        for row in s.STYLE_CATALOG:
            self.assertRegex(row["id"],r"^[a-z][a-z0-9_]{1,39}$")
            self.assertTrue(all(row[k].strip() for k in ("name","description","category","prompt")))

    def test_android_metadata_matches_server_catalog(self):
        root=Path(__file__).resolve().parents[1]
        text=(root/"app/src/main/java/com/prolens/ai/StyleCatalog.java").read_text()
        android_data=[]
        for line in text.splitlines():
            if re.match(r'^\s+\{"',line):
                android_data.append(json.loads("["+line.strip().rstrip(",")[1:-1]+"]"))
        expected=[[row[k] for k in ("id","name","description","category")] for row in s.STYLE_CATALOG]
        self.assertEqual(android_data,expected)

    def handler(self,method,path,body=None):
        h=object.__new__(s.Handler)
        h.path=path;h.command=method;h.reply=MagicMock()
        raw=json.dumps(body or {}).encode()
        h.headers={"Content-Length":str(len(raw))}
        h.rfile=io.BytesIO(raw)
        return h

    def test_status_reports_catalog_to_allowed_tester(self):
        h=self.handler("GET","/v1/style/account/status")
        with patch.dict(os.environ,{"PROLENS_ADMIN_STYLE_USER_IDS":"owner"}),patch.object(s.wardrobe_api,"auth",return_value=("session","owner")):
            h.do_GET()
        status,payload=h.reply.call_args.args
        self.assertEqual(status,200)
        self.assertEqual(payload["style_count"],50)
        self.assertEqual(set(payload["style_ids"]),set(s.STYLES))
        self.assertNotIn("prompt",payload)

    def test_all_fifty_styles_route_to_the_exact_prompt_with_identity_guard(self):
        photo=base64.b64encode(b"\xff\xd8\xffmock-jpeg").decode()
        response=MagicMock();response.__enter__.return_value.read.return_value=json.dumps({"data":[{"b64_json":photo}]}).encode()
        with patch.dict(os.environ,{"PROLENS_ADMIN_STYLE_USER_IDS":"owner"}),patch.object(s.wardrobe_api,"auth",return_value=("session","owner")),patch.object(s,"KEY","fake-unit-test-key"),patch.object(s,"ENABLED",True),patch.object(s,"MAX_EDITS",100),patch.object(s,"used",0),patch.object(s.urllib.request,"urlopen",return_value=response) as provider,patch("builtins.print"):
            for style,prompt in s.STYLES.items():
                with self.subTest(style=style):
                    h=self.handler("POST","/v1/style/account/edit",{"style":style,"image":photo})
                    h.do_POST()
                    self.assertEqual(h.reply.call_args.args[0],200)
                    self.assertEqual(h.reply.call_args.args[1]["style"],style)
                    request=provider.call_args.args[0]
                    self.assertIn((s.IDENTITY+"\n"+prompt).encode(),request.data)
            self.assertEqual(provider.call_count,50)

    def test_unknown_style_is_rejected_before_provider(self):
        h=self.handler("POST","/v1/style/account/edit",{"style":"not_a_style","image":base64.b64encode(b"\xff\xd8\xffmock-jpeg").decode()})
        with patch.dict(os.environ,{"PROLENS_ADMIN_STYLE_USER_IDS":"owner"}),patch.object(s.wardrobe_api,"auth",return_value=("session","owner")),patch.object(s,"KEY","fake-unit-test-key"),patch.object(s,"ENABLED",True),patch.object(s.urllib.request,"urlopen") as provider:
            h.do_POST()
        self.assertEqual(h.reply.call_args.args[0],400)
        provider.assert_not_called()

if __name__=="__main__":
    unittest.main()
