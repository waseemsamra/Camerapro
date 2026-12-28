package com.prolens.ai;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.Locale;
import java.util.Arrays;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.media3.common.util.UnstableApi;

/** Original animated portrait-reel gallery. Preview first, then use the selected theme on local video. */
@UnstableApi
public final class SmartTemplatesActivity extends ComponentActivity {
 static final int PICK_AI_TEMPLATE=50;
 private static final int BG=0xff101114,PANEL=0xff1c1e23,GOLD=0xffe5c68c,FG=0xfff5f3ef,SOFT=0xffb4b6bd;
 private SmartTemplates.Theme selected=SmartTemplates.CATALOG[0];
 private final LinearLayout[] cards=new LinearLayout[SmartTemplates.CATALOG.length];
 private ActivityResultLauncher<Intent> picker;private String pendingTemplate;private boolean choosing,pendingAi,pendingLocal;
 private Dialog previewDialog,localDialog;private Button use,aiUse,localUse;private TextView previewFeedback,galleryFeedback,themeCount;
 private LinearLayout grid,categoryRow;private ScrollView galleryScroll;private EditText search;private String category="All",query="";
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int fill,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(14));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(3),0,dp(4));if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private Button button(String value,boolean primary,Runnable click){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?BG:FG);b.setMinimumHeight(dp(48));b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(primary?GOLD:PANEL,primary?0:0xff34363c),null));b.setOnClickListener(v->click.run());return b;}
 private LinearLayout column(){LinearLayout col=new LinearLayout(this);col.setOrientation(1);return col;}
 private LinearLayout header(String name,Runnable onBack){LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);Button back=button("‹",false,onBack);back.setContentDescription("Back");bar.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView label=text(name,22,GOLD,true);label.setPadding(dp(12),0,0,0);bar.addView(label,new LinearLayout.LayoutParams(0,-2,1));return bar;}
 private void status(String msg){if(previewFeedback!=null)previewFeedback.setText(msg);if(galleryFeedback!=null)galleryFeedback.setText(msg);}
 private void resetUse(){if(use!=null){use.setEnabled(!choosing);use.setText(choosing&&!pendingAi&&!pendingLocal?"Opening videos…":"Motion only · Free");}if(aiUse!=null){aiUse.setEnabled(!choosing);aiUse.setText(choosing&&pendingAi?"Opening videos…":"AI transform · Outfit + scene");}if(localUse!=null){localUse.setEnabled(!choosing);localUse.setText(choosing&&pendingLocal?"Opening videos…":"Free preview · Your video");}}
 @Override public void onCreate(Bundle state){super.onCreate(state);
  if(state!=null){category=state.getString("category","All");query=state.getString("query","");SmartTemplates.Theme restored=SmartTemplates.find(state.getString("selected_template"));if(restored!=null)selected=restored;pendingTemplate=state.getString("pending_template");pendingAi=state.getBoolean("pending_ai");pendingLocal=state.getBoolean("pending_local");choosing=pendingTemplate!=null;}
  picker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
   choosing=false;String id=pendingTemplate!=null?pendingTemplate:selected.id;boolean ai=pendingAi,local=pendingLocal;pendingTemplate=null;pendingAi=false;pendingLocal=false;resetUse();
   Intent data=result.getData();Uri uri=data==null?null:data.getData();
   if(result.getResultCode()!=Activity.RESULT_OK||uri==null){status("No video selected. You can try again.");return;}
   try{
    if(local){SmartTemplates.Theme t=SmartTemplates.find(id);if(t==null)return;if(previewDialog!=null)previewDialog.dismiss();if(localDialog!=null)localDialog.dismiss();localDialog=LocalTemplatePreview.show(this,uri,t,getCallingActivity()==null?null:()->returnAi(uri,id));return;}
    if(ai){returnAi(uri,id);return;}
    Intent edit=new Intent(this,VideoEditActivity.class);edit.putExtra("smart_template",id);edit.setData(uri);edit.setClipData(android.content.ClipData.newRawUri("Selected video",uri));edit.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    if(previewDialog!=null)previewDialog.dismiss();status("Opening selected template…");startActivity(edit);
   }catch(Exception ex){status("Could not open this video. Choose a different video.");android.util.Log.w("ProLensTemplates","Open editor failed",ex);}
  });
  LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(12),dp(8),dp(12),dp(8));root.addView(header("Smart Templates",this::finish));
  galleryFeedback=text("Free personal preview · AI outfit + scene · Motion editing",13,SOFT,false);galleryFeedback.setPadding(dp(4),dp(6),dp(4),dp(6));root.addView(galleryFeedback);
  search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(FG);search.setHintTextColor(SOFT);search.setHint("Search by theme, outfit or scene");search.setPadding(dp(12),dp(8),dp(12),dp(8));search.setBackground(shape(PANEL,0xff34363c));search.setText(query);root.addView(search,new LinearLayout.LayoutParams(-1,dp(46)));
  HorizontalScrollView categoryStrip=new HorizontalScrollView(this);categoryStrip.setHorizontalScrollBarEnabled(false);categoryStrip.setFillViewport(false);categoryRow=new LinearLayout(this);categoryRow.setGravity(Gravity.CENTER_VERTICAL);categoryStrip.addView(categoryRow,new HorizontalScrollView.LayoutParams(-2,-2));root.addView(categoryStrip,new LinearLayout.LayoutParams(-1,-2));
  themeCount=text("",12,SOFT,false);themeCount.setPadding(dp(4),dp(2),0,dp(3));root.addView(themeCount);
  galleryScroll=new ScrollView(this);galleryScroll.setFillViewport(false);galleryScroll.setClipToPadding(false);grid=column();grid.setPadding(0,0,0,dp(12));galleryScroll.addView(grid,new ScrollView.LayoutParams(-1,-2));root.addView(galleryScroll,new LinearLayout.LayoutParams(-1,0,1));
  renderCategories();renderGallery();
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();renderGallery();galleryScroll.scrollTo(0,0);}public void afterTextChanged(Editable s){}});
  root.setFocusableInTouchMode(true);root.requestFocus();
  StudioSafeArea.show(this,root,BG);updateSelection();
  if(state!=null&&state.getBoolean("preview_open"))root.post(()->{if(!isFinishing())showPreview(selected);});
 }
 private void renderCategories(){
  categoryRow.removeAllViews();String[] names=new String[SmartTemplates.CATEGORIES.length+1];names[0]="All";System.arraycopy(SmartTemplates.CATEGORIES,0,names,1,SmartTemplates.CATEGORIES.length);
  for(String name:names){Button b=button(name,name.equals(category),()->{category=name;renderCategories();renderGallery();galleryScroll.scrollTo(0,0);});b.setMinWidth(dp(56));b.setMinimumWidth(dp(56));b.setTextSize(12);b.setPadding(dp(12),0,dp(12),0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(42));lp.setMargins(dp(3),dp(6),dp(3),dp(6));categoryRow.addView(b,lp);}
 }
 private void renderGallery(){
  grid.removeAllViews();Arrays.fill(cards,null);String needle=query.trim().toLowerCase(Locale.ROOT);int shown=0;LinearLayout row=null;
  for(int i=0;i<SmartTemplates.CATALOG.length;i++){
   final SmartTemplates.Theme theme=SmartTemplates.CATALOG[i];
   if(!"All".equals(category)&&!category.equals(theme.category))continue;
   String hay=(theme.name+" "+theme.category+" "+theme.outfit+" "+theme.background).toLowerCase(Locale.ROOT);
   if(!needle.isEmpty()&&!hay.contains(needle))continue;
   if(shown%2==0){row=new LinearLayout(this);row.setOrientation(0);grid.addView(row,new LinearLayout.LayoutParams(-1,-2));}
   LinearLayout card=column();card.setPadding(dp(5),dp(5),dp(5),dp(7));card.setBackground(shape(PANEL,0xff34363c));card.setClipToOutline(true);
   SmartTemplates.Preview reel=new SmartTemplates.Preview(this,theme,true);reel.setReelAspect(true);card.addView(reel,new LinearLayout.LayoutParams(-1,-2));
   TextView title=text(theme.name,14,FG,true);title.setPadding(dp(4),dp(6),dp(4),0);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(title);
   TextView categoryLabel=text(theme.category,11,SOFT,false);categoryLabel.setPadding(dp(4),dp(2),dp(4),0);card.addView(categoryLabel);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),dp(3),dp(4),dp(9));row.addView(card,lp);cards[i]=card;
   card.setFocusable(true);card.setContentDescription("Watch "+theme.name+" animated template, "+theme.outfit);card.setOnClickListener(v->showPreview(theme));shown++;
  }
  if(shown%2==1&&row!=null){View spacer=new View(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,1,1);lp.setMargins(dp(4),0,dp(4),0);row.addView(spacer,lp);}
  if(shown==0)grid.addView(text("No matching themes. Try another outfit, theme or scene.",14,SOFT,false));
  themeCount.setText(shown+" of "+SmartTemplates.CATALOG.length+" themes");updateSelection();
 }
 private void updateSelection(){for(int i=0;i<cards.length;i++)if(cards[i]!=null)cards[i].setBackground(shape(PANEL,SmartTemplates.CATALOG[i].id.equals(selected.id)?GOLD:0xff34363c));}
 private void showPreview(SmartTemplates.Theme theme){
  if(isFinishing()||(choosing&&previewDialog!=null))return;selected=theme;updateSelection();
  if(previewDialog!=null)previewDialog.dismiss();
  Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);previewDialog=dialog;
  LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(12),dp(8),dp(12),dp(12));root.addView(header(theme.name,dialog::dismiss));
  TextView description=text(theme.description,13,SOFT,false);description.setMaxLines(2);description.setPadding(dp(4),dp(6),dp(4),dp(6));root.addView(description);
  SmartTemplates.Preview player=new SmartTemplates.Preview(this,theme,true);player.setReelAspect(true);player.setBackgroundColor(0xff08090b);
  LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(-1,0,1);previewParams.setMargins(0,dp(4),0,dp(6));root.addView(player,previewParams);
  TextView look=text("Outfit: "+theme.outfit+"\nScene: "+theme.background,12,FG,false);look.setMaxLines(4);look.setEllipsize(android.text.TextUtils.TruncateAt.END);root.addView(look);
  previewFeedback=text("Sample look · AI transformation uses credits and can vary. Motion-only keeps your original clothing and scene.",12,SOFT,false);previewFeedback.setMaxLines(3);root.addView(previewFeedback);
  localUse=button("Free preview · Your video",true,()->chooseVideo(false,true));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(5);root.addView(localUse,lp);
  aiUse=button("AI transform · Outfit + scene",false,()->chooseVideo(true,false));LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,dp(52));ap.topMargin=dp(6);root.addView(aiUse,ap);
  use=button("Motion only · Free",false,()->chooseVideo(false,false));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(48));bp.topMargin=dp(6);root.addView(use,bp);resetUse();
  dialog.setOnDismissListener(d->{if(previewDialog==dialog){previewDialog=null;use=null;aiUse=null;localUse=null;previewFeedback=null;}});
  StudioSafeArea.show(dialog,root,BG);
 }
 private void returnAi(Uri uri,String id){if(isFinishing())return;Intent request=new Intent();request.putExtra("smart_template",id);request.setData(uri);request.setClipData(android.content.ClipData.newRawUri("Selected video",uri));request.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);setResult(Activity.RESULT_OK,request);if(previewDialog!=null)previewDialog.dismiss();if(localDialog!=null)localDialog.dismiss();finish();}
 private void chooseVideo(boolean ai,boolean local){
  if(choosing||isFinishing())return;if(ai&&getCallingActivity()==null){status("Open Smart Templates from ProLens Studio to use AI transformation.");return;}choosing=true;pendingTemplate=selected.id;pendingAi=ai;pendingLocal=local;resetUse();status("Choose a video from your gallery.");
  try{
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);picker.launch(i);
  }catch(Exception first){
   try{Intent fallback=new Intent(Intent.ACTION_GET_CONTENT);fallback.setType("video/*");fallback.addCategory(Intent.CATEGORY_OPENABLE);fallback.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);picker.launch(fallback);}
   catch(Exception second){choosing=false;pendingTemplate=null;pendingAi=false;pendingLocal=false;resetUse();status("Video picker unavailable. Please try again.");android.util.Log.w("ProLensTemplates","Picker failed",second);}
  }
 }
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("selected_template",selected.id);state.putString("category",category);state.putString("query",query);state.putString("pending_template",pendingTemplate);state.putBoolean("pending_ai",pendingAi);state.putBoolean("pending_local",pendingLocal);state.putBoolean("preview_open",previewDialog!=null);}
 @Override protected void onDestroy(){if(previewDialog!=null)previewDialog.dismiss();if(localDialog!=null)localDialog.dismiss();super.onDestroy();}
}
