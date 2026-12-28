package com.prolens.ai;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.media3.common.C;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;
import androidx.media3.common.audio.SpeedProvider;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Brightness;
import androidx.media3.effect.Contrast;
import androidx.media3.effect.HslAdjustment;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.RgbAdjustment;
import androidx.media3.effect.RgbMatrix;
import androidx.media3.effect.SpeedChangeEffect;
import androidx.media3.effect.StaticOverlaySettings;
import androidx.media3.effect.TextOverlay;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Non-destructive single-source reel editor. All editing and export happen on this device. */
@UnstableApi
public final class VideoEditActivity extends ComponentActivity {
 private static final int PICK=71,BG=0xff101114,PANEL=0xff1c1e23,GOLD=0xffe5c68c,FG=0xfff5f3ef,MUTED=0xffb4b6bd;
 private static final int MAX_MS=10*60*1000;
 private static final int RUNWAY_GLOW=10;
 private static final String[] LOOKS={"Original","Natural Pro","Warm Portrait","Cool Editorial","Cinematic","Black & White","Vivid Travel","Soft Matte","Golden Hour","Deep Contrast",RunwayGlow.NAME};
 // Red, green, blue scale, saturation adjustment, brightness, contrast.
 private static final float[][] RECIPES={{1,1,1,0,0,0},{1.01f,1.01f,1.01f,4,.025f,.04f},{1.08f,1.01f,.93f,4,.025f,.02f},{.94f,1.01f,1.09f,-5,.015f,.05f},{.96f,1.025f,1.07f,-14,-.005f,.12f},{1,1,1,-100,.005f,.1f},{1.015f,1.015f,1.015f,25,.015f,.05f},{1.025f,1.025f,1.025f,-17,.035f,-.12f},{1.11f,1.025f,.89f,8,.025f,.04f},{1,1,1,6,-.018f,.22f},RunwayGlow.videoRecipe()};
 private static final String[] RATIOS={"Original","9:16 Reel","1:1 Square","4:5 Feed","16:9 Landscape"};
 private static final float[] ASPECT={0,9f/16f,1,4f/5f,16f/9f};
 private static final float[] SPEEDS={.5f,.75f,1,1.25f,1.5f,2};
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private Uri source;private int duration,startMs,endMs,look=0,ratio=0,rotation=0,position=2,fade=0,shortSide=1080;
 private float intensity=1,brightness=0,contrast=0,saturation=0,speed=1,volume=1;
 private String caption="";
 private SmartTemplates.Theme theme;private String themeTitle="",themeSubtitle="",templateCategory="";
 private boolean hasAudio,dragging,exporting,copying,destroyed;
 private boolean previewPaused,foreground,rawFallback,previewFailed,chooseOnResume,pickerLaunched,restoreAfterSavedPlayback;
 private final Runnable liveRefresh=()->applyPreview();
 private Bitmap[] frames;private ExoPlayer player;private PlayerView playerView;
 private LinearLayout root,panel,tabs,filmstrip;private TextView status,time;private SeekBar timeline;private Button play,save,share,retry,fullButton;private View fallbackGraphics,filmRow,tabRow,controlArea;private boolean fullPreview;private FrameLayout previewFrame;
 private Transformer transformer;private ProgressDialog progress;private File tempFile;
 private final ArrayList<Uri> outputs=new ArrayList<>();private final ArrayDeque<int[]> ranges=new ArrayDeque<>();
 private int totalExports,exportIndex;private boolean shareAfterExport;
 private final Runnable tick=new Runnable(){@Override public void run(){if(destroyed||player==null)return;if(!dragging){long absolute=startMs+Math.max(0,player.getCurrentPosition());timeline.setProgress((int)Math.min(endMs,absolute));time.setText(clock(absolute)+"  /  "+clock(endMs)+"    •    "+clock(endMs-startMs)+" selected");}play.setText(player.getPlayWhenReady()?"Pause":"Play");main.postDelayed(this,200);}};
 @Override public void onCreate(Bundle state){
  super.onCreate(state);SmartTemplates.Theme initial=SmartTemplates.find(getIntent().getStringExtra("smart_template"));if(initial!=null)selectTheme(initial,false);showLoading("Choose a video to edit");source=getIntent().getData();if(source==null)chooseOnResume=true;else load(source);
 }
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int fill,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(12));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView label(String value,int sp,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(color);t.setPadding(0,dp(4),0,dp(6));return t;}
 private Button button(String value,boolean primary,Runnable action){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?BG:FG);b.setMinHeight(0);b.setMinimumHeight(dp(46));b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(primary?GOLD:PANEL,primary?0:0xff383a42),null));b.setOnClickListener(v->action.run());return b;}
 private void addButton(LinearLayout l,String title,boolean primary,Runnable action){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(button(title,primary,action),p);}
 private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setBackgroundColor(BG);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void weighted(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);r.addView(v,p);}
 private void showLoading(String message){LinearLayout l=column();l.setGravity(Gravity.CENTER);l.setPadding(dp(24),dp(24),dp(24),dp(24));l.addView(label("PROLENS EDIT",22,GOLD));l.addView(label(message,15,FG));addButton(l,"Back",false,this::finish);StudioSafeArea.show(this,l,BG);}
 private void pick(){
  if(pickerLaunched||destroyed||isFinishing()||!foreground)return;pickerLaunched=true;chooseOnResume=false;
  try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,PICK);}
  catch(Exception e){try{Intent fallback=new Intent(Intent.ACTION_GET_CONTENT);fallback.setType("video/*");fallback.addCategory(Intent.CATEGORY_OPENABLE);fallback.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(fallback,PICK);}
   catch(Exception second){pickerLaunched=false;showLoading("Video picker unavailable. Return and try again.");}}
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==PICK){pickerLaunched=false;chooseOnResume=false;if(result==RESULT_OK&&data!=null&&data.getData()!=null){source=data.getData();load(source);}else finish();}}
 private void load(Uri uri){
  showLoading("Reading video…");
  worker.execute(()->{Bitmap[] loaded=new Bitmap[8];try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
   r.setDataSource(this,uri);String len=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);long ms=len==null?0:Long.parseLong(len);
   if(ms<500||ms>MAX_MS)throw new IOException("Choose a video between half a second and 10 minutes.");
   boolean audio="yes".equalsIgnoreCase(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
   for(int i=0;i<loaded.length;i++){try{loaded[i]=r.getScaledFrameAtTime(Math.max(0,(ms-1)*1000L*i/(loaded.length-1)),MediaMetadataRetriever.OPTION_CLOSEST_SYNC,160,100);}catch(Exception ignored){}}
   final int d=(int)ms;main.post(()->{if(destroyed){recycle(loaded);return;}duration=d;startMs=0;endMs=duration;hasAudio=audio;frames=loaded;build();});
  }catch(Exception|OutOfMemoryError ex){recycle(loaded);main.post(()->{if(!destroyed)showLoading(ex.getMessage()==null?"Unable to read this video":ex.getMessage());});}});
 }
 private static void recycle(Bitmap[] images){if(images!=null)for(Bitmap b:images)if(b!=null&&!b.isRecycled())b.recycle();}
 private String clock(long ms){long s=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d.%01d",s/60,s%60,(Math.max(0,ms)%1000)/100);}
 private void build(){
  root=column();root.setPadding(dp(12),dp(8),dp(12),dp(8));LinearLayout header=row();Button back=button("‹",false,()->{if(fullPreview)toggleFullPreview();else finish();});back.setContentDescription("Back to studio");header.addView(back,new LinearLayout.LayoutParams(dp(48),-2));TextView title=label("Video editor",20,GOLD);title.setTypeface(Typeface.DEFAULT_BOLD);title.setPadding(dp(8),0,0,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));fullButton=button("Full",false,this::toggleFullPreview);fullButton.setContentDescription("Open full-screen video preview");header.addView(fullButton,new LinearLayout.LayoutParams(dp(56),-2));Button reset=button("Reset",false,this::reset);header.addView(reset,new LinearLayout.LayoutParams(dp(66),-2));root.addView(header);
  playerView=new PlayerView(this);playerView.setUseController(false);playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);playerView.setKeepContentOnPlayerReset(false);playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);playerView.setBackgroundColor(Color.BLACK);previewFrame=new FrameLayout(this);previewFrame.setBackgroundColor(Color.BLACK);previewFrame.addView(playerView,new FrameLayout.LayoutParams(-1,-1));fallbackGraphics=new TemplateGraphicsView();fallbackGraphics.setClickable(false);fallbackGraphics.setFocusable(false);fallbackGraphics.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);previewFrame.addView(fallbackGraphics,new FrameLayout.LayoutParams(-1,-1));LinearLayout.LayoutParams previewLp=new LinearLayout.LayoutParams(-1,0,1.55f);previewLp.topMargin=dp(8);root.addView(previewFrame,previewLp);
  status=label("Local editing · Original preserved",12,MUTED);root.addView(status);
  LinearLayout transport=row();play=button("Play",true,this::togglePreview);transport.addView(play,new LinearLayout.LayoutParams(dp(84),-2));retry=button("Retry",false,this::retryPreview);retry.setVisibility(View.GONE);transport.addView(retry,new LinearLayout.LayoutParams(-2,-2));time=label(clock(0)+" / "+clock(duration),12,FG);time.setGravity(Gravity.END);transport.addView(time,new LinearLayout.LayoutParams(0,-2,1));root.addView(transport);
  HorizontalScrollView film=new HorizontalScrollView(this);film.setHorizontalScrollBarEnabled(false);filmstrip=row();filmstrip.setBackground(shape(PANEL,0xff34363c));for(int i=0;i<frames.length;i++){final int f=i;ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setImageBitmap(frames[i]);thumb.setBackgroundColor(PANEL);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(64),dp(48));p.setMargins(dp(1),dp(1),dp(1),dp(1));filmstrip.addView(thumb,p);thumb.setContentDescription("Seek to "+clock((long)duration*i/(frames.length-1)));thumb.setOnClickListener(v->{if(player!=null&&!exporting)seekAbsolute((int)((long)duration*f/(frames.length-1)));});}film.addView(filmstrip);root.addView(film);filmRow=film;
  timeline=new SeekBar(this);timeline.setMax(duration);timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));timeline.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));root.addView(timeline,new LinearLayout.LayoutParams(-1,-2));
  timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){dragging=true;}public void onProgressChanged(SeekBar s,int p,boolean user){if(user){time.setText(clock(p)+" / "+clock(endMs));}}public void onStopTrackingTouch(SeekBar s){dragging=false;seekAbsolute(s.getProgress());}});
  HorizontalScrollView tabScroll=new HorizontalScrollView(this);tabScroll.setHorizontalScrollBarEnabled(false);tabs=row();String[] names={"Templates","Trim","Filters","Canvas","Text","Audio","Effects","Export"};for(String t:names){Button b=button(t,false,()->renderPanel(t));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.setMargins(0,dp(3),dp(6),dp(3));tabs.addView(b,p);}tabScroll.addView(tabs);root.addView(tabScroll);tabRow=tabScroll;
  ScrollView controls=new ScrollView(this);controls.setFillViewport(true);panel=column();panel.setPadding(dp(6),dp(4),dp(6),dp(8));controls.addView(panel,new ScrollView.LayoutParams(-1,-2));root.addView(controls,new LinearLayout.LayoutParams(-1,0,.92f));controlArea=controls;
  LinearLayout exportRow=row();save=button("Save video",true,()->beginExport(false,false,0));share=button("Share video",false,()->beginExport(true,false,0));weighted(exportRow,save);weighted(exportRow,share);root.addView(exportRow);StudioSafeArea.show(this,root,BG);
  createPreviewPlayer();
  playerView.setOnClickListener(view->togglePreview());
  rebuildPreview(0);renderPanel(theme==null?"Trim":"Templates");main.post(tick);
 }
 private void toggleFullPreview(){
  if(exporting||previewFrame==null)return;fullPreview=!fullPreview;int visibility=fullPreview?View.GONE:View.VISIBLE;for(View v:new View[]{filmRow,timeline,tabRow,controlArea})if(v!=null)v.setVisibility(visibility);fullButton.setText(fullPreview?"Edit":"Full");fullButton.setContentDescription(fullPreview?"Return to video editor":"Open full-screen video preview");previewFrame.requestLayout();if(fallbackGraphics!=null)fallbackGraphics.invalidate();
 }
 /** Draw the selected template on top of original playback if the device's live GPU effect path fails. */
 private final class TemplateGraphicsView extends View {
  private final int[] parentAt=new int[2],videoAt=new int[2];
  TemplateGraphicsView(){super(VideoEditActivity.this);setWillNotDraw(false);}
  @Override protected void onDraw(android.graphics.Canvas canvas){
   super.onDraw(canvas);ExoPlayer p=player;if(!rawFallback||theme==null||p==null||exporting||previewFailed||p.getPlaybackState()!=Player.STATE_READY)return;
   int w=getWidth(),h=getHeight();if(w<1||h<1)return;
   int videoW=p.getVideoSize().width,videoH=p.getVideoSize().height;if(videoW<1||videoH<1)return;
   float ratio=videoW*p.getVideoSize().pixelWidthHeightRatio/(float)videoH;int drawW=Math.min(w,Math.max(1,Math.round(h*ratio))),drawH=Math.min(h,Math.max(1,Math.round(drawW/ratio)));int x=(w-drawW)/2,y=(h-drawH)/2;
   View surface=playerView.getVideoSurfaceView();if(surface!=null&&surface.getWidth()>0&&surface.getHeight()>0){getLocationInWindow(parentAt);surface.getLocationInWindow(videoAt);int left=videoAt[0]-parentAt[0],top=videoAt[1]-parentAt[1];if(left>=0&&top>=0&&left+surface.getWidth()<=w+2&&top+surface.getHeight()<=h+2){x=left;y=top;drawW=surface.getWidth();drawH=surface.getHeight();}}
   canvas.save();canvas.translate(x,y);canvas.clipRect(0,0,drawW,drawH);SmartTemplates.draw(canvas,drawW,drawH,theme,themeTitle,themeSubtitle,p.getCurrentPosition()*1000L,Math.max(1,endMs-startMs)*1000L);canvas.restore();
   if(p.isPlaying()&&foreground&&isShown())postInvalidateDelayed(33);
  }
 }
 private void seekAbsolute(int absolute){if(player==null)return;int target=Math.max(startMs,Math.min(endMs-1,absolute));player.seekTo(target-startMs);timeline.setProgress(target);if(fallbackGraphics!=null)fallbackGraphics.postInvalidateDelayed(60);}
 private void createPreviewPlayer(){
  if(player!=null){playerView.setPlayer(null);player.release();}
  final ExoPlayer current=new ExoPlayer.Builder(this).build();player=current;playerView.setPlayer(current);current.setRepeatMode(Player.REPEAT_MODE_ONE);
  current.addListener(new Player.Listener(){
   @Override public void onPlayerError(PlaybackException e){
    if(current!=player||destroyed||exporting)return;android.util.Log.w("ProLensPreview","Playback failed: "+e.getErrorCodeName(),e);
    if(!rawFallback){int at=startMs+(int)Math.max(0,current.getCurrentPosition());rawFallback=true;previewFailed=false;main.post(()->{if(!destroyed&&!exporting&&current==player){createPreviewPlayer();rebuildPreview(at);}});}
    else{previewFailed=true;retry.setVisibility(View.VISIBLE);status.setText("Preview error: "+e.getErrorCodeName()+" · Tap Retry");if(fallbackGraphics!=null)fallbackGraphics.invalidate();}
   }
   @Override public void onPlaybackStateChanged(int state){if(current!=player)return;if(state==Player.STATE_READY)updatePreviewStatus();else if(state==Player.STATE_BUFFERING&&!rawFallback)status.setText(theme!=null?"Applying "+theme.name+"…":"Preparing live preview…");if(fallbackGraphics!=null)fallbackGraphics.invalidate();}
   @Override public void onVideoSizeChanged(androidx.media3.common.VideoSize size){if(current==player&&fallbackGraphics!=null)fallbackGraphics.invalidate();}
   @Override public void onIsPlayingChanged(boolean playing){if(current==player&&current.getPlaybackState()==Player.STATE_READY)updatePreviewStatus();}
  });
 }
 private void togglePreview(){
  if(player==null||exporting)return;
  if(previewFailed||player.getPlayerError()!=null){retryPreview();return;}
  previewPaused=player.getPlayWhenReady();if(previewPaused){player.pause();redrawPaused();}else{if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);player.play();}updatePreviewStatus();
 }
 private void updatePreviewStatus(){
  if(player==null||exporting||destroyed||previewFailed)return;
  retry.setVisibility(rawFallback?View.VISIBLE:View.GONE);
  if(rawFallback)status.setText(theme==null?"Original playback · Full effects unavailable · Retry":theme.name+" · Graphics preview · Full effects on Save");
  else status.setText(theme==null?(player.isPlaying()?"Live preview · Looping selected clip":"Paused preview · Tap Play"):(theme.name+" · "+(player.isPlaying()?"Animated preview":"Paused preview")));
  if(fallbackGraphics!=null)fallbackGraphics.invalidate();
 }
 private void retryPreview(){if(player==null||exporting)return;int at=startMs+(int)Math.max(0,player.getCurrentPosition());rawFallback=false;previewFailed=false;previewPaused=false;if(fallbackGraphics!=null)fallbackGraphics.invalidate();createPreviewPlayer();rebuildPreview(at);}
 private void rebuildPreview(int absolute){
  if(player==null||exporting||destroyed)return;previewFailed=false;
  try{
   player.pause();if(!rawFallback)player.setVideoEffects(videoEffects(endMs-startMs,false,false));
   player.setMediaItem(media(startMs,endMs));player.setRepeatMode(Player.REPEAT_MODE_ONE);player.setPlaybackSpeed(speed);player.setVolume(hasAudio?volume:0);
   int target=Math.max(startMs,Math.min(endMs-1,absolute));player.seekTo(target-startMs);player.prepare();
   player.setPlayWhenReady(foreground&&!previewPaused);timeline.setProgress(target);
   if(rawFallback){retry.setVisibility(View.VISIBLE);status.setText(theme!=null?"Preparing compatible template graphics…":"Recovering original playback…");}
   else{retry.setVisibility(View.GONE);status.setText(theme!=null?"Applying "+theme.name+"…":"Preparing live preview…");}if(fallbackGraphics!=null)fallbackGraphics.invalidate();
  }catch(Exception e){android.util.Log.w("ProLensPreview","Prepare failed",e);if(!rawFallback){rawFallback=true;previewFailed=false;createPreviewPlayer();rebuildPreview(absolute);}else{previewFailed=true;retry.setVisibility(View.VISIBLE);status.setText("Could not prepare video · Tap Retry");if(fallbackGraphics!=null)fallbackGraphics.invalidate();}}
 }
 private void redrawPaused(){
  if(player==null||rawFallback||previewFailed||exporting||player.getPlaybackState()!=Player.STATE_READY)return;
  try{player.setVideoEffects(androidx.media3.common.VideoFrameProcessor.REDRAW);}catch(Exception e){android.util.Log.w("ProLensPreview","Redraw unavailable",e);}
 }
 private void requestPreview(){main.removeCallbacks(liveRefresh);main.postDelayed(liveRefresh,100);}
 private void applyPreview(){
  main.removeCallbacks(liveRefresh);if(player==null||exporting||destroyed)return;
  if(previewFailed){retryPreview();return;}if(rawFallback){player.setPlaybackSpeed(speed);player.setVolume(hasAudio?volume:0);if(!previewPaused&&foreground)player.play();updatePreviewStatus();return;}
  try{
   player.setVideoEffects(videoEffects(endMs-startMs,false,false));player.setPlaybackSpeed(speed);player.setVolume(hasAudio?volume:0);
   if(previewPaused)redrawPaused();else if(foreground)player.play();
  }catch(Exception e){android.util.Log.w("ProLensPreview","Effect preview failed",e);int at=startMs+(int)Math.max(0,player.getCurrentPosition());rawFallback=true;createPreviewPlayer();rebuildPreview(at);}
 }
 private MediaItem media(int start,int end){return new MediaItem.Builder().setUri(source).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build()).build();}
 private interface IntValue {void change(int value);}
 private void slider(String name,int max,int value,IntValue change,Runnable commit){TextView heading=label(name,13,FG);panel.addView(heading);SeekBar seek=new SeekBar(this);seek.setMax(max);seek.setProgress(value);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));seek.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));panel.addView(seek,new LinearLayout.LayoutParams(-1,-2));seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int v,boolean user){if(user&&!exporting){change.change(v);heading.setText(name+" · "+v);}}public void onStopTrackingTouch(SeekBar s){if(!exporting&&commit!=null)commit.run();}});}
 private void choices(String title,String[] values,int selected,IntValue change){panel.addView(label(title,13,FG));HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);LinearLayout r=row();Button[] controls=new Button[values.length];for(int i=0;i<values.length;i++){final int index=i;Button b=button(values[i],i==selected,()->{if(exporting)return;change.change(index);for(int x=0;x<controls.length;x++){boolean active=x==index;controls[x].setTextColor(active?BG:FG);controls[x].setBackground(shape(active?GOLD:PANEL,active?0:0xff383a42));}});controls[i]=b;LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=dp(6);r.addView(b,lp);}scroll.addView(r);panel.addView(scroll);}
 private void renderPanel(String tab){
  if(exporting)return;for(int i=0;i<tabs.getChildCount();i++){Button b=(Button)tabs.getChildAt(i);boolean active=b.getText().toString().equals(tab);b.setTextColor(active?BG:FG);b.setBackground(shape(active?GOLD:PANEL,active?0:0xff383a42));}
  panel.removeAllViews();
  switch(tab){
   case "Templates":templateCards();break;
   case "Trim":{
    panel.addView(label("Trim range   "+clock(startMs)+" – "+clock(endMs),14,GOLD));
    slider("Start",duration,startMs,v->startMs=Math.min(v,endMs-500),()->{rebuildPreview(startMs);renderPanel("Trim");});
    slider("End",duration,endMs,v->endMs=Math.max(startMs+500,v),()->{rebuildPreview(startMs);renderPanel("Trim");});
    addButton(panel,"Set start at playhead",false,()->{startMs=Math.min(Math.max(startMs,timeline.getProgress()),endMs-500);rebuildPreview(startMs);renderPanel("Trim");});
    addButton(panel,"Set end at playhead",false,()->{endMs=Math.max(startMs+500,Math.min(endMs,timeline.getProgress()));rebuildPreview(startMs);renderPanel("Trim");});
    addButton(panel,"Split at playhead",true,this::split);
    choices("Playback speed",new String[]{"0.5×","0.75×","1×","1.25×","1.5×","2×"},speedIndex(),i->{speed=SPEEDS[i];applyPreview();});break;}
   case "Filters":filterCards();slider("Filter intensity",100,Math.round(intensity*100),v->{intensity=v/100f;requestPreview();},this::applyPreview);slider("Brightness (50 = neutral)",100,Math.round(brightness*50+50),v->{brightness=(v-50)/50f;requestPreview();},this::applyPreview);slider("Contrast (50 = neutral)",100,Math.round(contrast*50+50),v->{contrast=(v-50)/50f;requestPreview();},this::applyPreview);slider("Saturation (50 = neutral)",100,Math.round(saturation/2+50),v->{saturation=(v-50)*2f;requestPreview();},this::applyPreview);break;
   case "Canvas":choices("Aspect ratio · center crop",RATIOS,ratio,i->{ratio=i;applyPreview();});choices("Rotate",new String[]{"0°","90°","180°","270°"},rotation/90,i->{rotation=i*90;applyPreview();});break;
   case "Text":{
    panel.addView(label("Text, manual caption or emoji",14,GOLD));EditText input=new EditText(this);input.setTextColor(FG);input.setHintTextColor(MUTED);input.setHint("Type a caption");input.setMaxLines(3);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});input.setText(caption);panel.addView(input);input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){caption=s.toString();}public void afterTextChanged(Editable e){}});
    choices("Position",new String[]{"Top","Center","Bottom"},position,i->{position=i;applyPreview();});addButton(panel,"Apply text",true,()->{applyPreview();android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);input.clearFocus();});addButton(panel,"Remove text",false,()->{caption="";input.setText("");applyPreview();});break;}
   case "Audio":panel.addView(label(hasAudio?"Original microphone/audio track":"This video has no audio track",14,GOLD));slider("Original audio volume",100,Math.round(volume*100),v->{volume=v/100f;if(player!=null)player.setVolume(hasAudio?volume:0);},this::applyPreview);addButton(panel,"Mute clip",false,()->{volume=0;applyPreview();renderPanel("Audio");});addButton(panel,"Restore original audio",false,()->{volume=1;applyPreview();renderPanel("Audio");});break;
   case "Effects":choices("Fade effect (clip start / end)",new String[]{"None","Fade in","Fade out","Both"},fade,i->{fade=i;applyPreview();});panel.addView(label("Fades are applied to the selected clip, not between multiple clips.",12,MUTED));break;
   case "Export":choices("Output quality",new String[]{"720p HD","1080p Full HD"},shortSide==720?0:1,i->shortSide=i==0?720:1080);panel.addView(label("H.264 MP4 · original audio unless muted · saved to Movies/ProLensAI",13,MUTED));addButton(panel,"Export to gallery",true,()->beginExport(false,false,0));break;
  }
 }
 private void selectTheme(SmartTemplates.Theme selected,boolean preview){
  theme=selected;templateCategory=selected.category;themeTitle=selected.title;themeSubtitle=selected.subtitle;look=selected.look;intensity=selected.intensity;ratio=1;
  if(preview&&player!=null){previewPaused=false;applyPreview();seekAbsolute(startMs);if(foreground)player.play();if(fallbackGraphics!=null)fallbackGraphics.invalidate();}
 }
 private void templateCards(){
  panel.addView(label(theme==null?"Choose an animated theme":theme.name+" · "+theme.category,16,GOLD));
  if(theme!=null)panel.addView(label(theme.description,12,MUTED));
  if(templateCategory.isEmpty())templateCategory=theme==null?SmartTemplates.CATEGORIES[0]:theme.category;
  int selectedCategory=java.util.Arrays.asList(SmartTemplates.CATEGORIES).indexOf(templateCategory);if(selectedCategory<0)selectedCategory=0;
  choices("Theme collection · Motion only",SmartTemplates.CATEGORIES,selectedCategory,i->{templateCategory=SmartTemplates.CATEGORIES[i];renderPanel("Templates");});
  HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);LinearLayout row=row();Bitmap example=null;if(frames!=null)for(Bitmap b:frames)if(b!=null){example=b;break;}
  for(SmartTemplates.Theme item:SmartTemplates.CATALOG){
   if(!item.category.equals(templateCategory))continue;
   boolean active=theme!=null&&theme.id.equals(item.id);LinearLayout card=column();card.setPadding(dp(4),dp(4),dp(4),dp(4));card.setBackground(shape(active?0xff352e22:PANEL,active?GOLD:0xff383a42));SmartTemplates.Preview preview=new SmartTemplates.Preview(this,item,false);preview.setSource(example);preview.setReelAspect(true);card.addView(preview,new LinearLayout.LayoutParams(-1,-2));TextView name=label(item.name,11,FG);name.setGravity(Gravity.CENTER);card.addView(name);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(106),-2);lp.rightMargin=dp(7);row.addView(card,lp);card.setFocusable(true);card.setContentDescription("Apply "+item.name);card.setOnClickListener(view->{if(exporting)return;selectTheme(item,true);renderPanel("Templates");});
  }
  strip.addView(row);panel.addView(strip);
  if(theme==null){panel.addView(label("Select a free motion theme to apply animated graphics, title and colour look. For AI outfit and background changes, open Smart Templates from ProLens Studio.",12,MUTED));return;}
  EditText headline=new EditText(this),sub=new EditText(this);headline.setTextColor(FG);headline.setHintTextColor(MUTED);headline.setHint("Your title");headline.setSingleLine(true);headline.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});headline.setText(themeTitle);panel.addView(headline);
  sub.setTextColor(FG);sub.setHintTextColor(MUTED);sub.setHint("Creator name, brand or subtitle");sub.setSingleLine(true);sub.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(90)});sub.setText(themeSubtitle);panel.addView(sub);
  headline.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){themeTitle=s.toString();}public void afterTextChanged(Editable e){}});
  sub.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){themeSubtitle=s.toString();}public void afterTextChanged(Editable e){}});
  addButton(panel,"Apply animation & titles",true,()->{android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(headline.getWindowToken(),0);headline.clearFocus();sub.clearFocus();previewPaused=false;applyPreview();seekAbsolute(startMs);if(foreground&&player!=null)player.play();});
  addButton(panel,"Remove animated theme",false,()->{theme=null;themeTitle=themeSubtitle="";applyPreview();renderPanel("Templates");});
 }
 private int speedIndex(){for(int i=0;i<SPEEDS.length;i++)if(SPEEDS[i]==speed)return i;return 2;}
 private void filterCards(){
  panel.addView(label("Swipe to preview your looks",14,GOLD));TextView runwayNote=label("Runway Glow: cinematic color only. Face retouch is available in Photo Studio.",12,MUTED);runwayNote.setVisibility(look==RUNWAY_GLOW?View.VISIBLE:View.GONE);HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);LinearLayout r=row();LinearLayout[] cards=new LinearLayout[LOOKS.length];Bitmap example=null;for(Bitmap b:frames)if(b!=null){example=b;break;}
  for(int i=0;i<LOOKS.length;i++){final int f=i;LinearLayout card=column();card.setPadding(dp(4),dp(4),dp(4),dp(4));card.setBackground(shape(i==look?0xff352e22:PANEL,i==look?GOLD:0xff383a42));ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setImageBitmap(example);float[] p=RECIPES[i];ColorMatrix matrix=new ColorMatrix();matrix.setSaturation(Math.max(0,1+p[3]/100f));matrix.postConcat(new ColorMatrix(new float[]{p[0],0,0,0,p[4]*255,0,p[1],0,0,p[4]*255,0,0,p[2],0,p[4]*255,0,0,0,1,0}));image.setColorFilter(new ColorMatrixColorFilter(matrix));card.addView(image,new LinearLayout.LayoutParams(-1,dp(64)));TextView t=label(LOOKS[i],11,FG);t.setGravity(Gravity.CENTER);card.addView(t);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(102),-2);lp.setMargins(0,0,dp(6),0);r.addView(card,lp);cards[i]=card;card.setFocusable(true);card.setContentDescription(LOOKS[i]+" filter");card.setOnClickListener(v->{look=f;runwayNote.setVisibility(f==RUNWAY_GLOW?View.VISIBLE:View.GONE);for(int x=0;x<cards.length;x++)cards[x].setBackground(shape(x==f?0xff352e22:PANEL,x==f?GOLD:0xff383a42));applyPreview();});}
  strip.addView(r);panel.addView(strip);panel.addView(runwayNote);
 }
 private void reset(){if(exporting)return;look=ratio=rotation=fade=0;position=2;intensity=volume=speed=1;brightness=contrast=saturation=0;caption="";theme=null;themeTitle=themeSubtitle="";startMs=0;endMs=duration;shortSide=1080;rebuildPreview(0);renderPanel("Trim");}
 private void split(){int at=timeline.getProgress();if(at<startMs+500||at>endMs-500){status.setText("Move the playhead at least 0.5 seconds inside the trim range.");return;}new AlertDialog.Builder(this).setTitle("Split at "+clock(at)).setItems(new String[]{"Keep left segment","Keep right segment","Export both segments as separate videos"},(d,k)->{if(k==0){endMs=at;rebuildPreview(startMs);renderPanel("Trim");}else if(k==1){startMs=at;rebuildPreview(startMs);renderPanel("Trim");}else beginExport(false,true,at);}).setNegativeButton("Cancel",null).show();}
 private static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
 private List<Effect> videoEffects(int clipMs,boolean output,boolean afterSpeed){
  ArrayList<Effect> effects=new ArrayList<>();float[] p=RECIPES[look];float a=intensity;
  if(look!=0)effects.add(new RgbAdjustment.Builder().setRedScale(1+(p[0]-1)*a).setGreenScale(1+(p[1]-1)*a).setBlueScale(1+(p[2]-1)*a).build());
  float b=clamp(brightness*.35f+p[4]*a,-1,1),c=clamp(contrast*.55f+p[5]*a,-1,1),s=clamp(saturation+p[3]*a,-100,100);
  if(b!=0)effects.add(new Brightness(b));if(c!=0)effects.add(new Contrast(c));if(s!=0)effects.add(new HslAdjustment.Builder().adjustSaturation(s).build());
  if(rotation!=0)effects.add(new androidx.media3.effect.ScaleAndRotateTransformation.Builder().setRotationDegrees(-rotation).build());
  if(ratio!=0)effects.add(Presentation.createForAspectRatio(ASPECT[ratio],Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
  if(output)effects.add(Presentation.createForShortSide(shortSide));
  if(theme!=null)effects.addAll(SmartTemplates.effects(theme,themeTitle,themeSubtitle,(long)(clipMs*1000L/(afterSpeed?speed:1))));
  if(!caption.trim().isEmpty()){
   SpannableString text=new SpannableString(caption.trim());text.setSpan(new ForegroundColorSpan(Color.WHITE),0,text.length(),0);text.setSpan(new BackgroundColorSpan(0xb8000000),0,text.length(),0);text.setSpan(new StyleSpan(Typeface.BOLD),0,text.length(),0);
   float y=position==0?.72f:position==1?0f:-.72f;StaticOverlaySettings settings=new StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0,y).setOverlayFrameAnchor(0,0).setScale(.55f,.55f).build();
   effects.add(new OverlayEffect(Collections.singletonList(TextOverlay.createStaticTextOverlay(text,settings))));
  }
  if(fade!=0){final long length=(long)(clipMs*1000L/(afterSpeed?speed:1));final long fadeUs=Math.min(800000,Math.max(1,length/2));final int mode=fade;effects.add((RgbMatrix)(t,hdr)->{float gain=1;if(mode==1||mode==3)gain=Math.min(gain,clamp(t/(float)fadeUs,0,1));if(mode==2||mode==3)gain=Math.min(gain,clamp((length-t)/(float)fadeUs,0,1));return new float[]{gain,0,0,0,0,gain,0,0,0,0,gain,0,0,0,0,1};});}
  return effects;
 }
 private static final class Gain extends BaseAudioProcessor {
  private final float gain;Gain(float gain){this.gain=gain;}
  @Override protected AudioFormat onConfigure(AudioFormat f)throws UnhandledAudioFormatException{if(f.encoding!=C.ENCODING_PCM_16BIT&&f.encoding!=C.ENCODING_PCM_FLOAT)throw new UnhandledAudioFormatException(f);return f;}
  @Override public void queueInput(ByteBuffer input){ByteBuffer out=replaceOutputBuffer(input.remaining());if(inputAudioFormat.encoding==C.ENCODING_PCM_FLOAT){while(input.remaining()>=4)out.putFloat(input.getFloat()*gain);}else{while(input.remaining()>=2)out.putShort((short)Math.round(input.getShort()*gain));}input.position(input.limit());out.flip();}
 }
 private EditedMediaItem edit(int start,int end){
  boolean mute=!hasAudio||volume<=0;ArrayList<AudioProcessor> audio=new ArrayList<>();ArrayList<Effect> video=new ArrayList<>();
  if(speed!=1){if(mute)video.add(new SpeedChangeEffect(speed));else{final float rate=speed;SpeedProvider provider=new SpeedProvider(){@Override public float getSpeed(long timeUs){return rate;}@Override public long getNextSpeedChangeTimeUs(long timeUs){return C.TIME_UNSET;}};android.util.Pair<AudioProcessor,Effect> pair=Effects.createExperimentalSpeedChangingEffect(provider);audio.add(pair.first);video.add(pair.second);}}
  if(!mute&&volume<.999f)audio.add(new Gain(volume));video.addAll(videoEffects(end-start,true,speed!=1));
  return new EditedMediaItem.Builder(media(start,end)).setRemoveAudio(mute).setEffects(new Effects(audio,video)).build();
 }
 private void beginExport(boolean shareIt,boolean split,int at){
  if(exporting||player==null)return;main.removeCallbacks(liveRefresh);previewPaused=true;exporting=true;if(fallbackGraphics!=null)fallbackGraphics.invalidate();main.removeCallbacks(tick);playerView.setPlayer(null);player.release();player=null;copying=false;outputs.clear();ranges.clear();if(split){ranges.add(new int[]{startMs,at});ranges.add(new int[]{at,endMs});}else ranges.add(new int[]{startMs,endMs});
  totalExports=ranges.size();exportIndex=0;shareAfterExport=shareIt;save.setEnabled(false);share.setEnabled(false);progress=new ProgressDialog(this);progress.setTitle("Exporting video");progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setMax(100);progress.setMessage("Rendering on your device · Original preserved");progress.setCancelable(false);progress.setButton(ProgressDialog.BUTTON_NEGATIVE,"Cancel",(d,k)->{});progress.setOnShowListener(d->progress.getButton(ProgressDialog.BUTTON_NEGATIVE).setOnClickListener(v->{if(!copying)cancelExport();}));progress.show();exportNext();
 }
 private final Runnable exportTick=new Runnable(){@Override public void run(){if(!exporting||transformer==null||destroyed)return;ProgressHolder holder=new ProgressHolder();if(transformer.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE&&progress!=null)progress.setProgress((exportIndex-1)*100/totalExports+holder.progress/totalExports);main.postDelayed(this,400);}};
 private void exportNext(){
  if(destroyed||!exporting)return;int[] range=ranges.poll();if(range==null){finishExport();return;}exportIndex++;tempFile=new File(getCacheDir(),"prolens-edit-"+UUID.randomUUID()+".mp4");
  try{
   DefaultEncoderFactory encoder=new DefaultEncoderFactory.Builder(this).setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(shortSide==720?5000000:8000000).build()).build();
   transformer=new Transformer.Builder(this).setEncoderFactory(encoder).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){
    @Override public void onCompleted(Composition composition,ExportResult result){main.removeCallbacks(exportTick);transformer=null;if(!exporting||destroyed){if(tempFile!=null)tempFile.delete();return;}copyOutput(tempFile);}
    @Override public void onError(Composition composition,ExportResult result,ExportException exception){main.removeCallbacks(exportTick);transformer=null;if(tempFile!=null)tempFile.delete();android.util.Log.w("ProLensExport","Effect render failed",exception);failExport("Unable to render this video or effect. Try 720p or a different input clip. Original preserved.");}
   }).build();progress.setMessage("Rendering "+exportIndex+" of "+totalExports);transformer.start(edit(range[0],range[1]),tempFile.getAbsolutePath());main.post(exportTick);
  }catch(Exception e){if(tempFile!=null)tempFile.delete();failExport("Unable to prepare export: "+(e.getMessage()==null?"unsupported media":e.getMessage()));}
 }
 private void validateEncodedVideo(File file)throws Exception{
  android.media.MediaExtractor extractor=new android.media.MediaExtractor();boolean videoTrack=false;
  try{extractor.setDataSource(file.getAbsolutePath());for(int track=0;track<extractor.getTrackCount();track++){
   android.media.MediaFormat format=extractor.getTrackFormat(track);String mime=format.getString(android.media.MediaFormat.KEY_MIME);if(mime==null||!mime.startsWith("video/"))continue;
   if(!format.containsKey(android.media.MediaFormat.KEY_WIDTH)||!format.containsKey(android.media.MediaFormat.KEY_HEIGHT)||format.getInteger(android.media.MediaFormat.KEY_WIDTH)<=0||format.getInteger(android.media.MediaFormat.KEY_HEIGHT)<=0)continue;
   extractor.selectTrack(track);videoTrack=extractor.getSampleTime()>=0;extractor.unselectTrack(track);if(videoTrack)break;
  }}finally{extractor.release();}if(!videoTrack)throw new IOException("Export has no readable video track.");
 }
 private void validateSavedVideo(Uri uri)throws Exception{
  try(MediaMetadataRetriever retriever=new MediaMetadataRetriever()){retriever.setDataSource(this,uri);String value=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);String width=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),height=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
   if(value==null||Long.parseLong(value)<=0||width==null||height==null||Integer.parseInt(width)<=0||Integer.parseInt(height)<=0)throw new IOException("Saved MP4 is missing valid video metadata.");
  }
 }
 private void copyOutput(File file){
  copying=true;progress.setMessage("Validating and saving MP4…");progress.getButton(ProgressDialog.BUTTON_NEGATIVE).setEnabled(false);worker.execute(()->{Uri uri=null;try{
   if(file==null||file.length()<100||file.length()>1024L*1024*1024)throw new IOException("Empty or oversized export");validateEncodedVideo(file);
   ContentValues cv=new ContentValues();cv.put(MediaStore.Video.Media.DISPLAY_NAME,"ProLens_Edit_"+System.currentTimeMillis()+".mp4");cv.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");cv.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/ProLensAI");cv.put(MediaStore.Video.Media.IS_PENDING,1);uri=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,cv);if(uri==null)throw new IOException("Cannot create gallery file");
   long bytesWritten=0;try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Cannot write video");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){out.write(b,0,n);bytesWritten+=n;}out.flush();}
   if(bytesWritten!=file.length())throw new IOException("Incomplete MP4 copy.");validateSavedVideo(uri);
   ContentValues complete=new ContentValues();complete.put(MediaStore.Video.Media.IS_PENDING,0);if(getContentResolver().update(uri,complete,null,null)!=1)throw new IOException("Unable to publish exported MP4.");final Uri saved=uri;
   main.post(()->{if(destroyed)return;copying=false;outputs.add(saved);tempFile=null;progress.getButton(ProgressDialog.BUTTON_NEGATIVE).setEnabled(true);exportNext();});
  }catch(Exception e){if(uri!=null)try{getContentResolver().delete(uri,null,null);}catch(Exception ignored){}android.util.Log.w("ProLensExport","MP4 verification/save failed",e);final String error=e.getMessage()==null?"Could not verify the edited MP4.":e.getMessage();main.post(()->{if(!destroyed){copying=false;failExport("Could not save a valid video: "+error);}});}finally{if(file!=null)file.delete();}});
 }
 private void finishExport(){
  exporting=false;copying=false;if(progress!=null)progress.dismiss();save.setEnabled(true);share.setEnabled(true);
  status.setText(outputs.size()+" verified MP4"+(outputs.size()==1?"":"s")+" saved in Movies/ProLensAI");
  if(shareAfterExport){restoreEditorPreview();shareOutputs();return;}
  new AlertDialog.Builder(this).setTitle("Export complete").setMessage(outputs.size()+" edited video"+(outputs.size()==1?"":"s")+" saved and checked."+(theme!=null?" Template: "+theme.name+".":"")+" Your original is unchanged.")
   .setPositiveButton("Play edited video",(d,k)->previewSaved(outputs.get(0)))
   .setNeutralButton("Share",(d,k)->{restoreEditorPreview();shareOutputs();})
   .setNegativeButton("Done",(d,k)->restoreEditorPreview()).setOnCancelListener(d->restoreEditorPreview()).show();
 }
 private void failExport(String message){if(destroyed)return;exporting=false;copying=false;if(progress!=null)progress.dismiss();if(save!=null)save.setEnabled(true);if(share!=null)share.setEnabled(true);restoreEditorPreview();status.setText(message);new AlertDialog.Builder(this).setTitle("Export incomplete").setMessage(message+(outputs.isEmpty()?"":"\n"+outputs.size()+" completed segment(s) already saved.")).setPositiveButton("OK",null).show();}
 private void cancelExport(){if(transformer!=null){transformer.cancel();transformer=null;}main.removeCallbacks(exportTick);if(tempFile!=null)tempFile.delete();ranges.clear();exporting=false;copying=false;if(progress!=null)progress.dismiss();save.setEnabled(true);share.setEnabled(true);restoreEditorPreview();status.setText("Export cancelled. Original preserved.");}
 private void shareOutputs(){if(outputs.isEmpty())return;Intent i=new Intent(outputs.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE);i.setType("video/mp4");if(outputs.size()==1)i.putExtra(Intent.EXTRA_STREAM,outputs.get(0));else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,new ArrayList<>(outputs));android.content.ClipData clip=android.content.ClipData.newRawUri("ProLens edit",outputs.get(0));for(int n=1;n<outputs.size();n++)clip.addItem(new android.content.ClipData.Item(outputs.get(n)));i.setClipData(clip);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Share edited video"));}
 private void restoreEditorPreview(){
  if(destroyed||isFinishing()||playerView==null)return;
  restoreAfterSavedPlayback=false;if(player==null)createPreviewPlayer();previewPaused=true;rebuildPreview(startMs);main.removeCallbacks(tick);main.post(tick);
 }
 private void previewSaved(Uri uri){
  if(destroyed||isFinishing()||uri==null)return;
  previewPaused=true;main.removeCallbacks(tick);main.removeCallbacks(liveRefresh);
  // Fully release the source decoder before playing the exported file.
  if(player!=null){playerView.setPlayer(null);player.release();player=null;}
  restoreAfterSavedPlayback=true;
  try{Intent i=new Intent(this,EditedVideoPlayerActivity.class);i.setData(uri);i.setClipData(android.content.ClipData.newRawUri("Edited video",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}
  catch(Exception e){restoreEditorPreview();status.setText("Could not open the exported video player.");android.util.Log.w("ProLensExport","Open playback failed",e);}
 }
 @Override protected void onResume(){super.onResume();foreground=true;if(restoreAfterSavedPlayback&&player==null&&playerView!=null)restoreEditorPreview();if(chooseOnResume&&!pickerLaunched&&source==null){main.post(()->{if(!destroyed&&foreground&&chooseOnResume)pick();});}if(player!=null&&!previewPaused&&!exporting&&!previewFailed)player.play();}
 @Override protected void onPause(){foreground=false;if(player!=null)player.pause();super.onPause();}
 @Override protected void onStop(){if(player!=null)player.pause();super.onStop();}
 @Override protected void onDestroy(){destroyed=true;main.removeCallbacks(tick);main.removeCallbacks(exportTick);main.removeCallbacks(liveRefresh);if(transformer!=null)transformer.cancel();if(!copying&&tempFile!=null)tempFile.delete();if(progress!=null&&progress.isShowing())progress.dismiss();if(playerView!=null)playerView.setPlayer(null);if(player!=null)player.release();worker.shutdown();recycle(frames);super.onDestroy();}
}
