import io
import json
import os
import unittest
from unittest.mock import patch
import payment_api as p

UID="11111111-1111-4111-8111-111111111111"
class Handler:
    path="/v1/payments/verify"
    command="POST"
    def __init__(self, body):
        data=json.dumps(body).encode()
        self.headers={"Content-Length":str(len(data))}
        self.rfile=io.BytesIO(data)
        self.response=None
    def reply(self,status,body):
        self.response=(status,body)

class PaymentTests(unittest.TestCase):
    def test_disabled_by_default(self):
        with patch.dict(os.environ,{},clear=True):
            self.assertFalse(p.enabled(UID))
    def test_production_database_cannot_be_test_billing_target(self):
        with patch.object(p.w,"URL","https://odhhhlvjanpvmticirho.supabase.co"), patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_BILLING":"true","GOOGLE_PLAY_SERVICE_ACCOUNT_JSON":"{}","PROLENS_PAYMENT_TEST_SUPABASE_URL":"https://odhhhlvjanpvmticirho.supabase.co","PROLENS_PAYMENT_TEST_USER_IDS":UID},clear=True):
            self.assertFalse(p.enabled(UID))
    def handle_purchase(self,provider,allowed=True,grant=True):
        h=Handler({"product_id":"prolens_credits_100","purchase_token":"test-token"})
        with patch.object(p.w,"auth",return_value=("session",UID)),patch.object(p,"enabled",return_value=allowed),patch.object(p,"google",return_value=provider) as google,patch.object(p.w,"call",return_value=grant) as db:
            self.assertTrue(p.handle(h))
            return h.response,google.call_count,db.call_count
    def verified(self,**changes):
        return dict({"purchaseState":0,"purchaseType":0,"obfuscatedExternalAccountId":p.account_hash(UID),"quantity":1,"consumptionState":0},**changes)
    def test_disabled_rejects_before_provider(self):
        response,google,db=self.handle_purchase(self.verified(),allowed=False)
        self.assertEqual((response[0],google,db),(503,0,0))
    def test_real_purchase_rejected(self):
        response,google,db=self.handle_purchase(self.verified(purchaseType=1))
        self.assertEqual((response[0],google,db),(409,1,0))
    def test_pending_purchase_rejected(self):
        response,google,db=self.handle_purchase(self.verified(purchaseState=2))
        self.assertEqual((response[0],google,db),(409,1,0))
    def test_wrong_account_rejected(self):
        response,google,db=self.handle_purchase(self.verified(obfuscatedExternalAccountId="wrong"))
        self.assertEqual((response[0],google,db),(403,1,0))
    def test_verified_purchase_consumed_after_grant(self):
        response,google,db=self.handle_purchase(self.verified())
        self.assertEqual((response[0],google,db),(200,2,1))
        self.assertTrue(response[1]["test_purchase"])
    def test_consumed_purchase_must_have_matching_ledger_entry(self):
        response,google,db=self.handle_purchase(self.verified(consumptionState=1),grant=False)
        self.assertEqual((response[0],google,db),(409,1,1))
    def test_payout_endpoint_disabled(self):
        h=Handler({})
        h.path="/v1/payments/payout/request"
        with patch.object(p.w,"auth",return_value=("session",UID)):
            self.assertTrue(p.handle(h))
            self.assertEqual(h.response[0],503)

if __name__=="__main__":
    unittest.main()
