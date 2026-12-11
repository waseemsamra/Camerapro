package com.prolens.ai;
import android.graphics.*;
final class LiveLooks{
 static final String[] NAMES={"Original","Natural","Editorial","Cinema","Warm","Cool","Mono","Vivid"};
 static ColorMatrixColorFilter filter(int n){
  float[] sat={1,1.02f,.9f,.8f,1.02f,.92f,0,1.17f},con={1,1.025f,1.10f,1.11f,1.015f,1.045f,1.10f,1.05f};
  float[] red={0,1,2,2,6,-3,0,0},green={0,0,0,-1,1,0,0,0},blue={0,0,-1,3,-5,5,0,0};n=Math.max(0,Math.min(NAMES.length-1,n));
  ColorMatrix m=new ColorMatrix();m.setSaturation(sat[n]);float k=con[n],off=128*(1-k);
  m.postConcat(new ColorMatrix(new float[]{k,0,0,0,off+red[n],0,k,0,0,off+green[n],0,0,k,0,off+blue[n],0,0,0,1,0}));
  return new ColorMatrixColorFilter(m);
 }
 static Bitmap apply(Bitmap a,int n){Bitmap b=Bitmap.createBitmap(a.getWidth(),a.getHeight(),Bitmap.Config.ARGB_8888);Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);p.setColorFilter(filter(n));new Canvas(b).drawBitmap(a,0,0,p);return b;}
}
