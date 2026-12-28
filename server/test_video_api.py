import base64, io, json, os, sys, types, unittest, urllib.error, uuid
from unittest.mock import patch, MagicMock
import video_api as v

UID=str(uuid.uuid4()); JOB=str(uuid.uuid4())
RATES={'720p':10,'1080p':15}
BASE={'duration_ms':22570,'resolution':'720p','scene':'original','custom_outfit':'black silk','credits':230,'job_id':JOB,'rights_confirmed':True}

class Handler:
    def __init__(self, data=BASE, video=b'fake mp4'):
        self.headers={'X-ProLens-Video-Meta':base64.b64encode(json.dumps(data).encode()).decode(), 'Content-Length':str(len(video)), 'Content-Type':'video/mp4'}
        self.rfile=io.BytesIO(video)

class VideoTests(unittest.TestCase):
    def test_feature_flag_requires_key_and_both_rates(self):
        with patch.dict(os.environ,{},clear=True): self.assertFalse(v.config()[0])
        with patch.dict(os.environ,{'PROLENS_ENABLE_VIDEO_AI':'true','FAL_KEY':'fake','PROLENS_VIDEO_CREDITS_PER_SECOND_720P':'10','PROLENS_VIDEO_CREDITS_PER_SECOND_1080P':'15'},clear=True):
            self.assertEqual(v.config(),(True,RATES))
    def test_private_pilot_denies_everyone_by_default(self):
        env={'PROLENS_ENABLE_VIDEO_AI':'true','FAL_KEY':'fake','PROLENS_VIDEO_CREDITS_PER_SECOND_720P':'10','PROLENS_VIDEO_CREDITS_PER_SECOND_1080P':'15'}
        with patch.dict(os.environ,env,clear=True):
            self.assertFalse(v.pilot_allowed(UID))
            with self.assertRaises(v.Problem): v.require_ready(UID)
        env['PROLENS_VIDEO_TEST_USER_IDS']=UID
        with patch.dict(os.environ,env,clear=True):
            self.assertTrue(v.pilot_allowed(UID)); self.assertEqual(v.require_ready(UID),RATES)
            self.assertFalse(v.pilot_allowed(JOB))
            with self.assertRaises(v.Problem): v.require_ready(JOB)
    def test_quote_uses_ceiling_and_price(self):
        s=v.settings(BASE,'token',RATES)
        self.assertEqual(s['credits'],230)
        self.assertEqual(s['estimated_provider_usd'],4.324)
    def test_long_clip_not_accepted_or_trimmed(self):
        for length in [2999,30001,0,'22570']:
            with self.assertRaises(v.Problem):v.settings(dict(BASE,duration_ms=length),'t',RATES)
    def test_invalid_choice(self):
        for data in [dict(BASE,outfit_id=JOB),dict(BASE,custom_outfit=''),dict(BASE,scene='bad'),dict(BASE,resolution='4k')]:
            with self.assertRaises(v.Problem):v.settings(data,'token',RATES)
    def test_all_smart_templates_use_server_owned_outfit_and_background(self):
        expected={"royal-reveal","runway-editorial","pearl-beauty","city-rush","horizon-stories","signature-product","cafe-moments","property-reveal","creator-pulse","minimal-story","velvet-gala","paris-chic","rose-quartz","urban-denim","coastal-escape","clean-tech","garden-brunch","glass-penthouse","pop-studio","morning-linen","midnight-luxe","monochrome-muse","golden-glow","retro-weekend","alpine-retreat","artisan-story","noir-dining","marble-residence","neon-night","rainy-day","emerald-palace","desert-couture","botanical-spa","sport-luxe","tropical-retreat","studio-unbox","tea-lounge","urban-loft","cherry-pop","bookish-hours","starlight-affair","tokyo-tailored","ice-crystal","sandstone-street","city-postcard","black-label","sunset-terrace","garden-villa","electric-sport","quiet-evening"}
        self.assertEqual(set(v.SMART_TEMPLATES),expected)
        self.assertEqual(len(v.SMART_TEMPLATES),50)
        self.assertEqual(len({p["name"] for p in v.SMART_TEMPLATES.values()}),50)
        self.assertEqual(len({p["outfit"] for p in v.SMART_TEMPLATES.values()}),50)
        self.assertEqual(len({p["background"] for p in v.SMART_TEMPLATES.values()}),50)

        for ident, preset in v.SMART_TEMPLATES.items():
            data=dict(BASE,template_id=ident,custom_outfit='')
            s=v.settings(data,'token',RATES)
            prompt=v.prompt_for(s)
            self.assertEqual(s['credits'],230)
            self.assertEqual(s['scene'],preset['scene'])
            self.assertIn(preset['outfit'],prompt)
            self.assertIn(preset['instruction'],prompt)
            self.assertIn("recognizable identity",prompt)
            self.assertIn("original voice",prompt)
            self.assertIn("foreground products",prompt)
    def test_android_smart_template_catalog_matches_server(self):
        from pathlib import Path
        import re
        root=Path(__file__).resolve().parent.parent
        body=(root/"app/src/main/java/com/prolens/ai/SmartTemplates.java").read_text()
        records=re.findall(r'new Theme\("([^"]+)","([^"]+)","([^"]+)"',body)
        self.assertEqual(len(records),50)
        self.assertEqual({i:n for i,n,_ in records},{i:p["name"] for i,p in v.SMART_TEMPLATES.items()})
        categories={c for _,_,c in records}
        self.assertEqual(len(categories),10)
        for c in categories:self.assertEqual(sum(row[2]==c for row in records),5)
        for ident,preset in v.SMART_TEMPLATES.items():
            row=next(line for line in body.splitlines() if line.strip().startswith('new Theme("'+ident+'",'))
            self.assertIn(preset["outfit"],row)
            self.assertIn(preset["background"],row)
    def test_template_rejects_unknown_or_conflicting_manual_settings(self):
        for data in [dict(BASE,template_id='unknown',custom_outfit=''),dict(BASE,template_id='pearl-beauty'),dict(BASE,template_id='pearl-beauty',custom_outfit='',scene='rooftop'),dict(BASE,template_id='pearl-beauty',custom_outfit='',outfit_id=JOB)]:
            with self.assertRaises(v.Problem):v.settings(data,'token',RATES)
    def test_smart_template_submission_names_job_and_keeps_audio(self):
        row={'id':JOB,'status':'queued','credits':230,'duration_ms':22570,'resolution':'720p','outfit_name':'AI template: Pearl Beauty'}
        fake=types.SimpleNamespace(upload_file=MagicMock(return_value='https://v3b.fal.media/source.mp4'))
        with patch.dict(sys.modules,{'fal_client':fake}),patch.object(v,'get_job',side_effect=[None,row]),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved') as db,patch.object(v,'provider_request',return_value={'request_id':JOB}) as provider,patch.object(v,'patch_job'):
            result=v.start(Handler(dict(BASE,custom_outfit='',template_id='pearl-beauty')),'token',UID,RATES)
            self.assertEqual(result['template_id'],'pearl-beauty')
            self.assertIn('premium beauty studio',provider.call_args.args[1]['prompt'])
            self.assertTrue(provider.call_args.args[1]['keep_audio'])
            self.assertEqual(db.call_args_list[0].kwargs['data']['p_name'],'AI template: Pearl Beauty')
            self.assertEqual(db.call_args_list[0].kwargs['data']['p_scene'],'executive')
            self.assertEqual(db.call_args_list[0].kwargs['data']['p_cost'],230)
    def test_manual_job_does_not_get_template_id(self):
        row={'id':JOB,'status':'completed','credits':230,'duration_ms':22570,'resolution':'720p','outfit_name':'Custom video outfit'}
        self.assertIsNone(v.response(row)['template_id'])
    def test_catalog_reference(self):
        with patch.object(v.wardrobe,'get_item',return_value={'id':JOB,'name':'Formal outfit'}):
            s=v.settings(dict(BASE,custom_outfit='',outfit_id=JOB),'t',RATES)
            self.assertIn('@Image1',v.prompt_for(s)); self.assertIn('original voice',v.prompt_for(s))
    def test_safe_media_url(self):
        self.assertEqual(v.safe_result_url('https://v3b.fal.media/files/test.mp4'),'https://v3b.fal.media/files/test.mp4')
        for bad in ['http://v3b.fal.media/a','https://evil.invalid/a','https://fal.media.evil.invalid/a','https://u:p@v3b.fal.media/a']:
            with self.assertRaises(ValueError):v.safe_result_url(bad)
    def test_existing_job_no_resubmit(self):
        row={'id':JOB,'status':'queued','credits':230,'duration_ms':22570,'resolution':'720p'}
        with patch.object(v,'get_job',return_value=row),patch.object(v,'provider_request') as provider,patch.object(v.wardrobe,'call') as db:
            self.assertEqual(v.start(Handler(),'token',UID,RATES)['status'],'queued');provider.assert_not_called();db.assert_not_called()
    def test_consent_required_before_upload_or_reservation(self):
        with patch.object(v,'get_job',return_value=None),patch.object(v.wardrobe,'call') as db:
            with self.assertRaises(v.Problem):v.start(Handler(dict(BASE,rights_confirmed=False)),'token',UID,RATES)
            db.assert_not_called()
    def test_bad_quote_rejected_before_reserve(self):
        with patch.object(v,'get_job',return_value=None),patch.object(v.wardrobe,'call') as db:
            with self.assertRaises(v.Problem):v.start(Handler(dict(BASE,credits=1)),'token',UID,RATES)
            db.assert_not_called()
    def test_wrong_duration_not_charged(self):
        with patch.object(v,'get_job',return_value=None),patch.object(v,'probe',return_value=10000),patch.object(v.wardrobe,'call') as db:
            with self.assertRaises(v.Problem):v.start(Handler(),'token',UID,RATES)
            db.assert_not_called()
    def test_submit_full_video_with_unchanged_audio(self):
        row={'id':JOB,'status':'queued','credits':230,'duration_ms':22570,'resolution':'720p'}
        fake=types.SimpleNamespace(upload_file=MagicMock(return_value='https://v3b.fal.media/source.mp4'))
        with patch.dict(sys.modules,{'fal_client':fake}),patch.object(v,'get_job',side_effect=[None,row]),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved') as db,patch.object(v,'provider_request',return_value={'request_id':JOB}) as provider,patch.object(v,'patch_job') as patchjob:
            self.assertEqual(v.start(Handler(),'token',UID,RATES)['status'],'queued')
            params=provider.call_args.args[1]; self.assertTrue(params['keep_audio']);self.assertNotIn('duration',params);self.assertEqual(params['resolution'],'720p');self.assertIn('black silk',params['prompt'])
            self.assertEqual(db.call_args_list[0].kwargs['data']['p_cost'],230);patchjob.assert_called_once()
    def test_provider_timeout_does_not_refund_or_retry(self):
        row={'id':JOB,'status':'submission_unknown','credits':230,'duration_ms':22570,'resolution':'720p'}
        fake=types.SimpleNamespace(upload_file=MagicMock(return_value='https://v3b.fal.media/source.mp4'))
        with patch.dict(sys.modules,{'fal_client':fake}),patch.object(v,'get_job',side_effect=[None,row]),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved'),patch.object(v,'provider_request',side_effect=TimeoutError()) as provider,patch.object(v,'patch_job') as patchjob,patch.object(v,'finish') as finish:
            self.assertEqual(v.start(Handler(),'token',UID,RATES)['status'],'submission_unknown');provider.assert_called_once();finish.assert_not_called();patchjob.assert_called_once()
    def test_upload_failure_refunds_without_inference(self):
        fake=types.SimpleNamespace(upload_file=MagicMock(side_effect=OSError()))
        with patch.dict(sys.modules,{'fal_client':fake}),patch.object(v,'get_job',return_value=None),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved'),patch.object(v,'provider_request') as provider,patch.object(v,'finish') as finish:
            with self.assertRaises(v.Problem):v.start(Handler(),'token',UID,RATES)
            finish.assert_called_once_with(UID,JOB,False);provider.assert_not_called()
    def test_result_retrieval_uses_canonical_queue_and_settles(self):
        row={'id':JOB,'status':'queued','credits':230,'duration_ms':22570,'resolution':'720p','provider_request_id':JOB}
        completed=dict(row,status='completed',result_url='https://v3b.fal.media/result.mp4')
        with patch.object(v,'provider_request',side_effect=[{'status':'COMPLETED'},{'video':{'url':completed['result_url']}}]) as provider,patch.object(v,'get_job',return_value=completed),patch.object(v,'patch_job'),patch.object(v,'finish') as finish:
            self.assertEqual(v.refresh(UID,row)['video_url'],completed['result_url']);finish.assert_called_once_with(UID,JOB,True,completed['result_url']);self.assertEqual(provider.call_args_list[0].args[0],v.QUEUE+'/requests/'+JOB+'/status')
    def test_budget_uses_conservative_rate_and_shared_rpc(self):
        s=v.settings(BASE,'token',RATES)
        with patch.dict(os.environ,{},clear=True),patch.object(v.wardrobe,'call',return_value='reserved') as db:
            self.assertEqual(v.reserve_provider_budget(JOB,s),'reserved')
            self.assertEqual(db.call_args.kwargs['data'],{'p_job':JOB,'p_cost_milli':4324,'p_day_limit_milli':25000,'p_month_limit_milli':250000})
    def test_invalid_or_zero_budget_fails_closed(self):
        s=v.settings(BASE,'token',RATES)
        for env in [{'PROLENS_VIDEO_DAILY_BUDGET_MILLI_USD':'0'},{'PROLENS_VIDEO_DAILY_BUDGET_MILLI_USD':'bad'},{'PROLENS_VIDEO_MONTHLY_BUDGET_MILLI_USD':'10'}]:
            with patch.dict(os.environ,env,clear=True),patch.object(v.wardrobe,'call') as db:
                self.assertEqual(v.reserve_provider_budget(JOB,s),'blocked');db.assert_not_called()
    def test_rejected_budget_never_uploads_or_calls_provider(self):
        fake=types.SimpleNamespace(upload_file=MagicMock())
        with patch.dict(sys.modules,{'fal_client':fake}),patch.object(v,'get_job',return_value=None),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved'),patch.object(v,'reserve_provider_budget',return_value='blocked'),patch.object(v,'provider_request') as provider,patch.object(v,'finish') as finish:
            with self.assertRaises(v.Problem) as e:v.start(Handler(),'token',UID,RATES)
            self.assertEqual(e.exception.status,429);finish.assert_called_once_with(UID,JOB,False);provider.assert_not_called();fake.upload_file.assert_not_called()
    def test_budget_database_failure_never_submits(self):
        with patch.object(v,'get_job',return_value=None),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved'),patch.object(v,'reserve_provider_budget',side_effect=OSError()),patch.object(v,'provider_request') as provider,patch.object(v,'finish') as finish:
            with self.assertRaises(v.Problem) as e:v.start(Handler(),'token',UID,RATES)
            self.assertEqual(e.exception.status,503);finish.assert_called_once_with(UID,JOB,False);provider.assert_not_called()
    def test_provider_definite_rejection_releases_budget_but_timeout_does_not(self):
        fake=types.SimpleNamespace(upload_file=MagicMock(return_value='https://v3b.fal.media/source.mp4'))
        error=urllib.error.HTTPError('https://queue.fal.run',403,'error',{},None)
        with patch.dict(sys.modules,{'fal_client':fake}),patch.object(v,'get_job',return_value=None),patch.object(v,'probe',return_value=22570),patch.object(v.wardrobe,'call',return_value='reserved'),patch.object(v,'provider_request',side_effect=error),patch.object(v,'release_provider_budget') as release,patch.object(v,'finish') as finish:
            with self.assertRaises(v.Problem) as e:v.start(Handler(),'token',UID,RATES)
            self.assertEqual(e.exception.status,503);finish.assert_called_once_with(UID,JOB,False);release.assert_called_once_with(JOB)
if __name__=='__main__':unittest.main()
