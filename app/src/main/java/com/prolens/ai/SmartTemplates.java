package com.prolens.ai;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import androidx.media3.common.Effect;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.MatrixTransformation;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.StaticOverlaySettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Original ProLens motion designs. No downloaded template, logo, stock clip or soundtrack is required. */
@UnstableApi
final class SmartTemplates {
 static final class Theme {
  final String id,name,category,description,title,subtitle;
  final int style,primary,secondary,look;final float intensity;
  Theme(String id,String name,String category,String description,String title,String subtitle,int style,int primary,int secondary,int look,float intensity){
   this.id=id;this.name=name;this.category=category;this.description=description;this.title=title;this.subtitle=subtitle;this.style=style;this.primary=primary;this.secondary=secondary;this.look=look;this.intensity=intensity;
  }
 }
 static final Theme[] CATALOG={
  new Theme("royal-reveal","Royal Reveal","Luxury","Gold dust, sweeping light and an elegant frame","ROYAL REVEAL","A moment worth remembering",0,0xffe5c68c,0xffad7841,8,.83f),
  new Theme("runway-editorial","Runway Editorial","Fashion","Sliding editorial panels and fashion typography","THE EDIT","Style in motion",1,0xfff5f0e5,0xffda5c57,3,.78f),
  new Theme("pearl-beauty","Pearl Beauty","Beauty","Luminous arcs and soft floating highlights","BEAUTY IN FOCUS","Glow naturally",2,0xfff4d4df,0xffd1a2e6,1,.75f),
  new Theme("city-rush","City Rush","Lifestyle","Diagonal streaks and energetic street graphics","CITY RUSH","A day in motion",3,0xff65e2ef,0xfffcba67,6,.85f),
  new Theme("horizon-stories","Horizon Stories","Travel","Panoramic title reveal and animated location marker","THE JOURNEY","A new perspective",4,0xffd5e9f6,0xffe6ac63,6,.70f),
  new Theme("signature-product","Signature Product","Brand","Product orbit graphics and a focused logo-style reveal","SIGNATURE","Discover the details",5,0xffe7c28f,0xff7acbd5,4,.72f),
  new Theme("cafe-moments","Café Moments","Hospitality","Warm doodle strokes, stamps and a casual title","CAFÉ MOMENTS","A little pause",6,0xffffd8a6,0xffbc825d,2,.80f),
  new Theme("property-reveal","Property Reveal","Real estate","Architectural line animation and premium lower thirds","THE ADDRESS","Designed for living",7,0xffe8d6b0,0xff98b2c2,1,.68f),
  new Theme("creator-pulse","Creator Pulse","Reels","Bouncing graphic rhythm and animated colour accents","CREATOR PULSE","Make it your own",8,0xfff6a4f5,0xff8be5e5,6,.95f),
  new Theme("minimal-story","Minimal Story","Storytelling","Clean floating titles and an understated progress line","A DAY IN MY LIFE","Little moments, big memories",9,0xfff8f5ec,0xffa4d4c2,7,.60f)
 };
 static Theme find(String id){if(id!=null)for(Theme t:CATALOG)if(t.id.equals(id))return t;return null;}
 private static float clamp(float x){return Math.max(0,Math.min(1,x));}
 private static float ease(float x){x=clamp(x);return x*x*(3-2*x);}
 private static float out(float x){x=clamp(x);float y=1-x;return 1-y*y*y;}
 private static int alpha(int color,float opacity){return (Math.round(clamp(opacity)*255)<<24)|(color&0xffffff);}
 private static float sin(float x){return (float)Math.sin(x);}
 private static float cos(float x){return (float)Math.cos(x);}
 private static float phase(long t,long duration){return clamp(t/(float)Math.max(1,duration));}
 private static float time(long t){return Math.max(0,t)/1000000f;}
 private static float entry(float seconds,float delay){return out((seconds-delay)/.72f);}
 private static float cycle(Theme theme){return theme.style==3||theme.style==8?4.8f:6f;}
 private static float beat(Theme theme,float seconds){return Math.max(0,seconds)%cycle(theme);}
 private static float motionZoom(Theme theme,float seconds){float p=beat(theme,seconds)/cycle(theme);float wave=.5f-.5f*cos(p*6.2831853f);float strength=theme.style==9?.035f:theme.style==3||theme.style==8?.145f:theme.style==2?.085f:.10f;return 1.025f+strength*wave;}
 private static final Typeface SERIF=Typeface.create("serif",Typeface.BOLD);
 private static final Typeface SANS=Typeface.create("sans-serif-medium",Typeface.BOLD);
 private static final Typeface LIGHT=Typeface.create("sans-serif",Typeface.NORMAL);
 private static final Typeface CONDENSED=Typeface.create("sans-serif-condensed",Typeface.BOLD);
 private static Paint paint(){return new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);}
 private static void fill(Canvas c,Paint p,int color,float l,float t,float r,float b){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRect(l,t,r,b,p);}
 private static void line(Canvas c,Paint p,int color,float w,float x1,float y1,float x2,float y2){p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(color);c.drawLine(x1,y1,x2,y2,p);p.setStyle(Paint.Style.FILL);}
 private static void circle(Canvas c,Paint p,int color,float x,float y,float radius){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawCircle(x,y,Math.max(0,radius),p);}
 private static void arc(Canvas c,Paint p,int color,float stroke,RectF rect,float start,float sweep){p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(color);c.drawArc(rect,start,sweep,false,p);p.setStyle(Paint.Style.FILL);}
 private static void outline(Canvas c,Paint p,int color,float stroke,RectF r,float radius){p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(stroke);c.drawRoundRect(r,radius,radius,p);p.setStyle(Paint.Style.FILL);}
 private static void text(Canvas c,Paint p,String s,Typeface face,int color,float size,float maxWidth,float x,float y,Paint.Align align){
  if(s==null||s.trim().isEmpty())return;
  s=s.trim().replace('\n',' ');p.setShader(null);p.setStyle(Paint.Style.FILL);p.setTypeface(face);p.setTextAlign(align);p.setColor(color);p.setTextSize(size);
  float width=p.measureText(s);if(width>maxWidth&&width>0)p.setTextSize(size*maxWidth/width);
  c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);
 }
 private static void gradient(Canvas c,Paint p,float l,float t,float r,float b,int color,boolean bottom){
  p.setStyle(Paint.Style.FILL);p.setAlpha(255);p.setShader(new LinearGradient(0,t,0,b,bottom?new int[]{0, color}:new int[]{color,0},null,Shader.TileMode.CLAMP));c.drawRect(l,t,r,b,p);p.setShader(null);
 }
 /** Full-frame transparent overlay, drawn in normalized coordinates with device-independent art proportions. */
 static void draw(Canvas canvas,int width,int height,Theme theme,String title,String subtitle,long timeUs,long durationUs){
  if(width<=0||height<=0||theme==null)return;Paint p=paint();canvas.save();
  float unit=Math.min(width,height)/1000f;float w=width/unit,h=height/unit,cx=w/2,cy=h/2,m=52;
  canvas.scale(unit,unit);
  float t=time(timeUs),beat=beat(theme,t),length=cycle(theme),u=phase(timeUs,durationUs),in=entry(beat,.02f),labelIn=entry(beat,.12f),subIn=entry(beat,.42f);
  float clipEnd=durationUs>2200000&&timeUs<=durationUs?clamp((durationUs-timeUs)/420000f):1;
  float end=Math.min(clipEnd,clamp((length-beat)/.62f));float visible=Math.min(1,in)*Math.max(.30f,end);
  // Subtle top and lower gradients ensure readable titles without covering the subject.
  gradient(canvas,p,0,0,w,h*.18f,alpha(Color.BLACK,.23f*visible),false);
  gradient(canvas,p,0,h*.59f,w,h,alpha(Color.BLACK,.53f*visible),true);
  float y=h*.79f+64*(1-labelIn),titleSize=Math.min(86,w*.095f),subSize=Math.min(36,w*.041f),max=w-2*m;
  // Short, repeated light/colour sweeps visibly introduce each chapter without replacing footage.
  float sweep=out(beat/1.05f),flash=sin(clamp(beat/1.05f)*(float)Math.PI);
  if(beat<1.05f&&flash>0){float bx=-w*.48f+w*1.9f*sweep;p.setAlpha(255);p.setShader(new LinearGradient(bx-w*.36f,0,bx+w*.36f,h,new int[]{0,alpha(theme.primary,(theme.style==9?.08f:theme.style==3||theme.style==8?.33f:.22f)*flash),0},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,p);p.setShader(null);}
  Typeface face=SANS;Paint.Align align=Paint.Align.LEFT;float tx=m;
  int titleColor=alpha(Color.WHITE,labelIn*end),subColor=alpha(theme.primary,subIn*end);
  switch(theme.style){
   case 0:{
    // Royal: corner ornaments, drifting gold motes and a narrow diagonal highlight.
    float edge=38,arm=(145+32*sin(t*.9f))*in;
    for(int i=0;i<4;i++){float x=(i%2==0)?edge:w-edge,yy=i<2?edge:h-edge;float dx=i%2==0?1:-1,dy=i<2?1:-1;line(canvas,p,alpha(theme.primary,.85f*visible),3,x,yy,x+dx*arm,yy);line(canvas,p,alpha(theme.primary,.85f*visible),3,x,yy,x,yy+dy*arm);}
    for(int i=0;i<32;i++){float seed=(i*73%101)/101f;float x=((i*149)%997)/997f*w;float yy=(h+(i*113)%1000*h/1000f-t*(18+seed*32))%h;if(yy<0)yy+=h;float fade=.24f+.48f*(.5f+.5f*sin(t*2+i));if(x<w*.23f||x>w*.77f)circle(canvas,p,alpha(theme.primary,fade*visible),x+16*sin(t+i),yy,3+seed*7);}
    float sx=-w*.35f+w*1.7f*((t*.13f)%1);p.setShader(new LinearGradient(sx-100,0,sx+100,h,new int[]{0,alpha(theme.primary,.14f*visible),0},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,p);p.setShader(null);
    face=SERIF;align=Paint.Align.CENTER;tx=cx;line(canvas,p,alpha(theme.primary,.9f*labelIn),2,cx-150*labelIn,y+25,cx+150*labelIn,y+25);break;
   }
   case 1:{
    // Editorial: cream/slate panel motions, vertical masthead accents, red micro-rule.
    float panel=115*in;fill(canvas,p,alpha(Color.BLACK,.72f*visible),0,0,panel,h);fill(canvas,p,alpha(theme.primary,.92f*visible),panel-9,h*.12f,panel+2,h*.58f);
    float k=entry(beat,.28f);fill(canvas,p,alpha(theme.secondary,.9f*k),m,h*.70f,m+max*.36f*k,h*.70f+9);
    canvas.save();canvas.translate(45,h*.57f);canvas.rotate(-90);text(canvas,p,"EDITORIAL",CONDENSED,alpha(theme.primary,.76f*visible),25,h*.35f,0,0,Paint.Align.LEFT);canvas.restore();
    outline(canvas,p,alpha(theme.primary,.45f*visible),2,new RectF(panel+18,48,w-37,h*.66f),0);
    tx=m+panel*.65f;max=w-tx-m;face=CONDENSED;titleSize=Math.min(82,max*.135f);break;
   }
   case 2:{
    // Pearl beauty: luminous flowing arcs, pearlescent floating particles and a moving soft light reveal.
    for(int i=0;i<6;i++){float r=135+i*35;float x=(i%2==0?w*.045f:w*.955f)+42*sin(t*.9f+i);float yy=h*(.12f+.12f*i)+45*cos(t*.76f+i);
     arc(canvas,p,alpha(i%2==0?theme.primary:theme.secondary,.54f*visible),5.5f,new RectF(x-r,yy-r,x+r,yy+r),t*36+i*50,146);
     arc(canvas,p,alpha(Color.WHITE,.28f*visible),2,new RectF(x-r-12,yy-r-12,x+r+12,yy+r+12),t*36+i*50+18,118);
    }
    for(int i=0;i<25;i++){float seed=(i*47%101)/101f;float x=(i%2==0?w*.035f:w*.965f)+(i%2==0?1:-1)*w*.15f*seed;float yy=(h+((i*113)%1000)/1000f*h-t*(29+seed*49))%h;if(yy<0)yy+=h;float glow=(.40f+.46f*(.5f+.5f*sin(t*2.6f+i)))*visible;
     circle(canvas,p,alpha(theme.secondary,.18f*glow),x+14*sin(t*1.1f+i),yy,10+seed*17);circle(canvas,p,alpha(theme.primary,glow),x+14*sin(t*1.1f+i),yy,3+seed*8);
    }
    float r=w*.42f,lightX=w*(.15f+.70f*ease(beat/length)),lightY=h*.18f;p.setAlpha(255);p.setShader(new RadialGradient(lightX,lightY,r,new int[]{alpha(theme.primary,.27f*visible),alpha(theme.secondary,.13f*visible),0},null,Shader.TileMode.CLAMP));canvas.drawCircle(lightX,lightY,r,p);p.setShader(null);
    face=SERIF;align=Paint.Align.CENTER;tx=cx;y=h*.78f+58*(1-labelIn);float lineWidth=180*labelIn;line(canvas,p,alpha(theme.primary,.9f*labelIn*end),4,cx-lineWidth,y+26,cx+lineWidth,y+26);
    for(int i=0;i<3;i++)circle(canvas,p,alpha(theme.primary,.85f*labelIn*end),cx+(i-1)*22,y-105,4+2*sin(t*3+i));break;
   }
   case 3:{
    // City: animated diagonal accent lanes, high-energy edge flashes.
    for(int i=0;i<9;i++){float q=((t*.22f+i*.18f)%1);float x=-w*.3f+q*w*1.6f;float yy=i%2==0?h*.12f:h*.63f;line(canvas,p,alpha(i%2==0?theme.primary:theme.secondary,.38f*visible),6+i%3,x,yy,x+160,yy-118);}
    Path path=new Path();path.moveTo(0,h*.71f);path.lineTo(w*.82f*in,h*.65f);path.lineTo(w*.68f*in,h*.70f);path.lineTo(0,h*.76f);path.close();p.setStyle(Paint.Style.FILL);p.setColor(alpha(theme.primary,.63f*visible));canvas.drawPath(path,p);
    fill(canvas,p,alpha(theme.secondary,.82f*labelIn),m,y+22,m+140*labelIn,y+29);face=CONDENSED;titleSize=Math.min(78,w*.09f);break;
   }
   case 4:{
    // Travel: horizon sweep, map marker, subtle moving route dots.
    float wy=h*.66f;line(canvas,p,alpha(theme.primary,.70f*visible),2,m,wy,m+max*in,wy);
    float markerX=w*.83f,markerY=h*.25f;circle(canvas,p,alpha(theme.secondary,.86f*visible),markerX,markerY,9);arc(canvas,p,alpha(theme.primary,.72f*visible),2,new RectF(markerX-24,markerY-24,markerX+24,markerY+24),t*35,260);
    for(int i=0;i<6;i++){float d=(i/5f),xx=m+max*d,yy=wy-17*sin(d*3.14f);circle(canvas,p,alpha(theme.primary,.58f*visible),xx,yy,2.6f+2*clamp(sin(t*2-i)));}
    text(canvas,p,"ON LOCATION",LIGHT,alpha(theme.primary,.8f*visible),22,max,m,h*.11f,Paint.Align.LEFT);face=SANS;break;
   }
   case 5:{
    // Product: orbit marks and rotating illuminated detail ring at the lower right.
    float rr=Math.min(w,h)*.19f,xx=w*.79f,yy=h*.52f;
    for(int i=0;i<3;i++){float r=rr+i*15;arc(canvas,p,alpha(i==1?theme.secondary:theme.primary,.30f*visible),2,new RectF(xx-r,yy-r,xx+r,yy+r),t*24+i*72,90+i*20);}
    for(int i=0;i<4;i++){float angle=t*.6f+i*(float)Math.PI/2;circle(canvas,p,alpha(theme.primary,.66f*visible),xx+(rr+30)*cos(angle),yy+(rr+30)*sin(angle),3);}
    line(canvas,p,alpha(theme.primary,.82f*in),3,m,h*.70f,m+max*.68f*in,h*.70f);face=SERIF;break;
   }
   case 6:{
    // Café: warm line art, steam strokes and a label-like capsule.
    float xx=w*.86f,yy=h*.20f;for(int i=0;i<3;i++){Path steam=new Path();float x=xx+i*12-12;steam.moveTo(x,yy+32);steam.cubicTo(x-18,yy+8,x+18,yy-8,x+5*sin(t*2+i),yy-30);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(alpha(theme.primary,.60f*visible));p.setStrokeWidth(3);canvas.drawPath(steam,p);p.setStyle(Paint.Style.FILL);}
    outline(canvas,p,alpha(theme.primary,.67f*visible),3,new RectF(m,h*.67f,m+Math.min(max,320)*in,h*.67f+54),26);
    text(canvas,p,"SLOW MOMENTS",LIGHT,alpha(theme.primary,.9f*labelIn),20,290,m+24,h*.67f+35,Paint.Align.LEFT);
    for(int i=0;i<8;i++){float x=m+i*34;circle(canvas,p,alpha(theme.secondary,.43f*visible),x,h*.13f+10*sin(i+t*.9f),2.4f);}
    y+=32;face=SERIF;break;
   }
   case 7:{
    // Property: architectural corner lines with a measured, refined lower third.
    float border=35,top=h*.09f,bottom=h*.67f;line(canvas,p,alpha(theme.primary,.75f*visible),2,border,top,border+max*.50f*in,top);line(canvas,p,alpha(theme.primary,.55f*visible),2,border,top,border,top+(bottom-top)*in);
    line(canvas,p,alpha(theme.secondary,.6f*visible),2,w-border,bottom,w-border-max*.38f*in,bottom);line(canvas,p,alpha(theme.secondary,.65f*visible),2,w-border,bottom,w-border,bottom-(bottom-top)*in);
    float boxW=max*labelIn;fill(canvas,p,alpha(0xff11171c,.83f*visible),m,y-80,m+boxW,y+56);fill(canvas,p,alpha(theme.primary,.88f*visible),m,y-80,m+6,y+56);tx=m+22;max=max-30;face=SANS;titleSize=Math.min(66,w*.076f);break;
   }
   case 8:{
    // Creator: kinetic colour capsules and alternating edge pulses.
    float pulse=.65f+.35f*sin(t*6);for(int i=0;i<7;i++){float yy=h*.14f+i*34;float ww=(58+34*sin(t*4+i))*in;p.setColor(alpha(i%2==0?theme.primary:theme.secondary,.60f*visible));p.setStyle(Paint.Style.FILL);canvas.drawRoundRect(new RectF(w-m-ww,yy,w-m,yy+10),5,5,p);}
    for(int i=0;i<11;i++){float x=m+i*24;float bar=(10+28*Math.abs(sin(t*4+i*.61f)))*labelIn;line(canvas,p,alpha(i%2==0?theme.primary:theme.secondary,.85f*visible),4,x,h*.69f,x,h*.69f-bar);}
    float left=m-5*in;p.setColor(alpha(theme.primary,.20f*pulse*visible));canvas.drawRoundRect(new RectF(left,y-78,m+max*.90f*labelIn,y+18),24,24,p);
    face=CONDENSED;titleSize=Math.min(81,w*.09f);break;
   }
   default:{
    // Minimal: a thin timeline progress bar and quiet, centered title.
    float left=m,right=w-m;line(canvas,p,alpha(theme.primary,.26f*visible),2,left,h*.10f,right,h*.10f);line(canvas,p,alpha(theme.secondary,.95f*visible),4,left,h*.10f,left+(right-left)*u,h*.10f);circle(canvas,p,alpha(theme.secondary,.94f*visible),left+(right-left)*u,h*.10f,4);
    float len=84*in;line(canvas,p,alpha(theme.primary,.72f*visible),2,cx-len,y-85,cx+len,y-85);face=LIGHT;align=Paint.Align.CENTER;tx=cx;titleSize=Math.min(61,w*.075f);break;
   }
  }
  text(canvas,p,title,face,titleColor,titleSize,max,tx,y,align);
  text(canvas,p,subtitle,LIGHT,subColor,subSize,max,tx,y+55+(1-subIn)*18,align);
  canvas.restore();
 }
 private static final class AnimatedOverlay extends BitmapOverlay {
  private final Theme theme;private final String title,subtitle;private final long durationUs;
  private Bitmap bitmap;private Canvas canvas;private int width=432,height=768;private float sx=1,sy=1;
  AnimatedOverlay(Theme theme,String title,String subtitle,long durationUs){this.theme=theme;this.title=title;this.subtitle=subtitle;this.durationUs=Math.max(1,durationUs);}
  @Override public void configure(Size size){
   int vw=Math.max(1,size.getWidth()),vh=Math.max(1,size.getHeight());float scale=Math.min(1,960f/Math.max(vw,vh));int nw=Math.max(1,Math.round(vw*scale)),nh=Math.max(1,Math.round(vh*scale));sx=vw/(float)nw;sy=vh/(float)nh;
   if(bitmap==null||width!=nw||height!=nh){if(bitmap!=null)bitmap.recycle();width=nw;height=nh;bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);canvas=new Canvas(bitmap);}
  }
  @Override public Bitmap getBitmap(long presentationTimeUs){
   if(bitmap==null){bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);canvas=new Canvas(bitmap);}
   bitmap.eraseColor(Color.TRANSPARENT);draw(canvas,width,height,theme,title,subtitle,Math.max(0,presentationTimeUs),durationUs);return bitmap;
  }
  @Override public androidx.media3.effect.StaticOverlaySettings getOverlaySettings(long timeUs){return new StaticOverlaySettings.Builder().setScale(sx,sy).build();}
  @Override public void release()throws VideoFrameProcessingException{try{super.release();}finally{if(bitmap!=null){bitmap.recycle();bitmap=null;canvas=null;}}}
 }
 static List<Effect> effects(Theme theme,String title,String subtitle,long durationUs){
  ArrayList<Effect> list=new ArrayList<>();if(theme==null)return list;
  final long length=Math.max(1,durationUs);
  // Animated zoom/pan always keeps the frame covered (no offscreen transparent edges).
  list.add((MatrixTransformation)stamp->{
   float t=time(stamp),zoom=motionZoom(theme,t);
   float pan=(zoom-1)*.43f;Matrix matrix=new Matrix();matrix.setScale(zoom,zoom);matrix.postTranslate(pan*sin(t*.55f+theme.style),pan*.75f*cos(t*.45f+theme.style));return matrix;
  });
  list.add(new OverlayEffect(Collections.singletonList(new AnimatedOverlay(theme,title,subtitle,length))));return list;
 }
 // The ten original sample photographs are packaged locally as a 5-column, 2-row atlas.
 private static Bitmap demoAtlas;
 private static synchronized Bitmap demoAtlas(Context context){
  if(demoAtlas!=null&&!demoAtlas.isRecycled())return demoAtlas;
  try(java.io.InputStream stream=context.getAssets().open("smart_template_demos.jpg")){demoAtlas=BitmapFactory.decodeStream(stream);}
  catch(Exception error){android.util.Log.w("ProLensTemplates","Demo photography not available",error);}
  return demoAtlas;
 }
 /** Real portrait sample photography with actual time-based template graphics. No network or upload. */
 static final class Preview extends View {
  private Theme theme;private final boolean animate;private Bitmap source,atlas;private boolean reelAspect;private long start=SystemClock.uptimeMillis();
  private final Paint p=paint();private final Rect crop=new Rect();private final Rect visibleRect=new Rect();
  Preview(Context context,Theme theme,boolean animate){super(context);this.theme=theme;this.animate=animate;atlas=demoAtlas(context);setContentDescription(theme==null?"Template preview":theme.name+" motion preview");}
  void setTheme(Theme value){theme=value;start=SystemClock.uptimeMillis();setContentDescription(value.name+" motion preview");invalidate();}
  void setSource(Bitmap b){source=b;invalidate();}
  void setReelAspect(boolean enabled){reelAspect=enabled;requestLayout();invalidate();}
  @Override protected void onMeasure(int wSpec,int hSpec){
   if(!reelAspect){super.onMeasure(wSpec,hSpec);return;}
   int width=MeasureSpec.getMode(wSpec)==MeasureSpec.UNSPECIFIED?Math.round(144*getResources().getDisplayMetrics().density):MeasureSpec.getSize(wSpec);
   int portraitHeight=Math.round(width*16f/9f);
   setMeasuredDimension(resolveSize(width,wSpec),resolveSize(portraitHeight,hSpec));
  }
  private void photo(Canvas c,int w,int h,long t){
   Bitmap bitmap=source!=null&&!source.isRecycled()?source:atlas;
   if(bitmap==null||bitmap.isRecycled()){
    p.setShader(new LinearGradient(0,0,w,h,new int[]{0xff101114,alpha(theme.secondary,.7f),0xff171b22},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);return;
   }
   if(bitmap==source){crop.set(0,0,bitmap.getWidth(),bitmap.getHeight());}
   else{
    int index=Math.max(0,Math.min(9,theme.style)),col=index%5,row=index/5,bw=bitmap.getWidth(),bh=bitmap.getHeight();
    // Stay inside the cell boundaries, avoiding even a one-pixel seam from a neighbouring image.
    crop.set(Math.round(col*bw/5f)+2,Math.round(row*bh/2f)+2,Math.round((col+1)*bw/5f)-2,Math.round((row+1)*bh/2f)-2);
   }
   float sec=time(t),zoom=motionZoom(theme,sec);
   float scale=Math.max(w/(float)crop.width(),h/(float)crop.height())*zoom,sw=crop.width()*scale,sh=crop.height()*scale;
   float dx=(sw-w)*.25f*sin(sec*.55f+theme.style),dy=(sh-h)*.25f*cos(sec*.45f+theme.style);
   p.setShader(null);p.setAlpha(255);p.setColor(Color.WHITE);
   c.drawBitmap(bitmap,crop,new RectF((w-sw)/2+dx,(h-sh)/2+dy,(w+sw)/2+dx,(h+sh)/2+dy),p);
  }
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);if(theme==null)return;int vw=getWidth(),vh=getHeight();if(vw<=0||vh<=0)return;
   int w=vw,h=vh;
   if(reelAspect){w=Math.min(vw,Math.round(vh*9f/16f));h=Math.min(vh,Math.round(w*16f/9f));}
   if(w<=0||h<=0)return;
   // Never stretch a portrait template into a square. Letterbox the preview only when its host is constrained.
   c.save();c.translate((vw-w)/2f,(vh-h)/2f);c.clipRect(0,0,w,h);
   long t=animate?((SystemClock.uptimeMillis()-start)%6000)*1000:1750000;
   photo(c,w,h,t);SmartTemplates.draw(c,w,h,theme,theme.title,theme.subtitle,t,6000000);c.restore();
   // Animate just the visible cards. Off-screen items do not consume a continuous draw loop.
   if(animate&&isShown()&&hasWindowFocus()&&getLocalVisibleRect(visibleRect))postInvalidateDelayed(50);
  }
  @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&animate)invalidate();}
 }
 private SmartTemplates(){}
}
