import base64, io, json, os, shutil, subprocess, sys, tempfile, types, unittest, urllib.error, uuid
from pathlib import Path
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
            self.assertEqual(db.call_args.kwargs['data']['p_cost'],230);patchjob.assert_called_once()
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

@unittest.skipUnless(shutil.which("ffmpeg") and shutil.which("ffprobe"), "FFmpeg required for real-media QA")
class RealMediaTests(unittest.TestCase):
    """Generated media only; never sends customer footage or calls a paid provider."""
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory(prefix="prolens-media-test-")
        cls.addClassCleanup(cls.temp.cleanup)
        cls.valid = cls.make_clip("valid", "720x1280", 30, 3.2)
        cls.short = cls.make_clip("short", "720x1280", 30, 2.0)
        cls.small = cls.make_clip("small", "640x360", 30, 3.2)
        cls.slow = cls.make_clip("slow", "720x1280", 15, 3.2)

    @classmethod
    def make_clip(cls, name, size, fps, seconds):
        path = Path(cls.temp.name) / (name + ".mp4")
        subprocess.run([
            "ffmpeg", "-hide_banner", "-loglevel", "error", "-nostdin",
            "-f", "lavfi", "-i", f"color=c=blue:s={size}:r={fps}",
            "-f", "lavfi", "-i", "sine=frequency=440:sample_rate=48000",
            "-t", str(seconds), "-c:v", "libx264", "-preset", "ultrafast",
            "-threads", "2", "-pix_fmt", "yuv420p", "-c:a", "aac",
            "-movflags", "+faststart", str(path)
        ], check=True, timeout=30, capture_output=True)
        return path

    def test_real_portrait_h264_aac_probe(self):
        self.assertEqual(v.probe(str(self.valid)), 3200)

    def test_real_invalid_clips_rejected(self):
        for path in (self.short, self.small, self.slow):
            with self.subTest(path=path.name), self.assertRaises(v.Problem) as err:
                v.probe(str(path))
            self.assertEqual(err.exception.status, 400)

    def test_real_full_clip_enters_provider_once_without_trimming(self):
        content = self.valid.read_bytes()
        row = {"id": JOB, "status": "queued", "credits": 40,
               "duration_ms": 3200, "resolution": "720p"}
        def upload(path):
            self.assertEqual(Path(path).read_bytes(), content)
            return "https://v3b.fal.media/test.mp4"
        fake = types.SimpleNamespace(upload_file=MagicMock(side_effect=upload))
        with patch.dict(sys.modules, {"fal_client": fake}), \
             patch.object(v, "get_job", side_effect=[None, row]), \
             patch.object(v.wardrobe, "call", return_value="reserved") as db, \
             patch.object(v, "provider_request", return_value={"request_id": JOB}) as provider, \
             patch.object(v, "patch_job"):
            result = v.start(Handler(dict(BASE, duration_ms=3200, credits=40), content),
                             "token", UID, RATES)
            self.assertEqual(result["status"], "queued")
            self.assertEqual(db.call_args.kwargs["data"]["p_cost"], 40)
            provider.assert_called_once()
            self.assertTrue(provider.call_args.args[1]["keep_audio"])
            self.assertNotIn("duration", provider.call_args.args[1])
            fake.upload_file.assert_called_once()

    def test_real_clip_quoted_too_short_is_not_charged(self):
        content = self.valid.read_bytes()
        with patch.object(v, "get_job", return_value=None), \
             patch.object(v.wardrobe, "call") as db, \
             patch.object(v, "provider_request") as provider:
            with self.assertRaises(v.Problem) as err:
                v.start(Handler(dict(BASE, duration_ms=3000, credits=30), content),
                        "token", UID, RATES)
            self.assertEqual(err.exception.status, 409)
            db.assert_not_called()
            provider.assert_not_called()

if __name__=='__main__':unittest.main()

