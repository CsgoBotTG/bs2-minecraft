import unittest

from views import plan


class ViewsTest(unittest.TestCase):
    def test_group_angles_but_restart_for_height_or_new_map(self):
        script, frames = plan(["34,27,68,-180,-6", "34,27,68,145,-15",
                               "34,27,68,0,90,54", "45,38,45,180,0"])
        steps = script.split(";")
        self.assertEqual(steps.count("cmd bs2 enter 34 27 68"), 2)
        self.assertIn("cmd tp @s ~ ~54 ~", steps)
        self.assertEqual(list(frames), [i for i, step in enumerate(steps) if step == "shot"])
        self.assertEqual(list(frames.values())[0], (34, 27, 68, 180, -6, 0))
        self.assertEqual(steps[-1], "stop")

    def test_bad_points_and_duplicate_pose(self):
        for bad in ["0,1,1,1,1", "34,1,1,0,91", "34,1,1,0,0,-1", "34,1,1",
                    "34,1,1,0,0;stop", "34,1,1,-180,0,0"]:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                plan(["34,1,1,180,0", bad])


if __name__ == "__main__":
    unittest.main()
