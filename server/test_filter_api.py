import json
import os
import unittest
from unittest.mock import patch
from test_social_market_api import Handler, UID
import filter_api as f

class FilterTests(unittest.TestCase):
    def invoke(self, path, method="GET", body=None, enabled=True, rows=None):
        h=Handler(path,method,body)
        with patch.object(f.w,"auth",return_value=("session",UID)), patch.object(f,"ready",return_value=enabled), patch.object(f.w,"call",return_value=rows) as call:
            self.assertTrue(f.handle(h))
            return h.response,call

    def test_disabled_by_default(self):
        with patch.dict(os.environ,{},clear=True):
            self.assertFalse(f.ready(UID))

    def test_disabled_catalog_hides_ownership_and_recipes(self):
        (status,data),call=self.invoke("/v1/filters/catalog",enabled=False)
        self.assertEqual(status,200)
        self.assertFalse(data["enabled"])
        self.assertEqual(len(data["items"]),6)
        self.assertTrue(all(not item["owned"] for item in data["items"]))
        self.assertNotIn("parameters",json.dumps(data))
        call.assert_not_called()

    def test_owned_recipe(self):
        (status,data),call=self.invoke("/v1/filters/recipe?id=silk",rows=[{"filter_id":"silk"}])
        self.assertEqual(status,200)
        self.assertTrue(data["owned"])
        self.assertEqual(len(data["parameters"]),6)
        self.assertIn("user_id=eq."+UID,call.call_args.args[0])
        self.assertEqual(call.call_args.args[1],"session")

    def test_unowned_recipe_denied(self):
        for rows in ([],[{"filter_id":"amber"}]):
            (status,data),_=self.invoke("/v1/filters/recipe?id=silk",rows=rows)
            self.assertEqual(status,403)
            self.assertNotIn("parameters",data)

    def test_disabled_recipe_no_lookup(self):
        (status,_),call=self.invoke("/v1/filters/recipe?id=silk",enabled=False)
        self.assertEqual(status,503)
        call.assert_not_called()

    def test_invalid_recipe(self):
        for query in ("id=bogus","id=silk&id=amber",""):
            (status,_),call=self.invoke("/v1/filters/recipe?"+query)
            self.assertEqual(status,400)
            call.assert_not_called()

    def test_purchase_rejects_changed_price(self):
        (status,_),call=self.invoke("/v1/filters/buy","POST",{"id":"silk","credits":1})
        self.assertEqual(status,400)
        call.assert_not_called()

    def test_purchase_uses_server_rpc(self):
        (status,data),call=self.invoke("/v1/filters/buy","POST",{"id":"silk","credits":20},rows=True)
        self.assertEqual(status,200)
        self.assertTrue(data["owned"])
        self.assertTrue(call.call_args.kwargs["admin"])
        self.assertEqual(call.call_args.kwargs["data"],{"p_user":UID,"p_filter":"silk","p_expected":20})

    def test_insufficient_credits(self):
        (status,_),_=self.invoke("/v1/filters/buy","POST",{"id":"silk","credits":20},rows=False)
        self.assertEqual(status,409)

if __name__=="__main__":
    unittest.main()
