package com.prolens.ai;
import android.graphics.Bitmap;
import android.graphics.Color;
final class SceneProcessor {
 static Bitmap adaptive(Bitmap src,String scene){
  if("High contrast".equals(scene))return toneMap(src);
  if("Low light".equals(scene))return PhotoStudio.render(src,2,.65f,0,0,0,0,1);
  if("Portrait".equals(scene))return PhotoStudio.render(src,1,.6f,0,0,0,0,1);
  if("Bright".equals(scene))return PhotoStudio.render(src,10,.65f,-.12f,0,0,0,1);
  return PhotoStudio.render(src,13,.65f,0,0,0,0,1);
 }
 static Bitmap toneMap(Bitmap a){
  int w=a.getWidth(),h=a.getHeight();Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);int[] row=new int[w];
  for(int y=0;y<h;y++){a.getPixels(row,0,w,0,y,w,1);for(int x=0;x<w;x++){
   int c=row[x];double l=PhotoStudio.lum(c)/255.0, target=l+.16*Math.sqrt(l)*(1-l)*(1-l)-.06*l*l*(1-l),g=target/Math.max(.001,l);
   row[x]=Color.rgb(PhotoStudio.clamp(Color.red(c)*g),PhotoStudio.clamp(Color.green(c)*g),PhotoStudio.clamp(Color.blue(c)*g));
  }out.setPixels(row,0,w,0,y,w,1);}return out;
 }
 static final double[] LIN=new double[256];static{for(int i=0;i<256;i++){double s=i/255.0;LIN[i]=s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);}}
 static double luma(int c){return .2126*LIN[Color.red(c)]+.7152*LIN[Color.green(c)]+.0722*LIN[Color.blue(c)];}
 static int srgb(double l){l=Math.max(0,Math.min(1,l));return PhotoStudio.clamp(255*(l<=.0031308?12.92*l:1.055*Math.pow(l,1/2.4)-.055));}
 static double gain(Bitmap ref,Bitmap other,double expected,NightStack.Shift sh){
  int w=ref.getWidth(),h=ref.getHeight(),step=Math.max(3,Math.min(w,h)/100);double[] ratios=new double[(w/step+1)*(h/step+1)];int n=0;
  for(int y=0;y<h;y+=step)for(int x=0;x<w;x+=step){int xx=x+sh.dx,yy=y+sh.dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;double a=luma(ref.getPixel(x,y)),b=luma(other.getPixel(xx,yy));if(a>.035&&a<.65&&b>.025&&b<.75)ratios[n++]=b/a;}
  if(n<30)return Double.NaN;java.util.Arrays.sort(ratios,0,n);double g=ratios[n/2];return g>expected*.45&&g<expected*2.2?g:Double.NaN;
 }
 static boolean stable(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh){
  int w=ref.getWidth(),h=ref.getHeight(),step=Math.max(2,Math.min(w,h)/100),n=0,bad=0;
  for(int y=step;y<h-step;y+=step)for(int x=step;x<w-step;x+=step){int xx=x+sh.dx,yy=y+sh.dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;double a=luma(ref.getPixel(x,y)),b=luma(other.getPixel(xx,yy));if(a<.015||a>.85||b<.01||b>.9)continue;n++;if(Math.abs(a-b/gain)>.04+.32*a)bad++;}
  return n>=60&&bad/(double)n<.16;
 }
 static double weight(int c){double l=PhotoStudio.lum(c)/255.0;return Math.max(.002,1-2*Math.abs(l-.5));}
 static double mix(int x,int y,int z,double wa,double wb,double wc,double gb,double gc,double denom){return (wa*LIN[x]+wb*LIN[y]/gb+wc*LIN[z]/gc)/denom;}
 static Bitmap merge(Bitmap a,Bitmap b,Bitmap c,double lowEv,double highEv){
  int w=a.getWidth(),h=a.getHeight();if(b.getWidth()!=w||b.getHeight()!=h||c.getWidth()!=w||c.getHeight()!=h)return null;
  NightStack.Shift sb=NightStack.align(a,b),sc=NightStack.align(a,c);if(sb==null||sc==null)return null;
  double gb=gain(a,b,Math.pow(2,lowEv),sb),gc=gain(a,c,Math.pow(2,highEv),sc);
  if(!Double.isFinite(gb)||!Double.isFinite(gc)||gb>=.90||gc<=1.10||!stable(a,b,gb,sb)||!stable(a,c,gc,sc))return null;
  Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);int[] aa=new int[w],bb=new int[w],cc=new int[w],rr=new int[w];
  for(int y=0;y<h;y++){a.getPixels(aa,0,w,0,y,w,1);boolean bv=y+sb.dy>=0&&y+sb.dy<h,cv=y+sc.dy>=0&&y+sc.dy<h;if(bv)b.getPixels(bb,0,w,0,y+sb.dy,w,1);if(cv)c.getPixels(cc,0,w,0,y+sc.dy,w,1);
   for(int x=0;x<w;x++){int p=aa[x],bx=x+sb.dx,cx=x+sc.dx;boolean validB=bv&&bx>=0&&bx<w,validC=cv&&cx>=0&&cx<w;int q=validB?bb[bx]:p,r=validC?cc[cx]:p;double l=luma(p),wa=weight(p),wb=validB?weight(q):0,wc=validC?weight(r):0;
    // Prefer reference when local exposures disagree; preserve moving objects.
    if(l>.02&&l<.85){if(Math.abs(l-luma(q)/gb)>.05+.4*l)wb=0;if(Math.abs(l-luma(r)/gc)>.05+.4*l)wc=0;}
    double den=wa+wb+wc,red=mix(Color.red(p),Color.red(q),Color.red(r),wa,wb,wc,gb,gc,den),green=mix(Color.green(p),Color.green(q),Color.green(r),wa,wb,wc,gb,gc,den),blue=mix(Color.blue(p),Color.blue(q),Color.blue(r),wa,wb,wc,gb,gc,den);
    double lum=.2126*red+.7152*green+.0722*blue;
    double mapped=lum<.5?lum+.13*Math.sqrt(Math.max(0,lum))*(1-lum)*(1-lum):.5+(lum-.5)/(1+1.15*(lum-.5));double scale=mapped/Math.max(.0001,lum);
    rr[x]=Color.rgb(srgb(red*scale),srgb(green*scale),srgb(blue*scale));
   }out.setPixels(rr,0,w,0,y,w,1);
  }return out;
 }
}
