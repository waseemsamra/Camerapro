package com.prolens.ai;
import android.graphics.Bitmap;
import android.graphics.Color;
final class ClarityProcessor{
 // Conservative shadow-floor correction for diffuse veiling glare. Not optical deconvolution.
 static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
 static int percentile(int[] h,int count,double p){int n=0,goal=Math.max(1,(int)Math.ceil(count*p));for(int i=0;i<h.length;i++){n+=h[i];if(n>=goal)return i;}return 255;}
 static boolean applyInPlace(Bitmap image,boolean manual){
  if(image==null||!image.isMutable())return false;
  int w=image.getWidth(),h=image.getHeight(),step=Math.max(1,Math.max(w,h)/256),n=0;int[] hist=new int[256];
  for(int y=0;y<h;y+=step)for(int x=0;x<w;x+=step){hist[PhotoStudio.clamp(PhotoStudio.lum(image.getPixel(x,y)))]++;n++;}
  int floor=percentile(hist,n,.03),median=percentile(hist,n,.50),upper=percentile(hist,n,.90);
  // Avoid darkening normal low-key pictures or uniform high-key scenes.
  if(floor<(manual?16:24)||median<65||upper-floor<65)return false;
  double amount=clamp((floor-12)*(manual?.86:.72),0,manual?38:30);
  double[] scale=new double[256];
  for(int i=0;i<256;i++){double y=i/255.0;
   // Black-floor subtraction fades smoothly toward highlights. Preserve RGB ratios.
   double taper=Math.pow(1-y,1.35);
   double target=clamp(i-amount*taper,0,255);
   scale[i]=i==0?1:target/i;
  }
  int[] row=new int[w];for(int y=0;y<h;y++){image.getPixels(row,0,w,0,y,w,1);for(int x=0;x<w;x++){
   int c=row[x],l=PhotoStudio.clamp(PhotoStudio.lum(c));double g=scale[l];
   row[x]=Color.rgb(PhotoStudio.clamp(Color.red(c)*g),PhotoStudio.clamp(Color.green(c)*g),PhotoStudio.clamp(Color.blue(c)*g));
  }image.setPixels(row,0,w,0,y,w,1);}return true;
 }
}
