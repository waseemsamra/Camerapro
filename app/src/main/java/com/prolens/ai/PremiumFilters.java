package com.prolens.ai;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;

/** Versioned, account-authorized recipes; pixels never leave the device. */
final class PremiumFilters {
 private PremiumFilters() {}
 static Bitmap render(Bitmap source, String id, JSONObject recipe, float intensity) throws Exception {
  if(!recipe.optBoolean("owned") || !recipe.optBoolean("test_only") ||
     recipe.optInt("recipe_version")!=1 || !id.equals(recipe.optString("id")))
   throw new IOException("Filter authorization not confirmed");
  JSONArray a=recipe.getJSONArray("parameters");
  if(a.length()!=6 || !Float.isFinite(intensity))throw new IOException("Invalid filter recipe");
  float[] p=new float[6];
  for(int i=0;i<6;i++){
   p[i]=(float)a.getDouble(i);
   if(!Float.isFinite(p[i]) || (i<2 ? p[i]<0 || p[i]>2 : Math.abs(p[i])>40))
    throw new IOException("Invalid filter parameters");
  }
  float t=Math.max(0,Math.min(1,intensity));
  float saturation=1+(p[0]-1)*t, contrast=1+(p[1]-1)*t;
  float offset=128*(1-contrast)+p[5]*t;
  ColorMatrix m=new ColorMatrix();m.setSaturation(saturation);
  m.postConcat(new ColorMatrix(new float[]{
   contrast,0,0,0,offset+p[2]*t,
   0,contrast,0,0,offset+p[3]*t,
   0,0,contrast,0,offset+p[4]*t,
   0,0,0,1,0}));
  Bitmap result=Bitmap.createBitmap(source.getWidth(),source.getHeight(),Bitmap.Config.ARGB_8888);
  try{
   Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
   paint.setColorFilter(new ColorMatrixColorFilter(m));
   new Canvas(result).drawBitmap(source,0,0,paint);
   return result;
  }catch(RuntimeException e){result.recycle();throw e;}
 }
}
