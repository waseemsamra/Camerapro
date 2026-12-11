package com.prolens.ai;
import android.content.Context;import android.graphics.*;import android.view.View;
final class HistogramView extends View{
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private int[] bins=new int[64];private double low,high;
 HistogramView(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
 void update(int[] data,double l,double h){bins=data.clone();low=l;high=h;invalidate();}
 @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();p.setColor(0xc0151920);c.drawRoundRect(0,0,w,h,12,12,p);int max=1;for(int v:bins)max=Math.max(max,v);float left=w*.06f,plot=w*.88f,bottom=h*.73f,top=h*.13f;for(int i=0;i<bins.length;i++){float z=(float)Math.sqrt(bins[i]/(double)max);p.setColor(i<3||i>60?0xffefb87e:0xffc3e1d1);c.drawRect(left+i*plot/64,bottom-z*(bottom-top),left+(i+1)*plot/64,bottom,p);}p.setColor(Color.WHITE);p.setTextSize(h*.13f);c.drawText(String.format(java.util.Locale.US,"Dark %.0f%%  Bright %.0f%%",100*low,100*high),left,h*.92f,p);}
}
