package com.prolens.ai;

import android.content.Intent;
import android.net.Uri;
import android.app.Activity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.media3.common.util.UnstableApi;

/** Browse original animated templates before choosing a video. */
@UnstableApi
public final class SmartTemplatesActivity extends ComponentActivity {
 private static final int BG=0xff101114,PANEL=0xff1c1e23,GOLD=0xffe5c68c,FG=0xfff5f3ef,SOFT=0xffb4b6bd;
 private SmartTemplates.Theme selected=SmartTemplates.CATALOG[0];private SmartTemplates.Preview hero;private ScrollView galleryScroll;private TextView title,detail,feedback;private Button use;private final LinearLayout[] cards=new LinearLayout[SmartTemplates.CATALOG.length];
 private ActivityResultLauncher<Intent> picker;private String pendingTemplate;private boolean choosing;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int fill,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(14));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(3),0,dp(4));if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
 private Button button(String text,boolean primary,Runnable click){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?BG:FG);b.setMinimumHeight(dp(48));b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(primary?GOLD:PANEL,primary?0:0xff34363c),null));b.setOnClickListener(v->click.run());return b;}
 @Override public void onCreate(Bundle state){super.onCreate(state);
  if(state!=null){SmartTemplates.Theme restored=SmartTemplates.find(state.getString("selected_template"));if(restored!=null)selected=restored;pendingTemplate=state.getString("pending_template");}
  picker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
   choosing=false;use.setEnabled(true);use.setText("Choose video · "+selected.name);
   Intent data=result.getData();Uri uri=data==null?null:data.getData();
   if(result.getResultCode()!=Activity.RESULT_OK||uri==null){pendingTemplate=null;feedback.setText("No video selected. Tap Choose video to try again.");return;}
   String id=pendingTemplate!=null?pendingTemplate:selected.id;pendingTemplate=null;
   try{
    // Pass only the selected content URI; no upload or persistent grant is needed.
    Intent edit=new Intent(this,VideoEditActivity.class);edit.putExtra("smart_template",id);edit.setData(uri);edit.setClipData(android.content.ClipData.newRawUri("Selected video",uri));edit.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    feedback.setText("Opening video editor with "+selected.name+"…");startActivity(edit);
   }catch(Exception ex){feedback.setText("Could not open this video. Choose a different video.");android.util.Log.w("ProLensTemplates","Open editor failed",ex);}
  });
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(16),dp(8),dp(16),dp(12));
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);Button back=button("‹",false,this::finish);back.setContentDescription("Back to ProLens");header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView name=text("Smart Templates",22,GOLD,true);name.setPadding(dp(12),0,0,0);header.addView(name,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
  ScrollView scroll=new ScrollView(this);galleryScroll=scroll;scroll.setFillViewport(false);LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(0,dp(8),0,dp(12));
  title=text(selected.name,22,FG,true);content.addView(title);detail=text(selected.description,13,SOFT,false);content.addView(detail);
  use=button("Choose video · "+selected.name,true,this::chooseVideo);LinearLayout.LayoutParams up=new LinearLayout.LayoutParams(-1,-2);up.topMargin=dp(8);up.bottomMargin=dp(4);content.addView(use,up);
  feedback=text("Select a video from your phone to apply this theme.",12,SOFT,false);content.addView(feedback);
  LinearLayout previewContainer=new LinearLayout(this);previewContainer.setGravity(Gravity.CENTER);previewContainer.setBackground(shape(0xff0a0b0e,0xff34363c));LinearLayout.LayoutParams pl=new LinearLayout.LayoutParams(-1,dp(312));pl.setMargins(0,dp(8),0,dp(8));content.addView(previewContainer,pl);
  hero=new SmartTemplates.Preview(this,selected,true);previewContainer.addView(hero,new LinearLayout.LayoutParams(dp(170),dp(302)));
  content.addView(text("Motion preview · add your own footage",12,SOFT,false));content.addView(text("Choose a theme",16,GOLD,true));
  LinearLayout row=null;for(int i=0;i<SmartTemplates.CATALOG.length;i++){final int index=i;SmartTemplates.Theme theme=SmartTemplates.CATALOG[i];if(i%2==0){row=new LinearLayout(this);row.setOrientation(0);content.addView(row,new LinearLayout.LayoutParams(-1,-2));}
   LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(7),dp(7),dp(7),dp(8));card.setBackground(shape(theme.id.equals(selected.id)?0xff30281e:PANEL,theme.id.equals(selected.id)?GOLD:0xff34363c));SmartTemplates.Preview preview=new SmartTemplates.Preview(this,theme,false);card.addView(preview,new LinearLayout.LayoutParams(-1,dp(172)));card.addView(text(theme.name,14,FG,true));card.addView(text(theme.category,11,SOFT,false));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),dp(4),dp(4),dp(6));row.addView(card,lp);cards[i]=card;card.setFocusable(true);card.setContentDescription("Preview "+theme.name);card.setOnClickListener(v->select(index));
  }
  scroll.addView(content,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  StudioSafeArea.show(this,root,BG);
 }
 private void select(int index){if(choosing)return;selected=SmartTemplates.CATALOG[index];title.setText(selected.name);detail.setText(selected.description);hero.setTheme(selected);use.setText("Choose video · "+selected.name);feedback.setText("Select a video from your phone to apply this theme.");if(galleryScroll!=null)galleryScroll.smoothScrollTo(0,0);for(int i=0;i<cards.length;i++)cards[i].setBackground(shape(i==index?0xff30281e:PANEL,i==index?GOLD:0xff34363c));}
 private void chooseVideo(){
  if(choosing||isFinishing())return;choosing=true;pendingTemplate=selected.id;use.setEnabled(false);use.setText("Opening your videos…");feedback.setText("Choose a video from your gallery.");
  try{
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);picker.launch(i);
  }catch(Exception first){
   try{Intent fallback=new Intent(Intent.ACTION_GET_CONTENT);fallback.setType("video/*");fallback.addCategory(Intent.CATEGORY_OPENABLE);fallback.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);picker.launch(fallback);}
   catch(Exception second){choosing=false;pendingTemplate=null;use.setEnabled(true);use.setText("Choose video · "+selected.name);feedback.setText("Video picker unavailable. Try again from your device gallery.");android.util.Log.w("ProLensTemplates","Picker failed",second);}
  }
 }
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("selected_template",selected.id);state.putString("pending_template",pendingTemplate);}
}
