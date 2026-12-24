package com.prolens.ai;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Button;
import android.widget.TextView;
import com.android.billingclient.api.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/** Native Google Play subscription license-test client; no real purchases are supported. */
final class PlaySubscriptionStore {
 static final String PRODUCT="prolens_pro";
 static final String[] BASES={"monthly","annual"};
 static final String[] PERIODS={"P1M","P1Y"};
 private final Activity host;
 private final ExecutorService worker;
 private final PlayCreditStore.Backend backend;
 private final TextView state;
 private final Button[] buttons;
 private final Button restore;
 private final Set<String> processing=new HashSet<>();
 private final Map<Integer,ProductDetails.SubscriptionOfferDetails> offers=new HashMap<>();
 private BillingClient client;
 private ProductDetails product;
 private String account="";
 private boolean closed,ready,checkout;
 PlaySubscriptionStore(Activity host,ExecutorService worker,PlayCreditStore.Backend backend,TextView state,Button[] buttons,Button restore){
  this.host=host;this.worker=worker;this.backend=backend;this.state=state;this.buttons=buttons;this.restore=restore;
  restore.setOnClickListener(v->restorePurchases());update();
 }
 private void ui(Runnable r){host.runOnUiThread(()->{if(!closed&&!host.isFinishing()&&!host.isDestroyed())r.run();});}
 private void update(){
  boolean idle=ready&&!checkout&&processing.isEmpty();
  for(int i=0;i<buttons.length;i++)buttons[i].setEnabled(idle&&offers.containsKey(i));
  restore.setEnabled(idle);
 }
 void start(){
  worker.execute(()->{try{
   JSONObject config=backend.call("/v1/payments/subscription/config",null);
   ui(()->{
    if(!config.optBoolean("subscription_test_enabled")||config.optBoolean("live_subscriptions_enabled")||!PRODUCT.equals(config.optString("product_id"))){
     state.setText("Launch pricing preview • subscriptions are not activated.");return;}
    account=config.optString("account_id");if(!account.matches("[a-f0-9]{64}")){state.setText("Subscription account configuration unavailable.");return;}
    connect();
   });
  }catch(Exception e){ui(()->state.setText("Launch pricing preview • subscription backend not configured."));}});
 }
 private void connect(){
  client=BillingClient.newBuilder(host).setListener((r,purchases)->ui(()->{
   checkout=false;
   if(r.getResponseCode()==BillingClient.BillingResponseCode.OK&&purchases!=null)for(Purchase p:purchases)verify(p);
   else if(r.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)restorePurchases();
   else state.setText(r.getResponseCode()==BillingClient.BillingResponseCode.USER_CANCELED?"Checkout cancelled.":"Test checkout unavailable.");
   update();
  })).enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).build();
  client.startConnection(new BillingClientStateListener(){
   public void onBillingSetupFinished(BillingResult r){ui(()->{
    if(r.getResponseCode()!=BillingClient.BillingResponseCode.OK){state.setText("Play Store subscription testing unavailable.");return;}
    ready=true;loadProducts();restorePurchases();
   });}
   public void onBillingServiceDisconnected(){ui(()->{ready=false;update();state.setText("Play Store disconnected. Reopen plans to retry.");});}
  });
 }
 private void loadProducts(){
  QueryProductDetailsParams.Product sub=QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build();
  client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(Collections.singletonList(sub)).build(),(r,result)->ui(()->{
   if(r.getResponseCode()!=BillingClient.BillingResponseCode.OK){state.setText("Create subscription base plans in Google Play Console.");return;}
   offers.clear();product=null;
   for(ProductDetails detail:result.getProductDetailsList()){
    if(!PRODUCT.equals(detail.getProductId()))continue;
    product=detail;List<ProductDetails.SubscriptionOfferDetails> available=detail.getSubscriptionOfferDetails();
    if(available==null)continue;
    for(ProductDetails.SubscriptionOfferDetails offer:available){
     int i=Arrays.asList(BASES).indexOf(offer.getBasePlanId());
     if(i<0||offer.getOfferId()!=null)continue;
     List<ProductDetails.PricingPhase> phases=offer.getPricingPhases().getPricingPhaseList();
     if(phases.size()!=1||!PERIODS[i].equals(phases.get(0).getBillingPeriod()))continue;
     offers.put(i,offer);final int index=i;
     buttons[i].setText((i==0?"Pro monthly • ":"Pro annual • ")+phases.get(0).getFormattedPrice()+(i==0?" /month":" /year"));
     buttons[i].setOnClickListener(v->launch(index));
    }
   }
   update();
   if(processing.isEmpty())state.setText(offers.isEmpty()?"Create monthly and annual base plans in Google Play Console.":"License test only • use a Google Play test payment method.");
  }));
 }
 private void launch(int i){
  if(!ready||checkout||closed||!processing.isEmpty()||product==null||!offers.containsKey(i))return;
  new AlertDialog.Builder(host).setTitle("Google Play subscription test")
   .setMessage("Use only a Play Console license tester and test payment method. This is an auto-renewing test subscription; AI credits are not included. Real charges are not supported.")
   .setNegativeButton("Cancel",null).setPositiveButton("Continue test",(d,k)->{
    if(!ready||checkout||closed||!processing.isEmpty()||product==null||!offers.containsKey(i))return;
    BillingFlowParams.ProductDetailsParams item=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).setOfferToken(offers.get(i).getOfferToken()).build();
    checkout=true;update();
    BillingResult r=client.launchBillingFlow(host,BillingFlowParams.newBuilder().setProductDetailsParamsList(Collections.singletonList(item)).setObfuscatedAccountId(account).build());
    if(r.getResponseCode()!=BillingClient.BillingResponseCode.OK){checkout=false;update();state.setText("Unable to start test subscription.");}
   }).show();
 }
 private void restorePurchases(){
  if(!ready||closed)return;
  client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),(r,purchases)->ui(()->{
   if(r.getResponseCode()!=BillingClient.BillingResponseCode.OK){state.setText("Subscription restore unavailable.");return;}
   boolean found=false;
   if(purchases!=null)for(Purchase p:purchases){if(p.getProducts().contains(PRODUCT)){found=true;verify(p);}}
   if(!found&&processing.isEmpty())state.setText("No current Play test subscription found.");
  }));
 }
 private void verify(Purchase purchase){
  if(purchase.getPurchaseState()==Purchase.PurchaseState.PENDING){state.setText("Subscription pending • no membership granted.");return;}
  if(purchase.getPurchaseState()!=Purchase.PurchaseState.PURCHASED||purchase.getProducts().size()!=1||!purchase.getProducts().contains(PRODUCT))return;
  String token=purchase.getPurchaseToken();if(!processing.add(token))return;
  update();state.setText("Verifying subscription securely…");
  worker.execute(()->{
   JSONObject result=null;try{result=backend.call("/v1/payments/subscription/verify",new JSONObject().put("product_id",PRODUCT).put("purchase_token",token));}catch(Exception ignored){}
   final JSONObject verified=result;
   ui(()->{
    processing.remove(token);update();
    if(verified!=null&&verified.optBoolean("verified")&&verified.optBoolean("test_purchase")){
     state.setText(verified.optBoolean("active")?"Test Pro membership verified • refresh your account.":"Test subscription is not active.");
    }else state.setText("Not verified. Restore the existing purchase instead of buying again.");
   });
  });
 }
 void close(){closed=true;if(client!=null)client.endConnection();}
}
