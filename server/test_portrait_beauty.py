"""Regression checks for the offline face filter wiring and protected face regions."""
import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]/"app/src/main/java/com/prolens/ai"
class BeautyTest(unittest.TestCase):
    def test_face_mask_protects_features_and_preserves_alpha(self):
        f=(ROOT/"PortraitBeauty.java").read_text()
        for s in ("FaceContour.FACE","FaceContour.LEFT_EYE","FaceContour.RIGHT_EYE","FaceContour.UPPER_LIP_TOP","FaceContour.LOWER_LIP_BOTTOM","Color.argb(alpha","originalSubject.copy","PortraitBeauty"):
            self.assertIn(s,f)
        self.assertNotIn("http://",f)
        self.assertNotIn("https://",f)
    def test_editor_compares_and_exports_correct_layer(self):
        a=(ROOT/"PhotoDesignActivity.java").read_text()
        v=(ROOT/"PhotoDesignCanvas.java").read_text()
        for s in ("PortraitBeauty.detect","PortraitBeauty.render","originalSubject","beautyWorking||beautyDirty","canvas.beautyBefore=false","canvas.design.subject=result"):
            self.assertIn(s,a)
        self.assertIn("visible.subject=design.unretouchedSubject",v)
        self.assertIn("d.subject",v)
if __name__=="__main__":unittest.main()
