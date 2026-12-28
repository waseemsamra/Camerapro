"""Source wiring regression checks for the original Runway Glow preset."""
import unittest
from pathlib import Path
JAVA=Path(__file__).resolve().parents[1]/"app/src/main/java/com/prolens/ai"

class RunwayGlowTest(unittest.TestCase):
    def test_identity_preserving_local_face_recipe(self):
        source=(JAVA/"RunwayGlow.java").read_text()
        for s in ("PortraitBeauty.detect(source)", "if(face!=null)", "PortraitBeauty.render(source,face", "portrait==null?source:portrait", "LiveLooks.RUNWAY_GLOW", "portrait.recycle()", "Float.isFinite(intensity)"):
            self.assertIn(s,source)
        self.assertNotIn("http://",source)
        self.assertNotIn("https://",source)

    def test_camera_and_photo_studio_use_the_same_recipe(self):
        camera=(JAVA/"MainActivity.java").read_text()
        studio=(JAVA/"PhotoStudio.java").read_text()
        live=(JAVA/"LiveLooks.java").read_text()
        for s in ("RunwayGlow.NAME","RunwayGlow.colorRecipe()", "RUNWAY_GLOW=24"):
            self.assertIn(s,live)
        self.assertIn("RunwayGlow.renderPhoto(a,strength)",camera)
        self.assertIn("face retouch on saved photo",camera)
        self.assertIn("RunwayGlow.renderPhoto(src,amount)",studio)
        self.assertIn("RunwayGlow.NAME",studio)

    def test_design_and_video_integration(self):
        design=(JAVA/"PhotoDesignActivity.java").read_text()
        video=(JAVA/"VideoEditActivity.java").read_text()
        self.assertIn("RunwayGlow.beautyPreset()",design)
        self.assertIn("if(i>=names.length)break",design)
        self.assertIn("RunwayGlow.videoRecipe()",video)
        self.assertIn("cinematic color only",video)
        self.assertIn("player.setVideoEffects(videoEffects(",video)
        self.assertIn("video.addAll(videoEffects(",video)

if __name__=="__main__": unittest.main()
