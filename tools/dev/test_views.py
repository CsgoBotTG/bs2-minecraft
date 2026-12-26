import unittest

from views import plan


class ViewsTest(unittest.TestCase):
    def test_group_cell_and_turn_before_testing_terrain(self):
        script, frames = plan(["34,27,68,-180,-6", "34,27,68,145,-15",
                               "34,27,68,0,90,54", "45,38,45,180,0"])
        steps = script.split(";")
        self.assertEqual(steps.count("cmd bs2 enter 34 27 68"), 1)
        self.assertIn("cmd tp @s ~ ~54 ~ 0 90", steps)
        self.assertLess(steps.index("look 145 -15"), steps.index("terrain", steps.index("shot")))
        self.assertEqual(steps.count("wait 116"), 2)
        self.assertEqual(steps.count("wait 48"), 0)
        self.assertEqual(list(frames), [i for i, step in enumerate(steps) if step == "shot"])
        self.assertEqual(list(frames.values())[0], (34, 27, 68, 180, -6, 0))
        self.assertEqual(steps[-1], "stop")

    def test_same_cell_returns_to_original_height_without_reentry(self):
        script, _ = plan(["57,14,54,180,-8", "57,14,54,0,90,70", "57,14,54,45,10,40",
                          "57,14,54,0,0", "57,14,35,0,-7"])
        self.assertEqual(script.count("cmd bs2 enter 57 14 54"),1)
        self.assertIn("cmd tp @s ~ ~70 ~ 0 90",script)
        self.assertIn("cmd tp @s ~ ~-30 ~ 45 10",script)
        self.assertIn("cmd tp @s ~ ~-40 ~ 0 0;wait 40;terrain",script)
        self.assertIn("look 0 -7;wait 48;terrain",script)

    def test_bad_points_and_duplicate_pose(self):
        for bad in ["0,1,1,1,1", "34,1,1,0,91", "34,1,1,0,0,-1", "34,1,1",
                    "34,1,1,0,0;stop", "34,1,1,-180,0,0"]:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                plan(["34,1,1,180,0", bad])


if __name__ == "__main__":
    unittest.main()
