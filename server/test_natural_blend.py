"""Verify shared matte and preview/export scene-blend wiring."""
import unittest
from pathlib import Path
JAVA=Path(__file__).resolve().parents[1]/"app/src/main/java/com/prolens/ai"
class NaturalBlendTest(unittest.TestCase):
    def test_photo_and_video_preview_share_matte_and_blend(self):
        photo=(JAVA/"PhotoDesignActivity.java").read_text()
        canvas=(JAVA/"PhotoDesignCanvas.java").read_text()
        video=(JAVA/"LocalTemplatePreview.java").read_text()
        self.assertIn("NaturalMatte.extract(source,mask)",photo)
        self.assertIn("NaturalMatte.extract(src,mask)",video)
        self.assertIn("SceneBlend.drawSubject",canvas)
        self.assertIn("SceneBlend.drawSubject",video)
        self.assertIn("PhotoDesignCanvas.drawScene(new Canvas(result)",photo)
        self.assertIn("d.lightMatch=lightMatch",canvas)
        self.assertIn("d.groundShadow=groundShadow",canvas)
    def test_matte_and_shadow_guards(self):
        matte=(JAVA/"NaturalMatte.java").read_text()
        scene=(JAVA/"SceneBlend.java").read_text()
        self.assertIn("if(a>=253)",matte)
        self.assertIn("(matte[j]&255)<238",matte)
        self.assertIn("Color.argb(Math.round(opacity*Color.alpha(p))",matte)
        self.assertIn("maxY<96",scene)
        self.assertIn("profile.groundVisible&&shadow>0",scene)
        self.assertIn("ColorMatrixColorFilter",scene)
if __name__=="__main__":unittest.main()
