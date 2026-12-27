"""Regression tests for the documentation reader. Never edit the user's files."""
import unittest
from unittest.mock import patch

import context


class HandoffTest(unittest.TestCase):
    def plan(self, transform):
        original = context.lines
        changed = transform(original(context.PLAN).copy())
        return patch.object(context, "lines", lambda path: changed if path == context.PLAN else original(path))

    def test_later_evidence_and_grouping(self):
        refs = list(context.evidence({"W53", "W69"}))
        self.assertIn("PLAYTEST-2026-12-20.md", refs[0])
        self.assertEqual(sum("Движение и лифты" in r for r in refs), 1)
        self.assertTrue(any("PLAYTEST-2026-12-19.md" in r for r in refs))
        self.assertIn("(31,53)", "\n".join(context.evidence({"W63"}, True)))

    def test_missing_or_corrupt_index(self):
        target = next(r for r in context.lines(context.PLAN) if r.startswith("| [Движение и лифты]"))
        for replacement in ("", target.replace("W53", "W998"), target.replace("#движение", "#test"), target+"\n"+target):
            with self.subTest(row=replacement), self.plan(lambda rows: [replacement if r == target else r for r in rows]):
                with self.assertRaises(ValueError):
                    context.check_queue()
        with self.plan(lambda rows: [r for r in rows if not r.startswith("| W69 ")]):
            with self.assertRaisesRegex(ValueError, "W69"):
                context.check_queue()

    def test_each_focus_reads_one_route(self):
        index = context.focus_index()
        for key in index:
            with self.subTest(key=key):
                text = context.focus(key, index)
                self.assertIn(index[key], text)
                self.assertEqual([r for r in text.splitlines() if r.startswith("## ")], ["## " + key])
        with self.assertRaisesRegex(ValueError, "PROGRESS"):
            context.focus("unknown/topic", index)

    def test_invalid_priorities_and_routes(self):
        original = context.lines
        rows = original("PROGRESS.md")
        row = next(r for r in rows if r.startswith("| P"))
        for bad in ("", row.replace("| P", "| X"), row.replace("#", "#oops"), row + "|",
                    row.rsplit("|", 2)[0] + " | |", row + "\n" + row):
            changed = "\n".join(rows).replace(row, bad).splitlines()
            with self.subTest(bad=bad), patch.object(context, "lines", lambda p: changed if p == "PROGRESS.md" else original(p)):
                with self.assertRaises(ValueError):
                    context.focus_index()

    def test_default_reads_only_handoff(self):
        with patch.object(context, "lines", return_value=["# Передача", "Текущая задача"]) as read:
            self.assertEqual(list(context.startup()), ["[PROGRESS.md:1]\n# Передача\nТекущая задача"])
            read.assert_called_once_with("PROGRESS.md")

    def test_deferred_and_locations_on_demand(self):
        deferred = list(context.reminders(set(), True))
        self.assertTrue(all(entry.startswith("При условии · ") for entry in deferred))
        for keys, state, *_ in context.followups():
            if state == "При условии":
                self.assertTrue(any(" ".join(keys) + " — " in entry for entry in deferred))
        self.assertIn("shot_gallery.py", "\n".join(context.locations()))

    def test_inventory(self):
        self.assertGreaterEqual(context.check_queue(), 130)
        for key in ("A1", "A10", "A20", "W19", "W51", "D20", "P06", "V05", "U06"):
            self.assertIn(key, next(context.select(key)))
        self.assertIn("W06–08", "\n".join(context.select("W07")))
        self.assertIn("Статус A8 и A9", "\n".join(context.select("A9")))

    def test_playtest_evidence_for_current_work(self):
        blockers = "\n".join(context.select("W52"))
        self.assertIn("9/e25", blockers)
        self.assertIn("152/e2", blockers)
        self.assertNotIn("П4-03", blockers)
        decor = "\n".join(context.select("W55"))
        for case in ("П4-13", "П4-19", "П4-20", "П4-21"):
            self.assertIn(case, decor)
        self.assertIn("StoryRunner.facing", decor)
        self.assertNotIn("П4-14", decor)

    def test_missing_case_or_whole_design_task(self):
        with self.plan(lambda rows: [r.replace("П4-14–18", "П4-14–17") for r in rows]):
            with self.assertRaisesRegex(ValueError, "П4"):
                context.check_queue()
        for key in ("W59", "W60", "W61", "W62", "W63"):
            with self.plan(lambda rows: [r for r in rows if key not in r]):
                with self.assertRaisesRegex(ValueError, key):
                    context.check_queue()

    def test_summary_tracks_open_groups(self):
        summary = "\n".join(context.open_tasks())
        self.assertIn(summary, "\n".join(context.startup(full=True)))
        for keys, state, *_ in context.followups():
            marker = " ".join(keys) + " — "
            count = sum(line.startswith(marker) for line in summary.splitlines())
            self.assertEqual(count, int(state in {"Очередь", "При условии"}), keys)

    def test_deferred_task_survives_handoff_and_retires(self):
        row = "| W999 | При условии | **Пример**. После обновления 123abcd | W58 |"
        for state in ("При условии", "Очередь", "Готово", "Снято"):
            with self.subTest(state=state):
                entry = row.replace("При условии", state)
                with self.plan(lambda rows: [entry if r.startswith("| W58 |") else r for r in rows]):
                    self.assertEqual("W999 — Пример" in "\n".join(context.startup(full=True)),
                                     state in {"Очередь", "При условии"})

    def test_missing_summary_title(self):
        with self.plan(lambda rows: ["| W58 | Очередь | Без названия | W50 |"
                                     if r.startswith("| W58 |") else r for r in rows]):
            with self.assertRaisesRegex(ValueError, "W58"):
                list(context.startup(full=True))

    def test_related_and_retired(self):
        self.assertTrue(any("A20" in x for x in context.reminders({"W51"})))
        self.assertTrue(any("W08" in x for x in context.reminders({"W36"})))
        self.assertFalse(any("W16" in x for x in context.reminders({"W31"})))
        self.assertTrue(any("Снято · W16" in x for x in context.reminders({"W16"})))
        self.assertTrue(context.triggered("W45–49", {"W48"}))
        self.assertFalse(context.triggered("A10", {"A1"}))

    def test_broken_rows(self):
        def corrupt(rows, replacement):
            i = next(i for i, row in enumerate(rows) if row.startswith("| W16 |"))
            rows[i:i+1] = replacement
            return rows

        for replacement in ([], ["| W16 | Снято | Нет основания | W31 |"],
                            ["| W16 | Очередь | Проверка | W999 |"],
                            ["| W16 | При условии | **Пример** |  |"],
                            ["| W16 | Очередь | Проверка | W31 |"] * 2):
            with self.subTest(replacement=replacement), self.plan(lambda r: corrupt(r, replacement)):
                with self.assertRaises(ValueError):
                    context.check_queue()

    def test_new_task_requires_registration(self):
        with self.plan(lambda rows: rows + ["### W999 · Пример", "Проверка"]):
            with self.assertRaisesRegex(ValueError, "W999"):
                context.check_queue()


if __name__ == "__main__":
    unittest.main()
