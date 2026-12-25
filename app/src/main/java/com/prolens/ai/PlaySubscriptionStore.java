package com.prolens.ai;

import android.app.Activity;
import android.widget.Button;
import android.widget.TextView;
import com.android.billingclient.api.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/** Google Play license-test subscription UI. Server verification is authoritative. */
final class PlaySubscriptionStore {
 static final String PRODUCT="prolens_pro";
 private static final String[] BASES={"monthly","annual"}, PERIODS={"P1M","P1Y"};
 private final Activity host;
 private final ExecutorService worker;
 private final PlayCreditStore.Backend backend;
 private final TextView status;
 private final Button[] buttons;
 private final ProductDetails.SubscriptionOfferDetails[] offers=new ProductDetails.SubscriptionOfferDetails[2];
 private final Set<String> processing=new HashSet<>();
 private BillingClient client;
 private ProductDetails product;
 private String account="";
 private boolean closed,ready,restored,checkout,owned;
 PlaySubscriptionStore(Activity host,ExecutorService worker,PlayCreditStore.Backend backend,TextView status,Button[] buttons){
  this.host=host;this.worker=worker;this.backend=backend;this.status=status;this.buttons=buttons;
  update();
 }
 private void ui(Runnable task){host.runOnUiThread(()->{if(!closed&&!host.isDestroyed()&&!host.isFinishing())task.run();});}
 private void message(String text){status.setText(text);}
 private void update(){for(int i=0;i<buttons.length;i++)buttons[i].setEnabled(ready&&restored&&!checkout&&!owned&&processing.isEmpty()&&offers[i]!=null);}
 void start(){
  worker.execute(()->{try{
   JSONObject cfg=backend.call("/v1/payments/subscription/config",null);
   ui(()->{if(!cfg.optBoolean("subscription_test_enabled")||cfg.optBoolean("live_subscriptions_enabled",true)||!PRODUCT.equals(cfg.optString("product_id"))){message("Pro membership coming soon. Checkout is not enabled.");return;}
    account=cfg.optString("account_id");if(!account.matches("[a-f0-9]{64}")){message("Subscription account configuration unavailable.");return;}connect();});
  }catch(Exception e){ui(()->message("Subscription service unavailable. Please try again later."));}});
 }
 private void connect(){
  client=BillingClient.newBuilder(host).setListener((result,purchases)->ui(()->{
   checkout=false;
   if(result.getResponseCode()==BillingClient.BillingResponseCode.OK&&purchases!=null){for(Purchase purchase:purchases)process(purchase);if(purchases.isEmpty())restore();}
   else if(result.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)restore();
   else message(result.getResponseCode()==BillingClient.BillingResponseCode.USER_CANCELED?"Test checkout cancelled.":"Checkout unavailable. Reopen plans and try again.");
   update();
  })).enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).build();
  client.startConnection(new BillingClientStateListener(){
   public void onBillingSetupFinished(BillingResult result){ui(()->{
    if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){message("Google Play test billing unavailable.");return;}
    ready=true;loadProducts();restore();
   });}
   public void onBillingServiceDisconnected(){ui(()->{ready=false;restored=false;update();message("Play Store disconnected. Reopen plans to retry.");});}
  });
 }
 private void loadProducts(){
  QueryProductDetailsParams.Product request=QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build();
  client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(Collections.singletonList(request)).build(),(result,details)->ui(()->{
   if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){if(!owned)message("Test subscription catalog unavailable.");return;}
   for(ProductDetails candidate:details.getProductDetailsList()){
    if(!PRODUCT.equals(candidate.getProductId())||candidate.getSubscriptionOfferDetails()==null)continue;
    product=candidate;
    for(ProductDetails.SubscriptionOfferDetails offer:candidate.getSubscriptionOfferDetails()){
     int index=Arrays.asList(BASES).indexOf(offer.getBasePlanId());
     if(index<0||offer.getOfferId()!=null)continue; // No free trials or promotional offers.
     List<ProductDetails.PricingPhase> phases=offer.getPricingPhases().getPricingPhaseList();
     if(phases.size()!=1||!PERIODS[index].equals(phases.get(0).getBillingPeriod())||phases.get(0).getPriceAmountMicros()<=0)continue;
     if(offers[index]!=null)continue;
     offers[index]=offer;
     final int i=index;buttons[index].setText((index==0?"Monthly":"Annual")+" • "+phases.get(0).getFormattedPrice()+" • Test");buttons[index].setOnClickListener(v->launch(i));
    }
   }
   update();
   if(restored&&!owned&&processing.isEmpty())message(offers[0]==null&&offers[1]==null?"Configure the test base plans in Google Play.":"License-test checkout only. Use a Google Play test payment method.");
  }));
 }
 private void restore(){
  if(!ready||closed)return;restored=false;update();
  client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),(result,purchases)->ui(()->{
   if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){message("Unable to check existing subscriptions. Reopen plans before purchasing.");return;}
   restored=true;owned=false;
   if(purchases!=null)for(Purchase p:purchases)process(p);
   if(!owned)message(offers[0]==null&&offers[1]==null?"Checking Google Play test plans…":"License-test checkout only. No real charges.");
   update();
  }));
 }
 private void launch(int i){
  if(!ready||!restored||owned||checkout||!processing.isEmpty()||closed||product==null||offers[i]==null)return;
  new android.app.AlertDialog.Builder(host).setTitle("Google Play subscription test")
   .setMessage("Use a license tester and a Google Play test payment method only. This is not a live subscription; no real-money checkout or cloud credits are supported.")
   .setNegativeButton("Cancel",null).setPositiveButton("Continue to test",(d,k)->{
    if(!ready||!restored||owned||checkout||!processing.isEmpty()||closed)return;
    BillingFlowParams.ProductDetailsParams item=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).setOfferToken(offers[i].getOfferToken()).build();
    checkout=true;update();
    BillingResult result=client.launchBillingFlow(host,BillingFlowParams.newBuilder().setProductDetailsParamsList(Collections.singletonList(item)).setObfuscatedAccountId(account).build());
    if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){checkout=false;update();message("Unable to start license-test checkout.");}
   }).show();
 }
 private void process(Purchase p){
  if(p.getProducts().size()!=1||!PRODUCT.equals(p.getProducts().get(0)))return;
  owned=true;update();
  if(p.getPurchaseState()==Purchase.PurchaseState.PENDING){message("Test purchase pending. No membership granted.");return;}
  if(p.getPurchaseState()!=Purchase.PurchaseState.PURCHASED)return;
  String token=p.getPurchaseToken();if(!processing.add(token))return;
  update();message("Verifying test subscription securely…");
  worker.execute(()->{
   JSONObject verified=null;
   try{verified=backend.call("/v1/payments/subscription/verify",new JSONObject().put("product_id",PRODUCT).put("purchase_token",token));}catch(Exception ignored){}
   final JSONObject response=verified;
   ui(()->{processing.remove(token);update();
    if(response==null||!response.optBoolean("verified")||!response.optBoolean("test_purchase")){message("Test subscription not verified. Reopen plans to retry; do not purchase again.");return;}
    message(response.optBoolean("active")?"Test membership verified. Reopen your account to refresh access.":"Subscription verified but not currently active.");
   });
  });
 }
 void close(){closed=true;if(client!=null)client.endConnection();}
}
