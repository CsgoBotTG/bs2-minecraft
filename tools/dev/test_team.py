"""Exercise the three chat branches using only local, disposable Git repositories."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import team


class SessionTest(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        mock = patch.object(team, 'ROOT', self.root)
        mock.start()
        self.addCleanup(mock.stop)
        team.git("init", "-q", "-b", "codex/opening-runtime")
        team.git("config", "user.email", "test@example.invalid")
        team.git("config", "user.name", "Local Test")
        team.git("init", "-q", "--bare", ".git/test-remote")
        team.git("remote", "add", "origin", ".git/test-remote")
        self.save("README.md")
        self.base = team.git("rev-parse", "HEAD")
        for role in team.ROLES:
            team.git("branch", f"codex/{role}")
        team.git("push", "-q", "origin", "--all")
        team.git("switch", "-q", "codex/crown")
        self.path = "tools/lib/regions/crown/castle.mjs"

    def save(self, path):
        p = self.root / path
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text("test\n")
        team.git("add", "--", path)
        team.git("commit", "-qm", "example")

    def test_only_own_branch_and_files(self):
        with self.assertRaises(ValueError):
            team.worker("check", "tide", self.base)
        (self.root / "shared.md").touch()
        with self.assertRaisesRegex(ValueError, "shared.md"):
            team.worker("check", "crown", self.base)
        self.save("shared.md")
        team.git("rm", "-q", "shared.md")
        team.git("commit", "-qm", "remove file")
        with self.assertRaisesRegex(ValueError, "shared.md"):
            team.worker("check", "crown", self.base)

    def test_ordinary_push_and_review(self):
        with self.assertRaises(ValueError):
            team.origin(push=True)
        with patch.object(team, "origin"):
            for role, path in zip(team.ROLES, [self.path, "tools/inspect/tide-coast.test.mjs",
                    "mod/src/main/java/dev/bs2mc/client/Bs2EnemyRenderer.java",
                    "mod/src/main/java/dev/bs2mc/client/HeldItemView.java"]):
                team.git("switch", "-q", f"codex/{role}")
                self.save(path)
                team.worker("publish", role, self.base)
            team.git("switch", "-q", "codex/opening-runtime")
            team.review(self.base)
            self.assertEqual(self.base, team.git("rev-parse", "HEAD"))
            for role in team.ROLES:
                patch_data = team.git("diff", "--binary", self.base, team.fetch(role))
                subprocess.run(["git", "apply", "--index"], cwd=self.root, check=True,
                               input=patch_data + "\n", text=True)
            self.assertEqual(len(team.names("diff", "--cached", "--name-only")), len(team.ROLES))
            with self.assertRaisesRegex(ValueError, "Пересечение"):
                team.review(self.base)

    def test_no_publish_of_another_copy_or_stale_commit(self):
        self.save(self.path)
        with patch.object(team, "origin"):
            (self.root / self.path).write_text("pending\n")
            with self.assertRaises(ValueError):
                team.worker("publish", "crown", self.base)
            team.git("add", self.path)
            team.git("commit", "-qm", "second")
            team.worker("publish", "crown", self.base)
            self.assertEqual(team.git("rev-parse", "refs/remotes/origin/codex/tide"), self.base)
            self.assertEqual(team.git("rev-parse", "refs/remotes/origin/codex/opening-runtime"), self.base)
            team.git("switch", "-q", "--detach", self.base)
            team.git("branch", "-m", "codex/crown", "saved")
            team.git("switch", "-qc", "codex/crown")
            self.save("tools/lib/regions/crown/duchess.mjs")
            with self.assertRaises(subprocess.CalledProcessError):
                team.worker("publish", "crown", self.base)
            self.assertEqual(team.git("rev-parse", "saved"), team.fetch("crown"))
            team.git("switch", "-q", "--detach", self.base)
            with self.assertRaises(ValueError):
                team.worker("publish", "crown", self.base)

    def test_later_worker_shares_setup_with_integrator(self):
        team.git("switch", "-q", "codex/opening-runtime")
        self.save("tools/dev/team.py")
        start = team.git("rev-parse", "HEAD")
        team.git("branch", "-m", "codex/hero", "original-hero")
        team.git("switch", "-qc", "codex/hero")
        team.git("push", "-q", "origin", "codex/hero")
        self.save("mod/src/main/java/dev/bs2mc/client/HeroScreen.java")
        with patch.object(team, "origin"):
            team.worker("publish", "hero", start)
            team.git("switch", "-q", "codex/opening-runtime")
            team.review(self.base)
        self.assertFalse(team.allowed("battle", "mod/src/main/java/dev/bs2mc/client/HeroScreen.java"))
        self.assertFalse(team.allowed("hero", "mod/src/main/java/dev/bs2mc/client/AnimRenderer.java"))

    def test_each_worker_can_only_extend_its_own_region(self):
        for role in team.ROLES:
            for owner in team.ROLES:
                for path in [f"tools/lib/regions/{owner}/extra.mjs", f"tools/inspect/{owner}-dlc.test.mjs"]:
                    self.assertEqual(role == owner, team.allowed(role, path))
            self.assertFalse(team.allowed(role, f"tools/inspect/{role}-fake/foreign.test.mjs"))

    def test_boundaries(self):
        for role in team.ROLES:
            for path in ["tools/voxelize-map.mjs", "PROGRESS.md", "tools/lib/regions/index.mjs",
                         "mod/src/main/java/dev/bs2mc/client/WorldAtmosphere.java",
                         "tools/lib/regions/crown/../tide/coast.mjs", "gamedata/Data/Map001.rvdata2"]:
                self.assertFalse(team.allowed(role, path))
        self.assertFalse(team.allowed("tide", self.path))
        self.assertTrue(team.allowed("battle", "mod/src/test/java/dev/bs2mc/rpg/SkillsTest.java"))
        self.assertFalse(team.allowed("battle", "mod/src/main/java/dev/bs2mc/rpg/Hero.java"))


if __name__ == "__main__":
    unittest.main()
