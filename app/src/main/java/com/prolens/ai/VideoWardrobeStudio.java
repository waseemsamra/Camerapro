package com.prolens.ai;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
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
 private void message(String title,String msg){message(title,msg,null);}
 private void message(String title,String msg,Runnable back){if(alive())new AlertDialog.Builder(host).setTitle(title).setMessage(msg).setPositiveButton("OK",(d,k)->{if(back!=null)back.run();}).setOnCancelListener(d->{if(back!=null)back.run();}).show();}
 private static String error(Exception ex){return ex.getMessage()==null?"Unable to complete the request":ex.getMessage();}
 private void askPicker(String id,String name){if(busy||!alive())return;outfitId=id;outfitName=name;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);host.startActivityForResult(i,PICK_VIDEO);}
 void startCustom(){askPicker(null,null);}
 void choose(String id,String name){
  if(busy||!alive())return;
  new AlertDialog.Builder(host).setTitle("AI Video Wardrobe").setItems(new String[]{id==null?"Choose full video • custom outfit":"Choose full video • "+name,"My video jobs"},(d,which)->{if(which==0)askPicker(id,name);else history();}).setNegativeButton("Cancel",null).show();
 }
 private static long duration(MainActivity host,Uri uri)throws Exception{
  try(MediaMetadataRetriever r=new MediaMetadataRetriever()){r.setDataSource(host,uri);String s=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);if(s==null)throw new IOException("Unreadable video duration");return Long.parseLong(s);}
 }
 void picked(Uri source){
  if(busy||!alive())return;
  final String id=outfitId,name=outfitName;busy=true;
  worker.execute(()->{try{long ms=duration(host,source);if(ms<3000||ms>30000)throw new IOException("Choose a complete 3–30 second video. Longer videos are not trimmed automatically.");JSONObject config=api.request("/v1/video/config",null);if(!config.optBoolean("enabled"))throw new IOException("AI Video Wardrobe is not activated on the server yet.");main.post(()->{busy=false;if(alive())form(source,ms,id,name);});}catch(Exception ex){main.post(()->{busy=false;message("Video wardrobe",error(ex));});}});
 }
 /** A template is selected on the gallery, then the existing authenticated video job engine is used. */
 void pickedTemplate(Uri source,String templateId){
  if(busy||!alive()||SmartTemplates.find(templateId)==null)return;busy=true;
  ProgressDialog checking=ProgressDialog.show(host,"AI Smart Template","Checking available AI presets and video length…",true,false);
  worker.execute(()->{try{
   long ms=duration(host,source);if(ms<3000||ms>600000)throw new IOException("Choose a video from 3 seconds to 10 minutes. AI transforms a confirmed 3–30 second segment.");
   JSONObject config=api.request("/v1/video/config",null);if(!config.optBoolean("enabled"))throw new IOException("AI video transformation is not activated for your account yet.");
   JSONArray presets=config.optJSONArray("smart_templates");JSONObject preset=null;
   if(presets!=null)for(int n=0;n<presets.length();n++){JSONObject item=presets.optJSONObject(n);if(item!=null&&templateId.equals(item.optString("id"))){preset=item;break;}}
   if(preset==null)throw new IOException("This AI template is not available on the server yet. Motion-only editing is still available.");
   final JSONObject selected=preset;main.post(()->{busy=false;checking.dismiss();if(alive())templateForm(source,ms,selected);});
  }catch(Exception ex){main.post(()->{busy=false;checking.dismiss();message("AI Smart Template",error(ex));});}});
 }
 private String seconds(long ms){return String.format(java.util.Locale.US,"%.1fs",ms/1000d);}
 private TextView line(LinearLayout root,String message){TextView t=new TextView(host);t.setText(message);t.setPadding(0,dp(5),0,dp(5));root.addView(t);return t;}
 private void templateForm(Uri source,long fullMs,JSONObject preset){
  LinearLayout l=new LinearLayout(host);l.setOrientation(1);l.setPadding(dp(18),dp(10),dp(18),dp(12));
  line(l,"Outfit: "+preset.optString("outfit"));
  line(l,"Scene: "+preset.optString("background"));
  line(l,"AI will try to preserve your original identity, actions, speech and products. Results may vary. Your original stays unchanged.");
  final boolean trim=fullMs>30000;
  final long[] range={0,fullMs};
  final CheckBox trimConsent=new CheckBox(host);
  if(trim){
   line(l,"Source: "+seconds(fullMs)+". AI supports 3–30 seconds per job. Select the part you actually want to transform.");
   TextView rangeLabel=line(l,"");
   SeekBar start=new SeekBar(host),length=new SeekBar(host);start.setMax((int)Math.min(597,(fullMs-3000)/1000));start.setProgress(0);
   line(l,"Segment start");l.addView(start);line(l,"Segment length");length.setMax(27);length.setProgress(27);l.addView(length);
   Runnable update=()->{range[0]=start.getProgress()*1000L;int maxLen=(int)Math.min(30,(fullMs-range[0])/1000);length.setMax(Math.max(0,maxLen-3));range[1]=Math.min(fullMs,range[0]+(3+length.getProgress())*1000L);rangeLabel.setText("Selected: "+seconds(range[0])+" – "+seconds(range[1])+"  ("+seconds(range[1]-range[0])+")");trimConsent.setChecked(false);};
   SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int progress,boolean user){if(user)update.run();}};
   start.setOnSeekBarChangeListener(listener);length.setOnSeekBarChangeListener(listener);update.run();
   trimConsent.setText("I choose this segment only, not the entire recording.");l.addView(trimConsent);
  }else line(l,"Full selected clip: "+seconds(fullMs));
  line(l,"Output quality");Spinner resolution=new Spinner(host);resolution.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,new String[]{"720p • lower cost","1080p • higher quality"}));l.addView(resolution);
  CheckBox consent=new CheckBox(host);consent.setText("I have permission to send the selected footage to fal for AI editing.");l.addView(consent);
  AlertDialog d=new AlertDialog.Builder(host).setTitle(preset.optString("name")+" · AI transformation").setView(StudioSafeArea.scrollForm(l)).setNegativeButton("Cancel",null).setPositiveButton("Get credit quote",null).create();
  d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
   if(trim&&!trimConsent.isChecked()){trimConsent.setError("Confirm the selected segment");return;}
   if(!consent.isChecked()){consent.setError("Permission required");return;}
   long selectedMs=range[1]-range[0];if(selectedMs<3000||selectedMs>30000){message("Invalid segment","Select a 3–30 second segment.");return;}
   try{
    JSONObject meta=new JSONObject().put("duration_ms",selectedMs).put("template_id",preset.getString("id")).put("resolution",resolution.getSelectedItemPosition()==0?"720p":"1080p").put("rights_confirmed",true).put("job_id",UUID.randomUUID().toString());
    if(trim)meta.put("clip_start_ms",range[0]).put("clip_end_ms",range[1]);
    d.dismiss();quote(source,meta);
   }catch(JSONException e){message("AI Smart Template","Invalid video settings");}
  }));d.show();
 }
 private int dp(int n){return Math.round(host.getResources().getDisplayMetrics().density*n);}
 private void form(Uri source,long ms,String id,String name){
  LinearLayout l=new LinearLayout(host);l.setOrientation(1);int pad=(int)(18*host.getResources().getDisplayMetrics().density);l.setPadding(pad,pad,pad,pad);
  TextView detail=new TextView(host);detail.setText(String.format(java.util.Locale.US,"Full clip • %.1f seconds\nYour original stays untouched. Original audio retained by the model.",ms/1000.0));l.addView(detail);
  EditText custom=new EditText(host);custom.setHint("Describe the outfit, e.g. black and gold silk shirt");custom.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});if(id==null)l.addView(custom);else{TextView t=new TextView(host);t.setText("Outfit: "+name);l.addView(t);}
  Spinner scene=new Spinner(host);scene.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,SCENE_LABELS));l.addView(scene);
  Spinner resolution=new Spinner(host);resolution.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,new String[]{"720p • lower cost","1080p • higher quality"}));l.addView(resolution);
  CheckBox consent=new CheckBox(host);consent.setText("I have permission to send this footage and outfit to fal for AI editing.");l.addView(consent);
  AlertDialog d=new AlertDialog.Builder(host).setTitle("Video styling").setView(StudioSafeArea.scrollForm(l)).setNegativeButton("Cancel",null).setPositiveButton("Get credit quote",null).create();
  d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{String desc=custom.getText().toString().trim();if(id==null&&desc.isEmpty()){custom.setError("Describe the outfit");return;}if(!consent.isChecked()){consent.setError("Permission required");return;}
   try{JSONObject meta=new JSONObject().put("duration_ms",ms).put("scene",SCENES[scene.getSelectedItemPosition()]).put("resolution",resolution.getSelectedItemPosition()==0?"720p":"1080p").put("rights_confirmed",true).put("job_id",UUID.randomUUID().toString());if(id!=null)meta.put("outfit_id",id);else meta.put("custom_outfit",desc);d.dismiss();quote(source,meta);}catch(JSONException e){message("Video wardrobe","Invalid video settings");}
  }));d.show();
 }
 private void quote(Uri source,JSONObject meta){
  if(busy)return;busy=true;ProgressDialog p=ProgressDialog.show(host,"AI Video Wardrobe","Calculating credits…",true,false);
  worker.execute(()->{try{JSONObject q=api.request("/v1/video/quote",meta);int credits=q.getInt("credits");meta.put("credits",credits);main.post(()->{busy=false;p.dismiss();if(!alive())return;new AlertDialog.Builder(host).setTitle(meta.has("template_id")?"Confirm AI transformation":"Confirm video edit").setMessage((meta.has("template_id")?"Transform the selected "+seconds(meta.optLong("duration_ms"))+" clip with the theme outfit and scene using ":"Generate the complete clip using ")+credits+" credits. Your selected footage"+(meta.has("template_id")?"":" and selected reference")+" will be sent to fal. Results may vary; the original remains in your gallery. Output links are temporary, so save the result promptly.").setNegativeButton("Cancel",null).setPositiveButton("Generate",(d,k)->compress(source,meta)).show();});}catch(Exception ex){main.post(()->{busy=false;p.dismiss();message("Quote unavailable",error(ex));});}});
 }
 private void compress(Uri source,JSONObject meta){
  if(busy||!alive())return;busy=true;ProgressDialog p=ProgressDialog.show(host,"Preparing video",meta.has("clip_start_ms")?"Preparing only the segment you confirmed…":"Compressing the complete recording without trimming…",true,false);
  File file=new File(host.getCacheDir(),"wardrobe-"+meta.optString("job_id")+".mp4");
  int shortSide="1080p".equals(meta.optString("resolution"))?1080:720;
  try{
   DefaultEncoderFactory factory=new DefaultEncoderFactory.Builder(host).setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(shortSide==1080?8_000_000:5_000_000).build()).build();
   MediaItem.Builder clip=new MediaItem.Builder().setUri(source);if(meta.has("clip_start_ms"))clip.setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(meta.optLong("clip_start_ms")).setEndPositionMs(meta.optLong("clip_end_ms")).build());
   EditedMediaItem edited=new EditedMediaItem.Builder(clip.build()).setEffects(new Effects(Collections.emptyList(),Collections.singletonList(Presentation.createForShortSide(shortSide)))).build();
   Transformer transformer=new Transformer.Builder(host).setEncoderFactory(factory).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){
    @Override public void onCompleted(Composition composition,ExportResult result){p.dismiss();if(!alive()){file.delete();busy=false;return;}if(meta.has("template_id"))checkPreparedTemplate(file,meta);else submit(file,meta);}
    @Override public void onError(Composition composition,ExportResult result,ExportException exception){file.delete();busy=false;p.dismiss();message("Compression failed","No credits were spent. Your original remains unchanged.");}
   }).build();
   transformer.start(edited,file.getAbsolutePath());
  }catch(Exception ex){file.delete();busy=false;p.dismiss();message("Compression unavailable",error(ex));}
 }
 // The exact compressed duration is checked before upload. A changed quote never silently increases a charge.
 private void checkPreparedTemplate(File file,JSONObject meta){
  ProgressDialog progress=ProgressDialog.show(host,"Checking clip","Verifying the selected video duration…",true,false);
  worker.execute(()->{try{
   long actual=duration(host,Uri.fromFile(file));if(actual>30000&&actual<=30050)actual=30000;
   if(actual<3000||actual>30000)throw new IOException("Prepared clip is outside the supported 3–30 second range. No credits were spent.");
   long prior=meta.getLong("duration_ms");boolean revise=Math.abs(actual-prior)>250||(actual+999)/1000>(prior+999)/1000;
   if(!revise){main.post(()->{progress.dismiss();if(!alive()){busy=false;file.delete();return;}submit(file,meta);});return;}
   meta.put("duration_ms",actual);JSONObject q=api.request("/v1/video/quote",meta);int revised=q.getInt("credits");meta.put("credits",revised);final long adjusted=actual;
   main.post(()->{progress.dismiss();busy=false;if(!alive()){file.delete();return;}new AlertDialog.Builder(host).setTitle("Confirm revised clip quote").setMessage("Prepared duration: "+seconds(adjusted)+". New quote: "+revised+" credits. No credits have been spent. Continue only if you approve this quote.").setNegativeButton("Cancel",(d,k)->file.delete()).setPositiveButton("Generate",(d,k)->{if(!busy&&alive()){busy=true;submit(file,meta);}else file.delete();}).setOnCancelListener(d->file.delete()).show();});
  }catch(Exception ex){file.delete();main.post(()->{busy=false;progress.dismiss();message("Clip not prepared",error(ex));});}});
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
  ProgressDialog p=ProgressDialog.show(host,meta.has("template_id")?"AI Smart Template":"AI Video Wardrobe",meta.has("clip_start_ms")?"Uploading the confirmed segment and reserving credits…":"Uploading full recording and reserving credits…",true,false);
  worker.execute(()->{try{JSONObject row=send(file,meta);main.post(()->{busy=false;p.dismiss();if(alive())job(row);});}catch(Exception ex){main.post(()->{busy=false;p.dismiss();if(!alive())return;new AlertDialog.Builder(host).setTitle("Submission not confirmed").setMessage(error(ex)+"\nCheck My video jobs before starting again to avoid a duplicate charge.").setPositiveButton("My jobs",(d,k)->history()).setNegativeButton("Close",null).show();});}finally{file.delete();}});
 }
 void history(){history(null);}
 void history(Runnable back){
  if(busy||!alive())return;busy=true;
  ProgressDialog progress=ProgressDialog.show(host,"My video creations","Loading your videos…",true,false);
  worker.execute(()->{try{
   JSONArray jobs=api.request("/v1/video/history",null).optJSONArray("jobs");
   main.post(()->{busy=false;if(!alive())return;progress.dismiss();
    if(jobs==null||jobs.length()==0){message("My video creations","No video edits yet.",back);return;}
    String[] labels=new String[jobs.length()];
    for(int i=0;i<labels.length;i++){JSONObject j=jobs.optJSONObject(i);labels[i]=j==null?"Unavailable":j.optString("outfit_name","Video")+" • "+j.optString("status")+" • "+j.optInt("credits")+" credits";}
    new AlertDialog.Builder(host).setTitle("My video creations").setItems(labels,(d,k)->openJob(jobs.optJSONObject(k),()->history(back))).setNegativeButton("Back",(d,k)->{if(back!=null)back.run();}).setOnCancelListener(d->{if(back!=null)back.run();}).show();
   });
  }catch(Exception ex){main.post(()->{busy=false;if(!alive())return;progress.dismiss();message("Video jobs",error(ex),back);});}});
 }
 void openJob(JSONObject row,Runnable back){job(row,back);}
 private void job(JSONObject row){job(row,null);}
 private void job(JSONObject row,Runnable back){
  if(!alive()||row==null){if(back!=null)back.run();return;}
  String id=row.optString("id"),state=row.optString("status");
  if("completed".equals(state)){resultPage(row,back);return;}
  if("failed".equals(state)){message("Video generation failed","The reserved generation credits have been returned. Your original is unchanged.",back);return;}
  if("submission_unknown".equals(state)||"submitting".equals(state)){message("Submission pending review","Do not start another paid edit for this video yet. Open My video creations to refresh; contact support if the status remains unchanged.",back);return;}
  AlertDialog dialog=new AlertDialog.Builder(host).setTitle("Generating video").setMessage("Status: "+state+"\nYou can close this window and return to My video creations at any time.").setNegativeButton("Back",(d,k)->{if(back!=null)back.run();}).setPositiveButton("Refresh",null).create();
  final Runnable[] poll=new Runnable[1];poll[0]=()->{if(!alive()||!dialog.isShowing()||busy)return;busy=true;worker.execute(()->{try{JSONObject next=api.request("/v1/video/status?id="+Uri.encode(id),null);main.post(()->{busy=false;if(!alive()||!dialog.isShowing())return;String s=next.optString("status");if("queued".equals(s)||"processing".equals(s)){dialog.setMessage("Status: "+s+"\nThe full video is being edited. You may safely close this screen.");main.postDelayed(poll[0],8000);}else{dialog.dismiss();job(next,back);}});}catch(Exception ex){main.post(()->{busy=false;if(dialog.isShowing())dialog.setMessage("Unable to refresh. Tap Refresh to check the same existing job.");});}});};
  dialog.setOnShowListener(v->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{main.removeCallbacks(poll[0]);poll[0].run();});main.postDelayed(poll[0],3000);});dialog.setOnCancelListener(d->{if(back!=null)back.run();});dialog.setOnDismissListener(d->main.removeCallbacks(poll[0]));dialog.show();
 }
 private static final int RESULT_BG=0xff101114,RESULT_GOLD=0xffe5c68c,RESULT_FG=0xfff5f3ef,RESULT_SOFT=0xffb4b6bd;
 private TextView resultText(LinearLayout column,String text,int sp,int color){
  TextView view=new TextView(host);view.setText(text);view.setTextSize(sp);view.setTextColor(color);view.setPadding(0,dp(6),0,dp(8));column.addView(view);return view;
 }
 private Button resultButton(LinearLayout column,String label,boolean primary,Runnable action){
  Button b=new Button(host);b.setText(label);b.setAllCaps(false);b.setTextColor(primary?RESULT_BG:RESULT_FG);b.setTextSize(14);
  b.setMinimumHeight(dp(48));b.setPadding(dp(12),dp(10),dp(12),dp(10));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(primary?RESULT_GOLD:0xff24262b);bg.setCornerRadius(dp(12));b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x44ffffff),bg,null));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);column.addView(b,lp);b.setOnClickListener(v->action.run());return b;
 }
 private static URL resultUrl(String url)throws Exception{
  URL remote=new URL(url);if(!"https".equals(remote.getProtocol())||!remote.getHost().endsWith(".fal.media")||remote.getUserInfo()!=null||(remote.getPort()!=-1&&remote.getPort()!=443))throw new IOException("Invalid or missing video result link");return remote;
 }
 private android.content.SharedPreferences savedVideos(){return host.getSharedPreferences("prolens_saved_video_results",android.content.Context.MODE_PRIVATE);}
 private Uri savedVideo(String id){
  if(id.isEmpty())return null;String value=savedVideos().getString(id,"");if(value.isEmpty())return null;
  Uri uri=Uri.parse(value);try(android.content.res.AssetFileDescriptor afd=host.getContentResolver().openAssetFileDescriptor(uri,"r")){if(afd!=null)return uri;}catch(Exception ignored){}
  savedVideos().edit().remove(id).apply();return null;
 }
 private void shareVideo(Uri saved){
  if(!alive())return;Intent i=new Intent(Intent.ACTION_SEND);i.setType("video/mp4");i.putExtra(Intent.EXTRA_STREAM,saved);i.setClipData(android.content.ClipData.newRawUri("ProLens video",saved));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);host.startActivity(Intent.createChooser(i,"Share ProLens video"));
 }
 private void resultPage(JSONObject row,Runnable back){
  if(!alive())return;
  final String id=row.optString("id"),url=row.optString("video_url","");
  android.app.Dialog page=new android.app.Dialog(host,android.R.style.Theme_Material_NoActionBar);
  LinearLayout column=new LinearLayout(host);column.setOrientation(1);column.setPadding(dp(20),dp(16),dp(20),dp(24));column.setBackgroundColor(RESULT_BG);
  final SmartTemplates.Theme template=SmartTemplates.find(row.optString("template_id",""));
  resultText(column,template==null?"AI VIDEO WARDROBE":"AI SMART TEMPLATE",12,RESULT_GOLD);
  resultText(column,template==null?row.optString("outfit_name","Your video"):template.name,24,RESULT_FG);
  resultText(column,"Completed  •  "+row.optInt("credits")+" credits",13,RESULT_SOFT);
  android.widget.FrameLayout frame=new android.widget.FrameLayout(host);frame.setBackgroundColor(android.graphics.Color.BLACK);
  VideoView preview=new VideoView(host);frame.addView(preview,new android.widget.FrameLayout.LayoutParams(-1,-1,android.view.Gravity.CENTER));column.addView(frame,new LinearLayout.LayoutParams(-1,dp(300)));
  TextView status=resultText(column,savedVideo(id)!=null?"Saved to this device. Play your video or share it.":"Play your result here. Save a copy before the temporary AI link expires.",13,RESULT_SOFT);
  final boolean[] prepared={false},loading={false};final Button[] play={null};
  play[0]=resultButton(column,"Play video",true,()->{
   if(loading[0])return;
   if(prepared[0]){if(preview.isPlaying()){preview.pause();play[0].setText("Play video");}else{preview.start();play[0].setText("Pause video");}return;}
   try{Uri local=savedVideo(id);Uri source=local!=null?local:Uri.parse(resultUrl(url).toString());loading[0]=true;status.setText("Loading video…");play[0].setText("Loading…");preview.setVideoURI(source);}
   catch(Exception e){loading[0]=false;status.setText("Video link unavailable. Your generation history is preserved.");play[0].setText("Retry preview");}
  });
  preview.setOnPreparedListener(mp->{if(!page.isShowing())return;loading[0]=false;prepared[0]=true;status.setText("Your completed video");preview.start();play[0].setText("Pause video");});
  preview.setOnCompletionListener(mp->{play[0].setText("Replay video");preview.seekTo(0);});
  preview.setOnErrorListener((mp,what,extra)->{loading[0]=false;prepared[0]=false;play[0].setText("Retry preview");status.setText("Preview unavailable. Try Save video, or use a saved copy if the result link has expired.");return true;});
  resultButton(column,"Save video to gallery",true,()->{Uri saved=savedVideo(id);if(saved!=null){status.setText("Already saved in Movies/ProLensAI.");return;}download(id,url,false,savedUri->{if(page.isShowing())status.setText("Saved in Movies/ProLensAI. You can play it again even when the AI link expires.");});});
  resultButton(column,"Share video",false,()->{Uri saved=savedVideo(id);if(saved!=null)shareVideo(saved);else download(id,url,true,savedUri->{if(page.isShowing())status.setText("Saved in Movies/ProLensAI.");});});
  resultButton(column,template==null?"Edit video":"Finish with animated template",true,()->{if(busy)return;preview.stopPlayback();prepared[0]=false;loading[0]=false;play[0].setText("Play video");Uri saved=savedVideo(id);if(saved!=null)openEditor(saved,template);else download(id,url,false,savedUri->{if(page.isShowing())openEditor(savedUri,template);});});
  resultButton(column,"Back to creations",false,()->page.dismiss());
  ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.addView(column,new ScrollView.LayoutParams(-1,-2));
  final boolean[] navigating={false};
  page.setOnDismissListener(d->{preview.stopPlayback();if(!navigating[0]){if(back!=null)back.run();else history();}});
  StudioNavigation.show(page,scroll,StudioNavigation.CREATIONS,key->{if(busy)return;navigating[0]=true;page.dismiss();host.navigateStudio(key);});
 }
 private void openEditor(Uri uri,SmartTemplates.Theme template){if(!alive())return;Intent edit=new Intent(host,VideoEditActivity.class);edit.setData(uri);if(template!=null)edit.putExtra("smart_template",template.id);edit.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);host.startActivity(edit);}
 private interface Saved {void accept(Uri uri);}
 private void download(String id,String url,boolean share,Saved completed){
  if(busy||!alive())return;busy=true;ProgressDialog p=ProgressDialog.show(host,"Saving video","Downloading edited video…",true,false);
  worker.execute(()->{Uri uri=null;HttpURLConnection c=null;try{URL remote=resultUrl(url);c=(HttpURLConnection)remote.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);if(c.getResponseCode()!=200)throw new IOException("Result unavailable or expired");ContentValues cv=new ContentValues();cv.put(MediaStore.Video.Media.DISPLAY_NAME,"ProLens_AI_Wardrobe_"+System.currentTimeMillis()+".mp4");cv.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");cv.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/ProLensAI");cv.put(MediaStore.Video.Media.IS_PENDING,1);uri=host.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,cv);if(uri==null)throw new IOException("Unable to create gallery file");try(InputStream in=c.getInputStream();OutputStream out=host.getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Unable to write gallery file");byte[] b=new byte[65536];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>300L*1024*1024)throw new IOException("Video exceeds size limit");out.write(b,0,n);}if(total<100)throw new IOException("Empty result");}ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);host.getContentResolver().update(uri,done,null,null);final Uri saved=uri;if(!id.isEmpty())savedVideos().edit().putString(id,saved.toString()).apply();main.post(()->{busy=false;p.dismiss();if(!alive())return;if(completed!=null)completed.accept(saved);if(share)shareVideo(saved);});}catch(Exception ex){if(uri!=null)host.getContentResolver().delete(uri,null,null);main.post(()->{busy=false;p.dismiss();message("Save failed",error(ex));});}finally{if(c!=null)c.disconnect();}});
 }
}
