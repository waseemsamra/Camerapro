"""Private, single-tester ProLens generative style proof of concept.
Run only on a trusted machine behind an authenticated HTTPS reverse proxy.
Not a public production service; never expose this directly to the internet.
Set OPENAI_API_KEY, PROLENS_TEST_TOKEN (>=24 random chars) and optionally
PROLENS_MAX_EDITS (default 5 per server lifetime), PROLENS_IMAGE_MODEL.
No uploaded images or results are written to disk by this process.
"""
import base64
import binascii
import hmac
import json
import os
import threading
import uuid
import urllib.request
import urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

STYLES = {
    "natural": "Retouch the portrait with natural professional lighting, subtle texture refinement and soft under-eye shadows. Keep clothes and background unchanged.",
    "luxury": "Create a high-end editorial executive portrait with tasteful tailored clothes, sophisticated grooming, clean studio surroundings and flattering lighting.",
    "glow": "Create a premium lifestyle creator portrait, radiant but natural skin texture, elegant lighting and contemporary styling.",
    "timeless": "Refine the portrait with gentle visible line softening and refreshed lighting, retaining recognizable age and natural texture. Do not change the apparent age drastically.",
    "fashion": "Create an elegant fashion editorial portrait with tasteful modern clothing and a sophisticated studio environment.",
    "cinematic": "Create a film-star-inspired cinematic portrait with controlled dramatic lighting, sophisticated clothing and a refined backdrop; do not imitate any specific real person.",
    "arabian": "Create an elegant luxury portrait with tasteful modest clothing and a contemporary Arabian-inspired architectural backdrop.",
    "travel": "Create a refined travel editorial portrait with elegant resort clothing and a scenic luxury resort background.",
}
IDENTITY = ("Edit the provided photograph, retaining the person's recognizable facial identity, "
            "natural complexion, facial proportions, body proportions and expression. Preserve "
            "glasses and distinctive features where possible. No skin whitening, artificial "
            "plastic texture, extra people, invented brand logos, or text. Aim for a realistic "
            "professional photograph, not a different person.")
MAX_BODY = 8 * 1024 * 1024
MAX_RESPONSE = 20 * 1024 * 1024
KEY = os.environ.get("OPENAI_API_KEY", "")
TOKEN = os.environ.get("PROLENS_TEST_TOKEN", "")
MODEL = os.environ.get("PROLENS_IMAGE_MODEL", "gpt-image-2.5-sunburst")
MAX_EDITS = int(os.environ.get("PROLENS_MAX_EDITS", "5"))
ENABLED = os.environ.get("PROLENS_ENABLE_AI", "false").lower() == "true"
lock = threading.Lock()
used = 0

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

    def do_GET(self):
        if self.path == "/health":
            return self.reply(200, {"status": "ok", "service": "prolens-ai", "version": "1", "ai_enabled": ENABLED})
        if self.path == "/v1/status":
            if not TOKEN or not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + TOKEN):
                return self.reply(401, {"error": "Unauthorized"})
            return self.reply(200, {"status": "ok", "ai_enabled": ENABLED, "key_configured": bool(KEY), "model": MODEL, "remaining_test_requests": max(0, MAX_EDITS - used)})
        return self.reply(404, {"error": "Not found"})

    def do_POST(self):
        global used
        if self.path != "/v1/style":
            return self.reply(404, {"error": "Not found"})
        if not TOKEN or not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + TOKEN):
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
            result = json.loads(body)["data"][0]["b64_json"]
            if not isinstance(result, str) or len(result) > MAX_RESPONSE:
                raise ValueError("invalid output")
        except urllib.error.HTTPError as exc:
            print("Image provider HTTP status:", exc.code, flush=True)
            return self.reply(502, {"error": "Image provider rejected request", "provider_status": exc.code})
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError, IndexError, TypeError):
            return self.reply(502, {"error": "Image provider unavailable"})
        return self.reply(200, {"image": result, "style": style, "generated": True})

if __name__ == "__main__":
    if not 1 <= MAX_EDITS <= 100 or (ENABLED and (not KEY or len(TOKEN) < 24 or TOKEN.startswith("sk-"))):
        raise SystemExit("Configure server API key, distinct private test token, and edit limit.")
    ThreadingHTTPServer((os.environ.get("HOST", "0.0.0.0"), int(os.environ.get("PORT", "8080"))), Handler).serve_forever()
