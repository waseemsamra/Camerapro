package com.prolens.ai;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Bundle;
import android.app.Activity;
import android.database.Cursor;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.*;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/** Full-clip wardrobe editing, never consumes a fal credential on device. */
@UnstableApi
final class VideoWardrobeStudio {
 static final int PICK_VIDEO=49;
 interface Api { JSONObject request(String path, JSONObject body)throws Exception; }
 interface Session { String token()throws Exception; }
 private final MainActivity host;
 private final ExecutorService worker;
 private final Api api;
 private final Session session;
 private final Handler main=new Handler(Looper.getMainLooper());
 private String outfitId, outfitName;
 private boolean busy;
 private static final String[] SCENES={"original","luxury_cafe","executive","rooftop"};
 private static final String[] SCENE_LABELS={"Keep original scene","Luxury café","Executive lounge","Rooftop sunset"};
 VideoWardrobeStudio(MainActivity host,ExecutorService worker,Api api,Session session){this.host=host;this.worker=worker;this.api=api;this.session=session;}
 private boolean alive(){return !host.isFinishing()&&!host.isDestroyed();}
 private void message(String title,String msg){if(alive())new AlertDialog.Builder(host).setTitle(title).setMessage(msg).setPositiveButton("OK",null).show();}
 private static String error(Exception ex){return ex.getMessage()==null?"Unable to complete the request":ex.getMessage();}
 Bundle savePicker(){Bundle b=new Bundle();b.putString("outfit_id",outfitId);b.putString("outfit_name",outfitName);return b;}
 void restorePicker(Bundle b){outfitId=b.getString("outfit_id");outfitName=b.getString("outfit_name");}
 static Uri selectedVideo(int result,Intent data){
  if(result!=Activity.RESULT_OK||data==null)return null;
  Uri uri=data.getData();
  if(uri==null&&data.getClipData()!=null&&data.getClipData().getItemCount()>0)uri=data.getClipData().getItemAt(0).getUri();
  return uri!=null&&("content".equals(uri.getScheme())||"file".equals(uri.getScheme()))?uri:null;
 }
 void pickerUnavailable(boolean missing){if(!alive())return;new AlertDialog.Builder(host).setTitle(missing?"Video not received":"No video selected").setMessage(missing?"Gallery did not return a readable clip. Select it again from Downloads, Files or Gallery.":"Select a complete 3–30 second video to continue. Nothing has been uploaded.").setPositiveButton("Choose video",(d,k)->askPicker(outfitId,outfitName)).setNegativeButton("Close",null).show();}
 private void askPicker(String id,String name){
  if(!alive())return;
  if(busy){message("Video wardrobe","A video is already being checked. Please wait.");return;}
  outfitId=id;outfitName=name;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{host.startActivityForResult(i,PICK_VIDEO);}catch(android.content.ActivityNotFoundException ex){message("Video picker unavailable","Open your Files app and make sure a video is available, then try again.");}
 }
 void choose(String id,String name){
  if(busy||!alive())return;
  new AlertDialog.Builder(host).setTitle("AI Video Wardrobe").setItems(new String[]{id==null?"Choose full video • custom outfit":"Choose full video • "+name,"My video jobs"},(d,which)->{if(which==0)askPicker(id,name);else history();}).setNegativeButton("Cancel",null).show();
 }
 private static long duration(MainActivity host,Uri uri)throws Exception{
  // Gallery and cloud document providers differ: try metadata, then a real decoder.
  try(Cursor c=host.getContentResolver().query(uri,new String[]{MediaStore.Video.Media.DURATION},null,null,null)){
   if(c!=null&&c.moveToFirst()&&!c.isNull(0)){long ms=c.getLong(0);if(ms>0)return ms;}
  }catch(RuntimeException ignored){}
  try(MediaMetadataRetriever r=new MediaMetadataRetriever()){r.setDataSource(host,uri);String s=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);if(s==null)throw new IOException("Unable to read video duration. Download the clip locally or select another video.");return Long.parseLong(s);}
 }
 private void selectionError(String detail,String id,String name){
  if(!alive())return;
  new AlertDialog.Builder(host).setTitle("Video not ready").setMessage(detail+"\nNo video was uploaded or charged.").setPositiveButton("Choose another clip",(d,k)->askPicker(id,name)).setNeutralButton("My jobs",(d,k)->history()).setNegativeButton("Close",null).show();
 }
 void picked(Uri source){
  if(!alive())return;
  if(busy){message("Video wardrobe","Another video request is already running. Wait for it to finish.");return;}
  final String id=outfitId,name=outfitName;busy=true;
  ProgressDialog checking=ProgressDialog.show(host,"AI Video Wardrobe","Checking your selected video and server access…",true,false);
  worker.execute(()->{
   try{
    JSONObject config=api.request("/v1/video/config",null);if(!config.optBoolean("enabled"))throw new IOException("AI Video Wardrobe is not activated for this account.");
    long ms=duration(host,source);if(ms<3000||ms>30000)throw new IOException("Choose a complete 3–30 second video. Selected clip is "+String.format(java.util.Locale.US,"%.1f",ms/1000.0)+" seconds. Longer clips are not trimmed automatically.");
    main.post(()->{busy=false;if(alive()){checking.dismiss();form(source,ms,id,name);}});
   }catch(Exception|OutOfMemoryError ex){
    final String detail=ex.getMessage()==null?"The selected clip could not be read. Try a local MP4 recording.":ex.getMessage();
    main.post(()->{busy=false;if(alive()){checking.dismiss();selectionError(detail,id,name);}});
   }
  });
 }
 private void form(Uri source,long ms,String id,String name){
  LinearLayout l=new LinearLayout(host);l.setOrientation(1);int pad=(int)(18*host.getResources().getDisplayMetrics().density);l.setPadding(pad,pad,pad,pad);
  TextView detail=new TextView(host);detail.setText(String.format(java.util.Locale.US,"Full clip • %.1f seconds\nYour original stays untouched. Original audio retained by the model.",ms/1000.0));l.addView(detail);
  EditText custom=new EditText(host);custom.setHint("Describe the outfit, e.g. black and gold silk shirt");custom.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});if(id==null)l.addView(custom);else{TextView t=new TextView(host);t.setText("Outfit: "+name);l.addView(t);}
  Spinner scene=new Spinner(host);scene.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,SCENE_LABELS));l.addView(scene);
  Spinner resolution=new Spinner(host);resolution.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,new String[]{"720p • lower cost","1080p • higher quality"}));l.addView(resolution);
  CheckBox consent=new CheckBox(host);consent.setText("I have permission to send this footage and outfit to fal for AI editing.");l.addView(consent);
  AlertDialog d=new AlertDialog.Builder(host).setTitle("Video styling").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Get credit quote",null).create();
  d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{String desc=custom.getText().toString().trim();if(id==null&&desc.isEmpty()){custom.setError("Describe the outfit");return;}if(!consent.isChecked()){consent.setError("Permission required");return;}
   try{JSONObject meta=new JSONObject().put("duration_ms",ms).put("scene",SCENES[scene.getSelectedItemPosition()]).put("resolution",resolution.getSelectedItemPosition()==0?"720p":"1080p").put("rights_confirmed",true).put("job_id",UUID.randomUUID().toString());if(id!=null)meta.put("outfit_id",id);else meta.put("custom_outfit",desc);d.dismiss();quote(source,meta);}catch(JSONException e){message("Video wardrobe","Invalid video settings");}
  }));d.show();
 }
 private void quote(Uri source,JSONObject meta){
  if(busy)return;busy=true;ProgressDialog p=ProgressDialog.show(host,"AI Video Wardrobe","Calculating credits…",true,false);
  worker.execute(()->{try{JSONObject q=api.request("/v1/video/quote",meta);int credits=q.getInt("credits");meta.put("credits",credits);main.post(()->{busy=false;p.dismiss();if(!alive())return;new AlertDialog.Builder(host).setTitle("Confirm video edit").setMessage("Generate the complete clip using "+credits+" credits. Your footage and selected reference will be sent to fal. Results may vary; the original remains in your gallery. Output links are temporary, so save the result promptly.").setNegativeButton("Cancel",null).setPositiveButton("Generate",(d,k)->compress(source,meta)).show();});}catch(Exception ex){main.post(()->{busy=false;p.dismiss();message("Quote unavailable",error(ex));});}});
 }
 private void compress(Uri source,JSONObject meta){
  if(busy||!alive())return;busy=true;ProgressDialog p=ProgressDialog.show(host,"Preparing video","Compressing the complete recording without trimming…",true,false);
  File file=new File(host.getCacheDir(),"wardrobe-"+meta.optString("job_id")+".mp4");
  int shortSide="1080p".equals(meta.optString("resolution"))?1080:720;
  try{
   DefaultEncoderFactory factory=new DefaultEncoderFactory.Builder(host).setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(shortSide==1080?8_000_000:5_000_000).build()).build();
   EditedMediaItem edited=new EditedMediaItem.Builder(MediaItem.fromUri(source)).setEffects(new Effects(Collections.emptyList(),Collections.singletonList(Presentation.createForShortSide(shortSide)))).build();
   Transformer transformer=new Transformer.Builder(host).setEncoderFactory(factory).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){
    @Override public void onCompleted(Composition composition,ExportResult result){p.dismiss();if(!alive()){file.delete();busy=false;return;}submit(file,meta);}
    @Override public void onError(Composition composition,ExportResult result,ExportException exception){file.delete();busy=false;p.dismiss();message("Compression failed","No credits were spent. Your original remains unchanged.");}
   }).build();
   transformer.start(edited,file.getAbsolutePath());
  }catch(Exception ex){file.delete();busy=false;p.dismiss();message("Compression unavailable",error(ex));}
 }
 private JSONObject send(File file,JSONObject meta)throws Exception{
  long length=file.length();if(length<=0||length>90L*1024*1024)throw new IOException("Compressed video exceeds 90 MB. No credits were spent.");
  HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.ACCOUNT_BASE_URL+"/v1/video/start").openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(210000);c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(length);
  try{c.setRequestProperty("Authorization","Bearer "+session.token());c.setRequestProperty("Content-Type","video/mp4");c.setRequestProperty("X-ProLens-Video-Meta",Base64.encodeToString(meta.toString().getBytes(StandardCharsets.UTF_8),Base64.NO_WRAP));try(InputStream in=new FileInputStream(file);OutputStream out=c.getOutputStream()){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
   int status=c.getResponseCode();InputStream in=status>=200&&status<300?c.getInputStream():c.getErrorStream();JSONObject result=readJson(in);if(status<200||status>=300)throw new IOException(result.optString("error","Video HTTP "+status));return result;
  }finally{c.disconnect();}
 }
 private static JSONObject readJson(InputStream input)throws Exception{
  if(input==null)throw new IOException("No service response");try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>1024*1024)throw new IOException("Response too large");out.write(b,0,n);}return new JSONObject(out.toString(StandardCharsets.UTF_8.name()));}
 }
 private void submit(File file,JSONObject meta){
  ProgressDialog p=ProgressDialog.show(host,"AI Video Wardrobe","Uploading full recording and reserving credits…",true,false);
  worker.execute(()->{try{JSONObject row=send(file,meta);main.post(()->{busy=false;p.dismiss();if(alive())job(row);});}catch(Exception ex){main.post(()->{busy=false;p.dismiss();if(!alive())return;new AlertDialog.Builder(host).setTitle("Submission not confirmed").setMessage(error(ex)+"\nCheck My video jobs before starting again to avoid a duplicate charge.").setPositiveButton("My jobs",(d,k)->history()).setNegativeButton("Close",null).show();});}finally{file.delete();}});
 }
 void history(){
  if(busy||!alive())return;busy=true;worker.execute(()->{try{JSONArray jobs=api.request("/v1/video/history",null).optJSONArray("jobs");main.post(()->{busy=false;if(!alive())return;if(jobs==null||jobs.length()==0){message("My video jobs","No video edits yet.");return;}String[] labels=new String[jobs.length()];for(int i=0;i<labels.length;i++){JSONObject j=jobs.optJSONObject(i);labels[i]=j.optString("outfit_name","Video")+" • "+j.optString("status")+" • "+j.optInt("credits")+" credits";}new AlertDialog.Builder(host).setTitle("My video jobs").setItems(labels,(d,k)->job(jobs.optJSONObject(k))).setNegativeButton("Close",null).show();});}catch(Exception ex){main.post(()->{busy=false;message("Video jobs",error(ex));});}});
 }
 private void job(JSONObject row){
  if(!alive()||row==null)return;String id=row.optString("id"),state=row.optString("status");
  if("completed".equals(state)){new AlertDialog.Builder(host).setTitle("Your video is ready").setMessage("Save the edited copy to your gallery. Your original is unchanged.").setPositiveButton("Save & share",(d,k)->download(row.optString("video_url"))).setNeutralButton("My jobs",(d,k)->history()).setNegativeButton("Close",null).show();return;}
  if("failed".equals(state)){message("Video generation failed","The reserved generation credits have been returned. Your original is unchanged.");return;}
  if("submission_unknown".equals(state)||"submitting".equals(state)){message("Submission pending review","Do not start another paid edit for this video yet. Open My video jobs to refresh; contact support if the status remains unchanged.");return;}
  AlertDialog dialog=new AlertDialog.Builder(host).setTitle("Generating video").setMessage("Status: "+state+"\nYou can close this window and return to My video jobs at any time.").setNegativeButton("Close",null).setPositiveButton("Refresh",null).create();
  final Runnable[] poll=new Runnable[1];poll[0]=()->{if(!alive()||!dialog.isShowing()||busy)return;busy=true;worker.execute(()->{try{JSONObject next=api.request("/v1/video/status?id="+Uri.encode(id),null);main.post(()->{busy=false;if(!alive()||!dialog.isShowing())return;String s=next.optString("status");if("queued".equals(s)||"processing".equals(s)){dialog.setMessage("Status: "+s+"\nThe full video is being edited. You may safely close this screen.");main.postDelayed(poll[0],8000);}else{dialog.dismiss();job(next);}});}catch(Exception ex){main.post(()->{busy=false;if(dialog.isShowing())dialog.setMessage("Unable to refresh. Tap Refresh to check the same existing job.");});}});};
  dialog.setOnShowListener(v->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{main.removeCallbacks(poll[0]);poll[0].run();});main.postDelayed(poll[0],3000);});dialog.setOnDismissListener(v->main.removeCallbacks(poll[0]));dialog.show();
 }
 private void download(String url){
  if(busy||!alive())return;busy=true;ProgressDialog p=ProgressDialog.show(host,"Saving video","Downloading edited video…",true,false);
  worker.execute(()->{Uri uri=null;HttpURLConnection c=null;try{URL remote=new URL(url);if(!"https".equals(remote.getProtocol())||!remote.getHost().endsWith(".fal.media")||remote.getUserInfo()!=null)throw new IOException("Invalid result link");c=(HttpURLConnection)remote.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);if(c.getResponseCode()!=200)throw new IOException("Result unavailable or expired");ContentValues cv=new ContentValues();cv.put(MediaStore.Video.Media.DISPLAY_NAME,"ProLens_AI_Wardrobe_"+System.currentTimeMillis()+".mp4");cv.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");cv.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/ProLensAI");cv.put(MediaStore.Video.Media.IS_PENDING,1);uri=host.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,cv);if(uri==null)throw new IOException("Unable to create gallery file");try(InputStream in=c.getInputStream();OutputStream out=host.getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Unable to write gallery file");byte[] b=new byte[65536];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>300L*1024*1024)throw new IOException("Video exceeds size limit");out.write(b,0,n);}if(total<100)throw new IOException("Empty result");}ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);host.getContentResolver().update(uri,done,null,null);final Uri saved=uri;main.post(()->{busy=false;p.dismiss();if(!alive())return;Intent i=new Intent(Intent.ACTION_SEND);i.setType("video/mp4");i.putExtra(Intent.EXTRA_STREAM,saved);i.setClipData(android.content.ClipData.newRawUri("ProLens video",saved));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);host.startActivity(Intent.createChooser(i,"Share ProLens video"));});}catch(Exception ex){if(uri!=null)host.getContentResolver().delete(uri,null,null);main.post(()->{busy=false;p.dismiss();message("Save failed",error(ex));});}finally{if(c!=null)c.disconnect();}});
 }
}
