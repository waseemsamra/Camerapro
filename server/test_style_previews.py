"""Check the packaged illustration catalogue maps one image cell to all fifty styles."""
import collections
import json
import re
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/"app/src/main/assets/style_previews"
JAVA=ROOT/"app/src/main/java/com/prolens/ai"

def jpeg_size(path):
    data=path.read_bytes()
    assert data[:2]==b"\xff\xd8"
    pos=2
    while pos<len(data):
        while pos<len(data) and data[pos]==255: pos+=1
        marker=data[pos];pos+=1
        if marker in (0xD8,0xD9):continue
        length=int.from_bytes(data[pos:pos+2],"big")
        if marker in (0xC0,0xC1,0xC2,0xC3):
            return int.from_bytes(data[pos+5:pos+7],"big"),int.from_bytes(data[pos+3:pos+5],"big")
        if length<2:break
        pos+=length
    raise ValueError("JPEG dimensions unavailable")

class StylePreviewTests(unittest.TestCase):
    def test_exactly_one_cell_per_style_and_layout_compatible(self):
        rows=json.loads((ROOT/"server/style_catalog.json").read_text())
        groups=collections.Counter(row["category"] for row in rows)
        self.assertEqual(sum(groups.values()),50)
        expected=[("Portrait & Beauty","portrait.jpg",3,3),("Fashion & Luxury","fashion.jpg",3,3),
                  ("Cinema & Mood","cinema.jpg",4,2),("Lifestyle & Creators","lifestyle.jpg",4,2),
                  ("Travel & Culture","travel.jpg",4,2),("Celebrations & Business","business.jpg",4,2)]
        source=(JAVA/"StylePreviewGallery.java").read_text()
        def strings(name):
            match=re.search(r"\b"+name+r"=\{([^}]+)\}",source,re.S)
            return re.findall(r'"([^"]+)"',match.group(1))
        def ints(name):
            match=re.search(r"\b"+name+r"=\{([^}]+)\}",source,re.S)
            return [int(x) for x in match.group(1).split(",")]
        self.assertEqual(strings("CATEGORIES"),[e[0] for e in expected])
        self.assertEqual(strings("SHEETS"),[e[1] for e in expected])
        self.assertEqual(ints("COLS"),[e[2] for e in expected])
        self.assertEqual(ints("ROWS"),[e[3] for e in expected])
        self.assertEqual([g for g in groups],[e[0] for e in expected])
        for cat,file,cols,rs in expected:
            with self.subTest(category=cat):
                self.assertEqual(groups[cat],cols*rs)
                w,h=jpeg_size(ASSETS/file)
                self.assertGreaterEqual(w//cols,350);self.assertGreaterEqual(h//rs,350)
                self.assertLess(abs(w/cols-h/rs),3)

    def test_no_missing_or_extra_assets_and_small_download(self):
        paths=list(ASSETS.glob("*.jpg"))
        self.assertEqual({p.name for p in paths},{"portrait.jpg","fashion.jpg","cinema.jpg","lifestyle.jpg","travel.jpg","business.jpg"})
        self.assertLess(sum(p.stat().st_size for p in paths),2_500_000)

if __name__=="__main__":unittest.main()
