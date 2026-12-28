package com.prolens.ai;

import android.graphics.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Local, non-generative face-only retouch; never warps facial geometry or recolours clothes. */
final class PortraitBeauty {
 static final class Geometry {
  final int maskW,maskH;final byte[] mask,lips,eyes;final RectF bounds;final PointF cheekA,cheekB;
  Geometry(int w,int h,byte[] m,byte[] lips,byte[] eyes,RectF r,PointF a,PointF b){maskW=w;maskH=h;mask=m;this.lips=lips;this.eyes=eyes;bounds=r;cheekA=a;cheekB=b;}
 }
 static Geometry detect(Bitmap original)throws Exception{
  float scale=Math.min(1f,960f/Math.max(original.getWidth(),original.getHeight()));
  Bitmap small=Bitmap.createScaledBitmap(original,Math.max(1,Math.round(original.getWidth()*scale)),Math.max(1,Math.round(original.getHeight()*scale)),true);
  FaceDetector detector=null;Bitmap maskBitmap=null;
  try{
   detector=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL).build());
   List<Face> detected=Tasks.await(detector.process(InputImage.fromBitmap(small,0)),20,TimeUnit.SECONDS);
   Face chosen=null;int largest=0;
   for(Face face:detected){FaceContour outline=face.getContour(FaceContour.FACE);Rect r=face.getBoundingBox();int area=r.width()*r.height();if(outline!=null&&outline.getPoints().size()>=12&&area>largest){largest=area;chosen=face;}}
   if(chosen==null)return null;
   FaceContour outline=chosen.getContour(FaceContour.FACE);RectF faceBounds=bounds(outline);if(faceBounds.width()<35||faceBounds.height()<40)return null;
   // A reliable protected-feature mask is mandatory, rather than smoothing an approximate rectangle.
   if(!has(chosen,FaceContour.LEFT_EYE)||!has(chosen,FaceContour.RIGHT_EYE)||!has(chosen,FaceContour.UPPER_LIP_TOP)||!has(chosen,FaceContour.LOWER_LIP_BOTTOM))return null;
   int w=small.getWidth(),h=small.getHeight();maskBitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(maskBitmap);c.drawColor(Color.BLACK);
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.WHITE);
   Path shape=new Path();boolean first=true;for(PointF point:outline.getPoints()){float x=faceBounds.centerX()+(point.x-faceBounds.centerX())*.95f,y=faceBounds.centerY()+(point.y-faceBounds.centerY())*.95f;if(first){shape.moveTo(x,y);first=false;}else shape.lineTo(x,y);}shape.close();
   float fw=faceBounds.width();p.setMaskFilter(new BlurMaskFilter(Math.max(1f,fw*.018f),BlurMaskFilter.Blur.NORMAL));c.drawPath(shape,p);
   p.setColor(Color.BLACK);p.setMaskFilter(new BlurMaskFilter(Math.max(1f,fw*.012f),BlurMaskFilter.Blur.NORMAL));
   protect(c,p,chosen,new int[]{FaceContour.LEFT_EYE,FaceContour.LEFT_EYEBROW_TOP,FaceContour.LEFT_EYEBROW_BOTTOM},fw*.045f);
   protect(c,p,chosen,new int[]{FaceContour.RIGHT_EYE,FaceContour.RIGHT_EYEBROW_TOP,FaceContour.RIGHT_EYEBROW_BOTTOM},fw*.045f);
   protect(c,p,chosen,new int[]{FaceContour.UPPER_LIP_TOP,FaceContour.UPPER_LIP_BOTTOM,FaceContour.LOWER_LIP_TOP,FaceContour.LOWER_LIP_BOTTOM},fw*.03f);
   // Retain nose outline and fine detail as well.
   protect(c,p,chosen,new int[]{FaceContour.NOSE_BOTTOM},fw*.018f);
   byte[] values=readMask(maskBitmap);
   // Individual makeup masks: lip contours and eye contours, not a rectangular full-face tint.
   maskBitmap.eraseColor(Color.BLACK);p.setColor(Color.WHITE);p.setMaskFilter(new BlurMaskFilter(Math.max(.7f,fw*.006f),BlurMaskFilter.Blur.NORMAL));
   drawLip(c,p,chosen.getContour(FaceContour.UPPER_LIP_TOP),chosen.getContour(FaceContour.UPPER_LIP_BOTTOM));
   drawLip(c,p,chosen.getContour(FaceContour.LOWER_LIP_TOP),chosen.getContour(FaceContour.LOWER_LIP_BOTTOM));
   byte[] lips=readMask(maskBitmap);
   maskBitmap.eraseColor(Color.BLACK);p.setMaskFilter(new BlurMaskFilter(Math.max(.7f,fw*.008f),BlurMaskFilter.Blur.NORMAL));
   drawContour(c,p,chosen.getContour(FaceContour.LEFT_EYE));drawContour(c,p,chosen.getContour(FaceContour.RIGHT_EYE));
   byte[] eyes=readMask(maskBitmap);
   return new Geometry(w,h,values,lips,eyes,faceBounds,point(chosen,FaceContour.LEFT_CHEEK),point(chosen,FaceContour.RIGHT_CHEEK));
  } finally {if(detector!=null)detector.close();if(maskBitmap!=null)maskBitmap.recycle();if(small!=original)small.recycle();}
 }
 private static boolean has(Face f,int type){FaceContour x=f.getContour(type);return x!=null&&!x.getPoints().isEmpty();}
 private static PointF point(Face f,int type){FaceContour x=f.getContour(type);return x!=null&&!x.getPoints().isEmpty()?x.getPoints().get(0):null;}
 private static RectF bounds(FaceContour c){RectF r=null;for(PointF p:c.getPoints()){if(r==null)r=new RectF(p.x,p.y,p.x+.001f,p.y+.001f);else r.union(p.x,p.y);}return r==null?new RectF():r;}
 private static void protect(Canvas canvas,Paint paint,Face face,int[] types,float padding){
  RectF union=null;for(int type:types){FaceContour f=face.getContour(type);if(f==null||f.getPoints().isEmpty())continue;RectF r=bounds(f);if(union==null)union=r;else union.union(r);}
  if(union==null)return;union.inset(-padding,-padding);canvas.drawRoundRect(union,padding,padding,paint);
 }
 private static byte[] readMask(Bitmap b){int w=b.getWidth(),h=b.getHeight();int[] pixels=new int[w*h];b.getPixels(pixels,0,w,0,0,w,h);byte[] mask=new byte[pixels.length];for(int i=0;i<pixels.length;i++)mask[i]=(byte)Color.red(pixels[i]);return mask;}
 private static void drawContour(Canvas canvas,Paint p,FaceContour contour){
  if(contour==null||contour.getPoints().size()<3)return;Path path=new Path();boolean first=true;for(PointF q:contour.getPoints()){if(first){path.moveTo(q.x,q.y);first=false;}else path.lineTo(q.x,q.y);}path.close();canvas.drawPath(path,p);
 }
 private static void drawLip(Canvas canvas,Paint p,FaceContour a,FaceContour b){
  if(a==null||b==null||a.getPoints().size()<2||b.getPoints().size()<2)return;Path path=new Path();boolean first=true;for(PointF q:a.getPoints()){if(first){path.moveTo(q.x,q.y);first=false;}else path.lineTo(q.x,q.y);}
  List<PointF> tail=b.getPoints();PointF end=a.getPoints().get(a.getPoints().size()-1),head=tail.get(0),last=tail.get(tail.size()-1);boolean reverse=Math.hypot(end.x-last.x,end.y-last.y)<Math.hypot(end.x-head.x,end.y-head.y);for(int i=0;i<tail.size();i++){PointF q=tail.get(reverse?tail.size()-1-i:i);path.lineTo(q.x,q.y);}path.close();canvas.drawPath(path,p);
 }
 static Bitmap render(Bitmap originalSubject,Geometry g,int smooth,int glow,int blush,int lips,int eyeDefinition,int shade){
  if(g==null)throw new IllegalArgumentException("Face not detected");
  int w=originalSubject.getWidth(),h=originalSubject.getHeight();float sx=w/(float)g.maskW,sy=h/(float)g.maskH;
  float strength=unit(smooth),light=unit(glow),cheeks=unit(blush),lipIntensity=unit(lips),eyeIntensity=unit(eyeDefinition);
  int left=Math.max(0,(int)((g.bounds.left-g.bounds.width()*.045f)*sx)),top=Math.max(0,(int)((g.bounds.top-g.bounds.height()*.045f)*sy));
  int right=Math.min(w,(int)Math.ceil((g.bounds.right+g.bounds.width()*.045f)*sx)),bottom=Math.min(h,(int)Math.ceil((g.bounds.bottom+g.bounds.height()*.045f)*sy));
  Bitmap out=originalSubject.copy(Bitmap.Config.ARGB_8888,true);if(out==null)throw new IllegalStateException("Photo copy failed");
  try{
   int rw=right-left,rh=bottom-top;if(rw<1||rh<1)return out;
   int[] src=new int[rw*rh],dst=new int[rw*rh];originalSubject.getPixels(src,0,rw,left,top,rw,rh);System.arraycopy(src,0,dst,0,src.length);
   byte[] skin=new byte[src.length],lipMask=new byte[src.length],eyeMask=new byte[src.length];
   for(int y=0;y<rh;y++){int my=Math.min(g.maskH-1,Math.max(0,(int)((top+y)/sy)));for(int x=0;x<rw;x++){int mx=Math.min(g.maskW-1,Math.max(0,(int)((left+x)/sx))),i=y*rw+x,j=my*g.maskW+mx;skin[i]=g.mask[j];lipMask[i]=g.lips[j];eyeMask[i]=g.eyes[j];}}
   int[] soft=src;
   if(strength>0){
    // A two-pass edge-preserving retouch with a wider spatial radius than the original subtle filter.
    // Protected eye, brow, mouth and nose pixels never contribute to the skin blur.
    int radius=Math.max(3,Math.min(30,Math.round(g.bounds.width()*sx*.036f)));
    int[] horizontal=new int[src.length];soft=new int[src.length];
    smoothAxis(src,src,horizontal,skin,rw,rh,radius,true);
    smoothAxis(horizontal,src,soft,skin,rw,rh,radius,false);
   }
   int lipR=shade==0?16:shade==2?30:29,lipG=shade==0?-5:shade==2?-8:-15,lipB=shade==0?3:shade==2?-6:9;
   for(int y=0;y<rh;y++){int my=Math.min(g.maskH-1,Math.max(0,(int)((top+y)/sy)));
    for(int x=0;x<rw;x++){int i=y*rw+x,p=src[i],alpha=Color.alpha(p);if(alpha<200)continue;
     float m=(skin[i]&255)/255f,lm=(lipMask[i]&255)/255f,em=(eyeMask[i]&255)/255f;if(m<.02f&&lm<.02f&&em<.02f)continue;
     int r=Color.red(p),gr=Color.green(p),b=Color.blue(p);float rr=r,gg=gr,bb=b;
     if(m>.02f){
      float mix=.88f*strength*m;int blur=soft[i];rr+=(Color.red(blur)-r)*mix;gg+=(Color.green(blur)-gr)*mix;bb+=(Color.blue(blur)-b)*mix;
      // Soft studio tonal curve, preserving natural chroma and rolling off highlights.
      float lum=luma(p)/255f;float lift=light*m*24f*(1-lum)*(.65f+.35f*lum);rr+=lift*1.025f;gg+=lift;bb+=lift*.96f;
      int mx=Math.min(g.maskW-1,Math.max(0,(int)((left+x)/sx)));
      float spot=Math.max(cheek(mx,my,g.cheekA,g.bounds.width()*.22f),cheek(mx,my,g.cheekB,g.bounds.width()*.22f))*cheeks*m;
      rr+=spot*22f;gg-=spot*5.5f;bb+=spot*7f;
     }
     if(lm>.02f&&lipIntensity>0){
      float q=lm*lipIntensity*(.75f+.25f*(1-luma(p)/255f));rr+=q*lipR;gg+=q*lipG;bb+=q*lipB;
     }
     if(em>.02f&&eyeIntensity>0){
      float mean=(luma(src[y*rw+Math.max(0,x-1)])+luma(src[y*rw+Math.min(rw-1,x+1)])+luma(src[Math.max(0,y-1)*rw+x])+luma(src[Math.min(rh-1,y+1)*rw+x]))*.25f;
      float value=luma(p),detail=Math.max(-16,Math.min(16,(value-mean)*.62f));
      float definition=em*eyeIntensity*(detail+Math.max(0,(value-100)/155f)*8f);rr+=definition;gg+=definition;bb+=definition;
     }
     dst[i]=Color.argb(alpha,channel(rr),channel(gg),channel(bb));
    }
   }out.setPixels(dst,0,rw,left,top,rw,rh);return out;
  }catch(RuntimeException|OutOfMemoryError e){out.recycle();throw e;}
 }
 private static void smoothAxis(int[] input,int[] reference,int[] output,byte[] mask,int w,int h,int radius,boolean horizontal){
  int step=Math.max(1,radius/3);
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){int i=y*w+x,p=reference[i];if((mask[i]&255)<13||Color.alpha(p)<220){output[i]=input[i];continue;}
   int center=input[i];float sr=Color.red(center)*2f,sg=Color.green(center)*2f,sb=Color.blue(center)*2f,weight=2;
   for(int k=-3;k<=3;k++){if(k==0)continue;int xx=horizontal?x+k*step:x,yy=horizontal?y:y+k*step;if(xx<0||xx>=w||yy<0||yy>=h)continue;int j=yy*w+xx,q=reference[j];if((mask[j]&255)<55||Color.alpha(q)<220)continue;
    float distance=(Math.abs(Color.red(p)-Color.red(q))+Math.abs(Color.green(p)-Color.green(q))+Math.abs(Color.blue(p)-Color.blue(q)))/3f;
    float v=Math.max(0f,1f-distance/58f);v=v*v*(1f-Math.abs(k)*.18f)*(mask[j]&255)/255f;int n=input[j];sr+=Color.red(n)*v;sg+=Color.green(n)*v;sb+=Color.blue(n)*v;weight+=v;
   }
   output[i]=Color.argb(Color.alpha(p),channel(sr/weight),channel(sg/weight),channel(sb/weight));
  }
 }
 private static float luma(int p){return Color.red(p)*.2126f+Color.green(p)*.7152f+Color.blue(p)*.0722f;}
 private static float cheek(float x,float y,PointF p,float radius){if(p==null||radius<=0)return 0;float a=(x-p.x)/radius,b=(y-p.y)/(radius*.72f);float v=Math.max(0,1-a*a-b*b);return v*v;}
 private static float unit(int n){return Math.max(0,Math.min(100,n))/100f;}
 private static int channel(float x){return Math.max(0,Math.min(255,Math.round(x)));}
}
