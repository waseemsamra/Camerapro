package com.prolens.ai;
import android.Manifest;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CameraMetadata;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Size;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.extensions.ExtensionMode;
import androidx.camera.extensions.ExtensionsManager;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
@androidx.annotation.OptIn(markerClass=androidx.camera.camera2.interop.ExperimentalCamera2Interop.class)
public class MainActivity extends ComponentActivity {
 private StudioNavigation cameraNavigation;
 private CameraBenchmark benchmark;private volatile String detectedScene="Balanced"; private View fillOverlay;private boolean fillOn=false,boundNative=false;private float priorBrightness=-1;private int blurLevel=1;private int fillLevel=1;private HistogramView histogram;private boolean histogramOn=false;private int liveLook=0;private float lookStrength=1f;private Button lookButton;private LinearLayout lensRail;private TextView lensTitle;private final java.util.ArrayList<Button> lensButtons=new java.util.ArrayList<>(); private View gridOverlay; private boolean gridEnabled=false, manualFocusOn=false, autoEnhance=false;
 private final ExecutorService studioWorker=Executors.newSingleThreadExecutor(); private Uri lastPhoto; private boolean autoStudio=false; private int timerSeconds=0; private boolean countdown=false; private android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private ExtensionsManager extensions; private int mode=13; private boolean binding; private Button modeButton,torchButton; private TextView resolution; private ScaleGestureDetector pinch; private PreviewView preview; private TextView status,metrics; private Button auto,shutter,flip;private ImageButton galleryThumb;private Bitmap galleryBitmap;private Uri galleryThumbUri;private int galleryThumbRequest;
 private ProcessCameraProvider provider; private Camera camera; private ImageCapture capture; private ImageAnalysis analysis;
 private final ExecutorService worker=Executors.newSingleThreadExecutor(); private FaceDetector detector;
 private boolean front,armed,busy; private volatile int generation;private int stable; private long readySince; private volatile long lastAnalysis;
 private static final int DIRECTOR=13;
 private static final class AutoCaptureTiming {
  // A missing ML Kit eye classification is unknown, not a closed eye.
  static boolean eyesAvailable(Float left,Float right){return !(left!=null&&right!=null&&left<.20f&&right<.20f);}
  // Metering support and AF completion vary between camera lenses/devices. Bound the wait.
  static boolean focusSettled(boolean confirmed,boolean pending,long elapsed){return confirmed||(!pending&&elapsed>=500)||elapsed>=1200;}
  static long holdMs(boolean confirmed,boolean detail,boolean smiling){return confirmed&&detail?(smiling?850:1100):detail?1400:1850;}
  static boolean shouldCapture(boolean armed,boolean ready,int samples,long armAge,long stableAge,long hold){return armed&&ready&&samples>=3&&armAge>=1300&&stableAge>=hold;}
 }
 private View directorOverlay;private android.graphics.RectF directorBox;private TextView beautyState;private Uri beautyOriginal,beautyResult;private boolean directorMenuChoice;private boolean styleBusy,styleVerified;private int styleRemaining=-1;private String resultCaption="";
 private boolean directorReady,directorFocusPending,directorFocused,directorShotTaken;private long directorAbsentAt,directorArmAt;private int directorCountdown=0;
 private long directorFocusAt,directorManualUntil,directorLockedAt;private long directorLastFrameAt;
 private int directorRequest;
 private float directorFocusX=-1,directorFocusY=-1,directorFocusWidth=0;
 private void clearDirector(){directorCountdown=0;directorRequest++;directorBox=null;directorReady=false;directorFocusPending=false;directorFocused=false;directorFocusAt=0;directorLockedAt=0;directorFocusX=-1;directorFocusY=-1;directorFocusWidth=0;directorLastFrameAt=0;reset();if(directorOverlay!=null)directorOverlay.invalidate();}
 private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 private final float[] zoomPresets={.6f,1f,2f,3f,5f,10f};private final Button[] zoomChips=new Button[6];private TextView zoomReadout;private androidx.lifecycle.LiveData<ZoomState> zoomUiSource;
 private volatile String lensTelemetry="No capture metadata yet";
 private static final int INK=0xff0b0c0f, PANEL=0xff191b20, GOLD=0xffe5c68c, MUTED=0xffb4b6bd;
 private android.graphics.drawable.GradientDrawable surface(int fill,int stroke,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private android.graphics.drawable.RippleDrawable ripple(int fill,int stroke,int radius){return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),surface(fill,stroke,radius),null);}
 private TextView text(String s,int n){TextView t=new TextView(this);t.setText(s);t.setTextSize(n);t.setTextColor(MUTED);t.setGravity(Gravity.CENTER);t.setPadding(dp(6),dp(4),dp(6),dp(4));return t;}
 private LinearLayout controlRow(LinearLayout parent){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(8),0,dp(8),0);parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
 private Button button(LinearLayout row,String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(12);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(3),0,dp(3),0);b.setBackgroundTintList(null);b.setBackground(ripple(PANEL,0xff34363c,14));b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff74777f,0xfff6f3ed}));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(b,lp);return b;}
 private void styleShutter(Button b){b.setText("");b.setContentDescription("Capture photo");b.setPadding(0,0,0,0);
 android.graphics.drawable.GradientDrawable ring=surface(INK,GOLD,48);ring.setStroke(dp(2),GOLD);
 android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{ring,surface(GOLD,0,48)});layers.setLayerInset(1,dp(7),dp(7),dp(7),dp(7));
 android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();states.addState(new int[]{-android.R.attr.state_enabled},surface(PANEL,0xff73716c,48));states.addState(new int[]{},new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff),layers,null));b.setBackground(states);
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(76),dp(76));lp.setMargins(dp(10),dp(2),dp(10),dp(2));b.setLayoutParams(lp);}

 private void updateZoomUi(ZoomState z){if(zoomReadout!=null)zoomReadout.setText(z==null?"— ×":String.format(java.util.Locale.US,"%.1f×",z.getZoomRatio()));for(int i=0;i<zoomChips.length;i++){Button b=zoomChips[i];if(b==null)continue;float r=zoomPresets[i];boolean supported=z!=null&&r>=z.getMinZoomRatio()-.001f&&r<=z.getMaxZoomRatio()+.001f;boolean selected=supported&&Math.abs(z.getZoomRatio()-r)<.04f;b.setEnabled(supported);b.setSelected(selected);b.setBackground(ripple(selected?GOLD:0x66191b20,0,40));b.setTextColor(selected?INK:supported?0xfff6f3ed:0xff92959a);}}
 private void watchZoomUi(){if(zoomUiSource!=null)zoomUiSource.removeObservers(this);zoomUiSource=camera==null?null:camera.getCameraInfo().getZoomState();updateZoomUi(zoomUiSource==null?null:zoomUiSource.getValue());if(zoomUiSource!=null)zoomUiSource.observe(this,this::updateZoomUi);}
 private void refreshGalleryThumbnail(){if(galleryThumb==null||lastPhoto==null||lastPhoto.equals(galleryThumbUri)||isDestroyed())return;final Uri uri=lastPhoto;final int request=++galleryThumbRequest;galleryThumbUri=uri;studioWorker.execute(()->{Bitmap thumb=null;try{thumb=getContentResolver().loadThumbnail(uri,new Size(160,160),null);}catch(Exception ignored){}final Bitmap ready=thumb;runOnUiThread(()->{if(isDestroyed()||request!=galleryThumbRequest||!uri.equals(lastPhoto)){if(ready!=null)ready.recycle();return;}if(ready==null){galleryThumbUri=null;return;}Bitmap old=galleryBitmap;galleryBitmap=ready;galleryThumb.setImageBitmap(ready);if(old!=null)old.recycle();});});}
 private void quickPhotos(){if(busy||binding||countdown)return;if(lastPhoto!=null){if(lastPhoto.equals(beautyResult)&&beautyOriginal!=null)showBeautyReview(beautyOriginal,beautyResult);else openStudio(lastPhoto);return;}Intent p=new Intent(Intent.ACTION_OPEN_DOCUMENT);p.setType("image/*");p.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(p,44);}
 @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
 detector=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build());
 LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(INK);
 LinearLayout header=new LinearLayout(this);header.setOrientation(0);header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(10),dp(2),dp(10),dp(2));header.setBackground(surface(0x99101114,0,0));
 Button accountTop=StudioNavigation.menuButton(this);header.addView(accountTop,new LinearLayout.LayoutParams(dp(48),dp(44)));accountTop.setOnClickListener(v->{if(busy||countdown||cameraNavigation==null)return;armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");cameraNavigation.open();});
 TextView brand=text("PROLENS AI",16);brand.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));brand.setLetterSpacing(.13f);brand.setTextColor(GOLD);brand.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);brand.setPadding(dp(8),0,dp(4),0);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
 TextView edition=text(BuildConfig.VERSION_NAME,10);edition.setPadding(dp(2),0,0,0);header.addView(edition);Button proTop=button(header,"Pro");proTop.setLayoutParams(new LinearLayout.LayoutParams(dp(52),dp(44)));proTop.setContentDescription("Professional camera settings");proTop.setOnClickListener(v->proMenu());proTop.setBackground(ripple(0x55191b20,0,40));status=text("Starting camera",13);status.setTextColor(Color.WHITE);status.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));status.setMinHeight(dp(32));status.setMaxLines(2);status.setBackground(surface(0x880b0c0f,0,18));
 preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
 directorOverlay=new View(this){final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(android.graphics.Canvas canvas){super.onDraw(canvas);float w=getWidth(),h=getHeight();pen.setStyle(android.graphics.Paint.Style.STROKE);pen.setStrokeWidth(dp(2));pen.setColor(directorReady?0xff77e0ab:GOLD);
 if(armed&&!busy){android.graphics.RectF guide=new android.graphics.RectF(w*.27f,h*.19f,w*.73f,h*.66f);pen.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(9),dp(7)},0));canvas.drawRoundRect(guide,dp(20),dp(20),pen);pen.setPathEffect(null);canvas.drawLine(w*.5f-dp(8),h*.40f,w*.5f+dp(8),h*.40f,pen);}
 if(directorBox!=null){android.graphics.RectF r=directorBox;float s=Math.min(dp(21),Math.min(r.width(),r.height())*.23f);pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);canvas.drawLine(r.left,r.top,r.left+s,r.top,pen);canvas.drawLine(r.left,r.top,r.left,r.top+s,pen);canvas.drawLine(r.right,r.top,r.right-s,r.top,pen);canvas.drawLine(r.right,r.top,r.right,r.top+s,pen);canvas.drawLine(r.left,r.bottom,r.left+s,r.bottom,pen);canvas.drawLine(r.left,r.bottom,r.left,r.bottom-s,pen);canvas.drawLine(r.right,r.bottom,r.right-s,r.bottom,pen);canvas.drawLine(r.right,r.bottom,r.right,r.bottom-s,pen);pen.setStrokeCap(android.graphics.Paint.Cap.BUTT);}
 if(directorCountdown>0&&armed&&!busy){pen.setStyle(android.graphics.Paint.Style.FILL);pen.setColor(0xb0101010);canvas.drawCircle(w*.5f,h*.68f,dp(27),pen);pen.setColor(0xff77e0ab);pen.setTextSize(dp(30));pen.setTextAlign(android.graphics.Paint.Align.CENTER);canvas.drawText(String.valueOf(directorCountdown),w*.5f,h*.68f-(pen.ascent()+pen.descent())/2,pen);}}};
 directorOverlay.setVisibility(View.GONE);frame.addView(directorOverlay,new FrameLayout.LayoutParams(-1,-1));gridOverlay=new View(this){final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(android.graphics.Canvas c){super.onDraw(c);pen.setColor(0x70FFFFFF);pen.setStrokeWidth(dp(1));float w=getWidth(),h=getHeight();for(int i=1;i<3;i++){c.drawLine(w*i/3,0,w*i/3,h,pen);c.drawLine(0,h*i/3,w,h*i/3,pen);}}};gridOverlay.setVisibility(View.GONE);frame.addView(gridOverlay,new FrameLayout.LayoutParams(-1,-1));fillOverlay=new View(this){final android.graphics.Paint p=new android.graphics.Paint();@Override protected void onDraw(android.graphics.Canvas c){p.setColor(fillLevel==0?0xffaaa49b:fillLevel==1?0xffe1d7c7:0xfffff5e6);float w=getWidth(),h=getHeight(),b=Math.min(w,h)*(fillLevel==0?.08f:fillLevel==1?.12f:.16f);c.drawRect(0,0,w,b,p);c.drawRect(0,h-b,w,h,p);c.drawRect(0,b,b,h-b,p);c.drawRect(w-b,b,w,h-b,p);}};fillOverlay.setVisibility(View.GONE);frame.addView(fillOverlay,new FrameLayout.LayoutParams(-1,-1));histogram=new HistogramView(this);histogram.setVisibility(View.GONE);FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(dp(126),dp(65),Gravity.TOP|Gravity.END);hp.setMargins(dp(6),dp(98),dp(6),dp(6));frame.addView(histogram,hp);LinearLayout.LayoutParams viewfinderLp=new LinearLayout.LayoutParams(-1,0,1);root.addView(frame,viewfinderLp);frame.addView(header,new FrameLayout.LayoutParams(-1,dp(48),Gravity.TOP));
 FrameLayout.LayoutParams statusLp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);statusLp.setMargins(dp(12),dp(53),dp(12),0);frame.addView(status,statusLp);
 Button gridQuick=new Button(this);gridQuick.setText("Grid");gridQuick.setAllCaps(false);gridQuick.setTextSize(11);gridQuick.setTextColor(Color.WHITE);gridQuick.setMinHeight(0);gridQuick.setMinimumHeight(0);gridQuick.setPadding(0,0,0,0);gridQuick.setBackground(ripple(0x88191b20,0,40));gridQuick.setContentDescription("Toggle composition grid");FrameLayout.LayoutParams gridLp=new FrameLayout.LayoutParams(dp(48),dp(44),Gravity.TOP|Gravity.START);gridLp.setMargins(dp(10),dp(98),0,0);frame.addView(gridQuick,gridLp);gridQuick.setOnClickListener(v->{gridEnabled=!gridEnabled;gridOverlay.setVisibility(gridEnabled?View.VISIBLE:View.GONE);gridQuick.setTextColor(gridEnabled?GOLD:Color.WHITE);});
 beautyState=text("BEAUTY DIRECTOR • AUTOMATIC",10);beautyState.setTextColor(GOLD);beautyState.setLetterSpacing(.03f);beautyState.setMaxLines(2);beautyState.setBackground(surface(0x77191b20,0,18));LinearLayout dock=new LinearLayout(this);dock.setOrientation(1);dock.setPadding(dp(8),dp(3),dp(8),dp(4));dock.setBackground(surface(0x990b0c0f,0,20));FrameLayout.LayoutParams overlayLp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);overlayLp.setMargins(dp(7),0,dp(7),dp(5));frame.addView(dock,overlayLp);LinearLayout viewControls=new LinearLayout(this);viewControls.setGravity(Gravity.CENTER_VERTICAL);dock.addView(viewControls,new LinearLayout.LayoutParams(-1,-2));viewControls.addView(beautyState,new LinearLayout.LayoutParams(0,-2,1));auto=button(viewControls,"Auto: OFF");auto.setLayoutParams(new LinearLayout.LayoutParams(dp(104),dp(44)));auto.setBackground(ripple(0x88191b20,0,40));auto.setTextColor(GOLD);
 LinearLayout advanced=new LinearLayout(this);advanced.setOrientation(1);advanced.setBackground(surface(0xef101114,0xff34363c,18));advanced.setPadding(dp(4),dp(8),dp(4),dp(8));advanced.setVisibility(View.GONE);metrics=text("Lighting • Detail • Framing",12);advanced.addView(metrics);
 LinearLayout tools=controlRow(advanced);button(tools,"Edit").setOnClickListener(v->openEditFromMenu());Button pro=button(tools,"Pro");pro.setContentDescription("Professional controls");pro.setOnClickListener(v->proMenu());button(tools,"Timer").setOnClickListener(v->chooseTimer());lookButton=button(tools,"Looks");lookButton.setOnClickListener(v->chooseLook());button(tools,"Grid").setOnClickListener(v->gridQuick.performClick());
 LinearLayout info=controlRow(advanced);resolution=text("Resolution: detecting",12);info.addView(resolution,new LinearLayout.LayoutParams(0,-2,1));zoomReadout=text("— ×",12);zoomReadout.setTextColor(GOLD);info.addView(zoomReadout);
 LinearLayout modes=controlRow(dock);modes.setPadding(0,0,0,0);modeButton=button(modes,"Directors ▾");modeButton.setTextColor(GOLD);modeButton.setBackground(ripple(0x5530281b,0,40));modeButton.setTextSize(13);modeButton.setLayoutParams(new LinearLayout.LayoutParams(0,dp(44),1.3f));modeButton.setOnClickListener(v->chooseDirector());button(modes,"Video").setOnClickListener(v->{if(!busy&&!binding&&!countdown){Intent i=new Intent(this,VideoActivity.class);i.putExtra("front",front);startActivity(i);}});Button more=button(modes,"Tools +");more.setContentDescription("Show advanced camera tools");more.setOnClickListener(v->{if(busy||binding||countdown)return;boolean show=advanced.getVisibility()!=View.VISIBLE;if(show){armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");}advanced.setVisibility(show?View.VISIBLE:View.GONE);more.setText(show?"Tools −":"Tools +");more.setContentDescription(show?"Hide advanced camera tools":"Show advanced camera tools");});FrameLayout.LayoutParams advancedLp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);advancedLp.setMargins(dp(8),dp(148),dp(8),0);frame.addView(advanced,advancedLp);
 Button styleHome=button(modes,"Styles");styleHome.setTextColor(GOLD);styleHome.setOnClickListener(v->openStyleHome());for(int i=0;i<modes.getChildCount();i++){View child=modes.getChildAt(i);LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)child.getLayoutParams();lp.height=dp(44);child.setLayoutParams(lp);if(child!=modeButton)child.setBackground(ripple(0x44191b20,0,40));}
 LinearLayout exposure=controlRow(advanced);button(exposure,"Samsung").setOnClickListener(v->openNative());button(exposure,"EV −").setOnClickListener(v->adjustEv(-1));button(exposure,"EV +").setOnClickListener(v->adjustEv(1));torchButton=button(exposure,"Light");torchButton.setOnClickListener(v->{if(busy||camera==null)return;if(front){setFill(!fillOn);return;}if(camera.getCameraInfo().hasFlashUnit()){Integer t=camera.getCameraInfo().getTorchState().getValue();camera.getCameraControl().enableTorch(t==null||t!=TorchState.ON);}});
 torchButton.setOnLongClickListener(v->{if(front&&!busy&&!binding){chooseFill();return true;}return false;});
 LinearLayout lensPanel=new LinearLayout(this);lensPanel.setOrientation(1);lensPanel.setVisibility(View.GONE);lensTitle=text("Original • live photo look",11);lensTitle.setTextColor(GOLD);lensPanel.addView(lensTitle);HorizontalScrollView lensScroll=new HorizontalScrollView(this);lensScroll.setHorizontalScrollBarEnabled(false);lensRail=new LinearLayout(this);lensRail.setGravity(Gravity.CENTER_VERTICAL);lensScroll.addView(lensRail);lensPanel.addView(lensScroll);SeekBar lensIntensity=new SeekBar(this);lensIntensity.setMax(100);lensIntensity.setProgress(100);lensIntensity.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));lensIntensity.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));lensPanel.addView(lensIntensity,new LinearLayout.LayoutParams(-1,dp(32)));lensIntensity.setContentDescription("Live filter intensity");lensIntensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean user){if(user&&!busy&&!countdown&&!binding){lookStrength=p/100f;updateLook();}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});dock.addView(lensPanel);LinearLayout lensToggle=controlRow(dock);Button lenses=button(lensToggle,"Live lenses");lenses.setTextColor(GOLD);lenses.setOnClickListener(v->{if(busy||binding||countdown)return;if(android.os.Build.VERSION.SDK_INT<31||mode==6||mode==7){chooseLook();return;}armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");boolean open=lensPanel.getVisibility()!=View.VISIBLE;lensPanel.setVisibility(open?View.VISIBLE:View.GONE);if(open)renderLensRail("All");lenses.setText(open?"Hide lenses":"Live lenses");});button(lensToggle,"Categories").setOnClickListener(v->{if(busy||binding||countdown)return;if(android.os.Build.VERSION.SDK_INT<31||mode==6||mode==7){chooseLook();return;}armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");lensPanel.setVisibility(View.VISIBLE);lenses.setText("Hide lenses");String[] groups={"All","Natural","Beauty","Fashion","Cinema","Travel","Lifestyle","Favorites"};new android.app.AlertDialog.Builder(this).setTitle("Lens collection").setItems(groups,(d,i)->renderLensRail(groups[i])).show();});
 LinearLayout zoom=controlRow(dock);zoom.setPadding(dp(12),0,dp(12),0);for(int i=0;i<zoomPresets.length;i++){final float ratio=zoomPresets[i];Button chip=button(zoom,(ratio<1?"0.6":String.valueOf((int)ratio))+"×");zoomChips[i]=chip;LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)chip.getLayoutParams();lp.height=dp(44);chip.setLayoutParams(lp);chip.setOnClickListener(v->zoomPreset(ratio));}updateZoomUi(null);
 LinearLayout controls=controlRow(root);controls.setPadding(dp(18),0,dp(18),dp(3));FrameLayout left=new FrameLayout(this);controls.addView(left,new LinearLayout.LayoutParams(0,dp(76),1));galleryThumb=new ImageButton(this);galleryThumb.setBackground(surface(PANEL,0xff53545a,32));galleryThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);galleryThumb.setClipToOutline(true);galleryThumb.setPadding(dp(3),dp(3),dp(3),dp(3));galleryThumb.setImageResource(android.R.drawable.ic_menu_gallery);galleryThumb.setContentDescription("Last photo or import from gallery");FrameLayout.LayoutParams photoLp=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.CENTER);left.addView(galleryThumb,photoLp);galleryThumb.setOnClickListener(v->quickPhotos());galleryThumb.setOnLongClickListener(v->{if(!busy&&!binding&&!countdown){Intent p=new Intent(Intent.ACTION_OPEN_DOCUMENT);p.setType("image/*");p.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(p,44);return true;}return false;});shutter=button(controls,"Capture");styleShutter(shutter);LinearLayout right=new LinearLayout(this);right.setGravity(Gravity.CENTER);controls.addView(right,new LinearLayout.LayoutParams(0,dp(76),1));flip=button(right,"Flip");flip.setLayoutParams(new LinearLayout.LayoutParams(dp(52),dp(52)));flip.setBackground(ripple(PANEL,0,40));flip.setContentDescription("Switch front or rear camera");cameraNavigation=new StudioNavigation(this,root,StudioNavigation.CAMERA,false,this::navigateStudio);
 androidx.activity.OnBackPressedCallback drawerBack=new androidx.activity.OnBackPressedCallback(false){@Override public void handleOnBackPressed(){cameraNavigation.close();}};
 getOnBackPressedDispatcher().addCallback(this,drawerBack);cameraNavigation.setVisibilityListener(drawerBack::setEnabled);
 StudioSafeArea.show(this,cameraNavigation,0xff101114);
 auto.setOnClickListener(v->{if((mode!=0&&mode!=DIRECTOR)||binding||busy||countdown)return;armed=!armed;reset();directorCountdown=0;if(mode==DIRECTOR){clearDirector();directorManualUntil=0;directorShotTaken=false;directorAbsentAt=0;directorArmAt=SystemClock.elapsedRealtime();auto.setText(armed?"AI: AUTO":"AI: PAUSED");directorOverlay.invalidate();}else auto.setText(armed?"Auto: ON":"Auto: OFF");});shutter.setOnClickListener(v->timedShot());flip.setOnClickListener(v->{if(!busy&&!binding&&!countdown&&provider!=null){setFill(false);front=!front;if(mode!=DIRECTOR)mode=0;bind();}});
 pinch=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){if(camera!=null){ZoomState z=camera.getCameraInfo().getZoomState().getValue();if(z!=null)zoom(z.getZoomRatio()*d.getScaleFactor());}return true;}});
 preview.setOnTouchListener((v,e)->{pinch.onTouchEvent(e);if(e.getAction()==MotionEvent.ACTION_UP&&camera!=null&&!busy&&!pinch.isInProgress()&&!manualFocusOn){v.performClick();if(mode==DIRECTOR){clearDirector();directorManualUntil=SystemClock.elapsedRealtime()+2500;status.setText(armed?"Tap focus • AI resumes shortly":"Manual focus • AI paused");}MeteringPoint p=preview.getMeteringPointFactory().createPoint(e.getX(),e.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(p).setAutoCancelDuration(3,TimeUnit.SECONDS).build());reset();}return true;});
 Runnable cameraReady=()->{if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)start();else requestPermissions(new String[]{Manifest.permission.CAMERA},10);};if(state==null)wardrobe().promptSignInOnLaunch(cameraReady);else cameraReady.run();}
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] result){super.onRequestPermissionsResult(code,p,result);if(code==10){if(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED)start();else status.setText("Camera permission required");}}
 private void start(){var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{try{if(!isDestroyed()){provider=future.get();bind();var ef=ExtensionsManager.getInstanceAsync(this,provider);ef.addListener(()->{try{if(!isDestroyed())extensions=ef.get();}catch(Exception ignored){}},ContextCompat.getMainExecutor(this));}}catch(Exception e){status.setText("Camera unavailable");}},ContextCompat.getMainExecutor(this));}
 private CameraSelector baseSelector(){return front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;}
 private int extensionMode(int m){switch(m){case 1:return ExtensionMode.NIGHT;case 2:return ExtensionMode.HDR;case 3:return ExtensionMode.BOKEH;case 4:return ExtensionMode.AUTO;default:return ExtensionMode.NONE;}}
 private String modeName(int m){return new String[]{"Natural","Night","HDR","Portrait","Auto scene","High detail","RAW DNG","Ultra HDR JPEG","Night portrait","Smart Auto","Super Night","Studio Portrait","Mixed Light Portrait","AI Director"}[m];}
 private boolean nativeMode(int m){try{return extensions!=null&&extensions.isExtensionAvailable(baseSelector(),extensionMode(m));}catch(Exception e){return false;}}
 private boolean softwareMode(){return ((mode==2||mode==4)&&!boundNative)||(mode>=8&&mode<=12);}
 private boolean available(int m){try{if(m==0||m==2||m==4||m==5||m>=8)return true;if(m==6||m==7)return provider!=null&&ImageCapture.getImageCaptureCapabilities(provider.getCameraInfo(baseSelector())).getSupportedOutputFormats().contains(m==6?ImageCapture.OUTPUT_FORMAT_RAW:ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR);return extensions!=null&&extensions.isExtensionAvailable(baseSelector(),extensionMode(m));}catch(Exception e){return false;}}
 private TextView hubText(String value,int size,int color,boolean strong){TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.START);t.setIncludeFontPadding(false);if(strong)t.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));return t;}
 private void hubSection(LinearLayout parent,String label){TextView t=hubText(label,11,GOLD,true);t.setLetterSpacing(.11f);t.setPadding(dp(4),dp(12),dp(4),dp(5));parent.addView(t,new LinearLayout.LayoutParams(-1,-2));}
 private LinearLayout hubRow(LinearLayout parent){LinearLayout row=new LinearLayout(this);row.setOrientation(0);parent.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;}
 private void hubCard(LinearLayout row,android.app.Dialog dialog,String symbol,String title,String detail,int index){
  LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setPadding(dp(11),dp(9),dp(11),dp(9));tile.setGravity(Gravity.TOP);tile.setMinimumHeight(dp(92));tile.setBackground(ripple(PANEL,index==0?GOLD:0xff34363c,18));tile.setClickable(true);tile.setFocusable(true);tile.setContentDescription(title+". "+detail);
  LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);cell.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(tile,cell);
  TextView icon=hubText(symbol,17,GOLD,true);tile.addView(icon);TextView name=hubText(title,15,Color.WHITE,true);name.setPadding(0,dp(4),0,dp(3));tile.addView(name);TextView caption=hubText(detail,12,MUTED,false);caption.setLineSpacing(dp(1),1);tile.addView(caption);
  tile.setOnClickListener(v->{directorMenuChoice=true;dialog.dismiss();openDirector(index);});
 }
 private void openDirector(int i){
  String[] types={"Beauty","Professional Portrait","Fashion","Product","Brand Ambassador","Food","Travel","Luxury","Event","Talking Reel","Unboxing","Family"};
  if(i==12){chooseMode();return;}
  if(i==0||i==1){mode=DIRECTOR;bind();return;}
  if(i==11){mode=0;bind();status.setText("Family • frame everyone and tap shutter");return;}
  Intent intent=new Intent(this,VideoActivity.class);intent.putExtra("front",front);intent.putExtra("director",types[i]);startActivity(intent);
 }
 private void chooseDirector(){
  if(provider==null||busy||binding||countdown)return;
  boolean wasArmed=armed;directorMenuChoice=false;armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");
  android.app.Dialog dialog=new android.app.Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout sheet=new LinearLayout(this);sheet.setOrientation(1);sheet.setPadding(dp(15),dp(10),dp(15),dp(10));sheet.setBackground(surface(INK,0xff36373b,24));
  View handle=new View(this);handle.setBackground(surface(0xff666970,0,4));LinearLayout.LayoutParams handleLp=new LinearLayout.LayoutParams(dp(38),dp(4));handleLp.gravity=Gravity.CENTER_HORIZONTAL;handleLp.bottomMargin=dp(15);sheet.addView(handle,handleLp);
  LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);LinearLayout titles=new LinearLayout(this);titles.setOrientation(1);head.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
  TextView eyebrow=hubText("PROLENS AI  /  CREATOR STUDIO",10,GOLD,true);eyebrow.setLetterSpacing(.09f);titles.addView(eyebrow);TextView heading=hubText("Choose your Director",23,Color.WHITE,true);heading.setPadding(0,dp(6),0,dp(5));titles.addView(heading);
  Button close=button(head,"Close");close.setLayoutParams(new LinearLayout.LayoutParams(dp(62),dp(48)));close.setOnClickListener(v->dialog.dismiss());sheet.addView(head);
  TextView sub=hubText("What are you creating today?",13,MUTED,false);sub.setPadding(0,0,0,dp(7));sheet.addView(sub);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);LinearLayout content=new LinearLayout(this);content.setOrientation(1);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  hubSection(content,"PORTRAITS & PEOPLE");
  LinearLayout r=hubRow(content);hubCard(r,dialog,"01  ✦","Beauty","Auto focus, capture & retouch",0);hubCard(r,dialog,"02  ◉","Professional Portrait","Guided portrait photography",1);
  r=hubRow(content);hubCard(r,dialog,"03  ◇","Fashion","Outfit & movement video guide",2);hubCard(r,dialog,"04  ○","Family","Group photos • manual capture",11);
  hubSection(content,"BRANDS & PRODUCTS");
  r=hubRow(content);hubCard(r,dialog,"05  □","Product","Guided product video",3);hubCard(r,dialog,"06  ✦","Brand Ambassador","Sponsored Reel shot plan",4);
  r=hubRow(content);hubCard(r,dialog,"07  ◇","Luxury","Premium lifestyle video guide",7);hubCard(r,dialog,"08  □","Unboxing","Step-by-step product reveal",10);
  hubSection(content,"LIFESTYLE & VIDEO");
  r=hubRow(content);hubCard(r,dialog,"09  ○","Food","Restaurant & dish video guide",5);hubCard(r,dialog,"10  ◇","Travel","Location & experience video",6);
  r=hubRow(content);hubCard(r,dialog,"11  ◉","Event","Venue & highlight video guide",8);hubCard(r,dialog,"12  ▤","Talking Reel","Script & teleprompter",9);
  hubSection(content,"PRO CAMERA");
  TextView pro=hubText("Advanced camera modes  ›",15,GOLD,true);pro.setPadding(dp(14),dp(16),dp(14),dp(16));pro.setBackground(ripple(PANEL,0xff34363c,14));content.addView(pro,new LinearLayout.LayoutParams(-1,-2));pro.setOnClickListener(v->{directorMenuChoice=true;dialog.dismiss();openDirector(12);});
  dialog.setOnDismissListener(d->{if(!directorMenuChoice&&wasArmed&&mode==DIRECTOR&&!busy&&!isFinishing()&&getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){armed=true;directorArmAt=SystemClock.elapsedRealtime();reset();auto.setText("AI: AUTO");directorOverlay.invalidate();}});dialog.setContentView(sheet);dialog.show();Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.65f);w.setGravity(Gravity.BOTTOM);w.setLayout(-1,(int)(getResources().getDisplayMetrics().heightPixels*.86f));}
 }
 private void chooseMode(){if(provider==null||busy||binding||countdown)return;String[] names=new String[14];for(int i=0;i<14;i++)names[i]=modeName(i)+((i==2||i==4)&&!nativeMode(i)?" (software)":available(i)?"":" (unavailable)");new android.app.AlertDialog.Builder(this).setTitle("Camera processing").setItems(names,(d,i)->{if(!available(i)){Toast.makeText(this,"Not exposed for this camera",Toast.LENGTH_SHORT).show();return;}if(i==11){new android.app.AlertDialog.Builder(this).setTitle("Background blur strength").setSingleChoiceItems(new String[]{"Subtle (recommended)","Natural","Strong"},blurLevel-1,(dialog,n)->{blurLevel=n+1;dialog.dismiss();mode=11;bind();}).setNegativeButton("Cancel",null).show();return;}mode=i;bind();}).show();}
 private void setFill(boolean on){if(on&&!front)return;if(on==fillOn)return;WindowManager.LayoutParams p=getWindow().getAttributes();if(on){priorBrightness=p.screenBrightness;p.screenBrightness=fillBrightness();}else p.screenBrightness=priorBrightness;getWindow().setAttributes(p);fillOn=on;if(fillOverlay!=null)fillOverlay.setVisibility(on?View.VISIBLE:View.GONE);if(torchButton!=null)torchButton.setText(front?(on?"Fill ON":"Fill light"):"Light");}
 private float fillBrightness(){return new float[]{.36f,.65f,1f}[fillLevel];}
 private void chooseFill(){new android.app.AlertDialog.Builder(this).setTitle("Selfie fill intensity").setSingleChoiceItems(new String[]{"Soft • less glare","Medium","Bright"},fillLevel,(d,i)->{fillLevel=i;if(fillOn){WindowManager.LayoutParams p=getWindow().getAttributes();p.screenBrightness=fillBrightness();getWindow().setAttributes(p);fillOverlay.invalidate();}else setFill(true);d.dismiss();}).setNegativeButton("Cancel",null).show();}
 private boolean analysisMode(){return mode==0||(mode==4&&softwareMode())||mode==9||mode==DIRECTOR;}
 private void toggleHistogram(){histogramOn=!histogramOn;histogram.setVisibility(histogramOn&&analysisMode()?View.VISIBLE:View.GONE);if(histogramOn&&!analysisMode())Toast.makeText(this,"Histogram available in Natural, software Auto scene and Smart Auto",Toast.LENGTH_LONG).show();}
 private void chooseLook(){if(busy||binding||countdown)return;if(android.os.Build.VERSION.SDK_INT<31){Toast.makeText(this,"Live looks require Android 12; Studio filters still available",Toast.LENGTH_LONG).show();return;}if(mode==6||mode==7){Toast.makeText(this,"Use JPEG photo mode for live looks",Toast.LENGTH_SHORT).show();return;}new android.app.AlertDialog.Builder(this).setTitle("Live photo looks • separate JPEG copy").setSingleChoiceItems(LiveLooks.NAMES,liveLook,(dialog,i)->{liveLook=i;updateLook();dialog.dismiss();}).setNegativeButton("Cancel",null).show();}
 private void updateLook(){if(android.os.Build.VERSION.SDK_INT>=31&&preview!=null){preview.setRenderEffect(liveLook==0||mode==6||mode==7?null:android.graphics.RenderEffect.createColorFilterEffect(LiveLooks.filter(liveLook,lookStrength)));}if(lookButton!=null)lookButton.setText(liveLook==0||mode==6||mode==7?"Looks":LiveLooks.NAMES[liveLook]);if(lensTitle!=null)lensTitle.setText(mode==6||mode==7?"JPEG mode required":LiveLooks.NAMES[liveLook]+" • "+Math.round(lookStrength*100)+"%"+(liveLook==LiveLooks.RUNWAY_GLOW?" • face retouch on saved photo":""));for(Button b:lensButtons){boolean selected=b.getTag() instanceof Integer&&((Integer)b.getTag())==liveLook;b.setBackground(ripple(selected?GOLD:PANEL,selected?GOLD:0xff34363c,32));b.setTextColor(selected?INK:Color.WHITE);}}
 private void renderLensRail(String category){if(lensRail==null)return;lensRail.removeAllViews();lensButtons.clear();for(int i=0;i<LiveLooks.NAMES.length;i++){final int index=i;boolean favorite=getPreferences(0).getBoolean("lens_favorite_"+i,false);if(!category.equals("All")&&!(category.equals("Favorites")?favorite:LiveLooks.CATEGORY[i].equals(category)))continue;Button chip=new Button(this);chip.setAllCaps(false);chip.setTextSize(10);chip.setPadding(dp(3),0,dp(3),0);chip.setMinWidth(0);chip.setMinimumWidth(0);chip.setText((favorite?"★\n":"")+" "+LiveLooks.NAMES[i]);chip.setTag(i);chip.setContentDescription(LiveLooks.NAMES[i]+", long press to favorite");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(76),dp(62));lp.setMargins(dp(3),dp(2),dp(3),dp(2));lensRail.addView(chip,lp);lensButtons.add(chip);chip.setOnClickListener(v->{if(!busy&&!binding&&!countdown&&mode!=6&&mode!=7){liveLook=index;updateLook();}});chip.setOnLongClickListener(v->{boolean old=getPreferences(0).getBoolean("lens_favorite_"+index,false);getPreferences(0).edit().putBoolean("lens_favorite_"+index,!old).apply();renderLensRail(category);return true;});}updateLook();}
 private void saveLook(Uri uri,int look,float strength){studioWorker.execute(()->{Bitmap a=null,b=null;try{a=PhotoStudio.load(getApplicationContext(),uri,photoBudget());b=look==LiveLooks.RUNWAY_GLOW?RunwayGlow.renderPhoto(a,strength):LiveLooks.apply(a,look,strength);PhotoStudio.save(getApplicationContext(),b,"ProLens_Look_"+LiveLooks.NAMES[look].replace(' ','_'));runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Look copy saved • "+LiveLooks.NAMES[look],Toast.LENGTH_SHORT).show();});}catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Original saved; look processing unavailable",Toast.LENGTH_SHORT).show();});}finally{if(a!=null)a.recycle();if(b!=null)b.recycle();}});}
 private void openNative(){if(busy)return;try{android.content.Intent i=new android.content.Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);i.setPackage("com.sec.android.app.camera");startActivity(i);}catch(Exception e){try{startActivity(new android.content.Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));}catch(Exception ex){Toast.makeText(this,"Camera app unavailable",Toast.LENGTH_SHORT).show();}}}
 private void adjustEv(int direction){if(camera==null||busy)return;ExposureState e=camera.getCameraInfo().getExposureState();if(!e.isExposureCompensationSupported()){Toast.makeText(this,"EV unavailable in this mode",Toast.LENGTH_SHORT).show();return;}int index=Math.max(e.getExposureCompensationRange().getLower(),Math.min(e.getExposureCompensationRange().getUpper(),e.getExposureCompensationIndex()+direction));camera.getCameraControl().setExposureCompensationIndex(index);Toast.makeText(this,String.format(java.util.Locale.US,"EV %.2f",index*e.getExposureCompensationStep().doubleValue()),Toast.LENGTH_SHORT).show();reset();}
 private void bind(){if(mode==DIRECTOR&&(preview.getWidth()==0||preview.getHeight()==0)){binding=true;shutter.setEnabled(false);preview.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){@Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int orr,int ob){if(r>l&&b>t){v.removeOnLayoutChangeListener(this);if(!isDestroyed()){shutter.setEnabled(true);bind();}}}});return;}binding=true;preview.setScaleType(mode==DIRECTOR?PreviewView.ScaleType.FILL_CENTER:PreviewView.ScaleType.FIT_CENTER);manualFocusOn=false;int token=++generation;clearDirector();directorManualUntil=0;armed=mode==DIRECTOR;directorShotTaken=false;directorAbsentAt=0;directorArmAt=SystemClock.elapsedRealtime();auto.setText(armed?"AI: AUTO":"Auto: OFF");auto.setEnabled(false);if(zoomUiSource!=null){zoomUiSource.removeObservers(this);zoomUiSource=null;}updateZoomUi(null);camera=null;capture=null;if(analysis!=null)analysis.clearAnalyzer();analysis=null;provider.unbindAll();try{
 CameraSelector selector=baseSelector();if(!available(mode))mode=0;boundNative=mode>=1&&mode<=4&&nativeMode(mode);if(boundNative)selector=extensions.getExtensionEnabledCameraSelector(selector,extensionMode(mode));detectedScene="Balanced";directorOverlay.setVisibility(mode==DIRECTOR?View.VISIBLE:View.GONE);beautyState.setVisibility(View.VISIBLE);beautyState.setText(mode==DIRECTOR?"BEAUTY DIRECTOR • AUTOMATIC":modeName(mode).toUpperCase(java.util.Locale.ROOT)+" • PHOTO");if(histogram!=null){histogram.setVisibility(histogramOn&&analysisMode()?View.VISIBLE:View.GONE);histogram.update(new int[64],0,0);}
 int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();
 lensTelemetry="Waiting for capture metadata";
 Preview.Builder pb=new Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(rotation);
 if(!boundNative){try{new androidx.camera.camera2.interop.Camera2Interop.Extender<>(pb).setSessionCaptureCallback(new android.hardware.camera2.CameraCaptureSession.CaptureCallback(){
  @Override public void onCaptureCompleted(android.hardware.camera2.CameraCaptureSession session,CaptureRequest request,android.hardware.camera2.TotalCaptureResult result){
   if(token!=generation)return;
   String physical=result.get(android.hardware.camera2.CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID);
   Float focal=result.get(android.hardware.camera2.CaptureResult.LENS_FOCAL_LENGTH);
   Float reported=android.os.Build.VERSION.SDK_INT>=30?result.get(android.hardware.camera2.CaptureResult.CONTROL_ZOOM_RATIO):null;
   Integer af=result.get(android.hardware.camera2.CaptureResult.CONTROL_AF_STATE);
   lensTelemetry="Physical ID: "+(physical==null?"not reported":physical)+"\nFocal length: "+(focal==null?"not reported":focal+" mm")+"\nReported zoom: "+(reported==null?"not reported":reported+"×")+"\nAF state: "+(af==null?"not reported":af);
  }
 });}catch(Exception ignored){}}
 Preview p=pb.build();p.setSurfaceProvider(preview.getSurfaceProvider());
 ImageCapture.Builder cb=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setTargetRotation(rotation).setJpegQuality(100);
 if(mode==5)cb.setResolutionSelector(new ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY).setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE).build());else cb.setTargetAspectRatio(AspectRatio.RATIO_4_3);
 if(mode==6)cb.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW);if(mode==7)cb.setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR);capture=cb.build();
 if(analysisMode()){analysis=new ImageAnalysis.Builder().setTargetResolution(new Size(640,480)).setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();analysis.setAnalyzer(worker,f->analyze(f,token));if(mode==DIRECTOR){ViewPort viewport=preview.getViewPort();if(viewport==null)throw new IllegalStateException("Director preview not ready");UseCaseGroup group=new UseCaseGroup.Builder().setViewPort(viewport).addUseCase(p).addUseCase(capture).addUseCase(analysis).build();camera=provider.bindToLifecycle(this,selector,group);}else camera=provider.bindToLifecycle(this,selector,p,capture,analysis);auto.setEnabled(mode==0||mode==DIRECTOR);status.setText(mode==DIRECTOR?"AI Director • frame one person":mode==4||mode==9?"Smart scene • analyzing":"Tap to focus • ready to capture");}else{camera=provider.bindToLifecycle(this,selector,p,capture);status.setText(mode==1?"Hold steady for Night capture":mode==2&&softwareMode()?"HDR • hold steady for 3 exposures":mode==8?"Night portrait • hold steady for 3 frames":mode==10?"Super Night • hold steady for 6 frames":mode==11?"Studio Portrait • tap subject to focus":mode==12?"Mixed light • hold steady for 3 frames":"Tap to focus, then capture");metrics.setText(softwareMode()?"Software processing • original preserved":"Device processing • manual shutter");}
 modeButton.setText("Directors ▾");modeButton.setContentDescription("Choose Director; current "+modeName(mode));updateLook();if((mode==2&&softwareMode())||mode==8||mode==9||mode==10||mode==12)capture.setFlashMode(ImageCapture.FLASH_MODE_OFF);torchButton.setEnabled(front||camera.getCameraInfo().hasFlashUnit());torchButton.setText(front?(fillOn?"Fill ON":"Fill light"):"Light");ResolutionInfo ri=capture.getResolutionInfo();if(ri!=null){Size sz=ri.getResolution();resolution.setText(String.format(java.util.Locale.US,"Capture: %d × %d • %.1f MP",sz.getWidth(),sz.getHeight(),sz.getWidth()*(double)sz.getHeight()/1000000));}else resolution.setText("Capture size: unavailable");watchZoomUi();
 }catch(Exception e){camera=null;capture=null;watchZoomUi();resolution.setText("Capture size: unavailable");if(mode!=0){mode=0;binding=false;Toast.makeText(this,"Mode could not start; using Natural",Toast.LENGTH_LONG).show();bind();return;}status.setText("Could not start camera");}finally{binding=false;}}
 private void zoom(float ratio){if(camera==null||busy)return;if(mode==DIRECTOR)clearDirector();ZoomState z=camera.getCameraInfo().getZoomState().getValue();if(z!=null)camera.getCameraControl().setZoomRatio(Math.max(z.getMinZoomRatio(),Math.min(z.getMaxZoomRatio(),ratio)));reset();}
 private void zoomPreset(float ratio){
  zoom(ratio);if(ratio<3f||camera==null||busy||manualFocusOn)return;
  final Camera active=camera;final int token=generation;
  handler.postDelayed(()->{if(camera!=active||token!=generation||busy||binding||manualFocusOn||isDestroyed())return;
   ZoomState z=active.getCameraInfo().getZoomState().getValue();if(z==null||Math.abs(z.getZoomRatio()-ratio)>.08f)return;
   if(preview.getWidth()<1||preview.getHeight()<1)return;
   try{MeteringPoint point=preview.getMeteringPointFactory().createPoint(preview.getWidth()/2f,preview.getHeight()/2f);
    active.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(point,FocusMeteringAction.FLAG_AF).setAutoCancelDuration(3,TimeUnit.SECONDS).build());
   }catch(Exception ignored){}
  },450);
 }
 private void reset(){stable=0;readySince=0;}
 @androidx.annotation.OptIn(markerClass={androidx.camera.core.ExperimentalGetImage.class,androidx.camera.view.TransformExperimental.class})
 private void analyze(ImageProxy f,int token){long now=SystemClock.elapsedRealtime();if(now-lastAnalysis<300){f.close();return;}lastAnalysis=now;
 try{ImageProxy.PlaneProxy y=f.getPlanes()[0];ByteBuffer b=y.getBuffer().duplicate();int base=b.position(),stride=y.getRowStride(),pix=y.getPixelStride(),w=f.getWidth(),h=f.getHeight();double sum=0,edges=0,clip=0;int n=0;
 for(int j=h/4+4;j<3*h/4-4;j+=5)for(int i=w/4+4;i<3*w/4-4;i+=5){int ix=base+j*stride+i*pix,a=b.get(ix)&255;sum+=a;edges+=Math.abs((b.get(ix+2*pix)&255)-(b.get(ix-2*pix)&255))+Math.abs((b.get(ix+2*stride)&255)-(b.get(ix-2*stride)&255));if(a<12||a>245)clip++;n++;}
 int shadows=0,highlights=0,total=0;int[] bins=new int[64];double full=0;for(int j=2;j<h-2;j+=8)for(int i=2;i<w-2;i+=8){int value=b.get(base+j*stride+i*pix)&255;full+=value;total++;bins[value/4]++;if(value<45)shadows++;if(value>220)highlights++;} final int sampleCount=total;final int darkCount=bins[0]+bins[1]+bins[2],brightCount=bins[61]+bins[62]+bins[63];runOnUiThread(()->{if(token==generation&&!isDestroyed()&&histogramOn&&histogram!=null)histogram.update(bins,darkCount/(double)Math.max(1,sampleCount),brightCount/(double)Math.max(1,sampleCount));});final String scene=total==0?"Balanced":full/total<65?"Low light":shadows/(double)total>.13&&highlights/(double)total>.07?"High contrast":full/total<75?"Low light":full/total>175?"Bright":"Balanced";
 final boolean light=n>0&&sum/n>42&&sum/n<235&&clip/n<.44,detail=n>0&&edges/n>6;android.media.Image media=f.getImage();if(media==null){f.close();return;}int rot=f.getImageInfo().getRotationDegrees(),rw=(rot==90||rot==270)?h:w,rh=(rot==90||rot==270)?w:h;
 androidx.camera.view.transform.OutputTransform aligned=null;
 if(mode==DIRECTOR){try{androidx.camera.view.transform.ImageProxyTransformFactory factory=new androidx.camera.view.transform.ImageProxyTransformFactory();factory.setUsingRotationDegrees(true);aligned=factory.getOutputTransform(f);}catch(Exception ignored){}}
 final androidx.camera.view.transform.OutputTransform directorSource=aligned;
 detector.process(InputImage.fromMediaImage(media,rot)).addOnSuccessListener(ContextCompat.getMainExecutor(this),faces->{if(token!=generation||isDestroyed()||!getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return;
 Face face=faces.size()==1?faces.get(0):null;if(mode==DIRECTOR){updateDirector(face,directorSource,rw,rh,light,detail,token,now);return;}if(mode==4||mode==9){detectedScene=scene.equals("Balanced")&&!faces.isEmpty()?"Portrait":scene;metrics.setText("Auto scene: "+detectedScene+" • software");if(!busy&&!countdown)status.setText("Scene: "+detectedScene+" • ready");return;}boolean centered=false,eyes=true;if(face!=null){Rect r=face.getBoundingBox();centered=Math.abs(r.exactCenterX()-rw/2f)<rw*.29f&&Math.abs(r.exactCenterY()-rh/2f)<rh*.32f&&r.width()>rw*.10f&&r.width()<rw*.88f&&Math.abs(face.getHeadEulerAngleY())<30;Float l=face.getLeftEyeOpenProbability(),rr=face.getRightEyeOpenProbability();eyes=AutoCaptureTiming.eyesAvailable(l,rr);}
 metrics.setText("Lighting: "+(light?"Good":"Adjust")+" | Detail: "+(detail?"Good":"Low")+" | Framing: "+(face==null?"—":centered?"Good":"Adjust"));boolean ready=face!=null&&centered&&eyes&&light;if(ready){if(stable++==0)readySince=SystemClock.elapsedRealtime();}else reset();
 if(!busy&&!countdown){status.setTextColor(ready?Color.rgb(119,224,171):Color.WHITE);status.setText(face==null?(armed?"Frame one face for auto capture":"Tap to focus • ready to capture"):!light?"Find softer even light":!centered?"Center face and look at camera":!eyes?"Keep eyes open":!detail?"Hold steady • preparing shot":"Ready • natural portrait");if(armed&&ready&&stable>=3&&SystemClock.elapsedRealtime()-readySince>=(detail?850:1500))shoot();}
 }).addOnFailureListener(ContextCompat.getMainExecutor(this),e->{if(token==generation&&!isDestroyed()){reset();status.setText("Analysis unavailable; manual capture works");}}).addOnCompleteListener(Runnable::run,t->f.close());
 }catch(Exception e){f.close();runOnUiThread(()->{if(token==generation&&!isDestroyed()){reset();status.setText("Analysis unavailable");}});}}
 @androidx.annotation.OptIn(markerClass=androidx.camera.view.TransformExperimental.class)
 private android.graphics.RectF mapDirectorFace(Rect raw,androidx.camera.view.transform.OutputTransform source,int rw,int rh){
  int width=preview.getWidth(),height=preview.getHeight();if(width<1||height<1||rw<1||rh<1)return null;
  if(source!=null){try{
   androidx.camera.view.transform.OutputTransform target=preview.getOutputTransform();
   if(target!=null){android.graphics.RectF mapped=new android.graphics.RectF(raw);new androidx.camera.view.transform.CoordinateTransform(source,target).mapRect(mapped);
    if(Float.isFinite(mapped.centerX())&&Float.isFinite(mapped.centerY())&&mapped.width()>1&&mapped.height()>1&&mapped.centerX()>=0&&mapped.centerX()<=width&&mapped.centerY()>=0&&mapped.centerY()<=height)return mapped;
   }
  }catch(Exception ignored){}}
  // Preview is FILL_CENTER; this fallback keeps auto capture usable during transform initialization.
  float scale=Math.max(width/(float)rw,height/(float)rh),dx=(width-rw*scale)*.5f,dy=(height-rh*scale)*.5f;
  android.graphics.RectF box=new android.graphics.RectF(raw.left*scale+dx,raw.top*scale+dy,raw.right*scale+dx,raw.bottom*scale+dy);
  if(front){float l=width-box.right,r=width-box.left;box.left=l;box.right=r;}
  return box;
 }
 private void updateDirector(Face face,androidx.camera.view.transform.OutputTransform source,int rw,int rh,boolean light,boolean detail,int token,long frameAt){
  if(busy||binding||countdown||camera==null)return;
  long now=SystemClock.elapsedRealtime();
  if(now-frameAt>3000){clearDirector();status.setText("AI analyzing • hold steady");return;}
  if(face==null){clearDirector();metrics.setText("AI Director • one person required");status.setText(directorShotTaken?"Photo saved • tap AI to take another":armed?"Step into the guide":"AI paused • shutter available");return;}
  if(directorLastFrameAt>0&&now-directorLastFrameAt>2800)reset();directorLastFrameAt=now;
  Rect raw=face.getBoundingBox();
  android.graphics.RectF box=mapDirectorFace(raw,source,rw,rh);
  if(box==null){clearDirector();status.setText("AI Director • aligning preview");return;}
  float x=box.centerX(),y=box.top+box.height()*.40f;
  if(x<0||x>preview.getWidth()||y<0||y>preview.getHeight()||box.width()<1){clearDirector();status.setText("Move into the frame");return;}
  directorBox=box;
  boolean size=raw.width()>rw*.10f&&raw.width()<rw*.88f;
  boolean framed=raw.left>=0&&raw.right<=rw&&raw.top>=0&&raw.bottom<=rh&&Math.abs(raw.exactCenterX()-rw/2f)<rw*.30f&&Math.abs(raw.exactCenterY()-rh/2f)<rh*.34f;
  boolean pose=Math.abs(face.getHeadEulerAngleY())<30&&Math.abs(face.getHeadEulerAngleZ())<25;
  Float left=face.getLeftEyeOpenProbability(),right=face.getRightEyeOpenProbability();
  boolean eyes=AutoCaptureTiming.eyesAvailable(left,right);
  float tolerance=Math.max(dp(18),box.width()*.17f);
  boolean moved=directorFocusX<0||Math.abs(x-directorFocusX)>tolerance||Math.abs(y-directorFocusY)>tolerance||Math.abs(box.width()-directorFocusWidth)>Math.max(dp(14),directorFocusWidth*.22f);
  if(moved){
   // Restart only on actual subject motion, not on a failed autofocus result.
   directorRequest++;directorFocused=false;directorFocusPending=false;directorFocusAt=0;directorLockedAt=0;
   directorFocusX=x;directorFocusY=y;directorFocusWidth=box.width();reset();
  }
  boolean autoAllowed=armed&&!manualFocusOn&&now>=directorManualUntil;
  if(autoAllowed&&framed&&size&&directorFocusAt==0){
   final Camera active=camera;final int request=++directorRequest;directorFocusAt=now;directorFocusPending=true;directorFocused=false;
   try{MeteringPoint point=preview.getMeteringPointFactory().createPoint(x,y,.18f);
    FocusMeteringAction action=new FocusMeteringAction.Builder(point,FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE).setAutoCancelDuration(5,TimeUnit.SECONDS).build();
    if(!active.getCameraInfo().isFocusMeteringSupported(action)){directorFocusPending=false;}else{
     var future=active.getCameraControl().startFocusAndMetering(action);
     future.addListener(()->{if(request!=directorRequest||token!=generation||camera!=active||mode!=DIRECTOR||isDestroyed())return;directorFocusPending=false;try{directorFocused=future.get().isFocusSuccessful();directorLockedAt=SystemClock.elapsedRealtime();}catch(Exception e){directorFocused=false;}},ContextCompat.getMainExecutor(this));
    }
   }catch(Exception e){directorFocusPending=false;}
  }
  long focusAge=directorFocusAt==0?0:Math.max(0,now-directorFocusAt);
  boolean focusSettled=directorFocusAt>0&&AutoCaptureTiming.focusSettled(directorFocused,directorFocusPending,focusAge);
  if(directorFocusPending&&focusAge>=1200){directorFocusPending=false;directorRequest++;}
  // Face size, pose, framing, exposure and stability remain required. Focus/sharpness
  // confirmation affects the hold time, but is not an indefinite shutter interlock.
  boolean ready=autoAllowed&&!moved&&framed&&size&&pose&&eyes&&light&&focusSettled;
  directorReady=ready;directorOverlay.invalidate();
  metrics.setText("Focus: "+(directorFocused?"Locked":focusSettled?"Camera auto":directorFocusPending?"Working":"Waiting")+" | Light: "+(light?"Good":"Adjust")+" | Frame: "+(framed&&size?"Good":"Adjust"));
  String movement=x<preview.getWidth()*.36f?"Move toward the right of the screen":x>preview.getWidth()*.64f?"Move toward the left of the screen":box.centerY()<preview.getHeight()*.27f?"Lower your face into the guide":box.centerY()>preview.getHeight()*.61f?"Raise your face into the guide":"Move your face inside the guide";
  String guidance=manualFocusOn?"Manual focus enabled":now<directorManualUntil?"Tap focus • auto resumes shortly":!size?(raw.width()<=rw*.10f?"Move closer":"Step back"):!framed?movement:!pose?"Face the lens and straighten your head":!eyes?"Look at the lens with eyes open":!light?"Find softer, even light":!focusSettled?"AI focusing on face":moved?"Hold steady":"AI ready • hold still";
  if(directorShotTaken&&!armed)guidance="Shot complete • tap AI for another";else if(!armed)guidance="AI paused • shutter available";
  status.setTextColor(ready?0xff77e0ab:Color.WHITE);status.setText(guidance);
  if(ready){if(stable++==0)readySince=now;}else reset();
  Float smile=face.getSmilingProbability();boolean happy=smile!=null&&smile>.65f;
  long hold=AutoCaptureTiming.holdMs(directorFocused,detail,happy);
  directorCountdown=ready?(int)Math.max(1,Math.ceil((hold-(now-readySince))/1000.0)):0;directorOverlay.invalidate();
  if(AutoCaptureTiming.shouldCapture(armed,ready,stable,now-directorArmAt,now-readySince,hold)){directorCountdown=0;shoot();}
 }
 private void shoot(){if(capture==null||busy||binding||countdown)return;busy=true;armed=false;reset();if(mode==DIRECTOR){directorShotTaken=true;directorCountdown=0;directorOverlay.invalidate();auto.setText("AI: AGAIN");}else auto.setText("Auto: OFF");shutter.setEnabled(false);flip.setEnabled(false);modeButton.setEnabled(false);status.setText("Capturing");
 ContentValues v=new ContentValues();final boolean raw=mode==6;final boolean capturedBeauty=mode==DIRECTOR;final int capturedLook=mode==6||mode==7?0:liveLook;final float capturedLookStrength=lookStrength;final String sceneAtCapture=mode==8||mode==10?"Low light":detectedScene;final boolean smart=mode==9,swHdr=(mode==2&&softwareMode())||(smart&&"High contrast".equals(sceneAtCapture)),nightPortrait=mode==8||mode==10||mode==12||(smart&&"Low light".equals(sceneAtCapture)),swAuto=(mode==4&&softwareMode())||smart,studioPortrait=mode==11;final int frames=mode==10?6:3,blur=blurLevel;final boolean mixed=mode==12;final String captureLabel=modeName(mode).replace(' ','_');final String capturePath=swHdr||nightPortrait||studioPortrait||swAuto||capturedBeauty?"_BASE":boundNative?"_DEVICE":"";v.put(MediaStore.Images.Media.DISPLAY_NAME,"ProLens_"+captureLabel+capturePath+"_"+System.currentTimeMillis()+(raw?".dng":".jpg"));v.put(MediaStore.Images.Media.MIME_TYPE,raw?"image/x-adobe-dng":"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/ProLensAI");
 ImageCapture.OutputFileOptions out=new ImageCapture.OutputFileOptions.Builder(getContentResolver(),MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v).build();capture.takePicture(out,ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){public void onImageSaved(ImageCapture.OutputFileResults r){if(!raw)lastPhoto=r.getSavedUri();if(capturedLook>0&&lastPhoto!=null)saveLook(lastPhoto,capturedLook,capturedLookStrength);if(capturedBeauty&&lastPhoto!=null){processBeauty(lastPhoto);return;}if(swHdr&&lastPhoto!=null){startHdr(lastPhoto);return;}if(nightPortrait&&lastPhoto!=null){startNight(lastPhoto,frames,mixed);return;}if(studioPortrait&&lastPhoto!=null)processPortrait(lastPhoto,blur);else if(swAuto&&lastPhoto!=null)processScene(lastPhoto,sceneAtCapture);finishCapture(raw?"RAW DNG saved":"Saved to Gallery");Toast.makeText(MainActivity.this,"Original photo saved",Toast.LENGTH_SHORT).show();if(!raw&&!swAuto&&!nightPortrait&&!studioPortrait&&mode!=7&&autoEnhance&&lastPhoto!=null)enhanceCopy(lastPhoto);if(!raw&&autoStudio&&lastPhoto!=null&&!isFinishing()&&!isDestroyed()&&getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))openStudio(lastPhoto);}public void onError(ImageCaptureException e){if(capturedBeauty){directorShotTaken=false;auto.setText("AI: RETRY");}finishCapture("Capture failed • tap shutter or AI to retry");}});}
 // On-device face landmarks guide restrained retouching. Never reshape features or change complexion.
 private void processBeauty(Uri original){
  status.setText("Original saved • AI beauty processing");beautyState.setText("AI BEAUTY • PROCESSING PORTRAIT");
  studioWorker.execute(()->{Bitmap src=null,small=null,out=null;FaceDetector fd=null;Uri result=null;String message="Original saved • beauty unavailable";
   try{
    src=PhotoStudio.load(getApplicationContext(),original,photoBudget());
    int w=src.getWidth(),h=src.getHeight();double scale=Math.min(1,1200.0/Math.max(w,h));
    small=Bitmap.createScaledBitmap(src,Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),true);
    fd=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL).build());
    java.util.List<Face> faces=com.google.android.gms.tasks.Tasks.await(fd.process(InputImage.fromBitmap(small,0)),6,TimeUnit.SECONDS);
    if(faces.size()!=1){message="Original saved • beauty requires one clear face";}
    else{
     Face face=faces.get(0);FaceLandmark le=face.getLandmark(FaceLandmark.LEFT_EYE),re=face.getLandmark(FaceLandmark.RIGHT_EYE),nose=face.getLandmark(FaceLandmark.NOSE_BASE),mouth=face.getLandmark(FaceLandmark.MOUTH_BOTTOM);
     Rect r=face.getBoundingBox();double sx=w/(double)small.getWidth(),sy=h/(double)small.getHeight();
     if(r.width()<45||Math.abs(face.getHeadEulerAngleY())>38||Math.abs(face.getHeadEulerAngleZ())>25){message="Original saved • facial landmarks uncertain";}
     else{
      double cx=r.exactCenterX()*sx,cy=r.exactCenterY()*sy,rx=r.width()*sx*.45,ry=r.height()*sy*.48;
      boolean fullLandmarks=le!=null&&re!=null&&nose!=null&&mouth!=null;double confidence=fullLandmarks?1.0:.55;android.graphics.PointF[] points={le!=null?le.getPosition():new android.graphics.PointF(r.left+r.width()*.32f,r.top+r.height()*.38f),re!=null?re.getPosition():new android.graphics.PointF(r.left+r.width()*.68f,r.top+r.height()*.38f),nose!=null?nose.getPosition():new android.graphics.PointF(r.exactCenterX(),r.top+r.height()*.58f),mouth!=null?mouth.getPosition():new android.graphics.PointF(r.exactCenterX(),r.top+r.height()*.78f)};
      double[] px=new double[4],py=new double[4];for(int i=0;i<4;i++){px[i]=points[i].x*sx;py[i]=points[i].y*sy;}
      out=src.copy(Bitmap.Config.ARGB_8888,true);if(out==null)throw new IllegalStateException("No output bitmap");
      int x0=Math.max(0,(int)Math.floor(cx-rx)),x1=Math.min(w,(int)Math.ceil(cx+rx)),y0=Math.max(0,(int)Math.floor(cy-ry)),y1=Math.min(h,(int)Math.ceil(cy+ry));
      int width=x1-x0,height=y1-y0;if(width<1||height<1)throw new IllegalStateException("Empty face");
      int radius=Math.max(2,Math.min(12,(int)(rx/42))),wide=Math.max(radius+1,Math.min(32,(int)(rx/14)));int[] row=new int[width],prev=new int[width],next=new int[width],upper=new int[width],lower=new int[width],edited=new int[width];int changed=0;
      // Estimate local skin chroma from both cheeks, without classifying age or complexion.
      double cr=0,cb=0,faceLum=0;int samples=0;for(int side=-1;side<=1;side+=2)for(int iy=-2;iy<=2;iy++)for(int ix=-2;ix<=2;ix++){int xx=(int)(cx+side*rx*.48+ix*rx*.045),yy=(int)(cy+ry*.13+iy*ry*.045);if(xx<0||xx>=w||yy<0||yy>=h)continue;int p=src.getPixel(xx,yy);cr+=Color.red(p)-Color.green(p);cb+=Color.blue(p)-Color.green(p);faceLum+=PhotoStudio.lum(p);samples++;}if(samples>0){cr/=samples;cb/=samples;faceLum/=samples;}double faceFill=Math.min(.19,Math.max(0,(110-faceLum)/400));
      for(int y=y0;y<y1;y++){
       src.getPixels(row,0,width,x0,y,width,1);src.getPixels(prev,0,width,x0,Math.max(0,y-radius),width,1);src.getPixels(next,0,width,x0,Math.min(h-1,y+radius),width,1);
       src.getPixels(upper,0,width,x0,Math.max(0,y-wide),width,1);src.getPixels(lower,0,width,x0,Math.min(h-1,y+wide),width,1);System.arraycopy(row,0,edited,0,width);
       for(int j=0;j<width;j++){
        int x=x0+j;double dx=(x-cx)/rx,dy=(y-cy)/ry,q=dx*dx+dy*dy;if(q>=1||dy<-.77||dy>.82)continue;
        double mask=beautyClamp((1-q)/.46)*beautyClamp((dy+.77)/.23)*beautyClamp((.82-dy)/.24);
        for(int i=0;i<4;i++){double ex=(x-px[i])/(rx*(i==3?.55:i==2?.30:.38)),ey=(y-py[i])/(ry*(i==3?.24:i==2?.28:.25));mask*=beautyClamp((ex*ex+ey*ey-.65)/.70);}
        if(mask<.02)continue;
        int p=row[j],red=Color.red(p),green=Color.green(p),blue=Color.blue(p);double l=PhotoStudio.lum(p);
        double visible=beautyClamp((l-8)/26)*beautyClamp((242-l)/42);double skin=samples==0?0:beautyClamp(1-(Math.abs(red-green-cr)+Math.abs(blue-green-cb))/75);mask*=skin*confidence;if(mask<.02)continue;
        // Reject strong edges and chroma outliers; smooth small texture variations only.
        double sum=l,weights=1,maxEdge=0;
        for(int k=0;k<4;k++){int n=k==0?row[Math.max(0,j-radius)]:k==1?row[Math.min(width-1,j+radius)]:k==2?prev[j]:next[j];double nl=PhotoStudio.lum(n),d=Math.abs(nl-l);maxEdge=Math.max(maxEdge,d);double chroma=Math.abs((Color.red(n)-Color.green(n))-(red-green))+Math.abs((Color.blue(n)-Color.green(n))-(blue-green));double a=beautyClamp(1-d/38)*beautyClamp(1-chroma/45);sum+=nl*a;weights+=a;}
        double strength=.72+.16*beautyClamp((maxEdge-3)/18);
        double smooth=(sum/weights-l)*strength*mask*visible*beautyClamp(1-maxEdge/55);
        // Lift narrow dark valleys only when both sides are brighter.
        double a=PhotoStudio.lum(upper[j]),b=PhotoStudio.lum(lower[j]),d=PhotoStudio.lum(row[Math.max(0,j-wide)]),e=PhotoStudio.lum(row[Math.min(width-1,j+wide)]);
        double valley=Math.max(0,Math.max(Math.min(a,b)-l,Math.min(d,e)-l));
        double wrinkle=Math.min(16.0,valley*.62)*beautyClamp((valley-2)/5)*beautyClamp((48-valley)/18)*mask*visible*beautyClamp(1-maxEdge/60);
        // Gentle under-eye shadow balancing, excluding the eyes through the landmark mask.
        double under=0;for(int i=0;i<2;i++){double ux=(x-px[i])/(rx*.33),uy=(y-py[i]-ry*.29)/(ry*.19);under=Math.max(under,beautyClamp(1-ux*ux-uy*uy));}
        double shadow=Math.min(9,Math.max(0,(a+b+d+e)*.25-l)*.38)*under*mask*visible;
        smooth+=wrinkle+shadow;
        // Mild local green spill relief, not a target skin color or global whitening.
        double spill=Math.min(42,Math.max(0,green-Math.max(red,blue)-3)*.85)*mask*visible;double gain=1+faceFill*mask*visible;
        int rr=PhotoStudio.clamp((red+smooth+spill*.52)*gain),gg=PhotoStudio.clamp((green+smooth-spill*.42)*gain),bb=PhotoStudio.clamp((blue+smooth+spill*.38)*gain);
        int v=Color.rgb(rr,gg,bb);edited[j]=v;if(v!=p)changed++;
       }
       out.setPixels(edited,0,width,x0,y,width,1);
      }
      if(changed>0){result=PhotoStudio.save(getApplicationContext(),out,"ProLens_AI_Beauty_Auto");message="AI beauty • enhanced copy saved";}else message="Original saved • no retouch needed";
     }
    }
   }catch(Exception|OutOfMemoryError e){message="Original saved • beauty processing unavailable";}
   finally{if(fd!=null)fd.close();if(small!=null&&small!=src)small.recycle();if(src!=null)src.recycle();if(out!=null)out.recycle();}
   final Uri ready=result;final String msg=message;
   runOnUiThread(()->{if(isDestroyed())return;if(ready!=null&&original.equals(lastPhoto)){lastPhoto=ready;beautyOriginal=original;beautyResult=ready;resultCaption="ON-DEVICE BEAUTY";}beautyState.setText(ready!=null?"AI BEAUTY • ENHANCED PHOTO SAVED":"AI BEAUTY • ORIGINAL KEPT");finishCapture(msg);Toast.makeText(this,msg,Toast.LENGTH_LONG).show();if(ready!=null&&getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)&&!isFinishing())showBeautyReview(original,ready);});
  });
 }
 private void showBeautyReview(Uri original,Uri enhanced){
  if(isDestroyed()||isFinishing()||busy)return;armed=false;clearDirector();
  android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setBackgroundColor(INK);panel.setPadding(dp(16),dp(12),dp(16),dp(12));
  LinearLayout header=controlRow(panel);TextView title=hubText("PROLENS AI  /  STUDIO",12,GOLD,true);title.setLetterSpacing(.08f);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button done=button(header,"Done");done.setLayoutParams(new LinearLayout.LayoutParams(dp(70),dp(44)));done.setOnClickListener(v->dialog.dismiss());
  TextView masterpiece=hubText("Your masterpiece",24,Color.WHITE,true);masterpiece.setPadding(dp(8),dp(10),dp(8),dp(4));panel.addView(masterpiece);
  final String caption=enhanced.equals(beautyResult)&&!resultCaption.isEmpty()?resultCaption:"AI ENHANCED";TextView label=text(caption+" • original preserved",12);label.setTextColor(GOLD);label.setMaxLines(2);panel.addView(label);
  FrameLayout canvas=new FrameLayout(this);canvas.setBackground(surface(Color.BLACK,0xff34363c,18));canvas.setClipToOutline(true);LinearLayout.LayoutParams canvasLp=new LinearLayout.LayoutParams(-1,0,1);canvasLp.setMargins(dp(4),dp(8),dp(4),dp(8));panel.addView(canvas,canvasLp);
  ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);canvas.addView(image,new FrameLayout.LayoutParams(-1,-1));TextView loading=text("Loading your portrait…",14);FrameLayout.LayoutParams loadingLp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);canvas.addView(loading,loadingLp);
  LinearLayout actions=controlRow(panel);Button before=button(actions,"Original"),after=button(actions,"AI Enhanced");before.setEnabled(false);after.setEnabled(false);after.setBackground(ripple(0xff30281b,GOLD,18));after.setTextColor(GOLD);
  LinearLayout more=controlRow(panel);Button share=button(more,"Share photo"),studio=button(more,"Edit"),style=button(more,"More styles");share.setBackground(ripple(GOLD,0,14));share.setTextColor(INK);share.setContentDescription("Share the saved enhanced photograph");TextView saved=hubText("Original retained  •  Enhanced copy saved",11,MUTED,false);saved.setGravity(Gravity.CENTER);panel.addView(saved);
  Bitmap[] thumbs=new Bitmap[2];boolean[] active={true};dialog.setOnDismissListener(d->{active[0]=false;image.setImageDrawable(null);for(Bitmap bit:thumbs)if(bit!=null)bit.recycle();});StudioSafeArea.show(dialog,panel,INK);
  before.setOnClickListener(v->{image.setImageBitmap(thumbs[0]);label.setText("ORIGINAL • source photograph");before.setBackground(ripple(0xff30281b,GOLD,18));before.setTextColor(GOLD);after.setBackground(ripple(PANEL,0xff34363c,18));after.setTextColor(Color.WHITE);});after.setOnClickListener(v->{image.setImageBitmap(thumbs[1]);label.setText(caption+" • ready to share");after.setBackground(ripple(0xff30281b,GOLD,18));after.setTextColor(GOLD);before.setBackground(ripple(PANEL,0xff34363c,18));before.setTextColor(Color.WHITE);});
  share.setOnClickListener(v->new SocialExport(this,studioWorker,enhanced).open());studio.setOnClickListener(v->{dialog.dismiss();openStudio(enhanced);});style.setOnClickListener(v->{dialog.dismiss();showStyles(original);});
  studioWorker.execute(()->{Bitmap a=null,b=null;try{a=PhotoStudio.load(getApplicationContext(),original,2000000);b=PhotoStudio.load(getApplicationContext(),enhanced,2000000);final Bitmap aa=a,bb=b;a=null;b=null;runOnUiThread(()->{if(!active[0]){aa.recycle();bb.recycle();return;}thumbs[0]=aa;thumbs[1]=bb;image.setImageBitmap(bb);loading.setVisibility(View.GONE);before.setEnabled(true);after.setEnabled(true);});}catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(active[0]){loading.setText("Preview unavailable");label.setText("Enhanced photo saved • preview unavailable");}});}finally{if(a!=null)a.recycle();if(b!=null)b.recycle();}});
 }
 private static double beautyClamp(double v){return Math.max(0,Math.min(1,v));}
 // Prefer the finished result in Photos, but never replace a newer capture.
 private void showProcessed(Uri original,Uri processed,String msg){runOnUiThread(()->{if(isDestroyed())return;if(original.equals(lastPhoto)){lastPhoto=processed;refreshGalleryThumbnail();if(!busy)status.setText(msg);}Toast.makeText(this,msg,Toast.LENGTH_LONG).show();});}
 private void startNight(Uri original,int frames,boolean mixed){
  final java.io.File[] files=new java.io.File[frames-1];
  try{for(int i=0;i<files.length;i++)files[i]=java.io.File.createTempFile("night-"+i+"-",".jpg",getCacheDir());}
  catch(Exception e){for(java.io.File f:files)if(f!=null)f.delete();finishCapture("Original saved");processScene(original,mixed?"Mixed light":"Low light");return;}
  status.setText("Night • hold steady");captureNightFrame(capture,original,files,0,mixed);
 }
 private void captureNightFrame(ImageCapture active,Uri original,java.io.File[] files,int index,boolean mixed){
  if(isDestroyed()||capture!=active){for(java.io.File f:files)f.delete();return;}
  if(index>=files.length){finishNight(original,files,index,mixed);return;}
  status.setText("Night • frame "+(index+2)+" of "+(files.length+1));
  try{active.takePicture(new ImageCapture.OutputFileOptions.Builder(files[index]).build(),ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){
    public void onImageSaved(ImageCapture.OutputFileResults r){captureNightFrame(active,original,files,index+1,mixed);}
    public void onError(ImageCaptureException e){finishNight(original,files,index,mixed);}
   });}catch(Exception e){finishNight(original,files,index,mixed);}
 }
 private void finishNight(Uri original,java.io.File[] files,int count,boolean mixed){
  if(isDestroyed()){for(java.io.File f:files)f.delete();return;}
  finishCapture("Original saved • processing night");
  studioWorker.execute(()->{Bitmap a=null,b=null,c=null,stack=null,out=null;
   try{int budget=photoBudget();a=PhotoStudio.load(getApplicationContext(),original,budget);
    NightStack.Accumulator acc=new NightStack.Accumulator(a);stack=acc.image;for(int i=0;i<count;i++){Bitmap frame=null;try{frame=PhotoStudio.load(getApplicationContext(),Uri.fromFile(files[i]),budget);acc.add(frame);}catch(Exception|OutOfMemoryError ignored){}finally{if(frame!=null)frame.recycle();}}NightStack.Result r=new NightStack.Result(stack,acc.frames);
    Bitmap source=stack==null?a:stack;boolean hazeFixed=mixed&&ClarityProcessor.applyInPlace(source,false);out=PortraitProcessor.enhance(source,mixed?"Mixed light":"Low light");
    Uri processed=PhotoStudio.save(getApplicationContext(),out,mixed?"ProLens_MixedLight_"+r.frames+"F":r.frames>1?"ProLens_NightStack_"+r.frames+"F":"ProLens_NightSingle");
    final String msg=(r.frames>1?r.frames+" aligned night frames combined":"Single-frame night copy • motion or capture limit")+(hazeFixed?" • clarity corrected":"");
    showProcessed(original,processed,msg);
   }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed()){if(!busy)status.setText("Original saved • night processing failed");Toast.makeText(this,"Original saved; night processing failed",Toast.LENGTH_LONG).show();}});}
   finally{if(a!=null)a.recycle();if(b!=null)b.recycle();if(c!=null)c.recycle();if(stack!=null)stack.recycle();if(out!=null)out.recycle();for(java.io.File f:files)f.delete();}
  });
 }
 private void processPortrait(Uri uri,int blur){
  studioWorker.execute(()->{Bitmap a=null,b=null,c=null;try{a=PhotoStudio.load(getApplicationContext(),uri,photoBudget());b=PortraitProcessor.enhance(a,"Portrait");a.recycle();a=null;c=BackgroundBlur.apply(b,blur);Uri processed=PhotoStudio.save(getApplicationContext(),c==null?b:c,c==null?"ProLens_PortraitNatural":"ProLens_PortraitBlur");showProcessed(uri,processed,c!=null?"Studio portrait blur saved":"Portrait saved • no confident subject mask");}catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Original saved; portrait processing unavailable",Toast.LENGTH_LONG).show();});}finally{if(a!=null)a.recycle();if(b!=null)b.recycle();if(c!=null)c.recycle();}});
 }
 private void processScene(Uri uri,String scene){
  studioWorker.execute(()->{Bitmap src=null,out=null;try{int budget=photoBudget();src=PhotoStudio.load(getApplicationContext(),uri,budget);
    if("Mixed light".equals(scene)){Bitmap mutable=src.copy(Bitmap.Config.ARGB_8888,true);if(mutable!=null){src.recycle();src=mutable;ClarityProcessor.applyInPlace(src,false);}}out=PortraitProcessor.enhance(src,scene);Uri processed=PhotoStudio.save(getApplicationContext(),out,"ProLens_"+("Low light".equals(scene)?"NightSingle":"High contrast".equals(scene)?"HDR_ToneMapped":"Scene"));
    showProcessed(uri,processed,"High contrast".equals(scene)?"Single-frame tone map saved • bracket unavailable":"Scene copy saved • "+scene);
  }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Original saved; scene processing unavailable",Toast.LENGTH_SHORT).show();});}
  finally{if(src!=null)src.recycle();if(out!=null)out.recycle();}});
 }
 private int photoBudget(){return (int)Math.min(12000000,Math.max(1000000,Runtime.getRuntime().maxMemory()/40));}
 private void startHdr(Uri original){
  if(camera==null||capture==null){finishCapture("Original saved");processScene(original,"High contrast");return;}
  ExposureState e=camera.getCameraInfo().getExposureState();double step=e.getExposureCompensationStep().doubleValue();int base=e.getExposureCompensationIndex();
  if(!e.isExposureCompensationSupported()||step<=0){finishCapture("Original saved • tone mapped copy");processScene(original,"High contrast");return;}
  int delta=Math.max(1,(int)Math.round(1.0/step));int low=Math.max(e.getExposureCompensationRange().getLower(),base-delta),high=Math.min(e.getExposureCompensationRange().getUpper(),base+Math.max(1,(int)Math.round((2.0/3.0)/step)));
  if(low>=base||high<=base){finishCapture("Original saved • tone mapped copy");processScene(original,"High contrast");return;}
  final java.io.File[] files=new java.io.File[2];
  try{files[0]=java.io.File.createTempFile("hdr-dark-",".jpg",getCacheDir());files[1]=java.io.File.createTempFile("hdr-light-",".jpg",getCacheDir());}
  catch(Exception ex){for(java.io.File f:files)if(f!=null)f.delete();finishCapture("Original saved");processScene(original,"High contrast");return;}
  Camera active=camera;ImageCapture shot=capture;status.setText("HDR • hold steady");
  captureBracket(active,shot,low,files[0],()->captureBracket(active,shot,high,files[1],()->completeHdr(active,base,original,files,true,(low-base)*step,(high-base)*step),()->completeHdr(active,base,original,files,true,(low-base)*step,(high-base)*step)),()->completeHdr(active,base,original,files,false,0,0));
 }
 private void captureBracket(Camera active,ImageCapture shot,int ev,java.io.File file,Runnable ok,Runnable failed){
  if(isDestroyed()||camera!=active){failed.run();return;}
  try{var future=active.getCameraControl().setExposureCompensationIndex(ev);
   future.addListener(()->{try{future.get();if(isDestroyed()||camera!=active){failed.run();return;}
    shot.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){
      public void onImageSaved(ImageCapture.OutputFileResults r){ok.run();}public void onError(ImageCaptureException e){failed.run();}
    });
   }catch(Exception e){failed.run();}},ContextCompat.getMainExecutor(this));
  }catch(Exception e){failed.run();}
 }
 private void completeHdr(Camera active,int base,Uri original,java.io.File[] files,boolean usable,double lowEv,double highEv){
  try{active.getCameraControl().setExposureCompensationIndex(base);}catch(Exception ignored){}
  if(!isDestroyed())finishCapture("Original saved • processing HDR");
  if(isDestroyed()){for(java.io.File f:files)f.delete();return;}
  studioWorker.execute(()->{Bitmap a=null,b=null,c=null,out=null;int hdrFrames=1;boolean merged=false;
   try{int budget=photoBudget();a=PhotoStudio.load(getApplicationContext(),original,budget);
    if(usable){try{b=PhotoStudio.load(getApplicationContext(),Uri.fromFile(files[0]),budget);if(files[1].length()>0){try{c=PhotoStudio.load(getApplicationContext(),Uri.fromFile(files[1]),budget);}catch(Exception ignored){}}SceneProcessor.HdrResult result=SceneProcessor.mergeDetailed(a,b,c,lowEv,highEv);out=result.image;hdrFrames=result.frames;merged=out!=null;}catch(Exception|OutOfMemoryError ignored){}}
    if(b!=null){b.recycle();b=null;}if(c!=null){c.recycle();c=null;}
    if(out==null)out=SceneProcessor.adaptive(a,"High contrast");Bitmap corrected=PortraitProcessor.enhance(out,"High contrast");out.recycle();out=corrected;Uri processed=PhotoStudio.save(getApplicationContext(),out,merged?"ProLens_HDR_"+hdrFrames+"F":"ProLens_HDR_ToneMapped");
    showProcessed(original,processed,merged?hdrFrames+"-exposure HDR copy saved":"Single-frame HDR tone map • bracket rejected");
   }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Original saved; HDR processing failed",Toast.LENGTH_SHORT).show();});}
   finally{if(a!=null)a.recycle();if(b!=null)b.recycle();if(c!=null)c.recycle();if(out!=null)out.recycle();for(java.io.File f:files)f.delete();}
  });
 }
 private void chooseTimer(){if(busy||binding||countdown)return;String[] options={"Off","3 seconds","5 seconds","10 seconds"};int[] times={0,3,5,10};new android.app.AlertDialog.Builder(this).setTitle("Self timer").setItems(options,(d,i)->{timerSeconds=times[i];Toast.makeText(this,options[i],Toast.LENGTH_SHORT).show();}).show();}
 private void timedShot(){if(busy||binding||countdown||capture==null)return;if(timerSeconds==0){shoot();return;}countdown=true;armed=false;auto.setText("Auto: OFF");tick(timerSeconds);}
 private void tick(int n){if(!countdown)return;if(n==0){countdown=false;shoot();return;}status.setText("Capture in "+n);handler.postDelayed(()->tick(n-1),1000);}
 private void enhanceCopy(Uri uri){
  studioWorker.execute(()->{Bitmap src=null,out=null;try{
    int budget=(int)Math.min(24000000,Math.max(1000000,Runtime.getRuntime().maxMemory()/24));
    src=PhotoStudio.load(getApplicationContext(),uri,budget);
    out=PortraitProcessor.enhance(src,"Balanced");
    PhotoStudio.save(getApplicationContext(),out);
    runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Natural enhanced copy saved",Toast.LENGTH_SHORT).show();});
  }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Enhancement unavailable; original saved",Toast.LENGTH_SHORT).show();});}
  finally{if(src!=null)src.recycle();if(out!=null)out.recycle();}});
 }
 private void confirmBenchmark(){if(busy||binding||countdown||provider==null)return;new android.app.AlertDialog.Builder(this).setTitle("Camera Benchmark").setMessage("Automatically compare Natural, software HDR, Super Night and Mixed Light Portrait using the current front or rear camera at 1×. Keep the phone and subject steady. Fill light and filters are disabled. Four results and a text report will be saved locally.").setPositiveButton("Start",(d,k)->startBenchmark()).setNegativeButton("Cancel",null).show();}
 private void startBenchmark(){if(busy||binding||countdown||provider==null)return;setFill(false);mode=0;bind();if(camera==null||capture==null){status.setText("Benchmark unavailable");return;}busy=true;armed=false;shutter.setEnabled(false);flip.setEnabled(false);modeButton.setEnabled(false);auto.setEnabled(false);capture.setFlashMode(ImageCapture.FLASH_MODE_OFF);final CameraBenchmark run=new CameraBenchmark(this,camera,capture,studioWorker,photoBudget(),front,new CameraBenchmark.Listener(){
   public void progress(String msg){if(!isDestroyed()&&benchmark!=null)status.setText(msg);}
   public void finished(String report,boolean saved){if(isDestroyed()||benchmark==null)return;benchmark=null;finishCapture("Benchmark finished");auto.setEnabled(true);new android.app.AlertDialog.Builder(MainActivity.this).setTitle(saved?"Benchmark report saved":"Benchmark report").setMessage(report).setPositiveButton("OK",null).setNeutralButton("Share report",(d,k)->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(i,"Share benchmark"));}).show();}
  });benchmark=run;run.start();}
 private void restoreClarity(Uri uri){
  studioWorker.execute(()->{Bitmap a=null,b=null;try{a=PhotoStudio.load(getApplicationContext(),uri,photoBudget());b=a.copy(Bitmap.Config.ARGB_8888,true);if(b==null)throw new IllegalStateException("No working image");a.recycle();a=null;
   boolean changed=ClarityProcessor.applyInPlace(b,true);if(changed)PhotoStudio.save(getApplicationContext(),b,"ProLens_Clarity");
   final String msg=changed?"Clarity copy saved • original retained":"No elevated shadow floor detected";runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,msg,Toast.LENGTH_LONG).show();});
  }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,"Original retained; clarity processing unavailable",Toast.LENGTH_LONG).show();});}
  finally{if(a!=null)a.recycle();if(b!=null)b.recycle();}});
 }
 private WardrobeStudio wardrobeStudio;
 void navigateStudio(String key){
  if(busy||countdown||styleBusy)return;armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");wardrobe().navigate(key);
 }
 void openVideoFromMenu(){if(busy||binding||countdown)return;Intent intent=new Intent(this,VideoActivity.class);intent.putExtra("front",front);startActivity(intent);}
 void openStylesFromMenu(){openStyleHome();}
 void openTemplatesFromMenu(){if(!busy&&!binding&&!countdown&&!styleBusy)startActivityForResult(new Intent(this,SmartTemplatesActivity.class),SmartTemplatesActivity.PICK_AI_TEMPLATE);}
 void openEditFromMenu(){
  if(busy||binding||countdown||styleBusy||isDestroyed())return;armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");
  android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(20),dp(18),dp(20),dp(24));page.setBackgroundColor(INK);
  page.addView(hubText("Edit Studio",27,GOLD,true));page.addView(hubText("Create photos and reels. Originals stay unchanged.",14,MUTED,false));
  LinearLayout templates=new LinearLayout(this);templates.setOrientation(1);templates.setPadding(dp(14),dp(14),dp(14),dp(14));templates.setBackground(surface(0xff28231b,GOLD,18));LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=dp(12);page.addView(templates,tp);templates.addView(hubText("Smart Templates",22,GOLD,true));templates.addView(hubText("Choose an animated theme and add your own video. 50 original animated themes.",13,MUTED,false));Button browse=button(controlRow(templates),"Browse animated themes");browse.setTextColor(GOLD);browse.setOnClickListener(v->{dialog.dismiss();openTemplatesFromMenu();});
  LinearLayout photo=new LinearLayout(this);photo.setOrientation(1);photo.setPadding(dp(14),dp(14),dp(14),dp(14));photo.setBackground(surface(PANEL,0xff383a42,18));LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=dp(16);page.addView(photo,pp);photo.addView(hubText("Photo editor",20,Color.WHITE,true));photo.addView(hubText("Visual filters, background replacement, editable text, crop and photo adjustments.",13,MUTED,false));
  Button editPhoto=button(controlRow(photo),lastPhoto==null?"Choose photo":"Edit latest photo");editPhoto.setTextColor(GOLD);editPhoto.setOnClickListener(v->{dialog.dismiss();if(lastPhoto!=null)openStudio(lastPhoto);else pickEditPhoto();});
  button(controlRow(photo),"Import another photo").setOnClickListener(v->{dialog.dismiss();pickEditPhoto();});
  Button designPhoto=button(controlRow(photo),"Backgrounds & text");designPhoto.setTextColor(GOLD);designPhoto.setOnClickListener(v->{dialog.dismiss();if(lastPhoto!=null)openPhotoDesign(lastPhoto);else pickDesignPhoto();});
  LinearLayout video=new LinearLayout(this);video.setOrientation(1);video.setPadding(dp(14),dp(14),dp(14),dp(14));video.setBackground(surface(PANEL,0xff383a42,18));LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.topMargin=dp(12);page.addView(video,vp);video.addView(hubText("Video editor",20,Color.WHITE,true));video.addView(hubText("Timeline, trim, split, speed, filters, canvas, text, audio, fades and HD export.",13,MUTED,false));
  Button editVideo=button(controlRow(video),"Choose video to edit");editVideo.setTextColor(GOLD);editVideo.setOnClickListener(v->{dialog.dismiss();startActivity(new Intent(this,VideoEditActivity.class));});
  button(controlRow(page),"AI styles & effects").setOnClickListener(v->{dialog.dismiss();openStyleHome();});
  button(controlRow(page),"Premium filter collection").setOnClickListener(v->{dialog.dismiss();navigateStudio(StudioNavigation.FILTERS);});
  button(controlRow(page),"Camera & photo settings").setOnClickListener(v->{dialog.dismiss();studioMenu();});
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(page,new ScrollView.LayoutParams(-1,-2));StudioNavigation.show(dialog,scroll,StudioNavigation.EDIT,key->{dialog.dismiss();navigateStudio(key);});
 }
 private Uri photoDesignSource;
 private void pickDesignPhoto(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,74);}
 private void openPhotoDesign(Uri source){if(source==null||isFinishing()||isDestroyed())return;photoDesignSource=source;Intent i=new Intent(this,PhotoDesignActivity.class);i.setData(source);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,73);}
 private void pickEditPhoto(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,44);}
 private WardrobeStudio wardrobe(){if(wardrobeStudio==null)wardrobeStudio=new WardrobeStudio(this,studioWorker);return wardrobeStudio;}
 Uri wardrobeLastPhoto(){return lastPhoto;}
 void wardrobeResult(Uri original,Uri result,String name){if(isDestroyed()||isFinishing())return;lastPhoto=result;beautyOriginal=original;beautyResult=result;resultCaption="WARDROBE • "+name;refreshGalleryThumbnail();showBeautyReview(original,result);}
 private void openWardrobe(Uri source){if(busy||binding||countdown||styleBusy)return;armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");wardrobe().open(source);}
 private void studioMenu(){if(busy||binding)return;String[] opts={"Edit last captured photo","Import photo from Gallery","Open Studio after capture: "+(autoStudio?"ON":"OFF"),"Auto enhance JPEG copy: "+(autoEnhance?"ON":"OFF"),"Restore clarity on last photo","Camera Benchmark • 4 modes","Clothing library & account"};new android.app.AlertDialog.Builder(this).setTitle("Free Photo Studio").setItems(opts,(d,i)->{if(i==0){if(lastPhoto!=null)openStudio(lastPhoto);else Toast.makeText(this,"Capture or import a photo first",Toast.LENGTH_SHORT).show();}else if(i==1){Intent p=new Intent(Intent.ACTION_OPEN_DOCUMENT);p.setType("image/*");p.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(p,44);}else if(i==2){autoStudio=!autoStudio;Toast.makeText(this,autoStudio?"Studio opens after capture":"Studio is manual",Toast.LENGTH_SHORT).show();}else if(i==5){confirmBenchmark();}else if(i==6){openWardrobe(null);}else if(i==4){if(lastPhoto!=null)restoreClarity(lastPhoto);else Toast.makeText(this,"Capture a JPEG photo first",Toast.LENGTH_SHORT).show();}else{autoEnhance=!autoEnhance;Toast.makeText(this,autoEnhance?"Enhanced JPEG copy enabled (original retained)":"Automatic enhancement off",Toast.LENGTH_SHORT).show();}}).show();}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==73){Uri chosen=result==RESULT_OK&&data!=null?data.getData():photoDesignSource;photoDesignSource=null;if(chosen!=null){if(result==RESULT_OK){lastPhoto=chosen;refreshGalleryThumbnail();}openStudio(chosen);}return;}if(request==74){if(result==RESULT_OK&&data!=null&&data.getData()!=null)openPhotoDesign(data.getData());return;}if(result==RESULT_OK&&data!=null&&data.getData()!=null){if(request==SmartTemplatesActivity.PICK_AI_TEMPLATE){String id=data.getStringExtra("smart_template");if(SmartTemplates.find(id)!=null){armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");wardrobe().openSmartTemplate(data.getData(),id);}}else if(request==44)openStudio(data.getData());else if(request==45)showStyles(data.getData());else if(request==WardrobeStudio.PICK_GARMENT||request==WardrobeStudio.PICK_PORTRAIT||request==WardrobeStudio.PICK_FILTER||request==VideoWardrobeStudio.PICK_VIDEO)wardrobe().onPicked(request,data.getData());}}
 private SeekBar slider(LinearLayout panel,String label,int max,int init){TextView t=text(label,13);panel.addView(t);SeekBar bar=new SeekBar(this);bar.setMax(max);bar.setProgress(init);panel.addView(bar);return bar;}
 private static final String[][] STYLE_PACKS=StyleCatalog.PACKS;
 private void openStyleHome(){
  if(busy||binding||countdown||styleBusy)return;armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");
  if(lastPhoto!=null){showStyles(lastPhoto.equals(beautyResult)&&beautyOriginal!=null?beautyOriginal:lastPhoto);return;}pickStylePhoto();
 }
 private void pickStylePhoto(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,45);}
 private void showStyles(Uri source){
  if(isDestroyed()||isFinishing()||styleBusy)return;
  armed=false;clearDirector();auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");
  android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout sheet=new LinearLayout(this);sheet.setOrientation(1);sheet.setBackgroundColor(INK);sheet.setPadding(dp(18),dp(18),dp(18),dp(18));
  TextView brand=hubText("PROLENS AI  /  STYLE STUDIO",11,GOLD,true);brand.setLetterSpacing(.1f);sheet.addView(brand);
  TextView title=hubText("Discover your signature style",24,Color.WHITE,true);title.setPadding(0,dp(8),0,dp(5));sheet.addView(title);
  TextView sub=hubText("Choose a look. Your original stays unchanged.",13,MUTED,false);sheet.addView(sub);
  LinearLayout bar=controlRow(sheet);Button importPhoto=button(bar,"Choose photo"),close=button(bar,"Close");importPhoto.setOnClickListener(v->{dialog.dismiss();pickStylePhoto();});close.setOnClickListener(v->dialog.dismiss());
  LinearLayout wardrobeRow=controlRow(sheet);Button wardrobeButton=button(wardrobeRow,"Clothing library");wardrobeButton.setTextColor(GOLD);wardrobeButton.setOnClickListener(v->{dialog.dismiss();openWardrobe(source);});

  ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(1);
  // Keep the entire styles page scrollable when the keyboard or larger fonts reduce the viewport.
  while(sheet.getChildCount()>0){View child=sheet.getChildAt(0);sheet.removeViewAt(0);body.addView(child);}
  scroll.addView(body,new ScrollView.LayoutParams(-1,-2));sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  hubSection(body,"FREE • LOCAL COLOR FINISHES");
  TextView freeInfo=hubText("On-device editing. No account or AI credits needed.",12,MUTED,false);body.addView(freeInfo);
  Button previewLocal=button(hubRow(body),"Open live editing preview");previewLocal.setOnClickListener(v->{dialog.dismiss();openStudio(source);});
  LinearLayout localRow=null;
  for(int k=1;k<PhotoStudio.LOOKS.length;k++){if((k-1)%2==0)localRow=hubRow(body);final int look=k;final String name=PhotoStudio.LOOKS[k];Button local=button(localRow,name);local.setOnClickListener(v->{dialog.dismiss();applyLocalStyle(source,look,name);});}
  hubSection(body,"AI STYLE COLLECTION • 50 LOOKS");
  TextView info=hubText("Browse the collection. Cloud creation is restricted to eligible beta accounts; no photo is uploaded before approval.",12,MUTED,false);info.setPadding(dp(4),0,dp(4),dp(8));body.addView(info);
  EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(Color.WHITE);search.setHintTextColor(MUTED);search.setTextSize(14);search.setHint("Search styles");search.setContentDescription("Search style collection");body.addView(search);
  Spinner category=new Spinner(this);category.setContentDescription("Style category");ArrayAdapter<String> groups=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,StyleCatalog.CATEGORIES);category.setAdapter(groups);body.addView(category);
  TextView count=hubText("",12,GOLD,false);body.addView(count);
  LinearLayout grid=new LinearLayout(this);grid.setOrientation(1);body.addView(grid,new LinearLayout.LayoutParams(-1,-2));
  android.content.SharedPreferences favPrefs=getSharedPreferences("prolens_style_favorites",MODE_PRIVATE);
  java.util.Set<String> favorites=new java.util.HashSet<>(favPrefs.getStringSet("ids",java.util.Collections.emptySet()));
  final Runnable[] render={null};render[0]=()->{
   grid.removeAllViews();String chosen=category.getSelectedItem()==null?"All":String.valueOf(category.getSelectedItem());String query=search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
   LinearLayout row=null;int shown=0;
   for(String[] pack:STYLE_PACKS){
    if("Favorites".equals(chosen)&&!favorites.contains(pack[0]))continue;
    if(!"All".equals(chosen)&&!"Favorites".equals(chosen)&&!pack[3].equals(chosen))continue;
    if(!(pack[1]+" "+pack[2]+" "+pack[3]).toLowerCase(java.util.Locale.ROOT).contains(query))continue;
    if(shown%2==0){row=new LinearLayout(this);row.setOrientation(0);grid.addView(row,new LinearLayout.LayoutParams(-1,-2));}
    shown++;
    LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setPadding(dp(10),dp(10),dp(10),dp(10));tile.setMinimumHeight(dp(144));tile.setBackground(ripple(PANEL,0xff34363c,15));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));row.addView(tile,lp);
    tile.addView(hubText("AI • BETA",10,MUTED,true));tile.addView(hubText(pack[1],16,GOLD,true));tile.addView(hubText(pack[2],12,MUTED,false));tile.setFocusable(true);tile.setClickable(true);
    tile.setOnClickListener(v->{dialog.dismiss();verifyStyleSession(source,pack);});
    LinearLayout buttons=new LinearLayout(this);tile.addView(buttons);
    Button choose=button(buttons,"Create");choose.setTextColor(GOLD);choose.setOnClickListener(v->{dialog.dismiss();verifyStyleSession(source,pack);});
    Button favorite=button(buttons,favorites.contains(pack[0])?"★":"☆");favorite.setContentDescription((favorites.contains(pack[0])?"Remove favorite ":"Add favorite ")+pack[1]);
    favorite.setOnClickListener(v->{if(!favorites.add(pack[0]))favorites.remove(pack[0]);favPrefs.edit().putStringSet("ids",new java.util.HashSet<>(favorites)).apply();if("Favorites".equals(String.valueOf(category.getSelectedItem()))){render[0].run();}else{favorite.setText(favorites.contains(pack[0])?"★":"☆");favorite.setContentDescription((favorites.contains(pack[0])?"Remove favorite ":"Add favorite ")+pack[1]);}});
   }
   count.setText(shown+" of "+STYLE_PACKS.length+" styles");if(shown==0)grid.addView(hubText("No matching styles",14,MUTED,false));
   else if(shown%2==1)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
  };
  category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){render[0].run();}public void onNothingSelected(AdapterView<?> p){}});
  search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){render[0].run();}public void afterTextChanged(android.text.Editable e){}});
  render[0].run();
  StudioNavigation.show(dialog,sheet,StudioNavigation.STYLES,key->{dialog.dismiss();navigateStudio(key);});
 }
 private void applyLocalStyle(Uri source,int look,String name){
  if(styleBusy)return;styleBusy=true;busy=true;status.setText("Applying "+name+" • on-device");shutter.setEnabled(false);flip.setEnabled(false);modeButton.setEnabled(false);
  studioWorker.execute(()->{Bitmap src=null,out=null;Uri result=null;try{src=PhotoStudio.load(getApplicationContext(),source,photoBudget());out=PhotoStudio.render(src,look,.85f,0,0,0,0,1);result=PhotoStudio.save(getApplicationContext(),out,"ProLens_Style_"+name.replace(' ','_'));}catch(Exception|OutOfMemoryError e){android.util.Log.w("ProLensStyle","Local style unavailable",e);}finally{if(out!=null&&out!=src)out.recycle();if(src!=null)src.recycle();}final Uri ready=result;runOnUiThread(()->{styleBusy=false;if(isDestroyed())return;finishCapture(ready==null?"Style unavailable • original kept":name+" • saved");if(ready!=null){lastPhoto=ready;beautyOriginal=source;beautyResult=ready;resultCaption="LOCAL COLOR FINISH";refreshGalleryThumbnail();if(getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))showBeautyReview(source,ready);}});});
 }
 private void verifyStyleSession(Uri source,String[] pack){
  if(styleBusy||isDestroyed()||isFinishing())return;styleBusy=true;final WardrobeStudio account=wardrobe();
  android.app.ProgressDialog progress=android.app.ProgressDialog.show(this,"AI Style","Checking your ProLens account…",true,false);
  studioWorker.execute(()->{org.json.JSONObject info=null;Exception failure=null;try{info=account.styleSessionRequest("/v1/style/account/status",null);}catch(Exception e){failure=e;}final org.json.JSONObject ready=info;final Exception error=failure;runOnUiThread(()->{styleBusy=false;progress.dismiss();if(isDestroyed()||isFinishing())return;styleVerified=false;
   if(error!=null){if(WardrobeStudio.sessionExpired(error)){new android.app.AlertDialog.Builder(this).setTitle("Sign in to ProLens").setMessage("Sign in to your account once to access cloud styles.").setPositiveButton("Sign in",(d,k)->account.openAccount()).setNegativeButton("Back",(d,k)->showStyles(source)).show();}else{new android.app.AlertDialog.Builder(this).setTitle("AI Styles").setMessage(error.getMessage()==null?"Cloud service temporarily unavailable.":error.getMessage()).setPositiveButton("Back",(d,k)->showStyles(source)).show();}return;}
   styleRemaining=ready.optInt("remaining_test_requests",0);styleVerified=ready.optBoolean("ai_enabled")&&ready.optBoolean("key_configured");if(!styleVerified||styleRemaining<=0){new android.app.AlertDialog.Builder(this).setTitle("AI Styles").setMessage(styleVerified?"Your test limit has been reached. No photo was uploaded.":"Cloud styles are currently unavailable.").setPositiveButton("Back",(d,k)->showStyles(source)).show();return;}confirmCloudStyle(source,pack);
  });});
 }
 private void confirmCloudStyle(Uri source,String[] pack){
  if(!styleVerified||styleBusy||styleRemaining==0)return;
  String host=java.net.URI.create(BuildConfig.ACCOUNT_BASE_URL).getHost();
  new android.app.AlertDialog.Builder(this).setTitle("Create "+pack[1]+"?").setMessage("This will send the selected photo to "+host+" and its AI image provider for editing. Only continue if you have permission from the people shown. The result is AI-generated; likeness may vary. Your original remains on your device.").setPositiveButton("Agree & create",(d,k)->runCloudStyle(source,pack[0],pack[1])).setNegativeButton("Cancel",null).show();
 }
 private void runCloudStyle(Uri source,String id,String name){
  if(styleBusy||!styleVerified||styleRemaining==0)return;final long started=SystemClock.elapsedRealtime();final WardrobeStudio account=wardrobe();styleBusy=true;busy=true;shutter.setEnabled(false);flip.setEnabled(false);modeButton.setEnabled(false);status.setText("AI transforming portrait • "+name);beautyState.setText("GENERATIVE AI • PROCESSING");if(styleRemaining>0)styleRemaining--;android.app.AlertDialog progress=new android.app.AlertDialog.Builder(this).setTitle("Creating "+name).setMessage("Cloud AI is transforming your photograph. Your original is safe.").setCancelable(false).create();progress.show();
  studioWorker.execute(()->{Bitmap input=null,output=null;Uri result=null;String error="AI service unavailable";int remaining=-1;try{
   input=PhotoStudio.load(getApplicationContext(),source,2000000);java.io.ByteArrayOutputStream jpeg=new java.io.ByteArrayOutputStream();if(!input.compress(Bitmap.CompressFormat.JPEG,90,jpeg))throw new java.io.IOException("encode");
   org.json.JSONObject request=new org.json.JSONObject();request.put("style",id);request.put("image",android.util.Base64.encodeToString(jpeg.toByteArray(),android.util.Base64.NO_WRAP));org.json.JSONObject json=account.styleSessionRequest("/v1/style/account/edit",request);if(!json.optBoolean("generated")||!id.equals(json.optString("style"))){error="Server did not confirm AI generation";throw new java.io.IOException(error);}remaining=json.optInt("remaining_test_requests",-1);byte[] pixels=android.util.Base64.decode(json.getString("image"),android.util.Base64.DEFAULT);BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(pixels,0,pixels.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0||(long)bounds.outWidth*bounds.outHeight>10000000)throw new java.io.IOException("invalid output dimensions");output=BitmapFactory.decodeByteArray(pixels,0,pixels.length);if(output==null)throw new java.io.IOException("invalid output");result=PhotoStudio.save(getApplicationContext(),output,"ProLens_Generative_"+id);
  }catch(Exception e){if(WardrobeStudio.sessionExpired(e))error="Your ProLens session expired. Please sign in again";else if(e.getMessage()!=null)error=e.getMessage();android.util.Log.w("ProLensStyle","Cloud transform failed");}catch(OutOfMemoryError e){error="Photo too large";}finally{if(input!=null)input.recycle();if(output!=null)output.recycle();}
  final Uri ready=result;final String msg=error;final int left=remaining;final long seconds=Math.max(1,Math.round((SystemClock.elapsedRealtime()-started)/1000.0));runOnUiThread(()->{styleBusy=false;if(isDestroyed())return;if(left>=0)styleRemaining=left;progress.dismiss();finishCapture(ready==null?msg+" • original kept":name+" • AI generated");if(ready==null&&!isFinishing()&&getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){styleVerified=false;new android.app.AlertDialog.Builder(this).setTitle("AI transformation not completed").setMessage(msg+". Your original was kept. Check your account before retrying.").setPositiveButton("OK",null).show();}beautyState.setText(ready==null?"ORIGINAL PRESERVED":"GENERATIVE AI • RESULT SAVED");if(ready!=null){lastPhoto=ready;beautyOriginal=source;beautyResult=ready;resultCaption=name.toUpperCase(java.util.Locale.ROOT)+" • CLOUD AI • "+seconds+"s";refreshGalleryThumbnail();if(getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))showBeautyReview(source,ready);}});});
 }
 private void openStudio(Uri uri){
  if(isDestroyed()||isFinishing())return;
  android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(INK);root.setPadding(dp(16),dp(10),dp(16),dp(10));
  LinearLayout header=controlRow(root);TextView title=hubText("Photo studio",20,GOLD,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button close=button(header,"Done");close.setLayoutParams(new LinearLayout.LayoutParams(dp(70),dp(48)));close.setOnClickListener(v->dialog.dismiss());
  FrameLayout canvas=new FrameLayout(this);canvas.setBackground(surface(Color.BLACK,0xff34363c,16));canvas.setClipToOutline(true);LinearLayout.LayoutParams canvasLp=new LinearLayout.LayoutParams(-1,0,1.15f);canvasLp.setMargins(0,dp(6),0,dp(6));root.addView(canvas,canvasLp);
  ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Live edited photo preview");canvas.addView(image,new FrameLayout.LayoutParams(-1,-1));
  TextView note=text("Preparing live preview…",12);note.setTextColor(GOLD);note.setMaxLines(2);root.addView(note);
  ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(4),0,dp(4),dp(4));scroll.addView(panel);
  TextView filterTitle=hubText("Filters · Original",14,GOLD,true);panel.addView(filterTitle);
  HorizontalScrollView lookRail=new HorizontalScrollView(this);lookRail.setHorizontalScrollBarEnabled(false);LinearLayout chips=new LinearLayout(this);chips.setGravity(Gravity.CENTER_VERTICAL);lookRail.addView(chips);panel.addView(lookRail);
  final int[] chosenLook={0},rotation={0};final LinearLayout[] lookCards=new LinearLayout[PhotoStudio.LOOKS.length];final ImageView[] lookImages=new ImageView[PhotoStudio.LOOKS.length];final Bitmap[] lookBitmaps=new Bitmap[PhotoStudio.LOOKS.length];
  for(int k=0;k<PhotoStudio.LOOKS.length;k++){LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(4),dp(4),dp(4),dp(4));card.setBackground(surface(k==0?0xff342b20:PANEL,k==0?GOLD:0xff34363c,12));ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setBackgroundColor(Color.BLACK);card.addView(thumb,new LinearLayout.LayoutParams(-1,dp(64)));TextView name=hubText(PhotoStudio.LOOKS[k],11,Color.WHITE,false);name.setGravity(Gravity.CENTER);card.addView(name,new LinearLayout.LayoutParams(-1,-2));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(105),-2);cp.rightMargin=dp(6);chips.addView(card,cp);card.setFocusable(true);card.setContentDescription(PhotoStudio.LOOKS[k]+" filter");lookCards[k]=card;lookImages[k]=thumb;}
  Spinner canvasAspect=new Spinner(this);canvasAspect.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Original frame","9:16 Reel","1:1 Square","4:5 Feed","16:9 Landscape"}));panel.addView(canvasAspect);
  Button rotatePhoto=button(controlRow(panel),"Rotate 90°");
  Button backgrounds=button(controlRow(panel),"Backgrounds & text");backgrounds.setTextColor(GOLD);backgrounds.setOnClickListener(v->{dialog.dismiss();openPhotoDesign(uri);});
  Button moreFilters=button(controlRow(panel),"Premium filters");moreFilters.setTextColor(GOLD);moreFilters.setOnClickListener(v->{dialog.dismiss();wardrobe().openPhotoFilters(uri);});
  SeekBar amount=slider(panel,"Filter intensity",100,75),ex=slider(panel,"Exposure − / +",200,100),tint=slider(panel,"Green ← Tint → Magenta",200,100),detail=slider(panel,"Fine detail",100,0),noise=slider(panel,"Noise reduction",100,0),sat=slider(panel,"Saturation − / +",200,100);
  SeekBar[] sliders={amount,ex,tint,detail,noise,sat};for(SeekBar s:sliders){s.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));s.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));}
  LinearLayout buttons=controlRow(root);Button resetButton=button(buttons,"Reset"),saveButton=button(buttons,"Save copy"),shareButton=button(buttons,"Share");shareButton.setBackground(ripple(GOLD,0,14));shareButton.setTextColor(INK);shareButton.setEnabled(false);saveButton.setBackground(ripple(GOLD,0,14));saveButton.setTextColor(INK);saveButton.setEnabled(false);
  class LiveEditor {
   boolean active=true,working=false,saving=false,pending=false,resetting=false,shareAfterSave=false;int revision=0;Bitmap displayed;
   final Runnable scheduled=()->launchPreview();
   void changed(){if(!active||saving||resetting)return;revision++;pending=true;handler.removeCallbacks(scheduled);note.setText("Updating live preview…");handler.postDelayed(scheduled,100);}
   void launchPreview(){if(!active||saving||working||!pending)return;pending=false;working=true;final int request=revision;run(false,request);}
   void controls(boolean enabled){for(LinearLayout card:lookCards)card.setEnabled(enabled);canvasAspect.setEnabled(enabled);rotatePhoto.setEnabled(enabled);backgrounds.setEnabled(enabled);moreFilters.setEnabled(enabled);for(SeekBar s:sliders)s.setEnabled(enabled);resetButton.setEnabled(enabled);close.setEnabled(enabled);saveButton.setEnabled(enabled);shareButton.setEnabled(enabled);}
   void save(boolean share){if(!active||saving)return;shareAfterSave=share;saving=true;pending=false;revision++;handler.removeCallbacks(scheduled);controls(false);dialog.setCancelable(false);note.setText("Saving high-resolution copy…");run(true,revision);}
   void reset(){if(!active||saving)return;resetting=true;chosenLook[0]=0;rotation[0]=0;canvasAspect.setSelection(0);highlight(0);amount.setProgress(75);ex.setProgress(100);tint.setProgress(100);detail.setProgress(0);noise.setProgress(0);sat.setProgress(100);resetting=false;changed();}
   void run(boolean save,int request){
    final int look=chosenLook[0],rotate=rotation[0],aspect=canvasAspect.getSelectedItemPosition();
    
    final float strength=amount.getProgress()/100f,ev=(ex.getProgress()-100)/100f,ti=(tint.getProgress()-100)/100f*.22f,de=detail.getProgress()/100f*.45f,no=noise.getProgress()/100f*.5f,sa=sat.getProgress()/100f;
    studioWorker.execute(()->{Bitmap base=null,edited=null;try{
     int budget=(int)Math.min(24000000,Math.max(1000000,Runtime.getRuntime().maxMemory()/24));
     base=PhotoStudio.load(getApplicationContext(),uri,save?budget:500000);
     edited=PhotoStudio.render(base,look,strength,ev,ti,de,no,sa);
     Bitmap framed=PhotoStudio.frame(edited,rotate,aspect);if(framed!=edited){edited.recycle();edited=framed;}
     if(save){final Uri savedUri=PhotoStudio.save(getApplicationContext(),edited);final int w=edited.getWidth(),h=edited.getHeight();runOnUiThread(()->{if(!active)return;saving=false;controls(true);dialog.setCancelable(true);if(shareAfterSave){dialog.dismiss();new SocialExport(MainActivity.this,studioWorker,savedUri).open();}else{pending=true;launchPreview();note.setText("Saved copy "+w+" × "+h+" • Original preserved");}});}
     else{final Bitmap ready=edited;edited=null;runOnUiThread(()->{working=false;if(!active){ready.recycle();return;}if(request==revision&&!saving){Bitmap old=displayed;image.setImageBitmap(ready);displayed=ready;if(old!=null)old.recycle();saveButton.setEnabled(true);shareButton.setEnabled(true);note.setText(look==PhotoStudio.RUNWAY_GLOW?"Runway Glow • face retouch when detected":"Live preview • Original preserved");}else ready.recycle();if(pending&&!saving){handler.removeCallbacks(scheduled);handler.post(scheduled);}});}
    }catch(Exception|OutOfMemoryError error){runOnUiThread(()->{if(save){saving=false;if(active){controls(true);dialog.setCancelable(true);note.setText("Could not save this photo • Try again");}}else{working=false;if(active&&!saving&&request==revision){note.setText("Preview unavailable • Adjust or reset to retry");saveButton.setEnabled(displayed!=null);shareButton.setEnabled(displayed!=null);}if(active&&pending&&!saving){handler.removeCallbacks(scheduled);handler.post(scheduled);}}});}
    finally{if(base!=null)base.recycle();if(edited!=null)edited.recycle();}});
   }
   void highlight(int choice){filterTitle.setText("Filters · "+PhotoStudio.LOOKS[choice]);for(int k=0;k<lookCards.length;k++)lookCards[k].setBackground(surface(k==choice?0xff342b20:PANEL,k==choice?GOLD:0xff34363c,12));}
   void dismiss(){active=false;handler.removeCallbacks(scheduled);image.setImageDrawable(null);if(displayed!=null){displayed.recycle();displayed=null;}for(int k=0;k<lookImages.length;k++){lookImages[k].setImageDrawable(null);if(lookBitmaps[k]!=null){lookBitmaps[k].recycle();lookBitmaps[k]=null;}}}
  }
  LiveEditor editor=new LiveEditor();
  SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int value,boolean fromUser){if(fromUser)editor.changed();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){editor.changed();}};
  for(SeekBar s:sliders)s.setOnSeekBarChangeListener(listener);
  for(int k=0;k<lookCards.length;k++){final int selected=k;lookCards[k].setOnClickListener(v->{if(!editor.active||editor.saving)return;chosenLook[0]=selected;editor.highlight(selected);editor.changed();});}
  rotatePhoto.setOnClickListener(v->{rotation[0]=(rotation[0]+90)%360;editor.changed();});
  canvasAspect.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View view,int position,long id){editor.changed();}public void onNothingSelected(AdapterView<?> parent){}});
  studioWorker.execute(()->{Bitmap sample=null;try{sample=PhotoStudio.load(getApplicationContext(),uri,18000);for(int k=0;k<PhotoStudio.LOOKS.length;k++){final int index=k;Bitmap rendered=k==PhotoStudio.RUNWAY_GLOW?LiveLooks.apply(sample,LiveLooks.RUNWAY_GLOW,.75f):PhotoStudio.render(sample,k,.75f,0,0,0,0,1);runOnUiThread(()->{if(!editor.active){rendered.recycle();return;}lookBitmaps[index]=rendered;lookImages[index].setImageBitmap(rendered);});}}catch(Exception|OutOfMemoryError ignored){}finally{if(sample!=null)sample.recycle();}});
  resetButton.setOnClickListener(v->editor.reset());saveButton.setOnClickListener(v->editor.save(false));shareButton.setOnClickListener(v->editor.save(true));dialog.setOnDismissListener(d->editor.dismiss());StudioSafeArea.show(dialog,root,INK);
  editor.changed();
 }
 private void proMenu(){if(camera==null||busy||binding)return;String[] options={"Camera capabilities","White balance","Manual ISO + shutter","Reset automatic exposure / white balance / focus","Flash mode","Manual focus","Live exposure histogram","Selfie fill intensity"};new android.app.AlertDialog.Builder(this).setTitle("Pro controls").setItems(options,(d,i)->{if(camera==null)return;switch(i){case 0:capabilities();break;case 1:chooseWb();break;case 2:manualExposure();break;case 3:resetPro();break;case 4:chooseFlash();break;case 5:chooseFocus();break;case 6:toggleHistogram();break;case 7:if(front)chooseFill();else Toast.makeText(this,"Switch to front camera for screen fill",Toast.LENGTH_SHORT).show();break;}}).show();}
 private void capabilities(){try{Camera2CameraInfo ci=Camera2CameraInfo.from(camera.getCameraInfo());int[] caps=ci.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);boolean raw=false,manual=false;if(caps!=null)for(int c:caps){raw|=c==CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW;manual|=c==CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR;}
 ZoomState z=camera.getCameraInfo().getZoomState().getValue();String report="Reported JPEG resolutions: "+jpegSizes(ci)+"\nLogical camera ID: "+ci.getCameraId()+"\n"+lensTelemetry+"\nRequested zoom: "+(z==null?"unknown":z.getZoomRatio()+"×")+"\nZoom range: "+(z==null?"unknown":z.getMinZoomRatio()+"–"+z.getMaxZoomRatio())+"\nRAW capability: "+raw+" (see RAW DNG mode)\nManual sensor: "+manual+"\n"+resolution.getText()+"\nNight: "+available(1)+" | Native HDR: "+nativeMode(2)+" | Portrait: "+available(3)+"\nRAW mode: "+available(6)+" | Ultra HDR JPEG: "+available(7)+"\nUse Samsung Camera for unavailable proprietary modes.";
 new android.app.AlertDialog.Builder(this).setTitle("Device capability report").setMessage(report).setPositiveButton("OK",null).show();}catch(Exception e){Toast.makeText(this,"Capability report unavailable",Toast.LENGTH_SHORT).show();}}
 private String jpegSizes(Camera2CameraInfo ci){try{android.hardware.camera2.params.StreamConfigurationMap map=ci.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);java.util.TreeSet<String> sizes=new java.util.TreeSet<>();if(map!=null){for(Size[] list:new Size[][]{map.getOutputSizes(android.graphics.ImageFormat.JPEG),map.getHighResolutionOutputSizes(android.graphics.ImageFormat.JPEG)})if(list!=null)for(Size z:list)if((long)z.getWidth()*z.getHeight()>=8000000)sizes.add(String.format(java.util.Locale.US,"%.1f MP",z.getWidth()*(double)z.getHeight()/1000000));}return sizes.isEmpty()?"not reported":android.text.TextUtils.join(", ",sizes);}catch(Exception e){return "not reported";}}
 private boolean standardMode(){if(mode==DIRECTOR){Toast.makeText(this,"Switch to Natural for manual controls",Toast.LENGTH_SHORT).show();return false;}if(mode==0||mode>=5)return true;Toast.makeText(this,"Use Natural or High detail for manual controls",Toast.LENGTH_SHORT).show();return false;}
 private void applyPro(CaptureRequestOptions opts){try{Camera2CameraControl c=Camera2CameraControl.from(camera.getCameraControl());var future=c.addCaptureRequestOptions(opts);future.addListener(()->{try{future.get();Toast.makeText(this,"Camera control applied",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Camera control rejected",Toast.LENGTH_SHORT).show();}},ContextCompat.getMainExecutor(this));reset();}catch(Exception e){Toast.makeText(this,"Manual control unavailable",Toast.LENGTH_SHORT).show();}}
 private void chooseWb(){if(!standardMode())return;try{int[] modes=Camera2CameraInfo.from(camera.getCameraInfo()).getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);if(modes==null)return;int[] vals={CameraMetadata.CONTROL_AWB_MODE_AUTO,CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT,CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT,CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,CameraMetadata.CONTROL_AWB_MODE_SHADE};String[] names={"Auto","Tungsten","Fluorescent","Daylight","Cloudy","Shade"};java.util.ArrayList<String> labels=new java.util.ArrayList<>();java.util.ArrayList<Integer> supported=new java.util.ArrayList<>();for(int i=0;i<vals.length;i++){for(int v:modes)if(v==vals[i]){labels.add(names[i]);supported.add(v);break;}}if(labels.isEmpty())return;new android.app.AlertDialog.Builder(this).setTitle("White balance").setItems(labels.toArray(new String[0]),(d,i)->applyPro(new CaptureRequestOptions.Builder().setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE,supported.get(i)).build())).show();}catch(Exception e){Toast.makeText(this,"White balance unavailable",Toast.LENGTH_SHORT).show();}}
 private void manualExposure(){if(!standardMode())return;try{Camera2CameraInfo ci=Camera2CameraInfo.from(camera.getCameraInfo());int[] caps=ci.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);boolean supported=false;if(caps!=null)for(int c:caps)supported|=c==CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR;if(!supported){Toast.makeText(this,"Manual sensor control unavailable",Toast.LENGTH_SHORT).show();return;}android.util.Range<Integer> iso=ci.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);android.util.Range<Long> exp=ci.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);if(iso==null||exp==null)return;
 LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(16),0,dp(16),0);TextView hint=text("ISO "+iso.getLower()+"–"+iso.getUpper()+" • Shutter in milliseconds",13);panel.addView(hint);EditText i=new EditText(this);i.setInputType(2);i.setHint("ISO (e.g. 400)");i.setText("400");panel.addView(i);EditText t=new EditText(this);t.setInputType(8194);t.setHint("Exposure ms (e.g. 16.7)");t.setText("16.7");panel.addView(t);
 new android.app.AlertDialog.Builder(this).setTitle("Manual sensor exposure").setView(panel).setPositiveButton("Apply",(d,k)->{try{int sensitivity=iso.clamp(Integer.parseInt(i.getText().toString()));long ns=exp.clamp(Math.round(Double.parseDouble(t.getText().toString())*1000000));if(capture!=null)capture.setFlashMode(ImageCapture.FLASH_MODE_OFF);applyPro(new CaptureRequestOptions.Builder().setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE,CameraMetadata.CONTROL_AE_MODE_OFF).setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY,sensitivity).setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME,ns).build());}catch(Exception e){Toast.makeText(this,"Invalid exposure",Toast.LENGTH_SHORT).show();}}).setNegativeButton("Cancel",null).show();}catch(Exception e){Toast.makeText(this,"Manual exposure unavailable",Toast.LENGTH_SHORT).show();}}
 private void chooseFocus(){
 if(camera==null||!standardMode())return;
 try{
  Camera2CameraInfo ci=Camera2CameraInfo.from(camera.getCameraInfo());
  Float max=ci.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
  int[] modes=ci.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
  boolean off=false;if(modes!=null)for(int m:modes)off|=m==CameraMetadata.CONTROL_AF_MODE_OFF;
  if(max==null||max<=0||!off){Toast.makeText(this,"Manual focus not exposed on this lens",Toast.LENGTH_SHORT).show();return;}
  LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(16),0,dp(16),0);
  p.addView(text("Infinity ← Focus → Near",14));
  SeekBar bar=slider(p,"Focus position",100,0);final float limit=max;
  new android.app.AlertDialog.Builder(this).setTitle("Manual lens focus").setView(p).setPositiveButton("Apply",(d,k)->{
    if(camera==null)return;manualFocusOn=true;
    camera.getCameraControl().cancelFocusAndMetering();
    applyPro(new CaptureRequestOptions.Builder().setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE,CameraMetadata.CONTROL_AF_MODE_OFF).setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE,limit*bar.getProgress()/100f).build());
  }).setNeutralButton("Auto (reset pro controls)",(d,k)->resetPro()).setNegativeButton("Cancel",null).show();
 }catch(Exception e){Toast.makeText(this,"Manual focus unavailable",Toast.LENGTH_SHORT).show();}
 }
 private void resetPro(){if(camera==null||!standardMode())return;try{Camera2CameraControl.from(camera.getCameraControl()).clearCaptureRequestOptions();manualFocusOn=false;reset();Toast.makeText(this,"Automatic camera controls restored",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Reset unavailable",Toast.LENGTH_SHORT).show();}}
 private void chooseFlash(){if((mode==2&&softwareMode())||mode==8||mode==9||mode==10||mode==12){Toast.makeText(this,"Flash off for multi-frame capture",Toast.LENGTH_SHORT).show();return;}if(capture==null||camera==null||!camera.getCameraInfo().hasFlashUnit()){Toast.makeText(this,"Flash unavailable",Toast.LENGTH_SHORT).show();return;}String[] opts={"Off","Auto","On"};int[] v={ImageCapture.FLASH_MODE_OFF,ImageCapture.FLASH_MODE_AUTO,ImageCapture.FLASH_MODE_ON};new android.app.AlertDialog.Builder(this).setTitle("Flash").setItems(opts,(d,i)->{try{capture.setFlashMode(v[i]);}catch(Exception e){Toast.makeText(this,"Flash mode rejected",Toast.LENGTH_SHORT).show();}}).show();}
 private void finishCapture(String s){refreshGalleryThumbnail();busy=false;shutter.setEnabled(true);flip.setEnabled(true);modeButton.setEnabled(true);status.setText(s);}
 @Override protected void onStop(){if(benchmark!=null){benchmark.cancel();benchmark=null;finishCapture("Benchmark interrupted");auto.setEnabled(mode==0);}setFill(false);super.onStop();handler.removeCallbacksAndMessages(null);countdown=false;armed=false;clearDirector();if(auto!=null)auto.setText(mode==DIRECTOR?"AI: PAUSED":"Auto: OFF");}
 @Override protected void onDestroy(){generation++;if(analysis!=null)analysis.clearAnalyzer();if(provider!=null)provider.unbindAll();detector.close();worker.shutdown();studioWorker.shutdown();handler.removeCallbacksAndMessages(null);if(galleryThumb!=null)galleryThumb.setImageDrawable(null);if(galleryBitmap!=null){galleryBitmap.recycle();galleryBitmap=null;}super.onDestroy();}
}

