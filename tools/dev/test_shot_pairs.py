"""Small DevShot log fixtures. No client or image decoder required."""
from pathlib import Path
import struct
from tempfile import TemporaryDirectory
import unittest

from shot_pairs import collect


def run(folder, step, yaw, *, x=10, width=960, saved=True):
    folder.mkdir()
    frame = f"bs2mc_step_{step}.png"
    log = (f"devShot: step_{step} from ({x}, 63, 154) (player {x} 63 154, map null)\n"
           f"devShot: step_{step} yaw={yaw} pitch=-2.5 hint=false ground=false\n"
           f"devShot: action {step+1}/42 shot at tick 455 map 9 cell 19,77\n")
    if saved:
        log += f"devShot: step_{step} -> Saved screenshot as {frame}\n"
    (folder / "run.log").write_text(log, encoding="utf-8")
    (folder / frame).write_bytes(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR" + struct.pack(">II", width, 540)
                                 + b"\0\0\0\0IEND\xaeB`\x82")


class ShotPairsTest(unittest.TestCase):
    def test_wait_and_full_turn_do_not_change_pose(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            run(root / "a", 9, -180)
            run(root / "b", 12, 180)
            collect(root / "a", root / "b", root / "pairs")
            self.assertEqual(len(list((root / "pairs").glob("*.png"))), 2)
            with self.assertRaises(FileExistsError):
                collect(root / "a", root / "b", root / "pairs")

    def test_stale_file_or_moved_camera_is_not_a_pair(self):
        for change in (dict(saved=False), dict(width=720), dict(x=10.05)):
            with self.subTest(change=change), TemporaryDirectory() as tmp:
                root = Path(tmp)
                run(root / "a", 9, 0)
                run(root / "b", 9, 0, **change)
                with self.assertRaises(ValueError):
                    collect(root / "a", root / "b", root / "pairs")
                self.assertFalse((root / "pairs").exists())

    def test_same_run_or_truncated_frame(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            run(root / "a", 9, 0)
            run(root / "b", 9, 0)
            with self.assertRaisesRegex(ValueError, "separate captures"):
                collect(root / "a", root / "a", root / "pairs")
            frame = root / "b" / "bs2mc_step_9.png"
            frame.write_bytes(frame.read_bytes()[:-1])
            with self.assertRaisesRegex(ValueError, "incomplete PNG"):
                collect(root / "a", root / "b", root / "pairs")
            self.assertFalse((root / "pairs").exists())


if __name__ == "__main__":
    unittest.main()
