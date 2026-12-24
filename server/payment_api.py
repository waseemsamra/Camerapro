"""Google Play test purchase verification. Real payments and payouts intentionally disabled."""
import hashlib, json, os, urllib.parse, urllib.request, urllib.error
import wardrobe_api as w
import payout_api
import subscription_api

PRODUCTS={"prolens_credits_100":100,"prolens_credits_500":500,"prolens_credits_1000":1000,"prolens_credits_5000":5000,"prolens_credits_10000":10000}
PACKAGE="com.prolens.ai"
def enabled(uid):
    # IMPLEMENTATION REQUIRED: staging database, Play Console products and service account.
    return (os.getenv("PROLENS_ENABLE_PLAY_TEST_BILLING","false").lower()=="true"
            and bool(os.getenv("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON"))
            and bool(w.URL) and w.URL==os.getenv("PROLENS_PAYMENT_TEST_SUPABASE_URL","").rstrip("/")
            and "odhhhlvjanpvmticirho" not in w.URL
            and uid in {x.strip() for x in os.getenv("PROLENS_PAYMENT_TEST_USER_IDS","").split(",") if x.strip()})
def account_hash(uid):
    return hashlib.sha256(uid.encode()).hexdigest()
def google_purchase(path,method="GET"):
    try:
        from google.oauth2 import service_account
        from google.auth.transport.requests import Request
        creds=service_account.Credentials.from_service_account_info(json.loads(os.environ["GOOGLE_PLAY_SERVICE_ACCOUNT_JSON"]),scopes=["https://www.googleapis.com/auth/androidpublisher"])
        creds.refresh(Request())
        req=urllib.request.Request("https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"+PACKAGE+"/purchases/"+path,headers={"Authorization":"Bearer "+creds.token,"Content-Type":"application/json"},method=method,data=b"{}" if method=="POST" and path.endswith(":acknowledge") else b"" if method=="POST" else None)
        with urllib.request.urlopen(req,timeout=25) as res:
            raw=res.read(1024*1024)
            return json.loads(raw) if raw else {}
    except Exception:
        raise w.Problem(502,"Google Play verification temporarily unavailable")
def google(path,method="GET"):
    return google_purchase("products/"+path,method)
def handle(h):
    path=urllib.parse.urlsplit(h.path).path
    if not path.startswith("/v1/payments/"): return False
    try:
        token,uid=w.auth(h)
        if path=="/v1/payments/config" and h.command=="GET":
            h.reply(200,{"play_test_enabled":enabled(uid),"live_payments_enabled":False,"payouts_enabled":False,"account_id":account_hash(uid),"products":PRODUCTS,"mode":"test_only","checkout_provider":"google_play","uae_payment_methods":["du","e& (Etisalat)","eligible cards"],"creator_payout_provider":"Payoneer"})
            return True
        if path=="/v1/payments/ledger" and h.command=="GET":
            rows=w.call("/rest/v1/prolens_wallet_transactions?select=id,amount,kind,created_at&user_id=eq."+uid+"&order=created_at.desc&limit=50",token)
            h.reply(200,{"transactions":rows});return True
        if path=="/v1/payments/verify" and h.command=="POST":
            if not enabled(uid): raise w.Problem(503,"Implementation required: Google Play test billing not configured")
            size=int(h.headers.get("Content-Length","0"))
            if not 0<size<=16384: raise w.Problem(400,"Invalid request")
            data=json.loads(h.rfile.read(size))
            product=data.get("product_id"); purchase=data.get("purchase_token")
            if product not in PRODUCTS or not isinstance(purchase,str) or not 1<=len(purchase)<=4096: raise w.Problem(400,"Invalid purchase")
            target=urllib.parse.quote(product,safe="")+"/tokens/"+urllib.parse.quote(purchase,safe="")
            verified=google(target)
            if verified.get("purchaseState")!=0 or verified.get("purchaseType")!=0:
                raise w.Problem(409,"Only completed Google Play license-test purchases are accepted")
            if verified.get("obfuscatedExternalAccountId")!=account_hash(uid):
                raise w.Problem(403,"Purchase belongs to a different ProLens account")
            if verified.get("quantity",1)!=1 or verified.get("consumptionState") not in (0,1):
                raise w.Problem(409,"Unsupported purchase state")
            grant=w.call("/rest/v1/rpc/prolens_grant_play_purchase",method="POST",admin=True,data={"p_user":uid,"p_hash":hashlib.sha256(purchase.encode()).hexdigest(),"p_product":product,"p_quantity":1,"p_order":verified.get("orderId"),"p_test":True,"p_consumed":verified.get("consumptionState")==1})
            if grant is not True: raise w.Problem(409,"Purchase not eligible for credit grant")
            if verified.get("consumptionState")==0:
                # Grant is atomic and idempotent; retry safely after provider/network failure.
                try: google(target+":consume","POST")
                except w.Problem:
                    if google(target).get("consumptionState")!=1: raise
            h.reply(200,{"verified":True,"credits":PRODUCTS[product],"test_purchase":True})
            return True
        if path.startswith("/v1/payments/subscription/"):
            return subscription_api.handle(h,uid,path,enabled(uid),google_purchase)
        if path.startswith("/v1/payments/payout/"):
            return payout_api.handle(h,uid,path)
        raise w.Problem(404,"Not found")
    except w.Problem as e: h.reply(e.status,{"error":e.message})
    except (ValueError,TypeError,KeyError,AttributeError): h.reply(400,{"error":"Invalid request"})
    return True

