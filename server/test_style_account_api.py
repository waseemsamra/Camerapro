import os
import unittest
from unittest.mock import MagicMock, patch
import style_service as s

class AdminStyleTests(unittest.TestCase):
    def handler(self, method, path):
        h=object.__new__(s.Handler)
        h.path=path; h.command=method; h.headers={}; h.reply=MagicMock()
        return h

    def test_empty_allowlist_is_closed(self):
        with patch.dict(os.environ,{},clear=True):
            self.assertFalse(s.style_account_allowed('owner'))

    def test_owner_account_status_without_developer_token(self):
        h=self.handler('GET','/v1/style/account/status')
        with patch.dict(os.environ,{'PROLENS_ADMIN_STYLE_USER_IDS':'owner'},clear=True),patch.object(s.wardrobe_api,'auth',return_value=('session','owner')),patch.object(s,'KEY','configured'),patch.object(s,'ENABLED',True):
            h.do_GET()
        args=h.reply.call_args.args
        self.assertEqual(args[0],200);self.assertTrue(args[1]['key_configured']);self.assertNotIn('configured',str(args[1]).replace('key_configured',''))

    def test_other_account_cannot_generate(self):
        h=self.handler('POST','/v1/style/account/edit')
        with patch.dict(os.environ,{'PROLENS_ADMIN_STYLE_USER_IDS':'owner'},clear=True),patch.object(s.wardrobe_api,'auth',return_value=('session','other')),patch.object(s.urllib.request,'urlopen') as provider:
            h.do_POST();provider.assert_not_called();self.assertEqual(h.reply.call_args.args[0],403)

    def test_invalid_session_rejected_before_provider(self):
        h=self.handler('POST','/v1/style/account/edit')
        with patch.object(s.wardrobe_api,'auth',side_effect=s.wardrobe_api.Problem(401,'expired')),patch.object(s.urllib.request,'urlopen') as provider:
            h.do_POST();provider.assert_not_called();self.assertEqual(h.reply.call_args.args[0],401)

if __name__=='__main__': unittest.main()
