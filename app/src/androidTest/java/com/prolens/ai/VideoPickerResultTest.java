package com.prolens.ai;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class VideoPickerResultTest {
 private final Uri clip=Uri.parse("content://media/external/video/media/42");
 @Test public void directUriIsAccepted(){
  assertEquals(clip,VideoWardrobeStudio.selectedVideo(Activity.RESULT_OK,new Intent().setData(clip)));
 }
 @Test public void samsungGalleryClipDataIsAccepted(){
  Intent result=new Intent();
  result.setClipData(ClipData.newRawUri("video",clip));
  assertEquals(clip,VideoWardrobeStudio.selectedVideo(Activity.RESULT_OK,result));
 }
 @Test public void cancelledOrEmptyResultIsNotAccepted(){
  assertNull(VideoWardrobeStudio.selectedVideo(Activity.RESULT_CANCELED,new Intent().setData(clip)));
  assertNull(VideoWardrobeStudio.selectedVideo(Activity.RESULT_OK,new Intent()));
  assertNull(VideoWardrobeStudio.selectedVideo(Activity.RESULT_OK,null));
 }
 @Test public void remoteUrlCannotBecomeGalleryFile(){
  assertNull(VideoWardrobeStudio.selectedVideo(Activity.RESULT_OK,new Intent().setData(Uri.parse("https://example.com/clip.mp4"))));
 }
}
