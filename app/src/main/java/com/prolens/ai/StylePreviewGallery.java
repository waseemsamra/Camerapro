package com.prolens.ai;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import java.io.InputStream;
import java.util.concurrent.Executor;

/** Offline, illustrative contact-sheet samples. No source photo, auth or network required. */
final class StylePreviewGallery {
 private static final String[] CATEGORIES={
  "Portrait & Beauty","Fashion & Luxury","Cinema & Mood","Lifestyle & Creators","Travel & Culture","Celebrations & Business"
 };
 static final String[] SHEETS={"portrait.jpg","fashion.jpg","cinema.jpg","lifestyle.jpg","travel.jpg","business.jpg"};
 private static final int[] COLS={3,3,4,4,4,4};
 private static final int[] ROWS={3,3,2,2,2,2};
 private volatile Bitmap[] images=new Bitmap[SHEETS.length];
 private volatile boolean loading,complete;
 synchronized void start(Context context,Executor worker){
  if(loading||complete)return;
  loading=true;
  Context app=context.getApplicationContext();
  try{worker.execute(()->{
   Bitmap[] decoded=new Bitmap[SHEETS.length];
   for(int i=0;i<SHEETS.length;i++){
    try(InputStream stream=app.getAssets().open("style_previews/"+SHEETS[i])){
     BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;
     decoded[i]=BitmapFactory.decodeStream(stream,null,options);
    }catch(Exception|OutOfMemoryError ignored){}
   }
   images=decoded;complete=true;loading=false;
  });}catch(RuntimeException e){complete=true;loading=false;}
 }
 private static int[] locate(String id){
  int[] offset=new int[CATEGORIES.length];
  for(String[] pack:StyleCatalog.PACKS){
   for(int sheet=0;sheet<CATEGORIES.length;sheet++){
    if(!CATEGORIES[sheet].equals(pack[3]))continue;
    int cell=offset[sheet]++;
    if(pack[0].equals(id)&&cell<COLS[sheet]*ROWS[sheet])return new int[]{sheet,cell};
    break;
   }
  }
  return null;
 }
 static Rect cellRect(int width,int height,int sheet,int cell){
  int cols=COLS[sheet],rows=ROWS[sheet],col=cell%cols,row=cell/cols;
  int left=col*width/cols,top=row*height/rows,right=(col+1)*width/cols,bottom=(row+1)*height/rows;
  // A two-pixel inset keeps contact-sheet seams out of the individual cards.
  int inset=Math.min(2,Math.min(right-left,bottom-top)/4);
  return new Rect(left+inset,top+inset,right-inset,bottom-inset);
 }
 final class Art extends View{
  private final int[] location;
  private final boolean fit;
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  Art(Context context,String id,String name,boolean fit){
   super(context);location=locate(id);this.fit=fit;
   setContentDescription(name+" — illustrative style example, not a real result from your photo");
  }
  @Override protected void onDraw(Canvas canvas){
   super.onDraw(canvas);canvas.drawColor(0xff17191d);
   Bitmap sheet=location==null?null:images[location[0]];
   if(sheet==null||sheet.isRecycled()){
    paint.setColor(0xffa6a6a6);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(12*getResources().getDisplayMetrics().scaledDensity);
    canvas.drawText(complete?"Sample unavailable":"Loading sample…",getWidth()/2f,getHeight()/2f,paint);
    if(!complete)postInvalidateDelayed(160);
    return;
   }
   Rect src=cellRect(sheet.getWidth(),sheet.getHeight(),location[0],location[1]);
   if(src.width()<1||src.height()<1||getWidth()<1||getHeight()<1)return;
   float x=getWidth()/(float)src.width(),y=getHeight()/(float)src.height();
   float scale=fit?Math.min(x,y):Math.max(x,y);
   float w=src.width()*scale,h=src.height()*scale;
   RectF dest=new RectF((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
   int clip=canvas.save();canvas.clipRect(0,0,getWidth(),getHeight());canvas.drawBitmap(sheet,src,dest,paint);canvas.restoreToCount(clip);
  }
 }
}
