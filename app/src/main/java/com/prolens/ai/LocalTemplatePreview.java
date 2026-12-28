package com.prolens.ai;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Window;
import android.widget.*;
import androidx.media3.common.util.UnstableApi;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.Segmentation;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import com.google.mlkit.vision.segmentation.Segmenter;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** One still frame, composited entirely on the phone. Not a generative clothing edit or video export. */
@UnstableApi
final class LocalTemplatePreview {
 private static final int BG=0xff101114,PANEL=0xff202228,GOLD=0xffe5c68c,FG=0xfff5f3ef,SOFT=0xffb4b6bd;
 private final SmartTemplatesActivity host;private final Uri video;private final SmartTemplates.Theme theme;private final Runnable continueAi;
 private final Handler main=new Handler(Looper.getMainLooper());private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private Dialog dialog;private ImageView viewer;private TextView feedback;private Button before,after,change;private Bitmap original,composite;
 private boolean closed,busy,showAfter=true;private int frame=50;
 private LocalTemplatePreview(SmartTemplatesActivity h,Uri v,SmartTemplates.Theme t,Runnable ai){host=h;video=v;theme=t;continueAi=ai;}
 static Dialog show(SmartTemplatesActivity host,Uri video,SmartTemplates.Theme theme,Runnable ai){return new LocalTemplatePreview(host,video,theme,ai).show();}
 private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int fill){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(12));return g;}
 private TextView text(String value,int size,int color){TextView t=new TextView(host);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(4),dp(4),dp(4),dp(4));return t;}
 private Button button(String label,boolean primary,Runnable action){Button b=new Button(host);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(primary?BG:FG);b.setBackgroundTintList(null);b.setBackground(shape(primary?GOLD:PANEL));b.setMinimumHeight(dp(44));b.setOnClickListener(v->action.run());return b;}
 private void weighted(LinearLayout r,Button b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(b,p);}
 private Dialog show(){
  dialog=new Dialog(host);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout root=new LinearLayout(host);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(12),dp(8),dp(12),dp(10));
  LinearLayout bar=new LinearLayout(host);bar.setGravity(Gravity.CENTER_VERTICAL);Button close=button("‹",false,dialog::dismiss);close.setContentDescription("Back");bar.addView(close,new LinearLayout.LayoutParams(dp(48),dp(44)));
  TextView title=text(theme.name+" · Free preview",19,GOLD);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
  feedback=text("Preparing a still frame on your phone…",13,SOFT);feedback.setMaxLines(3);root.addView(feedback);
  viewer=new ImageView(host);viewer.setScaleType(ImageView.ScaleType.FIT_CENTER);viewer.setBackgroundColor(0xff08090b);root.addView(viewer,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout tabs=new LinearLayout(host);before=button("Before",false,()->display(false));after=button("After",true,()->display(true));weighted(tabs,before);weighted(tabs,after);root.addView(tabs);
  change=button("Choose another frame",false,()->{if(!busy)new android.app.AlertDialog.Builder(host).setTitle("Choose frame").setItems(new String[]{"Near start","Middle","Near end"},(d,i)->load(new int[]{15,50,85}[i])).show();});root.addView(change,new LinearLayout.LayoutParams(-1,dp(44)));
  root.addView(text("Free · processed locally. Theme-specific sample background; original clothing stays unchanged. Full AI outfit + scene requires credits.",12,SOFT));
  if(continueAi!=null){Button ai=button("Continue to full AI edit",true,()->{if(!closed){dialog.dismiss();continueAi.run();}});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));p.topMargin=dp(4);root.addView(ai,p);}
  dialog.setOnDismissListener(d->{closed=true;worker.shutdownNow();viewer.setImageDrawable(null);recycle(original);recycle(composite);original=null;composite=null;});
  StudioSafeArea.show(dialog,root,BG);load(frame);return dialog;
 }
 private void display(boolean value){showAfter=value;if(closed)return;viewer.setImageBitmap(showAfter&&composite!=null?composite:original);before.setBackground(shape(value?PANEL:GOLD));before.setTextColor(value?FG:BG);after.setBackground(shape(value?GOLD:PANEL));after.setTextColor(value?BG:FG);}
 private static void recycle(Bitmap b){if(b!=null&&!b.isRecycled())b.recycle();}
 private void load(int percent){
  if(closed||busy)return;busy=true;frame=percent;change.setEnabled(false);before.setEnabled(false);after.setEnabled(false);feedback.setText("Preparing selected frame locally…");
  worker.execute(()->{Bitmap src=null,output=null;String error=null;try{
   src=readFrame(percent);
   if(src==null)throw new IllegalArgumentException("This video frame could not be read.");
   Segmenter seg=Segmentation.getClient(new SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build());
   try{
    SegmentationMask mask=Tasks.await(seg.process(InputImage.fromBitmap(src,0)),25,TimeUnit.SECONDS);
    output=compose(src,mask);
   }finally{seg.close();}
  }catch(Exception e){error=src==null?"Unable to read this video. Try another clip.":"Could not isolate a person in this frame. Choose another frame with a visible person.";}
   final Bitmap a=src,b=output;final String problem=error;
   main.post(()->{if(closed){recycle(a);recycle(b);return;}viewer.setImageDrawable(null);recycle(original);recycle(composite);original=a;composite=b;busy=false;change.setEnabled(true);before.setEnabled(a!=null);after.setEnabled(b!=null);feedback.setText(problem==null?"Your background preview · Before / After":problem);display(b!=null);});
  });
 }
 private Bitmap readFrame(int percent)throws Exception{
  try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
   r.setDataSource(host,video);long ms=Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));if(ms<=0)throw new IllegalArgumentException("Missing duration");
   int w=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)),h=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));if(w<=0||h<=0)throw new IllegalArgumentException("Bad dimensions");
   String rotation=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);if("90".equals(rotation)||"270".equals(rotation)){int temp=w;w=h;h=temp;}
   float scale=Math.min(1f,960f/Math.max(w,h));return r.getScaledFrameAtTime(Math.min(ms-1,Math.max(0,ms*percent/100))*1000,MediaMetadataRetriever.OPTION_CLOSEST,Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
  }
 }
 private Bitmap compose(Bitmap src,SegmentationMask mask)throws Exception{
  int w=src.getWidth(),h=src.getHeight(),mw=mask.getWidth(),mh=mask.getHeight();if(mw<=0||mh<=0||mw*mh>4000000)throw new IllegalArgumentException("Invalid mask");
  ByteBuffer data=mask.getBuffer();data.rewind();float[] confidence=new float[mw*mh];int people=0;
  for(int i=0;i<confidence.length;i++){confidence[i]=data.getFloat();if(confidence[i]>.55f)people++;}
  if(people<confidence.length*.015f||people>confidence.length*.98f)throw new IllegalArgumentException("No useful portrait mask");
  Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);try{
   ThemeBackgrounds.Tile tile=ThemeBackgrounds.locate(theme.id);
   try(InputStream stream=host.getAssets().open(tile.asset)){
    Bitmap atlas=BitmapFactory.decodeStream(stream);if(atlas==null)throw new IllegalArgumentException("Background unavailable");
    try{
     int col=tile.column,row=tile.row,aw=atlas.getWidth(),ah=atlas.getHeight();
     RectF cell=new RectF(Math.round(col*aw/5f)+3,Math.round(row*ah/2f)+3,Math.round((col+1)*aw/5f)-3,Math.round((row+1)*ah/2f)-3);
     float target=w/(float)h;if(cell.width()/cell.height()>target){float diff=(cell.width()-cell.height()*target)/2;cell.left+=diff;cell.right-=diff;}else{float diff=(cell.height()-cell.width()/target)/2;cell.top+=diff;cell.bottom-=diff;}
     Rect crop=new Rect(Math.round(cell.left),Math.round(cell.top),Math.round(cell.right),Math.round(cell.bottom));new Canvas(result).drawBitmap(atlas,crop,new Rect(0,0,w,h),new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
    }finally{atlas.recycle();}
   }
   int[] fg=new int[w*h],bg=new int[w*h];src.getPixels(fg,0,w,0,0,w,h);result.getPixels(bg,0,w,0,0,w,h);
   for(int y=0;y<h;y++){int my=Math.min(mh-1,y*mh/h);for(int x=0;x<w;x++){
    int mx=Math.min(mw-1,x*mw/w);float a=Math.max(0,Math.min(1,(confidence[my*mw+mx]-.20f)/.60f));a=a*a*(3-2*a);int i=y*w+x,p=fg[i],q=bg[i],r=Math.round(Color.red(p)*a+Color.red(q)*(1-a)),g=Math.round(Color.green(p)*a+Color.green(q)*(1-a)),b=Math.round(Color.blue(p)*a+Color.blue(q)*(1-a));bg[i]=Color.rgb(r,g,b);
   }}
   result.setPixels(bg,0,w,0,0,w,h);SmartTemplates.draw(new Canvas(result),w,h,theme,theme.title,theme.subtitle,1750000,6000000);return result;
  }catch(Exception e){result.recycle();throw e;}
 }
}
