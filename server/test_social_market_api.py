import io
import json
import os
import unittest
from unittest.mock import patch
import marketplace_api as market
import social_api as social

UID="11111111-1111-4111-8111-111111111111"
OTHER="22222222-2222-4222-8222-222222222222"
class Handler:
    def __init__(self,path,method="GET",body=None):
        self.path=path;self.command=method
        data=json.dumps(body or {}).encode()
        self.headers={"Content-Length":str(len(data))}
        self.rfile=io.BytesIO(data)
        self.response=None
    def reply(self,status,body):self.response=(status,body)

class FoundationTests(unittest.TestCase):
    def test_social_default_disabled(self):
        with patch.dict(os.environ,{},clear=True):
            self.assertFalse(social.ready("tiktok"))
    def test_social_status_contains_no_secrets(self):
        h=Handler("/v1/social/status")
        with patch.object(social.w,"auth",return_value=("session",UID)),patch.object(social,"ready",side_effect=lambda p:p=="tiktok"),patch.object(social,"allowed",return_value=True),patch.object(social,"linked",return_value=[{"display_name":"Test creator","scopes":"user.info.basic","expires_at":"soon","encrypted_tokens":"secret"}]):
            social.handle(h)
        self.assertEqual(h.response[0],200)
        self.assertNotIn("secret",json.dumps(h.response))
        self.assertFalse(any(row["publishing_enabled"] for row in h.response[1]["accounts"]))
    def test_oauth_replay_rejected(self):
        h=Handler("/v1/social/callback/tiktok?state="+"x"*43+"&code=test")
        with patch.object(social,"ready",return_value=True),patch.object(social.w,"call",return_value=[]),patch.object(social,"provider_call") as provider:
            social.handle(h)
        self.assertEqual(h.response[0],400)
        provider.assert_not_called()
    def test_market_recipients_are_allowlisted(self):
        h=Handler("/v1/market/recipients")
        with patch.object(market.w,"auth",return_value=("session",UID)),patch.object(market,"permitted",return_value=True),patch.dict(os.environ,{"PROLENS_MARKET_TEST_USER_IDS":UID+","+OTHER},clear=True):
            market.handle(h)
        self.assertEqual(h.response[0],200)
        self.assertEqual([x["id"] for x in h.response[1]["items"]],[OTHER])
    def test_market_disabled(self):
        h=Handler("/v1/market/recipients")
        with patch.object(market.w,"auth",return_value=("session",UID)),patch.object(market,"permitted",return_value=False):
            market.handle(h)
        self.assertEqual(h.response[0],503)
    def test_non_allowlisted_recipient_cannot_receive(self):
        h=Handler("/v1/market/transfer","POST",{"recipient_id":OTHER,"credits":100,"request_id":UID})
        with patch.object(market.w,"auth",return_value=("session",UID)),patch.object(market,"permitted",side_effect=lambda x:x==UID),patch.object(market,"rpc") as rpc:
            market.handle(h)
        self.assertEqual(h.response[0],400)
        rpc.assert_not_called()

if __name__=="__main__":unittest.main()
