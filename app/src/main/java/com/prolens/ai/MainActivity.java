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
public class MainActivity extends ComponentActivity {
 private ExtensionsManager extensions; private int mode=0; private boolean binding; private Button modeButton,torchButton; private TextView resolution; private ScaleGestureDetector pinch; private PreviewView preview; private TextView status,metrics; private Button auto,shutter,flip;
 private ProcessCameraProvider provider; private Camera camera; private ImageCapture capture; private ImageAnalysis analysis;
 private final ExecutorService worker=Executors.newSingleThreadExecutor(); private FaceDetector detector;
 private boolean front,armed,busy; private int generation,stable; private long readySince; private volatile long lastAnalysis;
 private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
 private TextView text(String s,int n){TextView t=new TextView(this);t.setText(s);t.setTextSize(n);t.setTextColor(Color.WHITE);t.setGravity(Gravity.CENTER);t.setPadding(4,dp(8),4,dp(8));return t;}
 private Button button(LinearLayout row,String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);row.addView(b,new LinearLayout.LayoutParams(0,dp(54),1));return b;}
 @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
 detector=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build());
 LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.rgb(13,15,19));root.addView(text("PROLENS AI • ULTRA v0.2",20));status=text("Starting camera",16);root.addView(status);
 preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
 metrics=text("Lighting • Detail • Framing",13);root.addView(metrics);
 resolution=text("Resolution: detecting",12);root.addView(resolution);
 LinearLayout modes=new LinearLayout(this);root.addView(modes);modeButton=button(modes,"Mode: Natural");modeButton.setOnClickListener(v->chooseMode());button(modes,"Samsung Camera").setOnClickListener(v->openNative());
 LinearLayout exposure=new LinearLayout(this);root.addView(exposure);button(exposure,"EV −").setOnClickListener(v->adjustEv(-1));button(exposure,"EV +").setOnClickListener(v->adjustEv(1));torchButton=button(exposure,"Light");torchButton.setOnClickListener(v->{if(camera!=null&&camera.getCameraInfo().hasFlashUnit()){Integer t=camera.getCameraInfo().getTorchState().getValue();camera.getCameraControl().enableTorch(t==null||t!=TorchState.ON);}});
 LinearLayout zoom=new LinearLayout(this);root.addView(zoom);for(float ratio:new float[]{.6f,1,2,3,5,10})button(zoom,(ratio<1?"0.6":String.valueOf((int)ratio))+"×").setOnClickListener(v->zoom(ratio));
 LinearLayout controls=new LinearLayout(this);root.addView(controls);auto=button(controls,"Auto: OFF");shutter=button(controls,"Capture");flip=button(controls,"Flip");root.addView(text("No face filters • Saves to Gallery",12));setContentView(root);
 auto.setOnClickListener(v->{if(mode!=0||binding||busy)return;armed=!armed;reset();auto.setText(armed?"Auto: ON":"Auto: OFF");});shutter.setOnClickListener(v->shoot());flip.setOnClickListener(v->{if(!busy&&!binding&&provider!=null){front=!front;mode=0;bind();}});
 pinch=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){if(camera!=null){ZoomState z=camera.getCameraInfo().getZoomState().getValue();if(z!=null)zoom(z.getZoomRatio()*d.getScaleFactor());}return true;}});
 preview.setOnTouchListener((v,e)->{pinch.onTouchEvent(e);if(e.getAction()==MotionEvent.ACTION_UP&&camera!=null&&!pinch.isInProgress()){v.performClick();MeteringPoint p=preview.getMeteringPointFactory().createPoint(e.getX(),e.getY());camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(p).setAutoCancelDuration(3,TimeUnit.SECONDS).build());reset();}return true;});
 if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)start();else requestPermissions(new String[]{Manifest.permission.CAMERA},10);}
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] result){super.onRequestPermissionsResult(code,p,result);if(code==10){if(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED)start();else status.setText("Camera permission required");}}
 private void start(){var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{try{if(!isDestroyed()){provider=future.get();bind();var ef=ExtensionsManager.getInstanceAsync(this,provider);ef.addListener(()->{try{if(!isDestroyed())extensions=ef.get();}catch(Exception ignored){}},ContextCompat.getMainExecutor(this));}}catch(Exception e){status.setText("Camera unavailable");}},ContextCompat.getMainExecutor(this));}
 private CameraSelector baseSelector(){return front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;}
 private int extensionMode(int m){switch(m){case 1:return ExtensionMode.NIGHT;case 2:return ExtensionMode.HDR;case 3:return ExtensionMode.BOKEH;case 4:return ExtensionMode.AUTO;default:return ExtensionMode.NONE;}}
 private String modeName(int m){return new String[]{"Natural","Night","HDR","Portrait","Auto HDR/Night","High detail"}[m];}
 private boolean available(int m){try{return m==0||m==5||(extensions!=null&&extensions.isExtensionAvailable(baseSelector(),extensionMode(m)));}catch(Exception e){return false;}}
 private void chooseMode(){if(provider==null||busy||binding)return;String[] names=new String[6];for(int i=0;i<6;i++)names[i]=modeName(i)+(available(i)?"":" (unavailable)");new android.app.AlertDialog.Builder(this).setTitle("Camera processing").setItems(names,(d,i)->{if(!available(i)){Toast.makeText(this,"Not exposed for this camera",Toast.LENGTH_SHORT).show();return;}mode=i;bind();}).show();}
 private void openNative(){if(busy)return;try{android.content.Intent i=new android.content.Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);i.setPackage("com.sec.android.app.camera");startActivity(i);}catch(Exception e){try{startActivity(new android.content.Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));}catch(Exception ex){Toast.makeText(this,"Camera app unavailable",Toast.LENGTH_SHORT).show();}}}
 private void adjustEv(int direction){if(camera==null)return;ExposureState e=camera.getCameraInfo().getExposureState();if(!e.isExposureCompensationSupported()){Toast.makeText(this,"EV unavailable in this mode",Toast.LENGTH_SHORT).show();return;}int index=Math.max(e.getExposureCompensationRange().getLower(),Math.min(e.getExposureCompensationRange().getUpper(),e.getExposureCompensationIndex()+direction));camera.getCameraControl().setExposureCompensationIndex(index);Toast.makeText(this,String.format(java.util.Locale.US,"EV %.2f",index*e.getExposureCompensationStep().doubleValue()),Toast.LENGTH_SHORT).show();reset();}
 private void bind(){binding=true;int token=++generation;reset();armed=false;auto.setText("Auto: OFF");auto.setEnabled(false);camera=null;capture=null;if(analysis!=null)analysis.clearAnalyzer();analysis=null;provider.unbindAll();try{
 CameraSelector selector=baseSelector();if(!available(mode))mode=0;if(mode>=1&&mode<=4)selector=extensions.getExtensionEnabledCameraSelector(selector,extensionMode(mode));
 int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();
 Preview p=new Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(rotation).build();p.setSurfaceProvider(preview.getSurfaceProvider());
 ImageCapture.Builder cb=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setTargetRotation(rotation).setJpegQuality(100);
 if(mode==5)cb.setResolutionSelector(new ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY).setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE).build());else cb.setTargetAspectRatio(AspectRatio.RATIO_4_3);
 capture=cb.build();
 if(mode==0){analysis=new ImageAnalysis.Builder().setTargetResolution(new Size(640,480)).setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();analysis.setAnalyzer(worker,f->analyze(f,token));camera=provider.bindToLifecycle(this,selector,p,capture,analysis);auto.setEnabled(true);status.setText("Frame one face");}else{camera=provider.bindToLifecycle(this,selector,p,capture);status.setText(mode==1?"Hold steady for Night capture":"Tap to focus, then capture");metrics.setText("Device processing • manual shutter");}
 modeButton.setText("Mode: "+modeName(mode));torchButton.setEnabled(camera.getCameraInfo().hasFlashUnit());ResolutionInfo ri=capture.getResolutionInfo();if(ri!=null){Size sz=ri.getResolution();resolution.setText("Capture: "+sz.getWidth()+" × "+sz.getHeight()+" (negotiated)");}else resolution.setText("Capture size: unavailable");
 }catch(Exception e){camera=null;capture=null;resolution.setText("Capture size: unavailable");if(mode!=0){mode=0;binding=false;Toast.makeText(this,"Mode could not start; using Natural",Toast.LENGTH_LONG).show();bind();return;}status.setText("Could not start camera");}finally{binding=false;}}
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
 private void shoot(){if(capture==null||busy||binding)return;busy=true;armed=false;reset();auto.setText("Auto: OFF");shutter.setEnabled(false);flip.setEnabled(false);modeButton.setEnabled(false);status.setText("Capturing");
 ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,"ProLens_"+System.currentTimeMillis()+".jpg");v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/ProLensAI");
 ImageCapture.OutputFileOptions out=new ImageCapture.OutputFileOptions.Builder(getContentResolver(),MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v).build();capture.takePicture(out,ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){public void onImageSaved(ImageCapture.OutputFileResults r){finishCapture("Saved to Gallery");Toast.makeText(MainActivity.this,"Photo saved",Toast.LENGTH_SHORT).show();}public void onError(ImageCaptureException e){finishCapture("Capture failed");}});}
 private void finishCapture(String s){busy=false;shutter.setEnabled(true);flip.setEnabled(true);modeButton.setEnabled(true);status.setText(s);}
 @Override protected void onStop(){super.onStop();armed=false;reset();if(auto!=null)auto.setText("Auto: OFF");}
 @Override protected void onDestroy(){generation++;if(analysis!=null)analysis.clearAnalyzer();if(provider!=null)provider.unbindAll();detector.close();worker.shutdown();super.onDestroy();}
}
