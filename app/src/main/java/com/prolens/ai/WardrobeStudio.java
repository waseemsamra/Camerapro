package com.prolens.ai;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.ExecutorService;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

@androidx.media3.common.util.UnstableApi
final class WardrobeStudio {
 private static final String BASE=BuildConfig.ACCOUNT_BASE_URL;
 private static final String ALIAS="prolens_wardrobe_session_v1";
 private static final String[] CATS={"Casual","Luxury","Formal","Party wear","Traditional","Abaya","Streetwear","Sportswear","Accessories","Other"};
 private static final int MAX_IMAGE=3*1024*1024;
 static final int PICK_GARMENT=46,PICK_PORTRAIT=47,PICK_FILTER=48;
 private final MainActivity host;
 private final ExecutorService worker;
 private String access="",refresh="";
 private boolean loaded=false,shared=false;
 private volatile boolean running=false;
 private Uri portrait;
 private VideoWardrobeStudio videoWardrobe;private Uri pendingSmartVideo;private String pendingSmartTemplate;
 @androidx.media3.common.util.UnstableApi private VideoWardrobeStudio videoWardrobe(){if(videoWardrobe==null)videoWardrobe=new VideoWardrobeStudio(host,worker,(path,body)->api(path,body),()->{ensureSession();return access;});return videoWardrobe;}
 private String pendingId,pendingName;
 private int offset=0;
 private String filter="All";
 private android.app.Dialog catalog;
 private interface Work {Object run()throws Exception;}
 private interface Done {void run(Object value);}
 private static final class ApiError extends IOException { final int status; ApiError(int status,String message){super(message);this.status=status;} }
 WardrobeStudio(MainActivity h,ExecutorService w){host=h;worker=w;}
 private boolean alive(){return !host.isDestroyed()&&!host.isFinishing();}
 private int dp(int n){return (int)(host.getResources().getDisplayMetrics().density*n+.5f);}
 private LinearLayout column(){LinearLayout l=new LinearLayout(host);l.setOrientation(1);l.setPadding(dp(16),dp(8),dp(16),dp(8));return l;}
 private TextView text(String s,int size){TextView t=new TextView(host);t.setText(s);t.setTextSize(size);t.setPadding(0,dp(6),0,dp(6));return t;}
 private Button action(LinearLayout row,String name,Runnable click){Button b=new Button(host);b.setText(name);b.setAllCaps(false);row.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->click.run());return b;}
 private void note(String title,String message,Runnable back){if(!alive())return;new AlertDialog.Builder(host).setTitle(title).setMessage(message).setPositiveButton("OK",(d,k)->{if(back!=null)back.run();}).show();}
 private void async(String message,Work work,Done done){
  if(running||!alive())return;running=true;
  ProgressDialog p=new ProgressDialog(host);p.setMessage(message);p.setCancelable(false);p.show();
  worker.execute(()->{Object result=null;Exception failure=null;try{result=work.run();}catch(Exception e){failure=e;}catch(OutOfMemoryError e){failure=new IOException("Image too large");}
   final Object value=result;final Exception error=failure;host.runOnUiThread(()->{running=false;if(!alive())return;p.dismiss();if(error==null){done.run(value);}else{boolean expired=error instanceof ApiError&&((ApiError)error).status==401;note("Wardrobe",error.getMessage()==null?"Request failed":error.getMessage(),()->{if(expired){forget();login();}else if(accountEntry){accountEntry=false;showMenu();}else showMenu();});}});
  });
 }
 private JSONObject request(String path,JSONObject data,String token)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout((path.endsWith("try-on")||path.equals("/v1/style/account/edit"))?190000:60000);
  try{
   c.setRequestProperty("Accept","application/json");if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
   if(data!=null){byte[] body=data.toString().getBytes(StandardCharsets.UTF_8);c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setDoOutput(true);c.setFixedLengthStreamingMode(body.length);try(OutputStream out=c.getOutputStream()){out.write(body);}}
   int status=c.getResponseCode();InputStream input=status>=200&&status<300?c.getInputStream():c.getErrorStream();byte[] raw=input==null?new byte[0]:read(input,20*1024*1024);
   JSONObject j;try{j=new JSONObject(new String(raw,StandardCharsets.UTF_8));}catch(JSONException e){throw new ApiError(status,"Service HTTP "+status);}
   if(status<200||status>=300)throw new ApiError(status,j.optString("error","Service HTTP "+status));return j;
  }finally{c.disconnect();}
 }
 private static byte[] read(InputStream stream,int limit)throws IOException{try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>limit)throw new IOException("Response too large");out.write(buf,0,n);}return out.toByteArray();}}
 private JSONObject api(String path,JSONObject data)throws Exception{ensureSession();return request(path,data,access);}
 // A style session uses the same encrypted login. A returned 401 is an auth rejection before inference.
 JSONObject styleSessionRequest(String path,JSONObject data)throws Exception{
  ensureSession();try{return request(path,data,access);}catch(ApiError e){if(e.status!=401)throw e;refreshSession();return request(path,data,access);}
 }
 static boolean sessionExpired(Exception e){return e instanceof ApiError&&((ApiError)e).status==401;}
 private void refreshSession()throws Exception{
  if(refresh.isEmpty())throw new ApiError(401,"Sign in to ProLens first");
  try{JSONObject j=request("/v1/account/refresh",new JSONObject().put("refresh_token",refresh),"");if(j.optString("access_token").isEmpty()||j.optString("refresh_token").isEmpty())throw new ApiError(401,"Sign in again");accept(j);}catch(ApiError e){if(e.status==400||e.status==401){forget();throw new ApiError(401,"Sign in again");}throw e;}
 }
 private SharedPreferences prefs(){return host.getSharedPreferences("prolens_wardrobe_auth",Context.MODE_PRIVATE);}
 private SecretKey key(boolean create)throws Exception{
  KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);java.security.Key old=store.getKey(ALIAS,null);if(old instanceof SecretKey)return (SecretKey)old;if(!create)throw new IOException("No stored session");
  KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());return g.generateKey();
 }
 private void store()throws Exception{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));byte[] data=c.doFinal(new JSONObject().put("access",access).put("refresh",refresh).toString().getBytes(StandardCharsets.UTF_8));if(!prefs().edit().putString("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP)).putString("session",Base64.encodeToString(data,Base64.NO_WRAP)).commit())throw new IOException("Unable to store session");}
 private void load(){if(loaded)return;loaded=true;try{String value=prefs().getString("session","");if(value.isEmpty())return;Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(prefs().getString("iv",""),Base64.DEFAULT)));JSONObject j=new JSONObject(new String(c.doFinal(Base64.decode(value,Base64.DEFAULT)),StandardCharsets.UTF_8));access=j.getString("access");refresh=j.getString("refresh");}catch(Exception e){forget();}}
 private void forget(){access="";refresh="";loaded=true;prefs().edit().clear().apply();}
 private void accept(JSONObject j)throws Exception{access=j.optString("access_token","");refresh=j.optString("refresh_token","");if(!access.isEmpty()&&!refresh.isEmpty()){try{store();}catch(Exception e){prefs().edit().clear().apply();}}}
 private void ensureSession()throws Exception{
  load();if(refresh.isEmpty())throw new ApiError(401,"Sign in first");
  long expires=0;try{String[] parts=access.split("\\.");JSONObject claims=new JSONObject(new String(Base64.decode(parts[1],Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING),StandardCharsets.UTF_8));expires=claims.optLong("exp");}catch(Exception ignored){}
  if(expires<System.currentTimeMillis()/1000+60)refreshSession();
  if(access.isEmpty())throw new ApiError(401,"Sign in again");
 }
 void open(Uri source){if(!alive()||running)return;accountEntry=false;portrait=source;async("Opening wardrobe…",()->{load();return !refresh.isEmpty();},value->{if((Boolean)value)showMenu();else login();});}
 @androidx.media3.common.util.UnstableApi
 void openSmartTemplate(Uri source,String id){
  if(!alive()||running||source==null||SmartTemplates.find(id)==null)return;
  pendingNavigation=null;accountEntry=true;pendingSmartVideo=source;pendingSmartTemplate=id;
  async("Opening AI Smart Template…",()->{load();return !refresh.isEmpty();},value->{if((Boolean)value)continueSmartTemplate();else login();});
 }
 @androidx.media3.common.util.UnstableApi
 private void continueSmartTemplate(){
  Uri source=pendingSmartVideo;String id=pendingSmartTemplate;pendingSmartVideo=null;pendingSmartTemplate=null;
  if(source!=null&&SmartTemplates.find(id)!=null)videoWardrobe().pickedTemplate(source,id);
 }
 private boolean accountEntry=false;
 private static final int BG=0xff101114, CARD=0xff1c1e23, GOLD=0xffe5c68c, FG=0xfff5f3ef, SOFT=0xffb4b6bd;
 private android.graphics.drawable.GradientDrawable shape(int fill,int stroke,int radius){
  android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
 }
 private LinearLayout accountColumn(){LinearLayout l=column();l.setPadding(dp(22),dp(18),dp(22),dp(16));l.setBackground(shape(BG,0xff34363c,22));return l;}
 private TextView smallLabel(String value,int size,int color){TextView t=text(value,size);t.setTextColor(color);t.setPadding(0,dp(3),0,dp(4));return t;}
 private void heading(LinearLayout l,String title,String subtitle){TextView mark=smallLabel("P R O L E N S   A I",10,GOLD);mark.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);l.addView(mark);TextView h=smallLabel(title,20,FG);h.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);l.addView(h);l.addView(smallLabel(subtitle,12,SOFT));}
 private void space(LinearLayout l,int h){l.addView(new View(host),new LinearLayout.LayoutParams(1,dp(h)));}
 private EditText field(LinearLayout l,String label,String hint,int type){
  l.addView(smallLabel(label,11,SOFT));EditText e=new EditText(host);e.setTextSize(13);e.setTextColor(FG);e.setHintTextColor(0xff8e9099);e.setHint(hint);e.setSingleLine(true);e.setInputType(type);e.setPadding(dp(12),0,dp(12),0);e.setBackground(shape(CARD,0xff383a42,10));l.addView(e,new LinearLayout.LayoutParams(-1,dp(48)));return e;
 }
 private Button accountButton(LinearLayout l,String label,boolean primary,Runnable click){
  Button b=new Button(host);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setTextColor(primary?BG:FG);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setMinimumHeight(dp(48));b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(primary?GOLD:CARD,primary?0:0xff383a42,12),null));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(b,p);b.setOnClickListener(v->click.run());return b;
 }
 private android.app.Dialog accountDialog(LinearLayout content){
  android.app.Dialog d=new android.app.Dialog(host);d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);ScrollView scroll=new ScrollView(host);scroll.setFillViewport(false);scroll.addView(content);d.setContentView(scroll);d.show();android.view.Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));w.setLayout(Math.min(host.getResources().getDisplayMetrics().widthPixels-dp(24),dp(420)),-2);w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.7f);}return d;
 }
 private android.app.Dialog navPage;
 private String pendingNavigation;
 private String sectionFor(LinearLayout content){
  String title=content.getChildCount()>1&&content.getChildAt(1) instanceof TextView?((TextView)content.getChildAt(1)).getText().toString().toLowerCase(java.util.Locale.ROOT):"";
  if(title.contains("creative workspace"))return StudioNavigation.DASHBOARD;
  if(title.contains("ai video wardrobe"))return StudioNavigation.VIDEO_WARDROBE;
  if(title.contains("creation"))return StudioNavigation.CREATIONS;
  if(title.contains("plan")||title.contains("subscription"))return StudioNavigation.MEMBERSHIP;
  if(title.contains("wallet")||title.contains("credit")||title.contains("withdraw"))return StudioNavigation.WALLET;
  if(title.contains("account")||title.contains("profile")||title.contains("social"))return StudioNavigation.ACCOUNT;
  if(title.contains("filter"))return StudioNavigation.FILTERS;
  return StudioNavigation.WARDROBE;
 }
 private android.app.Dialog premiumPage(LinearLayout content){
  android.app.Dialog previous=navPage;
  android.app.Dialog d=new android.app.Dialog(host,android.R.style.Theme_Material_NoActionBar);
  ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
  // Attach the new page before releasing the old page: avoid flashing the camera behind menu transitions.
  StudioNavigation.show(d,scroll,sectionFor(content),this::navigate);navPage=d;
  if(previous!=null&&previous!=d&&previous.isShowing())previous.dismiss();
  return d;
 }
 private void closeNavigationPage(){android.app.Dialog old=navPage;navPage=null;if(old!=null&&old.isShowing())old.dismiss();}
 void navigate(String key){
  if(!alive()||running)return;
  if(!StudioNavigation.FILTERS.equals(key))filterEditSource=null;
  if(StudioNavigation.CAMERA.equals(key)){closeNavigationPage();return;}
  if(StudioNavigation.VIDEO.equals(key)){closeNavigationPage();host.openVideoFromMenu();return;}
  if(StudioNavigation.EDIT.equals(key)){closeNavigationPage();host.openEditFromMenu();return;}
  if(StudioNavigation.TEMPLATES.equals(key)){closeNavigationPage();host.openTemplatesFromMenu();return;}
  if(StudioNavigation.STYLES.equals(key)){closeNavigationPage();host.openStylesFromMenu();return;}
  pendingNavigation=null;
  async("Opening studio…",()->{load();return !refresh.isEmpty();},res->{
   boolean signedIn=(Boolean)res;
   if(!signedIn&&StudioNavigation.MEMBERSHIP.equals(key)){plansPage(false,()->{closeNavigationPage();openAccount();});return;}
   if(!signedIn){pendingNavigation=key;accountEntry=true;closeNavigationPage();login();return;}
   navigateSignedIn(key);
  });
 }
 private void navigateSignedIn(String key){
  accountEntry=true;
  switch(key){
   case StudioNavigation.DASHBOARD:accountHome();break;
   case StudioNavigation.WARDROBE:accountEntry=false;portrait=null;showMenu();break;
   case StudioNavigation.VIDEO_WARDROBE:videoHub();break;
   case StudioNavigation.CREATIONS:creationsPage();break;
   case StudioNavigation.WALLET:summary();break;
   case StudioNavigation.MEMBERSHIP:plansPage(true,this::accountHome);break;
   case StudioNavigation.FILTERS:filterStore();break;
   case StudioNavigation.ACCOUNT:accountSettings();break;
   default:accountHome();
  }
 }
 private void accountSettings(){
  async("Loading your account…",()->{ensureSession();return true;},ignored->{
   LinearLayout l=pageColumn();heading(l,"My account",displayEmail());space(l,14);
   accountButton(l,"Connected social accounts",true,this::socialAccounts);
   accountButton(l,"Membership & plans",false,()->plansPage(true,this::accountSettings));
   accountButton(l,"Wallet & credits",false,this::summary);
   accountButton(l,"Sign out",false,()->{closeNavigationPage();pendingNavigation=null;async("Signing out…",()->{try{api("/v1/account/logout",new JSONObject());}catch(Exception ignoredFailure){}finally{forget();}return true;},v->login());});
   accountButton(l,"Back to dashboard",false,this::accountHome);premiumPage(l);
  });
 }
 private void videoHub(){
  async("Loading your video creations…",()->api("/v1/video/history",null),res->{
   JSONObject j=(JSONObject)res;LinearLayout l=pageColumn();heading(l,"AI Video Wardrobe","Create an AI-styled clip or replay your existing videos.");
   accountButton(l,"+ Create new AI video",true,()->videoWardrobe().startCustom());
   section(l,"YOUR VIDEO CREATIONS");JSONArray jobs=j.optJSONArray("jobs");
   if(jobs==null||jobs.length()==0){LinearLayout c=premiumCard(l);c.addView(smallLabel("No videos yet",15,FG));c.addView(smallLabel("Your existing video edits will appear here.",12,SOFT));}
   else for(int i=0;i<jobs.length();i++){JSONObject job=jobs.optJSONObject(i);if(job!=null)creationCard(l,job,()->{closeNavigationPage();openCreation(job,this::videoHub);});}
   accountButton(l,"Refresh videos",false,this::videoHub);premiumPage(l);
  });
 }
 private void creationsPage(){
  async("Loading your creations…",()->api("/v1/account/summary",null),res->{
   JSONObject j=(JSONObject)res;LinearLayout l=pageColumn();heading(l,"My creations","Open your completed outfits and AI videos.");
   accountButton(l,"Refresh creations",false,this::creationsPage);
   JSONArray history=j.optJSONArray("history");
   if(history==null||history.length()==0){LinearLayout c=premiumCard(l);c.addView(smallLabel("No creations yet",15,FG));c.addView(smallLabel("Your completed and pending creations appear here.",12,SOFT));}
   else for(int i=0;i<history.length();i++){JSONObject g=history.optJSONObject(i);if(g!=null)creationCard(l,g,()->{closeNavigationPage();openCreation(g,this::creationsPage);});}
   accountButton(l,"My video jobs",true,()->{closeNavigationPage();videoWardrobe().history(this::creationsPage);});premiumPage(l);
  });
 }
 private void creationCard(LinearLayout l,JSONObject g,Runnable action){
  LinearLayout card=premiumCard(l);card.addView(smallLabel(g.optString("outfit_name","Outfit"),15,FG));
  card.addView(smallLabel(g.optString("status")+"  •  "+creationDate(g.optString("created_at")),11,SOFT));card.addView(smallLabel("Open creation  ›",12,GOLD));
  card.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(CARD,0xff383a42,16),null));card.setFocusable(true);card.setContentDescription(g.optString("outfit_name","Outfit")+", "+g.optString("status")+", open creation");card.setOnClickListener(v->{if(!running)action.run();});
 }
 private LinearLayout pageColumn(){LinearLayout l=column();l.setPadding(dp(20),dp(20),dp(20),dp(24));l.setBackgroundColor(BG);return l;}
 private LinearLayout premiumCard(LinearLayout parent){
  LinearLayout card=new LinearLayout(host);card.setOrientation(1);card.setPadding(dp(15),dp(14),dp(15),dp(14));card.setBackground(shape(CARD,0xff383a42,16));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);parent.addView(card,lp);return card;
 }
 private void section(LinearLayout l,String s){TextView t=smallLabel(s,14,FG);t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);l.addView(t);space(l,5);}
 private void featurePair(LinearLayout parent,String a,String sa,Runnable ac,String b,String sb,Runnable bc){
  LinearLayout row=new LinearLayout(host);row.setOrientation(0);parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
  featureTile(row,a,sa,ac);featureTile(row,b,sb,bc);space(parent,8);
 }
 private void featureTile(LinearLayout row,String title,String sub,Runnable click){
  LinearLayout tile=new LinearLayout(host);tile.setOrientation(1);tile.setPadding(dp(12),dp(13),dp(12),dp(13));tile.setMinimumHeight(dp(104));tile.setGravity(android.view.Gravity.CENTER_VERTICAL);
  tile.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(CARD,0xff383a42,14),null));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);row.addView(tile,lp);tile.addView(smallLabel(title,15,GOLD));tile.addView(smallLabel(sub,12,SOFT));tile.setFocusable(true);tile.setContentDescription(title+", "+sub);tile.setOnClickListener(v->click.run());
 }
 private void creditCard(LinearLayout l,JSONObject j){LinearLayout card=premiumCard(l);card.setBackground(shape(0xff28231b,0xff695638,18));card.addView(smallLabel("AVAILABLE AI CREDITS",11,GOLD));TextView balance=smallLabel(j.has("credits")&&!j.isNull("credits")?String.format(java.util.Locale.US,"%,d",j.optLong("credits")):"Unavailable",32,GOLD);balance.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);card.addView(balance);String membership=j.optString("paid_until","");card.addView(smallLabel("Membership: "+(j.isNull("paid_until")||membership.isEmpty()?"Not active":membership.startsWith("9999-")?"Lifetime":creationDate(membership)),12,FG));}
 void openAccount(){if(!alive()||running)return;pendingNavigation=null;accountEntry=true;async("Opening account…",()->{load();return !refresh.isEmpty();},v->{if((Boolean)v)accountHome();else login();});}
 private boolean startupShown=false;
 void promptSignInOnLaunch(Runnable ready){if(!alive()||startupShown)return;startupShown=true;welcomeAnimation(()->{if(alive())ready.run();});}

 private void login(){login(false,"");}
 private void login(boolean registering,String previousEmail){
  if(!alive())return;LinearLayout l=accountColumn();heading(l,registering?"Create account":"Welcome back",registering?"Create your private ProLens account.":"Sign in to your creative workspace.");space(l,12);
  EditText email=field(l,"EMAIL ADDRESS","you@example.com",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setText(previousEmail);email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS);space(l,8);
  EditText pass=field(l,"PASSWORD",registering?"At least 8 characters":"Enter your password",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);pass.setAutofillHints(registering?"newPassword":View.AUTOFILL_HINT_PASSWORD);
  CheckBox reveal=new CheckBox(host);reveal.setText("Show password");reveal.setTextSize(11);reveal.setTextColor(SOFT);l.addView(reveal);reveal.setOnCheckedChangeListener((b,checked)->{pass.setTransformationMethod(checked?android.text.method.HideReturnsTransformationMethod.getInstance():android.text.method.PasswordTransformationMethod.getInstance());pass.setSelection(pass.length());});
  TextView feedback=smallLabel("",12,0xffffb0a1);l.addView(feedback);final android.app.Dialog[] holder=new android.app.Dialog[1];
  Button submit=accountButton(l,registering?"Create account":"Sign in",true,()->{String e=email.getText().toString().trim(),p=pass.getText().toString();if(!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()){email.setError("Enter a valid email");return;}if(p.isEmpty()||(registering&&p.length()<8)){pass.setError(registering?"Use at least 8 characters":"Enter your password");return;}if(running)return;running=true;feedback.setText("Connecting securely…");worker.execute(()->{JSONObject result=null;Exception error=null;try{result=request(registering?"/v1/account/signup":"/v1/account/login",new JSONObject().put("email",e).put("password",p),"");boolean verify=result.optBoolean("verification_required");if(!verify){if(result.optString("access_token").isEmpty()||result.optString("refresh_token").isEmpty())throw new IOException("No account session returned");accept(result);}}catch(Exception ex){error=ex;}final JSONObject response=result;final Exception failure=error;host.runOnUiThread(()->{running=false;if(!alive()||holder[0]==null||!holder[0].isShowing())return;if(failure!=null){feedback.setText(failure.getMessage()==null?"Unable to connect. Try again.":failure.getMessage());return;}holder[0].dismiss();if(response.optBoolean("verification_required"))note("Check your email","Confirm your email, then return to sign in.",()->login(false,e));else if(pendingSmartVideo!=null&&pendingSmartTemplate!=null){welcomeAnimation(this::continueSmartTemplate);}else if(pendingNavigation!=null){String target=pendingNavigation;pendingNavigation=null;welcomeAnimation(()->navigateSignedIn(target));}else if(accountEntry)welcomeAnimation(this::accountHome);else welcomeAnimation(this::showMenu);});});});
  accountButton(l,registering?"Already registered? Sign in":"New here? Create account",false,()->{if(running)return;String e=email.getText().toString().trim();holder[0].dismiss();login(!registering,e);});
  accountButton(l,"Continue to camera",false,()->{if(!running){pendingNavigation=null;pendingSmartVideo=null;pendingSmartTemplate=null;holder[0].dismiss();}});accountButton(l,"Plans & pricing",false,()->{if(!running){String e=email.getText().toString().trim();holder[0].dismiss();plansPage(false,()->login(registering,e));}});space(l,4);TextView footer=smallLabel("Your camera works offline. Cloud features require an account.",11,SOFT);footer.setGravity(android.view.Gravity.CENTER);l.addView(footer);holder[0]=accountDialog(l);holder[0].setCancelable(false);
 }
 private void welcomeAnimation(Runnable next){
  if(!alive())return;android.app.Dialog d=new android.app.Dialog(host,android.R.style.Theme_Material_NoActionBar);d.setCancelable(false);
  android.widget.FrameLayout frame=new android.widget.FrameLayout(host);frame.setBackgroundColor(BG);
  LinearLayout center=new LinearLayout(host);center.setOrientation(1);center.setGravity(android.view.Gravity.CENTER);center.setPadding(dp(24),dp(24),dp(24),dp(24));
  android.widget.FrameLayout.LayoutParams cp=new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.CENTER);frame.addView(center,cp);
  ImageView logo=new ImageView(host);logo.setImageResource(R.drawable.prolens_icon);logo.setContentDescription("ProLens AI");center.addView(logo,new LinearLayout.LayoutParams(dp(112),dp(112)));
  space(center,16);TextView name=smallLabel("P R O L E N S   A I",17,GOLD);name.setGravity(android.view.Gravity.CENTER);center.addView(name);
  space(center,5);TextView tagline=smallLabel("Your creative workspace",12,SOFT);tagline.setGravity(android.view.Gravity.CENTER);center.addView(tagline);
  space(center,22);ProgressBar progress=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(GOLD));center.addView(progress,new LinearLayout.LayoutParams(dp(80),dp(3)));
  StudioSafeArea.show(d,frame,BG);
  logo.setScaleX(.78f);logo.setScaleY(.78f);logo.setAlpha(.15f);logo.setRotation(-35f);logo.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f).setDuration(650).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
  name.setAlpha(0f);tagline.setAlpha(0f);name.animate().alpha(1f).setStartDelay(170).setDuration(380).start();tagline.animate().alpha(1f).setStartDelay(300).setDuration(380).start();
  new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{if(d.isShowing())d.dismiss();if(alive())next.run();},1150);
 }
 private String displayEmail(){try{String[] parts=access.split("\\.");JSONObject claims=new JSONObject(new String(Base64.decode(parts[1],Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING),StandardCharsets.UTF_8));return claims.optString("email","Signed-in account");}catch(Exception e){return "Signed-in account";}}
 private void accountHome(){async("Loading your account…",()->api("/v1/account/summary",null),res->{JSONObject j=(JSONObject)res;LinearLayout l=pageColumn();heading(l,"Your creative workspace",displayEmail());space(l,16);creditCard(l,j);
  section(l,"YOUR STUDIO");final android.app.Dialog[] holder=new android.app.Dialog[1];
  featurePair(l,"Pro Camera","Capture your next creation",()->holder[0].dismiss(),"My wardrobe","Private & premium outfits",()->navigate(StudioNavigation.WARDROBE));
  featurePair(l,"Wallet & history","Credits and recent activity",()->navigate(StudioNavigation.WALLET),"Plans & pricing","Compare Pro memberships",()->navigate(StudioNavigation.MEMBERSHIP));
  section(l,"RECENT CREATIONS");JSONArray history=j.optJSONArray("history");if(history==null||history.length()==0){LinearLayout empty=premiumCard(l);empty.addView(smallLabel("Your creations will appear here",14,FG));empty.addView(smallLabel("Explore the wardrobe to create your first outfit.",12,SOFT));}else for(int i=0;i<Math.min(3,history.length());i++){JSONObject g=history.optJSONObject(i);if(g!=null)creationCard(l,g,()->{closeNavigationPage();openCreation(g);});}
  accountButton(l,"All creations",false,()->navigate(StudioNavigation.CREATIONS));
  accountButton(l,"My video creations",false,()->{holder[0].dismiss();videoWardrobe().history(this::accountHome);});
  accountButton(l,"Refresh creations",false,this::accountHome);
  accountButton(l,"AI Video Wardrobe",true,()->navigate(StudioNavigation.VIDEO_WARDROBE));
  accountButton(l,"Premium filters • test store",true,()->navigate(StudioNavigation.FILTERS));
  section(l,"ACCOUNT");accountButton(l,"Connected social accounts",true,this::socialAccounts);
  accountButton(l,"Sign out",false,()->{holder[0].dismiss();async("Signing out…",()->{try{api("/v1/account/logout",new JSONObject());}catch(Exception ignored){}finally{forget();}return true;},v->login());});
  accountButton(l,"Back to camera",true,()->holder[0].dismiss());holder[0]=premiumPage(l);
 });}
 private String creationDate(String timestamp){
  try{return java.time.OffsetDateTime.parse(timestamp).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a",java.util.Locale.getDefault()));}catch(Exception ignored){return timestamp;}
 }
 private void openCreation(JSONObject generation){openCreation(generation,this::accountHome);}
 private void openCreation(JSONObject generation,Runnable back){
  String id=generation.optString("id");
  if(id.isEmpty()){note("Creation unavailable","The generation has no saved ID.",back);return;}
  async("Opening creation…",()->{
   try{return api("/v1/video/status?id="+Uri.encode(id),null);}
   catch(ApiError e){if(e.status==404)return null;throw e;}
  },result->{
   if(result instanceof JSONObject){videoWardrobe().openJob((JSONObject)result,back);return;}
   note(generation.optString("outfit_name","Creation"),"Status: "+generation.optString("status")+
       "\nCreated: "+creationDate(generation.optString("created_at"))+"\nCredits: "+generation.optInt("credits")+
       "\nPhoto results are saved in your gallery when generated; this older history entry does not contain a cloud preview.",back);
  });
 }
 private void showMenu(){
  if(!alive()||running)return;if(access.isEmpty()&&refresh.isEmpty()){login();return;}
  LinearLayout l=pageColumn();heading(l,"Fashion studio","Your private and premium clothing collections.");space(l,16);final android.app.Dialog[] d=new android.app.Dialog[1];
  featurePair(l,"My clothes","Your private collection",()->{d[0].dismiss();shared=false;offset=0;filter="All";loadCatalog();},"Premium catalog","Explore shared outfits",()->{d[0].dismiss();shared=true;offset=0;filter="All";loadCatalog();});
  accountButton(l,"AI Video Wardrobe",true,()->navigate(StudioNavigation.VIDEO_WARDROBE));
  accountButton(l,"Creator marketplace",true,()->{d[0].dismiss();marketHome();});
  section(l,"ADD TO YOUR LIBRARY");
  accountButton(l,"+ Add from gallery",true,()->{d[0].dismiss();pick(PICK_GARMENT);});
  accountButton(l,"Save last camera photo",false,()->{d[0].dismiss();Uri last=host.wardrobeLastPhoto();if(last==null)note("No camera photo","Capture a garment first, then open the clothing library.",this::showMenu);else add(last);});
  section(l,"YOUR ACCOUNT");accountButton(l,"Wallet & generation history",false,()->{d[0].dismiss();summary();});
  accountButton(l,"My dashboard",false,()->{d[0].dismiss();accountEntry=true;accountHome();});
  accountButton(l,"Sign out",false,()->{d[0].dismiss();async("Signing out…",()->{try{api("/v1/account/logout",new JSONObject());}finally{forget();}return true;},v->login());});
  accountButton(l,"Back to camera",false,()->d[0].dismiss());d[0]=premiumPage(l);
 }
 private void filterStore(){
  if(!alive()||running)return;
  async("Loading filter licenses…",()->{
   try{return api("/v1/filters/catalog",null);}
   catch(ApiError e){
    if(e.status!=404)throw e;
    JSONArray rows=new JSONArray();
    String[][] catalog={{"silk","Silk Editorial","20"},{"amber","Amber Luxe","20"},{"noir","Noir Pro","30"},{"pearl","Pearl Light","20"},{"azure","Azure Cinema","20"},{"rose","Rose Film","30"}};
    for(String[] item:catalog)rows.put(new JSONObject().put("id",item[0]).put("name",item[1]).put("credits",Integer.parseInt(item[2])).put("owned",false));
    return new JSONObject().put("enabled",false).put("test_only",true).put("backend_unavailable",true).put("items",rows);
   }
  },res->{
   JSONObject j=(JSONObject)res; boolean enabled=j.optBoolean("enabled")&&j.optBoolean("test_only");
   LinearLayout l=pageColumn();heading(l,"Premium filters",enabled?"Staging credits only. No real purchases.":j.optBoolean("backend_unavailable")?"Filter server is not deployed yet. Catalog preview only; purchases and export disabled.":"Premium filter testing is not enabled for this account.");
   final android.app.Dialog[] d=new android.app.Dialog[1];JSONArray items=j.optJSONArray("items");
   if(items!=null)for(int i=0;i<items.length();i++){
    JSONObject item=items.optJSONObject(i);if(item==null)continue;
    String id=item.optString("id"),name=item.optString("name");int price=item.optInt("credits");
    boolean owned=item.optBoolean("owned");
    Button b=accountButton(l,name+" • "+(owned?"Owned":price+" credits"),false,()->{
     if(!enabled)return;d[0].dismiss();
     if(owned)filterSource(id,name);
     else new AlertDialog.Builder(host).setTitle("Unlock "+name+"?").setMessage("Spend "+price+" staging credits once. No real money.").setNegativeButton("Cancel",(x,k)->filterStore()).setPositiveButton("Unlock",(x,k)->async("Verifying purchase…",()->api("/v1/filters/buy",new JSONObject().put("id",id).put("credits",price)),v->{if(((JSONObject)v).optBoolean("owned")&&((JSONObject)v).optBoolean("test_only"))filterStore();else note("Purchase not confirmed","Refresh the catalog before trying again.",this::filterStore);})).setOnCancelListener(x->filterStore()).show();
    });b.setEnabled(enabled&&(owned||price>0));
   }
   accountButton(l,"Refresh catalog",false,()->{d[0].dismiss();filterStore();});
   accountButton(l,"Back to account",false,()->{d[0].dismiss();accountHome();});d[0]=premiumPage(l);
  });
 }
 private String filterId,filterName;
 private Uri filterEditSource;
 void openPhotoFilters(Uri source){filterEditSource=source;navigate(StudioNavigation.FILTERS);}
 private void filterSource(String id,String name){
  filterId=id;filterName=name;
  if(filterEditSource!=null){Uri selected=filterEditSource;filterEditSource=null;filterStrength(id,name,selected);return;}
  String[] choices={"Last captured photo","Import from gallery"};
  new AlertDialog.Builder(host).setTitle(name).setItems(choices,(x,k)->{
   if(k==0){Uri u=host.wardrobeLastPhoto();if(u==null)note("No photo","Capture a photo first or import one.",()->filterSource(id,name));else filterStrength(id,name,u);}
   else pick(PICK_FILTER);
  }).setNegativeButton("Back",(x,k)->filterStore()).setOnCancelListener(x->filterStore()).show();
 }
 private void filterStrength(String id,String name,Uri uri){
  SeekBar amount=new SeekBar(host);amount.setMax(100);amount.setProgress(100);
  amount.setContentDescription("Filter intensity");
  new AlertDialog.Builder(host).setTitle(name+" • intensity").setView(amount).setNegativeButton("Back",(x,k)->filterStore()).setPositiveButton("Preview",(x,k)->filterPreview(id,name,uri,amount.getProgress()/100f)).show();
 }
 private Bitmap filtered(String id,Uri uri,float intensity,int maxPixels)throws Exception{
  if(!id.matches("[a-z]{1,24}"))throw new IOException("Invalid filter");
  JSONObject recipe=api("/v1/filters/recipe?id="+id,null);
  Bitmap source=PhotoStudio.load(host.getApplicationContext(),uri,maxPixels);
  try{return PremiumFilters.render(source,id,recipe,intensity);}finally{source.recycle();}
 }
 private void filterPreview(String id,String name,Uri uri,float intensity){
  async("Checking ownership and rendering preview…",()->filtered(id,uri,intensity,600000),v->{
   Bitmap b=(Bitmap)v;ImageView image=new ImageView(host);image.setAdjustViewBounds(true);image.setMaxHeight(dp(360));image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(b);
   AlertDialog dialog=new AlertDialog.Builder(host).setTitle(name+" • "+Math.round(intensity*100)+"%").setView(image).setNegativeButton("Adjust",(x,k)->filterStrength(id,name,uri)).setNeutralButton("Back",(x,k)->filterStore()).setPositiveButton("Save copy",(x,k)->filterSave(id,name,uri,intensity)).create();
   dialog.setOnDismissListener(x->{image.setImageDrawable(null);b.recycle();});dialog.show();
  });
 }
 private void filterSave(String id,String name,Uri uri,float intensity){
  async("Checking ownership and saving…",()->{
   Bitmap b=filtered(id,uri,intensity,8000000);try{return PhotoStudio.save(host.getApplicationContext(),b,"ProLens_Premium_"+id);}finally{b.recycle();}
  },v->note("Filter saved","A separate JPEG copy was saved to your gallery. Original unchanged.",this::filterStore));
 }
 private void pick(int request){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);host.startActivityForResult(i,request);}
 void onPicked(int request,Uri uri){if(request==VideoWardrobeStudio.PICK_VIDEO&&uri!=null){videoWardrobe().picked(uri);return;}if(uri==null){pendingId=null;return;}if(request==PICK_FILTER&&filterId!=null){filterStrength(filterId,filterName,uri);}else if(request==PICK_GARMENT)add(uri);else if(request==PICK_PORTRAIT&&pendingId!=null){portrait=uri;confirmTry();}}
 private static String encode(Bitmap bitmap)throws IOException{try(ByteArrayOutputStream b=new ByteArrayOutputStream()){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,88,b)||b.size()>MAX_IMAGE)throw new IOException("Image exceeds 3 MB");return Base64.encodeToString(b.toByteArray(),Base64.NO_WRAP);}}
 private String encode(Uri uri)throws Exception{Bitmap b=PhotoStudio.load(host.getApplicationContext(),uri,1500000);try{return encode(b);}finally{b.recycle();}}
 private void add(Uri uri){
  LinearLayout form=column();EditText name=new EditText(host);name.setHint("Outfit name");name.setSingleLine();name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});form.addView(name);
  Spinner category=new Spinner(host);category.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,CATS));form.addView(category);
  CheckBox share=new CheckBox(host);share.setText("Submit to shared paid catalog (optional)");form.addView(share);
  CheckBox rights=new CheckBox(host);rights.setText("I have permission to share this clothing image and any people shown.");rights.setEnabled(false);form.addView(rights);share.setOnCheckedChangeListener((v,on)->{rights.setEnabled(on);if(!on)rights.setChecked(false);});
  form.addView(text("Your private outfits are stored in your account. Shared submissions require admin approval. Upload garment photos, not personal portraits.",13));
  AlertDialog d=new AlertDialog.Builder(host).setTitle("Save clothing photo").setView(form).setPositiveButton("Upload",null).setNegativeButton("Cancel",(x,k)->showMenu()).create();d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{String label=name.getText().toString().trim(),cat=String.valueOf(category.getSelectedItem());boolean publish=share.isChecked();if(label.isEmpty()){name.setError("Enter an outfit name");return;}if(publish&&!rights.isChecked()){rights.setError("Permission required");return;}d.dismiss();async("Uploading garment…",()->api("/v1/wardrobe/add",new JSONObject().put("name",label).put("category",cat).put("share",publish).put("rights_confirmed",publish).put("image",encode(uri))),res->{shared=false;offset=0;filter="All";note("Outfit saved",publish?"Saved privately. Sharing is pending review.":"Saved privately to your account.",this::loadCatalog);});}));d.show();
 }
 private void loadCatalog(){async("Loading clothing catalog…",()->api("/v1/wardrobe/list",new JSONObject().put("category",filter).put("shared",shared).put("offset",offset)),res->renderCatalog((JSONObject)res));}
 private void renderCatalog(JSONObject result){
  if(!alive())return;LinearLayout layout=pageColumn();heading(layout,shared?"Premium clothing catalog":"My wardrobe",shared?"Explore approved shared outfits.":"Your private fashion collection.");space(layout,10);String[] categories=new String[CATS.length+1];categories[0]="All";System.arraycopy(CATS,0,categories,1,CATS.length);
  Spinner select=new Spinner(host);select.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,categories));select.setSelection(Math.max(0,java.util.Arrays.asList(categories).indexOf(filter)));layout.addView(select);
  accountButton(layout,"Apply category",false,()->{filter=String.valueOf(select.getSelectedItem());offset=0;catalog.dismiss();loadCatalog();});
  JSONArray items=result.optJSONArray("items");if(items==null||items.length()==0){LinearLayout empty=premiumCard(layout);empty.addView(smallLabel("No matching outfits",15,FG));empty.addView(smallLabel("Choose another category or add a garment.",12,SOFT));}
  final java.util.ArrayList<ImageView> images=new java.util.ArrayList<>();final java.util.ArrayList<String> links=new java.util.ArrayList<>();
  LinearLayout gridRow=null;int shown=0;
  if(items!=null)for(int i=0;i<items.length();i++){
   JSONObject item=items.optJSONObject(i);if(item==null)continue;String id=item.optString("id"),name=item.optString("name");
   if(shown%2==0){gridRow=new LinearLayout(host);gridRow.setOrientation(0);layout.addView(gridRow,new LinearLayout.LayoutParams(-1,-2));}
   LinearLayout row=new LinearLayout(host);row.setOrientation(1);row.setPadding(dp(8),dp(8),dp(8),dp(8));row.setBackground(shape(CARD,0xff383a42,14));LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(0,-2,1);cardLp.setMargins(dp(4),dp(5),dp(4),dp(5));gridRow.addView(row,cardLp);shown++;
   ImageView img=new ImageView(host);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setContentDescription(name);img.setBackground(shape(0xff292b31,0,10));img.setClipToOutline(true);row.addView(img,new LinearLayout.LayoutParams(-1,dp(152)));images.add(img);links.add(item.optString("image_url"));
   LinearLayout details=new LinearLayout(host);details.setOrientation(1);details.setPadding(0,dp(6),0,0);row.addView(details,new LinearLayout.LayoutParams(-1,-2));details.addView(smallLabel(name,14,FG));details.addView(smallLabel(item.optString("category")+(item.optBoolean("approved")?" • Shared":item.optBoolean("sharing_requested")?" • Pending review":" • Private"),11,SOFT));
   accountButton(details,"Try on video",false,()->{catalog.dismiss();videoWardrobe().choose(id,name);});
   accountButton(details,"Try on",true,()->{catalog.dismiss();pendingId=id;pendingName=name;choosePortrait();});
   if(!shared)accountButton(details,"Delete",false,()->new AlertDialog.Builder(host).setTitle("Delete "+name+"?").setMessage("This removes the clothing reference from your account and the shared catalog.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,k)->{catalog.dismiss();async("Deleting outfit…",()->api("/v1/wardrobe/delete",new JSONObject().put("id",id)),res->{offset=0;loadCatalog();});}).show());
  }
  if(shown%2==1&&gridRow!=null)gridRow.addView(new View(host),new LinearLayout.LayoutParams(0,1,1));
  if(offset>0)accountButton(layout,"Previous page",false,()->{offset=Math.max(0,offset-24);catalog.dismiss();loadCatalog();});
  if(!result.isNull("next_offset"))accountButton(layout,"Next page",false,()->{offset=result.optInt("next_offset");catalog.dismiss();loadCatalog();});
  accountButton(layout,"Back to fashion studio",false,()->{catalog.dismiss();showMenu();});
  catalog=premiumPage(layout);
  final android.app.Dialog current=catalog;
  worker.execute(()->{for(int i=0;i<links.size();i++){if(!alive()||!current.isShowing())break;Bitmap bitmap=null;HttpURLConnection c=null;try{URL url=new URL(links.get(i));if(!"https".equals(url.getProtocol()))continue;c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(7000);c.setReadTimeout(7000);if(c.getResponseCode()!=200)continue;byte[] raw=read(c.getInputStream(),MAX_IMAGE);BitmapFactory.Options b=new BitmapFactory.Options();b.inSampleSize=4;bitmap=BitmapFactory.decodeByteArray(raw,0,raw.length,b);}catch(Exception|OutOfMemoryError ignored){}finally{if(c!=null)c.disconnect();}final Bitmap ready=bitmap;final ImageView target=images.get(i);host.runOnUiThread(()->{if(ready==null)return;if(alive()&&current.isShowing())target.setImageBitmap(ready);else ready.recycle();});}});
 }
 private void choosePortrait(){
  if(portrait==null){pick(PICK_PORTRAIT);return;}
  new AlertDialog.Builder(host).setTitle("Choose your portrait").setItems(new String[]{"Use portrait selected in Styles","Choose another photo"},(d,i)->{if(i==0)confirmTry();else pick(PICK_PORTRAIT);}).setNegativeButton("Cancel",(d,k)->showMenu()).show();
 }
 private void confirmTry(){
  if(portrait==null||pendingId==null)return;final Uri source=portrait;final String id=pendingId,name=pendingName;
  new AlertDialog.Builder(host).setTitle("Try on "+name+"?").setMessage("Your portrait and the clothing reference will be sent to the AI image provider. Active paid membership and available credits are required. Your original is kept; this is an AI preview, not an exact fit guarantee. Only continue if you have permission to use the images.").setNegativeButton("Cancel",(d,k)->showMenu()).setPositiveButton("Agree & create",(d,k)->{pendingId=null;async("Generating outfit preview…",()->{
   JSONObject j=api("/v1/wardrobe/try-on",new JSONObject().put("id",id).put("image",encode(source)));if(!j.optBoolean("generated"))throw new IOException("Generation not confirmed");byte[] pixels=Base64.decode(j.getString("image"),Base64.DEFAULT);BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(pixels,0,pixels.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0||(long)bounds.outWidth*bounds.outHeight>10000000)throw new IOException("Invalid result dimensions");Bitmap b=BitmapFactory.decodeByteArray(pixels,0,pixels.length);if(b==null)throw new IOException("Invalid image result");try{return PhotoStudio.save(host.getApplicationContext(),b,"ProLens_Wardrobe");}finally{b.recycle();}
  },result->host.wardrobeResult(source,(Uri)result,name));}).show();
 }
 private void summary(){async("Loading your account…",()->api("/v1/account/summary",null),res->{JSONObject j=(JSONObject)res;LinearLayout l=pageColumn();heading(l,"My wallet","Manage your AI credits and membership.");space(l,14);creditCard(l,j);
  final android.app.Dialog[] d=new android.app.Dialog[1];
  accountButton(l,"Plans & pricing",true,()->{d[0].dismiss();plansPage(true,this::summary);});
  accountButton(l,"Purchase AI credits",false,()->{d[0].dismiss();purchasePage();});
  accountButton(l,"Transfer credits & marketplace",false,()->{d[0].dismiss();marketHome();});
  section(l,"CREATOR EARNINGS");LinearLayout earnings=premiumCard(l);earnings.addView(smallLabel("Real-money earnings • Not activated",15,FG));earnings.addView(smallLabel("AI credits cannot be converted into cash. Creator earnings and withdrawal availability will be shown here after provider approval.",12,SOFT));
  accountButton(earnings,"Withdrawal options",false,()->{d[0].dismiss();withdrawalPage();});
  accountButton(l,"Credit transaction history",false,()->{d[0].dismiss();creditHistory();});
  section(l,"GENERATION HISTORY");JSONArray history=j.optJSONArray("history");if(history==null||history.length()==0){LinearLayout empty=premiumCard(l);empty.addView(smallLabel("No generations yet",15,FG));empty.addView(smallLabel("Your outfit generation activity will appear here.",12,SOFT));}
  else for(int i=0;i<history.length();i++){JSONObject g=history.optJSONObject(i);if(g!=null){LinearLayout card=premiumCard(l);card.addView(smallLabel(g.optString("outfit_name","Outfit generation"),15,FG));card.addView(smallLabel(g.optString("status")+"  •  "+g.optInt("credits")+" credits",13,GOLD));card.addView(smallLabel(g.optString("created_at"),11,SOFT));}}
  accountButton(l,"Back",true,()->{d[0].dismiss();if(accountEntry)accountHome();else showMenu();});d[0]=premiumPage(l);
 });}

 private void plansPage(boolean signedIn,Runnable back){
  if(!alive())return;LinearLayout l=pageColumn();heading(l,"Choose your plan","Free camera. Optional Pro membership.");space(l,14);
  LinearLayout free=premiumCard(l);free.addView(smallLabel("FREE • AED 0",19,GOLD));free.addView(smallLabel("Camera, local HDR/night modes, free color finishes and offline photo editing. No subscription required.",13,FG));
  LinearLayout pro=premiumCard(l);pro.setBackground(shape(0xff28231b,0xff695638,18));pro.addView(smallLabel("PRO",20,GOLD));pro.addView(smallLabel("Premium wardrobe membership and access to eligible separately metered AI services when activated. Cloud generation uses additional credits.",13,FG));
  TextView state=smallLabel(signedIn?"Checking beta availability…":"Pro subscriptions are coming soon. Sign in to check beta eligibility.",13,GOLD);l.addView(state);
  Button[] plans={accountButton(l,"Monthly • AED 19.99 (proposed)",true,()->{}),accountButton(l,"Annual • AED 179.99 (proposed)",true,()->{})};
  for(Button btn:plans)btn.setEnabled(false);
  l.addView(smallLabel("Indicative UAE prices, not active offers. Actual localized prices and renewal terms will be provided by Google Play. No AI credits are included.",12,SOFT));
  final android.app.Dialog[] d=new android.app.Dialog[1];accountButton(l,"Back",false,()->{d[0].dismiss();back.run();});d[0]=premiumPage(l);
  if(signedIn){PlaySubscriptionStore store=new PlaySubscriptionStore(host,worker,(path,body)->api(path,body),state,plans);d[0].setOnDismissListener(x->store.close());store.start();}
 }
 private void purchasePage(){
  if(!alive())return;LinearLayout l=pageColumn();heading(l,"Purchase AI credits","Secure Google Play checkout • UAE payment methods");space(l,14);
  LinearLayout information=premiumCard(l);information.addView(smallLabel("GOOGLE PLAY BILLING",12,GOLD));information.addView(smallLabel("e& (Etisalat), du and eligible cards may appear in Google's checkout. Carrier eligibility is determined by Google Play.",13,FG));information.addView(smallLabel("License-test only. Do not pay with real money until live billing is approved.",12,SOFT));
  TextView state=smallLabel("Checking implementation status…",13,GOLD);l.addView(state);
  Button[] packages=new Button[PlayCreditStore.AMOUNTS.length];
  section(l,"CREDIT PACKAGES");
  String[] prices={"12.99","54.99","99.99","449.99","849.99"};for(int i=0;i<packages.length;i++){packages[i]=accountButton(l,String.format(java.util.Locale.US,"%,d credits • AED %s (proposed)",PlayCreditStore.AMOUNTS[i],prices[i]),false,()->{});packages[i].setEnabled(false);}
  l.addView(smallLabel("Prices will be supplied by Google Play. Credits are for digital services only and cannot be withdrawn.",12,SOFT));
  final android.app.Dialog[] d=new android.app.Dialog[1];
  accountButton(l,"Back to wallet",false,()->{d[0].dismiss();summary();});
  d[0]=premiumPage(l);
  PlayCreditStore store=new PlayCreditStore(host,worker,(path,body)->api(path,body),state,packages,()->{if(alive())Toast.makeText(host,"Verified test purchase. Refresh wallet to see balance.",Toast.LENGTH_LONG).show();});
  d[0].setOnDismissListener(x->store.close());store.start();
 }
 private void withdrawalPage(){
  if(!alive())return;LinearLayout l=pageColumn();heading(l,"Creator withdrawals","Implementation required");space(l,12);
  LinearLayout card=premiumCard(l);card.addView(smallLabel("EARNINGS NOT ACTIVATED",13,GOLD));card.addView(smallLabel("Only eligible real creator earnings may be withdrawn. Purchased or granted AI credits are never cash.",13,FG));
  section(l,"PAYOUT OPTIONS");
  for(String[] row:new String[][]{{"UAE bank account • IBAN","Provider onboarding, KYC and payout verification required."},{"Debit card","Only if an approved payout provider supports eligible UAE cards."},{"Credit card","Purchases and eligible original-payment refunds only; not cash withdrawals."}}){LinearLayout tile=premiumCard(l);tile.addView(smallLabel(row[0],15,FG));tile.addView(smallLabel(row[1],12,SOFT));}
  Button withdraw=accountButton(l,"Request withdrawal • Not activated",true,()->{});withdraw.setEnabled(false);
  final android.app.Dialog[] d=new android.app.Dialog[1];accountButton(l,"Back to wallet",false,()->{d[0].dismiss();summary();});d[0]=premiumPage(l);
 }
 private void creditHistory(){
  if(!alive())return;LinearLayout l=pageColumn();heading(l,"Credit history","Purchases, grants, generation usage and refunds");TextView state=smallLabel("Loading verified transactions…",12,SOFT);l.addView(state);
  final android.app.Dialog[] d=new android.app.Dialog[1];accountButton(l,"Back to wallet",false,()->{d[0].dismiss();summary();});d[0]=premiumPage(l);
  worker.execute(()->{try{JSONObject result=api("/v1/payments/ledger",null);host.runOnUiThread(()->{if(!alive()||!d[0].isShowing())return;JSONArray rows=result.optJSONArray("transactions");state.setText(rows==null||rows.length()==0?"No transactions yet.":"Latest transactions");if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject tx=rows.optJSONObject(i);if(tx==null)continue;LinearLayout card=premiumCard(l);long n=tx.optLong("amount");card.addView(smallLabel(tx.optString("kind")+" • "+(n>0?"+":"")+n+" credits",15,GOLD));card.addView(smallLabel(tx.optString("created_at"),11,SOFT));}});}
   catch(Exception e){host.runOnUiThread(()->{if(alive()&&d[0].isShowing())state.setText("IMPLEMENTATION REQUIRED • Transaction service is not deployed or unavailable.");});}});
 }

 private void marketHome(){
  if(!alive())return;LinearLayout l=pageColumn();heading(l,"Creator marketplace","Trade digital fashion licenses and send in-app credits.");space(l,12);
  TextView status=smallLabel("Checking marketplace availability…",13,GOLD);l.addView(status);
  LinearLayout card=premiumCard(l);card.addView(smallLabel("TEST CREDITS ONLY",12,GOLD));card.addView(smallLabel("Digital outfit references, not physical clothing. No cash conversion. All live marketplace operations are disabled.",13,FG));
  final android.app.Dialog[] d=new android.app.Dialog[1];
  Button transfer=accountButton(l,"Send credits",true,()->{d[0].dismiss();marketTransfer();});
  Button shop=accountButton(l,"Browse outfits",false,()->{d[0].dismiss();marketListings();});
  Button sell=accountButton(l,"Set outfit price",false,()->{d[0].dismiss();marketPrice();});
  transfer.setEnabled(false);shop.setEnabled(false);sell.setEnabled(false);
  accountButton(l,"Marketplace transaction history",false,()->{d[0].dismiss();marketHistory();});
  accountButton(l,"Back to wallet",false,()->{d[0].dismiss();summary();});d[0]=premiumPage(l);
  worker.execute(()->{try{JSONObject j=api("/v1/market/config",null);host.runOnUiThread(()->{if(!alive()||!d[0].isShowing())return;boolean enabled=j.optBoolean("enabled")&&"staging_test_only".equals(j.optString("mode"));status.setText(enabled?"Staging only • Your test user ID: "+j.optString("user_id"):"IMPLEMENTATION REQUIRED • Marketplace staging not activated.");transfer.setEnabled(enabled);shop.setEnabled(enabled);sell.setEnabled(enabled);});}catch(Exception e){host.runOnUiThread(()->{if(alive()&&d[0].isShowing())status.setText("IMPLEMENTATION REQUIRED • Marketplace backend unavailable.");});}});
 }
 private void marketTransfer(){
  LinearLayout l=pageColumn();heading(l,"Send credits","Authorized test accounts only");space(l,12);
  EditText recipient=field(l,"RECIPIENT TEST USER ID","Choose test account",android.text.InputType.TYPE_CLASS_TEXT);recipient.setFocusable(false);
  EditText units=field(l,"CREDITS","100",android.text.InputType.TYPE_CLASS_NUMBER);TextView status=smallLabel("",12,GOLD);l.addView(status);
  final android.app.Dialog[] d=new android.app.Dialog[1];final String[] request={java.util.UUID.randomUUID().toString()};
  accountButton(l,"Choose recipient",false,()->marketPicker("/v1/market/recipients","Choose test recipient","label",recipient));
  Button send=accountButton(l,"Review transfer",true,()->{
   try{String id=java.util.UUID.fromString(recipient.getText().toString().trim()).toString();int n=Integer.parseInt(units.getText().toString());if(n<1||n>100000)throw new IllegalArgumentException();
    new AlertDialog.Builder(host).setTitle("Confirm test transfer").setMessage("Send "+n+" non-cash credits to "+id+"?").setNegativeButton("Cancel",null).setPositiveButton("Send",(x,k)->{
     try{recipient.setEnabled(false);units.setEnabled(false);JSONObject body=new JSONObject().put("recipient_id",id).put("credits",n).put("request_id",request[0]);marketSubmit("/v1/market/transfer",body,status,d[0]);}catch(Exception e){status.setText("Invalid transfer.");}}).show();
   }catch(Exception e){status.setText("Enter a valid recipient UUID and amount.");}
  });
  accountButton(l,"Back",false,()->{d[0].dismiss();marketHome();});d[0]=premiumPage(l);
 }
 private void marketPrice(){
  LinearLayout l=pageColumn();heading(l,"Set outfit price","Only your approved clothing references can be listed.");space(l,12);
  EditText outfit=field(l,"APPROVED OUTFIT ID","Choose your approved outfit",android.text.InputType.TYPE_CLASS_TEXT);outfit.setFocusable(false);accountButton(l,"Choose outfit",false,()->marketPicker("/v1/market/my-outfits","Choose approved outfit","name",outfit));
  EditText units=field(l,"PRICE IN CREDITS","100",android.text.InputType.TYPE_CLASS_NUMBER);
  CheckBox active=new CheckBox(host);active.setText("Listing active");active.setTextColor(FG);active.setChecked(true);l.addView(active);
  TextView status=smallLabel("",12,GOLD);l.addView(status);final android.app.Dialog[] d=new android.app.Dialog[1];
  accountButton(l,"Save test listing",true,()->{try{int n=Integer.parseInt(units.getText().toString());if(n<1||n>100000)throw new IllegalArgumentException();marketSubmit("/v1/market/price",new JSONObject().put("outfit_id",java.util.UUID.fromString(outfit.getText().toString().trim()).toString()).put("price_credits",n).put("active",active.isChecked()),status,d[0]);}catch(Exception e){status.setText("Enter a valid outfit UUID and price.");}});
  accountButton(l,"Back",false,()->{d[0].dismiss();marketHome();});d[0]=premiumPage(l);
 }
 private void marketListings(){
  LinearLayout l=pageColumn();heading(l,"Shop creator outfits","Test license purchases • No cash value");TextView status=smallLabel("Loading listings…",12,GOLD);l.addView(status);final android.app.Dialog[] d=new android.app.Dialog[1];
  accountButton(l,"Back",false,()->{d[0].dismiss();marketHome();});d[0]=premiumPage(l);
  worker.execute(()->{try{JSONObject result=api("/v1/market/listings",null);host.runOnUiThread(()->{if(!alive()||!d[0].isShowing())return;JSONArray rows=result.optJSONArray("items");status.setText(rows==null||rows.length()==0?"No approved listings yet.":"Available test listings");if(rows==null)return;for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item==null)continue;JSONObject outfit=item.optJSONObject("clothing_library");if(outfit==null)continue;LinearLayout card=premiumCard(l);card.addView(smallLabel(outfit.optString("name","Digital outfit"),16,FG));card.addView(smallLabel(outfit.optString("category")+" • "+item.optLong("price_credits")+" credits",13,GOLD));String request=java.util.UUID.randomUUID().toString();accountButton(card,"Buy test license",true,()->new AlertDialog.Builder(host).setTitle("Confirm test purchase").setMessage("Spend "+item.optLong("price_credits")+" test credits? This grants a digital outfit license. Staging license enforcement requires the database migration; generation credits and active membership remain separate.").setNegativeButton("Cancel",null).setPositiveButton("Buy",(x,k)->{try{marketSubmit("/v1/market/buy",new JSONObject().put("recipient_id",item.optString("seller_id")).put("outfit_id",item.optString("outfit_id")).put("credits",item.optLong("price_credits")).put("request_id",request),status,d[0]);}catch(Exception e){status.setText("Invalid listing.");}}).show());}});}catch(Exception e){host.runOnUiThread(()->{if(alive()&&d[0].isShowing())status.setText("Listings unavailable.");});}});
 }
 private void marketSubmit(String path,JSONObject data,TextView status,android.app.Dialog dialog){
  status.setText("Submitting test request…");
  worker.execute(()->{try{JSONObject result=api(path,data);boolean ok=result.optBoolean("completed")||result.optBoolean("updated");host.runOnUiThread(()->{if(alive()&&dialog.isShowing())status.setText(ok?"Test operation confirmed. Return to wallet to refresh.":"Operation not confirmed.");});}catch(Exception e){host.runOnUiThread(()->{if(alive()&&dialog.isShowing())status.setText("Not confirmed. Retry the same request or check your wallet before a new operation.");});}});
 }

 private void socialAccounts(){
  if(!alive())return;LinearLayout l=pageColumn();heading(l,"Connected social accounts","Manage permission to publish to your social profiles.");space(l,14);
  LinearLayout intro=premiumCard(l);intro.addView(smallLabel("YOUR ACCOUNT, YOUR CONTROL",12,GOLD));intro.addView(smallLabel("Connect through the official platform login. Normal sharing stays available. Direct publishing is not enabled.",13,FG));intro.addView(smallLabel("Never enter your social media password or access token into ProLens.",12,SOFT));
  String[] ids={"instagram","tiktok","facebook"}, names={"Instagram","TikTok","Facebook"};TextView[] states=new TextView[3];Button[] actions=new Button[3];final android.app.Dialog[] d=new android.app.Dialog[1];
  for(int i=0;i<ids.length;i++){LinearLayout card=premiumCard(l);card.addView(smallLabel(names[i],18,GOLD));states[i]=smallLabel("Checking integration…",12,SOFT);card.addView(states[i]);actions[i]=accountButton(card,"Connect "+names[i],false,()->{});actions[i].setEnabled(false);}
  accountButton(l,"Refresh connections",false,()->{d[0].dismiss();socialAccounts();});
  accountButton(l,"Back to profile",true,()->{d[0].dismiss();accountHome();});d[0]=premiumPage(l);
  worker.execute(()->{try{JSONObject res=api("/v1/social/status",null);JSONArray rows=res.optJSONArray("accounts");host.runOnUiThread(()->{if(!alive()||!d[0].isShowing())return;
   for(int i=0;i<ids.length;i++){final int index=i;JSONObject row=null;if(rows!=null)for(int j=0;j<rows.length();j++){JSONObject candidate=rows.optJSONObject(j);if(candidate!=null&&ids[i].equals(candidate.optString("provider"))){row=candidate;break;}}
    boolean enabled=row!=null&&row.optBoolean("available"),connected=enabled&&row.optBoolean("connected");states[i].setText(!enabled?"IMPLEMENTATION REQUIRED • provider configuration":connected?row.optString("display_name")+" • Connected (publishing disabled)\nToken expiry: "+row.optString("expires_at"):"Not connected • staging authorization only");
    actions[i].setText((connected?"Disconnect ":"Connect ")+names[i]);actions[i].setEnabled(enabled);
    actions[i].setOnClickListener(v->{if(connected)new AlertDialog.Builder(host).setTitle("Disconnect "+names[index]+"?").setMessage("Remove ProLens authorization for this account.").setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(x,k)->socialAction(ids[index],true,states[index],actions[index],d[0])).show();else socialAction(ids[index],false,states[index],actions[index],d[0]);});
   }
  });}catch(Exception e){host.runOnUiThread(()->{if(alive()&&d[0].isShowing())for(TextView state:states)state.setText("IMPLEMENTATION REQUIRED • Social backend unavailable");});}});
 }
 private void socialAction(String provider,boolean disconnect,TextView state,Button button,android.app.Dialog dialog){
  button.setEnabled(false);state.setText(disconnect?"Revoking authorization…":"Preparing official authorization…");
  worker.execute(()->{try{JSONObject r=api(disconnect?"/v1/social/disconnect":"/v1/social/start",new JSONObject().put("provider",provider));host.runOnUiThread(()->{if(!alive()||!dialog.isShowing())return;
   if(disconnect&&r.optBoolean("disconnected")){dialog.dismiss();socialAccounts();return;}
   Uri url=Uri.parse(r.optString("authorization_url"));if(!disconnect&&"https".equals(url.getScheme())&&"www.tiktok.com".equals(url.getHost())&&"/v2/auth/authorize/".equals(url.getPath())){try{host.startActivity(new Intent(Intent.ACTION_VIEW,url));state.setText("Complete the official login, then return and refresh.");}catch(Exception e){state.setText("Unable to open browser.");}}else state.setText("Authorization not confirmed.");
   button.setEnabled(true);
  });}catch(Exception e){host.runOnUiThread(()->{if(alive()&&dialog.isShowing()){state.setText("Not completed. Check provider configuration or revoke access in platform settings.");button.setEnabled(true);}});}});
 }

 private void marketPicker(String endpoint,String title,String labelKey,EditText destination){
  worker.execute(()->{try{JSONObject result=api(endpoint,null);JSONArray items=result.optJSONArray("items");host.runOnUiThread(()->{if(!alive()||!destination.isAttachedToWindow()||!destination.isEnabled())return;
   if(items==null||items.length()==0){new AlertDialog.Builder(host).setTitle(title).setMessage("No eligible items available.").setPositiveButton("OK",null).show();return;}
   java.util.ArrayList<String> names=new java.util.ArrayList<>(),ids=new java.util.ArrayList<>();
   for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&!item.optString("id").isEmpty()){names.add(item.optString(labelKey,item.optString("id")));ids.add(item.optString("id"));}}
   new AlertDialog.Builder(host).setTitle(title).setItems(names.toArray(new String[0]),(d,which)->{destination.setText(ids.get(which));destination.setContentDescription(names.get(which));}).setNegativeButton("Cancel",null).show();
  });}catch(Exception e){host.runOnUiThread(()->{if(alive()&&destination.isAttachedToWindow())Toast.makeText(host,"No eligible choices: verify staging setup.",Toast.LENGTH_LONG).show();});}});
 }
 private void marketHistory(){
  LinearLayout l=pageColumn();heading(l,"Marketplace history","Transfers and digital outfit purchases");TextView state=smallLabel("Loading transactions…",12,GOLD);l.addView(state);final android.app.Dialog[] d=new android.app.Dialog[1];accountButton(l,"Back",false,()->{d[0].dismiss();marketHome();});d[0]=premiumPage(l);
  worker.execute(()->{try{JSONObject config=api("/v1/market/config",null),result=api("/v1/market/history",null);String uid=config.optString("user_id");JSONArray rows=result.optJSONArray("events");host.runOnUiThread(()->{if(!alive()||!d[0].isShowing())return;state.setText(rows==null||rows.length()==0?"No marketplace transactions yet.":"Latest marketplace transactions");
   if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject event=rows.optJSONObject(i);if(event==null)continue;boolean outgoing=uid.equals(event.optString("sender_id"));LinearLayout card=premiumCard(l);card.addView(smallLabel(event.optString("kind").equals("transfer")?(outgoing?"Credits sent":"Credits received"):(outgoing?"Outfit license purchased":"Outfit license sold"),15,FG));card.addView(smallLabel((outgoing?"−":"+")+event.optLong("amount")+" credits",16,GOLD));card.addView(smallLabel(event.optString("created_at"),11,SOFT));}
  });}catch(Exception e){host.runOnUiThread(()->{if(alive()&&d[0].isShowing())state.setText("Marketplace history unavailable. Check staging configuration.");});}});
 }

}

