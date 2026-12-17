"""Staging-only official TikTok web OAuth; publishing is deliberately disabled."""
import datetime as dt, hashlib, json, os, secrets, urllib.parse, urllib.request
import wardrobe_api as w
PROVIDERS=("instagram","tiktok","facebook")
def now(): return dt.datetime.now(dt.timezone.utc)
def stamp(d): return d.isoformat()
def digest(s): return hashlib.sha256(s.encode()).hexdigest()
def cipher():
    from cryptography.fernet import Fernet
    return Fernet(os.environ["PROLENS_SOCIAL_TOKEN_KEY"].encode())
def ready(provider):
    base=os.getenv("PROLENS_SOCIAL_PUBLIC_ORIGIN","").rstrip("/")
    u=urllib.parse.urlsplit(base)
    return (provider=="tiktok" and os.getenv("PROLENS_ENABLE_SOCIAL_TEST","false").lower()=="true"
            and w.URL and w.URL==os.getenv("PROLENS_PAYMENT_TEST_SUPABASE_URL","").rstrip("/")
            and "odhhhlvjanpvmticirho" not in w.URL
            and u.scheme=="https" and bool(u.hostname) and not (u.path or u.query or u.fragment or u.username or u.password)
            and bool(os.getenv("TIKTOK_CLIENT_KEY") and os.getenv("TIKTOK_CLIENT_SECRET") and os.getenv("PROLENS_SOCIAL_TOKEN_KEY")))
def allowed(uid):return uid in {x.strip() for x in os.getenv("PROLENS_SOCIAL_TEST_USER_IDS","").split(",") if x.strip()}
def redirect():return os.environ["PROLENS_SOCIAL_PUBLIC_ORIGIN"].rstrip("/")+"/v1/social/callback/tiktok"
def provider_call(url,form=None,access=None):
    headers={"Accept":"application/json"}
    if access:headers["Authorization"]="Bearer "+access
    if form is not None:headers["Content-Type"]="application/x-www-form-urlencoded"
    try:
        req=urllib.request.Request(url,headers=headers,data=urllib.parse.urlencode(form).encode() if form is not None else None)
        with urllib.request.urlopen(req,timeout=20) as r: raw=r.read(1048577)
        if len(raw)>1048576:raise ValueError()
        obj=json.loads(raw) if raw else {}
        error=obj.get("error")
        if error and (not isinstance(error,dict) or error.get("code")!="ok"):raise ValueError()
        return obj
    except Exception:raise w.Problem(502,"Social provider request failed")
def credentials():return {"client_key":os.environ["TIKTOK_CLIENT_KEY"],"client_secret":os.environ["TIKTOK_CLIENT_SECRET"]}
def table(name):return "/rest/v1/prolens_social_"+name
def linked(uid,provider,fields="provider,display_name,scopes,expires_at"):
    return w.call(table("connections")+"?user_id=eq."+uid+"&provider=eq."+provider+"&select="+fields,admin=True)
def revoke(tok):
    provider_call("https://open.tiktokapis.com/v2/oauth/revoke/",dict(credentials(),token=tok))
def callback(h,query):
    # Never include provider code, token or state in response/logs.
    try:
        state=query.get("state",[""])[0]
        if not 32<=len(state)<=128 or not ready("tiktok"):raise w.Problem(400,"Authorization unavailable")
        hashed=digest(state)
        rows=w.call(table("oauth_states")+"?state_hash=eq."+hashed+"&provider=eq.tiktok&claimed=eq.false&expires_at=gt.now()",method="PATCH",admin=True,prefer="return=representation",data={"claimed":True})
        if len(rows)!=1 or not allowed(rows[0]["user_id"]):raise w.Problem(400,"Authorization expired or already used")
        uid=rows[0]["user_id"]
        code=query.get("code",[""])[0]
        if query.get("error") or not 1<=len(code)<=4096:raise w.Problem(400,"Authorization cancelled")
        tokens=provider_call("https://open.tiktokapis.com/v2/oauth/token/",dict(credentials(),code=code,grant_type="authorization_code",redirect_uri=redirect()))
        access=tokens.get("access_token",""); external=tokens.get("open_id","");scope=tokens.get("scope","")
        if not access or not external or "user.info.basic" not in scope.split(","):raise w.Problem(403,"Required permission not granted")
        user=provider_call("https://open.tiktokapis.com/v2/user/info/?fields=open_id,display_name",access=access).get("data",{}).get("user",{})
        if user.get("open_id")!=external:raise w.Problem(403,"Provider identity mismatch")
        expiry=stamp(now()+dt.timedelta(seconds=min(int(tokens["expires_in"]),86400)))
        encrypted=cipher().encrypt(json.dumps({"uid":uid,"provider":"tiktok","external":external,"tokens":tokens}).encode()).decode()
        ok=w.call("/rest/v1/rpc/prolens_finish_social_link",method="POST",admin=True,data={"p_user":uid,"p_provider":"tiktok","p_state":hashed,"p_external":external,"p_name":str(user.get("display_name","TikTok account"))[:200],"p_scopes":scope,"p_cipher":encrypted,"p_expiry":expiry})
        if ok is not True:raise w.Problem(409,"Link was cancelled or already exists")
        h.reply(200,{"message":"TikTok connected. Return to ProLens and refresh Connected social accounts."})
    except (w.Problem,ValueError,KeyError,TypeError,ImportError):
        h.reply(400,{"message":"Connection not completed. Return to ProLens and retry. You can revoke any granted permission in TikTok."})
    return True
def handle(h):
    u=urllib.parse.urlsplit(h.path);path=u.path
    if not path.startswith("/v1/social/"):return False
    if path=="/v1/social/callback/tiktok" and h.command=="GET":return callback(h,urllib.parse.parse_qs(u.query))
    try:
        token,uid=w.auth(h)
        if path=="/v1/social/status" and h.command=="GET":
            items=[]
            for p in PROVIDERS:
                available=bool(ready(p) and allowed(uid))
                rows=linked(uid,p) if available else []
                row=rows[0] if rows else {}
                items.append({"provider":p,"available":available,"connected":bool(row),"display_name":row.get("display_name"),"scopes":row.get("scopes"),"expires_at":row.get("expires_at"),"publishing_enabled":False})
            h.reply(200,{"accounts":items});return True
        if h.command!="POST":raise w.Problem(404,"Not found")
        n=int(h.headers.get("Content-Length","0"))
        if not 0<n<=4096:raise w.Problem(400,"Invalid request")
        data=json.loads(h.rfile.read(n));p=data.get("provider")
        if p not in PROVIDERS or not ready(p) or not allowed(uid):raise w.Problem(503,"Provider implementation/configuration required")
        if path=="/v1/social/start":
            if linked(uid,p):raise w.Problem(409,"Disconnect existing account before linking another")
            cipher() # validate encryption key before sending user to consent
            state=secrets.token_urlsafe(32)
            w.call(table("oauth_states")+"?on_conflict=user_id,provider",method="POST",admin=True,prefer="resolution=merge-duplicates",data={"user_id":uid,"provider":p,"state_hash":digest(state),"claimed":False,"expires_at":stamp(now()+dt.timedelta(minutes=10))})
            url="https://www.tiktok.com/v2/auth/authorize/?"+urllib.parse.urlencode({"client_key":credentials()["client_key"],"scope":"user.info.basic","response_type":"code","redirect_uri":redirect(),"state":state})
            h.reply(200,{"authorization_url":url});return True
        if path=="/v1/social/disconnect":
            w.call(table("oauth_states")+"?user_id=eq."+uid+"&provider=eq."+p,method="DELETE",admin=True)
            rows=linked(uid,p,"external_id,encrypted_tokens")
            if rows:
                envelope=json.loads(cipher().decrypt(rows[0]["encrypted_tokens"].encode()))
                if envelope.get("uid")!=uid or envelope.get("provider")!=p or envelope.get("external")!=rows[0]["external_id"]:raise w.Problem(409,"Stored connection mismatch")
                tokens=envelope["tokens"]
                # If remote revocation fails, retain the record and let the user revoke in TikTok.
                revoke(tokens["access_token"])
                w.call(table("connections")+"?user_id=eq."+uid+"&provider=eq."+p,method="DELETE",admin=True)
            h.reply(200,{"disconnected":True});return True
        raise w.Problem(404,"Not found")
    except w.Problem as e:h.reply(e.status,{"error":e.message})
    except Exception:h.reply(503,{"error":"Social connection unavailable. Verify configuration."})
    return True
