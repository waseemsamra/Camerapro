package com.prolens.ai;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;

/** Local-only social image export. No account access or automatic publishing. */
final class SocialExport {
 private static final int INK=0xff0b0c0f,GOLD=0xffe5c68c,PANEL=0xff191b20,FG=0xfff6f3ed;
 private static final String[] TITLES={"Instagram • Portrait post","Instagram • 3:4 post","Instagram • Square post","Instagram • Story / Reel cover","TikTok • Photo post","Facebook • Portrait post","Facebook • Square post","Facebook • Story","Facebook • Landscape post","Original • No fixed size"};
 private static final int[] W={1080,1080,1080,1080,1080,1080,1080,1080,1200,0};
 private static final int[] H={1350,1440,1080,1920,1920,1350,1080,1920,630,0};
 private static final String[] TARGET={"com.instagram.android","com.instagram.android","com.instagram.android","com.instagram.android","com.zhiliaoapp.musically","com.facebook.katana","com.facebook.katana","com.facebook.katana","com.facebook.katana",""};
 private final Activity host;private final ExecutorService worker;private final Uri source;
 private boolean active=true,working=false,pending=false,exporting=false;private int revision;private Bitmap displayed;
 private Dialog dialog;private ImageView preview;private Spinner platforms,formats;private int[] available={0,1,2,3};private RadioGroup framing;private TextView status;private Button save,share;
 SocialExport(Activity host,ExecutorService worker,Uri source){this.host=host;this.worker=worker;this.source=source;}
 private int dp(int n){return (int)(n*host.getResources().getDisplayMetrics().density+.5f);}
 private TextView label(String s,int size,int color){TextView t=new TextView(host);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));return t;}
 private android.graphics.drawable.GradientDrawable bg(int color){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));return d;}
 private Button button(String s,boolean primary){Button b=new Button(host);b.setText(s);b.setTextSize(13);b.setAllCaps(false);b.setTextColor(primary?INK:FG);b.setBackgroundTintList(null);b.setBackground(bg(primary?GOLD:PANEL));return b;}
 void open(){
  if(host.isDestroyed()||host.isFinishing())return;
  dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
  LinearLayout root=new LinearLayout(host);root.setOrientation(1);root.setPadding(dp(16),dp(10),dp(16),dp(10));root.setBackgroundColor(INK);
  root.addView(label("PROLENS AI / SOCIAL STUDIO",12,GOLD));root.addView(label("Share your masterpiece",23,FG));
  preview=new ImageView(host);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);preview.setBackground(bg(PANEL));preview.setContentDescription("Social export framing preview");root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
  ScrollView scroll=new ScrollView(host);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,.85f));LinearLayout controls=new LinearLayout(host);controls.setOrientation(1);scroll.addView(controls);
  controls.addView(label("CHOOSE PLATFORM",12,GOLD));platforms=new Spinner(host);platforms.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,new String[]{"Instagram","TikTok","Facebook","Other / original"}));controls.addView(platforms);controls.addView(label("POST FORMAT",12,GOLD));formats=new Spinner(host);controls.addView(formats);setPlatform(0);
  controls.addView(label("IMAGE FRAMING",12,GOLD));framing=new RadioGroup(host);framing.setOrientation(RadioGroup.HORIZONTAL);
  RadioButton fit=new RadioButton(host);fit.setId(View.generateViewId());fit.setText("Fit whole photo");fit.setTextColor(FG);framing.addView(fit,new RadioGroup.LayoutParams(0,-2,1));
  RadioButton crop=new RadioButton(host);crop.setId(View.generateViewId());crop.setText("Fill / crop");crop.setTextColor(FG);framing.addView(crop,new RadioGroup.LayoutParams(0,-2,1));framing.check(fit.getId());controls.addView(framing);
  status=label("Preparing preview…",12,GOLD);controls.addView(status);
  controls.addView(label("Fit preserves the full image using dark padding. Fill crops the edges. Original photo is unchanged. The receiving app may apply its own crop or compression.",12,FG));
  LinearLayout actions=new LinearLayout(host);root.addView(actions);save=button("Save copy",false);share=button("Share photo",true);for(Button b:new Button[]{save,share}){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));actions.addView(b,p);b.setEnabled(false);}
  Button close=button("Done",false);root.addView(close,new LinearLayout.LayoutParams(-1,dp(44)));close.setOnClickListener(v->{if(!exporting)dialog.dismiss();});
  platforms.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){setPlatform(pos);change();}public void onNothingSelected(AdapterView<?> p){}});
  formats.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){change();}public void onNothingSelected(AdapterView<?> p){}});
  framing.setOnCheckedChangeListener((g,id)->change());save.setOnClickListener(v->export(false));share.setOnClickListener(v->export(true));
  dialog.setOnDismissListener(d->{active=false;preview.setImageDrawable(null);if(displayed!=null){displayed.recycle();displayed=null;}});
  dialog.setContentView(root);dialog.show();Window window=dialog.getWindow();if(window!=null){window.setLayout(-1,-1);window.setStatusBarColor(INK);window.setNavigationBarColor(INK);}change();
 }
 private void setPlatform(int platform){available=platform==1?new int[]{4}:platform==2?new int[]{5,6,7,8}:platform==3?new int[]{9}:new int[]{0,1,2,3};String[] names=new String[available.length];for(int i=0;i<available.length;i++){int j=available[i];names[i]=TITLES[j]+(W[j]>0?" • "+W[j]+" × "+H[j]:"");}formats.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,names));formats.setSelection(0);}
 private int selected(){return available[Math.max(0,Math.min(available.length-1,formats.getSelectedItemPosition()))];}
 private boolean crop(){return framing.getCheckedRadioButtonId()==framing.getChildAt(1).getId();}
 private void change(){if(!active||exporting)return;revision++;pending=true;save.setEnabled(false);share.setEnabled(false);status.setText("Preparing framing preview…");launchPreview();}
 private void launchPreview(){if(!active||working||exporting||!pending)return;pending=false;working=true;final int rev=revision,index=selected();final boolean fill=crop();
  worker.execute(()->{Bitmap src=null,out=null;try{src=PhotoStudio.load(host.getApplicationContext(),source,1000000);if(W[index]==0){out=src;src=null;}else{out=frame(src,W[index]/3,H[index]/3,fill);}final Bitmap ready=out;out=null;
   host.runOnUiThread(()->{working=false;if(!active){ready.recycle();return;}if(rev==revision&&!exporting){Bitmap old=displayed;displayed=ready;preview.setImageBitmap(ready);if(old!=null)old.recycle();status.setText(W[index]==0?"Original ratio • sharing sends original file":W[index]+" × "+H[index]+" px • JPEG");save.setEnabled(true);share.setEnabled(true);}else ready.recycle();launchPreview();});
  }catch(Exception|OutOfMemoryError e){host.runOnUiThread(()->{working=false;if(!active)return;if(rev==revision)status.setText("Preview unavailable. Select a format to retry.");launchPreview();});}finally{if(src!=null)src.recycle();if(out!=null)out.recycle();}});
 }
 static Bitmap frame(Bitmap src,int width,int height,boolean fill){
  Bitmap out=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(INK);
  float sx=width/(float)src.getWidth(),sy=height/(float)src.getHeight(),scale=fill?Math.max(sx,sy):Math.min(sx,sy);
  float dw=src.getWidth()*scale,dh=src.getHeight()*scale,left=(width-dw)/2f,top=(height-dh)/2f;
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);c.drawBitmap(src,null,new RectF(left,top,left+dw,top+dh),paint);return out;
 }
 private void export(boolean send){if(!active||exporting||working)return;final int index=selected();final boolean fill=crop();exporting=true;platforms.setEnabled(false);formats.setEnabled(false);for(int i=0;i<framing.getChildCount();i++)framing.getChildAt(i).setEnabled(false);save.setEnabled(false);share.setEnabled(false);dialog.setCancelable(false);status.setText("Preparing full-quality export…");
  worker.execute(()->{Bitmap src=null,out=null;try{Uri result;if(W[index]==0&&send){result=source;}else{src=PhotoStudio.load(host.getApplicationContext(),source,W[index]==0?Math.min(24000000,Math.max(1000000,(int)(Runtime.getRuntime().maxMemory()/24))):12000000);out=W[index]==0?src:frame(src,W[index],H[index],fill);result=PhotoStudio.save(host.getApplicationContext(),out,"ProLens_Social_"+(W[index]==0?"Original":W[index]+"x"+H[index]));}final Uri ready=result;
   host.runOnUiThread(()->{if(!active)return;finishExport();status.setText(send?"Image ready • choose how to publish":"Export saved to gallery");if(send)shareUri(ready,TARGET[index]);});
  }catch(Exception|OutOfMemoryError e){host.runOnUiThread(()->{if(active){finishExport();status.setText("Export failed. Original unchanged. Please retry.");}});}finally{if(out!=null&&out!=src)out.recycle();if(src!=null)src.recycle();}});
 }
 private void finishExport(){exporting=false;platforms.setEnabled(true);formats.setEnabled(true);for(int i=0;i<framing.getChildCount();i++)framing.getChildAt(i).setEnabled(true);save.setEnabled(true);share.setEnabled(true);dialog.setCancelable(true);}
 private void shareUri(Uri uri,String pkg){
  String mime=host.getContentResolver().getType(uri);Intent intent=new Intent(Intent.ACTION_SEND);intent.setType(mime!=null&&mime.startsWith("image/")?mime:"image/jpeg");intent.putExtra(Intent.EXTRA_STREAM,uri);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("ProLens photo",uri));
  if(!pkg.isEmpty()){try{host.startActivity(new Intent(intent).setPackage(pkg));return;}catch(android.content.ActivityNotFoundException|SecurityException ignored){}}
  try{host.startActivity(Intent.createChooser(intent,"Share ProLens photo"));}catch(android.content.ActivityNotFoundException|SecurityException e){status.setText("No compatible sharing app. Use the saved photo from your gallery.");}
 }
}
