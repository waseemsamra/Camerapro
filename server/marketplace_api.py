"""Staging-only transfers and digital clothing licenses. Never cash-redeemable."""
import os,json,uuid,urllib.parse
import wardrobe_api as w

def permitted(uid):
    ids={x.strip() for x in os.getenv("PROLENS_MARKET_TEST_USER_IDS","").split(",") if x.strip()}
    return (os.getenv("PROLENS_ENABLE_MARKET_TEST","false").lower()=="true"
            and bool(w.URL) and w.URL==os.getenv("PROLENS_PAYMENT_TEST_SUPABASE_URL","").rstrip("/")
            and "odhhhlvjanpvmticirho" not in w.URL and uid in ids)
def ident(v):
    try:return str(uuid.UUID(str(v)))
    except (ValueError,TypeError,AttributeError):raise w.Problem(400,"Invalid ID")
def amount(v):
    if type(v)!=int or not 1<=v<=100000:raise w.Problem(400,"Enter 1–100,000 credits")
    return v
def rpc(name,body):
    return w.call("/rest/v1/rpc/"+name,method="POST",admin=True,data=body)
def handle(h):
    path=urllib.parse.urlsplit(h.path).path
    if not path.startswith("/v1/market/"):return False
    try:
        token,uid=w.auth(h)
        if path=="/v1/market/config" and h.command=="GET":
            h.reply(200,{"enabled":permitted(uid),"mode":"staging_test_only","user_id":uid,"cash_redeemable":False});return True
        if not permitted(uid):raise w.Problem(503,"IMPLEMENTATION REQUIRED: marketplace staging configuration")
        if h.command=="POST":
            n=int(h.headers.get("Content-Length","0"))
            if not 0<n<=16384:raise w.Problem(400,"Invalid request")
            d=json.loads(h.rfile.read(n))
            if not isinstance(d,dict):raise w.Problem(400,"Invalid request")
        if path=="/v1/market/recipients" and h.command=="GET":
            # Only explicitly allowlisted testers are visible; never enumerate real users.
            ids=[ident(x.strip()) for x in os.getenv("PROLENS_MARKET_TEST_USER_IDS","").split(",") if x.strip()]
            if len(ids)>100:raise w.Problem(503,"Tester list too large")
            h.reply(200,{"items":[{"id":x,"label":"Test account "+x[:8]} for x in ids if x!=uid]});return True
        if path=="/v1/market/my-outfits" and h.command=="GET":
            rows=w.call("/rest/v1/clothing_library?select=id,name,category&owner_id=eq."+uid+"&approved=eq.true&rights_confirmed=eq.true&order=created_at.desc&limit=100",token)
            h.reply(200,{"items":rows});return True
        if path=="/v1/market/listings" and h.command=="GET":
            rows=w.call("/rest/v1/prolens_market_listings?select=outfit_id,seller_id,price_credits,active,clothing_library(name,category)&active=eq.true&order=updated_at.desc&limit=50",token)
            h.reply(200,{"items":rows});return True
        if path=="/v1/market/history" and h.command=="GET":
            rows=w.call("/rest/v1/prolens_market_events?select=*&order=created_at.desc&limit=50",token)
            h.reply(200,{"events":rows});return True
        if path=="/v1/market/price" and h.command=="POST":
            if type(d.get("active"))!=bool:raise w.Problem(400,"Invalid listing status")
            if rpc("prolens_set_market_price",{"p_user":uid,"p_outfit":ident(d.get("outfit_id")),"p_price":amount(d.get("price_credits")),"p_active":d["active"]}) is not True:raise w.Problem(409,"Only the owner of an approved outfit can set its price")
            h.reply(200,{"updated":True});return True
        if path in ("/v1/market/transfer","/v1/market/buy") and h.command=="POST":
            recipient=ident(d.get("recipient_id"))
            if recipient==uid or not permitted(recipient):raise w.Problem(400,"Choose another authorized test user")
            outfit=ident(d.get("outfit_id")) if path.endswith("/buy") else None
            request=ident(d.get("request_id"))
            if rpc("prolens_market_move",{"p_sender":uid,"p_receiver":recipient,"p_amount":amount(d.get("credits")),"p_request":request,"p_outfit":outfit}) is not True:raise w.Problem(409,"Not completed: check balance, price or existing license")
            h.reply(200,{"completed":True,"request_id":request,"test_only":True});return True
        raise w.Problem(404,"Not found")
    except w.Problem as e:h.reply(e.status,{"error":e.message})
    except (ValueError,TypeError,KeyError,AttributeError):h.reply(400,{"error":"Invalid request"})
    return True
