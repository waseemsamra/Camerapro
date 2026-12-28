package com.prolens.ai;

import android.graphics.Bitmap;

/** Original editorial beauty recipe. A local, non-generative finish, not a face swap. */
final class RunwayGlow {
 static final String NAME="Runway Glow";
 private RunwayGlow(){}
 static int[] beautyPreset(){return new int[]{82,60,24,48,70,1};}
 static float[] colorRecipe(){return new float[]{.91f,1.06f,3,1,-2,2};}
 static float[] videoRecipe(){return new float[]{1.025f,1.008f,.985f,-9,.012f,.06f};}

 /** Face retouch is applied to a captured or imported photograph, then the color finish.
  * A missing or unreliable face mask leaves the photograph's face untouched. */
 static Bitmap renderPhoto(Bitmap source,float intensity){
  float strength=Float.isFinite(intensity)?Math.max(0,Math.min(1,intensity)):0;
  Bitmap portrait=null;
  try{
   if(strength>0 && Math.max(source.getWidth(),source.getHeight())>=240){
    try{
     PortraitBeauty.Geometry face=PortraitBeauty.detect(source);
     if(face!=null){
      int[] p=beautyPreset();
      portrait=PortraitBeauty.render(source,face,Math.round(p[0]*strength),Math.round(p[1]*strength),
       Math.round(p[2]*strength),Math.round(p[3]*strength),Math.round(p[4]*strength),p[5]);
     }
    }catch(Exception e){
     // A photo without a detectable face still gets the original color finish.
     android.util.Log.w("ProLensRunway","Face retouch unavailable; using color finish",e);
    }
   }
   return LiveLooks.apply(portrait==null?source:portrait,LiveLooks.RUNWAY_GLOW,strength);
  }finally{if(portrait!=null&&portrait!=source)portrait.recycle();}
 }
}
