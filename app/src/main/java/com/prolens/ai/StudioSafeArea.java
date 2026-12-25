package com.prolens.ai;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/** A separate inset-aware viewport keeps pages and scroll hit targets outside system UI. */
final class StudioSafeArea {
 private StudioSafeArea() {}

 private static FrameLayout viewport(Window window, View root, int background) {
  FrameLayout frame=new FrameLayout(root.getContext());
  frame.setBackgroundColor(background);
  frame.setClipToPadding(true);
  frame.setClipChildren(true);
  frame.addView(root,new FrameLayout.LayoutParams(-1,-1));
  if(window!=null){
   window.setStatusBarColor(background);
   window.setNavigationBarColor(background);
   window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
   WindowCompat.setDecorFitsSystemWindows(window,false);
   ViewCompat.setOnApplyWindowInsetsListener(frame,(view,insets)->{
    Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()
        |WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.ime());
    view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
    return WindowInsetsCompat.CONSUMED;
   });
  }
  return frame;
 }
 private static void ready(Window window,View frame){
  if(window==null)return;
  WindowCompat.getInsetsController(window,frame).setAppearanceLightStatusBars(false);
  WindowCompat.getInsetsController(window,frame).setAppearanceLightNavigationBars(false);
  ViewCompat.requestApplyInsets(frame);
 }
 static void show(Activity activity,View root,int background){
  Window window=activity.getWindow();
  FrameLayout frame=viewport(window,root,background);
  activity.setContentView(frame);
  ready(window,frame);
 }
 static void show(Dialog dialog, View root, int background) {
  Window window=dialog.getWindow();
  if(window!=null)window.setBackgroundDrawable(new ColorDrawable(background));
  FrameLayout frame=viewport(window,root,background);
  dialog.setContentView(frame);
  dialog.show();
  if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
  ready(window,frame);
 }
 static ScrollView scrollForm(View content){
  ScrollView scroll=new ScrollView(content.getContext());
  scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
  return scroll;
 }
}
