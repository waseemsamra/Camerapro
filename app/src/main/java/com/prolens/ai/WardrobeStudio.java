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

final class WardrobeStudio {
 private static final String BASE="https://camerapro-production.up.railway.app";
 private static final String ALIAS="prolens_wardrobe_session_v1";
 private static final String[] CATS={"Casual","Luxury","Formal","Party wear","Traditional","Abaya","Streetwear","Sportswear","Accessories","Other"};
 private static final int MAX_IMAGE=3*1024*1024;
 static final int PICK_GARMENT=46,PICK_PORTRAIT=47;
 private final MainActivity host;
 private final ExecutorService worker;
 private String access="",refresh="";
 private boolean loaded=false,shared=false;
 private volatile boolean running=false;
 private Uri portrait;
 private String pendingId,pendingName;
 private int offset=0;
 private String filter="All";
 private AlertDialog catalog;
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
   final Object value=result;final Exception error=failure;host.runOnUiThread(()->{running=false;if(!alive())return;p.dismiss();if(error==null){done.run(value);}else{boolean expired=error instanceof ApiError&&((ApiError)error).status==401;note("Wardrobe",error.getMessage()==null?"Request failed":error.getMessage(),()->{if(expired){access="";refresh="";loaded=true;login();}else showMenu();});}});
  });
 }
 private JSONObject request(String path,JSONObject data,String token)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(path.endsWith("try-on")?190000:60000);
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
  if(expires<System.currentTimeMillis()/1000+60){try{accept(request("/v1/account/refresh",new JSONObject().put("refresh_token",refresh),""));}catch(ApiError e){if(e.status==400||e.status==401){forget();throw new ApiError(401,"Sign in again");}throw e;}}
  if(access.isEmpty())throw new ApiError(401,"Sign in again");
 }
 void open(Uri source){if(!alive()||running)return;portrait=source;async("Opening wardrobe…",()->{load();return !refresh.isEmpty();},value->{if((Boolean)value)showMenu();else login();});}
 private void login(){
  if(!alive())return;LinearLayout form=column();form.addView(text("Sign in to save outfits across devices, access your credits and use the paid clothing catalog.",14));
  EditText email=new EditText(host);email.setHint("Email");email.setSingleLine();email.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);form.addView(email);
  EditText pass=new EditText(host);pass.setHint("Password (8+ characters)");pass.setSingleLine();pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(pass);
  AlertDialog d=new AlertDialog.Builder(host).setTitle("ProLens account").setView(form).setPositiveButton("Sign in",null).setNeutralButton("Create account",null).setNegativeButton("Close",null).create();
  d.setOnShowListener(v->{for(int button:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEUTRAL})d.getButton(button).setOnClickListener(x->{String e=email.getText().toString().trim(),p=pass.getText().toString();if(!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()){email.setError("Enter a valid email");return;}if(p.length()<8){pass.setError("Use at least 8 characters");return;}d.dismiss();async("Connecting account…",()->{JSONObject j=request(button==AlertDialog.BUTTON_POSITIVE?"/v1/account/login":"/v1/account/signup",new JSONObject().put("email",e).put("password",p),"");accept(j);return j.optBoolean("verification_required");},result->{if((Boolean)result)note("Check your email","Confirm your email, then return and sign in.",this::login);else showMenu();});});});d.show();
 }
 private void showMenu(){
  if(!alive()||running)return;if(access.isEmpty()&&refresh.isEmpty()){login();return;}
  String[] options={"My clothes","Shared premium catalog","Add from gallery","Save last camera photo as clothing","Wallet & generation history","Sign out"};
  new AlertDialog.Builder(host).setTitle("Clothing library").setItems(options,(d,i)->{
   if(i==0||i==1){shared=i==1;offset=0;filter="All";loadCatalog();}
   else if(i==2)pick(PICK_GARMENT);
   else if(i==3){Uri last=host.wardrobeLastPhoto();if(last==null)note("No camera photo","Capture a garment first, then open the clothing library.",this::showMenu);else add(last);}
   else if(i==4)summary();
   else async("Signing out…",()->{try{api("/v1/account/logout",new JSONObject());}finally{forget();}return true;},v->login());
  }).setNegativeButton("Close",null).show();
 }
 private void pick(int request){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);host.startActivityForResult(i,request);}
 void onPicked(int request,Uri uri){if(uri==null){pendingId=null;return;}if(request==PICK_GARMENT)add(uri);else if(request==PICK_PORTRAIT&&pendingId!=null){portrait=uri;confirmTry();}}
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
  if(!alive())return;LinearLayout layout=column();String[] categories=new String[CATS.length+1];categories[0]="All";System.arraycopy(CATS,0,categories,1,CATS.length);
  Spinner select=new Spinner(host);select.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,categories));select.setSelection(Math.max(0,java.util.Arrays.asList(categories).indexOf(filter)));layout.addView(select);
  action(layout,"Apply category",()->{filter=String.valueOf(select.getSelectedItem());offset=0;catalog.dismiss();loadCatalog();});
  JSONArray items=result.optJSONArray("items");if(items==null||items.length()==0)layout.addView(text("No matching outfits.",15));
  final java.util.ArrayList<ImageView> images=new java.util.ArrayList<>();final java.util.ArrayList<String> links=new java.util.ArrayList<>();
  if(items!=null)for(int i=0;i<items.length();i++){
   JSONObject item=items.optJSONObject(i);if(item==null)continue;String id=item.optString("id"),name=item.optString("name");
   LinearLayout row=new LinearLayout(host);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setPadding(0,dp(5),0,dp(5));layout.addView(row);
   ImageView img=new ImageView(host);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setContentDescription(name);row.addView(img,new LinearLayout.LayoutParams(dp(78),dp(100)));images.add(img);links.add(item.optString("image_url"));
   LinearLayout details=new LinearLayout(host);details.setOrientation(1);details.setPadding(dp(8),0,0,0);row.addView(details,new LinearLayout.LayoutParams(0,-2,1));details.addView(text(name,16));details.addView(text(item.optString("category")+(item.optBoolean("approved")?" • Shared":item.optBoolean("sharing_requested")?" • Pending review":" • Private"),12));
   action(details,"Try on",()->{catalog.dismiss();pendingId=id;pendingName=name;choosePortrait();});
   if(!shared)action(details,"Delete",()->new AlertDialog.Builder(host).setTitle("Delete "+name+"?").setMessage("This removes the clothing reference from your account and the shared catalog.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,k)->{catalog.dismiss();async("Deleting outfit…",()->api("/v1/wardrobe/delete",new JSONObject().put("id",id)),res->{offset=0;loadCatalog();});}).show());
  }
  if(offset>0)action(layout,"Previous page",()->{offset=Math.max(0,offset-24);catalog.dismiss();loadCatalog();});
  if(!result.isNull("next_offset"))action(layout,"Next page",()->{offset=result.optInt("next_offset");catalog.dismiss();loadCatalog();});
  ScrollView scroll=new ScrollView(host);scroll.addView(layout);
  catalog=new AlertDialog.Builder(host).setTitle(shared?"Premium clothing catalog":"My clothes").setView(scroll).setPositiveButton("Back",(d,k)->showMenu()).create();catalog.show();
  final AlertDialog current=catalog;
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
 private void summary(){async("Loading your account…",()->api("/v1/account/summary",null),res->{JSONObject j=(JSONObject)res;LinearLayout l=column();l.addView(text("Available AI credits: "+j.optLong("credits"),22));l.addView(text("Paid membership until: "+(j.isNull("paid_until")?"Not active":j.optString("paid_until")),14));l.addView(text("Recent outfit generations",18));JSONArray history=j.optJSONArray("history");if(history==null||history.length()==0)l.addView(text("No generations yet.",14));else for(int i=0;i<history.length();i++){JSONObject g=history.optJSONObject(i);if(g!=null)l.addView(text(g.optString("outfit_name")+" • "+g.optString("status")+" • "+g.optInt("credits")+" credits\n"+g.optString("created_at"),13));}ScrollView scroll=new ScrollView(host);scroll.addView(l);new AlertDialog.Builder(host).setTitle("Wallet & history").setView(scroll).setPositiveButton("Back",(d,k)->showMenu()).show();});}
}
