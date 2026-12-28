package com.prolens.ai;

import android.graphics.*;

/** Conservative, adjustable photographic scene matching. The exact same draw path is used for export. */
final class SceneBlend {
 private SceneBlend(){}
 static final class Profile {
  final float gain,warmth,tint,baseY,baseCenter,baseWidth,subjectHeight;final boolean groundVisible;
  Profile(float g,float w,float t,float y,float c,float bw,float h,boolean ground){gain=g;warmth=w;tint=t;baseY=y;baseCenter=c;baseWidth=bw;subjectHeight=h;groundVisible=ground;}
 }
 private static final class Sample {
  float y,r,g,b;int n;float nr,ng,nb;int neutral;
  void add(int p){if(Color.alpha(p)<220)return;int R=Color.red(p),G=Color.green(p),B=Color.blue(p),hi=Math.max(R,Math.max(G,B)),lo=Math.min(R,Math.min(G,B));float l=.2126f*R+.7152f*G+.0722f*B;if(l<20||l>242)return;
   y+=l;r+=R;g+=G;b+=B;n++;if(hi-lo<Math.max(18,hi*.26f)){nr+=R;ng+=G;nb+=B;neutral++;}
  }
  float light(){return n==0?128:y/n;}
  float temperature(){return neutral>=Math.max(8,n/15)?(nr-nb)/neutral:0;}
  float green(){return neutral>=Math.max(8,n/15)?(ng-(nr+nb)/2f)/neutral:0;}
 }
 static Profile estimate(Bitmap subject,Bitmap background){
  if(subject==null||background==null)return null;
  Bitmap small=Bitmap.createScaledBitmap(subject,100,100,true),scene=Bitmap.createScaledBitmap(background,100,100,true);
  try{
   int[] fg=new int[10000],bg=new int[10000];small.getPixels(fg,0,100,0,0,100,100);scene.getPixels(bg,0,100,0,0,100,100);
   Sample a=new Sample(),b=new Sample();int minX=100,minY=100,maxX=-1,maxY=-1;
   for(int y=0;y<100;y++)for(int x=0;x<100;x++){int p=fg[y*100+x];a.add(p);if(Color.alpha(p)>135){minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);}
    // Environment light sampled from the centre and surrounding area rather than an extreme edge.
    if(x>=16&&x<84&&y>=8&&y<92)b.add(bg[y*100+x]);
   }
   if(maxX<0)return null;
   int footL=100,footR=-1,footStart=Math.max(minY,maxY-Math.max(3,(maxY-minY)/12));
   for(int y=footStart;y<=maxY;y++)for(int x=minX;x<=maxX;x++)if(Color.alpha(fg[y*100+x])>150){footL=Math.min(footL,x);footR=Math.max(footR,x);}
   float bodyWidth=(maxX-minX+1)/100f,bodyHeight=(maxY-minY+1)/100f,footWidth=Math.max(1,footR-footL+1)/100f;
   boolean ground=maxY<96&&bodyHeight>=.36f&&footR>=footL&&footWidth<bodyWidth*.88f;
   float baseCenter=footR>=footL?(footL+footR+1)/200f:(minX+maxX+1)/200f;
   float gain=clamp(1f+(b.light()-a.light())/255f*.36f,.79f,1.18f);
   float warmth=clamp((b.temperature()-a.temperature())/380f,-.075f,.075f),tint=clamp((b.green()-a.green())/500f,-.035f,.035f);
   return new Profile(gain,warmth,tint,(maxY+1)/100f,baseCenter,Math.max(bodyWidth*.30f,footWidth*1.22f),bodyHeight,ground);
  }finally{if(small!=subject)small.recycle();if(scene!=background)scene.recycle();}
 }
 static void drawSubject(Canvas canvas,Bitmap subject,RectF placement,Profile profile,float light,float shadow){
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  float t=clamp(light,0,1);
  if(profile!=null){
   // Draw a low-opacity contact shadow only for a complete silhouette with visible ground.
   // Cropped portraits must not acquire a floating ellipse on their clothing or face.
   if(profile.groundVisible&&shadow>0){
    float cx=placement.left+placement.width()*profile.baseCenter;
    float cy=placement.top+placement.height()*profile.baseY;
    float rx=Math.max(1,placement.width()*profile.baseWidth*.56f);
    float ry=Math.max(1,placement.height()*Math.min(.026f,profile.subjectHeight*.045f));
    Paint ground=new Paint(Paint.ANTI_ALIAS_FLAG);
    int core=Color.argb(Math.round(96*clamp(shadow,0,1)),0,0,0);
    ground.setShader(new RadialGradient(0,0,1f,new int[]{core,Color.argb(Math.round(Color.alpha(core)*.40f),0,0,0),Color.TRANSPARENT},new float[]{0,.53f,1},Shader.TileMode.CLAMP));
    canvas.save();canvas.translate(cx,cy);canvas.scale(rx,ry);canvas.drawCircle(0,0,1,ground);canvas.restore();
   }
   if(t>0){float gain=1+(profile.gain-1)*t,warm=profile.warmth*t,tint=profile.tint*t;
    ColorMatrix m=new ColorMatrix(new float[]{gain*(1+warm),0,0,0,0,0,gain*(1+tint),0,0,0,0,0,gain*(1-warm),0,0,0,0,0,1,0});
    paint.setColorFilter(new ColorMatrixColorFilter(m));
   }
  }
  canvas.drawBitmap(subject,null,placement,paint);
 }
 private static float clamp(float v,float min,float max){return Math.max(min,Math.min(max,v));}
}
