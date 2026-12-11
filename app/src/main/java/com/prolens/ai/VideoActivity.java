package com.prolens.ai;
import android.Manifest;
import android.content.ContentValues;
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
public class VideoActivity extends ComponentActivity{
 private PreviewView preview;private TextView status;private Button record,quality,flip,back,pause,light;private CheckBox audio;
 private ProcessCameraProvider provider;private Preview p;private VideoCapture<Recorder> video;private Camera camera;private Recording recording;private boolean front,binding,starting,paused,stopping;private Quality chosen=Quality.FHD;private List<Quality> supported=new ArrayList<>();private int token;
 private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 private Button button(LinearLayout row,String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(12);row.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));return b;}
 private boolean locked(){return recording!=null||starting||stopping;}
 @Override public void onCreate(Bundle b){super.onCreate(b);front=getIntent().getBooleanExtra("front",false);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101317);status=new TextView(this);status.setTextColor(Color.WHITE);status.setGravity(Gravity.CENTER);status.setPadding(8,dp(12),8,dp(12));status.setText("PROLENS VIDEO • initializing");root.addView(status);
  preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout settings=new LinearLayout(this);root.addView(settings);quality=button(settings,"Quality");flip=button(settings,"Flip");light=button(settings,"Light");
  audio=new CheckBox(this);audio.setText("Record microphone audio");audio.setTextColor(Color.WHITE);audio.setChecked(false);root.addView(audio);
  LinearLayout row=new LinearLayout(this);root.addView(row);back=button(row,"Photo");record=button(row,"● Record");pause=button(row,"Pause");pause.setEnabled(false);setContentView(root);
 if(android.os.Build.VERSION.SDK_INT>=35){
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
   androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout());
   view.setPadding(safe.left,safe.top,safe.right,safe.bottom);return insets;
  });androidx.core.view.ViewCompat.requestApplyInsets(root);
 }
  back.setOnClickListener(v->{if(!locked())finish();});flip.setOnClickListener(v->{if(!locked()&&!binding){front=!front;bind();}});quality.setOnClickListener(v->choose());record.setOnClickListener(v->{if(recording!=null){stopRecording();}else if(!starting&&!stopping&&!binding&&video!=null){if(audio.isChecked()&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},12);else startRecording();}});
  pause.setOnClickListener(v->{if(recording!=null&&!stopping&&!starting){if(paused)recording.resume();else recording.pause();}});light.setOnClickListener(v->{if(camera!=null&&camera.getCameraInfo().hasFlashUnit()){Integer t=camera.getCameraInfo().getTorchState().getValue();camera.getCameraControl().enableTorch(t==null||t!=TorchState.ON);}});
  preview.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP&&camera!=null){v.performClick();MeteringPoint pt=preview.getMeteringPointFactory().createPoint(e.getX(),e.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(pt).setAutoCancelDuration(3,TimeUnit.SECONDS).build());}return true;});
  record.setEnabled(false);if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){finish();return;}var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{try{if(!isDestroyed()){provider=future.get();bind();}}catch(Exception e){status.setText("Video camera unavailable");}},ContextCompat.getMainExecutor(this));
 }
 private String name(Quality q){return q.equals(Quality.UHD)?"4K":q.equals(Quality.FHD)?"1080p":q.equals(Quality.HD)?"720p":"SD";}
 private void unbind(){if(provider!=null){if(p!=null&&video!=null)provider.unbind(p,video);else if(p!=null)provider.unbind(p);}p=null;video=null;camera=null;}
 private void bind(){if(provider==null||locked())return;binding=true;record.setEnabled(false);try{unbind();CameraSelector sel=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
  supported=Recorder.getVideoCapabilities(provider.getCameraInfo(sel)).getSupportedQualities(DynamicRange.SDR);if(supported.isEmpty())throw new IllegalStateException("No supported video quality");
  if(!supported.contains(chosen))chosen=supported.get(0);Recorder rec=new Recorder.Builder().setQualitySelector(QualitySelector.from(chosen)).build();
  video=VideoCapture.withOutput(rec);int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();video.setTargetRotation(rotation);
  p=new Preview.Builder().setTargetRotation(rotation).build();p.setSurfaceProvider(preview.getSurfaceProvider());camera=provider.bindToLifecycle(this,sel,p,video);quality.setText(name(chosen));light.setEnabled(camera.getCameraInfo().hasFlashUnit());status.setText("PROLENS VIDEO • "+name(chosen)+" • SDR");record.setEnabled(true);
 }catch(Exception e){status.setText("Video setup failed • try another camera");}finally{binding=false;}}
 private void choose(){if(locked()||binding||supported.isEmpty())return;String[] labels=new String[supported.size()];for(int i=0;i<labels.length;i++)labels[i]=name(supported.get(i));new android.app.AlertDialog.Builder(this).setTitle("Supported recording resolution").setItems(labels,(d,i)->{chosen=supported.get(i);bind();}).show();}
 private void controls(boolean recordingNow){quality.setEnabled(!recordingNow);flip.setEnabled(!recordingNow);back.setEnabled(!recordingNow);audio.setEnabled(!recordingNow);pause.setEnabled(recordingNow&&!starting&&!stopping);record.setText(recordingNow?"■ Stop":"● Record");}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] grant){super.onRequestPermissionsResult(r,p,grant);if(r==12){if(grant.length>0&&grant[0]==PackageManager.PERMISSION_GRANTED&&video!=null&&!locked())startRecording();else{audio.setChecked(false);status.setText("Microphone denied • tap Record for silent video");}}}
 private void startRecording(){if(video==null||locked())return;starting=true;stopping=false;paused=false;final int id=++token;controls(true);record.setEnabled(false);status.setText("Starting video");
  try{ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,"ProLens_Video_"+System.currentTimeMillis()+".mp4");v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");v.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/ProLensAI");MediaStoreOutputOptions options=new MediaStoreOutputOptions.Builder(getContentResolver(),MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(v).build();
  PendingRecording pending=video.getOutput().prepareRecording(this,options);if(audio.isChecked()&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)pending=pending.withAudioEnabled();
  recording=pending.start(ContextCompat.getMainExecutor(this),event->{if(id!=token||isDestroyed())return;
   if(event instanceof VideoRecordEvent.Start){starting=false;if(!stopping){record.setEnabled(true);pause.setEnabled(true);}}
   else if(event instanceof VideoRecordEvent.Pause){paused=true;pause.setText("Resume");}
   else if(event instanceof VideoRecordEvent.Resume){paused=false;pause.setText("Pause");}
   else if(event instanceof VideoRecordEvent.Finalize){VideoRecordEvent.Finalize fin=(VideoRecordEvent.Finalize)event;recording=null;starting=false;stopping=false;paused=false;pause.setText("Pause");controls(false);record.setEnabled(video!=null);status.setText(fin.hasError()?"Video ended • error "+fin.getError():"Video saved • Movies/ProLensAI");return;}
   long sec=event.getRecordingStats().getRecordedDurationNanos()/1000000000;status.setText(String.format(java.util.Locale.US,"%s • %02d:%02d • %s",stopping?"Saving":paused?"Paused":"Recording",sec/60,sec%60,name(chosen)));
  });
 }catch(Exception e){recording=null;starting=false;controls(false);record.setEnabled(true);status.setText("Recording unavailable");}}
 private void stopRecording(){if(recording!=null&&!stopping){stopping=true;record.setEnabled(false);pause.setEnabled(false);recording.stop();}}
 @Override protected void onStop(){stopRecording();super.onStop();}
 @Override protected void onDestroy(){stopRecording();unbind();super.onDestroy();}
}
