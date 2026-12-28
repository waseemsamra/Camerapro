package com.prolens.ai;
import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;
final class PhotoStudio {
 static final int RUNWAY_GLOW=14;
 static final String[] LOOKS={"Original","Natural Pro","Low Light Rescue","Luxury Editorial","Cinematic","Warm Portrait","Cool Editorial","Black & White","Vivid Travel","Soft Matte","Clean Neutral","Golden Hour","Deep Contrast","Adaptive Natural",RunwayGlow.NAME};
 static int clamp(double a){return (int)Math.max(0,Math.min(255,Math.round(a)));}
 static Bitmap load(Context c,Uri u,int maxPixels) throws IOException {
  BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=c.getContentResolver().openInputStream(u)){BitmapFactory.decodeStream(in,null,o);}
  if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Image unreadable");
  int sample=1;while((long)(o.outWidth/sample)*(o.outHeight/sample)>maxPixels)sample*=2;
  o.inJustDecodeBounds=false;o.inSampleSize=sample;o.inPreferredConfig=Bitmap.Config.ARGB_8888;
  Bitmap b;try(InputStream in=c.getContentResolver().openInputStream(u)){b=BitmapFactory.decodeStream(in,null,o);}if(b==null)throw new IOException("Image unreadable");
  int orientation=1;try(InputStream in=c.getContentResolver().openInputStream(u)){orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}catch(Exception ignored){}
  Matrix m=new Matrix();switch(orientation){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;}
  if(!m.isIdentity()){Bitmap t=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(t!=b)b.recycle();b=t;}return b;
 }
 static Bitmap frame(Bitmap source,int rotation,int aspect){
  Bitmap current=source;
  if(rotation%360!=0){Matrix m=new Matrix();m.setRotate(rotation);current=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),m,true);}
  float[] ratios={0,9f/16f,1,4f/5f,16f/9f};float target=aspect>=0&&aspect<ratios.length?ratios[aspect]:0;
  if(target<=0)return current;
  int w=current.getWidth(),h=current.getHeight();int cw=w,ch=h;
  if(w/(float)h>target)cw=Math.max(1,Math.round(h*target));else ch=Math.max(1,Math.round(w/target));
  cw=Math.min(w,cw);ch=Math.min(h,ch);Bitmap cropped=Bitmap.createBitmap(current,(w-cw)/2,(h-ch)/2,cw,ch);
  if(current!=source&&current!=cropped)current.recycle();return cropped;
 }
 // Non-generative edits. Shadow curve, highlight roll-off, color grading, edge-aware detail.
 static Bitmap render(Bitmap src,int look,float amount,float exposure,float tint,float detail,float denoise,float saturation){
  if(look!=RUNWAY_GLOW)return renderCore(src,look,amount,exposure,tint,detail,denoise,saturation);
  Bitmap runway=RunwayGlow.renderPhoto(src,amount);
  if(exposure==0&&tint==0&&detail==0&&denoise==0&&saturation==1)return runway;
  try{return renderCore(runway,0,0,exposure,tint,detail,denoise,saturation);}
  finally{runway.recycle();}
 }
 private static Bitmap renderCore(Bitmap src,int look,float amount,float exposure,float tint,float detail,float denoise,float saturation){
  float[] p={0,1,1,0,0,0,0,0}; // lift, contrast, saturation, warmth, green correction, clarity, noise, matte
  switch(look){case 1:p=new float[]{.035f,1.04f,1.02f,.01f,.03f,.16f,.13f,0};break;case 2:p=new float[]{.13f,1.02f,.93f,.015f,.12f,.12f,.38f,0};break;case 3:p=new float[]{.02f,1.13f,.93f,.025f,.02f,.22f,.14f,.025f};break;case 4:p=new float[]{.01f,1.13f,.84f,-.01f,.015f,.18f,.12f,.035f};break;case 5:p=new float[]{.045f,1.01f,1.02f,.055f,.02f,.10f,.13f,0};break;case 6:p=new float[]{.025f,1.08f,.94f,-.05f,.02f,.16f,.12f,0};break;case 7:p=new float[]{.03f,1.16f,0,0,0,.2f,.12f,.015f};break;case 8:p=new float[]{.02f,1.06f,1.22f,.01f,0,.2f,.13f,0};break;case 9:p=new float[]{.035f,.94f,.82f,.01f,0,.05f,.15f,.06f};break;case 10:p=new float[]{.025f,1.02f,.98f,0,.045f,.1f,.15f,0};break;case 11:p=new float[]{.04f,1.04f,1.06f,.075f,.01f,.13f,.12f,0};break;case 12:p=new float[]{.015f,1.23f,1.04f,0,.01f,.25f,.12f,0};break;}
  double[] adaptive=look==13?estimate(src):new double[]{1,1,1,0};
  if(look==13)p=new float[]{.045f,1.025f,1.0f,0,0,.16f,.22f,0};
  int w=src.getWidth(),h=src.getHeight();Bitmap dst=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  int[] prev=new int[w],cur=new int[w],next=new int[w],out=new int[w];src.getPixels(cur,0,w,0,0,w,1);System.arraycopy(cur,0,prev,0,w);src.getPixels(next,0,w,0,Math.min(1,h-1),w,1);
  double gain=Math.pow(2,exposure+adaptive[3]*amount),contrast=1+(p[1]-1)*amount,sat=(1+(p[2]-1)*amount)*saturation,wb=p[3]*amount,green=p[4]*amount+tint,sharp=p[5]*amount+detail,noise=Math.min(.65,p[6]*amount+denoise);
  for(int y=0;y<h;y++){
   for(int x=0;x<w;x++){int a=cur[x],l=cur[Math.max(0,x-1)],r=cur[Math.min(w-1,x+1)],t=prev[x],b=next[x];double Y=lum(a),sum=Y,weight=1;for(int k=0;k<4;k++){int n=k==0?l:k==1?r:k==2?t:b;double nY=lum(n),ww=Math.max(0,1-Math.abs(Y-nY)/35);sum+=nY*ww;weight+=ww;}double smooth=sum/weight,edge=Y-smooth;
    double delta=-edge*noise+Math.max(-12,Math.min(12,edge))*sharp;double R=(Color.red(a)+delta)*gain,G=(Color.green(a)+delta)*gain,B=(Color.blue(a)+delta)*gain;
    // Bounded color-cast correction from near-neutral image samples.
    R*=1+(adaptive[0]-1)*amount;G*=1+(adaptive[1]-1)*amount;B*=1+(adaptive[2]-1)*amount;
    // Keep green foliage saturated by correcting green cast more in neutral and warm colors.
    double guard=Math.max(.25,1-Math.max(0,G-Math.max(R,B))/125);R+=255*(wb+green*.42)*guard;B+=255*(-wb*.65+green*.50)*guard;G-=255*green*.45*guard;
    double L=.2126*R+.7152*G+.0722*B;R=L+(R-L)*sat;G=L+(G-L)*sat;B=L+(B-L)*sat;
    out[x]=Color.rgb(tone(R,p,amount,contrast),tone(G,p,amount,contrast),tone(B,p,amount,contrast));
   }dst.setPixels(out,0,w,0,y,w,1);int[] tmp=prev;prev=cur;cur=next;next=tmp;src.getPixels(next,0,w,0,Math.min(h-1,y+2),w,1);
  }return dst;
 }
 static double[] estimate(Bitmap src){
  int w=src.getWidth(),h=src.getHeight(),step=Math.max(1,Math.max(w,h)/180);
  double rs=0,gs=0,bs=0,ys=0;int n=0,neutral=0;
  for(int y=0;y<h;y+=step)for(int x=0;x<w;x+=step){
   int c=src.getPixel(x,y),r=Color.red(c),g=Color.green(c),b=Color.blue(c);
   double l=lum(c);ys+=l;n++;
   int hi=Math.max(r,Math.max(g,b)),lo=Math.min(r,Math.min(g,b));
   if(lo>=35&&hi<=230&&(hi-lo)/(double)Math.max(1,hi)<.32){rs+=r;gs+=g;bs+=b;neutral++;}
  }
  double mean=ys/Math.max(1,n),ev=Math.max(-.18,Math.min(.45,Math.log(105/Math.max(1,mean))/Math.log(2)*.40));
  if(neutral<Math.max(30,n/35))return new double[]{1,1,1,ev};
  double target=(rs+gs+bs)/3;
  return new double[]{bounded(target/rs),bounded(target/gs),bounded(target/bs),ev};
 }
 static double bounded(double gain){return Math.max(.87,Math.min(1.15,gain));}
 static double lum(int x){return .2126*Color.red(x)+.7152*Color.green(x)+.0722*Color.blue(x);}
 static int tone(double v,float[] p,float a,double c){double z=Math.max(0,v/255);z+=p[0]*a*(1-Math.min(1,z))*(1-Math.min(1,z));z=(z-.5)*c+.5;if(z>.8)z=.8+(z-.8)/(1+Math.max(0,z-.8)*.6*a);z=p[7]*a+(1-p[7]*a)*z;return clamp(z*255);}
 static Uri save(Context c,Bitmap b)throws IOException{return save(c,b,"ProLens_Studio");}
 static Uri save(Context c,Bitmap b,String prefix)throws IOException{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,prefix+"_"+System.currentTimeMillis()+".jpg");v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/ProLensAI");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri u=c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Cannot create output");try{try(OutputStream o=c.getContentResolver().openOutputStream(u)){if(o==null||!b.compress(Bitmap.CompressFormat.JPEG,98,o))throw new IOException("Save failed");}v.clear();v.put(MediaStore.Images.Media.IS_PENDING,0);c.getContentResolver().update(u,v,null,null);return u;}catch(Exception e){c.getContentResolver().delete(u,null,null);throw new IOException(e);}}
}
