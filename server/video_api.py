"""Opt-in, authenticated Kling video wardrobe API. Never expose the fal key to Android."""
import base64
import binascii
import json
import math
import os
import re
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

import wardrobe_api as wardrobe
from wardrobe_api import Problem

MODEL = "kling/v4/video-to-video/edit"
QUEUE = "https://queue.fal.run/kling/v4"
MAX_VIDEO = 90 * 1024 * 1024
MAX_JSON = 8192
MAX_MS = 30000
MAX_INFLIGHT = threading.BoundedSemaphore(2)

class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

PROVIDER_OPENER=urllib.request.build_opener(_NoRedirect())
SCENES = {
    "original": "Keep the exact original background, props, lighting and camera framing.",
    "luxury_cafe": "Change only the environment to a refined luxury cafe, maintaining the original camera angles, seat and all subject motion.",
    "executive": "Change the environment to a tasteful modern executive lounge; keep the subject's posture, motion and camera perspective.",
    "rooftop": "Change the environment to an elegant city rooftop at golden hour, retaining the subject's original motion and camera perspective.",
}
RATES = {"720p": 188, "1080p": 282}  # estimated provider cost in thousandths of USD / full source second


def config():
    enabled = os.getenv("PROLENS_ENABLE_VIDEO_AI", "false").lower() == "true"
    rates = {}
    try:
        for key in RATES:
            credits = int(os.getenv("PROLENS_VIDEO_CREDITS_PER_SECOND_" + key.upper(), "0"))
            if not 1 <= credits <= 10000:
                raise ValueError()
            rates[key] = credits
    except ValueError:
        rates = {}
    return enabled and bool(os.getenv("FAL_KEY")) and bool(rates), rates


def pilot_allowed(uid):
    """Fail closed: only explicitly configured, authenticated Supabase users can spend fal credits."""
    ids = {value.strip().lower() for value in os.getenv("PROLENS_VIDEO_TEST_USER_IDS", "").split(",") if value.strip()}
    return isinstance(uid, str) and uid.lower() in ids


def require_ready(uid):
    ready, rates = config()
    if not ready or not pilot_allowed(uid):
        raise Problem(503, "AI Video Wardrobe is not activated for your account yet")
    return rates


def job_uuid(value):
    try:
        return str(uuid.UUID(str(value)))
    except (TypeError, ValueError, AttributeError):
        raise Problem(400, "Invalid video job ID")


def settings(data, token, rates):
    ms = data.get("duration_ms")
    resolution = data.get("resolution")
    scene = data.get("scene", "original")
    if type(ms) is not int or not 3000 <= ms <= MAX_MS:
        raise Problem(400, "Choose a complete video from 3 to 30 seconds; no automatic trimming")
    if resolution not in rates or scene not in SCENES:
        raise Problem(400, "Invalid quality or scene preset")
    outfit_id = data.get("outfit_id") or None
    custom = data.get("custom_outfit", "")
    if not isinstance(custom, str) or len(custom) > 500:
        raise Problem(400, "Outfit description must be at most 500 characters")
    custom = custom.strip()
    if bool(outfit_id) == bool(custom):
        raise Problem(400, "Choose one wardrobe outfit or enter a custom outfit")
    item = wardrobe.get_item(outfit_id, token) if outfit_id else None
    seconds = math.ceil(ms / 1000)
    return {"duration_ms": ms, "resolution": resolution, "scene": scene,
            "item": item, "custom": custom, "credits": seconds * rates[resolution],
            "estimated_provider_usd": round(seconds * RATES[resolution] / 1000, 3)}


def json_body(h):
    length = int(h.headers.get("Content-Length", "0"))
    if not 0 < length <= MAX_JSON:
        raise Problem(413, "Invalid request size")
    obj = json.loads(h.rfile.read(length))
    if not isinstance(obj, dict):
        raise Problem(400, "Invalid JSON")
    return obj


def upload_metadata(h):
    raw = h.headers.get("X-ProLens-Video-Meta", "")
    if not raw or len(raw) > 12000:
        raise Problem(400, "Video request metadata required")
    try:
        obj = json.loads(base64.b64decode(raw, validate=True))
        if not isinstance(obj, dict):
            raise ValueError()
        return obj
    except (ValueError, binascii.Error):
        raise Problem(400, "Invalid video metadata")


def get_job(uid, ident):
    rows = wardrobe.call("/rest/v1/prolens_video_jobs?select=*&user_id=eq."+uid+"&id=eq."+ident, admin=True)
    return rows[0] if rows else None


def patch_job(uid, ident, data, expected=None):
    path = "/rest/v1/prolens_video_jobs?id=eq."+ident+"&user_id=eq."+uid
    if expected:
        path += "&status=eq."+expected
    return wardrobe.call(path, method="PATCH", admin=True, data=data, prefer="return=representation")


def finish(uid, ident, success, url=None):
    wardrobe.call("/rest/v1/rpc/prolens_finish_video", method="POST", admin=True,
                  data={"p_user":uid,"p_job":ident,"p_success":success,"p_url":url})


def safe_result_url(value):
    if not isinstance(value, str) or len(value) > 3000:
        raise ValueError("invalid output URL")
    p = urllib.parse.urlsplit(value)
    if p.scheme != "https" or not p.hostname or not p.hostname.endswith(".fal.media") or p.username or p.password or p.port not in (None,443):
        raise ValueError("invalid output URL")
    return value


def response(row):
    return {"id":row["id"],"status":row["status"],"credits":row["credits"],
            "duration_ms":row["duration_ms"],"resolution":row["resolution"],
            "outfit_name":row.get("outfit_name","Video outfit"),"created_at":row.get("created_at"),
            "video_url":row.get("result_url") if row["status"] == "completed" else None,
            "message":"Submission needs review; do not submit another job for this video." if row["status"] in ("submitting","submission_unknown") else None}


def provider_request(path, payload=None):
    # No user-supplied URL, API key or queue endpoint is accepted.
    req = urllib.request.Request(path, data=json.dumps(payload).encode() if payload is not None else None,
        headers={"Authorization":"Key "+os.environ["FAL_KEY"],"Content-Type":"application/json",
                 "X-Fal-Object-Lifecycle-Preference":json.dumps({"expiration_duration_seconds":86400})},
        method="POST" if payload is not None else "GET")
    with PROVIDER_OPENER.open(req, timeout=30) as r:
        raw = r.read(1024*1024+1)
    if len(raw)>1024*1024:
        raise ValueError("oversize provider response")
    return json.loads(raw)


def provider_id(value):
    if not isinstance(value,str) or not re.fullmatch(r"[A-Za-z0-9-]{10,100}",value):
        raise ValueError("invalid provider request ID")
    return value


def probe(path):
    try:
        out = subprocess.run(["ffprobe","-v","error","-show_entries","format=duration,format_name:stream=codec_type,width,height,avg_frame_rate","-of","json",path],capture_output=True,check=True,timeout=15)
        info = json.loads(out.stdout)
        if "mp4" not in info["format"]["format_name"]:
            raise ValueError()
        duration = round(float(info["format"]["duration"])*1000)
        video = next(s for s in info["streams"] if s["codec_type"]=="video")
        w,h = int(video["width"]),int(video["height"])
        a,b = map(int,video["avg_frame_rate"].split("/"))
        if not 3000 <= duration <= MAX_MS+50 or not (700<=w<=4553 and 700<=h<=4553) or not 0.4<=w/h<=2.5 or not 23.9<=a/b<=60.05:
            raise ValueError()
        return min(duration,MAX_MS)
    except (ValueError, KeyError, TypeError, StopIteration, ZeroDivisionError, OSError, subprocess.SubprocessError):
        raise Problem(400,"Invalid video: use MP4, 3–30 seconds, 24–60 fps, minimum 700 pixels per side")


def prompt_for(s):
    if s["item"]:
        outfit = "Replace only the visible clothing with the actual garment in @Image1: match its cut, colors, fabric and pattern. Do not copy a person from the clothing reference."
    else:
        outfit = "Replace the subject's visible clothing with this outfit description: " + s["custom"]
    return ("Edit @Video1 as a realistic wardrobe change. " + outfit + " " + SCENES[s["scene"]] +
        " Preserve the person's recognizable identity, natural complexion, age, facial geometry, body proportions, expression, lip movements, hands, posture, exact action timing and original voice. Do not change face, add people, text or music. Keep the same video duration and camera motion. Clothing must remain consistent across frames with natural folds and realistic lighting.")


def start(h, token, uid, rates):
    data = upload_metadata(h)
    ident = job_uuid(data.get("job_id"))
    old = get_job(uid, ident)
    if old:
        # No paid retry after an uncertain or lost network response.
        return response(old)
    if data.get("rights_confirmed") is not True:
        raise Problem(400,"Permission to send video and references to fal is required")
    s = settings(data,token,rates)
    if type(data.get("credits")) is not int or data["credits"] != s["credits"]:
        raise Problem(409,"Credit quote changed; refresh before generating")
    length = int(h.headers.get("Content-Length","0"))
    if not 0<length<=MAX_VIDEO or h.headers.get("Content-Type","").split(";")[0]!="video/mp4":
        raise Problem(413,"Video upload must be MP4 and under 90 MB; compress without trimming")
    if not MAX_INFLIGHT.acquire(blocking=False):
        raise Problem(429,"Video processing is busy; try again later")
    temp = None
    try:
        fd,temp=tempfile.mkstemp(suffix=".mp4",prefix="prolens-")
        with os.fdopen(fd,"wb") as out:
            remaining=length
            while remaining:
                chunk=h.rfile.read(min(1024*1024,remaining))
                if not chunk:
                    raise Problem(400,"Video upload interrupted")
                out.write(chunk); remaining-=len(chunk)
        actual=probe(temp)
        if abs(actual-s["duration_ms"])>250 or math.ceil(actual/1000)>math.ceil(s["duration_ms"]/1000):
            raise Problem(409,"Video duration differs from the quote; refresh before generating")
        garment = None
        if s["item"]:
            garment=wardrobe.call("/storage/v1/object/authenticated/"+wardrobe.BUCKET+"/"+s["item"]["image_path"],token,binary=True)
            if not garment.startswith(b"\xff\xd8\xff") or len(garment)>wardrobe.MAX_IMAGE:
                raise Problem(400,"Invalid garment reference")
        reserved=wardrobe.call("/rest/v1/rpc/prolens_reserve_video",method="POST",admin=True,data={
            "p_user":uid,"p_job":ident,"p_outfit":s["item"]["id"] if s["item"] else None,
            "p_name":s["item"]["name"] if s["item"] else "Custom video outfit","p_cost":s["credits"],
            "p_ms":s["duration_ms"],"p_resolution":s["resolution"],"p_scene":s["scene"]})
        if reserved == "existing":
            return response(get_job(uid,ident))
        if reserved != "reserved":
            raise Problem(402,"Active membership, outfit license and sufficient credits are required")
        try:
            import fal_client
            video_url=safe_result_url(fal_client.upload_file(temp))
            inputs={"video_url":video_url,"prompt":prompt_for(s),"keep_audio":True,"resolution":s["resolution"],"aspect_ratio":"auto"}
            # Omit duration: the model follows source duration; never truncate or round it down.
            if garment:
                inputs["image_urls"]=[safe_result_url(fal_client.upload(garment,"image/jpeg"))]
        except Exception:
            # Definitely before inference submission, safe to refund.
            finish(uid,ident,False)
            raise Problem(502,"Video upload to AI provider failed; reserved credits refunded")
        try:
            accepted=provider_request("https://queue.fal.run/"+MODEL,inputs)
            request_id=provider_id(accepted["request_id"])
        except urllib.error.HTTPError as exc:
            if exc.code in (400,401,403,404,422,429):
                finish(uid,ident,False)
                raise Problem(502,"AI provider rejected the generation; reserved credits refunded")
            patch_job(uid,ident,{"status":"submission_unknown"},"submitting")
            return response(get_job(uid,ident))
        except Exception:
            patch_job(uid,ident,{"status":"submission_unknown"},"submitting")
            return response(get_job(uid,ident))
        # Persist the provider handle before handing off. No inference resubmission on errors.
        patch_job(uid,ident,{"status":"queued","provider_request_id":request_id},"submitting")
        return response(get_job(uid,ident))
    finally:
        if temp:
            try: os.unlink(temp)
            except OSError: pass
        MAX_INFLIGHT.release()


def refresh(uid,row):
    if row["status"] not in ("queued","processing"):
        return response(row)
    rid=provider_id(row["provider_request_id"])
    url=QUEUE+"/requests/"+rid
    try:
        # Timestamp the attempt so recurring reconciliation remains fair across jobs.
        patch_job(uid,row["id"],{"last_checked_at":time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime())},row["status"])
        status=provider_request(url+"/status").get("status")
        if status in ("IN_QUEUE","IN_PROGRESS"):
            if row["status"]=="queued" and status=="IN_PROGRESS":
                patch_job(uid,row["id"],{"status":"processing"},"queued")
        elif status=="COMPLETED":
            result=provider_request(url)
            video=safe_result_url(result["video"]["url"])
            finish(uid,row["id"],True,video)
        elif status in ("FAILED","CANCELLED"):
            finish(uid,row["id"],False)
        return response(get_job(uid,row["id"]))
    except urllib.error.HTTPError as exc:
        # A completed result with a validation/failure response is definite; a timeout/404 is not.
        if exc.code==422 and 'status' in locals() and status=="COMPLETED":
            finish(uid,row["id"],False)
            return response(get_job(uid,row["id"]))
        raise Problem(502,"AI provider temporarily unavailable; refresh the same job")
    except (urllib.error.URLError,TimeoutError,ValueError,KeyError,TypeError):
        raise Problem(502,"AI provider temporarily unavailable; refresh the same job")


def handle(h):
    path=urllib.parse.urlsplit(h.path)
    if not path.path.startswith("/v1/video/"):
        return False
    try:
        if not wardrobe.URL.startswith("https://") or not wardrobe.ANON or not wardrobe.SERVICE:
            raise Problem(503,"Account service is not configured")
        token,uid=wardrobe.auth(h)
        if path.path=="/v1/video/config" and h.command=="GET":
            ready,rates=config()
            h.reply(200,{"enabled":ready and pilot_allowed(uid),"max_duration_ms":MAX_MS,"model":MODEL,"rates":rates,"scenes":list(SCENES)})
        elif path.path=="/v1/video/quote" and h.command=="POST":
            s=settings(json_body(h),token,require_ready(uid))
            h.reply(200,{"credits":s["credits"],"duration_ms":s["duration_ms"],"estimated_provider_usd":s["estimated_provider_usd"]})
        elif path.path=="/v1/video/start" and h.command=="POST":
            h.reply(200,start(h,token,uid,require_ready(uid)))
        elif path.path=="/v1/video/status" and h.command=="GET":
            ident=job_uuid(urllib.parse.parse_qs(path.query).get("id",[None])[0]);row=get_job(uid,ident)
            if not row: raise Problem(404,"Video job not found")
            h.reply(200,refresh(uid,row))
        elif path.path=="/v1/video/history" and h.command=="GET":
            rows=wardrobe.call("/rest/v1/prolens_video_jobs?select=*&user_id=eq."+uid+"&order=created_at.desc&limit=30",admin=True)
            h.reply(200,{"jobs":[response(r) for r in rows]})
        else: raise Problem(404,"Video endpoint not found")
    except Problem as e:
        h.reply(e.status,{"error":e.message})
    except (ValueError,KeyError,TypeError,TimeoutError,OSError):
        h.reply(400,{"error":"Invalid video request"})
    return True


def reconciler():
    """Settle persisted jobs even when phone is closed; never start a new inference."""
    while True:
        try:
            if config()[0] and wardrobe.SERVICE:
                rows=wardrobe.call("/rest/v1/prolens_video_jobs?select=*&status=in.(queued,processing)&order=last_checked_at.asc.nullsfirst&limit=12",admin=True)
                for row in rows:
                    try: refresh(row["user_id"],row)
                    except (Problem,ValueError,KeyError,TypeError): pass
        except Exception:
            # Log only generic state; no video links, account IDs, prompts or keys.
            print(json.dumps({"event":"video_reconcile_deferred"}),flush=True)
        time.sleep(30)

def launch_reconciler():
    if config()[0]:
        threading.Thread(target=reconciler,daemon=True,name="prolens-video-reconciler").start()
