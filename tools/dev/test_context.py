"""Regression tests for the documentation reader. Never edit the user's files."""
import unittest
from unittest.mock import patch

import context


class HandoffTest(unittest.TestCase):
    def plan(self, transform):
        original = context.lines
        changed = transform(original(context.PLAN).copy())
        return patch.object(context, "lines", lambda path: changed if path == context.PLAN else original(path))

    def test_inventory(self):
        self.assertGreaterEqual(context.check_queue(), 112)
        for key in ("A1", "A10", "A20", "W19", "W51", "D20", "P06", "V05", "U06"):
            self.assertIn(key, next(context.select(key)))
        self.assertIn("W06–08", "\n".join(context.select("W07")))
        self.assertIn("Статус A8 и A9", "\n".join(context.select("A9")))

    def test_rotation(self):
        def rotate(rows):
            active = [i for i, row in enumerate(rows) if "| Очередь |" in row]
            rows.insert(active[-1], rows.pop(active[0]))
            return rows

        pending = [keys for keys, state, *_ in context.followups() if state == "Очередь"]
        if len(pending) < 2:
            self.skipTest("Fewer than two pending groups")
        with self.plan(rotate):
            start = "\n".join(context.startup())
            self.assertEqual(start.count("Первая проверка ·"), 1)
            self.assertIn("Первая проверка · " + " ".join(pending[1]) + " —", start)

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
