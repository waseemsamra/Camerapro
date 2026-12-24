import datetime as dt
import io
import json
import os
import unittest
from unittest.mock import patch,Mock
import subscription_api as s
import wardrobe_api as w

U="11111111-2222-4333-8444-555555555555"
NOW=dt.datetime(2026,12,24,tzinfo=dt.timezone.utc)

def receipt(state="SUBSCRIPTION_STATE_ACTIVE",base="monthly"):
    return {"testPurchase":{},"externalAccountIdentifiers":{"obfuscatedExternalAccountId":s.digest(U)},
            "subscriptionState":state,"acknowledgementState":"ACKNOWLEDGEMENT_STATE_PENDING",
            "lineItems":[{"productId":s.PRODUCT,"expiryTime":(NOW+dt.timedelta(days=1)).isoformat(),
                          "autoRenewingPlan":{},"offerDetails":{"basePlanId":base}}]}

def request():
    body=json.dumps({"product_id":s.PRODUCT,"purchase_token":"test/token"}).encode()
    h=Mock(command="POST",headers={"Content-Length":str(len(body))},rfile=io.BytesIO(body))
    return h

class SubscriptionTests(unittest.TestCase):
    def test_catalog_prices_no_included_credits(self):
        cat=s.catalog(False)
        self.assertEqual(cat["base_plans"]["monthly"]["price_minor"],1999)
        self.assertEqual(cat["base_plans"]["annual"]["price_minor"],17999)
        self.assertFalse(cat["live_subscriptions_enabled"])
        self.assertEqual(cat["included_ai_credits"],0)

    def test_requires_both_test_gates(self):
        with patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS":"true"}):
            self.assertFalse(s.is_enabled(False))
            self.assertTrue(s.is_enabled(True))
        with patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS":"false"}):
            self.assertFalse(s.is_enabled(True))

    def test_non_test_rejected(self):
        data=receipt();data.pop("testPurchase")
        with self.assertRaises(w.Problem):s.validate(data,U,NOW)

    def test_different_account_rejected(self):
        with self.assertRaises(w.Problem):s.validate(receipt(),"another-user",NOW)

    def test_wrong_plan_rejected(self):
        with self.assertRaises(w.Problem):s.validate(receipt(base="unknown"),U,NOW)

    def test_pending_and_cancelled_states(self):
        self.assertNotIn(s.validate(receipt("SUBSCRIPTION_STATE_PENDING"),U,NOW)[1],s.ENTITLED)
        self.assertIn(s.validate(receipt("SUBSCRIPTION_STATE_CANCELED"),U,NOW)[1],s.ENTITLED)

    def test_invalid_expiry_rejected(self):
        data=receipt();data["lineItems"][0]["expiryTime"]="not-a-date"
        with self.assertRaises(w.Problem):s.validate(data,U,NOW)

    def test_only_ack_after_entitlement_recorded(self):
        h=request(); google=Mock(side_effect=[receipt(),{}])
        with patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS":"true"}),patch.object(s,"now",return_value=NOW),patch.object(w,"call",return_value={"accepted":True,"active":True,"paid_until":"tomorrow"}) as rpc:
            s.handle(h,U,"/v1/payments/subscription/verify",True,google)
            self.assertEqual(rpc.call_args.kwargs["data"]["p_hash"],s.digest("test/token"))
        self.assertEqual(google.call_args_list[1].args,("subscriptions/prolens_pro/tokens/test%2Ftoken:acknowledge","POST"))
        self.assertTrue(h.reply.call_args.args[1]["active"])

    def test_rejected_receipt_never_acknowledged(self):
        h=request();google=Mock(return_value=receipt())
        with patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS":"true"}),patch.object(s,"now",return_value=NOW),patch.object(w,"call",return_value={"accepted":False}):
            with self.assertRaises(w.Problem):s.handle(h,U,"/v1/payments/subscription/verify",True,google)
        self.assertEqual(google.call_count,1)

    def test_hold_does_not_ack_and_does_not_grant(self):
        h=request();google=Mock(return_value=receipt("SUBSCRIPTION_STATE_ON_HOLD"))
        with patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS":"true"}),patch.object(s,"now",return_value=NOW),patch.object(w,"call",return_value={"accepted":True,"active":False}):
            s.handle(h,U,"/v1/payments/subscription/verify",True,google)
        self.assertEqual(google.call_count,1)
        self.assertFalse(h.reply.call_args.args[1]["active"])

    def test_expired_data_does_not_ack(self):
        data=receipt();data["lineItems"][0]["expiryTime"]=(NOW-dt.timedelta(days=1)).isoformat()
        h=request();google=Mock(return_value=data)
        with patch.dict(os.environ,{"PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS":"true"}),patch.object(s,"now",return_value=NOW),patch.object(w,"call",return_value={"accepted":True,"active":False}):
            s.handle(h,U,"/v1/payments/subscription/verify",True,google)
        self.assertEqual(google.call_count,1)

    def test_disabled_never_reads_provider(self):
        google=Mock()
        with self.assertRaises(w.Problem):s.handle(request(),U,"/v1/payments/subscription/verify",False,google)
        google.assert_not_called()

if __name__=="__main__":
    unittest.main()
