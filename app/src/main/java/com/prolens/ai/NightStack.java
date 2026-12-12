package com.prolens.ai;
import android.graphics.Bitmap;
import android.graphics.Color;
final class NightStack {
 static final class Result {final Bitmap image;final int frames;Result(Bitmap b,int n){image=b;frames=n;}}
 static final class Shift {final int dx,dy;Shift(int x,int y){dx=x;dy=y;}}
 // Translation-only registration on downsampled luminance gradients. Reject poor matches.
 static Shift align(Bitmap a,Bitmap b){return align(a,b,new StringBuilder());}
 static Shift align(Bitmap a,Bitmap b,StringBuilder diagnostic){
  if(b==null||a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight()){diagnostic.append("missing/different dimensions");return null;}
  int w=a.getWidth(),h=a.getHeight(),tw=Math.max(32,(int)Math.round(w*180.0/Math.max(w,h))),th=Math.max(32,(int)Math.round(h*180.0/Math.max(w,h)));
  Bitmap aa=SceneProcessor.alignmentScale(a,tw,th),bb=SceneProcessor.alignmentScale(b,tw,th);
  try{
   int[] ap=new int[tw*th],bp=new int[tw*th];aa.getPixels(ap,0,tw,0,0,tw,th);bb.getPixels(bp,0,tw,0,0,tw,th);
   float[] ax=new float[ap.length],ay=new float[ap.length],bx=new float[ap.length],by=new float[ap.length];double texture=0;
   for(int y=1;y<th-1;y++)for(int x=1;x<tw-1;x++){int i=y*tw+x;ax[i]=(float)(PhotoStudio.lum(ap[i+1])-PhotoStudio.lum(ap[i-1]));ay[i]=(float)(PhotoStudio.lum(ap[i+tw])-PhotoStudio.lum(ap[i-tw]));bx[i]=(float)(PhotoStudio.lum(bp[i+1])-PhotoStudio.lum(bp[i-1]));by[i]=(float)(PhotoStudio.lum(bp[i+tw])-PhotoStudio.lum(bp[i-tw]));texture+=ax[i]*ax[i]+ay[i]*ay[i];}
   if(texture/Math.max(1,(tw-2)*(th-2))<4){diagnostic.append("low texture; ");return recover(a,b,diagnostic);}
   int range=Math.min(9,Math.min(tw,th)/6),margin=range+2,dx=0,dy=0;double best=-2;
   for(int sy=-range;sy<=range;sy++)for(int sx=-range;sx<=range;sx++){double cross=0,na=0,nb=0;
    for(int y=margin;y<th-margin;y+=2)for(int x=margin;x<tw-margin;x+=2){int i=y*tw+x,j=(y+sy)*tw+x+sx;cross+=ax[i]*bx[j]+ay[i]*by[j];na+=ax[i]*ax[i]+ay[i]*ay[i];nb+=bx[j]*bx[j]+by[j]*by[j];}
    double score=cross/Math.sqrt(Math.max(1,na*nb));if(score>best){best=score;dx=sx;dy=sy;}
   }
   diagnostic.append(String.format(java.util.Locale.US,"AA raw180 %.2f (%d,%d); ",best,dx,dy));
   if(best<.48||Math.abs(dx)==range||Math.abs(dy)==range)return recover(a,b,diagnostic);
   double fx=dx*w/(double)tw,fy=dy*h/(double)th;
   Shift standard=SceneProcessor.refine(a,b,fx,fy,.48);
   if(verified(a,b,standard)){diagnostic.append("log refinement accepted");return standard;}
   diagnostic.append("log refinement/photometric check rejected; ");
   // Same-exposure JPEG bursts can have weak log gradients. Retry using
   // ordinary luma gradients and independently check photometric agreement.
   Shift fine=rawRefine(a,b,fx,fy,540,5,.55);
   if(fine==null)return recover(a,b,diagnostic);
   Shift ultra=rawRefine(a,b,fine.dx,fine.dy,1080,3,.50);
   if(verified(a,b,ultra)){diagnostic.append("raw ultra accepted");return ultra;}
   if(verified(a,b,fine)){diagnostic.append("raw fine accepted");return fine;}
   return recover(a,b,diagnostic);
  }finally{if(aa!=a)aa.recycle();if(bb!=b)bb.recycle();}
 }
 static Shift recover(Bitmap a,Bitmap b,StringBuilder diagnostic){
  Shift alt=SceneProcessor.alignHdr(new SceneProcessor.GridPyramid(a),new SceneProcessor.GridPyramid(b),diagnostic);
  if(alt==null)return null;
  if(!verified(a,b,alt,diagnostic)){diagnostic.append("; photometric check rejected");return null;}
  diagnostic.append("; photometric check accepted");return alt;
 }
 // Anti-aliased raw-luma gradient refinement. HDR additionally validates exposure and scene agreement.
 static Shift rawRefine(Bitmap a,Bitmap b,double dx,double dy,int size,int radius,double minimum){
  int w=a.getWidth(),h=a.getHeight(),tw=Math.max(3,(int)Math.round(w*Math.min(1,size/(double)Math.max(w,h)))),th=Math.max(3,(int)Math.round(h*Math.min(1,size/(double)Math.max(w,h))));
  Bitmap aa=SceneProcessor.alignmentScale(a,tw,th),bb=SceneProcessor.alignmentScale(b,tw,th);
  try{
   int n=tw*th;int[] p=new int[n],q=new int[n];aa.getPixels(p,0,tw,0,0,tw,th);bb.getPixels(q,0,tw,0,0,tw,th);
   float[] ax=new float[n],ay=new float[n],bx=new float[n],by=new float[n];
   for(int i=0;i<n;i++){p[i]=(int)Math.round(PhotoStudio.lum(p[i]));q[i]=(int)Math.round(PhotoStudio.lum(q[i]));}
   for(int y=1;y<th-1;y++)for(int x=1;x<tw-1;x++){int i=y*tw+x;ax[i]=p[i+1]-p[i-1];ay[i]=p[i+tw]-p[i-tw];bx[i]=q[i+1]-q[i-1];by[i]=q[i+tw]-q[i-tw];}
   int cx=(int)Math.round(dx*tw/w),cy=(int)Math.round(dy*th/h),bestX=0,bestY=0;
   int left=Math.max(1,1-cx+radius),right=Math.min(tw-1,tw-1-cx-radius),top=Math.max(1,1-cy+radius),bottom=Math.min(th-1,th-1-cy-radius);
   double best=-2;int stride=size>600?4:3;
   for(int sy=cy-radius;sy<=cy+radius;sy++)for(int sx=cx-radius;sx<=cx+radius;sx++){
    double cross=0,na=0,nb=0;int count=0;
    for(int y=top;y<bottom;y+=stride)for(int x=left;x<right;x+=stride){int i=y*tw+x,j=(y+sy)*tw+x+sx;cross+=ax[i]*bx[j]+ay[i]*by[j];na+=ax[i]*ax[i]+ay[i]*ay[i];nb+=bx[j]*bx[j]+by[j]*by[j];count++;}
    if(count<100||na/count<2||nb/count<2)continue;
    double score=cross/Math.sqrt(na*nb)-.0005*(Math.abs(sx-cx)+Math.abs(sy-cy));if(score>best){best=score;bestX=sx;bestY=sy;}
   }
   if(best<minimum||Math.abs(bestX-cx)==radius||Math.abs(bestY-cy)==radius)return null;
   return new Shift((int)Math.round(bestX*w/(double)tw),(int)Math.round(bestY*h/(double)th));
  }finally{if(aa!=a)aa.recycle();if(bb!=b)bb.recycle();}
 }
 static boolean verified(Bitmap a,Bitmap b,Shift s){return verified(a,b,s,null);}
 static boolean verified(Bitmap a,Bitmap b,Shift s,StringBuilder diagnostic){
  if(s==null)return false;
  int w=a.getWidth(),h=a.getHeight(),step=Math.max(4,Math.min(w,h)/100),n=0,bad=0;double error=0;
  if(Math.abs(s.dx)>w*.12||Math.abs(s.dy)>h*.12)return false;
  // Read scanlines in bulk rather than crossing JNI for every sampled pixel.
  int cap=(w/step+1)*(h/step+1);
  float[] base=new float[cap],delta=new float[cap];byte[] tile=new byte[cap];
  int[] hist=new int[511],ar=new int[w],br=new int[w];
  for(int y=step;y<h-step;y+=step){int yy=y+s.dy;if(yy<0||yy>=h)continue;
   a.getPixels(ar,0,w,0,y,w,1);b.getPixels(br,0,w,0,yy,w,1);
   for(int x=step;x<w-step;x+=step){int xx=x+s.dx;if(xx<0||xx>=w)continue;
    double l=PhotoStudio.lum(ar[x]),m=PhotoStudio.lum(br[xx]),d=m-l;if(l<5||l>250)continue;
    base[n]=(float)l;delta[n]=(float)d;tile[n]=(byte)(Math.min(3,y*4/h)*4+Math.min(3,x*4/w));
    hist[Math.max(0,Math.min(510,(int)Math.round(d)+255))]++;n++;error+=Math.abs(d);if(Math.abs(d)>12+.12*l)bad++;
   }
  }
  if(diagnostic!=null&&n>0)diagnostic.append(String.format(java.util.Locale.US,"; photometric MAE %.2f/13.00, outliers %.1f%%/18.0%%, samples %d, shift %d,%d",error/n,100.0*bad/n,n,s.dx,s.dy));
  if(n<100)return false;
  double mae=error/n,rawBad=bad/(double)n;
  if(mae<=13&&rawBad<.18)return true;
  // Rescue only marginal failures explained by a small, coherent luma offset.
  // Large disagreements, inconsistent regions and all local blend guards remain rejected.
  if(mae>15||rawBad>.20)return false;
  int cumulative=0,offset=0;
  for(int i=0;i<hist.length;i++){cumulative+=hist[i];if(cumulative>=(n+1)/2){offset=i-255;break;}}
  if(Math.abs(offset)<2||Math.abs(offset)>8)return false;
  int[] counts=new int[16],outliers=new int[16];double[] errors=new double[16],signed=new double[16];
  double normalizedError=0;int normalizedBad=0;
  for(int i=0;i<n;i++){int t=tile[i];double d=Math.abs(delta[i]-offset);counts[t]++;errors[t]+=d;signed[t]+=delta[i];normalizedError+=d;
   if(d>12+.12*base[i]){outliers[t]++;normalizedBad++;}
  }
  int good=0,covered=0;
  for(int t=0;t<16;t++){if(counts[t]<25)continue;covered++;
   double localMae=errors[t]/counts[t],localBad=outliers[t]/(double)counts[t],localOffset=signed[t]/counts[t];
   if(localMae>19||localBad>.35)return false;
   if(localMae<=13&&localBad<.18&&Math.abs(localOffset-offset)<=5)good++;
  }
  double adjusted=normalizedError/n,adjustedBad=normalizedBad/(double)n;
  boolean accepted=covered>=12&&good*4>=covered*3&&adjusted<=12.5&&mae-adjusted>=1&&adjustedBad<.16;
  if(diagnostic!=null)diagnostic.append(String.format(java.util.Locale.US,"; offset rescue %+d, normalized MAE %.2f, outliers %.1f%%, consistent regions %d/%d, %s",offset,adjusted,100*adjustedBad,good,covered,accepted?"accepted":"rejected"));
  return accepted;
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
  final Bitmap ref,image;final byte[] weights;int frames=1;final StringBuilder diagnostics=new StringBuilder();int attempts=0;
  Accumulator(Bitmap a){ref=a;weights=new byte[a.getWidth()*a.getHeight()];java.util.Arrays.fill(weights,(byte)16);image=a.copy(Bitmap.Config.ARGB_8888,true);if(image==null)throw new IllegalStateException("Cannot allocate stack");}
  void add(Bitmap other){
   StringBuilder reason=new StringBuilder();Shift sh=align(ref,other,reason);diagnostics.append("\n  frame ").append(++attempts+1).append(": ").append(reason);if(sh==null){diagnostics.append("; rejected");return;}diagnostics.append("; shift ").append(sh.dx).append(",").append(sh.dy);
   int w=ref.getWidth(),h=ref.getHeight(),accepted=0;int[] rr=new int[w],oo=new int[w],aa=new int[w],above=new int[w],below=new int[w];double[] rl=new double[w];
   for(int y=0;y<h;y++){int yy=y+sh.dy;if(yy<0||yy>=h)continue;ref.getPixels(rr,0,w,0,y,w,1);ref.getPixels(above,0,w,0,Math.max(0,y-1),w,1);ref.getPixels(below,0,w,0,Math.min(h-1,y+1),w,1);other.getPixels(oo,0,w,0,yy,w,1);image.getPixels(aa,0,w,0,y,w,1);for(int x=0;x<w;x++)rl[x]=PhotoStudio.lum(rr[x]);
    for(int x=0;x<w;x++){int xx=x+sh.dx;if(xx<0||xx>=w)continue;int p=rr[x],q=oo[xx],v=aa[x];double l=rl[x],diff=Math.abs(PhotoStudio.lum(q)-l);double left=rl[Math.max(0,x-1)],right=rl[Math.min(w-1,x+1)],up=PhotoStudio.lum(above[x]),down=PhotoStudio.lum(below[x]);double localRange=Math.max(l,Math.max(Math.max(left,right),Math.max(up,down)))-Math.min(l,Math.min(Math.min(left,right),Math.min(up,down)));double localEdge=Math.max(Math.max(Math.abs(left-right),Math.abs(up-down)),localRange);double t=18+Math.sqrt(Math.max(0,l))*1.4,conf=Math.max(0,1-diff/t);double structure=Math.max(0,Math.min(1,(localEdge-7)/22));double anchor=1-.78*structure;int weight=(int)Math.round(16*conf*conf*anchor);if(weight<2)continue;int pos=y*w+x,old=weights[pos]&255,total=old+weight;weights[pos]=(byte)total;accepted++;
     aa[x]=Color.rgb((Color.red(v)*old+Color.red(q)*weight+total/2)/total,(Color.green(v)*old+Color.green(q)*weight+total/2)/total,(Color.blue(v)*old+Color.blue(q)*weight+total/2)/total);
    }image.setPixels(aa,0,w,0,y,w,1);
   }if(accepted>0)frames++;diagnostics.append("; contributed pixels ").append(accepted);
  }
 }
}
