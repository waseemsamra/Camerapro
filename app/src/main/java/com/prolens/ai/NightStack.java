package com.prolens.ai;
import android.graphics.Bitmap;
import android.graphics.Color;
final class NightStack {
 static final class Result {final Bitmap image;final int frames;Result(Bitmap b,int n){image=b;frames=n;}}
 static final class Shift {final int dx,dy;Shift(int x,int y){dx=x;dy=y;}}
 // Translation-only registration on downsampled luminance gradients. Reject poor matches.
 static Shift align(Bitmap a,Bitmap b){
  if(b==null||a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight())return null;
  int w=a.getWidth(),h=a.getHeight(),tw=Math.max(32,(int)Math.round(w*180.0/Math.max(w,h))),th=Math.max(32,(int)Math.round(h*180.0/Math.max(w,h)));
  Bitmap aa=Bitmap.createScaledBitmap(a,tw,th,true),bb=Bitmap.createScaledBitmap(b,tw,th,true);
  try{
   int[] ap=new int[tw*th],bp=new int[tw*th];aa.getPixels(ap,0,tw,0,0,tw,th);bb.getPixels(bp,0,tw,0,0,tw,th);
   float[] ax=new float[ap.length],ay=new float[ap.length],bx=new float[ap.length],by=new float[ap.length];double texture=0;
   for(int y=1;y<th-1;y++)for(int x=1;x<tw-1;x++){int i=y*tw+x;ax[i]=(float)(PhotoStudio.lum(ap[i+1])-PhotoStudio.lum(ap[i-1]));ay[i]=(float)(PhotoStudio.lum(ap[i+tw])-PhotoStudio.lum(ap[i-tw]));bx[i]=(float)(PhotoStudio.lum(bp[i+1])-PhotoStudio.lum(bp[i-1]));by[i]=(float)(PhotoStudio.lum(bp[i+tw])-PhotoStudio.lum(bp[i-tw]));texture+=ax[i]*ax[i]+ay[i]*ay[i];}
   if(texture/Math.max(1,(tw-2)*(th-2))<12)return null;
   int range=Math.min(9,Math.min(tw,th)/6),margin=range+2,dx=0,dy=0;double best=-2;
   for(int sy=-range;sy<=range;sy++)for(int sx=-range;sx<=range;sx++){double cross=0,na=0,nb=0;
    for(int y=margin;y<th-margin;y+=2)for(int x=margin;x<tw-margin;x+=2){int i=y*tw+x,j=(y+sy)*tw+x+sx;cross+=ax[i]*bx[j]+ay[i]*by[j];na+=ax[i]*ax[i]+ay[i]*ay[i];nb+=bx[j]*bx[j]+by[j]*by[j];}
    double score=cross/Math.sqrt(Math.max(1,na*nb));if(score>best){best=score;dx=sx;dy=sy;}
   }
   if(best<.52||Math.abs(dx)==range||Math.abs(dy)==range)return null;
   return SceneProcessor.refine(a,b,dx*w/(double)tw,dy*h/(double)th,.48);
  }finally{if(aa!=a)aa.recycle();if(bb!=b)bb.recycle();}
 }
 static Result combine(Bitmap a,Bitmap b,Bitmap c){
  Shift sb=align(a,b),sc=align(a,c);int n=1+(sb==null?0:1)+(sc==null?0:1);if(n==1)return new Result(null,1);
  int w=a.getWidth(),h=a.getHeight();Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);int[] ar=new int[w],br=new int[w],cr=new int[w],row=new int[w];
  for(int y=0;y<h;y++){
   a.getPixels(ar,0,w,0,y,w,1);boolean bv=sb!=null&&y+sb.dy>=0&&y+sb.dy<h,cv=sc!=null&&y+sc.dy>=0&&y+sc.dy<h;
   if(bv)b.getPixels(br,0,w,0,y+sb.dy,w,1);if(cv)c.getPixels(cr,0,w,0,y+sc.dy,w,1);
   for(int x=0;x<w;x++){int p=ar[x];double l=PhotoStudio.lum(p),r=Color.red(p),g=Color.green(p),bl=Color.blue(p),den=1;
    for(int k=0;k<2;k++){Shift shift=k==0?sb:sc;if(!(k==0?bv:cv))continue;int ix=x+shift.dx;if(ix<0||ix>=w)continue;int q=k==0?br[ix]:cr[ix];double diff=Math.abs(PhotoStudio.lum(q)-l),threshold=18+Math.sqrt(Math.max(0,l))*1.4;double weight=Math.max(0,1-diff/threshold);weight*=weight;if(weight<=0)continue;
     r+=Color.red(q)*weight;g+=Color.green(q)*weight;bl+=Color.blue(q)*weight;den+=weight;}
    row[x]=Color.rgb(PhotoStudio.clamp(r/den),PhotoStudio.clamp(g/den),PhotoStudio.clamp(bl/den));
   }out.setPixels(row,0,w,0,y,w,1);
  }return new Result(out,n);
 }

 static final class Accumulator{
  final Bitmap ref,image;final byte[] weights;int frames=1;
  Accumulator(Bitmap a){ref=a;weights=new byte[a.getWidth()*a.getHeight()];java.util.Arrays.fill(weights,(byte)16);image=a.copy(Bitmap.Config.ARGB_8888,true);if(image==null)throw new IllegalStateException("Cannot allocate stack");}
  void add(Bitmap other){
   Shift sh=align(ref,other);if(sh==null)return;
   int w=ref.getWidth(),h=ref.getHeight(),accepted=0;int[] rr=new int[w],oo=new int[w],aa=new int[w];
   for(int y=0;y<h;y++){int yy=y+sh.dy;if(yy<0||yy>=h)continue;ref.getPixels(rr,0,w,0,y,w,1);other.getPixels(oo,0,w,0,yy,w,1);image.getPixels(aa,0,w,0,y,w,1);
    for(int x=0;x<w;x++){int xx=x+sh.dx;if(xx<0||xx>=w)continue;int p=rr[x],q=oo[xx],v=aa[x];double l=PhotoStudio.lum(p),diff=Math.abs(PhotoStudio.lum(q)-l);double localEdge=Math.abs(PhotoStudio.lum(rr[Math.max(0,x-1)])-PhotoStudio.lum(rr[Math.min(w-1,x+1)]));double t=18+Math.sqrt(Math.max(0,l))*1.4,conf=Math.max(0,1-diff/t);if(localEdge>18)conf*=.72;int weight=(int)Math.round(16*conf*conf);if(weight<2)continue;int pos=y*w+x,old=weights[pos]&255,total=old+weight;weights[pos]=(byte)total;accepted++;
     aa[x]=Color.rgb((Color.red(v)*old+Color.red(q)*weight+total/2)/total,(Color.green(v)*old+Color.green(q)*weight+total/2)/total,(Color.blue(v)*old+Color.blue(q)*weight+total/2)/total);
    }image.setPixels(aa,0,w,0,y,w,1);
   }if(accepted>0)frames++;
  }
 }
}
