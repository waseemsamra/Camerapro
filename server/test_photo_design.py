"""Regression guards for local photo design wiring, layer draw and export."""
import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"app/src/main/java/com/prolens/ai"
class PhotoDesignTest(unittest.TestCase):
    def test_photo_editor_entry_and_manifest(self):
        main=(JAVA/"MainActivity.java").read_text()
        self.assertIn("openPhotoDesign(uri)",main)
        self.assertIn("PhotoDesignActivity.class",main)
        self.assertIn('android:name=".PhotoDesignActivity"',(ROOT/"app/src/main/AndroidManifest.xml").read_text())
    def test_layers_and_export_are_local(self):
        editor=(JAVA/"PhotoDesignActivity.java").read_text()
        canvas=(JAVA/"PhotoDesignCanvas.java").read_text()
        for key in ("Segmentation.getClient","ActivityResultContracts.OpenDocument","PhotoStudio.save","PhotoDesignCanvas.drawScene"):
            self.assertIn(key,editor)
        for key in ("drawCover(c,d.background","d.subject","StaticLayout.Builder","design.personX","design.textX","design.personScale","d.textSize","d.font"):
            self.assertIn(key,canvas)
        self.assertNotIn("http://",editor)
        self.assertNotIn("https://",editor)
if __name__=="__main__":unittest.main()
