package com.prolens.ai;

import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.media3.common.util.UnstableApi;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.Segmentation;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import com.google.mlkit.vision.segmentation.Segmenter;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.*;

@UnstableApi
public final class PhotoDesignActivity extends ComponentActivity {
 private static final int BG=0xff101114,PANEL=0xff202228,GOLD=0xffe5c68c,FG=0xfff5f3ef,SOFT=0xffb4b6bd;
 private final ExecutorService worker=Executors.newSingleThreadExecutor(),thumbWorker=Executors.newSingleThreadExecutor();
 private final Bitmap[] thumbs=new Bitmap[PhotoBackgroundCatalog.ALL.length];
 private PhotoDesignCanvas canvas;private TextView status;private LinearLayout controls;
 private Button before,after,save;private final Button[] tabs=new Button[4];
 private GridAdapter adapter;private SeekBar personScale,backgroundBlurControl;private ActivityResultLauncher<String[]> customPicker;
 private volatile boolean destroyed=false;private boolean saving=false,preparing=true,loadingBackground=false,backgroundReady=false;private volatile int selectionRevision=0;private int tab=0;
 private Bitmap originalSubject;private PortraitBeauty.Geometry faceGeometry;private boolean faceChecked=false,faceDetecting=false,beautyWorking=false,beautyDirty=false;private int beautyRevision=0,smoothValue=0,glowValue=0,blushValue=0,lipValue=0,eyeValue=0,lipShade=1;
 private final android.os.Handler beautyHandler=new android.os.Handler(android.os.Looper.getMainLooper());private final Runnable beautyTask=()->launchBeauty();
 private String selectedId="",selectedName="",category="All";private Uri sourceUri;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int fill,int stroke){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(12));if(stroke!=0)g.setStroke(dp(1),stroke);return g;}
 private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(dp(3),dp(3),dp(3),dp(3));return t;}
 private Button button(String text,boolean primary,Runnable click){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(13);style(b,primary);b.setMinimumHeight(dp(44));b.setOnClickListener(v->{if(!saving)click.run();});return b;}
 private void style(Button b,boolean main){b.setBackgroundTintList(null);b.setBackground(shape(main?GOLD:PANEL,main?GOLD:0xff33353b));b.setTextColor(main?BG:FG);}
 private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
 private void weight(LinearLayout r,View b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(b,p);}
 @Override protected void onCreate(Bundle state){super.onCreate(state);
  sourceUri=getIntent().getData();customPicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri!=null&&!destroyed)chooseCustom(uri);});
  if(sourceUri==null){finish();return;}
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(10),dp(6),dp(10),dp(8));
  LinearLayout header=row();Button back=button("‹",false,this::finish);back.setContentDescription("Back");header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(44)));
  TextView title=label("Photo design",21,GOLD);title.setPadding(dp(10),0,0,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
  canvas=new PhotoDesignCanvas(this);root.addView(canvas,new LinearLayout.LayoutParams(-1,0,1));
  status=label("Isolating person on your phone…",12,SOFT);status.setMaxLines(2);root.addView(status);
  LinearLayout comparisons=row();before=button("Before",false,()->comparison(true));after=button("After",true,()->comparison(false));weight(comparisons,before);weight(comparisons,after);root.addView(comparisons);
  LinearLayout tools=row();String[] names={"Background","Person","Text","Beauty"};for(int i=0;i<4;i++){final int n=i;tabs[i]=button(names[i],i==0,()->showTab(n));weight(tools,tabs[i]);}root.addView(tools);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);controls=new LinearLayout(this);controls.setOrientation(1);scroll.addView(controls,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,dp(229)));
  save=button("Save photo copy",true,this::save);save.setEnabled(false);root.addView(save,new LinearLayout.LayoutParams(-1,dp(48)));
  canvas.onPersonScale=()->{if(personScale!=null)personScale.setProgress(Math.round(canvas.design.personScale*100)-35);};
  StudioSafeArea.show(this,root,BG);showTab(0);prepare();choosePreset(PhotoBackgroundCatalog.ALL[0]);loadThumbs();
 }
 private void comparison(boolean original){canvas.before=original;style(before,original);style(after,!original);canvas.invalidate();}
 private void refresh(){save.setEnabled(!saving&&!preparing&&!loadingBackground&&!beautyWorking&&!beautyDirty&&backgroundReady&&canvas.design.subject!=null&&canvas.design.background!=null);if(!preparing&&!loadingBackground&&!beautyWorking&&!beautyDirty&&backgroundReady&&!saving&&canvas.design.subject!=null&&canvas.design.background!=null)status.setText(selectedName+" · Processed locally");}
 private void showTab(int which){tab=which;canvas.beautyBefore=false;canvas.invalidate();for(int i=0;i<4;i++)style(tabs[i],i==which);canvas.dragLayer=which==1?PhotoDesignCanvas.PERSON:which==2?PhotoDesignCanvas.TEXT:0;controls.removeAllViews();personScale=null;backgroundBlurControl=null;adapter=null;
  if(which==0)backgroundPanel();else if(which==1)personPanel();else if(which==2)textPanel();else beautyPanel();
 }
 private void backgroundPanel(){
  backgroundBlurControl=seek("Background blur · 0–100",100,canvas.design.backgroundBlur,n->{canvas.design.backgroundBlur=n;canvas.invalidate();});backgroundBlurControl.setEnabled(!backgroundReady||canvas.design.blurredBackgrounds!=null);
  LinearLayout filters=row();Spinner spinner=new Spinner(this);String[] cats=PhotoBackgroundCatalog.categories();ArrayAdapter<String> choices=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,cats);spinner.setAdapter(choices);int position=Arrays.asList(cats).indexOf(category);spinner.setSelection(Math.max(0,position));filters.addView(spinner,new LinearLayout.LayoutParams(0,dp(45),1));
  Button custom=button("My gallery",false,()->customPicker.launch(new String[]{"image/*"}));filters.addView(custom,new LinearLayout.LayoutParams(dp(118),dp(44)));controls.addView(filters);
  GridView grid=new GridView(this);grid.setNumColumns(3);grid.setHorizontalSpacing(dp(5));grid.setVerticalSpacing(dp(5));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);adapter=new GridAdapter();grid.setAdapter(adapter);GridAdapter bound=adapter;
  grid.setOnItemClickListener((parent,v,pos,id)->{if(!saving)choosePreset(bound.entries.get(pos));});
  controls.addView(grid,new LinearLayout.LayoutParams(-1,dp(176)));spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){category=cats[i];bound.rebuild();}public void onNothingSelected(AdapterView<?> p){}});
 }
 private final class GridAdapter extends BaseAdapter{
  final ArrayList<PhotoBackgroundCatalog.Entry> entries=new ArrayList<>();
  GridAdapter(){rebuild();}
  void rebuild(){entries.clear();for(PhotoBackgroundCatalog.Entry e:PhotoBackgroundCatalog.ALL)if("All".equals(category)||category.equals(e.category))entries.add(e);notifyDataSetChanged();}
  public int getCount(){return entries.size();}public Object getItem(int i){return entries.get(i);}public long getItemId(int i){return entries.get(i).index;}
  public View getView(int i,View convert,android.view.ViewGroup parent){
   LinearLayout card;ImageView pic;TextView name;
   if(convert instanceof LinearLayout){card=(LinearLayout)convert;pic=(ImageView)card.getChildAt(0);name=(TextView)card.getChildAt(1);}
   else{card=new LinearLayout(PhotoDesignActivity.this);card.setOrientation(1);card.setPadding(dp(3),dp(3),dp(3),dp(3));pic=new ImageView(PhotoDesignActivity.this);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(pic,new LinearLayout.LayoutParams(-1,dp(58)));name=label("",11,FG);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(name);}
   PhotoBackgroundCatalog.Entry e=entries.get(i);card.setBackground(shape(PANEL,e.id.equals(selectedId)?GOLD:0xff33353b));pic.setImageBitmap(thumbs[e.index]);pic.setBackgroundColor(0xff33353b);name.setText(e.name);card.setContentDescription(e.name+" background");return card;
  }
 }
 private SeekBar seek(String title,int max,int init,java.util.function.IntConsumer callback){controls.addView(label(title,13,FG));SeekBar s=new SeekBar(this);s.setMax(max);s.setProgress(init);s.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));s.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));controls.addView(s,new LinearLayout.LayoutParams(-1,dp(39)));s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){if(user&&!saving){callback.accept(n);comparison(false);}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});return s;}
 private void personPanel(){
  controls.addView(label("Drag or pinch the person. Match lighting to the scene.",13,SOFT));
  personScale=seek("Person size",165,Math.round(canvas.design.personScale*100)-35,n->{canvas.design.personScale=(n+35)/100f;canvas.invalidate();});
  seek("Natural light match",100,Math.round(canvas.design.lightMatch*100),n->{canvas.design.lightMatch=n/100f;canvas.invalidate();});
  seek("Ground shadow · full body",100,Math.round(canvas.design.groundShadow*100),n->{canvas.design.groundShadow=n/100f;canvas.invalidate();});
  Button reset=button("Reset person & blend",false,()->{canvas.design.personX=.5f;canvas.design.personY=.5f;canvas.design.personScale=1;canvas.design.lightMatch=.8f;canvas.design.groundShadow=.30f;showTab(1);comparison(false);});
  controls.addView(reset,new LinearLayout.LayoutParams(-1,dp(42)));
 }
 private void textPanel(){
  controls.addView(label("Add text and drag it on the photo",13,SOFT));
  EditText field=new EditText(this);field.setSingleLine(false);field.setMaxLines(3);field.setTextColor(FG);field.setHintTextColor(SOFT);field.setHint("Enter text");field.setTextSize(15);field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});field.setText(canvas.design.text);controls.addView(field,new LinearLayout.LayoutParams(-1,dp(50)));
  field.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int a,int b,int c){if(!saving){canvas.design.text=s.toString();comparison(false);}}public void afterTextChanged(Editable e){}});
  String[] fontNames={"Modern","Editorial","Condensed","Elegant","Handwritten","Mono"},fonts={"sans-serif","serif","sans-serif-condensed","sans-serif-light","casual","monospace"};
  LinearLayout fontRow=row();Spinner font=new Spinner(this);font.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,fontNames));font.setSelection(Math.max(0,Arrays.asList(fonts).indexOf(canvas.design.font)));fontRow.addView(font,new LinearLayout.LayoutParams(0,dp(42),1));Button bold=button("Bold",canvas.design.bold,()->{canvas.design.bold=!canvas.design.bold;comparison(false);showTab(2);});fontRow.addView(bold,new LinearLayout.LayoutParams(dp(75),dp(42)));controls.addView(fontRow);
  font.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){if(!saving){canvas.design.font=fonts[i];canvas.invalidate();}}public void onNothingSelected(AdapterView<?> p){}});
  seek("Text size",150,Math.round(canvas.design.textSize*1000)-30,n->{canvas.design.textSize=(n+30)/1000f;canvas.invalidate();});
  LinearLayout colors=row();String[] labels={"White","Gold","Black","Pink","Blue"};int[] vals={Color.WHITE,GOLD,Color.BLACK,0xffff70bd,0xff86c8ff};for(int i=0;i<vals.length;i++){final int value=vals[i];Button b=button(labels[i],canvas.design.textColor==value,()->{canvas.design.textColor=value;comparison(false);showTab(2);});b.setTextSize(11);weight(colors,b);}controls.addView(colors);
 }
 private void beautyPanel(){
  if(preparing||originalSubject==null){controls.addView(label("Prepare a clear portrait first.",13,SOFT));return;}
  if(!faceChecked){controls.addView(label("Finding facial features locally…",13,SOFT));ensureFace();return;}
  if(faceGeometry==null){controls.addView(label("No clear face detected. Use a well-lit, front-facing photo. No filter applied.",13,SOFT));controls.addView(button("Retry face detection",false,()->{faceChecked=false;showTab(3);}));return;}
  controls.addView(label("Professional beauty · face detected",13,GOLD));
  String[] names={"Off","Natural","Studio","Soft Glam","Editorial","Red Carpet",RunwayGlow.NAME};
  int[][] values={{0,0,0,0,0,1},{55,35,0,0,16,0},{76,55,12,10,40,0},{78,53,55,45,48,1},{65,62,24,48,75,2},{88,64,60,78,80,1},RunwayGlow.beautyPreset()};
  for(int rowIndex=0;rowIndex<(names.length+2)/3;rowIndex++){LinearLayout presets=row();for(int col=0;col<3;col++){int i=rowIndex*3+col;if(i>=names.length)break;final int[] v=values[i];boolean active=smoothValue==v[0]&&glowValue==v[1]&&blushValue==v[2]&&lipValue==v[3]&&eyeValue==v[4]&&(lipValue==0||lipShade==v[5]);Button b=button(names[i],active,()->{smoothValue=v[0];glowValue=v[1];blushValue=v[2];lipValue=v[3];eyeValue=v[4];lipShade=v[5];showTab(3);queueBeauty();});b.setTextSize(12);weight(presets,b);}controls.addView(presets);}
  Button compare=button("Face before / after",false,()->{canvas.beautyBefore=!canvas.beautyBefore;comparison(false);status.setText(canvas.beautyBefore?"Original face · same design":"Retouched face · same design");});controls.addView(compare,new LinearLayout.LayoutParams(-1,dp(44)));
  seek("Skin retouch",100,smoothValue,n->{smoothValue=n;queueBeauty();});
  seek("Studio glow",100,glowValue,n->{glowValue=n;queueBeauty();});
  seek("Cheek blush",100,blushValue,n->{blushValue=n;queueBeauty();});
  seek("Eye definition",100,eyeValue,n->{eyeValue=n;queueBeauty();});
  seek("Lip tint",100,lipValue,n->{lipValue=n;queueBeauty();});
  LinearLayout shades=row();String[] shadeNames={"Nude","Rose","Coral"};for(int i=0;i<3;i++){final int shade=i;Button b=button(shadeNames[i],lipShade==shade,()->{lipShade=shade;if(lipValue==0)lipValue=45;showTab(3);queueBeauty();});weight(shades,b);}controls.addView(shades);
 }
 private void ensureFace(){
  if(faceDetecting||faceChecked||preparing||originalSubject==null)return;
  faceDetecting=true;final Bitmap source=canvas.design.source;
  worker.execute(()->{PortraitBeauty.Geometry g=null;try{g=PortraitBeauty.detect(source);}catch(Exception|OutOfMemoryError ignored){}final PortraitBeauty.Geometry found=g;
   runOnUiThread(()->{if(destroyed)return;faceDetecting=false;faceChecked=true;faceGeometry=found;if(tab==3)showTab(3);});
  });
 }
 private void queueBeauty(){
  if(saving||destroyed||faceGeometry==null||originalSubject==null)return;
  beautyRevision++;beautyDirty=true;canvas.beautyBefore=false;save.setEnabled(false);status.setText("Updating face preview…");beautyHandler.removeCallbacks(beautyTask);beautyHandler.postDelayed(beautyTask,130);
 }
 private void launchBeauty(){
  if(destroyed||saving||beautyWorking||!beautyDirty||faceGeometry==null)return;
  beautyWorking=true;beautyDirty=false;final int revision=beautyRevision,sm=smoothValue,gl=glowValue,bl=blushValue,li=lipValue,ey=eyeValue,shade=lipShade;final Bitmap original=originalSubject;final PortraitBeauty.Geometry geometry=faceGeometry;
  if(sm==0&&gl==0&&bl==0&&li==0&&ey==0){deliverBeauty(revision,original);return;}
  worker.execute(()->{Bitmap result=null;try{result=PortraitBeauty.render(original,geometry,sm,gl,bl,li,ey,shade);}catch(Exception|OutOfMemoryError ignored){}final Bitmap b=result;runOnUiThread(()->deliverBeauty(revision,b));});
 }
 private void deliverBeauty(int revision,Bitmap result){
  beautyWorking=false;if(destroyed){if(result!=originalSubject)recycle(result);return;}
  if(revision!=beautyRevision){if(result!=originalSubject)recycle(result);beautyHandler.removeCallbacks(beautyTask);beautyHandler.post(beautyTask);return;}
  Bitmap old=canvas.design.subject;boolean failed=result==null;
  if(failed){smoothValue=0;glowValue=0;blushValue=0;lipValue=0;eyeValue=0;result=originalSubject;if(tab==3)showTab(3);}
  canvas.design.subject=result;canvas.beautyBefore=false;comparison(false);if(old!=originalSubject&&old!=result)recycle(old);refresh();
  if(failed)status.setText("Beauty preview unavailable · original face restored");else status.setText(result==originalSubject?"Beauty off · original face":"Professional beauty applied · face only");
 }
 private void prepare(){
  worker.execute(()->{Bitmap source=null,person=null;String problem=null;try{source=PhotoStudio.load(getApplicationContext(),sourceUri,3000000);person=cutout(source);}catch(Exception|OutOfMemoryError e){problem=source==null?"Photo could not be read.":"Could not isolate a clear person. Choose another photo.";}
   final Bitmap s=source,p=person;final String error=problem;runOnUiThread(()->{if(destroyed){recycle(s);recycle(p);return;}preparing=false;canvas.design.source=s;canvas.design.subject=p;canvas.design.unretouchedSubject=p;originalSubject=p;if(canvas.design.background!=null)canvas.design.blendProfile=SceneBlend.estimate(p,canvas.design.background);canvas.invalidate();if(tab==3)showTab(3);if(error!=null){status.setText(error);save.setEnabled(false);}else refresh();});
  });
 }
 static Bitmap cutout(Bitmap source)throws Exception{
  int w=source.getWidth(),h=source.getHeight();float factor=Math.min(1f,960f/Math.max(w,h));
  Bitmap small=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(w*factor)),Math.max(1,Math.round(h*factor)),true);
  Segmenter seg=null;
  try{
   seg=Segmentation.getClient(new SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build());
   SegmentationMask mask=Tasks.await(seg.process(InputImage.fromBitmap(small,0)),25,TimeUnit.SECONDS);
   return NaturalMatte.extract(source,mask);
  }finally{if(seg!=null)seg.close();if(small!=source)small.recycle();}
 }
 private Bitmap decodeAtlas(String path)throws Exception{try(InputStream stream=getAssets().open(path)){Bitmap b=BitmapFactory.decodeStream(stream);if(b==null)throw new IllegalArgumentException("Background missing");return b;}}
 private static Bitmap crop(Bitmap atlas,ThemeBackgrounds.Tile tile){int w=atlas.getWidth(),h=atlas.getHeight(),l=Math.round(tile.column*w/5f)+4,t=Math.round(tile.row*h/2f)+4,r=Math.round((tile.column+1)*w/5f)-4,b=Math.round((tile.row+1)*h/2f)-4;return Bitmap.createBitmap(atlas,l,t,r-l,b-t);}
 private Bitmap plate(String id)throws Exception{ThemeBackgrounds.Tile tile=ThemeBackgrounds.locate(id);Bitmap atlas=decodeAtlas(tile.asset);try{return crop(atlas,tile);}finally{atlas.recycle();}}
 private void choosePreset(PhotoBackgroundCatalog.Entry entry){if(saving)return;selectedId=entry.id;selectedName=entry.name;loadingBackground=true;backgroundReady=false;save.setEnabled(false);status.setText("Opening "+entry.name+"…");if(adapter!=null)adapter.notifyDataSetChanged();final int v=++selectionRevision;worker.execute(()->{Bitmap b=null;try{b=plate(entry.id);}catch(Exception|OutOfMemoryError ignored){}deliverBackground(v,b,v==selectionRevision&&!destroyed?BackgroundDepth.prepare(b):null);});}
 private void chooseCustom(Uri uri){if(saving)return;selectedId="";selectedName="My gallery background";loadingBackground=true;backgroundReady=false;save.setEnabled(false);status.setText("Opening your background locally…");if(adapter!=null)adapter.notifyDataSetChanged();final int v=++selectionRevision;worker.execute(()->{Bitmap b=null;try{b=PhotoStudio.load(getApplicationContext(),uri,3000000);}catch(Exception|OutOfMemoryError ignored){}deliverBackground(v,b,v==selectionRevision&&!destroyed?BackgroundDepth.prepare(b):null);});}
 private void deliverBackground(int rev,Bitmap bitmap,Bitmap[] depths){
  runOnUiThread(()->{if(destroyed||rev!=selectionRevision){recycle(bitmap);BackgroundDepth.recycle(depths);return;}
   loadingBackground=false;if(bitmap==null){BackgroundDepth.recycle(depths);status.setText("Could not open background. Select another scene.");save.setEnabled(false);return;}
   backgroundReady=true;Bitmap old=canvas.design.background;Bitmap[] oldDepth=canvas.design.blurredBackgrounds;
   canvas.design.background=bitmap;canvas.design.blurredBackgrounds=depths;canvas.design.blendProfile=SceneBlend.estimate(canvas.design.unretouchedSubject,bitmap);
   if(depths==null)canvas.design.backgroundBlur=0;if(backgroundBlurControl!=null){backgroundBlurControl.setEnabled(depths!=null);backgroundBlurControl.setProgress(canvas.design.backgroundBlur);}
   comparison(false);recycle(old);BackgroundDepth.recycle(oldDepth);
   if(!preparing&&canvas.design.subject==null)status.setText("No clear person detected. Choose another photo.");else refresh();
   if(depths==null&&!preparing&&canvas.design.subject!=null){status.setText("Background ready · blur unavailable");if(tab==0)showTab(0);}
  });
 }
 private void loadThumbs(){thumbWorker.execute(()->{Bitmap atlas=null;String last="";try{for(PhotoBackgroundCatalog.Entry e:PhotoBackgroundCatalog.ALL){if(destroyed||Thread.currentThread().isInterrupted())break;ThemeBackgrounds.Tile tile=ThemeBackgrounds.locate(e.id);if(!last.equals(tile.asset)){recycle(atlas);atlas=decodeAtlas(tile.asset);last=tile.asset;}Bitmap p=crop(atlas,tile),thumb=Bitmap.createScaledBitmap(p,140,140,true);if(p!=thumb)p.recycle();runOnUiThread(()->{if(destroyed){recycle(thumb);return;}thumbs[e.index]=thumb;if(adapter!=null&&(e.index%5==4||e.index==thumbs.length-1))adapter.notifyDataSetChanged();});}}catch(Exception|OutOfMemoryError ignored){}finally{recycle(atlas);}});}
 private void save(){if(saving||preparing||loadingBackground||beautyWorking||beautyDirty||!backgroundReady||canvas.design.subject==null||canvas.design.background==null)return;saving=true;canvas.enabled=false;canvas.beautyBefore=false;comparison(false);save.setEnabled(false);status.setText("Saving your photo design…");PhotoDesignCanvas.Design snapshot=canvas.design.copy();worker.execute(()->{Bitmap result=null;Uri uri=null;try{int w=snapshot.source.getWidth(),h=snapshot.source.getHeight();result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);PhotoDesignCanvas.drawScene(new Canvas(result),new RectF(0,0,w,h),snapshot,false);uri=PhotoStudio.save(getApplicationContext(),result,"ProLens_Design");}catch(Exception|OutOfMemoryError ignored){}finally{recycle(result);}final Uri done=uri;runOnUiThread(()->{if(destroyed)return;saving=false;canvas.enabled=true;refresh();if(done==null)status.setText("Could not save photo. Try again.");else{setResult(RESULT_OK,new Intent().setData(done).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));status.setText("Saved to gallery · Original kept");Toast.makeText(this,"Photo design saved",Toast.LENGTH_SHORT).show();}});});}
 private static void recycle(Bitmap b){if(b!=null&&!b.isRecycled())b.recycle();}
 @Override protected void onDestroy(){destroyed=true;beautyHandler.removeCallbacks(beautyTask);worker.shutdownNow();thumbWorker.shutdownNow();super.onDestroy();}
}
