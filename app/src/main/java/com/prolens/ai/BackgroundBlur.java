package com.prolens.ai;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.*;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;
import com.google.android.gms.tasks.Tasks;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;
final class BackgroundBlur {
 static double clamp(double v,double lo,double hi){return Math.max(lo,Math.min(hi,v));}
 static Bitmap apply(Bitmap src,int strength)throws Exception{
  int w=src.getWidth(),h=src.getHeight();double scale=Math.min(1,640.0/Math.max(w,h));Bitmap small=Bitmap.createScaledBitmap(src,Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),true);
  Segmenter seg=Segmentation.getClient(new SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build());Bitmap bg=null,blur=null;
  try{
   SegmentationMask m=Tasks.await(seg.process(InputImage.fromBitmap(small,0)),10,TimeUnit.SECONDS);int mw=m.getWidth(),mh=m.getHeight();ByteBuffer buf=m.getBuffer();buf.rewind();float[] mask=new float[mw*mh];int fg=0,back=0;for(int i=0;i<mask.length;i++){mask[i]=buf.getFloat();if(mask[i]>.8)fg++;if(mask[i]<.2)back++;}if(fg<mask.length*.015||back<mask.length*.025)return null;
   double bs=Math.min(1,800.0/Math.max(w,h));int bw=Math.max(1,(int)(w*bs)),bh=Math.max(1,(int)(h*bs));bg=Bitmap.createScaledBitmap(src,bw,bh,true);int[] p=new int[bw*bh],q=new int[p.length];bg.getPixels(p,0,bw,0,0,bw,bh);int radius=2+strength*4;
   // Separable box blur, repeated to approximate a Gaussian.
   for(int pass=0;pass<3;pass++){for(int y=0;y<bh;y++){int r=0,g=0,b=0;for(int k=-radius;k<=radius;k++){int c=p[y*bw+Math.max(0,Math.min(bw-1,k))];r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);}int n=2*radius+1;for(int x=0;x<bw;x++){q[y*bw+x]=Color.rgb(r/n,g/n,b/n);int a=p[y*bw+Math.max(0,x-radius)],z=p[y*bw+Math.min(bw-1,x+radius+1)];r+=Color.red(z)-Color.red(a);g+=Color.green(z)-Color.green(a);b+=Color.blue(z)-Color.blue(a);}}
   for(int x=0;x<bw;x++){int r=0,g=0,b=0;for(int k=-radius;k<=radius;k++){int c=q[Math.max(0,Math.min(bh-1,k))*bw+x];r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);}int n=2*radius+1;for(int y=0;y<bh;y++){p[y*bw+x]=Color.rgb(r/n,g/n,b/n);int a=q[Math.max(0,y-radius)*bw+x],z=q[Math.min(bh-1,y+radius+1)*bw+x];r+=Color.red(z)-Color.red(a);g+=Color.green(z)-Color.green(a);b+=Color.blue(z)-Color.blue(a);}}}
   blur=Bitmap.createBitmap(p,bw,bh,Bitmap.Config.ARGB_8888);Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);int[] row=new int[w];
   for(int y=0;y<h;y++){src.getPixels(row,0,w,0,y,w,1);double my=y*(mh-1.0)/Math.max(1,h-1);int iy=(int)my,jy=Math.min(mh-1,iy+1);double fy=my-iy;int by=Math.min(bh-1,y*bh/h);
    for(int x=0;x<w;x++){double mx=x*(mw-1.0)/Math.max(1,w-1);int ix=(int)mx,jx=Math.min(mw-1,ix+1);double fx=mx-ix,v=(mask[iy*mw+ix]*(1-fx)+mask[iy*mw+jx]*fx)*(1-fy)+(mask[jy*mw+ix]*(1-fx)+mask[jy*mw+jx]*fx)*fy;double a=clamp((v-.12)/.64,0,1);a=a*a*(3-2*a);int c=row[x],d=p[by*bw+Math.min(bw-1,x*bw/w)];row[x]=Color.rgb(PhotoStudio.clamp(Color.red(c)*a+Color.red(d)*(1-a)),PhotoStudio.clamp(Color.green(c)*a+Color.green(d)*(1-a)),PhotoStudio.clamp(Color.blue(c)*a+Color.blue(d)*(1-a)));}
    out.setPixels(row,0,w,0,y,w,1);
   }return out;
  }finally{seg.close();if(small!=src)small.recycle();if(bg!=null&&bg!=src)bg.recycle();if(blur!=null)blur.recycle();}
 }
}
