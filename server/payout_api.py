"""Owner-only synthetic payout testing and Payoneer sandbox hosted onboarding.
No real money or AI credits may be moved through this module.
"""
import hashlib
import json
import os
import re
import urllib.parse
import urllib.request
import urllib.error
import uuid
import wardrobe_api as w

SANDBOX_HOST = "api.sandbox.payoneer.com"
ONBOARDING_HOST = "payouts.sandbox.payoneer.com"

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

OPENER = urllib.request.build_opener(NoRedirect())

def allowed(uid):
    return (os.getenv("PROLENS_ENABLE_PAYOUT_DEMO", "false").lower() == "true"
            and uid in {s.strip() for s in os.getenv("PROLENS_PAYOUT_TEST_USER_IDS", "").split(",") if s.strip()})

def configured():
    return bool(re.fullmatch(r"[A-Za-z0-9_-]{1,100}", os.getenv("PAYONEER_SANDBOX_PROGRAM_ID", ""))
                and os.getenv("PAYONEER_SANDBOX_ACCESS_TOKEN"))

def payee_id(uid):
    return "prolens-" + hashlib.sha256(("sandbox:" + uid).encode()).hexdigest()[:32]

def provider(path, data=None):
    if not configured():
        raise w.Problem(503, "Payoneer sandbox program is not connected yet")
    program = os.environ["PAYONEER_SANDBOX_PROGRAM_ID"]
    url = "https://" + SANDBOX_HOST + "/v4/programs/" + program + path
    request = urllib.request.Request(url, data=json.dumps(data).encode() if data is not None else None,
        headers={"Accept":"application/json","Content-Type":"application/json",
                 "Authorization":"Bearer "+os.environ["PAYONEER_SANDBOX_ACCESS_TOKEN"]},
        method="POST" if data is not None else "GET")
    try:
        with OPENER.open(request, timeout=15) as response:
            raw = response.read(65537)
        if len(raw)>65536: raise ValueError()
        return json.loads(raw)
    except (urllib.error.URLError,TimeoutError,ValueError,TypeError):
        # Never show provider response contents, signed links or bearer token in errors/logs.
        raise w.Problem(502,"Payoneer sandbox request failed; check program access")

def registration(uid, existing):
    value = provider("/payees/registration-link", {"payee_id":payee_id(uid),"already_have_an_account":existing})
    # Program-specific response schema must be validated with Payoneer during sandbox onboarding.
    result = value.get("result",value) if isinstance(value,dict) else value
    if isinstance(result,dict):
        result = result.get("registration_link") or result.get("url") or result.get("link")
    if not isinstance(result,str):
        raise w.Problem(502,"Payoneer registration link not returned")
    parts = urllib.parse.urlsplit(result)
    if parts.scheme!="https" or parts.hostname!=ONBOARDING_HOST or parts.port not in (None,443) or parts.username or parts.password:
        raise w.Problem(502,"Unexpected Payoneer sandbox registration host")
    return result

def rpc(name, data):
    return w.call("/rest/v1/rpc/"+name, method="POST", admin=True, data=data)

def summary(uid):
    row=rpc("prolens_payout_demo_summary",{"p_user":uid})
    if not isinstance(row,dict) or row.get("demo_only") is not True:
        raise w.Problem(403,"No payout demo account assigned")
    return row

def body(h):
    n=int(h.headers.get("Content-Length","0"))
    if not 0<n<=4096: raise w.Problem(400,"Invalid request")
    d=json.loads(h.rfile.read(n))
    if not isinstance(d,dict): raise w.Problem(400,"Invalid request")
    return d

def handle(h, uid, path):
    if path=="/v1/payments/payout/config" and h.command=="GET":
        h.reply(200,{"provider":"Payoneer","demo_enabled":allowed(uid),"provider_sandbox_configured":allowed(uid) and configured(),"real_payouts_enabled":False,"ai_credits_redeemable":False})
        return True
    if not allowed(uid):
        raise w.Problem(503,"Creator payouts are not activated")
    prefix="/v1/payments/payout/"
    action=path[len(prefix):]
    if action=="demo" and h.command=="GET":
        h.reply(200,summary(uid)); return True
    if action=="registration" and h.command=="POST":
        summary(uid) # only pre-provisioned test accounts
        d=body(h)
        if type(d.get("existing_account")) is not bool: raise w.Problem(400,"Choose whether you have a Payoneer sandbox account")
        h.reply(200,{"sandbox_only":True,"registration_url":registration(uid,d["existing_account"])});return True
    if action=="provider-status" and h.command=="GET":
        summary(uid)
        value=provider("/payees/"+payee_id(uid)+"/status")
        result=value.get("result",{}) if isinstance(value,dict) else {}
        state=result.get("status","unknown") if isinstance(result,dict) else "unknown"
        if type(state) not in (str,int) or len(str(state))>70: state="unknown"
        h.reply(200,{"sandbox_only":True,"status":str(state)});return True
    if action in ("request","review") and h.command=="POST":
        d=body(h)
        ident=str(uuid.UUID(str(d.get("request_id"))))
        if action=="request":
            n=d.get("amount_cents")
            if type(n)!=int or not 100<=n<=100000:
                raise w.Problem(400,"Enter a test amount between USD 1 and 1,000")
            ok=rpc("prolens_payout_demo_request",{"p_user":uid,"p_request":ident,"p_amount":n})
        else:
            if type(d.get("approve")) is not bool: raise w.Problem(400,"Choose simulated approve or reject")
            ok=rpc("prolens_payout_demo_review",{"p_user":uid,"p_request":ident,"p_approve":d["approve"]})
        if ok is not True: raise w.Problem(409,"Test request not accepted: check available demo balance or request state")
        h.reply(200,summary(uid));return True
    raise w.Problem(404,"Payout action not found")
