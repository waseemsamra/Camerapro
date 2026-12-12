package com.prolens.ai;
import android.app.Activity;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import androidx.camera.core.*;
import androidx.core.content.ContextCompat;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

final class CameraBenchmark {
 interface Listener {void progress(String msg);void finished(String report,boolean saved);}
 private static final String[] MODES={"Natural","Software HDR","Super Night","Mixed Light Portrait"};
 private final Activity activity;private final Camera camera;private final ImageCapture capture;private final ExecutorService worker;private final int budget;private final boolean front;private final Listener listener;
 private final Handler main=new Handler(Looper.getMainLooper());private final Executor executor;
 private final String run=String.valueOf(System.currentTimeMillis());
 private final StringBuilder report=new StringBuilder();
 private volatile boolean canceled=false;private int stage,base,low,high;private double step;private boolean bracket;private long begin,captureEnd;private File[] files;private int count;
 private final long[] hdrAe=new long[3],hdrSettle=new long[3],hdrJpeg=new long[3];
 // Restore the previous dark-first sequence while retaining semantic frame slots.
 private static final int[] HDR_ORDER={0,1,2};
 private long hdrBridge=-1;private boolean hdrBridgeConfirmed;
 CameraBenchmark(Activity a,Camera cam,ImageCapture cap,ExecutorService w,int budget,boolean front,Listener l){activity=a;camera=cam;capture=cap;worker=w;this.budget=budget;this.front=front;listener=l;executor=ContextCompat.getMainExecutor(a);}
 void start(){report.append("PROLENS AI CAMERA BENCHMARK\nBuild ").append(com.prolens.ai.BuildConfig.VERSION_NAME).append("\nRun ").append(run).append(" • ").append(front?"Front":"Rear").append(" camera • target 1×\nSame standard JPEG camera pipeline; flash off.\nMetrics are proxies, not a calibrated quality score.\n\n");
  try{camera.getCameraControl().enableTorch(false);ZoomState z=camera.getCameraInfo().getZoomState().getValue();if(z!=null){var f=camera.getCameraControl().setZoomRatio(Math.max(z.getMinZoomRatio(),Math.min(z.getMaxZoomRatio(),1f)));f.addListener(()->{try{f.get();prepareExposure();}catch(Exception e){failStart("Zoom could not be set");}},executor);}else prepareExposure();}catch(Exception e){failStart("Camera setup failed");}
 }
 private void prepareExposure(){if(canceled)return;try{ExposureState e=camera.getCameraInfo().getExposureState();base=e.getExposureCompensationIndex();if(e.isExposureCompensationSupported()){int zero=Math.max(e.getExposureCompensationRange().getLower(),Math.min(e.getExposureCompensationRange().getUpper(),0));var f=camera.getCameraControl().setExposureCompensationIndex(zero);f.addListener(()->{try{f.get();base=zero;main.postDelayed(()->next(),900);}catch(Exception ex){failStart("Exposure could not be set");}},executor);}else main.postDelayed(()->next(),900);}catch(Exception ex){failStart("Exposure setup failed");}}
 private void failStart(String msg){if(canceled)return;report.append(msg).append("\n");finish();}
 void cancel(){canceled=true;main.removeCallbacksAndMessages(null);try{camera.getCameraControl().setExposureCompensationIndex(base);}catch(Exception ignored){}}
 private void next(){if(canceled)return;if(stage>=MODES.length){finish();return;}
  begin=SystemClock.elapsedRealtime();count=0;bracket=false;Arrays.fill(hdrAe,-1);Arrays.fill(hdrSettle,-1);Arrays.fill(hdrJpeg,-1);hdrBridge=-1;hdrBridgeConfirmed=false;int n=stage==0?1:stage==1?3:stage==2?6:3;
  if(stage==1){try{ExposureState e=camera.getCameraInfo().getExposureState();step=e.getExposureCompensationStep().doubleValue();if(e.isExposureCompensationSupported()&&step>0){int d=Math.max(1,(int)Math.round(1.0/step));low=Math.max(e.getExposureCompensationRange().getLower(),base-d);high=Math.min(e.getExposureCompensationRange().getUpper(),base+Math.max(1,(int)Math.round((2.0/3.0)/step)));bracket=low<base&&high>base;}}catch(Exception ignored){}if(!bracket)n=1;}
  files=new File[n];try{for(int i=0;i<n;i++)files[i]=File.createTempFile("bench-",".jpg",activity.getCacheDir());}catch(Exception e){clean(files);report.append(MODES[stage]).append(": temporary storage unavailable\n\n");stage++;main.post(this::next);return;}
  take(0);
 }
 private void take(int position){if(canceled){clean(files);return;}if(position>=files.length){process();return;}
  final int slot=stage==1&&bracket?HDR_ORDER[position]:position;
  listener.progress("Benchmark "+(stage+1)+"/4 • "+MODES[stage]+" • frame "+(position+1)+"/"+files.length);
  if(stage==1&&bracket&&position>0){if(slot==2)bridgeExposure(position,slot);else requestBracket(position,slot);}else shot(position,slot);
 }
 private void bridgeExposure(int position,int slot){
  if(canceled){clean(files);return;}final long requested=SystemClock.elapsedRealtime();
  try{var f=camera.getCameraControl().setExposureCompensationIndex(base);f.addListener(()->{if(canceled){clean(files);return;}try{f.get();hdrBridgeConfirmed=true;}catch(Exception ignored){}hdrBridge=SystemClock.elapsedRealtime()-requested;requestBracket(position,slot);},executor);}catch(Exception e){hdrBridge=SystemClock.elapsedRealtime()-requested;requestBracket(position,slot);}
 }
 private void requestBracket(int position,int slot){
  if(canceled){clean(files);return;}final long requested=SystemClock.elapsedRealtime();
  try{var f=camera.getCameraControl().setExposureCompensationIndex(slot==1?low:high);f.addListener(()->{if(canceled){clean(files);return;}try{f.get();final long confirmed=SystemClock.elapsedRealtime();hdrAe[slot]=confirmed-requested;main.postDelayed(()->{hdrSettle[slot]=SystemClock.elapsedRealtime()-confirmed;shot(position,slot);},150);}catch(Exception e){skipBracket(position,slot);}},executor);}catch(Exception e){skipBracket(position,slot);}
 }
 private void skipBracket(int position,int slot){if(canceled){clean(files);return;}if(stage==1&&bracket&&position>0){files[slot].delete();take(position+1);}else process();}
 private void shot(int position,int slot){if(canceled){clean(files);return;}final long requested=SystemClock.elapsedRealtime();try{capture.takePicture(new ImageCapture.OutputFileOptions.Builder(files[slot]).build(),executor,new ImageCapture.OnImageSavedCallback(){public void onImageSaved(ImageCapture.OutputFileResults r){if(canceled){clean(files);return;}if(stage==1)hdrJpeg[slot]=SystemClock.elapsedRealtime()-requested;count++;take(position+1);}public void onError(ImageCaptureException e){if(canceled){clean(files);return;}skipBracket(position,slot);}});}catch(Exception e){skipBracket(position,slot);}}
 private void process(){if(canceled){clean(files);return;}captureEnd=SystemClock.elapsedRealtime();
  if(stage==1&&bracket){try{camera.getCameraControl().setExposureCompensationIndex(base);}catch(Exception ignored){}}
  final int st=stage,n=count;final File[] batch=files;final long start=begin,end=captureEnd;final double lo=(low-base)*step,hi=(high-base)*step;final String timing=st==1?hdrTiming():"";
  listener.progress("Benchmark "+(st+1)+"/4 • processing "+MODES[st]);
  try{worker.execute(()->{String line;try{line=analyze(st,n,batch,start,end,lo,hi,timing);}catch(Exception|OutOfMemoryError e){line=MODES[st]+": processing failed ("+e.getClass().getSimpleName()+")\n\n";}finally{clean(batch);}final String result=line;main.post(()->{if(canceled)return;report.append(result);stage++;main.postDelayed(this::next,450);});});}catch(Exception e){clean(batch);report.append(MODES[st]).append(": worker unavailable\n");finish();}
 }
 private String hdrTiming(){StringBuilder b=new StringBuilder("HDR capture timing (AE / settle / JPEG callback):");String[] names={"base","dark","light"};for(int i=0;i<files.length;i++){b.append("\n  ").append(names[i]).append(": ").append(ms(hdrAe[i])).append(" / ").append(ms(hdrSettle[i])).append(" / ").append(ms(hdrJpeg[i])).append(" • EXIF ").append(exposureMetadata(files[i]));}if(files.length==3)b.append(String.format(Locale.US,"\n  requested EV: dark %+.2f, light %+.2f",(low-base)*step,(high-base)*step)).append("\n  sequence: base → dark → neutral bridge → light").append("\n  neutral bridge: ").append(ms(hdrBridge)).append(hdrBridgeConfirmed?" (confirmed)":" (not confirmed)").append("; separate from light AE");return b.toString();}
 // EXIF is read only after the complete bracket, not between exposures.
 private static String exposureMetadata(File file){
  try{if(file==null||file.length()==0)return "n/a";android.media.ExifInterface exif=new android.media.ExifInterface(file.getAbsolutePath());
   String exposure=exif.getAttribute(android.media.ExifInterface.TAG_EXPOSURE_TIME),iso=exif.getAttribute("PhotographicSensitivity");
   if(iso==null)iso=exif.getAttribute("ISOSpeedRatings");
   return "exposure "+(exposure==null?"n/a":exposure+"s")+", ISO "+(iso==null?"n/a":iso);
  }catch(Exception ignored){return "n/a";}
 }
 private static String ms(long value){return value<0?"n/a":String.format(Locale.US,"%.2fs",value/1000.0);}
 private String analyze(int st,int n,File[] batch,long start,long end,double lo,double hi,String timing)throws Exception{
  if(n==0)return MODES[st]+": capture failed\n\n";
  Bitmap a=null,b=null,c=null,stack=null,out=null;
  int used=1;String method="Camera JPEG",hdrDetail="",stackDetail="",stackBaseStats="",stackPreStats="";boolean haze=false;long processing=SystemClock.elapsedRealtime();
  try{a=PhotoStudio.load(activity,Uri.fromFile(batch[0]),budget);
   if(st==1){boolean merged=false;if(n>=2){try{if(batch[1].length()>0)b=PhotoStudio.load(activity,Uri.fromFile(batch[1]),budget);if(batch[2].length()>0)c=PhotoStudio.load(activity,Uri.fromFile(batch[2]),budget);SceneProcessor.HdrResult hdr=SceneProcessor.mergeDetailed(a,b,c,lo,hi);stack=hdr.image;used=hdr.frames;hdrDetail=hdr.detail;merged=stack!=null;}catch(Exception|OutOfMemoryError error){hdrDetail="HDR processing: "+error.getClass().getSimpleName();}finally{if(b!=null){b.recycle();b=null;}if(c!=null){c.recycle();c=null;}}}
    if(stack==null)stack=SceneProcessor.adaptive(a,"High contrast");out=PortraitProcessor.enhance(stack,"High contrast");if(!merged)used=1;method=merged?used+"-exposure merge":"Single-frame tone map (fallback)";if(hdrDetail.isEmpty())hdrDetail="Exposure bracket incomplete or unsupported";
   }else if(st>=2){NightStack.Accumulator acc=new NightStack.Accumulator(a);stack=acc.image;for(int i=1;i<n;i++){if(canceled)break;Bitmap frame=null;try{frame=PhotoStudio.load(activity,Uri.fromFile(batch[i]),budget);acc.add(frame);}catch(Exception|OutOfMemoryError ignored){}finally{if(frame!=null)frame.recycle();}}used=acc.frames;stackDetail=acc.diagnostics.toString();stackBaseStats=stats(a);stackPreStats=stats(stack);if(st==3)haze=ClarityProcessor.applyInPlace(stack,false);out=PortraitProcessor.enhance(stack,st==3?"Mixed light":"Low light");method=used>1?"Aligned stack":"Single-frame fallback";if(haze)method+=" + clarity";}
   if(canceled)return "";
   Bitmap result=out==null?a:out;String prefix="ProLens_Benchmark_"+run+"_"+(st+1)+"_"+MODES[st].replace(' ','_');
   if(st==0)copyOriginal(batch[0],prefix+".jpg");else PhotoStudio.save(activity,result,prefix);
   String metrics=stats(result);if(st==1)metrics+="\nHDR diagnostic: "+hdrDetail+"\nHDR base JPEG (same bracket): "+String.format(Locale.US,"%.1f/255 mean luminance",meanLuma(a))+"\n"+timing;else if(st>=2)metrics+="\nStack diagnostic:"+stackDetail+"\nSame-burst base JPEG:\n"+stackBaseStats+"\nStack before clarity/portrait processing:\n"+stackPreStats+"\nProcessing time includes additional diagnostic metrics.";
   return String.format(Locale.US,"%d. %s\n%s • %d/%d frames used/captured\nAnalysis: %d × %d\n%s\nCapture %.2fs • processing/save/metrics %.2fs\n\n",st+1,MODES[st],method,used,n,result.getWidth(),result.getHeight(),metrics,(end-start)/1000.0,(SystemClock.elapsedRealtime()-processing)/1000.0);
  }finally{if(a!=null)a.recycle();if(b!=null)b.recycle();if(c!=null)c.recycle();if(stack!=null)stack.recycle();if(out!=null)out.recycle();}
 }
 private static double meanLuma(Bitmap src){int w=src.getWidth(),h=src.getHeight(),step=Math.max(1,Math.min(w,h)/100),n=0;double sum=0;for(int y=step/2;y<h;y+=step)for(int x=step/2;x<w;x+=step){sum+=PhotoStudio.lum(src.getPixel(x,y));n++;}return sum/Math.max(1,n);}
 private static String stats(Bitmap src){int w=src.getWidth(),h=src.getHeight();double scale=Math.min(1,900.0/Math.max(w,h));Bitmap s=Bitmap.createScaledBitmap(src,Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),true);try{int xw=s.getWidth(),yh=s.getHeight();double sum=0,edge=0,noise=0;int total=0,flat=0,dark=0,bright=0;
  int[] pix=new int[xw*yh];s.getPixels(pix,0,xw,0,0,xw,yh);for(int y=1;y<yh-1;y++)for(int x=1;x<xw-1;x++){int i=y*xw+x;double l=PhotoStudio.lum(pix[i]),a=PhotoStudio.lum(pix[i-1]),b=PhotoStudio.lum(pix[i+1]),c=PhotoStudio.lum(pix[i-xw]),d=PhotoStudio.lum(pix[i+xw]);sum+=l;edge+=Math.abs(a-b)+Math.abs(c-d);total++;if(l<=15)dark++;if(l>=240)bright++;double range=Math.max(Math.max(a,b),Math.max(c,d))-Math.min(Math.min(a,b),Math.min(c,d));if(range<12){double residual=l-(a+b+c+d)/4;noise+=residual*residual;flat++;}}
  return String.format(Locale.US,"Mean luminance %.1f/255 • dark %.1f%% • bright %.1f%%\nEdge contrast %.2f • flat-region residual %s",sum/Math.max(1,total),100.0*dark/Math.max(1,total),100.0*bright/Math.max(1,total),edge/Math.max(1,total),flat==0?"n/a":String.format(Locale.US,"%.2f",Math.sqrt(noise/flat)));
 }finally{if(s!=src)s.recycle();}}
 private void copyOriginal(File file,String name)throws IOException{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/ProLensAI");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri u=activity.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Cannot create JPEG");try{try(InputStream in=new FileInputStream(file);OutputStream out=activity.getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("Cannot open JPEG");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}v.clear();v.put(MediaStore.Images.Media.IS_PENDING,0);activity.getContentResolver().update(u,v,null,null);}catch(Exception e){activity.getContentResolver().delete(u,null,null);throw new IOException(e);}}
 private void finish(){if(canceled)return;String full=report.append("Compare the same framing and lighting. Lower residual may also mean lost texture; stronger edges may be noise. Samsung Camera comparison requires separate manual capture.\n").toString();boolean saved=false;Uri u=null;try{ContentValues v=new ContentValues();v.put(MediaStore.Downloads.DISPLAY_NAME,"ProLens_Benchmark_"+run+".txt");v.put(MediaStore.Downloads.MIME_TYPE,"text/plain");v.put(MediaStore.Downloads.RELATIVE_PATH,"Download/ProLensAI");v.put(MediaStore.Downloads.IS_PENDING,1);u=activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Cannot create report");try(OutputStream o=activity.getContentResolver().openOutputStream(u)){if(o==null)throw new IOException("Cannot write report");o.write(full.getBytes(StandardCharsets.UTF_8));}v.clear();v.put(MediaStore.Downloads.IS_PENDING,0);activity.getContentResolver().update(u,v,null,null);saved=true;}catch(Exception e){if(u!=null)try{activity.getContentResolver().delete(u,null,null);}catch(Exception ignored){}}listener.finished(full,saved);}
 private static void clean(File[] batch){if(batch!=null)for(File f:batch)if(f!=null)f.delete();}
}
