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
   int peak=Math.max(Color.red(c),Math.max(Color.green(c),Color.blue(c)));
   if(peak>0&&g>1)g=Math.min(g,255.0/peak);
   row[x]=Color.rgb(PhotoStudio.clamp(Color.red(c)*g),PhotoStudio.clamp(Color.green(c)*g),PhotoStudio.clamp(Color.blue(c)*g));
  }out.setPixels(row,0,w,0,y,w,1);}return out;
 }
 static final double[] LIN=new double[256];static{for(int i=0;i<256;i++){double s=i/255.0;LIN[i]=s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);}}
 static double luma(int c){return .2126*LIN[Color.red(c)]+.7152*LIN[Color.green(c)]+.0722*LIN[Color.blue(c)];}
 static final int[] SRGB=new int[65536];static{for(int i=0;i<SRGB.length;i++){double l=i/65535.0;SRGB[i]=PhotoStudio.clamp(255*(l<=.0031308?12.92*l:1.055*Math.pow(l,1/2.4)-.055));}}
 static int srgb(double l){return SRGB[(int)Math.round(65535*Math.max(0,Math.min(1,l)))];}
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
 // In a dark bracket, JPEG values near the noise floor cannot reliably establish scene agreement.
 // Select samples by the reference-predicted exposure, not by the observed error.
 // Require spatially distributed evidence and retain the same rejection fraction.
 static boolean stableDarkReliable(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh){
  int w=ref.getWidth(),h=ref.getHeight(),step=Math.max(2,Math.min(w,h)/100),n=0,bad=0,eligible=0;
  int[] seen=new int[4],rejected=new int[4];
  for(int y=step;y<h-step;y+=step)for(int x=step;x<w-step;x+=step){
   int xx=x+sh.dx,yy=y+sh.dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
   double a=luma(ref.getPixel(x,y)),pred=a*gain;if(a<.015||a>.85)continue;eligible++;
   if(pred<.025||pred>.78)continue;
   double b=luma(other.getPixel(xx,yy));int tile=(x>=w/2?1:0)+(y>=h/2?2:0);
   n++;seen[tile]++;
   if(Math.abs(a-b/gain)>.04+.32*a){bad++;rejected[tile]++;}
  }
  if(n<100||n<eligible*.25||bad/(double)n>=.16)return false;
  int supported=0;for(int i=0;i<4;i++){if(seen[i]>=20){supported++;if(rejected[i]/(double)seen[i]>=.25)return false;}}
  return supported>=3;
 }
 // A JPEG bracket is not a linear sensor exposure: tone mapping and clipping
 // can invalidate the global residual test even after sound registration.
 // Permit a partial merge only with distributed, locally usable evidence.
 static final class Agreement {
  int eligible, samples, good, supported; boolean accepted;
  String detail(){return String.format(java.util.Locale.US,"usable %d/%d, coverage %d/%d, regions %d/4",good,samples,samples,eligible,supported);}
 }
 // Fit a bounded brightness-dependent dark JPEG exposure response on one
 // half of the sample grid; validate on the other half before fusion.
 static final class DarkCurve {
  static final double[] KNOTS={.06,.12,.22,.36,.55,.75};
  final double[] gains; DarkCurve(double[] gains){this.gains=gains;}
  double at(double l){
   if(l<=KNOTS[0])return gains[0];
   for(int i=1;i<KNOTS.length;i++)if(l<=KNOTS[i]){
    double t=(l-KNOTS[i-1])/(KNOTS[i]-KNOTS[i-1]);
    return gains[i-1]+t*(gains[i]-gains[i-1]);
   }return gains[gains.length-1];
  }
 }
 static DarkCurve fitDarkCurve(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh){
  int w=ref.getWidth(),h=ref.getHeight(),step=Math.max(2,Math.min(w,h)/120);
  int bins=DarkCurve.KNOTS.length,cap=(w/step+1)*(h/step+1);
  double[][] ratios=new double[bins][cap];int[] count=new int[bins];
  for(int y=step;y<h-step;y+=step)for(int x=step;x<w-step;x+=step){
   if(((x/step+y/step)&1)!=0)continue;
   int xx=x+sh.dx,yy=y+sh.dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
   double l=luma(ref.getPixel(x,y)),b=luma(other.getPixel(xx,yy));
   if(l<.025||l>.78||l*gain<.035||l*gain>.75||b<.015||b>.92)continue;
   int k=0;while(k+1<bins&&l>(DarkCurve.KNOTS[k]+DarkCurve.KNOTS[k+1])*.5)k++;
   ratios[k][count[k]++]=b/l;
  }
  double[] values=new double[bins];java.util.Arrays.fill(values,gain);int supported=0;
  for(int k=0;k<bins;k++){
   int n=count[k];if(n<50)continue;
   java.util.Arrays.sort(ratios[k],0,n);double med=ratios[k][n/2];
   if(med<gain*.70||med>gain*1.30||ratios[k][(n*3)/4]-ratios[k][n/4]>gain*.50)continue;
   values[k]=Math.max(gain*.80,Math.min(gain*1.20,med));supported++;
  }
  return supported>=2?new DarkCurve(values):null;
 }
 static Agreement partialAgreement(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh){
  return partialAgreement(ref,other,gain,sh,null);
 }
 static Agreement partialAgreement(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh,DarkCurve curve){
  Agreement a=new Agreement();int w=ref.getWidth(),h=ref.getHeight(),step=Math.max(2,Math.min(w,h)/120);
  int[] seen=new int[4],good=new int[4];
  for(int y=step;y<h-step;y+=step)for(int x=step;x<w-step;x+=step){
   int xx=x+sh.dx,yy=y+sh.dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
   if(curve!=null&&((x/step+y/step)&1)==0)continue;
   double l=luma(ref.getPixel(x,y)),localGain=curve==null?gain:curve.at(l),pred=l*gain;if(l<.025||l>.78)continue;a.eligible++;
   if(pred<.035||pred>.75)continue;
   double b=luma(other.getPixel(xx,yy));int tile=(x>=w/2?1:0)+(y>=h/2?2:0);
   a.samples++;seen[tile]++;
   if(b>=.015&&b<=.92&&Math.abs(l-b/localGain)<=.04+.30*l){a.good++;good[tile]++;}
  }
  boolean regionsOk=true;for(int i=0;i<4;i++){if(seen[i]>=25){a.supported++;if(good[i]<seen[i]*.55)regionsOk=false;}}
  a.accepted=a.samples>=120&&a.samples>=a.eligible*.25&&a.good>=a.samples*.70&&a.supported>=3&&regionsOk;
  return a;
 }
 // Regional recovery is intentionally dark-only. Require two independent
 // checkerboard sample sets to pass in each tile before admitting any pixels.
 static final class RegionalDark {
  static final int N=6;
  final boolean[] safe=new boolean[N*N]; int tiles, heldGood;
  double weightAt(int x,int y,int w,int h){
   double gx=x*N/(double)w,gy=y*N/(double)h;
   int tx=Math.min(N-1,(int)gx),ty=Math.min(N-1,(int)gy);
   if(!safe[ty*N+tx])return 0;
   double fx=gx-tx,fy=gy-ty,fade=1;
   if(tx==0||!safe[ty*N+tx-1])fade=Math.min(fade,fx*8);
   if(tx==N-1||!safe[ty*N+tx+1])fade=Math.min(fade,(1-fx)*8);
   if(ty==0||!safe[(ty-1)*N+tx])fade=Math.min(fade,fy*8);
   if(ty==N-1||!safe[(ty+1)*N+tx])fade=Math.min(fade,(1-fy)*8);
   return Math.max(0,Math.min(1,fade));
  }
 }
 static RegionalDark regionalDark(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh){return regionalDark(ref,other,gain,sh,null);}
 static RegionalDark regionalDark(Bitmap ref,Bitmap other,double gain,NightStack.Shift sh,DarkCurve curve){
  int w=ref.getWidth(),h=ref.getHeight(),step=Math.max(2,Math.min(w,h)/160),n=RegionalDark.N;
  int[][] seen=new int[2][n*n],good=new int[2][n*n];
  for(int y=step;y<h-step;y+=step)for(int x=step;x<w-step;x+=step){
   int xx=x+sh.dx,yy=y+sh.dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
   double l=luma(ref.getPixel(x,y)),pred=l*gain;
   if(l<.025||l>.78||pred<.035||pred>.75)continue;
   int tile=(y*n/h)*n+x*n/w,fold=(x/step+y/step)&1;
   seen[fold][tile]++;
   double b=luma(other.getPixel(xx,yy));
   double localGain=curve==null?gain:curve.at(l);
   if(b>=.015&&b<=.92&&Math.abs(l-b/localGain)<=.035+.26*l)good[fold][tile]++;
  }
  RegionalDark result=new RegionalDark();int quadrants=0;
  for(int i=0;i<n*n;i++){
   if(seen[0][i]<25||seen[1][i]<25||good[0][i]<.82*seen[0][i]||good[1][i]<.82*seen[1][i])continue;
   result.safe[i]=true;result.tiles++;result.heldGood+=good[1][i];
   int quadrant=(i%n>=n/2?1:0)+(i/n>=n/2?2:0);quadrants|=1<<quadrant;
  }
  return result.tiles>=3&&result.heldGood>=200&&Integer.bitCount(quadrants)>=2?result:null;
 }
 static double weight(int c){return weightLuma(PhotoStudio.lum(c));}
 static double weightLuma(double encodedLuma){double l=encodedLuma/255.0;return Math.max(.002,1-2*Math.abs(l-.5));}
 static void encodedRow(int[] pixels,double[] luma){for(int x=0;x<pixels.length;x++)luma[x]=PhotoStudio.lum(pixels[x]);}
 static double mix(int x,int y,int z,double wa,double wb,double wc,double gb,double gc,double denom){return (wa*LIN[x]+wb*LIN[y]/gb+wc*LIN[z]/gc)/denom;}
 // HDR registration uses log-luminance gradients rather than raw JPEG brightness.
 // Registration-only low-pass pyramid. A direct bilinear resize from a full
 // JPEG to a 180px grid samples too few source pixels and can alias fine texture.
 // Repeated near-half reductions approximate an area filter; preserve the
 // original capture and the existing alignment/scene rejection thresholds.
 static Bitmap alignmentScale(Bitmap src,int w,int h){
  Bitmap cur=src;
  try{
   while(cur.getWidth()>2*w||cur.getHeight()>2*h){
    int nw=Math.max(w,(cur.getWidth()+1)/2),nh=Math.max(h,(cur.getHeight()+1)/2);
    Bitmap next=Bitmap.createScaledBitmap(cur,nw,nh,true);
    if(cur!=src&&cur!=next)cur.recycle();cur=next;
   }
   Bitmap out=Bitmap.createScaledBitmap(cur,w,h,true);
   if(cur!=src&&cur!=out)cur.recycle();
   cur=src;
   return out;
  }finally{if(cur!=src&&!cur.isRecycled())cur.recycle();}
 }
 static final class Grid {
  final int w,h;final float[] gx,gy;final boolean[] valid;
  Grid(Bitmap src,int max){double scale=Math.min(1,max/(double)Math.max(src.getWidth(),src.getHeight()));w=Math.max(3,(int)Math.round(src.getWidth()*scale));h=Math.max(3,(int)Math.round(src.getHeight()*scale));
   Bitmap small=alignmentScale(src,w,h);int[] pixels=new int[w*h];try{small.getPixels(pixels,0,w,0,0,w,h);}finally{if(small!=src)small.recycle();}
   float[] log=new float[pixels.length];double[] linear=new double[pixels.length];gx=new float[pixels.length];gy=new float[pixels.length];valid=new boolean[pixels.length];
   for(int i=0;i<pixels.length;i++){linear[i]=luma(pixels[i]);log[i]=(float)Math.log(.005+linear[i]);}
   for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){int i=y*w+x;double l=linear[i];valid[i]=l>.009&&l<.93&&linear[i-1]<.96&&linear[i+1]<.96&&linear[i-w]<.96&&linear[i+w]<.96;gx[i]=log[i+1]-log[i-1];gy[i]=log[i+w]-log[i-w];}
  }
 }
 // Cache only within one registration/merge operation, never across captures.
 static final class GridPyramid {
  final Bitmap source; Grid g180,g256,g540,g1080;
  GridPyramid(Bitmap source){this.source=source;}
  Grid at(int max){switch(max){case 180:if(g180==null)g180=new Grid(source,max);return g180;case 256:if(g256==null)g256=new Grid(source,max);return g256;case 540:if(g540==null)g540=new Grid(source,max);return g540;case 1080:if(g1080==null)g1080=new Grid(source,max);return g1080;default:throw new IllegalArgumentException("Unsupported grid size");}}
 }
 static final class Match {int x,y;double score=-2;}
 static Match search(Grid a,Grid b,int cx,int cy,int radius){
  Match m=new Match();int stride=Math.max(a.w,a.h)>800?3:2;
  // Use a common overlap rectangle for all candidates, independently per axis.
  int left=Math.max(1,1-cx+radius),right=Math.min(a.w-1,b.w-1-cx-radius);
  int top=Math.max(1,1-cy+radius),bottom=Math.min(a.h-1,b.h-1-cy-radius);
  for(int dy=cy-radius;dy<=cy+radius;dy++)for(int dx=cx-radius;dx<=cx+radius;dx++){double cross=0,na=0,nb=0;int n=0;
   for(int y=top;y<bottom;y+=stride)for(int x=left;x<right;x+=stride){int i=y*a.w+x,j=(y+dy)*b.w+x+dx;if(!a.valid[i]||!b.valid[j])continue;double ax=a.gx[i],ay=a.gy[i],bx=b.gx[j],by=b.gy[j];cross+=ax*bx+ay*by;na+=ax*ax+ay*ay;nb+=bx*bx+by*by;n++;}
   if(n<80||na/n<.0005||nb/n<.0005)continue;double v=cross/Math.sqrt(na*nb)-.0003*(Math.abs(dx)+Math.abs(dy));if(v>m.score){m.score=v;m.x=dx;m.y=dy;}
  }return m;
 }
 static NightStack.Shift alignHdr(Bitmap a,Bitmap b){return alignHdr(new GridPyramid(a),new GridPyramid(b));}
 static NightStack.Shift alignHdr(GridPyramid ap,GridPyramid bp){return alignHdr(ap,bp,new StringBuilder());}
 static NightStack.Shift alignHdr(GridPyramid ap,GridPyramid bp,StringBuilder diagnostic){
  Bitmap a=ap.source,b=bp.source;
  Grid p=ap.at(180),q=bp.at(180);int radius=Math.min(12,Math.min(p.w,p.h)/7);Match coarse=search(p,q,0,0,radius);
  diagnostic.append(String.format(java.util.Locale.US,"AA log180 %.2f (%d,%d)",coarse.score,coarse.x,coarse.y));
  if(coarse.score>=.43&&Math.abs(coarse.x)<radius&&Math.abs(coarse.y)<radius){
   NightStack.Shift first=refine(ap,bp,coarse.x*a.getWidth()/(double)p.w,coarse.y*a.getHeight()/(double)p.h,.45);if(first!=null){diagnostic.append("; primary");return first;}diagnostic.append("; primary refinement rejected");
  }
  // Alternate scale for weak or clipped gradients. Require reciprocal agreement
  // before allowing the existing exposure and scene-consistency checks to run.
  Grid p2=ap.at(256),q2=bp.at(256);int r2=Math.min(18,Math.min(p2.w,p2.h)/7);
  Match f=search(p2,q2,0,0,r2),rev=search(q2,p2,0,0,r2);
  diagnostic.append(String.format(java.util.Locale.US,"; log256 %.2f/%.2f (%d,%d)/(%d,%d)",f.score,rev.score,f.x,f.y,rev.x,rev.y));
  if(f.score<.38||rev.score<.38||Math.abs(f.x)==r2||Math.abs(f.y)==r2||Math.abs(rev.x)==r2||Math.abs(rev.y)==r2||Math.abs(f.x+rev.x)>1||Math.abs(f.y+rev.y)>1)return rawRecovery(a,b,diagnostic);
  NightStack.Shift forward=refine(ap,bp,f.x*a.getWidth()/(double)p2.w,f.y*a.getHeight()/(double)p2.h,.40);
  NightStack.Shift backward=refine(bp,ap,rev.x*b.getWidth()/(double)q2.w,rev.y*b.getHeight()/(double)q2.h,.40);
  int tolerance=Math.max(2,(int)Math.ceil(Math.max(a.getWidth(),a.getHeight())/540.0));
  if(forward==null||backward==null||Math.abs(forward.dx+backward.dx)>tolerance||Math.abs(forward.dy+backward.dy)>tolerance){diagnostic.append("; log refinement rejected");NightStack.Shift seeded=seededRawRecovery(a,b,f.x*a.getWidth()/(double)p2.w,f.y*a.getHeight()/(double)p2.h,rev.x*b.getWidth()/(double)q2.w,rev.y*b.getHeight()/(double)q2.h,diagnostic);return seeded!=null?seeded:rawRecovery(a,b,diagnostic);}
  diagnostic.append("; reciprocal log");return forward;
 }
 // Alternate encoded-luma gradient correlation: insensitive to uniform contrast
 // scale; JPEG tone curves may favor it over log-linear gradients. Existing HDR
 // gain, spatial agreement and per-pixel fusion gates remain mandatory.
 // Use the independently agreed log coarse seeds to search raw gradients locally.
 // Both fine stages still require strong raw matches and reciprocal consistency.
 static NightStack.Shift seededRawRecovery(Bitmap a,Bitmap b,double fx,double fy,double rx,double ry,StringBuilder diagnostic){
  NightStack.Shift f=NightStack.rawRefine(a,b,fx,fy,540,6,.55),r=NightStack.rawRefine(b,a,rx,ry,540,6,.55);
  int tol=Math.max(2,(int)Math.ceil(Math.max(a.getWidth(),a.getHeight())/540.0));
  if(f==null||r==null||Math.abs(f.dx+r.dx)>tol*2||Math.abs(f.dy+r.dy)>tol*2){diagnostic.append("; seeded raw fine rejected");return null;}
  NightStack.Shift u=NightStack.rawRefine(a,b,f.dx,f.dy,1080,3,.55),v=NightStack.rawRefine(b,a,r.dx,r.dy,1080,3,.55);
  if(u==null||v==null||Math.abs(u.dx+v.dx)>tol||Math.abs(u.dy+v.dy)>tol){diagnostic.append("; seeded raw reciprocal rejected");return null;}
  diagnostic.append("; seeded reciprocal raw");return u;
 }
 static NightStack.Shift rawRecovery(Bitmap a,Bitmap b,StringBuilder diagnostic){
  NightStack.Shift f=NightStack.rawRefine(a,b,0,0,256,16,.55);
  NightStack.Shift r=NightStack.rawRefine(b,a,0,0,256,16,.55);
  if(f==null||r==null){diagnostic.append("; raw coarse rejected");return null;}
  int coarseTol=Math.max(2,(int)Math.ceil(Math.max(a.getWidth(),a.getHeight())/256.0*1.5));
  if(Math.abs(f.dx+r.dx)>coarseTol||Math.abs(f.dy+r.dy)>coarseTol){diagnostic.append("; raw coarse reciprocal mismatch");return null;}
  NightStack.Shift ff=NightStack.rawRefine(a,b,f.dx,f.dy,540,5,.55);
  NightStack.Shift rr=NightStack.rawRefine(b,a,r.dx,r.dy,540,5,.55);
  if(ff==null||rr==null){diagnostic.append("; raw fine rejected");return null;}
  NightStack.Shift u=NightStack.rawRefine(a,b,ff.dx,ff.dy,1080,3,.55);
  NightStack.Shift v=NightStack.rawRefine(b,a,rr.dx,rr.dy,1080,3,.55);
  int tol=Math.max(2,(int)Math.ceil(Math.max(a.getWidth(),a.getHeight())/540.0));
  if(u==null||v==null||Math.abs(u.dx+v.dx)>tol||Math.abs(u.dy+v.dy)>tol){diagnostic.append("; raw fine reciprocal mismatch");return null;}
  diagnostic.append("; reciprocal raw");return u;
 }
 // Fine registration in two stages. A weak fine match is rejected rather than blurring the stack.
 static NightStack.Shift refine(Bitmap a,Bitmap b,double dx,double dy,double minimum){return refine(new GridPyramid(a),new GridPyramid(b),dx,dy,minimum);}
 static NightStack.Shift refine(GridPyramid ap,GridPyramid bp,double dx,double dy,double minimum){
  Bitmap a=ap.source,b=bp.source;
  Grid f=ap.at(540),g=bp.at(540);int cx=(int)Math.round(dx*f.w/a.getWidth()),cy=(int)Math.round(dy*f.h/a.getHeight());Match fine=search(f,g,cx,cy,5);if(fine.score<minimum)return null;
  Grid u=ap.at(1080),v=bp.at(1080);int ux=(int)Math.round(fine.x*u.w/(double)f.w),uy=(int)Math.round(fine.y*u.h/(double)f.h);Match ultra=search(u,v,ux,uy,2);
  if(ultra.score>=minimum)return new NightStack.Shift((int)Math.round(ultra.x*a.getWidth()/(double)u.w),(int)Math.round(ultra.y*a.getHeight()/(double)u.h));
  return new NightStack.Shift((int)Math.round(fine.x*a.getWidth()/(double)f.w),(int)Math.round(fine.y*a.getHeight()/(double)f.h));
 }
 static final class HdrResult {final Bitmap image;final int frames;final String detail;HdrResult(Bitmap image,int frames,String detail){this.image=image;this.frames=frames;this.detail=detail;}}
 static final class Bracket {NightStack.Shift shift;double gain=1;boolean partial;DarkCurve curve;RegionalDark regional;String reason="missing";boolean valid(){return shift!=null;}}
 static Bracket check(GridPyramid ap,Bitmap b,double ev,boolean dark){
  Bitmap a=ap.source;
  Bracket r=new Bracket();if(b==null||a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight()){r.reason="missing or different dimensions";return r;}
  StringBuilder alignment=new StringBuilder();NightStack.Shift shift=alignHdr(ap,new GridPyramid(b),alignment);if(shift==null){r.reason="alignment rejected ("+alignment+")";return r;}
  double gb=gain(a,b,Math.pow(2,ev),shift);if(!Double.isFinite(gb)){r.reason="exposure gain unreliable ("+alignment+")";return r;}
  if(dark?gb>=.94:gb<=1.06){r.reason=String.format(java.util.Locale.US,"insufficient exposure change (%.2fx)",gb);return r;}
  boolean standard=stable(a,b,gb,shift);
  boolean reliableDark=!standard&&dark&&stableDarkReliable(a,b,gb,shift);
  Agreement partial=null;
  if(!standard&&!reliableDark){
   partial=partialAgreement(a,b,gb,shift);
   if(!partial.accepted&&dark){
    DarkCurve candidate=fitDarkCurve(a,b,gb,shift);
    if(candidate!=null){
     Agreement held=partialAgreement(a,b,gb,shift,candidate);
     Agreement baseline=partialAgreement(a,b,gb,shift,new DarkCurve(new double[]{gb,gb,gb,gb,gb,gb}));
     if(held.accepted&&held.good/(double)Math.max(1,held.samples)>=baseline.good/(double)Math.max(1,baseline.samples)+.03){partial=held;r.curve=candidate;}
    }
   }
   if(!partial.accepted&&dark){
    r.regional=regionalDark(a,b,gb,shift);
    if(r.regional==null){
     // Fit on one checkerboard fold; regionalDark still requires both folds
     // to pass its original tile gates, including the independent held-out fold.
     DarkCurve candidate=fitDarkCurve(a,b,gb,shift);
     if(candidate!=null){RegionalDark recovered=regionalDark(a,b,gb,shift,candidate);
      if(recovered!=null&&recovered.tiles>=4&&recovered.heldGood>=250){r.regional=recovered;r.curve=candidate;}
     }
    }
   }
   if(!partial.accepted&&r.regional==null){r.reason=String.format(java.util.Locale.US,"scene disagreement (%.2fx; %s; %s)",gb,partial.detail(),alignment);return r;}
  }
  r.shift=shift;r.gain=gb;r.partial=partial!=null;r.reason=String.format(java.util.Locale.US,"accepted %.2fx shift %d,%d",gb,shift.dx,shift.dy)+(r.regional!=null?(r.curve!=null?" (tone-aware regional recovery; ":" (regional recovery; ")+r.regional.tiles+"/36 tiles; held good "+r.regional.heldGood+")":reliableDark?" (reliable dark samples)":partial!=null?(r.curve!=null?" (tone-aware partial; ":" (partial agreement; ")+partial.detail()+")":"")+" ["+alignment+"]";return r;
 }
 static Bitmap merge(Bitmap a,Bitmap b,Bitmap c,double lowEv,double highEv){return mergeDetailed(a,b,c,lowEv,highEv).image;}
 static HdrResult mergeDetailed(Bitmap a,Bitmap b,Bitmap c,double lowEv,double highEv){
  int w=a.getWidth(),h=a.getHeight();GridPyramid reference=new GridPyramid(a);Bracket dark=check(reference,b,lowEv,true),light=check(reference,c,highEv,false);
  // Release the cached registration grids before allocating the fused bitmap.
  reference=null;
  NightStack.Shift sb=dark.shift,sc=light.shift;double gb=dark.gain,gc=light.gain;
  String detail="Dark: "+dark.reason+"; light: "+light.reason;
  if(sb==null&&sc==null)return new HdrResult(null,1,detail);
  int usedB=0,usedC=0,chromaGuarded=0;
  Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);int[] aa=new int[w],bb=new int[w],cc=new int[w],rr=new int[w],prev=new int[w],next=new int[w];
  a.getPixels(aa,0,w,0,0,w,1);System.arraycopy(aa,0,prev,0,w);a.getPixels(next,0,w,0,Math.min(1,h-1),w,1);
  // Reuse encoded reference luminance across the three rolling rows.
  double[] aY=new double[w],prevY=new double[w],nextY=new double[w];encodedRow(aa,aY);System.arraycopy(aY,0,prevY,0,w);encodedRow(next,nextY);
  for(int y=0;y<h;y++){boolean bv=sb!=null&&y+sb.dy>=0&&y+sb.dy<h,cv=sc!=null&&y+sc.dy>=0&&y+sc.dy<h;if(bv)b.getPixels(bb,0,w,0,y+sb.dy,w,1);if(cv)c.getPixels(cc,0,w,0,y+sc.dy,w,1);
   for(int x=0;x<w;x++){int p=aa[x],bx=sb==null?-1:x+sb.dx,cx=sc==null?-1:x+sc.dx;boolean validB=bv&&bx>=0&&bx<w,validC=cv&&cx>=0&&cx<w;int q=validB?bb[bx]:p,r=validC?cc[cx]:p;double l=luma(p),qL=validB?luma(q):l,rL=validC?luma(r):l,localGb=dark.curve==null?gb:dark.curve.at(l),wa=weightLuma(aY[x]),wb=validB?weight(q):0,wc=validC?weight(r):0;
    // Cache linear luminance and normalized exposures; keep all rejection thresholds unchanged.
    double qNorm=qL/localGb,rNorm=rL/gc;
    // Prefer reference when local exposures disagree; preserve moving objects.
    if(l>.02&&l<.85){if(Math.abs(l-qNorm)>.045+.34*l)wb=0;if(Math.abs(l-rNorm)>.045+.34*l)wc=0;}
    // Partial brackets may contribute only where the reference can verify agreement.
    // Retain the conservative base image in clipped, very dark, or moving regions.
    if(dark.partial&&(l<.025||l>.78||l*gb<.035||l*gb>.75||qL<.015||qL>.92||Math.abs(l-qNorm)>.04+.30*l))wb=0;
    if(light.partial&&(l<.025||l>.78||l*gc<.035||l*gc>.75||rL<.015||rL>.92||Math.abs(l-rNorm)>.04+.30*l))wc=0;
    if(dark.partial)wb*=dark.curve==null?.65:.45;if(light.partial)wc*=.65;
    if(dark.regional!=null){
     if(Math.abs(l-qNorm)>.035+.26*l)wb=0;
     else wb*=.55*dark.regional.weightAt(x,y,w,h);
    }
    // The dark frame is useful for highlight recovery, not noisy near-black shadows.
    if(wb>0)wb*=Math.max(0,Math.min(1,(l*localGb-.012)/.035));
    // Anchor well-exposed texture to the reference to limit blur from residual registration error.
    if(l>.035&&l<.72){double horizontal=Math.abs(aY[Math.max(0,x-1)]-aY[Math.min(w-1,x+1)]);double vertical=Math.abs(prevY[x]-nextY[x]);double protect=Math.max(0,Math.min(1,(Math.max(horizontal,vertical)-7)/23));double exposed=Math.min(1,Math.min((l-.035)/.065,(.72-l)/.12));wa*=1+2.75*protect*exposed;double edgeGuard=1-.42*protect*exposed;wb*=edgeGuard;wc*=edgeGuard;}if(wb>.025)usedB++;if(wc>.025)usedC++;
    double den=wa+wb+wc,red=mix(Color.red(p),Color.red(q),Color.red(r),wa,wb,wc,localGb,gc,den),green=mix(Color.green(p),Color.green(q),Color.green(r),wa,wb,wc,localGb,gc,den),blue=mix(Color.blue(p),Color.blue(q),Color.blue(r),wa,wb,wc,localGb,gc,den);
    double lum=.2126*red+.7152*green+.0722*blue;
    double shoulder=Math.max(0,lum-.5);double mapped=lum-shoulder+shoulder/(1+.80*shoulder)+.10*Math.sqrt(Math.max(0,lum))*(1-lum)*(1-lum);double scale=mapped/Math.max(.0001,lum);
    // Preserve the base JPEG's chromaticity where it is reliable. Brackets
    // still determine luminance; large exposure-dependent hue shifts are
    // pulled toward the base, never toward a gray-world or fixed skin target.
    // Leave clipped highlights and very dark base pixels to bracket recovery.
    if((wb>.025||wc>.025)&&l>.025&&l<.78&&lum>.0001){
     int pr=Color.red(p),pg=Color.green(p),pb=Color.blue(p);
     int peak=Math.max(pr,Math.max(pg,pb));
     if(peak<248){
      double br=LIN[pr],bg=LIN[pg],bl=LIN[pb],baseSum=br+bg+bl,fusedSum=red+green+blue;
      if(baseSum>.0001&&fusedSum>.0001){
       double drift=Math.max(Math.abs(red/fusedSum-br/baseSum),Math.max(Math.abs(green/fusedSum-bg/baseSum),Math.abs(blue/fusedSum-bl/baseSum)));
       double confidence=Math.max(0,Math.min(1,Math.min((l-.025)/.045,(248-peak)/18.0)));
       double t=Math.min(.80,Math.max(0,(drift-.045)/.12)*.80)*confidence;
       double ratio=lum/l;
       // Do not anchor to a color that would itself clip after tone mapping.
       if(t>0&&Math.max(br,Math.max(bg,bl))*ratio*scale<=1){
        red+=(br*ratio-red)*t;green+=(bg*ratio-green)*t;blue+=(bl*ratio-blue)*t;
        chromaGuarded++;
       }
      }
     }
    }
    rr[x]=Color.rgb(srgb(red*scale),srgb(green*scale),srgb(blue*scale));
   }out.setPixels(rr,0,w,0,y,w,1);int[] tmp=prev;prev=aa;aa=next;next=tmp;double[] tmpY=prevY;prevY=aY;aY=nextY;nextY=tmpY;if(y+1<h){a.getPixels(next,0,w,0,Math.min(h-1,y+2),w,1);encodedRow(next,nextY);}
  }int frames=1+(usedB>0?1:0)+(usedC>0?1:0);if(frames==1){out.recycle();return new HdrResult(null,1,detail+"; all pixels rejected");}return new HdrResult(out,frames,detail+"; contributed pixels dark="+usedB+", light="+usedC+"; base chroma guarded="+chromaGuarded);
 }
}
