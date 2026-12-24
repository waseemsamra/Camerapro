"""Private, single-tester ProLens generative style proof of concept.
Run only on a trusted machine behind an authenticated HTTPS reverse proxy.
Not a public production service; never expose this directly to the internet.
Set OPENAI_API_KEY, PROLENS_TEST_TOKEN (>=24 random chars) and optionally
PROLENS_MAX_EDITS (default 5 per server lifetime), PROLENS_IMAGE_MODEL.
No uploaded images or results are written to disk by this process.
"""
import wardrobe_api
import payment_api
import marketplace_api
import social_api
import filter_api
import video_api
import base64
import binascii
import hmac
import json
import os
import threading
import time
import uuid
import urllib.request
import urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PROMPT_VERSION = "portrait-v3-50-styles"
# Single server-owned collection; only display metadata is mirrored in Android.
from pathlib import Path
STYLE_CATALOG = json.loads(Path(__file__).with_name("style_catalog.json").read_text(encoding="utf-8"))
STYLES = {style["id"]: style["prompt"] for style in STYLE_CATALOG}
if len(STYLE_CATALOG) != 50 or len(STYLES) != 50:
    raise RuntimeError("Style catalog must contain 50 unique styles")
IDENTITY = ("Edit the supplied photograph rather than replacing the subject. Preserve the person's "
            "recognizable identity, natural skin tone, facial geometry, eye shape and color, "
            "distinctive marks, expression, natural age, hair and beard color and body proportions. "
            "Preserve glasses if present; reduce glare conservatively. Correct unnatural colored "
            "light before beautifying. Use professional photographic lighting, gentle skin refinement "
            "and natural texture, not plastic smoothing. No skin whitening, fabricated brand logos, "
            "extra people, or text. The result should look like a real photograph of the same person. "
            "For group images preserve every person's identity and count; do not apply a single-person crop.")
MAX_BODY = 8 * 1024 * 1024
MAX_RESPONSE = 20 * 1024 * 1024
KEY = os.environ.get("OPENAI_API_KEY", "")
TOKEN = os.environ.get("PROLENS_TEST_TOKEN", "")
MODEL = os.environ.get("PROLENS_IMAGE_MODEL", "gpt-image-2.5-sunburst")
MAX_EDITS = int(os.environ.get("PROLENS_MAX_EDITS", "5"))
ENABLED = os.environ.get("PROLENS_ENABLE_AI", "false").lower() == "true"
lock = threading.Lock()
used = 0

def style_account_allowed(uid):
    allowed = {v.strip().lower() for v in os.getenv("PROLENS_ADMIN_STYLE_USER_IDS", "").split(",") if v.strip()}
    return isinstance(uid, str) and uid.lower() in allowed


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def reply(self, status, payload):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def setup(self):
        super().setup()
        self.connection.settimeout(20)

    def authorize_style_account(self):
        try:
            _, uid = wardrobe_api.auth(self)
            if not style_account_allowed(uid):
                raise wardrobe_api.Problem(403, "AI Styles are not enabled for this account yet")
            return True
        except wardrobe_api.Problem as e:
            self.reply(e.status, {"error": "Sign in again to ProLens" if e.status == 401 else e.message})
            return False
        except (ValueError, KeyError, TypeError, OSError):
            self.reply(503, {"error": "Account service temporarily unavailable"})
            return False

    def do_GET(self):
        if video_api.handle(self): return
        if filter_api.handle(self): return
        if social_api.handle(self): return
        if marketplace_api.handle(self): return
        if payment_api.handle(self): return
        if wardrobe_api.handle(self): return
        if self.path == "/health":
            return self.reply(200, {"status": "ok", "service": "prolens-ai", "version": "1", "ai_enabled": ENABLED})
        if self.path in ("/v1/status", "/v1/style/account/status"):
            if self.path == "/v1/style/account/status":
                if not self.authorize_style_account(): return
            elif not TOKEN or not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + TOKEN):
                return self.reply(401, {"error": "Unauthorized"})
            return self.reply(200, {"status": "ok", "ai_enabled": ENABLED, "key_configured": bool(KEY), "model": MODEL, "remaining_test_requests": max(0, MAX_EDITS - used), "style_count": len(STYLES), "style_ids": list(STYLES), "prompt_version": PROMPT_VERSION})
        return self.reply(404, {"error": "Not found"})

    def do_POST(self):
        if video_api.handle(self): return
        if filter_api.handle(self): return
        if social_api.handle(self): return
        if marketplace_api.handle(self): return
        if payment_api.handle(self): return
        if wardrobe_api.handle(self): return
        global used
        if self.path not in ("/v1/style", "/v1/style/account/edit"):
            return self.reply(404, {"error": "Not found"})
        if self.path == "/v1/style/account/edit":
            if not self.authorize_style_account(): return
        elif not TOKEN or not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + TOKEN):
            return self.reply(401, {"error": "Unauthorized"})
        if not ENABLED or not KEY:
            return self.reply(503, {"error": "AI disabled for foundation testing"})
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= MAX_BODY:
                return self.reply(413, {"error": "Invalid input size"})
            payload = json.loads(self.rfile.read(size))
            style = payload["style"]
            photo = payload["image"]
            if not isinstance(style, str) or style not in STYLES or not isinstance(photo, str):
                raise ValueError("invalid style")
            raw = base64.b64decode(photo, validate=True)
            if len(raw) < 10 or not raw.startswith(b"\xff\xd8\xff"):
                raise ValueError("JPEG required")
        except (ValueError, KeyError, TypeError, binascii.Error, TimeoutError):
            return self.reply(400, {"error": "Invalid style or image"})
        with lock:
            if used >= MAX_EDITS:
                return self.reply(429, {"error": "Test edit limit reached"})
            used += 1  # Reserve a request even if upstream fails; never automatically retry paid calls.
        request_id = uuid.uuid4().hex
        started = time.monotonic()
        print(json.dumps({"event": "style_started", "id": request_id, "style": style, "prompt_version": PROMPT_VERSION}), flush=True)
        fields = {
            "model": MODEL,
            "prompt": IDENTITY + "\n" + STYLES[style],
            "quality": "high",
            "size": "1024x1536",
            "output_format": "jpeg",
            "n": "1",
        }
        boundary = "prolens-" + uuid.uuid4().hex
        parts = []
        for name, value in fields.items():
            parts.append(("--" + boundary + "\r\n"
                          + 'Content-Disposition: form-data; name="' + name + '"\r\n\r\n'
                          + value + "\r\n").encode("utf-8"))
        parts.append(("--" + boundary + "\r\n"
                      + 'Content-Disposition: form-data; name="image[]"; filename="portrait.jpg"\r\n'
                      + "Content-Type: image/jpeg\r\n\r\n").encode("ascii"))
        parts.extend([raw, b"\r\n", ("--" + boundary + "--\r\n").encode("ascii")])
        req = urllib.request.Request(
            "https://api.openai.com/v1/images/edits",
            data=b"".join(parts),
            headers={"Authorization": "Bearer " + KEY,
                     "Content-Type": "multipart/form-data; boundary=" + boundary},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=155) as response:
                body = response.read(MAX_RESPONSE + 1)
            if len(body) > MAX_RESPONSE:
                raise ValueError("oversize output")
            provider_data = json.loads(body)
            result = provider_data["data"][0]["b64_json"]
            if not isinstance(result, str) or len(result) > MAX_RESPONSE:
                raise ValueError("invalid output")
        except urllib.error.HTTPError as exc:
            print(json.dumps({"event": "style_failed", "id": request_id, "provider_status": exc.code, "elapsed_ms": round((time.monotonic()-started)*1000)}), flush=True)
            return self.reply(502, {"error": "Image provider rejected request", "provider_status": exc.code})
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError, IndexError, TypeError):
            return self.reply(502, {"error": "Image provider unavailable"})
        elapsed_ms = round((time.monotonic()-started)*1000)
        with lock:
            remaining = max(0, MAX_EDITS - used)
        usage = provider_data.get("usage", {})
        counts = {k: usage[k] for k in ("input_tokens", "output_tokens", "total_tokens") if isinstance(usage, dict) and isinstance(usage.get(k), int)}
        print(json.dumps({"event": "style_completed", "id": request_id, "style": style, "elapsed_ms": elapsed_ms, "usage": counts, "prompt_version": PROMPT_VERSION}), flush=True)
        return self.reply(200, {"image": result, "style": style, "generated": True, "request_id": request_id, "elapsed_ms": elapsed_ms, "remaining_test_requests": remaining, "prompt_version": PROMPT_VERSION})

if __name__ == "__main__":
    if not 1 <= MAX_EDITS <= 100 or (ENABLED and (not KEY or len(TOKEN) < 24 or TOKEN.startswith("sk-"))):
        raise SystemExit("Configure server API key, distinct private test token, and edit limit.")
    video_api.launch_reconciler()
    ThreadingHTTPServer((os.environ.get("HOST", "0.0.0.0"), int(os.environ.get("PORT", "8080"))), Handler).serve_forever()

