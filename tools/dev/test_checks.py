"""Read-only regression checks for checks.py."""
import unittest
from unittest.mock import patch

import checks


class ChecksTest(unittest.TestCase):
    def test_paths(self):
        with patch("checks.subprocess.check_output", side_effect=[
            b"work file\0both\0", b"both\0index\0", b"new\0"
        ]) as git:
            self.assertEqual(checks.changed(), {"work file", "both", "index", "new"})
            self.assertIn("--cached", git.call_args_list[1].args[0])
            self.assertIn("--exclude-standard", git.call_args_list[2].args[0])
        with self.assertRaises(ValueError):
            checks.changed("--help")

    def test_cross_package(self):
        files = {"mod/src/main/java/dev/bs2mc/" + name + ".java"
                 for name in ("entity/EnemyCombatGoal", "combat/AttackZone")}
        lines = "\n".join(checks.suggest(files))
        self.assertIn("--tests dev.bs2mc.entity.BeastChargeTest", lines)
        self.assertIn("--tests dev.bs2mc.combat.AttackZoneTest", lines)
        self.assertIn("runGameTestServer", lines)

    def test_shared_class(self):
        lines = "\n".join(checks.suggest({"mod/src/main/java/dev/bs2mc/story/StoryState.java"}))
        self.assertIn("./gradlew test)", lines)
        self.assertIn("story_battle_reload", lines)
        self.assertIn("check-jar.py", lines)

    def test_devshot(self):
        lines = list(checks.suggest({"mod/src/main/java/dev/bs2mc/dev/DevShotClient.java",
                                    "tools/dev/shot_check.py"}))
        self.assertEqual(lines.count("bash tools/dev/check-shot.sh"), 1)

    def test_ward_export(self):
        lines = list(checks.suggest({"tools/dev/check-ward.sh", "tools/lib/cottage.mjs",
                                     "tools/voxelize-map.mjs"}))
        self.assertEqual(lines.count("node --test tools/inspect/*.test.mjs"), 1)
        self.assertIn("bash tools/dev/check-shot.sh", lines)
        self.assertIn("check-ward.sh --cottage", "\n".join(lines))
        self.assertIn("BS2_OUT_DIR", "\n".join(lines))

    def test_map_selection(self):
        lines = list(checks.suggest({"tools/lib/start-maps.mjs", "tools/inspect/transfer.mjs"}))
        self.assertIn("node --test tools/inspect/*.test.mjs", lines)
        self.assertIn("без gamedata и vendor", "\n".join(lines))

    def test_docs_and_tools(self):
        lines = "\n".join(checks.suggest({"README.md", "tools/dev/check-opening.sh", "new file"}))
        self.assertIn("context.py --check", lines)
        self.assertIn("tools/atlas/check_docs.py", lines)
        self.assertIn("check-shot.sh", lines)
        self.assertIn("new file", lines)
        self.assertNotIn("gradlew", lines)


if __name__ == "__main__":
    unittest.main()
