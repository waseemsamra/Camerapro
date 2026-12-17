"""Test-only premium filter licenses; no real money or public activation."""
import json,os,urllib.parse
import wardrobe_api as w
CATALOG=[("silk","Silk Editorial",20),("amber","Amber Luxe",20),("noir","Noir Pro",30),("pearl","Pearl Light",20),("azure","Azure Cinema",20),("rose","Rose Film",30)]
def ready(uid):
    return (os.getenv("PROLENS_ENABLE_FILTER_TEST","false").lower()=="true" and bool(w.URL)
            and w.URL==os.getenv("PROLENS_PAYMENT_TEST_SUPABASE_URL","").rstrip("/")
            and "odhhhlvjanpvmticirho" not in w.URL
            and uid in {x.strip() for x in os.getenv("PROLENS_FILTER_TEST_USER_IDS","").split(",") if x.strip()})
def handle(h):
    path=urllib.parse.urlsplit(h.path).path
    if not path.startswith("/v1/filters/"):return False
    try:
        token,uid=w.auth(h)
        enabled=ready(uid)
        if path=="/v1/filters/catalog" and h.command=="GET":
            owned=set()
            if enabled:
                rows=w.call("/rest/v1/prolens_filter_licenses?select=filter_id&user_id=eq."+uid,token)
                owned={x["filter_id"] for x in rows}
            h.reply(200,{"enabled":enabled,"test_only":True,"items":[{"id":i,"name":n,"credits":c,"owned":i in owned} for i,n,c in CATALOG]});return True
        if not enabled:raise w.Problem(503,"IMPLEMENTATION REQUIRED: staging filter purchases")
        if path=="/v1/filters/buy" and h.command=="POST":
            size=int(h.headers.get("Content-Length","0"))
            if not 0<size<=4096:raise w.Problem(400,"Invalid request")
            data=json.loads(h.rfile.read(size));i=data.get("id");price=data.get("credits")
            if type(price)!=int or not any(x[0]==i and x[2]==price for x in CATALOG):raise w.Problem(400,"Invalid filter or changed price")
            ok=w.call("/rest/v1/rpc/prolens_buy_filter",method="POST",admin=True,data={"p_user":uid,"p_filter":i,"p_expected":price})
            if ok is not True:raise w.Problem(409,"Insufficient credits or unavailable filter")
            h.reply(200,{"owned":True,"test_only":True});return True
        raise w.Problem(404,"Not found")
    except w.Problem as e:h.reply(e.status,{"error":e.message})
    except (TypeError,ValueError,KeyError,AttributeError):h.reply(400,{"error":"Invalid request"})
    return True
