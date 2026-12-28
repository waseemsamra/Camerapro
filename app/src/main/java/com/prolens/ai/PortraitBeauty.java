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
  final int maskW,maskH;final int[] mask;final RectF bounds;final PointF cheekA,cheekB;
  Geometry(int w,int h,int[] m,RectF r,PointF a,PointF b){maskW=w;maskH=h;mask=m;bounds=r;cheekA=a;cheekB=b;}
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
   int[] values=new int[w*h];maskBitmap.getPixels(values,0,w,0,0,w,h);
   return new Geometry(w,h,values,faceBounds,point(chosen,FaceContour.LEFT_CHEEK),point(chosen,FaceContour.RIGHT_CHEEK));
  } finally {if(detector!=null)detector.close();if(maskBitmap!=null)maskBitmap.recycle();if(small!=original)small.recycle();}
 }
 private static boolean has(Face f,int type){FaceContour x=f.getContour(type);return x!=null&&!x.getPoints().isEmpty();}
 private static PointF point(Face f,int type){FaceContour x=f.getContour(type);return x!=null&&!x.getPoints().isEmpty()?x.getPoints().get(0):null;}
 private static RectF bounds(FaceContour c){RectF r=null;for(PointF p:c.getPoints()){if(r==null)r=new RectF(p.x,p.y,p.x+.001f,p.y+.001f);else r.union(p.x,p.y);}return r==null?new RectF():r;}
 private static void protect(Canvas canvas,Paint paint,Face face,int[] types,float padding){
  RectF union=null;for(int type:types){FaceContour f=face.getContour(type);if(f==null||f.getPoints().isEmpty())continue;RectF r=bounds(f);if(union==null)union=r;else union.union(r);}
  if(union==null)return;union.inset(-padding,-padding);canvas.drawRoundRect(union,padding,padding,paint);
 }
 static Bitmap render(Bitmap originalSubject,Geometry g,int smooth,int glow,int blush){
  if(g==null)throw new IllegalArgumentException("Face not detected");
  int w=originalSubject.getWidth(),h=originalSubject.getHeight();float sx=w/(float)g.maskW,sy=h/(float)g.maskH;
  float strength=unit(smooth),light=unit(glow),cheeks=unit(blush);
  int left=Math.max(0,(int)((g.bounds.left-g.bounds.width()*.045f)*sx)),top=Math.max(0,(int)((g.bounds.top-g.bounds.height()*.045f)*sy));
  int right=Math.min(w,(int)Math.ceil((g.bounds.right+g.bounds.width()*.045f)*sx)),bottom=Math.min(h,(int)Math.ceil((g.bounds.bottom+g.bounds.height()*.045f)*sy));
  Bitmap out=originalSubject.copy(Bitmap.Config.ARGB_8888,true);if(out==null)throw new IllegalStateException("Photo copy failed");
  try{
   int rw=right-left,rh=bottom-top;if(rw<1||rh<1)return out;
   int[] src=new int[rw*rh],dst=new int[rw*rh];originalSubject.getPixels(src,0,rw,left,top,rw,rh);System.arraycopy(src,0,dst,0,src.length);
   int radius=Math.max(1,Math.min(12,Math.round(g.bounds.width()*sx*.014f)));
   final int[] dx={-1,1,0,0,-1,1,-1,1},dy={0,0,-1,1,-1,-1,1,1};
   for(int y=0;y<rh;y++){int my=Math.min(g.maskH-1,Math.max(0,(int)((top+y)/sy)));
    for(int x=0;x<rw;x++){int i=y*rw+x,p=src[i],alpha=Color.alpha(p);if(alpha<200)continue;
     int mx=Math.min(g.maskW-1,Math.max(0,(int)((left+x)/sx)));float mask=Color.red(g.mask[my*g.maskW+mx])/255f;if(mask<.025f)continue;
     int r=Color.red(p),gr=Color.green(p),b=Color.blue(p);float rr=r,gg=gr,bb=b;
     if(strength>0){
      float sumR=r*2f,sumG=gr*2f,sumB=b*2f,weight=2;
      for(int k=0;k<8;k++){int xx=x+dx[k]*radius,yy=y+dy[k]*radius;if(xx<0||xx>=rw||yy<0||yy>=rh)continue;int n=src[yy*rw+xx];if(Color.alpha(n)<200)continue;
       int nr=Color.red(n),ng=Color.green(n),nb=Color.blue(n);float dist=(Math.abs(nr-r)+Math.abs(ng-gr)+Math.abs(nb-b))/3f;float m=Math.max(0f,1f-dist/24f);m*=m;sumR+=nr*m;sumG+=ng*m;sumB+=nb*m;weight+=m;}
      float mix=.58f*strength*mask;rr+=(sumR/weight-r)*mix;gg+=(sumG/weight-gr)*mix;bb+=(sumB/weight-b)*mix;
     }
     // Low-amplitude luminance adjustment with highlight roll-off; no skin whitening or geometry changes.
     float lum=(.2126f*r+.7152f*gr+.0722f*b)/255f;float lift=light*mask*8f*(1-lum);rr+=lift;gg+=lift*.98f;bb+=lift*.92f;
     float spot=Math.max(cheek(mx,my,g.cheekA,g.bounds.width()*.19f),cheek(mx,my,g.cheekB,g.bounds.width()*.19f))*cheeks*mask;
     rr+=spot*9f;gg-=spot*1.8f;bb+=spot*2.5f;
     dst[i]=Color.argb(alpha,channel(rr),channel(gg),channel(bb));
    }
   }out.setPixels(dst,0,rw,left,top,rw,rh);return out;
  }catch(RuntimeException|OutOfMemoryError e){out.recycle();throw e;}
 }
 private static float cheek(float x,float y,PointF p,float radius){if(p==null||radius<=0)return 0;float a=(x-p.x)/radius,b=(y-p.y)/(radius*.72f);float v=Math.max(0,1-a*a-b*b);return v*v;}
 private static float unit(int n){return Math.max(0,Math.min(100,n))/100f;}
 private static int channel(float x){return Math.max(0,Math.min(255,Math.round(x)));}
}
