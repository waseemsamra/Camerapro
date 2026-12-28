package com.prolens.ai;

import android.content.Context;
import android.graphics.*;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Draw the same editable layers for preview and exported photo. */
final class PhotoDesignCanvas extends View {
 static final int PERSON=1,TEXT=2;
 static final class Design {
  Bitmap source,subject,unretouchedSubject,background;Bitmap[] blurredBackgrounds;int backgroundBlur=0;
  float personX=.5f,personY=.5f,personScale=1f,textX=.5f,textY=.82f,textSize=.065f;
  SceneBlend.Profile blendProfile;float lightMatch=.8f,groundShadow=.30f;
  String text="",font="sans-serif";int textColor=Color.WHITE;boolean bold=true;
  Design copy(){Design d=new Design();d.source=source;d.subject=subject;d.unretouchedSubject=unretouchedSubject;d.background=background;d.blurredBackgrounds=blurredBackgrounds;d.backgroundBlur=backgroundBlur;d.blendProfile=blendProfile;d.lightMatch=lightMatch;d.groundShadow=groundShadow;d.personX=personX;d.personY=personY;d.personScale=personScale;d.textX=textX;d.textY=textY;d.textSize=textSize;d.text=text;d.font=font;d.textColor=textColor;d.bold=bold;return d;}
 }
 final Design design=new Design();boolean before=false,beautyBefore=false;int dragLayer=0;boolean enabled=true;
 private final RectF frame=new RectF();private final ScaleGestureDetector pinch;
 private float lastX,lastY;
 Runnable onPersonScale;
 PhotoDesignCanvas(Context c){super(c);setBackgroundColor(0xff090a0d);setContentDescription("Photo design canvas. Drag person or text when selected.");
  pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
   @Override public boolean onScale(ScaleGestureDetector d){if(!enabled||before||dragLayer!=PERSON)return false;design.personScale=clamp(design.personScale*d.getScaleFactor(),.35f,2f);if(onPersonScale!=null)onPersonScale.run();invalidate();return true;}
  });
 }
 static float clamp(float v,float low,float high){return Math.max(low,Math.min(high,v));}
 @Override protected void onDraw(Canvas c){super.onDraw(c);Bitmap s=design.source;if(s==null||s.isRecycled())return;float scale=Math.min(getWidth()/(float)s.getWidth(),getHeight()/(float)s.getHeight());float w=s.getWidth()*scale,h=s.getHeight()*scale;frame.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);Design visible=design;if(beautyBefore&&!before&&design.unretouchedSubject!=null){visible=design.copy();visible.subject=design.unretouchedSubject;}drawScene(c,frame,visible,before);}
 static void drawScene(Canvas c,RectF f,Design d,boolean original){
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  c.save();c.clipRect(f);
  if(original||d.subject==null||d.background==null){if(d.source!=null)c.drawBitmap(d.source,null,f,p);c.restore();return;}
  if(d.backgroundBlur==0||d.blurredBackgrounds==null)drawCover(c,d.background,f,p);else BackgroundDepth.draw(c,d.background,d.blurredBackgrounds,d.backgroundBlur,f);
  float w=f.width()*d.personScale,h=f.height()*d.personScale,cx=f.left+f.width()*d.personX,cy=f.top+f.height()*d.personY;
  SceneBlend.drawSubject(c,d.subject,new RectF(cx-w/2,cy-h/2,cx+w/2,cy+h/2),d.blendProfile,d.lightMatch,d.groundShadow);
  if(d.text!=null&&!d.text.trim().isEmpty()){
   TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
   float size=f.width()*d.textSize;tp.setTextSize(size);tp.setColor(d.textColor);tp.setTypeface(Typeface.create(d.font,d.bold?Typeface.BOLD:Typeface.NORMAL));
   tp.setShadowLayer(Math.max(1,size*.08f),0,Math.max(1,size*.045f),Color.argb(185,0,0,0));
   int lineWidth=Math.max(1,Math.round(f.width()*.84f));
   StaticLayout layout=StaticLayout.Builder.obtain(d.text,0,d.text.length(),tp,lineWidth).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setMaxLines(4).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
   c.save();c.translate(f.left+f.width()*d.textX-lineWidth/2f,f.top+f.height()*d.textY-layout.getHeight()/2f);layout.draw(c);c.restore();
  }
  c.restore();
 }
 static void drawCover(Canvas c,Bitmap image,RectF target,Paint p){
  int w=image.getWidth(),h=image.getHeight();float ar=target.width()/target.height();float cw=w,ch=h;
  if(w/(float)h>ar)cw=h*ar;else ch=w/ar;
  Rect crop=new Rect(Math.max(0,Math.round((w-cw)/2)),Math.max(0,Math.round((h-ch)/2)),Math.min(w,Math.round((w+cw)/2)),Math.min(h,Math.round((h+ch)/2)));
  c.drawBitmap(image,crop,target,p);
 }
 @Override public boolean onTouchEvent(MotionEvent e){
  if(!enabled||before||dragLayer==0||frame.isEmpty()||design.subject==null)return false;
  pinch.onTouchEvent(e);
  switch(e.getActionMasked()){
   case MotionEvent.ACTION_DOWN:if(!frame.contains(e.getX(),e.getY()))return false;lastX=e.getX();lastY=e.getY();getParent().requestDisallowInterceptTouchEvent(true);return true;
   case MotionEvent.ACTION_MOVE:
    if(e.getPointerCount()==1&&!pinch.isInProgress()){
     float dx=(e.getX()-lastX)/frame.width(),dy=(e.getY()-lastY)/frame.height();
     if(dragLayer==PERSON){design.personX=clamp(design.personX+dx,0f,1f);design.personY=clamp(design.personY+dy,0f,1f);}
     else{design.textX=clamp(design.textX+dx,.05f,.95f);design.textY=clamp(design.textY+dy,.05f,.95f);}
     invalidate();
    }lastX=e.getX();lastY=e.getY();return true;
   case MotionEvent.ACTION_POINTER_UP:lastX=e.getX(e.getActionIndex()==0&&e.getPointerCount()>1?1:0);lastY=e.getY(e.getActionIndex()==0&&e.getPointerCount()>1?1:0);return true;
   case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;
   default:return true;
  }
 }
 @Override public boolean performClick(){super.performClick();return true;}
}
