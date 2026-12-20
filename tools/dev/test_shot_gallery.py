"""Portable gallery tests using synthetic shot_pairs output."""
from pathlib import Path
import re
from tempfile import TemporaryDirectory
import unittest

from shot_gallery import build
from shot_pairs import collect
from test_shot_pairs import run


class GalleryTest(unittest.TestCase):
    def test_move_gallery_without_sources_and_keep_only_paired_frames(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            run(root / "before", 7, 180)
            run(root / "after", 12, 180)
            pairs = root / "pairs"
            collect(root / "before", root / "after", pairs)
            (pairs / "run.log").write_text("private log")
            out = root / "gallery"
            self.assertEqual(build(pairs, out), 1)
            with self.assertRaises(FileExistsError):
                build(pairs, out)
            moved = out.rename(root / "Кадры 9")
            page = (moved / "index.html").read_text(encoding="utf-8")
            self.assertIn("Карта 9 · клетка (19, 77)", page)
            self.assertNotIn(str(root), page)
            self.assertEqual({p.name for p in moved.iterdir()}, {"PNG", "index.html"})
            links = set(re.findall(r'(?:src|data-before|data-after)="([^"]+)"', page))
            self.assertEqual(links, {f"PNG/{p.name}" for p in pairs.glob("*.png")})
            for link in links:
                image = moved / link
                self.assertEqual(image.read_bytes(), (pairs / image.name).read_bytes())

    def test_sort_by_number_and_keep_negative_coordinates(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            for view in (100, 99):
                for side in ("before", "after"):
                    (root / f"{view}-Map155--2--3-{side}.png").touch()
            self.assertEqual(build(root, root / "out"), 2)
            page = (root / "out/index.html").read_text(encoding="utf-8")
            self.assertIn("Карта 155 · клетка (-2, -3)", page)
            self.assertLess(page.index("99-Map155"), page.index("100-Map155"))

    def test_bad_input_leaves_no_gallery(self):
        for names in ([], ["01-Map009-1-2-before.png"], ["01-Map009-1-2-after.png"],
                      ["private.png"], ["01-Map009-1-2-before.png", "1-Map9-1-2-before.png"]):
            with self.subTest(names=names), TemporaryDirectory() as tmp:
                root = Path(tmp)
                for name in names:
                    (root / name).touch()
                with self.assertRaises(ValueError):
                    build(root, root / "out")
                self.assertFalse((root / "out").exists())


if __name__ == "__main__":
    unittest.main()
