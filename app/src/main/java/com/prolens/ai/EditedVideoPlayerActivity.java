package com.prolens.ai;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.util.Locale;

/** Plays the exact saved MP4 with a dedicated unfiltered decoder, independent of the editor. */
@UnstableApi
public final class EditedVideoPlayerActivity extends ComponentActivity {
 private static final int BG=0xff101114,PANEL=0xff1c1e23,GOLD=0xffe5c68c,FG=0xfff5f3ef,SOFT=0xffb4b6bd;
 private final Handler main=new Handler(Looper.getMainLooper());private Uri source;private ExoPlayer player;private PlayerView view;private TextView status,clock;private SeekBar seek;private Button play,retry,external;private boolean dragging,userPaused,failed,destroyed,foreground;
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int fill,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(12));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView label(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(5),0,dp(6));return t;}
 private Button button(String value,boolean primary,Runnable click){Button b=new Button(this);b.setAllCaps(false);b.setText(value);b.setTextSize(14);b.setTextColor(primary?BG:FG);b.setMinimumHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35ffffff),shape(primary?GOLD:PANEL,primary?0:0xff34363c),null));b.setOnClickListener(v->click.run());return b;}
 private void weighted(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);r.addView(v,p);}
 private String fmt(long ms){long seconds=Math.max(0,ms)/1000;return String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60);}
 @Override protected void onCreate(Bundle state){super.onCreate(state);source=getIntent().getData();
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(12),dp(8),dp(12),dp(12));
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);Button back=button("‹",false,this::finish);back.setContentDescription("Back to editor");header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView title=label("Edited video",22,GOLD);title.setTypeface(Typeface.DEFAULT_BOLD);title.setPadding(dp(12),0,0,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
  view=new PlayerView(this);view.setUseController(false);view.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);view.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);view.setKeepContentOnPlayerReset(false);view.setBackgroundColor(Color.BLACK);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,0,1);vp.topMargin=dp(8);root.addView(view,vp);
  status=label("Opening saved MP4…",13,SOFT);root.addView(status);
  LinearLayout transport=new LinearLayout(this);transport.setGravity(Gravity.CENTER_VERTICAL);play=button("Play",true,this::toggle);transport.addView(play,new LinearLayout.LayoutParams(dp(90),-2));clock=label("00:00 / 00:00",13,FG);clock.setGravity(Gravity.END);transport.addView(clock,new LinearLayout.LayoutParams(0,-2,1));root.addView(transport);
  seek=new SeekBar(this);seek.setMax(1000);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));seek.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));root.addView(seek);seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){dragging=true;}public void onProgressChanged(SeekBar s,int p,boolean user){if(user&&player!=null){long duration=player.getDuration();if(duration>0)clock.setText(fmt(duration*p/1000)+" / "+fmt(duration));}}public void onStopTrackingTouch(SeekBar s){dragging=false;if(player!=null&&player.getDuration()>0)player.seekTo(player.getDuration()*s.getProgress()/1000);}});
  LinearLayout actions=new LinearLayout(this);retry=button("Retry playback",false,()->{userPaused=false;open();});retry.setVisibility(View.GONE);weighted(actions,retry);Button share=button("Share video",false,this::share);weighted(actions,share);root.addView(actions);
  external=button("Open in another video player",false,this::openExternal);external.setVisibility(View.GONE);root.addView(external);
  StudioSafeArea.show(this,root,BG);view.setOnClickListener(v->toggle());if(source==null){failed=true;status.setText("The saved video is missing.");play.setEnabled(false);share.setEnabled(false);}else open();main.post(tick);
 }
 private void open(){
  if(destroyed||source==null)return;failed=false;retry.setVisibility(View.GONE);external.setVisibility(View.GONE);status.setText("Opening saved MP4…");
  if(player!=null){view.setPlayer(null);player.release();}
  ExoPlayer p=new ExoPlayer.Builder(this).build();player=p;view.setPlayer(p);p.setRepeatMode(Player.REPEAT_MODE_ONE);
  p.addListener(new Player.Listener(){
   @Override public void onPlayerError(PlaybackException error){if(p!=player||destroyed)return;failed=true;status.setText("Playback failed: "+error.getErrorCodeName()+". Try again or open in another player.");retry.setVisibility(View.VISIBLE);external.setVisibility(View.VISIBLE);android.util.Log.w("ProLensExportPlayer",error.getErrorCodeName(),error);}
   @Override public void onPlaybackStateChanged(int state){if(p!=player||destroyed||failed)return;if(state==Player.STATE_BUFFERING)status.setText("Buffering saved video…");else if(state==Player.STATE_READY)status.setText("Saved MP4 ready · "+fmt(p.getDuration()));else if(state==Player.STATE_ENDED)status.setText("Video ended · Tap Play");}
   @Override public void onIsPlayingChanged(boolean isPlaying){if(p==player&&!destroyed&&!failed&&p.getPlaybackState()==Player.STATE_READY)status.setText(isPlaying?"Playing edited MP4":"Paused · Tap Play");}
  });
  try{p.setMediaItem(MediaItem.fromUri(source));p.prepare();p.setPlayWhenReady(foreground&&!userPaused);}catch(Exception error){failed=true;status.setText("Cannot read saved video. Try another player.");retry.setVisibility(View.VISIBLE);external.setVisibility(View.VISIBLE);}
 }
 private final Runnable tick=new Runnable(){@Override public void run(){if(destroyed)return;if(player!=null){long duration=player.getDuration(),position=player.getCurrentPosition();if(duration==C.TIME_UNSET||duration<=0)duration=0;if(!dragging){clock.setText(fmt(position)+" / "+fmt(duration));seek.setProgress(duration>0?(int)Math.min(1000,position*1000/duration):0);}play.setText(player.getPlayWhenReady()&&!failed?"Pause":"Play");}main.postDelayed(this,200);}};
 private void toggle(){if(source==null)return;if(player==null||failed){userPaused=false;open();return;}if(player.getPlayWhenReady()){userPaused=true;player.pause();}else{userPaused=false;if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);player.play();}}
 private void share(){if(source==null)return;if(player!=null)player.pause();Intent i=new Intent(Intent.ACTION_SEND);i.setType("video/mp4");i.putExtra(Intent.EXTRA_STREAM,source);i.setClipData(android.content.ClipData.newRawUri("Edited video",source));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);try{startActivity(Intent.createChooser(i,"Share edited video"));}catch(Exception e){status.setText("Share unavailable.");}}
 private void openExternal(){if(source==null)return;if(player!=null)player.pause();Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(source,"video/mp4");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);try{startActivity(Intent.createChooser(i,"Open edited video"));}catch(Exception e){status.setText("No compatible video player installed.");}}
 @Override protected void onResume(){super.onResume();foreground=true;if(player!=null&&!userPaused&&!failed)player.play();}
 @Override protected void onPause(){foreground=false;if(player!=null)player.pause();super.onPause();}
 @Override protected void onDestroy(){destroyed=true;main.removeCallbacks(tick);if(view!=null)view.setPlayer(null);if(player!=null){player.release();player=null;}super.onDestroy();}
}
