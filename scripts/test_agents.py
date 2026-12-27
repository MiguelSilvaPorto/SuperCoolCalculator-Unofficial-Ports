"""Tests of agents.py with invented repositories. Run: python scripts/test_agents.py"""
import concurrent.futures
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOL = Path(__file__).with_name("agents.py")
OK = f'"{sys.executable}" -c "pass"'
BAD = f'"{sys.executable}" -c "raise SystemExit(3)"'


def sh(*args, cwd):
    p = subprocess.run(args, cwd=cwd, capture_output=True, text=True, encoding="utf-8")
    assert p.returncode == 0, p.stderr
    return p.stdout.strip()


class Agents(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        base = Path(self.temp.name).resolve()
        self.remote, self.repo = base / "remote.git", base / "repo"
        sh("git", "init", "-q", "--bare", "-b", "main", str(self.remote), cwd=base)
        sh("git", "clone", "-q", str(self.remote), str(self.repo), cwd=base)
        for k, v in (("user.name", "t"), ("user.email", "t@example.invalid"), ("core.autocrlf", "false")):
            sh("git", "config", k, v, cwd=self.repo)
        (self.repo / ".gitignore").write_text(".worktrees/\n")
        (self.repo / "a.txt").write_text("1\n2\n3\n4\n5\n6\n7\n8\n9\n")
        (self.repo / "b.txt").write_text("b\n")
        sh("git", "add", "-A", cwd=self.repo)
        sh("git", "commit", "-qm", "first", cwd=self.repo)
        sh("git", "push", "-q", "origin", "HEAD:main", cwd=self.repo)

    def tearDown(self):
        self.temp.cleanup()

    def run_tool(self, *args, code=0, cwd=None):
        p = subprocess.run([sys.executable, str(TOOL), *args], cwd=cwd or self.repo, capture_output=True, text=True,
                           encoding="utf-8")
        self.assertEqual(code, p.returncode, p.stdout + p.stderr)
        return p.stdout + p.stderr

    def start(self, slug, *more, code=0):
        self.run_tool("start", "omp", slug, "-m", "x", *more, code=code)
        return self.repo / ".worktrees" / slug

    def commit(self, folder, name, text):
        (folder / name).parent.mkdir(parents=True, exist_ok=True)
        (folder / name).write_text(text)
        sh("git", "add", "-A", cwd=folder)
        sh("git", "commit", "-qm", name, cwd=folder)

    def main(self, where=None):
        return sh("git", "rev-parse", "main", cwd=where or self.repo)

    def test_finish_publishes_and_cleans_up(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "new\n")
        self.run_tool("finish", "one", "--test", OK)
        self.assertEqual("new\n", (self.repo / "a.txt").read_text())
        self.assertEqual(self.main(), self.main(self.remote))
        self.assertFalse(one.exists())
        self.assertEqual("main", sh("git", "branch", "--format=%(refname:short)", cwd=self.repo))
        self.assertIn("free", self.run_tool("who", "a.txt"))

    def test_same_file_is_refused_or_queued_and_handed_on(self):
        one = self.start("one", "--claim", "src")
        self.start("two", "--claim", "SRC/Main.java", code=1)
        self.assertFalse((self.repo / ".worktrees" / "two").exists())
        self.start("two", "--claim", "src/Main.java", "--queue")
        self.commit(one, "src/Main.java", "one\n")
        self.assertIn("two", self.run_tool("finish", "one", "--test", OK))
        self.assertIn("two", self.run_tool("who", "src/Main.java"))

    def test_claim_is_all_or_nothing(self):
        self.start("one", "--claim", "a.txt")
        self.start("two")
        self.run_tool("claim", "b.txt", "a.txt", "--task", "two", code=1)
        self.assertIn("free", self.run_tool("who", "b.txt"))

    def test_foreign_file_blocks_finish(self):
        self.start("one", "--claim", "a.txt")
        two = self.start("two")
        self.commit(two, "a.txt", "stolen\n")
        before = self.main()
        self.run_tool("check", "two", code=1)
        self.run_tool("finish", "two", "--test", OK, code=1)
        self.assertEqual(before, self.main(self.remote))

    def test_failed_test_open_change_and_conflict_leave_main_alone(self):
        one, two = self.start("one"), self.start("two")
        self.commit(one, "a.txt", "one\n")
        self.commit(two, "a.txt", "two\n")
        before = self.main()
        self.run_tool("finish", "one", "--test", BAD, code=1)
        (one / "loose.txt").write_text("x")
        self.run_tool("finish", "one", "--test", OK, code=1)
        (one / "loose.txt").unlink()
        self.assertEqual(before, self.main())
        self.assertIn("a.txt", self.run_tool("conflicts", "two"))
        self.run_tool("finish", "one", "--test", OK)
        after = self.main()
        self.assertIn("a.txt", self.run_tool("finish", "two", "--test", OK, code=1))
        self.assertEqual(after, self.main(self.remote))
        self.assertEqual("", sh("git", "status", "--porcelain", cwd=two))

    def test_two_parts_of_one_file_join(self):
        one, two = self.start("one"), self.start("two")
        self.commit(one, "a.txt", "ONE\n2\n3\n4\n5\n6\n7\n8\n9\n")
        self.commit(two, "a.txt", "1\n2\n3\n4\n5\n6\n7\n8\nNINE\n")
        self.run_tool("finish", "one", "--test", OK)
        self.run_tool("finish", "two", "--test", OK)
        self.assertEqual("ONE\n2\n3\n4\n5\n6\n7\n8\nNINE\n", (self.repo / "a.txt").read_text())

    def test_main_that_moves_on_the_remote_is_joined_and_tested_again(self):
        one = self.start("one")
        self.commit(one, "b.txt", "one\n")
        other = Path(self.temp.name) / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.temp.name)
        mark = Path(self.temp.name) / "mark"
        script = Path(self.temp.name) / "moves.py"
        script.write_text(
            "import pathlib, subprocess\n"
            f"m = pathlib.Path({str(mark)!r}); o = {str(other)!r}\n"
            "n = int(m.read_text()) if m.exists() else 0\nm.write_text(str(n + 1))\n"
            "if n == 0:\n"
            "    pathlib.Path(o, 'c.txt').write_text('c')\n"
            "    g = ['git', '-c', 'user.name=o', '-c', 'user.email=o@example.invalid']\n"
            "    subprocess.run(g + ['add', '-A'], cwd=o, check=True)\n"
            "    subprocess.run(g + ['commit', '-qm', 'c'], cwd=o, check=True)\n"
            "    subprocess.run(g + ['push', '-q', 'origin', 'HEAD:main'], cwd=o, check=True)\n")
        self.run_tool("finish", "one", "--test", f'"{sys.executable}" "{script}"')
        self.assertEqual("2", mark.read_text())
        self.assertTrue((self.repo / "c.txt").exists())
        self.assertEqual("one\n", (self.repo / "b.txt").read_text())

    def test_mod_code_needs_a_proof(self):
        one = self.start("one")
        self.commit(one, "versions/1.7.10/src/main/java/A.java", "class A {}\n")
        self.assertIn("--proof", self.run_tool("finish", "one", "--test", OK, code=1))
        self.run_tool("finish", "one", "--test", OK, "--proof", "played")
        self.assertIn("played", (self.repo / ".git" / "agents" / "log.tsv").read_text("utf-8"))

    def test_drop_keeps_the_branch(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "later\n")
        self.run_tool("drop", "one")
        self.assertFalse(one.exists())
        self.assertIn("agent/omp/one", sh("git", "branch", "--list", "agent/*", cwd=self.repo))
        self.assertIn("free", self.run_tool("who", "a.txt"))

    def test_adopt_and_base(self):
        old = self.repo / ".worktrees" / "old"
        sh("git", "worktree", "add", "-q", "-b", "1.7.10/old", str(old), "main", cwd=self.repo)
        self.commit(old, "b.txt", "old\n")
        self.run_tool("adopt", "omp", "old", str(old), "-m", "x", "--claim", "b.txt")
        self.assertEqual("old\n", (self.start("new", "--base", "1.7.10/old") / "b.txt").read_text())
        self.assertIn("old", self.run_tool("status"))

    def test_bad_names_and_paths(self):
        self.start("Bad Name", code=1)
        for bad in ("../x", "C:/x", "a/../../x"):
            self.start("one", "--claim", bad, code=1)

    def test_many_at_once(self):
        with concurrent.futures.ThreadPoolExecutor(6) as pool:
            list(pool.map(lambda i: self.start(f"task{i}", "--claim", f"dir{i}"), range(6)))
        for i in range(6):
            self.commit(self.repo / ".worktrees" / f"task{i}", f"dir{i}/f.txt", str(i))
        with concurrent.futures.ThreadPoolExecutor(6) as pool:
            list(pool.map(lambda i: self.run_tool("finish", f"task{i}", "--test", OK), range(6)))
        self.assertEqual(6, len(list(self.repo.glob("dir*/f.txt"))))
        self.assertEqual(self.main(), self.main(self.remote))


def parallel():
    """Each test has a repository of its own, so four run at the same time; about one minute in all."""
    names = unittest.TestLoader().getTestCaseNames(Agents)

    def one(name):
        p = subprocess.run([sys.executable, "-B", __file__, f"Agents.{name}"], capture_output=True, text=True, encoding="utf-8")
        return name, p.returncode, p.stderr

    failed = 0
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        for name, code, text in pool.map(one, names):
            print("ok    " if code == 0 else "FAILED", name, "" if code == 0 else text, flush=True)
            failed += code != 0
    print(f"{len(names)} tests, {failed} failed")
    return 1 if failed or not names else 0


if __name__ == "__main__":
    if len(sys.argv) > 1:
        unittest.main()
    else:
        sys.exit(parallel())
