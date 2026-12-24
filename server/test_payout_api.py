import io, json, os, unittest, uuid
from unittest.mock import patch
import payment_api as payments
import payout_api as p

OWNER="11111111-1111-4111-8111-111111111111"
OTHER="22222222-2222-4222-8222-222222222222"
DEMO={"demo_only":True,"currency":"USD","available_cents":10000,"reserved_cents":0,"requests":[]}

class Handler:
    def __init__(self,action,method="GET",value=None):
        self.path="/v1/payments/payout/"+action
        self.command=method
        raw=json.dumps(value or {}).encode()
        self.headers={"Content-Length":str(len(raw))}
        self.rfile=io.BytesIO(raw)
        self.response=None
    def reply(self,status,body):
        self.response=(status,body)

class PayoutTests(unittest.TestCase):
    def setUp(self):
        self.env=patch.dict(os.environ,{"PROLENS_ENABLE_PAYOUT_DEMO":"true","PROLENS_PAYOUT_TEST_USER_IDS":OWNER},clear=True)
        self.env.start()
        self.addCleanup(self.env.stop)
    def run_action(self,action,method="GET",body=None,user=OWNER):
        h=Handler(action,method,body)
        with patch.object(p.w,"auth",return_value=("session",user)):
            self.assertTrue(payments.handle(h))
        return h.response
    def test_other_user_denied(self):
        with patch.object(p,"rpc") as db,patch.object(p,"provider") as provider:
            status,result=self.run_action("request","POST",{"request_id":str(uuid.uuid4()),"amount_cents":100},OTHER)
            self.assertEqual(status,503);db.assert_not_called();provider.assert_not_called()
    def test_configuration_is_demo_only(self):
        status,result=self.run_action("config")
        self.assertEqual(status,200)
        self.assertTrue(result["demo_enabled"])
        self.assertFalse(result["real_payouts_enabled"])
        self.assertFalse(result["ai_credits_redeemable"])
        self.assertFalse(result["provider_sandbox_configured"])
    def test_demo_reservation_passes_authenticated_identity(self):
        ident=str(uuid.uuid4())
        with patch.object(p,"rpc",side_effect=[True,DEMO]) as db:
            status,result=self.run_action("request","POST",{"request_id":ident,"amount_cents":1000,"user_id":OTHER})
            self.assertEqual(status,200)
            db.assert_any_call("prolens_payout_demo_request",{"p_user":OWNER,"p_request":ident,"p_amount":1000})
    def test_invalid_amount_never_reaches_database(self):
        for val in [0,-100,True,1.0,100001,"100"]:
            with patch.object(p,"rpc") as db:
                self.assertEqual(self.run_action("request","POST",{"request_id":str(uuid.uuid4()),"amount_cents":val})[0],400)
                db.assert_not_called()
    def test_rejected_request_is_not_a_success(self):
        with patch.object(p,"rpc",return_value=False):
            self.assertEqual(self.run_action("request","POST",{"request_id":str(uuid.uuid4()),"amount_cents":100})[0],409)
    def test_review_is_simulation_no_provider_call(self):
        ident=str(uuid.uuid4())
        with patch.object(p,"rpc",side_effect=[True,DEMO]) as db,patch.object(p,"provider") as provider:
            self.assertEqual(self.run_action("review","POST",{"request_id":ident,"approve":True})[0],200)
            db.assert_any_call("prolens_payout_demo_review",{"p_user":OWNER,"p_request":ident,"p_approve":True})
            provider.assert_not_called()
    def test_registration_requires_preassigned_demo_account(self):
        with patch.object(p,"rpc",return_value=None),patch.object(p,"provider") as provider:
            self.assertEqual(self.run_action("registration","POST",{"existing_account":False})[0],403)
            provider.assert_not_called()
    def test_registration_accepts_only_sandbox_host_and_no_embedded_user(self):
        good="https://payouts.sandbox.payoneer.com/partners/lp.aspx?token=test"
        with patch.object(p,"rpc",return_value=DEMO):
            with patch.object(p,"provider",return_value={"result":{"url":good}}) as provider:
                status,result=self.run_action("registration","POST",{"existing_account":True})
                self.assertEqual((status,result["registration_url"]),(200,good))
                provider.assert_called_once_with("/payees/registration-link",{"payee_id":p.payee_id(OWNER),"already_have_an_account":True})
            for bad in ["https://payouts.payoneer.com/?token=x","https://payouts.sandbox.payoneer.com.evil.test/?x","https://user@payouts.sandbox.payoneer.com/?x","http://payouts.sandbox.payoneer.com/?x"]:
                with patch.object(p,"provider",return_value={"result":{"url":bad}}):
                    self.assertEqual(self.run_action("registration","POST",{"existing_account":True})[0],502)
    def test_not_configured_provider_never_calls_network(self):
        with patch.object(p,"rpc",return_value=DEMO),patch.object(p.OPENER,"open") as network:
            self.assertEqual(self.run_action("registration","POST",{"existing_account":False})[0],503)
            network.assert_not_called()
    def test_no_live_submission_route(self):
        with patch.object(p,"provider") as provider:
            self.assertEqual(self.run_action("submit","POST",{"amount_cents":100})[0],404)
            provider.assert_not_called()
