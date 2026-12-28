"""Regression guard: all Smart Template IDs own separate offline background tiles."""
import re
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"app/src/main/java/com/prolens/ai"
ASSETS=ROOT/"app/src/main/assets"

class ThemeBackgroundTest(unittest.TestCase):
    def test_every_theme_has_its_own_tile(self):
        source=(JAVA/"SmartTemplates.java").read_text()
        catalog=re.findall(r'new Theme\("([^"]+)"',source)
        mapping=(JAVA/"ThemeBackgrounds.java").read_text()
        body=mapping.split("THEME_IDS={",1)[1].split("};",1)[0]
        rows=[re.findall(r'"([^"]+)"',row) for row in re.findall(r'\{([^{}]+)\}',body)]
        self.assertEqual([len(r) for r in rows],[10]*11)
        self.assertEqual(len(catalog),50)
        flat=[key for row in rows for key in row]
        self.assertEqual(len(set(flat)),110)
        self.assertEqual(flat[:50],catalog)
        extras=re.findall(r'entries.add\(new Entry\("([^"]+)"',(JAVA/"PhotoBackgroundCatalog.java").read_text())
        self.assertEqual(flat[50:],extras)
        self.assertEqual(len(extras),60)
        self.assertEqual(rows[3][3],"sport-luxe")
        self.assertEqual(rows[4][8],"electric-sport")
        for i in range(11):
            name="local_template_backgrounds"+(f"_{i}" if i else "")+".jpg"
            with (ASSETS/name).open("rb") as f:
                self.assertEqual(f.read(2),b"\xff\xd8")
            self.assertGreater((ASSETS/name).stat().st_size,10000)

    def test_preview_uses_theme_id_and_no_category_fallback(self):
        preview=(JAVA/"LocalTemplatePreview.java").read_text()
        self.assertIn("ThemeBackgrounds.locate(theme.id)",preview)
        self.assertIn("tile.asset",preview)
        self.assertNotIn("theme.style%5",preview)

if __name__=="__main__":unittest.main()
