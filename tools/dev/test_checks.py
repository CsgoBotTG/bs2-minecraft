"""Read-only regression checks for checks.py."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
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

    def test_staged_local_files(self):
        rules = (checks.ROOT / ".gitignore").read_bytes()
        with TemporaryDirectory() as temp, patch.object(checks, "ROOT", Path(temp)):
            def git(*args):
                subprocess.run(["git", *args], cwd=temp, check=True, capture_output=True)

            git("init", "-q")
            data = checks.ROOT / "gamedata" / "Data" / "map"
            data.parent.mkdir(parents=True)
            data.write_text("before")
            git("add", "gamedata")
            git("-c", "user.name=Test", "-c", "user.email=test@example.invalid", "commit", "-m", "fixture")
            (checks.ROOT / ".gitignore").write_bytes(rules)
            wrapper = checks.ROOT / "mod/gradle/wrapper/gradle-wrapper.jar"
            wrapper.parent.mkdir(parents=True)
            wrapper.touch()
            git("add", ".gitignore", "mod/gradle/wrapper/gradle-wrapper.jar")
            checks.check_staged()
            data.write_text("after")
            git("add", "-u")
            with self.assertRaisesRegex(ValueError, "gamedata"):
                checks.check_staged()
            data.write_text("before")
            git("add", "-u")
            checks.check_staged()
            (checks.ROOT / "private build.zip").touch()
            git("add", "-f", "private build.zip")
            with self.assertRaisesRegex(ValueError, "private build"):
                checks.check_staged()

    def test_campaign_and_docs(self):
        commands = list(checks.suggest({"tools/dev/campaign_paths.py", "tools/atlas/check_docs.py"}))
        self.assertIn("python3 -B tools/dev/campaign_test.py", commands)
        self.assertIn("node --test tools/dev/campaign_data.test.mjs", commands)
        self.assertIn("python3 tools/atlas/check_docs.py", commands)

    def test_cross_package(self):
        files = {"mod/src/main/java/dev/bs2mc/" + name + ".java"
                 for name in ("entity/EnemyCombatGoal", "combat/AttackZone")}
        # Keep the focused command deterministic as new combat tests are added.
        root = checks.ROOT / checks.TESTS / "dev/bs2mc"
        cases = [root / "entity/BeastChargeTest.java", root / "combat/AttackZoneTest.java"]
        with patch("checks.Path.rglob", return_value=cases):
            lines = "\n".join(checks.suggest(files))
        self.assertIn("--tests dev.bs2mc.entity.BeastChargeTest", lines)
        self.assertIn("--tests dev.bs2mc.combat.AttackZoneTest", lines)
        self.assertIn("runGameTestServer", lines)

    def test_large_combat_selection_runs_the_whole_suite(self):
        cases = [checks.ROOT / checks.TESTS / f"combat/Example{i}Test.java" for i in range(6)]
        with patch("checks.Path.rglob", return_value=cases), patch("checks.Path.read_text", return_value="AttackZone"):
            lines = list(checks.junit({"combat/AttackZone.java"}))
        self.assertIn("(cd mod && ./gradlew test)", lines)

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

    def test_handoff(self):
        lines = list(checks.suggest({"tools/dev/shot_gallery.py", "tools/dev/shot_pairs.py"}))
        for test in ("test_shot_gallery", "test_shot_pairs"):
            self.assertEqual(lines.count(f"python3 -B tools/dev/{test}.py"), 1)
        lines = list(checks.suggest({"tools/dev/start-session.sh", "tools/dev/shot_pairs.py"}))
        self.assertIn("bash tools/dev/start-session.sh", lines)
        self.assertIn("python3 -B -m unittest discover -s tools/dev", lines)
        self.assertNotIn("python3 -B tools/dev/test_shot_pairs.py", lines)

    def test_related_issues_from_changed_classes(self):
        from context import reminders, select
        paths = {"mod/src/main/java/dev/bs2mc/story/" + name + ".java"
                 for name in ("StoryRunner", "PartyDeath", "StoryBattle", "DoorFrame", "EnemyRoster",
                              "Skills", "SkillGesture")}
        lines = [s for s in checks.suggest(paths) if "context.py --queue " in s]
        self.assertEqual(len(lines), 1)
        ids = lines[0].split()[3:]
        self.assertEqual(len(ids), len(set(ids)))
        for key in ids:
            self.assertTrue(next(select(key)))
        self.assertTrue({"W53", "W61", "W64", "W55"}.issubset(ids))
        self.assertTrue(any("W66" in row for row in reminders(set(ids))))

    def test_docs_and_tools(self):
        lines = "\n".join(checks.suggest({"README.md", "tools/dev/check-opening.sh", "new file"}))
        self.assertIn("context.py --check", lines)
        self.assertIn("tools/atlas/check_docs.py", lines)
        self.assertIn("check-shot.sh", lines)
        self.assertIn("new file", lines)
        self.assertNotIn("gradlew", lines)


if __name__ == "__main__":
    unittest.main()
