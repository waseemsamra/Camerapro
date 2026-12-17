package com.prolens.ai;

import android.app.Activity;
import android.widget.Button;
import android.widget.TextView;
import com.android.billingclient.api.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/** Test checkout only. The server is the sole authority for granting and consuming credits. */
final class PlayCreditStore {
 static final int[] AMOUNTS={100,500,1000,5000,10000};
 static final String[] IDS={"prolens_credits_100","prolens_credits_500","prolens_credits_1000","prolens_credits_5000","prolens_credits_10000"};
 interface Backend { JSONObject call(String path,JSONObject body)throws Exception; }
 private final Activity host;
 private final ExecutorService worker;
 private final Backend backend;
 private final TextView status;
 private final Button[] buttons;
 private final Runnable onVerified;
 private final Set<String> processing=new HashSet<>();
 private BillingClient client;
 private boolean closed,ready,checkout,verifying;
 private String account="";
 PlayCreditStore(Activity host,ExecutorService worker,Backend backend,TextView status,Button[] buttons,Runnable onVerified){
  this.host=host;this.worker=worker;this.backend=backend;this.status=status;this.buttons=buttons;this.onVerified=onVerified;
  for(Button b:buttons)b.setEnabled(false);
 }
 private void ui(Runnable r){host.runOnUiThread(()->{if(!closed&&!host.isFinishing()&&!host.isDestroyed())r.run();});}
 private void message(String s){status.setText(s);}
 void start(){
  message("Checking payment configuration…");
  worker.execute(()->{try{
   JSONObject config=backend.call("/v1/payments/config",null);
   ui(()->{if(!config.optBoolean("play_test_enabled")||config.optBoolean("live_payments_enabled")){message("IMPLEMENTATION REQUIRED • Google Play test billing is not activated.");return;}
    account=config.optString("account_id");if(!account.matches("[a-f0-9]{64}")){message("Payment account configuration unavailable.");return;}connect();});
  }catch(Exception e){ui(()->message("IMPLEMENTATION REQUIRED • Payment backend is not connected."));}});
 }
 private void connect(){
  client=BillingClient.newBuilder(host).setListener((result,purchases)->ui(()->{
   checkout=false;
   if(result.getResponseCode()==BillingClient.BillingResponseCode.OK&&purchases!=null){for(Purchase p:purchases)process(p);}
   else if(result.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED){restore();}
   else message(result.getResponseCode()==BillingClient.BillingResponseCode.USER_CANCELED?"Checkout cancelled.":"Checkout unavailable. Try reopening the store.");
   updateButtons();
  })).enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).build();
  client.startConnection(new BillingClientStateListener(){
   public void onBillingSetupFinished(BillingResult result){ui(()->{
    if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){message("IMPLEMENTATION REQUIRED • Play Store billing unavailable.");return;}
    ready=true;loadProducts();restore();
   });}
   public void onBillingServiceDisconnected(){ui(()->{ready=false;updateButtons();message("Play Store disconnected. Reopen the store to retry.");});}
  });
 }
 private final Map<Integer,ProductDetails> products=new HashMap<>();
 private void updateButtons(){for(int i=0;i<buttons.length;i++)buttons[i].setEnabled(ready&&!checkout&&!verifying&&products.containsKey(i));}
 private ProductDetails.OneTimePurchaseOfferDetails offer(ProductDetails product){
  List<ProductDetails.OneTimePurchaseOfferDetails> offers=product.getOneTimePurchaseOfferDetailsList();
  if(offers==null||offers.size()!=1)return null; // Configure one ordinary, consumable purchase option per SKU.
  return offers.get(0);
 }
 private void loadProducts(){
  List<QueryProductDetailsParams.Product> list=new ArrayList<>();
  for(String id:IDS)list.add(QueryProductDetailsParams.Product.newBuilder().setProductId(id).setProductType(BillingClient.ProductType.INAPP).build());
  client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(list).build(),(result,details)->ui(()->{
   if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){message("IMPLEMENTATION REQUIRED • Product catalogue unavailable.");return;}
   products.clear();
   for(ProductDetails p:details.getProductDetailsList()){
    int i=Arrays.asList(IDS).indexOf(p.getProductId());ProductDetails.OneTimePurchaseOfferDetails o=offer(p);
    if(i>=0&&o!=null){products.put(i,p);buttons[i].setText(String.format(Locale.US,"%,d credits • %s",AMOUNTS[i],o.getFormattedPrice()));final int index=i;buttons[i].setOnClickListener(v->launch(index));}
   }
   updateButtons();if(!verifying)message(products.isEmpty()?"IMPLEMENTATION REQUIRED • Create the products in Play Console.":"Test checkout • Use a Google Play license tester and a test payment method.");
  }));
 }
 private void launch(int index){
  if(!ready||checkout||verifying||closed)return;
  ProductDetails p=products.get(index);if(p==null)return;
  ProductDetails.OneTimePurchaseOfferDetails o=offer(p);if(o==null)return;
  // Test-only backend rejects real purchases; never launch against an unconfigured environment.
  new android.app.AlertDialog.Builder(host).setTitle("Google Play license test")
   .setMessage("Choose a Google Play test payment method only. Do not select your real Etisalat, du or bank card yet. Real purchases are not supported by this build.")
   .setNegativeButton("Cancel",null).setPositiveButton("Continue to test checkout",(d,k)->{
    if(!ready||checkout||verifying||closed)return;
    BillingFlowParams.ProductDetailsParams item=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p).setOfferToken(o.getOfferToken()).build();
    checkout=true;updateButtons();
    BillingResult result=client.launchBillingFlow(host,BillingFlowParams.newBuilder().setProductDetailsParamsList(Collections.singletonList(item)).setObfuscatedAccountId(account).build());
    if(result.getResponseCode()!=BillingClient.BillingResponseCode.OK){checkout=false;updateButtons();message("Unable to start test checkout.");}
   }).show();
 }
 private void restore(){
  if(!ready||closed)return;
  client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),(r,purchases)->ui(()->{
   if(r.getResponseCode()==BillingClient.BillingResponseCode.OK&&purchases!=null)for(Purchase p:purchases)process(p);
  }));
 }
 private void process(Purchase p){
  if(p.getPurchaseState()==Purchase.PurchaseState.PENDING){message("Payment pending • no credits granted.");return;}
  if(p.getPurchaseState()!=Purchase.PurchaseState.PURCHASED||p.getProducts().size()!=1)return;
  String id=p.getProducts().get(0),token=p.getPurchaseToken();
  if(!Arrays.asList(IDS).contains(id)||!processing.add(token))return;
  verifying=true;updateButtons();message("Verifying purchase on secure server…");
  worker.execute(()->{
   boolean ok=false;
   try{JSONObject result=backend.call("/v1/payments/verify",new JSONObject().put("product_id",id).put("purchase_token",token));ok=result.optBoolean("verified")&&result.optBoolean("test_purchase");}catch(Exception ignored){}
   final boolean success=ok;
   ui(()->{processing.remove(token);verifying=!processing.isEmpty();updateButtons();
    if(success){message("Test purchase verified. Wallet updated.");onVerified.run();}
    else message("Not verified. No success recorded. Reopen store to retry verification; do not purchase again.");
   });
  });
 }
 void close(){closed=true;if(client!=null)client.endConnection();}
}
