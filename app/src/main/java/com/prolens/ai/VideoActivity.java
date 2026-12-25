package com.prolens.ai;
import android.Manifest;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.camera.video.*;
import androidx.core.content.ContextCompat;
import java.util.*;
import java.util.concurrent.TimeUnit;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.*;
import androidx.camera.view.transform.*;
public class VideoActivity extends ComponentActivity{
 private PreviewView preview;private TextView status;private Button record,quality,flip,back,pause,light,editVideo;private android.net.Uri latestVideo;private CheckBox audio;
 private ProcessCameraProvider provider;private Preview p;private VideoCapture<Recorder> video;private Camera camera;private Recording recording;private boolean front,binding,starting,paused,stopping;private Quality chosen=Quality.FHD;private List<Quality> supported=new ArrayList<>();private int token;
 private ImageAnalysis analysis;private FaceDetector detector;private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
 private TextView director;private View faceOverlay;private android.graphics.RectF faceBox;private android.graphics.RuntimeShader beautyShader;
 private volatile int analysisGeneration;private long lastFrame,focusAt,manualUntil;private float focusX=-1,focusY=-1;private boolean focusPending,focusLocked,beautyPreview;
 private static final String BEAUTY_SHADER=
  "uniform shader image; uniform float4 region; uniform float amount;"+
  "half4 main(float2 p){half4 c=image.eval(p);float2 d=(p-region.xy)/max(region.zw,float2(1));float q=dot(d,d);"+
  "if(q>=1.0||amount<0.01)return c;float mask=1.0-smoothstep(0.40,1.0,q);"+
  "mask*=smoothstep(-0.78,-0.48,d.y)*(1.0-smoothstep(0.52,0.82,d.y));"+
  "float eyes=1.0-smoothstep(0.13,0.26,abs(d.y+0.26));float mouth=1.0-smoothstep(0.11,0.24,abs(d.y-0.43));"+
  "mask*=1.0-max(eyes*0.95,mouth*0.94);"+
  "float3 a=float3(c.rgb);float l=dot(a,float3(0.2126,0.7152,0.0722));"+
  "float s=clamp(region.z*0.025,1.0,4.0);float3 v1=float3(image.eval(p+float2(s,0)).rgb);float3 v2=float3(image.eval(p-float2(s,0)).rgb);"+
  "float3 v3=float3(image.eval(p+float2(0,s)).rgb);float3 v4=float3(image.eval(p-float2(0,s)).rgb);"+
  "float3 avg=(v1+v2+v3+v4)*0.25;float diff=length(avg-a);float edge=max(length(v1-v2),length(v3-v4));"+
  "float k=mask*amount*(1.0-smoothstep(0.025,0.15,edge))*(1.0-smoothstep(0.025,0.13,diff));"+
  "float delta=dot(avg-a,float3(0.2126,0.7152,0.0722))*k;float glow=0.012*mask*amount*smoothstep(0.03,0.18,l)*(1.0-smoothstep(0.55,0.95,l));"+
  "return half4(half3(clamp(a+float3(delta+glow),0.0,1.0)),c.a);}";
 private void initBeauty(){if(android.os.Build.VERSION.SDK_INT>=33){try{beautyShader=new android.graphics.RuntimeShader(BEAUTY_SHADER);beautyPreview=true;}catch(Exception ignored){beautyPreview=false;}}}
 private void clearFace(){faceBox=null;focusX=-1;focusY=-1;focusPending=false;focusLocked=false;faceOverlay.invalidate();if(android.os.Build.VERSION.SDK_INT>=31)preview.setRenderEffect(null);}
 private void setBeauty(android.graphics.RectF box){if(android.os.Build.VERSION.SDK_INT<33||!beautyPreview||beautyShader==null)return;try{
  beautyShader.setFloatUniform("region",box.centerX(),box.centerY(),box.width()*.46f,box.height()*.48f);
  beautyShader.setFloatUniform("amount",.65f);preview.setRenderEffect(android.graphics.RenderEffect.createRuntimeShaderEffect(beautyShader,"image"));
 }catch(Exception e){beautyPreview=false;preview.setRenderEffect(null);}}
 private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 private Button button(LinearLayout row,String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(12);row.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));return b;}
 private String creatorType="Talking Reel";private TextView scriptText,shotText;private ScrollView scriptScroll;private Button scriptButton,nextShot;private String script="";private int shotIndex=0;private String[] shots;
 private final android.os.Handler promptHandler=new android.os.Handler(android.os.Looper.getMainLooper());
 private float promptOffset;private long promptTime;private int wordsPerMinute=125;
 private final Runnable promptTick=new Runnable(){@Override public void run(){if(recording==null||paused||stopping||script.isEmpty()||scriptScroll.getVisibility()!=View.VISIBLE)return;long now=android.os.SystemClock.elapsedRealtime();int words=script.trim().split("\\s+").length;float perSecond=scriptText.getLineHeight()*Math.max(1,scriptText.getLineCount())*wordsPerMinute/(60f*Math.max(1,words));promptOffset+=perSecond*Math.min(0.2f,(now-promptTime)/1000f);promptTime=now;scriptScroll.scrollTo(0,(int)promptOffset);promptHandler.postDelayed(this,40);}};
 private void startPrompt(boolean reset){promptHandler.removeCallbacks(promptTick);if(reset){promptOffset=0;scriptScroll.scrollTo(0,0);}promptTime=android.os.SystemClock.elapsedRealtime();if(!script.isEmpty()&&scriptScroll.getVisibility()==View.VISIBLE)promptHandler.post(promptTick);}
 private void stopPrompt(){promptHandler.removeCallbacks(promptTick);}
 private String[] shotPlan(String type){switch(type){
 case "Product":return new String[]{"Hero product • center the package","Close-up • show the label clearly","Demonstration • show how it works","Closing • product and call to action"};
 case "Brand Ambassador":return new String[]{"Hook • face and product together","Product close-up • keep branding visible","Use the product • natural reaction","Recommendation • honest experience"};
 case "Fashion":return new String[]{"Full outfit • leave head and feet inside frame","Walk or turn • steady movement","Fabric and accessories • close-up","Final look • confident pose"};
 case "Food":return new String[]{"Restaurant entrance or table","Dish reveal • use soft light","Close-up • show texture","Taste and honest reaction"};
 case "Travel":return new String[]{"Location reveal • steady wide shot","Walkthrough • slow movement","Details • highlight the experience","Personal recommendation"};
 case "Luxury":return new String[]{"Elegant wide reveal","Craftsmanship and premium details","Lifestyle moment","Closing hero shot"};
 case "Event":return new String[]{"Venue and atmosphere","Key event highlights","Your reaction or outfit","Closing recap"};
 case "Unboxing":return new String[]{"Show sealed package and label","Open package slowly","Reveal each item","Show how it works and summarize"};
 default:return new String[]{"Opening hook • look toward the lens","Main message • speak naturally","Closing • clear call to action"};
 }}
 private void editScript(){if(locked())return;LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(16),dp(8),dp(16),dp(8));EditText input=new EditText(this);input.setHint("Paste your script");input.setText(script);input.setMinLines(4);input.setGravity(Gravity.TOP);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);panel.addView(input);TextView label=new TextView(this);label.setText("Reading speed: "+wordsPerMinute+" words/min");panel.addView(label);SeekBar speed=new SeekBar(this);speed.setMax(120);speed.setProgress(wordsPerMinute-60);panel.addView(speed);speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean user){label.setText("Reading speed: "+(p+60)+" words/min");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
 new android.app.AlertDialog.Builder(this).setTitle("Teleprompter • private preview").setView(panel).setPositiveButton("Use script",(d,k)->{script=input.getText().toString().trim();wordsPerMinute=speed.getProgress()+60;scriptText.setText(script);scriptScroll.setVisibility(script.isEmpty()?View.GONE:View.VISIBLE);scriptScroll.scrollTo(0,0);scriptButton.setText(script.isEmpty()?"Script":"Script ✓");}).setNeutralButton("Hide",(d,k)->{scriptScroll.setVisibility(View.GONE);}).setNegativeButton("Cancel",null).show();}
 private boolean locked(){return recording!=null||starting||stopping;}
 @Override public void onCreate(Bundle b){super.onCreate(b);front=getIntent().getBooleanExtra("front",false);String requested=getIntent().getStringExtra("director");if(requested!=null)creatorType=requested;shots=shotPlan(creatorType);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101317);status=new TextView(this);status.setTextColor(Color.WHITE);status.setGravity(Gravity.CENTER);status.setPadding(8,dp(12),8,dp(12));status.setText("PROLENS VIDEO • initializing");root.addView(status);director=new TextView(this);director.setTextColor(0xffe5c68c);director.setGravity(Gravity.CENTER);director.setTextSize(12);director.setText("AI Director • starting");root.addView(director);detector=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build());initBeauty();
  preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);FrameLayout frame=new FrameLayout(this);frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
  faceOverlay=new View(this){final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(android.graphics.Canvas canvas){super.onDraw(canvas);if(faceBox==null)return;pen.setColor(focusLocked?0xff77e0ab:0xffe5c68c);pen.setStyle(android.graphics.Paint.Style.STROKE);pen.setStrokeWidth(dp(2));canvas.drawRoundRect(faceBox,dp(8),dp(8),pen);}};frame.addView(faceOverlay,new FrameLayout.LayoutParams(-1,-1));scriptScroll=new ScrollView(this);scriptScroll.setBackgroundColor(0xb8101010);scriptText=new TextView(this);scriptText.setTextColor(Color.WHITE);scriptText.setTextSize(20);scriptText.setGravity(Gravity.CENTER);scriptText.setPadding(dp(14),dp(10),dp(14),dp(40));scriptScroll.addView(scriptText,new ScrollView.LayoutParams(-1,-2));FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,dp(140),Gravity.TOP);sp.setMargins(dp(12),dp(8),dp(12),0);frame.addView(scriptScroll,sp);scriptScroll.setVisibility(View.GONE);
 root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));shotText=new TextView(this);shotText.setTextColor(0xffe5c68c);shotText.setGravity(Gravity.CENTER);shotText.setTextSize(13);shotText.setPadding(dp(8),dp(5),dp(8),dp(5));root.addView(shotText);shotText.setText(creatorType+" • 1/"+shots.length+" • "+shots[0]);
  LinearLayout settings=new LinearLayout(this);root.addView(settings);quality=button(settings,"Quality");flip=button(settings,"Flip");light=button(settings,"Light");scriptButton=button(settings,"Script");scriptButton.setOnClickListener(v->editScript());nextShot=button(settings,"Next shot");nextShot.setOnClickListener(v->{if(locked())return;shotIndex=(shotIndex+1)%shots.length;shotText.setText(creatorType+" • "+(shotIndex+1)+"/"+shots.length+" • "+shots[shotIndex]);});
  audio=new CheckBox(this);audio.setText("Record microphone audio");audio.setTextColor(Color.WHITE);audio.setChecked(false);root.addView(audio);
  LinearLayout row=new LinearLayout(this);root.addView(row);back=button(row,"Photo");record=button(row,"● Record");pause=button(row,"Pause");pause.setEnabled(false);editVideo=button(row,"Edit");editVideo.setContentDescription("Edit saved recording or import a video");editVideo.setOnClickListener(v->{if(locked())return;Intent edit=new Intent(this,VideoEditActivity.class);if(latestVideo!=null)edit.setData(latestVideo);edit.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(edit);});StudioSafeArea.show(this,root,0xff101114);
  back.setOnClickListener(v->{if(!locked())finish();});flip.setOnClickListener(v->{if(!locked()&&!binding){front=!front;bind();}});quality.setOnClickListener(v->choose());record.setOnClickListener(v->{if(recording!=null){stopRecording();}else if(!starting&&!stopping&&!binding&&video!=null){if(audio.isChecked()&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},12);else startRecording();}});
  pause.setOnClickListener(v->{if(recording!=null&&!stopping&&!starting){if(paused)recording.resume();else recording.pause();}});light.setOnClickListener(v->{if(camera!=null&&camera.getCameraInfo().hasFlashUnit()){Integer t=camera.getCameraInfo().getTorchState().getValue();camera.getCameraControl().enableTorch(t==null||t!=TorchState.ON);}});
  preview.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP&&camera!=null){v.performClick();manualUntil=android.os.SystemClock.elapsedRealtime()+4000;focusLocked=false;MeteringPoint pt=preview.getMeteringPointFactory().createPoint(e.getX(),e.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(pt).setAutoCancelDuration(3,TimeUnit.SECONDS).build());}return true;});
  record.setEnabled(false);if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){finish();return;}var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{try{if(!isDestroyed()){provider=future.get();bind();}}catch(Exception e){status.setText("Video camera unavailable");}},ContextCompat.getMainExecutor(this));
 }
 private String name(Quality q){return q.equals(Quality.UHD)?"4K":q.equals(Quality.FHD)?"1080p":q.equals(Quality.HD)?"720p":"SD";}
 private void unbind(){analysisGeneration++;if(analysis!=null){analysis.clearAnalyzer();if(provider!=null)provider.unbind(analysis);analysis=null;}clearFace();if(provider!=null){if(p!=null&&video!=null)provider.unbind(p,video);else if(p!=null)provider.unbind(p);}p=null;video=null;camera=null;}
 private void bind(){if(provider==null||locked())return;binding=true;record.setEnabled(false);try{unbind();CameraSelector sel=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
  supported=Recorder.getVideoCapabilities(provider.getCameraInfo(sel)).getSupportedQualities(DynamicRange.SDR);if(supported.isEmpty())throw new IllegalStateException("No supported video quality");
  if(!supported.contains(chosen))chosen=supported.get(0);Recorder rec=new Recorder.Builder().setQualitySelector(QualitySelector.from(chosen)).build();
  video=VideoCapture.withOutput(rec);int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();video.setTargetRotation(rotation);
  p=new Preview.Builder().setTargetRotation(rotation).build();p.setSurfaceProvider(preview.getSurfaceProvider());try{
   int generation=analysisGeneration;analysis=new ImageAnalysis.Builder().setTargetResolution(new android.util.Size(640,480)).setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
   analysis.setAnalyzer(worker,f->analyzeFace(f,generation));
   ViewPort vp=preview.getViewPort();if(vp==null)throw new IllegalStateException("Preview not ready");
   UseCaseGroup group=new UseCaseGroup.Builder().setViewPort(vp).addUseCase(p).addUseCase(video).addUseCase(analysis).build();
   camera=provider.bindToLifecycle(this,sel,group);director.setText(beautyPreview?"AI Director • beauty preview only; original MP4":"AI Director • face tracking");
  }catch(Exception unsupported){if(analysis!=null){analysis.clearAnalyzer();provider.unbind(analysis);analysis=null;}provider.unbind(p,video);camera=provider.bindToLifecycle(this,sel,p,video);director.setText("Standard recording • AI unavailable at this quality");}
  quality.setText(name(chosen));light.setEnabled(camera.getCameraInfo().hasFlashUnit());status.setText("PROLENS VIDEO • "+name(chosen)+" • SDR");record.setEnabled(true);
 }catch(Exception e){status.setText("Video setup failed • try another camera");}finally{binding=false;}}
 @androidx.annotation.OptIn(markerClass={androidx.camera.core.ExperimentalGetImage.class,androidx.camera.view.TransformExperimental.class})
 private void analyzeFace(ImageProxy frame,int generation){
  long now=android.os.SystemClock.elapsedRealtime();if(generation!=analysisGeneration||now-lastFrame<250){frame.close();return;}lastFrame=now;
  try{android.media.Image image=frame.getImage();if(image==null){frame.close();return;}ImageProxyTransformFactory factory=new ImageProxyTransformFactory();factory.setUsingRotationDegrees(true);OutputTransform source=factory.getOutputTransform(frame);
   detector.process(InputImage.fromMediaImage(image,frame.getImageInfo().getRotationDegrees())).addOnSuccessListener(ContextCompat.getMainExecutor(this),faces->{if(generation!=analysisGeneration||isDestroyed()||camera==null||!getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return;updateFace(faces.size()==1?faces.get(0):null,source,now);}).addOnFailureListener(ContextCompat.getMainExecutor(this),err->{if(generation==analysisGeneration&&!isDestroyed()){clearFace();director.setText("AI analysis unavailable • original recording");}}).addOnCompleteListener(Runnable::run,t->frame.close());
  }catch(Exception e){frame.close();}
 }
 @androidx.annotation.OptIn(markerClass=androidx.camera.view.TransformExperimental.class)
 private void updateFace(Face face,OutputTransform source,long frameAt){
  long now=android.os.SystemClock.elapsedRealtime();if(face==null||now-frameAt>850){clearFace();director.setText("AI Director • frame one face");return;}OutputTransform target=preview.getOutputTransform();if(target==null){clearFace();return;}
  android.graphics.RectF box=new android.graphics.RectF(face.getBoundingBox());try{new CoordinateTransform(source,target).mapRect(box);}catch(Exception e){clearFace();return;}
  if(box.width()<dp(25)||box.centerX()<0||box.centerX()>preview.getWidth()||box.centerY()<0||box.centerY()>preview.getHeight()){clearFace();return;}
  if(faceBox!=null){box.left=.65f*faceBox.left+.35f*box.left;box.right=.65f*faceBox.right+.35f*box.right;box.top=.65f*faceBox.top+.35f*box.top;box.bottom=.65f*faceBox.bottom+.35f*box.bottom;}
  faceBox=box;setBeauty(box);faceOverlay.invalidate();float x=box.centerX(),y=box.top+box.height()*.40f;
  boolean moved=focusX<0||Math.abs(focusX-x)>Math.max(dp(18),box.width()*.18f)||Math.abs(focusY-y)>Math.max(dp(18),box.height()*.16f);
  if(moved)focusLocked=false;
  if(!focusPending&&now>=manualUntil&&now-focusAt>=1800&&(moved||!focusLocked||now-focusAt>4500)){
   focusAt=now;focusX=x;focusY=y;focusPending=true;final Camera active=camera;final int gen=analysisGeneration;
   try{FocusMeteringAction action=new FocusMeteringAction.Builder(preview.getMeteringPointFactory().createPoint(x,y,.2f),FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE).setAutoCancelDuration(5,TimeUnit.SECONDS).build();
   if(!active.getCameraInfo().isFocusMeteringSupported(action)){focusPending=false;}else{var future=active.getCameraControl().startFocusAndMetering(action);future.addListener(()->{if(gen!=analysisGeneration||active!=camera||isDestroyed())return;focusPending=false;try{focusLocked=future.get().isFocusSuccessful();}catch(Exception e){focusLocked=false;}faceOverlay.invalidate();},ContextCompat.getMainExecutor(this));}}catch(Exception e){focusPending=false;}
  }
  director.setText((focusLocked?"Face focused":focusPending?"AI focusing":"Face detected")+(beautyPreview?" • beauty preview only":" • original video"));
 }
 private void choose(){if(locked()||binding||supported.isEmpty())return;String[] labels=new String[supported.size()];for(int i=0;i<labels.length;i++)labels[i]=name(supported.get(i));new android.app.AlertDialog.Builder(this).setTitle("Supported recording resolution").setItems(labels,(d,i)->{chosen=supported.get(i);bind();}).show();}
 private void controls(boolean recordingNow){quality.setEnabled(!recordingNow);flip.setEnabled(!recordingNow);back.setEnabled(!recordingNow);audio.setEnabled(!recordingNow);scriptButton.setEnabled(!recordingNow);nextShot.setEnabled(!recordingNow);editVideo.setEnabled(!recordingNow);pause.setEnabled(recordingNow&&!starting&&!stopping);record.setText(recordingNow?"■ Stop":"● Record");}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] grant){super.onRequestPermissionsResult(r,p,grant);if(r==12){if(grant.length>0&&grant[0]==PackageManager.PERMISSION_GRANTED&&video!=null&&!locked())startRecording();else{audio.setChecked(false);status.setText("Microphone denied • tap Record for silent video");}}}
 private void startRecording(){if(video==null||locked())return;starting=true;stopping=false;paused=false;final int id=++token;controls(true);record.setEnabled(false);status.setText("Starting video");
  try{ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,"ProLens_Video_"+System.currentTimeMillis()+".mp4");v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");v.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/ProLensAI");MediaStoreOutputOptions options=new MediaStoreOutputOptions.Builder(getContentResolver(),MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(v).build();
  PendingRecording pending=video.getOutput().prepareRecording(this,options);if(audio.isChecked()&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)pending=pending.withAudioEnabled();
  recording=pending.start(ContextCompat.getMainExecutor(this),event->{if(id!=token||isDestroyed())return;
   if(event instanceof VideoRecordEvent.Start){starting=false;if(!stopping){record.setEnabled(true);pause.setEnabled(true);startPrompt(true);}}
   else if(event instanceof VideoRecordEvent.Pause){paused=true;stopPrompt();pause.setText("Resume");}
   else if(event instanceof VideoRecordEvent.Resume){paused=false;startPrompt(false);pause.setText("Pause");}
   else if(event instanceof VideoRecordEvent.Finalize){VideoRecordEvent.Finalize fin=(VideoRecordEvent.Finalize)event;stopPrompt();recording=null;starting=false;stopping=false;paused=false;pause.setText("Pause");controls(false);record.setEnabled(video!=null);status.setText(fin.hasError()?"Video ended • error "+fin.getError():"Video saved • tap Edit to polish");if(!fin.hasError()&&!android.net.Uri.EMPTY.equals(fin.getOutputResults().getOutputUri()))latestVideo=fin.getOutputResults().getOutputUri();return;}
   long sec=event.getRecordingStats().getRecordedDurationNanos()/1000000000;status.setText(String.format(java.util.Locale.US,"%s • %02d:%02d • %s",stopping?"Saving":paused?"Paused":"Recording",sec/60,sec%60,name(chosen)));
  });
 }catch(Exception e){recording=null;starting=false;controls(false);record.setEnabled(true);status.setText("Recording unavailable");}}
 private void stopRecording(){if(recording!=null&&!stopping){stopPrompt();stopping=true;record.setEnabled(false);pause.setEnabled(false);recording.stop();}}
 @Override protected void onStop(){stopRecording();super.onStop();}
 @Override protected void onDestroy(){stopPrompt();stopRecording();unbind();if(detector!=null)detector.close();worker.shutdown();super.onDestroy();}
}
