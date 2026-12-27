"""Tests of agents.py with invented repositories. Run: python scripts/test_agents.py"""
import concurrent.futures
import importlib.util
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOL = Path(__file__).with_name("agents.py")
OK = f'"{sys.executable}" -c "pass"'
BAD = f'"{sys.executable}" -c "raise SystemExit(3)"'


def clean_env():
    env = os.environ.copy()
    for k in list(env):
        if k == "GIT_CONFIG_COUNT" or k.startswith(("GIT_CONFIG_KEY_", "GIT_CONFIG_VALUE_")):
            del env[k]
    return env


def sh(*args, cwd, env=None):
    p = subprocess.run(args, cwd=cwd, capture_output=True, text=True, encoding="utf-8", env=env or clean_env())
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

    def run_tool(self, *args, code=0, cwd=None, env=None):
        p = subprocess.run([sys.executable, str(TOOL), *args], cwd=cwd or self.repo, capture_output=True, text=True,
                           encoding="utf-8", env=env or clean_env())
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

    def remote_branch(self, name):
        p = subprocess.run(["git", "rev-parse", "--verify", "--quiet", f"refs/heads/{name}"],
                           cwd=self.remote, capture_output=True, text=True, encoding="utf-8", env=clean_env())
        return p.stdout.strip() if p.returncode == 0 else None

    def branch_name(self, folder):
        return sh("git", "branch", "--show-current", cwd=folder)

    def github_remote(self):
        url = "https://github.com/acme/proj.git"
        sh("git", "remote", "set-url", "origin", url, cwd=self.repo)
        sh("git", "config", f"url.{self.remote}.insteadOf", url, cwd=self.repo)
        return url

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
        self.assertIn("a.txt", self.run_tool("conflicts", "two", code=1))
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

    def test_start_branch_name_is_checked_here_and_on_remote(self):
        one = self.start("one", "--branch", "1.7.10/quarry")
        self.assertEqual("1.7.10/quarry", self.branch_name(one))
        self.assertIn("1.7.10/quarry", self.run_tool("status"))
        out = self.run_tool("start", "omp", "two", "-m", "x", "--branch", "1.7.10/quarry", code=1)
        self.assertIn("collides", out)
        self.assertFalse((self.repo / ".worktrees" / "two").exists())
        out = self.run_tool("start", "omp", "bad", "-m", "x", "--branch", "main", code=1)
        self.assertIn("main cannot be a task branch", out)
        for bad in ("bad name", "../x", "foo..bar"):
            out = self.run_tool("start", "omp", "bad", "-m", "x", "--branch", bad, code=1)
            self.assertIn("not a valid branch name", out)
            self.assertNotIn("git worktree", out)
        self.assertFalse((self.repo / ".worktrees" / "bad").exists())
        self.start("ab", "--branch", "a/b")
        out = self.run_tool("start", "omp", "ab2", "-m", "x", "--branch", "a/b/c", code=1)
        self.assertIn("collides", out)
        self.start("xy", "--branch", "x/y/z")
        out = self.run_tool("start", "omp", "xy2", "-m", "x", "--branch", "x/y", code=1)
        self.assertIn("collides", out)
        other = Path(self.temp.name) / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.temp.name)
        sh("git", "push", "-q", "origin", "HEAD:refs/heads/remote/branch", cwd=other)
        out = self.run_tool("start", "omp", "r1", "-m", "x", "--branch", "remote/branch", code=1)
        self.assertIn("collides", out)
        out = self.run_tool("start", "omp", "r2", "-m", "x", "--branch", "remote/branch/sub", code=1)
        self.assertIn("collides", out)
        self.assertIsNone(self.remote_branch("a/b/c"))

    def test_send_pushes_only_branch_and_can_repeat(self):
        self.github_remote()
        one = self.start("one", "--branch", "1.7.10/quarry", "--claim", "a.txt")
        self.commit(one, "a.txt", "new\n")
        remote_main = self.main(self.remote)
        (self.repo / "m.txt").write_text("m\n")
        sh("git", "add", "-A", cwd=self.repo)
        sh("git", "commit", "-qm", "m", cwd=self.repo)
        local_main = self.main()
        out = self.run_tool("send", "one")
        sha = sh("git", "rev-parse", "1.7.10/quarry", cwd=self.repo)
        self.assertIn("1.7.10/quarry", out)
        self.assertIn(sha[:9], out)
        self.assertIn("https://github.com/acme/proj/tree/1.7.10/quarry", out)
        self.assertEqual(sha, self.remote_branch("1.7.10/quarry"))
        self.assertEqual(remote_main, self.main(self.remote))
        self.assertEqual(local_main, self.main())
        self.assertEqual(local_main, self.main(one))
        self.assertEqual("1.7.10/quarry", self.branch_name(one))
        self.assertEqual("new\n", (one / "a.txt").read_text())
        self.assertIn("one [omp]", self.run_tool("status"))
        self.commit(one, "a.txt", "newer\n")
        out = self.run_tool("send", "one")
        sha = sh("git", "rev-parse", "1.7.10/quarry", cwd=self.repo)
        self.assertIn(sha[:9], out)
        self.assertEqual(sha, self.remote_branch("1.7.10/quarry"))
        self.assertEqual(remote_main, self.main(self.remote))
        self.assertEqual(local_main, self.main())
        self.assertEqual("newer\n", (one / "a.txt").read_text())

    def test_send_stops_on_nothing_committed_and_open_changes(self):
        one = self.start("one", "--claim", "a.txt")
        out = self.run_tool("send", "one", code=1)
        self.assertIn("nothing", out.lower())
        self.assertIsNone(self.remote_branch("agent/omp/one"))
        self.commit(one, "a.txt", "new\n")
        (one / "loose.txt").write_text("x")
        out = self.run_tool("send", "one", code=1)
        self.assertIn("open changes", out)
        self.assertIsNone(self.remote_branch("agent/omp/one"))
        (one / "loose.txt").unlink()
        self.run_tool("send", "one")
        self.assertEqual(sh("git", "rev-parse", "HEAD", cwd=one), self.remote_branch("agent/omp/one"))

    def test_send_stops_without_remote(self):
        one = self.start("one")
        self.commit(one, "b.txt", "x\n")
        before = self.main()
        sh("git", "remote", "remove", "origin", cwd=self.repo)
        out = self.run_tool("send", "one", code=1)
        self.assertIn("no origin remote", out.lower())
        self.assertIsNone(self.remote_branch("agent/omp/one"))
        self.assertEqual(before, self.main())
        self.assertEqual("x\n", (one / "b.txt").read_text())

    def test_send_stops_for_files_of_other_tasks(self):
        self.start("one", "--claim", "a.txt")
        two = self.start("two", "--claim", "b.txt")
        self.commit(two, "a.txt", "stolen\n")
        before = self.main()
        out = self.run_tool("send", "two", code=1)
        self.assertIn("a.txt", out)
        self.assertIsNone(self.remote_branch("agent/omp/two"))
        self.assertEqual(before, self.main())
        self.assertEqual(before, self.main(self.remote))

    def test_send_stops_when_task_branch_is_main(self):
        one = self.start("one")
        self.commit(one, "b.txt", "x\n")
        before = self.main()
        state = self.repo / ".git" / "agents" / "state.json"
        data = json.loads(state.read_text("utf-8"))
        data["tasks"]["one"]["branch"] = "main"
        state.write_text(json.dumps(data), "utf-8")
        out = self.run_tool("send", "one", code=1)
        self.assertIn("main", out)
        self.assertEqual(before, self.main())
        self.assertEqual(before, self.main(self.remote))
        self.assertEqual("b\n", (self.repo / "b.txt").read_text())

    def test_send_never_forces_over_remote_commits(self):
        one = self.start("one")
        self.commit(one, "local.txt", "one\n")
        self.run_tool("send", "one")
        other = Path(self.temp.name) / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.temp.name)
        for k, v in (("user.name", "o"), ("user.email", "o@example.invalid"), ("core.autocrlf", "false")):
            sh("git", "config", k, v, cwd=other)
        sh("git", "checkout", "-q", "-b", "agent/omp/one", "origin/agent/omp/one", cwd=other)
        self.commit(other, "remote.txt", "remote\n")
        sh("git", "push", "-q", "origin", "HEAD:refs/heads/agent/omp/one", cwd=other)
        remote_tip = self.remote_branch("agent/omp/one")
        self.commit(one, "local2.txt", "two\n")
        local_tip = sh("git", "rev-parse", "HEAD", cwd=one)
        before = self.main()
        out = self.run_tool("send", "one", code=1)
        self.assertIn("not here", out)
        self.assertEqual(remote_tip, self.remote_branch("agent/omp/one"))
        self.assertEqual(local_tip, sh("git", "rev-parse", "HEAD", cwd=one))
        self.assertEqual(before, self.main())
        self.assertEqual(before, self.main(self.remote))
        self.assertEqual("", sh("git", "status", "--porcelain", cwd=one))

    def test_send_scans_keys_and_secret_files_without_printing_them(self):
        one = self.start("one")
        secrets = ["sk-test1234567890", "ghp_test1234567890", "gho_test1234567890",
                   "-----BEGIN RSA " + "PRIVATE KEY-----", 'api_key = "' + "very" + 'secretvalue"']
        self.commit(one, "notes.txt", "\n".join(["fine", *secrets]) + "\n")
        out = self.run_tool("send", "one", code=1)
        for number in range(2, 2 + len(secrets)):
            self.assertIn(f"notes.txt:{number}", out)
        for key in secrets:
            self.assertNotIn(key, out)
        self.assertIsNone(self.remote_branch("agent/omp/one"))
        self.assertEqual("", sh("git", "status", "--porcelain", cwd=one))
        two = self.start("two")
        self.commit(two, ".env", "SAFE=1\n")
        self.commit(two, "certs/server.pem", "safe\n")
        self.commit(two, "keys/id_rsa", "safe\n")
        out = self.run_tool("send", "two", code=1)
        for path in (".env", "certs/server.pem", "keys/id_rsa"):
            self.assertIn(path, out)
        self.assertIsNone(self.remote_branch("agent/omp/two"))
        three = self.start("three")
        self.commit(three, "safe.txt", "ok\n")
        self.run_tool("send", "three")
        sent = self.remote_branch("agent/omp/three")
        self.commit(three, "later.txt", "ok\nsk-late123456789\n")
        out = self.run_tool("send", "three", code=1)
        self.assertIn("later.txt:2", out)
        self.assertNotIn("sk-late123456789", out)
        self.assertEqual(sent, self.remote_branch("agent/omp/three"))

    def test_send_scans_only_commits_not_on_remote(self):
        one = self.start("one")
        self.commit(one, "safe.txt", "ok\n")
        self.run_tool("send", "one")
        other = Path(self.temp.name) / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.temp.name)
        for k, v in (("user.name", "o"), ("user.email", "o@example.invalid"), ("core.autocrlf", "false")):
            sh("git", "config", k, v, cwd=other)
        sh("git", "checkout", "-q", "-b", "agent/omp/one", "origin/agent/omp/one", cwd=other)
        self.commit(other, "old.txt", "sk-already123456789\n")
        sh("git", "push", "-q", "origin", "HEAD:refs/heads/agent/omp/one", cwd=other)
        sh("git", "fetch", "-q", "origin", "agent/omp/one", cwd=one)
        sh("git", "merge", "--ff-only", "origin/agent/omp/one", cwd=one)
        self.commit(one, "new.txt", "ok\n")
        self.run_tool("send", "one")
        self.assertEqual(sh("git", "rev-parse", "HEAD", cwd=one), self.remote_branch("agent/omp/one"))

    def test_send_push_race_is_clear_and_changes_nothing(self):
        one = self.start("one")
        self.commit(one, "local.txt", "one\n")
        local_tip = sh("git", "rev-parse", "HEAD", cwd=one)
        before = self.main()
        other = Path(self.temp.name) / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.temp.name)
        for k, v in (("user.name", "o"), ("user.email", "o@example.invalid"), ("core.autocrlf", "false")):
            sh("git", "config", k, v, cwd=other)
        sh("git", "checkout", "-q", "-b", "agent/omp/one", cwd=other)
        self.commit(other, "remote.txt", "remote\n")
        remote_tip = sh("git", "rev-parse", "HEAD", cwd=other)
        marker = Path(self.temp.name) / "race"
        hook = self.repo / ".git" / "hooks" / "pre-push"
        hook.parent.mkdir(parents=True, exist_ok=True)
        hook.write_text(
            "#!/bin/sh\n"
            "cat >/dev/null\n"
            f'if [ ! -f "{marker}" ]; then\n'
            f'  touch "{marker}"\n'
            f'  git -C "{other}" push -q origin HEAD:refs/heads/agent/omp/one\n'
            "fi\n", encoding="utf-8", newline="\n")
        os.chmod(hook, 0o755)
        out = self.run_tool("send", "one", code=1)
        self.assertTrue(marker.exists())
        self.assertIn("race", out.lower())
        self.assertNotIn("Traceback", out)
        self.assertEqual(remote_tip, self.remote_branch("agent/omp/one"))
        self.assertEqual(local_tip, sh("git", "rev-parse", "HEAD", cwd=one))
        self.assertEqual(before, self.main())
        self.assertEqual(before, self.main(self.remote))
        self.assertEqual("", sh("git", "status", "--porcelain", cwd=one))

    def test_status_reports_remote_equal_older_missing_without_network(self):
        one = self.start("one")
        self.commit(one, "b.txt", "x\n")
        self.assertIn("missing", self.run_tool("status"))
        self.run_tool("send", "one")
        self.assertIn("equal", self.run_tool("status"))
        sh("git", "remote", "set-url", "origin", str(Path(self.temp.name) / "gone.git"), cwd=self.repo)
        self.commit(one, "b.txt", "y\n")
        out = self.run_tool("status")
        self.assertIn("older", out)
        self.assertIn("on GitHub", out)

    def test_finish_sent_task_deletes_remote_branch(self):
        one = self.start("one", "--branch", "1.7.10/quarry", "--claim", "a.txt")
        self.commit(one, "a.txt", "new\n")
        self.run_tool("send", "one")
        self.assertIsNotNone(self.remote_branch("1.7.10/quarry"))
        self.run_tool("finish", "one", "--test", OK)
        self.assertEqual("new\n", (self.repo / "a.txt").read_text())
        self.assertEqual(self.main(), self.main(self.remote))
        self.assertIsNone(self.remote_branch("1.7.10/quarry"))
        self.assertFalse(one.exists())
        self.assertNotIn("1.7.10/quarry", sh("git", "branch", "--format=%(refname:short)", cwd=self.repo))

    def test_drop_sent_task_keeps_remote_branch(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "later\n")
        self.run_tool("send", "one")
        sent = self.remote_branch("agent/omp/one")
        self.assertIsNotNone(sent)
        self.run_tool("drop", "one")
        self.assertFalse(one.exists())
        self.assertEqual(sent, self.remote_branch("agent/omp/one"))
        self.assertIn("agent/omp/one", sh("git", "branch", "--list", "agent/omp/one", cwd=self.repo))
        self.assertIn("free", self.run_tool("who", "a.txt"))

    def test_endless_test_is_ended_and_main_stays(self):
        one = self.start("one")
        self.commit(one, "a.txt", "one\n")
        before = self.main()
        text = self.run_tool("finish", "one", "--minutes", "0.05", "--test",
                             f'"{sys.executable}" -c "import time; time.sleep(60)"', code=1)
        self.assertIn("longer than", text)
        self.assertEqual(before, self.main(self.remote))

    @unittest.skipUnless(os.name == "nt", "only Windows refuses to remove a folder with an open file")
    def test_finish_goes_on_when_the_folder_was_in_use(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "one\n")
        with open(one / "a.txt"):
            self.assertIn("in use", self.run_tool("finish", "one", "--test", OK, code=1))
        self.assertEqual("one\n", (one / "a.txt").read_text())
        self.assertEqual(self.main(), self.main(self.remote))
        self.assertIn("is in main", self.run_tool("finish", "one", "--test", BAD))
        self.assertFalse(one.exists())
        self.assertIn("no task", self.run_tool("status"))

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
    """Runs the tests of all files, four at a time: each has a repository of its own."""
    jobs = []
    for file in sorted(Path(__file__).parent.glob("test_agents*.py")):
        spec = importlib.util.spec_from_file_location(file.stem, file)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        for cls in vars(module).values():
            if isinstance(cls, type) and issubclass(cls, unittest.TestCase) and cls.__module__ == file.stem:
                jobs += [(file, f"{cls.__name__}.{n}") for n in unittest.TestLoader().getTestCaseNames(cls)]

    def one(job):
        p = subprocess.run([sys.executable, "-B", str(job[0]), job[1]], capture_output=True, text=True, encoding="utf-8",
                           errors="replace")
        return f"{job[0].stem} {job[1]}", p.returncode, p.stderr

    failed = 0
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        for name, code, text in pool.map(one, jobs):
            print("ok    " if code == 0 else "FAILED", name, "" if code == 0 else text, flush=True)
            failed += code != 0
    print(f"{len(jobs)} tests, {failed} failed")
    return 1 if failed or not jobs else 0

if __name__ == "__main__":
    if len(sys.argv) > 1:
        unittest.main()
    else:
        sys.exit(parallel())
