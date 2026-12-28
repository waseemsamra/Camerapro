package com.prolens.ai;
import android.graphics.*;
final class LiveLooks{
 static final int RUNWAY_GLOW=24;
 static final String[] NAMES={"Original","Natural","Editorial","Cinema","Warm","Cool","Mono","Vivid","Soft Highlight","Nature HD","HDR Glow","Rose Glow","Golden Café","Clean Portrait","Soft Matte","Luxury Noir","Desert Gold","Ocean Blue","Film Fade","Food Pop","Night City","Wedding Pearl","Vintage","Pastel",RunwayGlow.NAME};
 static final String[] CATEGORY={"All","Natural","Fashion","Cinema","Natural","Fashion","Cinema","Travel","Beauty","Travel","Natural","Beauty","Lifestyle","Beauty","Fashion","Fashion","Travel","Travel","Cinema","Lifestyle","Cinema","Beauty","Cinema","Lifestyle","Beauty"};
 // Saturation, contrast, red/green/blue offsets and brightness. Same matrix for preview and saved copy.
 static final float[][] PARAMS={
 {1,1,0,0,0,0},{1.02f,1.025f,1,0,0,0},{.9f,1.10f,2,0,-1,0},{.8f,1.11f,2,-1,3,0},{1.02f,1.015f,6,1,-5,0},{.92f,1.045f,-3,0,5,0},{0,1.10f,0,0,0,0},{1.17f,1.05f,0,0,0,0},
 {.94f,.94f,2,0,1,6},{1.12f,1.04f,-1,1,2,1},{1.07f,1.12f,0,0,0,3},{.96f,.98f,5,0,3,3},{1.05f,1.03f,6,2,-4,1},{.98f,.99f,1,0,0,4},{.83f,.9f,2,1,1,4},{.74f,1.21f,1,0,-1,-3},{1.08f,1.06f,7,2,-6,0},{1.13f,1.06f,-4,1,6,0},{.76f,.90f,3,1,-2,5},{1.2f,1.04f,3,1,-2,1},{.88f,1.11f,-2,0,6,-2},{.85f,.96f,2,1,2,5},{.73f,1.03f,6,2,-5,1},{.83f,.91f,4,1,4,7},RunwayGlow.colorRecipe()
 };
 static ColorMatrixColorFilter filter(int n){return filter(n,1f);}
 static ColorMatrixColorFilter filter(int n,float intensity){
  n=Math.max(0,Math.min(NAMES.length-1,n));float[] p=PARAMS[n];float a=Math.max(0,Math.min(1,intensity));float sat=1+(p[0]-1)*a,k=1+(p[1]-1)*a,off=128*(1-k)+p[5]*a;
  ColorMatrix m=new ColorMatrix();m.setSaturation(sat);m.postConcat(new ColorMatrix(new float[]{k,0,0,0,off+p[2]*a,0,k,0,0,off+p[3]*a,0,0,k,0,off+p[4]*a,0,0,0,1,0}));return new ColorMatrixColorFilter(m);
 }
 static Bitmap apply(Bitmap a,int n){return apply(a,n,1f);}
 static Bitmap apply(Bitmap a,int n,float intensity){Bitmap b=Bitmap.createBitmap(a.getWidth(),a.getHeight(),Bitmap.Config.ARGB_8888);Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);p.setColorFilter(filter(n,intensity));new Canvas(b).drawBitmap(a,0,0,p);return b;}
}
