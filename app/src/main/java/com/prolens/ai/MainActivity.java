package com.prolens.ai;
import android.Manifest;
import android.content.ContentValues;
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
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
public class MainActivity extends ComponentActivity {
 private PreviewView preview; private TextView status,metrics; private Button auto,shutter,flip;
 private ProcessCameraProvider provider; private Camera camera; private ImageCapture capture; private ImageAnalysis analysis;
 private final ExecutorService worker=Executors.newSingleThreadExecutor(); private FaceDetector detector;
 private boolean front,armed,busy; private int generation,stable; private long readySince; private volatile long lastAnalysis;
 private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 private TextView text(String s,int n){TextView t=new TextView(this);t.setText(s);t.setTextSize(n);t.setTextColor(Color.WHITE);t.setGravity(Gravity.CENTER);t.setPadding(4,dp(8),4,dp(8));return t;}
 private Button button(LinearLayout row,String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);row.addView(b,new LinearLayout.LayoutParams(0,dp(54),1));return b;}
 @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
 detector=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build());
 LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.rgb(13,15,19));root.addView(text("PROLENS AI • NATURAL",20));status=text("Starting camera",16);root.addView(status);
 preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
 metrics=text("Lighting • Detail • Framing",13);root.addView(metrics);
 LinearLayout zoom=new LinearLayout(this);root.addView(zoom);for(float ratio:new float[]{1,2,3,5})button(zoom,(int)ratio+"×").setOnClickListener(v->zoom(ratio));
 LinearLayout controls=new LinearLayout(this);root.addView(controls);auto=button(controls,"Auto: OFF");shutter=button(controls,"Capture");flip=button(controls,"Flip");root.addView(text("No face filters • Saves to Gallery",12));setContentView(root);
 auto.setOnClickListener(v->{armed=!armed;reset();auto.setText(armed?"Auto: ON":"Auto: OFF");});shutter.setOnClickListener(v->shoot());flip.setOnClickListener(v->{if(!busy&&provider!=null){front=!front;bind();}});
 preview.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP&&camera!=null){v.performClick();MeteringPoint p=preview.getMeteringPointFactory().createPoint(e.getX(),e.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(p).setAutoCancelDuration(3,TimeUnit.SECONDS).build());reset();}return true;});
 if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)start();else requestPermissions(new String[]{Manifest.permission.CAMERA},10);}
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] result){super.onRequestPermissionsResult(code,p,result);if(code==10){if(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED)start();else status.setText("Camera permission required");}}
 private void start(){var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{try{if(!isDestroyed()){provider=future.get();bind();}}catch(Exception e){status.setText("Camera unavailable");}},ContextCompat.getMainExecutor(this));}
 private void bind(){int token=++generation;reset();camera=null;capture=null;if(analysis!=null)analysis.clearAnalyzer();provider.unbindAll();try{CameraSelector selector=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
 int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();
 Preview p=new Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(rotation).build();p.setSurfaceProvider(preview.getSurfaceProvider());
 capture=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(rotation).build();
 analysis=new ImageAnalysis.Builder().setTargetResolution(new Size(640,480)).setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
 analysis.setAnalyzer(worker,f->analyze(f,token));camera=provider.bindToLifecycle(this,selector,p,capture,analysis);status.setText("Frame one face");}catch(Exception e){camera=null;capture=null;status.setText("Could not start camera");}}
 private void zoom(float ratio){if(camera==null)return;ZoomState z=camera.getCameraInfo().getZoomState().getValue();if(z!=null)camera.getCameraControl().setZoomRatio(Math.max(z.getMinZoomRatio(),Math.min(z.getMaxZoomRatio(),ratio)));reset();}
 private void reset(){stable=0;readySince=0;}
 @androidx.annotation.OptIn(markerClass=androidx.camera.core.ExperimentalGetImage.class)
 private void analyze(ImageProxy f,int token){long now=SystemClock.elapsedRealtime();if(now-lastAnalysis<300){f.close();return;}lastAnalysis=now;
 try{ImageProxy.PlaneProxy y=f.getPlanes()[0];ByteBuffer b=y.getBuffer().duplicate();int base=b.position(),stride=y.getRowStride(),pix=y.getPixelStride(),w=f.getWidth(),h=f.getHeight();double sum=0,edges=0,clip=0;int n=0;
 for(int j=h/4+4;j<3*h/4-4;j+=5)for(int i=w/4+4;i<3*w/4-4;i+=5){int ix=base+j*stride+i*pix,a=b.get(ix)&255;sum+=a;edges+=Math.abs((b.get(ix+2*pix)&255)-(b.get(ix-2*pix)&255))+Math.abs((b.get(ix+2*stride)&255)-(b.get(ix-2*stride)&255));if(a<12||a>245)clip++;n++;}
 final boolean light=n>0&&sum/n>65&&sum/n<210&&clip/n<.22,detail=n>0&&edges/n>10;android.media.Image media=f.getImage();if(media==null){f.close();return;}int rot=f.getImageInfo().getRotationDegrees(),rw=(rot==90||rot==270)?h:w,rh=(rot==90||rot==270)?w:h;
 detector.process(InputImage.fromMediaImage(media,rot)).addOnSuccessListener(ContextCompat.getMainExecutor(this),faces->{if(token!=generation||isDestroyed()||!getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return;
 Face face=faces.size()==1?faces.get(0):null;boolean centered=false,eyes=true;if(face!=null){Rect r=face.getBoundingBox();centered=Math.abs(r.exactCenterX()-rw/2f)<rw*.20f&&Math.abs(r.exactCenterY()-rh/2f)<rh*.24f&&r.width()>rw*.15f&&r.width()<rw*.8f&&Math.abs(face.getHeadEulerAngleY())<25;Float l=face.getLeftEyeOpenProbability(),rr=face.getRightEyeOpenProbability();eyes=(l==null||l>.3f)&&(rr==null||rr>.3f);}
 metrics.setText("Lighting: "+(light?"Good":"Adjust")+" | Detail: "+(detail?"Good":"Low")+" | Framing: "+(centered?"Good":"Adjust"));boolean ready=face!=null&&centered&&eyes&&light&&detail;if(ready){if(stable++==0)readySince=SystemClock.elapsedRealtime();}else reset();
 if(!busy){status.setTextColor(ready?Color.rgb(119,224,171):Color.WHITE);status.setText(face==null?"Frame one face":!light?"Find softer even light":!centered?"Center face and look at camera":!eyes?"Keep eyes open":!detail?"Hold steady and tap to focus":"Ready • natural portrait");if(armed&&ready&&stable>=3&&SystemClock.elapsedRealtime()-readySince>=750)shoot();}
 }).addOnFailureListener(ContextCompat.getMainExecutor(this),e->{if(token==generation&&!isDestroyed()){reset();status.setText("Analysis unavailable; manual capture works");}}).addOnCompleteListener(Runnable::run,t->f.close());
 }catch(Exception e){f.close();runOnUiThread(()->{if(token==generation&&!isDestroyed()){reset();status.setText("Analysis unavailable");}});}}
 private void shoot(){if(capture==null||busy)return;busy=true;armed=false;reset();auto.setText("Auto: OFF");shutter.setEnabled(false);flip.setEnabled(false);status.setText("Capturing");
 ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,"ProLens_"+System.currentTimeMillis()+".jpg");v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/ProLensAI");
 ImageCapture.OutputFileOptions out=new ImageCapture.OutputFileOptions.Builder(getContentResolver(),MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v).build();capture.takePicture(out,ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){public void onImageSaved(ImageCapture.OutputFileResults r){finishCapture("Saved to Gallery");Toast.makeText(MainActivity.this,"Photo saved",Toast.LENGTH_SHORT).show();}public void onError(ImageCaptureException e){finishCapture("Capture failed");}});}
 private void finishCapture(String s){busy=false;shutter.setEnabled(true);flip.setEnabled(true);status.setText(s);}
 @Override protected void onStop(){super.onStop();armed=false;reset();if(auto!=null)auto.setText("Auto: OFF");}
 @Override protected void onDestroy(){generation++;if(analysis!=null)analysis.clearAnalyzer();if(provider!=null)provider.unbindAll();detector.close();worker.shutdown();super.onDestroy();}
}
