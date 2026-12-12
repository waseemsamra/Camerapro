package com.prolens.ai;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.*;
import com.google.android.gms.tasks.Tasks;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
final class PortraitProcessor {
 static final class Region {
  double cx,cy,rx,ry,green,lift;
  Region(double x,double y,double a,double b,double g,double l){cx=x;cy=y;rx=a;ry=b;green=g;lift=l;}
 }
 static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
 static List<Region> regions(Bitmap src){
  List<Region> result=new ArrayList<>();Bitmap small=null;FaceDetector d=null;
  try{
   int w=src.getWidth(),h=src.getHeight();double scale=Math.min(1,960.0/Math.max(w,h));
   small=Bitmap.createScaledBitmap(src,Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),true);
   d=FaceDetection.getClient(new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).build());
   List<Face> faces=Tasks.await(d.process(InputImage.fromBitmap(small,0)),5,TimeUnit.SECONDS);
   double sx=w/(double)small.getWidth(),sy=h/(double)small.getHeight();
   for(Face face:faces){
    Rect r=face.getBoundingBox();double cx=r.exactCenterX()*sx,cy=r.exactCenterY()*sy,rx=r.width()*sx*.55,ry=r.height()*sy*.58;
    if(rx<12||ry<12)continue;
    double sum=0,cast=0;int n=0;int step=Math.max(2,(int)(rx/32));
    for(int y=Math.max(0,(int)(cy-ry*.60));y<Math.min(h,cy+ry*.55);y+=step)for(int x=Math.max(0,(int)(cx-rx*.72));x<Math.min(w,cx+rx*.72);x+=step){
     double xx=(x-cx)/rx,yy=(y-cy)/ry;if(xx*xx+yy*yy>.65)continue;
     int c=src.getPixel(x,y),red=Color.red(c),g=Color.green(c),b=Color.blue(c);double l=PhotoStudio.lum(c);
     if(l<25||l>220)continue;
     sum+=l;cast+=g-(red*.60+b*.40);n++;
    }
    if(n>30){double mean=sum/n;double green=clamp((cast/n-3)*.78,0,40);double lift=clamp((137-mean)*.40,0,32);result.add(new Region(cx,cy,rx,ry,green,lift));}
   }
  }catch(Exception ignored){}finally{if(d!=null)d.close();if(small!=null&&small!=src)small.recycle();}
  return result;
 }
 static void lumaRow(int[] pixels,double[] luma){for(int i=0;i<pixels.length;i++)luma[i]=PhotoStudio.lum(pixels[i]);}
 // Meter a sparse scene grid; bound additional lift and keep the black point.
 static double extraNightLift(Bitmap src){
  int w=src.getWidth(),h=src.getHeight(),step=Math.max(1,Math.min(w,h)/32),n=0;double sum=0;
  for(int y=step/2;y<h;y+=step)for(int x=step/2;x<w;x+=step){sum+=PhotoStudio.lum(src.getPixel(x,y));n++;}
  return n==0?0:clamp((100-sum/n)*.23,0,12);
 }
 static Bitmap enhance(Bitmap src,String scene){
  List<Region> faces=regions(src);int w=src.getWidth(),h=src.getHeight();Bitmap dst=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  int[] prev=new int[w],cur=new int[w],next=new int[w],row=new int[w];src.getPixels(cur,0,w,0,0,w,1);System.arraycopy(cur,0,prev,0,w);src.getPixels(next,0,w,0,Math.min(1,h-1),w,1);
  double[] lp=new double[w],lc=new double[w],ln=new double[w];lumaRow(prev,lp);lumaRow(cur,lc);lumaRow(next,ln);
  boolean mixed="Mixed light".equals(scene);boolean night="Low light".equals(scene)||mixed;boolean hdr="High contrast".equals(scene);
  double extra=night?extraNightLift(src)*(mixed?.55:1):0;
  // Cache the vertical ellipse coordinate once per scanline. Skip regions
  // outside their support; their smooth mask is exactly zero.
  Region[] faceArray=faces.toArray(new Region[0]);double[] faceY2=new double[faceArray.length];
   // Cache scanline neighbor indices to avoid repeated boundary clamps.
   int[] left=new int[w],right=new int[w];for(int x=0;x<w;x++){left[x]=Math.max(0,x-1);right[x]=Math.min(w-1,x+1);}
  for(int y=0;y<h;y++){
   for(int i=0;i<faceArray.length;i++){Region f=faceArray[i];double yy=(y-f.cy)/f.ry;faceY2[i]=yy*yy;}
   for(int x=0;x<w;x++){
    int c=cur[x];double r=Color.red(c),g=Color.green(c),b=Color.blue(c),l=lc[x];
    double lr=l,cr=r-l,cb=b-l,weight=1;
    int xl=left[x],xr=right[x];
     for(int k=0;k<4;k++){int p=k==0?cur[xl]:k==1?cur[xr]:k==2?prev[x]:next[x];double pl=k==0?lc[xl]:k==1?lc[xr]:k==2?lp[x]:ln[x],ww=Math.max(0,1-Math.abs(pl-l)/26);lr+=pl*ww;cr+=(Color.red(p)-pl)*ww;cb+=(Color.blue(p)-pl)*ww;weight+=ww;}
    double invWeight=1.0/weight,smooth=lr*invWeight,edge=l-smooth,shadow=clamp((155-l)/130,0,1);
    // Fused frames already suppress noise. Preserve coherent edges instead of smoothing them a second time.
    double hEdge=Math.abs(lc[xl]-lc[xr]);
    double vEdge=Math.abs(lp[x]-ln[x]);
    double structure=clamp((Math.max(hEdge,vEdge)-5)/18,0,1);
    double detail=Math.max(structure,clamp((Math.abs(edge)-3)/11,0,1));
    // Modest detail retention for fused HDR and night frames.
     double denoise=(mixed?.24:night?.28:hdr?.13:.30)*shadow*(1-.88*detail),chrom=(night?.72:.58)*shadow*(1-.35*structure);
    double boost=(hdr?.22:mixed?.13:night?.15:.09)*(1-.65*shadow)*structure;
    double clean=l-edge*denoise+clamp(edge,-11,11)*(boost+.09*detail);
    double redChroma=(r-l)*(1-chrom)+cr*invWeight*chrom,blueChroma=(b-l)*(1-chrom)+cb*invWeight*chrom;
    r=clean+redChroma;b=clean+blueChroma;g=clean-(.2126*redChroma+.0722*blueChroma)/.7152;
    double mask=0,fix=0,lift=0;
    for(int i=0;i<faceArray.length;i++){if(faceY2[i]>=1)continue;Region f=faceArray[i];double xx=(x-f.cx)/f.rx,q=xx*xx+faceY2[i];if(q>=1)continue;double m=clamp((1-q)/.48,0,1);m=m*m*(3-2*m);if(m>mask){mask=m;fix=f.green;lift=f.lift*m;}}
    // Local correction only: preserve green scenery and individual skin tones.
    double visible=clamp((l-12)/45,0,1)*clamp((245-l)/65,0,1);
    // Remove only extreme chroma excursions on a detected face; no fixed skin tone target.
    // Green-magenta axis relative to red-blue mix, and a conservative cyan/red excess guard.
    if(mask>0){
    double axis=g-(r*.60+b*.40);
    double greenExcess=clamp(axis-(mixed?-2:3),0,85);
    double magentaExcess=clamp(-axis-(mixed?25:36),0,65);
    double corr=mask*visible*clamp(fix*.35+greenExcess*(mixed?.90:.69),0,greenExcess*.96);
    double mag=mask*visible*magentaExcess*(mixed?.58:.37);
    r+=corr*.58-mag*.27;g-=corr*.49-mag*.38;b+=corr*.22-mag*.25;
    // Cyan spill is recognizable when blue and green both substantially exceed red.
    double cyan=mask*visible*clamp(Math.min(g,b)-r-12,0,65)*(mixed?.56:.35);
    r+=cyan*.78;g-=cyan*.15;b-=cyan*.17;
    }
    double exposure=lift*visible*clamp((205-l)/120,0,1);
    if(night)exposure+=10*shadow*visible+extra*clamp(l/24,0,1)*clamp((155-l)/100,0,1)*(1-.35*mask);
    // Soft toe lift in mixed lighting: retain true blacks, reduce crushed near-black areas.
    if(night)exposure+=(mixed?5.0:3.0)*clamp(l/10,0,1)*clamp((52-l)/38,0,1);
    if(!hdr&&l>215)exposure-=Math.min(7,(l-215)*.15);
    row[x]=Color.rgb(PhotoStudio.clamp(r+exposure),PhotoStudio.clamp(g+exposure),PhotoStudio.clamp(b+exposure));
   }
   dst.setPixels(row,0,w,0,y,w,1);if(y+1<h){int[] tmp=prev;prev=cur;cur=next;next=tmp;double[] ltmp=lp;lp=lc;lc=ln;ln=ltmp;if(y+2<h){src.getPixels(next,0,w,0,y+2,w,1);lumaRow(next,ln);}else{System.arraycopy(cur,0,next,0,w);System.arraycopy(lc,0,ln,0,w);}}
  }return dst;
 }
}
