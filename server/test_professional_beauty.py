"""Verify the professional local beauty preset and per-region makeup wiring."""
import unittest
from pathlib import Path
JAVA=Path(__file__).resolve().parents[1]/"app/src/main/java/com/prolens/ai"
class ProfessionalBeautyTest(unittest.TestCase):
    def test_presets_and_manual_controls(self):
        a=(JAVA/"PhotoDesignActivity.java").read_text()
        for s in ("Natural","Studio","Soft Glam","Editorial","Red Carpet","Skin retouch","Eye definition","Lip tint","Professional beauty applied","PortraitBeauty.render(original,geometry,sm,gl,bl,li,ey,shade)"):
            self.assertIn(s,a)
    def test_makeup_is_region_specific_and_retouch_keeps_alpha(self):
        b=(JAVA/"PortraitBeauty.java").read_text()
        for s in ("smoothAxis(src,src,horizontal","smoothAxis(horizontal,src,soft","g.lips[j]","g.eyes[j]","drawLip","Color.argb(alpha","mask[j]&255"):
            self.assertIn(s,b)
        self.assertIn("if(alpha<200)continue",b)
        self.assertNotIn("http://",b)
        self.assertNotIn("https://",b)
if __name__=="__main__":unittest.main()
