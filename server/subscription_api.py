"""ProLens Pro launch catalog and Google Play license-test subscription verifier.

Never enables live billing, grants cash, or touches production membership.
"""
import datetime as dt
import hashlib
import json
import os
import urllib.parse
import wardrobe_api as w

PRODUCT = "prolens_pro"
PLANS = {"monthly": {"currency": "AED", "price_minor": 1999, "period": "P1M"},
         "annual": {"currency": "AED", "price_minor": 17999, "period": "P1Y"}}
CREDIT_PRICES = {100:1299, 500:5499, 1000:9999, 5000:44999, 10000:84999}
LAUNCH_RATES = {"image":40, "video_720p_per_second":20, "video_1080p_per_second":30}
ENTITLED = {"SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", "SUBSCRIPTION_STATE_CANCELED"}
STATES = ENTITLED | {"SUBSCRIPTION_STATE_PENDING", "SUBSCRIPTION_STATE_PAUSED", "SUBSCRIPTION_STATE_ON_HOLD",
                     "SUBSCRIPTION_STATE_EXPIRED", "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED"}

def now():
    return dt.datetime.now(dt.timezone.utc)

def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()

def is_enabled(credit_test_enabled):
    # Existing credit test eligibility includes separate database and user allowlist.
    return bool(credit_test_enabled and os.getenv("PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS","false").lower()=="true")

def catalog(enabled):
    return {"product_id":PRODUCT,"base_plans":PLANS,"currency":"AED",
            "credit_pack_price_minor":CREDIT_PRICES,"proposed_cloud_rates":LAUNCH_RATES,
            "price_status":"proposed_until_play_console","subscription_test_enabled":enabled,
            "live_subscriptions_enabled":False,"included_ai_credits":0}

def validate(receipt,uid,observed):
    if not isinstance(receipt,dict) or not isinstance(receipt.get("testPurchase"),dict):
        raise w.Problem(409,"Only Google Play license-test subscriptions are accepted")
    account=receipt.get("externalAccountIdentifiers")
    if not isinstance(account,dict) or account.get("obfuscatedExternalAccountId")!=digest(uid):
        raise w.Problem(403,"Subscription belongs to a different ProLens account")
    items=receipt.get("lineItems")
    if not isinstance(items,list) or len(items)!=1 or not isinstance(items[0],dict):
        raise w.Problem(409,"Unsupported subscription items")
    item=items[0]; offer=item.get("offerDetails")
    base=offer.get("basePlanId") if isinstance(offer,dict) else None
    if (item.get("productId")!=PRODUCT or base not in PLANS
            or not isinstance(item.get("autoRenewingPlan"),dict)):
        raise w.Problem(409,"Unknown subscription or base plan")
    state=receipt.get("subscriptionState")
    if state not in STATES: raise w.Problem(409,"Unknown subscription state")
    raw=item.get("expiryTime")
    try:
        expiry=dt.datetime.fromisoformat(raw.replace("Z","+00:00"))
        if expiry.tzinfo is None: raise ValueError()
    except (AttributeError,ValueError,TypeError):
        if state in ENTITLED: raise w.Problem(409,"Subscription expiry could not be verified")
        expiry=observed
    ack=receipt.get("acknowledgementState")
    if ack not in {"ACKNOWLEDGEMENT_STATE_PENDING","ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"}:
        raise w.Problem(409,"Unknown acknowledgement state")
    linked=receipt.get("linkedPurchaseToken")
    if linked is not None and (not isinstance(linked,str) or not 1<=len(linked)<=4096):
        raise w.Problem(409,"Unsupported linked subscription")
    return base,state,expiry,ack,linked

def handle(h,uid,path,credit_test_enabled,google):
    enabled=is_enabled(credit_test_enabled)
    if path=="/v1/payments/subscription/config" and h.command=="GET":
        result=catalog(enabled);result["account_id"]=digest(uid)
        h.reply(200,result);return True
    if not enabled: raise w.Problem(503,"Subscription license testing is not configured")
    if path!="/v1/payments/subscription/verify" or h.command!="POST":
        raise w.Problem(404,"Subscription endpoint not found")
    n=int(h.headers.get("Content-Length","0"))
    if not 0<n<=16384: raise w.Problem(400,"Invalid request")
    body=json.loads(h.rfile.read(n))
    if not isinstance(body,dict): raise w.Problem(400,"Invalid request")
    token=body.get("purchase_token")
    if body.get("product_id")!=PRODUCT or not isinstance(token,str) or not 1<=len(token)<=4096:
        raise w.Problem(400,"Invalid subscription token")
    safe=urllib.parse.quote(token,safe="")
    target="subscriptionsv2/tokens/"+safe
    observed=now()
    receipt=google(target)
    base,state,expiry,ack,linked=validate(receipt,uid,observed)
    if linked==token: raise w.Problem(409,"Invalid linked subscription")
    active=state in ENTITLED and expiry>now()
    ent=w.call("/rest/v1/rpc/prolens_sync_play_subscription_test",method="POST",admin=True,data={
        "p_user":uid,"p_hash":digest(token),"p_base":base,"p_state":state,
        "p_expiry":expiry.isoformat(),"p_observed":observed.isoformat(),
        "p_linked":digest(linked) if linked else None})
    if not isinstance(ent,dict) or ent.get("accepted") is not True:
        raise w.Problem(409,"Subscription not eligible for this test account")
    # Acknowledge only after durable, eligible entitlement; never consume a subscription.
    if active and ent.get("active") is True and ack=="ACKNOWLEDGEMENT_STATE_PENDING":
        try: google("subscriptions/"+PRODUCT+"/tokens/"+safe+":acknowledge","POST")
        except w.Problem:
            retry=google(target)
            if retry.get("acknowledgementState")!="ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED": raise
    h.reply(200,{"verified":True,"test_purchase":True,"active":ent.get("active") is True,
                 "base_plan":base,"state":state,"paid_until":ent.get("paid_until"),"included_ai_credits":0})
    return True
