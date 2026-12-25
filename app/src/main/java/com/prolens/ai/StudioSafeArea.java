package com.prolens.ai;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/** Keeps custom full-screen studio pages outside system bars, cutouts and the IME. */
final class StudioSafeArea {
 private StudioSafeArea() {}

 static void show(Dialog dialog, View root, int background) {
  dialog.setContentView(root);
  Window window=dialog.getWindow();
  if(window!=null){
   window.setBackgroundDrawable(new ColorDrawable(background));
   window.setStatusBarColor(background);
   window.setNavigationBarColor(background);
   window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
   WindowCompat.setDecorFitsSystemWindows(window,false);
   // Preserve the page's original spacing on every inset dispatch, including IME changes.
   final int left=root.getPaddingLeft(),top=root.getPaddingTop(),
       right=root.getPaddingRight(),bottom=root.getPaddingBottom();
   ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
    Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()
        |WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.ime());
    view.setPadding(left+safe.left,top+safe.top,right+safe.right,bottom+safe.bottom);
    return WindowInsetsCompat.CONSUMED;
   });
  }
  dialog.show();
  if(window!=null){
   window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
   WindowCompat.getInsetsController(window,root).setAppearanceLightStatusBars(false);
   WindowCompat.getInsetsController(window,root).setAppearanceLightNavigationBars(false);
   ViewCompat.requestApplyInsets(root);
  }
 }
}
