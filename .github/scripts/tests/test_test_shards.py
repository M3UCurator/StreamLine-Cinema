"""Tests for .github/scripts/test_shards.py.

The workflow runs the JVM suite in parallel shards. A test class that falls
outside every shard would silently stop running, so the split must cover each
class exactly once.
"""

import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import test_shards as shards  # noqa: E402


class ShardTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.write("com/streamline/cinema/data/AlphaTest.kt", 5)
        self.write("com/streamline/cinema/data/BetaTest.kt", 4)
        self.write("com/streamline/cinema/ui/player/GammaTest.kt", 3)
        self.write("com/streamline/cinema/ui/SplashTest.kt", 2)

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, relative, tests):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        body = "package x\n\nclass T {\n" + "    @Test fun t() {}\n" * tests + "}\n"
        path.write_text(body)
        return path

    def test_every_test_class_is_discovered_once(self):
        found = shards.discover(self.root)
        self.assertEqual(
            [
                ("com.streamline.cinema.data.AlphaTest", 5),
                ("com.streamline.cinema.data.BetaTest", 4),
                ("com.streamline.cinema.ui.SplashTest", 2),
                ("com.streamline.cinema.ui.player.GammaTest", 3),
            ],
            found,
        )

    def test_files_without_tests_are_ignored(self):
        self.write("com/streamline/cinema/data/Helper.kt", 0)
        names = [name for name, _ in shards.discover(self.root)]
        self.assertNotIn("com.streamline.cinema.data.Helper", names)

    def test_commented_out_tests_are_not_counted(self):
        path = self.root / "com/streamline/cinema/data/CommentedTest.kt"
        path.write_text(
            "class CommentedTest {\n"
            "    // @Test fun old() {}\n"
            "    @Test fun live() {}\n"
            "}\n"
        )
        found = dict(shards.discover(self.root))
        self.assertEqual(1, found["com.streamline.cinema.data.CommentedTest"])

    def test_shards_cover_every_class_exactly_once(self):
        tests = shards.discover(self.root)
        for count in (1, 2, 3):
            problems, _ = shards.verify(tests, count)
            self.assertEqual([], problems, f"{count} shards")

    def test_shards_are_balanced_by_test_count(self):
        tests = shards.discover(self.root)
        buckets, loads = shards.deal(tests, 2)
        self.assertEqual(14, sum(loads))
        self.assertLessEqual(max(loads) - min(loads), 5)
        # 5 + 2 and 4 + 3: the greedy deal lands on the closest pair.
        self.assertEqual([7, 7], sorted(loads))
        self.assertEqual(4, len(buckets[0]) + len(buckets[1]))

    def test_a_single_shard_holds_everything(self):
        buckets, loads = shards.deal(shards.discover(self.root), 1)
        self.assertEqual(4, len(buckets[0]))
        self.assertEqual([14], loads)

    def test_verify_flags_an_empty_shard(self):
        problems, _ = shards.verify(shards.discover(self.root), 9)
        self.assertTrue(any("is empty" in problem for problem in problems))

    def test_same_split_every_run(self):
        tests = shards.discover(self.root)
        first, _ = shards.deal(tests, 2)
        second, _ = shards.deal(list(reversed(tests)), 2)
        self.assertEqual(first, second)


if __name__ == "__main__":
    unittest.main()
