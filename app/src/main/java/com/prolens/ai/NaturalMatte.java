package com.prolens.ai;

import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import java.nio.ByteBuffer;

/** Shared local soft matte: bilinear confidence, edge-aware refinement and fringe decontamination. */
final class NaturalMatte {
 private NaturalMatte(){}
 static Bitmap extract(Bitmap source,SegmentationMask mask){
  int mw=mask.getWidth(),mh=mask.getHeight();
  if(mw<1||mh<1||(long)mw*mh>4000000)throw new IllegalArgumentException("Invalid person mask");
  float[] confidence=new float[mw*mh];ByteBuffer buffer=mask.getBuffer();buffer.rewind();int people=0;
  for(int i=0;i<confidence.length;i++){float v=buffer.getFloat();confidence[i]=Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;if(confidence[i]>.55f)people++;}
  if(people<confidence.length*.015f||people>confidence.length*.985f)throw new IllegalArgumentException("No useful person mask");
  return refine(source,confidence,mw,mh);
 }
 static Bitmap refine(Bitmap source,float[] confidence,int mw,int mh){
  int w=source.getWidth(),h=source.getHeight();if(w<1||h<1||(long)w*h>4000000||confidence.length!=mw*mh)throw new IllegalArgumentException("Unsupported matte size");
  int[] pixels=new int[w*h];byte[] matte=new byte[w*h];source.getPixels(pixels,0,w,0,0,w,h);
  for(int y=0;y<h;y++){
   float py=y*(mh-1f)/Math.max(1,h-1);int y0=(int)py,y1=Math.min(mh-1,y0+1);float fy=py-y0;
   for(int x=0;x<w;x++){
    float px=x*(mw-1f)/Math.max(1,w-1);int x0=(int)px,x1=Math.min(mw-1,x0+1);float fx=px-x0;
    float q=(confidence[y0*mw+x0]*(1-fx)+confidence[y0*mw+x1]*fx)*(1-fy)+(confidence[y1*mw+x0]*(1-fx)+confidence[y1*mw+x1]*fx)*fy;
    // Retain intermediate confidence along hair and translucent-looking boundaries.
    float a=unit((q-.10f)/.80f);a=a*a*(3-2*a);matte[y*w+x]=(byte)Math.round(a*255);
   }
  }
  Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);result.setHasAlpha(true);
  try{
   int[] row=new int[w];int step=Math.max(1,Math.min(4,Math.round(Math.max(w,h)/750f)));
   int[] dx={-1,1,0,0,-1,1,-1,1},dy={0,0,-1,1,-1,-1,1,1};
   for(int y=0;y<h;y++){
    for(int x=0;x<w;x++){
     int i=y*w+x,p=pixels[i],a=matte[i]&255;
     if(a<=2){row[x]=0;continue;}if(a>=253){row[x]=p;continue;}
     // Feather only uncertain edge pixels, using local colour similarity to retain real boundaries.
     float sum=a*3f,weights=3;
     for(int k=0;k<4;k++){int xx=x+dx[k]*step,yy=y+dy[k]*step;if(xx<0||xx>=w||yy<0||yy>=h)continue;int j=yy*w+xx;float d=distance(p,pixels[j]);float v=1f/(1f+d/16f);sum+=(matte[j]&255)*v;weights+=v;}
     float opacity=unit((a*.72f+(sum/weights)*.28f)/255f);
     int best=-1;float bestCost=Float.MAX_VALUE;
     // Border pixels often contain colour from the old scene. Find nearby high-confidence foreground.
     // Do not recolour the opaque interior, and do not sample another background pixel.
     for(int s=1;s<=4;s*=2){
      int radius=s*step;
      for(int k=0;k<8;k++){int xx=x+dx[k]*radius,yy=y+dy[k]*radius;if(xx<0||xx>=w||yy<0||yy>=h)continue;int j=yy*w+xx;if((matte[j]&255)<238||Color.alpha(pixels[j])<238)continue;
       float cost=distance(p,pixels[j])+radius*4f;if(cost<bestCost){bestCost=cost;best=j;}
      }
      if(best>=0&&s>=2)break;
     }
     int r=Color.red(p),g=Color.green(p),b=Color.blue(p);
     if(best>=0){int n=pixels[best];float mix=.68f*(1-opacity);r=lerp(r,Color.red(n),mix);g=lerp(g,Color.green(n),mix);b=lerp(b,Color.blue(n),mix);}
     row[x]=Color.argb(Math.round(opacity*Color.alpha(p)),r,g,b);
    }
    result.setPixels(row,0,w,0,y,w,1);
   }
   return result;
  }catch(RuntimeException|OutOfMemoryError e){result.recycle();throw e;}
 }
 private static float unit(float x){return Math.max(0f,Math.min(1f,x));}
 private static float distance(int a,int b){return (Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))+Math.abs(Color.blue(a)-Color.blue(b)))/3f;}
 private static int lerp(int a,int b,float q){return Math.max(0,Math.min(255,Math.round(a+(b-a)*q)));}
}
