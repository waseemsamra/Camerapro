package com.prolens.ai;

import android.graphics.*;

/** Precompute four true software blur levels for instant, export-consistent background-only depth. */
final class BackgroundDepth {
 private BackgroundDepth(){}
 static Bitmap[] prepare(Bitmap backdrop){
  if(backdrop==null)return null;
  Bitmap[] levels=new Bitmap[4];Bitmap scaled=null;
  try{
   float scale=Math.min(1f,720f/Math.max(backdrop.getWidth(),backdrop.getHeight()));
   scaled=Bitmap.createScaledBitmap(backdrop,Math.max(1,Math.round(backdrop.getWidth()*scale)),Math.max(1,Math.round(backdrop.getHeight()*scale)),true);
   int w=scaled.getWidth(),h=scaled.getHeight();int[] source=new int[w*h],a=new int[w*h],b=new int[w*h];scaled.getPixels(source,0,w,0,0,w,h);
   float unit=Math.max(.3f,Math.max(w,h)/720f);
   int[] radii={3,8,16,28};
   for(int i=0;i<levels.length;i++){System.arraycopy(source,0,a,0,source.length);int radius=Math.max(1,Math.round(radii[i]*unit));
    // Three box passes approximate a smooth Gaussian depth-of-field blur.
    for(int pass=0;pass<3;pass++){box(a,b,w,h,radius,true);box(b,a,w,h,radius,false);}
    levels[i]=Bitmap.createBitmap(a,w,h,Bitmap.Config.ARGB_8888);
   }
   return levels;
  }catch(RuntimeException|OutOfMemoryError e){recycle(levels);return null;}finally{if(scaled!=null&&scaled!=backdrop)scaled.recycle();}
 }
 private static void box(int[] input,int[] output,int w,int h,int radius,boolean horizontal){
  int lines=horizontal?h:w,size=horizontal?w:h,diameter=2*radius+1;
  for(int line=0;line<lines;line++){
   int ar=0,ag=0,ab=0,aa=0;for(int k=-radius;k<=radius;k++){int p=input[index(line,Math.max(0,Math.min(size-1,k)),w,horizontal)];aa+=Color.alpha(p);ar+=Color.red(p);ag+=Color.green(p);ab+=Color.blue(p);}
   for(int j=0;j<size;j++){output[index(line,j,w,horizontal)]=Color.argb(aa/diameter,ar/diameter,ag/diameter,ab/diameter);
    int drop=input[index(line,Math.max(0,j-radius),w,horizontal)],add=input[index(line,Math.min(size-1,j+radius+1),w,horizontal)];
    aa+=Color.alpha(add)-Color.alpha(drop);ar+=Color.red(add)-Color.red(drop);ag+=Color.green(add)-Color.green(drop);ab+=Color.blue(add)-Color.blue(drop);
   }
  }
 }
 private static int index(int line,int pos,int w,boolean h){return h?line*w+pos:pos*w+line;}
 /** Person/text are rendered after this background-only operation. */
 static void draw(Canvas canvas,Bitmap original,Bitmap[] levels,int strength,RectF rect){
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  if(levels==null||levels.length!=4||strength<=0){PhotoDesignCanvas.drawCover(canvas,original,rect,p);return;}
  float scaled=Math.min(100,Math.max(0,strength))/25f;int lower=(int)Math.floor(scaled),upper=Math.min(4,lower+1);float q=scaled-lower;
  Bitmap low=lower==0?original:levels[lower-1],high=upper==0?original:levels[upper-1];
  if(low==null||high==null){PhotoDesignCanvas.drawCover(canvas,original,rect,p);return;}
  PhotoDesignCanvas.drawCover(canvas,low,rect,p);
  if(q>.001f&&upper!=lower){p.setAlpha(Math.round(q*255));PhotoDesignCanvas.drawCover(canvas,high,rect,p);}
 }
 static void recycle(Bitmap[] levels){if(levels==null)return;for(Bitmap b:levels)if(b!=null&&!b.isRecycled())b.recycle();}
}
