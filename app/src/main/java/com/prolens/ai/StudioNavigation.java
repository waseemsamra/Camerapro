package com.prolens.ai;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared, safe-area-contained navigation drawer. Studio screens and camera use the same destinations. */
final class StudioNavigation extends FrameLayout {
 static final String DASHBOARD="dashboard",CAMERA="camera",VIDEO="video",WARDROBE="wardrobe",
     VIDEO_WARDROBE="video_wardrobe",STYLES="styles",EDIT="edit",TEMPLATES="templates",CREATIONS="creations",WALLET="wallet",
     MEMBERSHIP="membership",ACCOUNT="account",FILTERS="filters";
 private static final String[][] ITEMS={
  {DASHBOARD,"Dashboard"},{CAMERA,"Pro Camera"},{VIDEO,"Video Studio"},{EDIT,"Edit Studio"},{TEMPLATES,"Smart Templates"},{WARDROBE,"AI Wardrobe"},
  {VIDEO_WARDROBE,"AI Video Wardrobe"},{STYLES,"Premium Styles"},{FILTERS,"Premium Filters"},
  {CREATIONS,"My Creations"},{WALLET,"Wallet & Credits"},{MEMBERSHIP,"Membership"},{ACCOUNT,"My Account"}
 };
 private static final int BG=0xff101114,PANEL=0xff1c1e23,GOLD=0xffe5c68c,FG=0xfff5f3ef,SOFT=0xffb4b6bd;
 interface Destination {void open(String key);}
 interface Visibility {void changed(boolean open);}
 private final View content,scrim;private final ScrollView panel;
 private final Destination destination;private final int contentA11y;
 private Visibility visibility;private boolean opened;
 StudioNavigation(Context context,View page,String active,boolean toolbar,Destination route){
  super(context);destination=route;setBackgroundColor(BG);setClipChildren(true);setClipToPadding(true);
  if(toolbar){
   LinearLayout shell=new LinearLayout(context);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);
   LinearLayout bar=new LinearLayout(context);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(12),dp(6),dp(12),dp(6));
   Button toggle=menuButton(context);bar.addView(toggle,new LinearLayout.LayoutParams(dp(48),dp(48)));toggle.setOnClickListener(v->open());
   TextView brand=label("PROLENS AI",16,GOLD,true);brand.setLetterSpacing(.10f);brand.setPadding(dp(12),0,dp(8),0);bar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
   Button camera=button("Camera",GOLD,PANEL);camera.setContentDescription("Return to Pro Camera");bar.addView(camera,new LinearLayout.LayoutParams(-2,dp(48)));camera.setOnClickListener(v->destination.open(CAMERA));
   shell.addView(bar,new LinearLayout.LayoutParams(-1,-2));View line=new View(context);line.setBackgroundColor(0xff34363c);shell.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));shell.addView(page,new LinearLayout.LayoutParams(-1,0,1));content=shell;
  }else content=page;
  contentA11y=content.getImportantForAccessibility();addView(content,new FrameLayout.LayoutParams(-1,-1));
  scrim=new View(context);scrim.setBackgroundColor(0xbb000000);scrim.setVisibility(GONE);scrim.setClickable(true);scrim.setContentDescription("Close navigation menu");scrim.setOnClickListener(v->close());addView(scrim,new FrameLayout.LayoutParams(-1,-1));
  panel=new ScrollView(context);panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);panel.setFillViewport(true);panel.setBackgroundColor(BG);panel.setElevation(dp(18));panel.setVisibility(GONE);panel.setClickable(true);
  LinearLayout drawer=new LinearLayout(context);drawer.setOrientation(LinearLayout.VERTICAL);drawer.setPadding(dp(18),dp(14),dp(18),dp(20));drawer.setBackgroundColor(BG);drawer.setClickable(true);
  LinearLayout top=new LinearLayout(context);top.setGravity(Gravity.CENTER_VERTICAL);
  TextView brand=label("PROLENS AI",20,GOLD,true);brand.setLetterSpacing(.08f);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
  Button close=button("×",GOLD,PANEL);close.setTextSize(24);close.setContentDescription("Close navigation menu");top.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));close.setOnClickListener(v->close());drawer.addView(top,new LinearLayout.LayoutParams(-1,-2));
  divider(drawer);
  for(String[] item:ITEMS){
   if(WALLET.equals(item[0]))divider(drawer);
   boolean selected=item[0].equals(active);
   LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(52));row.setPadding(dp(12),dp(8),dp(10),dp(8));
   row.setBackground(ripple(selected?0xff2d271e:PANEL,selected?GOLD:0xff2b2d32,12));
   TextView text=label(item[1],15,selected?GOLD:FG,selected);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
   TextView chevron=label("›",22,selected?GOLD:SOFT,false);row.addView(chevron,new LinearLayout.LayoutParams(-2,-2));
   row.setFocusable(true);row.setSelected(selected);row.setContentDescription(item[1]+(selected?", current page":""));row.setOnClickListener(v->{closeImmediately();destination.open(item[0]);});
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);drawer.addView(row,p);
  }
  panel.addView(drawer,new ScrollView.LayoutParams(-1,-2));addView(panel,new FrameLayout.LayoutParams(dp(310),-1,Gravity.LEFT));
 }
 static Button menuButton(Context context){
  float density=context.getResources().getDisplayMetrics().density;
  Button b=new Button(context);b.setText("☰");b.setTextSize(22);b.setTextColor(GOLD);b.setAllCaps(false);b.setGravity(Gravity.CENTER);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(0,0,0,0);b.setContentDescription("Open navigation menu");
  GradientDrawable bg=new GradientDrawable();bg.setColor(PANEL);bg.setCornerRadius(Math.round(12*density));bg.setStroke(Math.max(1,Math.round(density)),0xff34363c);b.setBackgroundTintList(null);b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x35ffffff),bg,null));
  return b;
 }
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView label(String value,int size,int color,boolean bold){TextView t=new TextView(getContext());t.setText(value);t.setTextColor(color);t.setTextSize(size);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private Button button(String value,int color,int background){Button b=new Button(getContext());b.setAllCaps(false);b.setText(value);b.setTextColor(color);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(10),0,dp(10),0);b.setBackgroundTintList(null);b.setBackground(ripple(background,0xff34363c,12));return b;}
 private RippleDrawable ripple(int fill,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return new RippleDrawable(ColorStateList.valueOf(0x35ffffff),d,null);}
 private void divider(LinearLayout parent){View line=new View(getContext());line.setBackgroundColor(0xff34363c);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(12);lp.bottomMargin=dp(6);parent.addView(line,lp);}
 @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);int width=Math.min(dp(330),Math.max(1,w-dp(40)));ViewGroup.LayoutParams lp=panel.getLayoutParams();if(lp.width!=width){lp.width=width;panel.setLayoutParams(lp);}}
 private float offscreen(){int width=panel.getWidth()>0?panel.getWidth():panel.getLayoutParams().width;return -width;}
 void setVisibilityListener(Visibility listener){visibility=listener;}
 boolean isOpen(){return opened;}
 void open(){
  if(opened)return;opened=true;panel.animate().cancel();scrim.animate().cancel();
  InputMethodManager ime=(InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(getWindowToken(),0);
  content.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  scrim.setAlpha(0f);scrim.setVisibility(VISIBLE);panel.setTranslationX(offscreen());panel.setVisibility(VISIBLE);
  scrim.animate().alpha(1f).setDuration(180).start();panel.animate().translationX(0).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
  panel.requestFocus();if(visibility!=null)visibility.changed(true);
 }
 void close(){
  if(!opened)return;opened=false;panel.animate().cancel();scrim.animate().cancel();if(visibility!=null)visibility.changed(false);
  scrim.animate().alpha(0f).setDuration(160).start();panel.animate().translationX(offscreen()).setDuration(180).withEndAction(()->{if(!opened)hide();}).start();
 }
 void closeImmediately(){if(!opened)return;opened=false;panel.animate().cancel();scrim.animate().cancel();hide();if(visibility!=null)visibility.changed(false);}
 private void hide(){panel.setVisibility(GONE);scrim.setVisibility(GONE);content.setImportantForAccessibility(contentA11y);}
 void bindBack(Dialog dialog){
  dialog.setOnKeyListener((d,key,event)->{
   if(key!=KeyEvent.KEYCODE_BACK||!isOpen())return false;
   if(event.getAction()==KeyEvent.ACTION_UP)close();return true;
  });
 }
 static void show(Dialog dialog,View page,String active,Destination route){
  StudioNavigation navigation=new StudioNavigation(page.getContext(),page,active,true,route);
  navigation.bindBack(dialog);
  if(dialog.getWindow()!=null)dialog.getWindow().setWindowAnimations(0);
  StudioSafeArea.show(dialog,navigation,BG);
 }
}
