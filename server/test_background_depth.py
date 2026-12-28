"""Ensure the local background-only blur is preserved by preview and export."""
import unittest
from pathlib import Path
JAVA=Path(__file__).resolve().parents[1]/"app/src/main/java/com/prolens/ai"
class BackgroundDepthTest(unittest.TestCase):
    def test_depth_is_background_only_and_exported(self):
        a=(JAVA/"PhotoDesignActivity.java").read_text()
        c=(JAVA/"PhotoDesignCanvas.java").read_text()
        self.assertIn("Background blur",a)
        self.assertEqual(a.count("BackgroundDepth.prepare(b)"),2)
        self.assertIn("d.backgroundBlur=backgroundBlur",c)
        self.assertIn("d.blurredBackgrounds=blurredBackgrounds",c)
        self.assertLess(c.index("BackgroundDepth.draw"),c.index("SceneBlend.drawSubject"))
        self.assertIn("PhotoDesignCanvas.drawScene(new Canvas(result)",a)
    def test_local_blur_has_safe_fallback(self):
        b=(JAVA/"BackgroundDepth.java").read_text()
        self.assertIn("strength<=0",b)
        self.assertIn("box(a,b,w,h,radius,true)",b)
        self.assertIn("box(b,a,w,h,radius,false)",b)
        self.assertNotIn("http://",b)
        self.assertNotIn("https://",b)
if __name__=="__main__":unittest.main()
