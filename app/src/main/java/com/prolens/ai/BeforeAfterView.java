package com.prolens.ai;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Draws the actual source and saved result independently, without modifying either image. */
final class BeforeAfterView extends View {
 interface OnPositionChanged {void changed(int percent);}
 private Bitmap original,result;
 private int percent=50;
 private OnPositionChanged listener;
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 BeforeAfterView(Context context){super(context);setContentDescription("Original and edited photograph comparison");setClickable(true);}
 void setImages(Bitmap source,Bitmap edited){original=source;result=edited;invalidate();}
 void clear(){original=null;result=null;invalidate();}
 void setPosition(int value){percent=Math.max(0,Math.min(100,value));invalidate();}
 void setOnPositionChanged(OnPositionChanged value){listener=value;}
 private void drawFit(Canvas canvas,Bitmap bitmap){
  if(bitmap==null||bitmap.isRecycled())return;
  float size=Math.min(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());
  float w=bitmap.getWidth()*size,h=bitmap.getHeight()*size;
  canvas.drawBitmap(bitmap,null,new RectF((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2),paint);
 }
 @Override protected void onDraw(Canvas canvas){
  super.onDraw(canvas);canvas.drawColor(Color.BLACK);drawFit(canvas,result);
  if(original==null||result==null||getWidth()<=0)return;
  float split=getWidth()*percent/100f;
  int clipped=canvas.save();canvas.clipRect(0,0,split,getHeight());canvas.drawColor(Color.BLACK);drawFit(canvas,original);canvas.restoreToCount(clipped);
  if(percent>0&&percent<100){
   float d=getResources().getDisplayMetrics().density;
   paint.setColor(0xffe8c88a);paint.setStrokeWidth(2*d);canvas.drawLine(split,0,split,getHeight(),paint);
   float center=getHeight()/2f;canvas.drawCircle(split,center,14*d,paint);paint.setColor(0xff1c1c1c);paint.setStrokeWidth(2*d);
   canvas.drawLine(split-5*d,center-4*d,split-9*d,center,paint);canvas.drawLine(split-9*d,center,split-5*d,center+4*d,paint);
   canvas.drawLine(split+5*d,center-4*d,split+9*d,center,paint);canvas.drawLine(split+9*d,center,split+5*d,center+4*d,paint);
  }
 }
 @Override public boolean onTouchEvent(MotionEvent event){
  if(original==null||result==null||getWidth()==0)return false;
  switch(event.getActionMasked()){
   case MotionEvent.ACTION_DOWN:
    getParent().requestDisallowInterceptTouchEvent(true);
    // fall through
   case MotionEvent.ACTION_MOVE:
    setPosition(Math.round(event.getX()*100f/getWidth()));if(listener!=null)listener.changed(percent);return true;
   case MotionEvent.ACTION_UP:
    setPosition(Math.round(event.getX()*100f/getWidth()));if(listener!=null)listener.changed(percent);performClick();
    getParent().requestDisallowInterceptTouchEvent(false);return true;
   case MotionEvent.ACTION_CANCEL:
    getParent().requestDisallowInterceptTouchEvent(false);return true;
   default:return false;
  }
 }
 @Override public boolean performClick(){super.performClick();return true;}
}
