#!/usr/bin/env python3
"""Assign the JVM test classes to balanced CI shards.

Scans `app/src/test/java` for Kotlin test files that contain `@Test`, turns each
file into its class name and deals the classes to the shards by test count. The
largest class goes to the lightest shard next, so the shards finish close to
each other. Every test class lands in exactly one shard, and a new test file is
picked up without editing the workflow.

    python3 .github/scripts/test_shards.py --shards 2 --shard 0   # class names
    python3 .github/scripts/test_shards.py --shards 2 --verify    # coverage check
"""

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TEST_SOURCE = ROOT / "app" / "src" / "test" / "java"

# A @Test annotation at the start of a line; commented-out tests do not match.
TEST_ANNOTATION = re.compile(r"^\s*@Test\b", re.MULTILINE)


def discover(root=TEST_SOURCE):
    """[(class name, number of @Test methods)] for every test file under root."""
    root = Path(root)
    found = []
    for path in sorted(root.rglob("*.kt")):
        text = path.read_text(encoding="utf-8", errors="replace")
        count = len(TEST_ANNOTATION.findall(text))
        if count == 0:
            continue
        class_name = ".".join(path.relative_to(root).with_suffix("").parts)
        found.append((class_name, count))
    return found


def deal(tests, shards):
    """Split tests into shards buckets; returns (buckets of sorted class names, test counts)."""
    if shards < 1:
        raise ValueError("shards must be at least 1")
    buckets = [[] for _ in range(shards)]
    loads = [0] * shards
    # Largest first, so the lightest shard always takes the next heavy class.
    for name, count in sorted(tests, key=lambda item: (-item[1], item[0])):
        target = min(range(shards), key=lambda index: (loads[index], index))
        buckets[target].append(name)
        loads[target] += count
    return [sorted(bucket) for bucket in buckets], loads


def verify(tests, shards):
    """Return (problems, loads) about the split: every class once, no empty shard."""
    buckets, loads = deal(tests, shards)
    problems = []
    seen = {}
    for bucket in buckets:
        for name in bucket:
            seen[name] = seen.get(name, 0) + 1
    names = {name for name, _ in tests}
    for name in sorted(names):
        if seen.get(name, 0) != 1:
            problems.append(f"{name} is in {seen.get(name, 0)} shards, expected 1")
    for name in sorted(seen):
        if name not in names:
            problems.append(f"{name} is not a discovered test class")
    for index, bucket in enumerate(buckets):
        if not bucket:
            problems.append(f"shard {index} is empty")
    return problems, loads


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--shards", type=int, default=2, help="total number of shards")
    parser.add_argument("--shard", type=int, help="which shard to print (0-based)")
    parser.add_argument("--verify", action="store_true", help="check coverage instead of printing")
    parser.add_argument("--root", help="test source root (default: app/src/test/java)")
    args = parser.parse_args(argv)

    tests = discover(args.root or TEST_SOURCE)
    if not tests:
        print("error: no test classes found", file=sys.stderr)
        raise SystemExit(1)

    if args.verify:
        problems, loads = verify(tests, args.shards)
        print(f"{len(tests)} test classes in {args.shards} shards: {loads} tests")
        for problem in problems:
            print(f"error: {problem}", file=sys.stderr)
        if problems:
            raise SystemExit(1)
        return

    if args.shard is None:
        print("error: pass --shard N or --verify", file=sys.stderr)
        raise SystemExit(1)
    if not 0 <= args.shard < args.shards:
        print(f"error: --shard must be 0..{args.shards - 1}", file=sys.stderr)
        raise SystemExit(1)
    buckets, _ = deal(tests, args.shards)
    for name in buckets[args.shard]:
        print(name)


if __name__ == "__main__":
    main(sys.argv[1:])
