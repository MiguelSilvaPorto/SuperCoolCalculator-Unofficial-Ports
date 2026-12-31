"""Bug hunt for finish, drop, adopt, conflicts, newest_main, forward and remove.

Every test builds throwaway repositories in a temporary folder; nothing here touches the real repository or the network.
Run: python scripts/hunt_finish.py            (all tests, four at a time)
     python scripts/hunt_finish.py Hunt.test_x  (one test)

Tests whose names start with test_bug_ fail before a repair and are expected to pass after one.
Tests whose names start with test_ok_ already pass and show attacks that found no bug.
"""
import concurrent.futures
import os
import shutil
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path

TOOL = Path(__file__).with_name("agents.py")
OK = f'"{sys.executable}" -c "pass"'

# The outer harness of this session may export GIT_CONFIG_COUNT/GIT_CONFIG_KEY_*/... that disable pushes.  All remotes
# here are local bare repositories inside the temporary folder, so those variables must not reach git.
ENV = {k: v for k, v in os.environ.items() if not k.startswith(("GIT_CONFIG_", "GIT_CONFIG_PARAMETERS"))}


def sh(*args, cwd, check=True, input=None, env=None):
    p = subprocess.run(args, cwd=cwd, env=env or ENV, input=input, capture_output=True, text=True,
                       encoding="utf-8", errors="replace")
    if check and p.returncode:
        raise AssertionError(f"{args}: {p.stdout}{p.stderr}")
    return p


class Hunt(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        base = Path(self.temp.name).resolve()
        self.base = base
        self.remote, self.repo = base / "remote.git", base / "repo"
        sh("git", "init", "-q", "--bare", "-b", "main", str(self.remote), cwd=base)
        sh("git", "clone", "-q", str(self.remote), str(self.repo), cwd=base)
        # A user name with a space and an accent is used by every commit and merge the tool makes.
        for k, v in (("user.name", "José Silva"), ("user.email", "jose@example.invalid"),
                     ("core.autocrlf", "false")):
            sh("git", "config", k, v, cwd=self.repo)
        (self.repo / ".gitignore").write_text(".worktrees/\n")
        (self.repo / "a.txt").write_text("1\n2\n3\n4\n5\n6\n7\n8\n9\n")
        (self.repo / "b.txt").write_text("b\n")
        sh("git", "add", "-A", cwd=self.repo)
        sh("git", "commit", "-qm", "first", cwd=self.repo)
        sh("git", "push", "-q", "origin", "HEAD:main", cwd=self.repo)

    def tearDown(self):
        self.temp.cleanup()

    def run_tool(self, *args, code=None, env=None, timeout=180, cwd=None):
        p = subprocess.run([sys.executable, str(TOOL), *args], cwd=cwd or self.repo, env=env or ENV,
                           capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
        out = p.stdout + p.stderr
        if code is not None:
            self.assertEqual(code, p.returncode, out)
        return p.returncode, out

    def start(self, slug, *more, code=0):
        self.run_tool("start", "omp", slug, "-m", "x", *more, code=code)
        return self.repo / ".worktrees" / slug

    def commit(self, folder, name, text):
        path = folder / name
        path.parent.mkdir(parents=True, exist_ok=True)
        if isinstance(text, bytes):
            path.write_bytes(text)
        else:
            path.write_text(text)
        sh("git", "add", "-A", cwd=folder)
        sh("git", "commit", "-qm", name, cwd=folder)

    def main(self, where=None):
        return sh("git", "rev-parse", "main", cwd=where or self.repo).stdout.strip()

    def in_main(self, path):
        return sh("git", "cat-file", "-e", f"main:{path}", cwd=self.repo, check=False).returncode == 0

    def in_remote(self, path):
        return sh("git", "cat-file", "-e", f"main:{path}", cwd=self.remote, check=False).returncode == 0

    def add_fake_version(self, *versions):
        marker = self.base / "built.txt"
        for v in versions:
            d = self.repo / "versions" / v
            d.mkdir(parents=True, exist_ok=True)
            (d / "gradlew.bat").write_text(
                f'@echo off\r\necho built %*>> "{marker.as_posix()}"\r\n')
            (d / "gradlew").write_text(f'#!/bin/sh\necho built "$@" >> "{marker.as_posix()}"\n')
            (d / "build.gradle.kts").write_text("base\n")
        sh("git", "add", "-A", cwd=self.repo)
        sh("git", "commit", "-qm", "versions", cwd=self.repo)
        sh("git", "push", "-q", "origin", "HEAD:main", cwd=self.repo)
        return marker

    # ------------------------------------------------------------------ bugs

    def test_finish_publishes_no_key_and_no_folder_of_a_person(self):
        before = self.main(self.remote)
        one = self.start("one")
        self.commit(one, "notes.txt", "fine\nkey ghp_" + "test1234567890\n")
        code, out = self.run_tool("finish", "one", "--test", "exit 0")
        self.assertNotEqual(0, code)
        self.assertIn("notes.txt:2", out)
        self.assertNotIn("test1234567890", out)
        two = self.start("two")
        paths = ["C:/" + "Users/Jane Doe/x", "C:\\" + "Users\\JANEDO~1\\x", "/c/" + "Users/jane/x"]
        self.commit(two, "paths.txt", "\n".join(["C:/" + "Users/USER/x", *paths]) + "\n")
        code, out = self.run_tool("finish", "two", "--test", "exit 0")
        self.assertNotEqual(0, code)
        self.assertNotIn("paths.txt:1:", out)
        for number in (2, 3, 4):
            self.assertIn(f"paths.txt:{number}:", out)
        self.assertEqual(before, self.main(self.remote))
        self.commit(two, "paths.txt", "C:/" + "Users/USER/x\n")
        self.run_tool("finish", "two", "--test", "exit 0", code=0)
        self.assertTrue(self.in_remote("paths.txt"))

    def test_bug_local_main_ahead_is_published_silently(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        self.commit(self.repo, "unpublished.txt", "never reviewed or pushed\n")
        self.start("two", code=1)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertEqual(1, code, out)
        self.assertFalse(self.in_remote("unpublished.txt"),
                         "finish pushed a commit that was only on local main; it was never fetched, joined or tested: "
                         + out.strip())

    def test_bug_work_after_a_half_finished_finish_is_thrown_away(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "first.txt", "first\n")
        with open(one / "b.txt"):  # Windows cannot remove a folder with an open file
            self.run_tool("finish", "one", "--test", OK)
        if not one.is_dir():
            self.skipTest("this system removes folders in use")
        self.assertTrue(self.in_main("first.txt"))
        self.commit(one, "second.txt", "second\n")
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertTrue(self.in_remote("second.txt"), "finish removed the task with new commits in it: " + out.strip())

    def test_bug_drop_deletes_ignored_files(self):
        one = self.start("one", "--claim", "a.txt")
        info = self.repo / ".git" / "info" / "exclude"
        info.write_text(info.read_text() + "*.secret\n")
        secret = one / "local.secret"
        secret.write_text("PRECIOUS\n")
        code, out = self.run_tool("drop", "one")
        self.assertTrue(secret.exists() or code != 0,
                        "drop deleted an ignored file and reported success: " + out.strip())

    def test_bug_finish_deletes_ignored_files(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        info = self.repo / ".git" / "info" / "exclude"
        info.write_text(info.read_text() + "*.secret\n")
        secret = one / "local.secret"
        secret.write_text("PRECIOUS\n")
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertTrue(secret.exists() or code != 0,
                        "finish deleted an ignored file while cleaning up and reported success: " + out.strip())

    def test_bug_tag_with_branch_name_bypasses_proof_and_tests(self):
        one = self.start("one", "--claim", "a.txt")
        # A side commit (not on main) that changes only a document, tagged with the task branch's name.
        sh("git", "checkout", "-qb", "side", cwd=self.repo)
        (self.repo / "docs").mkdir(exist_ok=True)
        (self.repo / "docs" / "side.md").write_text("doc\n")
        sh("git", "add", "-A", cwd=self.repo)
        sh("git", "commit", "-qm", "side", cwd=self.repo)
        side = sh("git", "rev-parse", "HEAD", cwd=self.repo).stdout.strip()
        sh("git", "checkout", "-q", "main", cwd=self.repo)
        sh("git", "branch", "-qD", "side", cwd=self.repo)
        sh("git", "tag", "agent/omp/one", side, cwd=self.repo)
        self.commit(one, "versions/1.7.10/src/main/java/A.java", "class A {}\n")
        code, out = self.run_tool("finish", "one")
        published = self.in_main("versions/1.7.10/src/main/java/A.java")
        self.assertFalse(code == 0 and published,
                         "finish published mod code without --proof (and without a build) because a tag shadowed the branch: "
                         + out.strip())

    def test_bug_root_build_file_is_published_without_tests(self):
        marker = self.add_fake_version("1.7.10")
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "build.gradle.kts", "root build change\n")
        code, out = self.run_tool("finish", "one")
        self.assertTrue(code != 0 or marker.exists(),
                        "finish published a root build file without running any build or test: " + out.strip())

    def test_bug_txt_mod_resource_is_published_without_tests(self):
        marker = self.add_fake_version("1.7.10")
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "versions/1.7.10/src/main/resources/config.txt", "changed\n")
        code, out = self.run_tool("finish", "one", "--proof", "played")
        self.assertTrue(code != 0 or marker.exists(),
                        "finish required --proof for a file under src/main but treated its .txt name as text and ran no build: "
                        + out.strip())

    def test_bug_successful_test_output_is_hidden_even_when_nothing_tested(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "versions/1.7.10/src/main/java/A.java", "class A {}\n")
        script = self.base / "zero.py"
        script.write_text("print('NO-SOURCE zero tests executed', flush=True)\n")
        code, out = self.run_tool("finish", "one", "--proof", "played",
                                  "--test", f'"{sys.executable}" "{script}"')
        self.assertTrue(code != 0 or "NO-SOURCE zero tests executed" in out,
                        "finish hid the successful test output and reported success: " + out.strip())

    def test_bug_main_checkout_open_changes_leave_remote_ahead_of_local(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "task new\n")
        before_remote = sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip()
        (self.repo / "a.txt").write_text("DIRTY USER WORK\n")
        code, out = self.run_tool("finish", "one", "--test", OK)
        after_remote = sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip()
        local = self.main()
        consistent = (code != 0 and after_remote == before_remote) or (code == 0 and local == after_remote)
        self.assertTrue(consistent,
                        f"finish failed ({code}) after it had already pushed to remote; local={local[:9]} "
                        f"remote={after_remote[:9]}: {out.strip()}")

    def test_bug_child_process_in_test_hangs_finish(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        pidfile = self.base / "child.pid"
        script = self.base / "spawn.py"
        target = pidfile.as_posix()
        script.write_text(
            "import subprocess, sys\n"
            f"code = \"import time,os,pathlib; pathlib.Path({target!r}).write_text(str(os.getpid())); time.sleep(90)\"\n"
            "subprocess.Popen([sys.executable, '-c', code])\n"
            "print('parent done', flush=True)\n")
        p = subprocess.Popen([sys.executable, str(TOOL), "finish", "one", "--test",
                              f'"{sys.executable}" "{script}"'],
                             cwd=self.repo, env=ENV, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                             text=True, encoding="utf-8", errors="replace")
        timed_out = False
        out = ""
        try:
            try:
                out, _ = p.communicate(timeout=30)
            except subprocess.TimeoutExpired:
                timed_out = True
        finally:
            if timed_out:
                subprocess.run(["taskkill", "/F", "/T", "/PID", str(p.pid)], capture_output=True)
            deadline = time.monotonic() + 5
            while not pidfile.exists() and time.monotonic() < deadline:
                time.sleep(0.2)
            if pidfile.exists():
                pid = pidfile.read_text().strip()
                if pid.isdigit():
                    subprocess.run(["taskkill", "/F", "/PID", pid], capture_output=True)
            try:
                p.communicate(timeout=10)
            except Exception:
                p.kill()
        self.assertFalse(timed_out,
                         "finish blocked for 30s on a child process that inherited the test's stdout/stderr")
        self.assertNotIn("Traceback", out)
        if p.returncode == 0:
            self.assertEqual("task\n", sh("git", "show", "main:b.txt", cwd=self.repo).stdout)

    def test_bug_finish_after_main_already_moved_is_not_idempotent(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        tip = sh("git", "rev-parse", "agent/omp/one", cwd=self.repo).stdout.strip()
        sh("git", "push", "-q", "origin", f"{tip}:refs/heads/main", cwd=self.repo)
        sh("git", "merge", "--ff-only", "-q", tip, cwd=self.repo)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertEqual(0, code, "rerunning finish after local main already moved failed: " + out.strip())
        self.assertFalse(one.exists(), out)
        self.assertNotIn("one [omp]", self.run_tool("status")[1])

    def test_bug_second_task_reserving_a_file_during_test_is_not_rechecked(self):
        one = self.start("one", "--claim", "a.txt")
        self.start("two", "--claim", "b.txt")
        self.commit(one, "x.txt", "from one\n")
        script = self.base / "claim.py"
        script.write_text(
            "import subprocess, sys\n"
            f"subprocess.run([sys.executable, {str(TOOL)!r}, 'claim', 'x.txt', '--task', 'two'], "
            f"cwd={str(self.repo)!r}, check=True)\n")
        code, out = self.run_tool("finish", "one", "--test", f'"{sys.executable}" "{script}"')
        self.assertNotEqual(0, code,
                            "finish published x.txt although two reserved it during the test: " + out.strip())
        self.assertFalse(self.in_main("x.txt"), out)

    def test_bug_adopt_accepts_main_checkout_on_another_branch(self):
        sh("git", "checkout", "-qb", "feature", cwd=self.repo)
        self.commit(self.repo, "f.txt", "feature\n")
        code, out = self.run_tool("adopt", "omp", "feat", str(self.repo), "-m", "x")
        self.assertNotEqual(0, code, "adopt registered the main checkout as a task: " + out.strip())

    def test_bug_adopt_accepts_already_registered_worktree(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        code, out = self.run_tool("adopt", "omp", "two", str(one), "-m", "dup")
        self.assertNotEqual(0, code, "adopt registered the same worktree twice: " + out.strip())

    def test_bug_finish_forgets_task_when_worktree_cannot_be_removed(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        handle = open(one / "b.txt", "rb")
        try:
            code, out = self.run_tool("finish", "one", "--test", OK)
        finally:
            handle.close()
        branch_exists = "agent/omp/one" in sh("git", "branch", "--list", "agent/*", cwd=self.repo).stdout
        remembered = "one [omp]" in self.run_tool("status")[1]
        removed = not one.exists() and not branch_exists
        self.assertTrue(removed or remembered,
                        f"finish left folder={one.exists()} branch={branch_exists} but removed the task from state; "
                        f"no command can retry cleanup: {out.strip()}")

    def test_bug_drop_forgets_task_when_worktree_cannot_be_removed(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        handle = open(one / "b.txt", "rb")
        try:
            code, out = self.run_tool("drop", "one")
        finally:
            handle.close()
        remembered = "one [omp]" in self.run_tool("status")[1]
        removed = not one.exists()
        self.assertTrue(removed or remembered,
                        f"drop left the folder ({one.exists()}) but removed the task from state; "
                        f"no command can retry cleanup: {out.strip()}")

    def test_bug_conflicts_with_another_task_exits_zero(self):
        one = self.start("one", "--claim", "a.txt")
        self.start("two")
        self.commit(one, "a.txt", "ONE\n")
        two = self.repo / ".worktrees" / "two"
        self.commit(two, "a.txt", "TWO\n")
        code, out = self.run_tool("conflicts", "two")
        self.assertIn("one: a.txt", out)
        self.assertEqual(1, code, "conflicts reported a conflict with one but exited 0: " + out.strip())

    def test_bug_non_utf8_console_crashes_status(self):
        self.start("one", "--claim", "docs/\u6587\u4ef6.txt")
        env = dict(ENV, PYTHONIOENCODING="cp1252")
        code, out = self.run_tool("status", env=env)
        self.assertEqual(0, code, "status crashed with a non-UTF-8 console: " + out.strip()[-300:])
        self.assertIn("one [omp]", out)

    def test_bug_finish_deleted_worktree_folder_traceback(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        before = self.main()
        shutil.rmtree(one)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertNotIn("Traceback", out, "finish crashed instead of stopping cleanly: " + out.strip()[-400:])
        self.assertNotEqual(0, code, out)
        self.assertEqual(before, self.main())

    def test_bug_forward_leaves_main_worktree_stale(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "task new\n")
        sh("git", "checkout", "-qb", "other", cwd=self.repo)
        mainwt = self.base / "mainwt"
        sh("git", "worktree", "add", "-q", str(mainwt), "main", cwd=self.repo)
        code, out = self.run_tool("finish", "one", "--test", OK)
        dirty = sh("git", "status", "--porcelain", cwd=mainwt).stdout.strip()
        self.assertTrue(code != 0 or not dirty,
                        f"finish moved main under a worktree that has main checked out; that worktree is now dirty "
                        f"({dirty!r}) and shows the publication as a staged revert: {out.strip()}")

    # ------------------------------------------------------ attacks with no bug

    def test_ok_drop_refuses_open_changes_and_keeps_branch(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        (one / "loose.txt").write_text("x")
        code, out = self.run_tool("drop", "one")
        self.assertNotEqual(0, code, out)
        self.assertTrue((one / "loose.txt").exists())
        (one / "loose.txt").unlink()
        self.run_tool("drop", "one", code=0)
        self.assertFalse(one.exists())
        self.assertIn("agent/omp/one", sh("git", "branch", "--list", "agent/*", cwd=self.repo).stdout)
        self.assertEqual("task\n", sh("git", "show", "agent/omp/one:b.txt", cwd=self.repo).stdout)
        self.assertIn("free", self.run_tool("who", "a.txt")[1])

    def test_ok_drop_deleted_folder_keeps_branch_commits(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        shutil.rmtree(one)
        self.run_tool("drop", "one", code=0)
        self.assertIn("agent/omp/one", sh("git", "branch", "--list", "agent/*", cwd=self.repo).stdout)
        self.assertEqual("task\n", sh("git", "show", "agent/omp/one:b.txt", cwd=self.repo).stdout)

    def test_ok_push_refused_leaves_main_and_task_then_retries(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        before_local, before_remote = self.main(), sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip()
        sh("git", "config", "remote.origin.pushurl", str(self.base / "missing.git"), cwd=self.repo)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertNotEqual(0, code, out)
        self.assertEqual(before_local, self.main())
        self.assertEqual(before_remote, sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip())
        self.assertTrue(one.exists())
        self.assertIn("one [omp]", self.run_tool("status")[1])
        sh("git", "config", "--unset", "remote.origin.pushurl", cwd=self.repo)
        self.run_tool("finish", "one", "--test", OK, code=0)
        self.assertEqual("task\n", sh("git", "show", "main:b.txt", cwd=self.repo).stdout)
        self.assertEqual(self.main(), sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip())

    def test_ok_remote_unreachable_leaves_main_and_task(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        before = self.main()
        sh("git", "remote", "set-url", "origin", str(self.base / "missing.git"), cwd=self.repo)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertNotEqual(0, code, out)
        self.assertEqual(before, self.main())
        self.assertTrue(one.exists())
        self.assertIn("one [omp]", self.run_tool("status")[1])

    def test_ok_remote_main_rewritten_diverged_is_refused(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        other = self.base / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.base)
        for k, v in (("user.name", "o"), ("user.email", "o@example.invalid")):
            sh("git", "config", k, v, cwd=other)
        sh("git", "checkout", "-q", "--orphan", "weird", cwd=other)
        (other / "w.txt").write_text("w\n")
        sh("git", "add", "-A", cwd=other)
        sh("git", "commit", "-qm", "weird", cwd=other)
        sh("git", "push", "-q", "--force", "origin", "HEAD:main", cwd=other)
        before_local = self.main()
        before_remote = sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip()
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertNotEqual(0, code, out)
        self.assertEqual(before_local, self.main())
        self.assertEqual(before_remote, sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip())
        self.assertTrue(one.exists())

    def test_ok_open_change_after_test_stops_publish(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        script = self.base / "dirty.py"
        script.write_text("from pathlib import Path\nPath('loose.txt').write_text('x')\n")
        before = self.main()
        code, out = self.run_tool("finish", "one", "--test", f'"{sys.executable}" "{script}"')
        self.assertNotEqual(0, code, out)
        self.assertIn("worktree changed", out)
        self.assertEqual(before, self.main())
        self.assertTrue((one / "loose.txt").exists())

    def test_ok_finish_after_push_before_local_main_moves_recovers(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        tip = sh("git", "rev-parse", "agent/omp/one", cwd=self.repo).stdout.strip()
        sh("git", "push", "-q", "origin", f"{tip}:refs/heads/main", cwd=self.repo)
        self.run_tool("finish", "one", "--test", OK, code=0)
        self.assertFalse(one.exists())
        self.assertEqual("task\n", sh("git", "show", "main:b.txt", cwd=self.repo).stdout)
        self.assertNotIn("one [omp]", self.run_tool("status")[1])

    def test_ok_autocrlf_binary_renames_spaces_accents_and_two_versions(self):
        sh("git", "config", "core.autocrlf", "true", cwd=self.repo)
        marker = self.add_fake_version("1.7.10", "1.8.9")
        one = self.start("one", "--claim", "a.txt")
        (one / "dir with space").mkdir()
        (one / "dir with space" / "caf\u00e9.txt").write_text("h\u00e9llo\n")
        (one / "bin.dat").write_bytes(b"\x00\xff\x01\x02")
        sh("git", "add", "-A", cwd=one)
        sh("git", "commit", "-qm", "misc", cwd=one)
        sh("git", "mv", "a.txt", "renamed.txt", cwd=one)
        sh("git", "commit", "-qm", "rename", cwd=one)
        for v in ("1.7.10", "1.8.9"):
            (one / "versions" / v / "build.gradle.kts").write_text("changed\n")
        sh("git", "add", "-A", cwd=one)
        sh("git", "commit", "-qm", "both", cwd=one)
        code, out = self.run_tool("finish", "one", "--proof", "p")
        self.assertEqual(0, code, out)
        self.assertTrue(marker.exists(), out)
        built = marker.read_text().splitlines()
        self.assertEqual(2, len(built), built)
        self.assertTrue(all("--console=plain" in line for line in built), built)
        self.assertTrue(self.in_main("dir with space/caf\u00e9.txt"))
        self.assertTrue(self.in_main("renamed.txt"))
        self.assertFalse(self.in_main("a.txt"))
        blob = subprocess.run(["git", "show", "main:bin.dat"], cwd=self.repo, env=ENV, capture_output=True)
        self.assertEqual(b"\x00\xff\x01\x02", blob.stdout)

    def joined(self):
        """Five tasks; the first finishes with the work of 'part' and 'open' inside."""
        f = {s: self.start(s) for s in ("whole", "part", "open", "apart", "fresh")}
        self.commit(f["part"], "part.txt", "p\n")
        self.commit(f["open"], "open.txt", "o\n")
        self.commit(f["apart"], "apart.txt", "x\n")
        (f["open"] / "open.txt").write_text("not saved\n")
        for s in ("part", "open"):
            sh("git", "merge", "-q", "--no-edit", f"agent/omp/{s}", cwd=f["whole"])
        return f

    def look(self, f):
        self.assertFalse(f["whole"].exists())
        self.assertFalse(f["part"].exists())
        self.assertEqual("not saved\n", (f["open"] / "open.txt").read_text())
        self.assertTrue((f["apart"] / "apart.txt").exists())
        self.assertTrue(f["fresh"].exists())
        left = sh("git", "branch", "--format=%(refname:short)", cwd=self.repo).stdout.split()
        self.assertNotIn("agent/omp/part", left)
        self.assertTrue({"agent/omp/open", "agent/omp/apart", "agent/omp/fresh"} <= set(left), left)

    def test_bug_finish_leaves_the_worktrees_of_joined_tasks(self):
        f = self.joined()
        _, text = self.run_tool("finish", "whole", "--proof", "x", "--test", OK, code=0)
        self.look(f)
        self.assertIn("open is in main, but its folder stays", text)

    def test_ok_tidy_removes_only_saved_work_that_is_in_main(self):
        f = self.joined()
        sh("git", "push", "-q", "origin", "agent/omp/whole:main", cwd=self.repo)
        (f["part"] / "keep.secret").write_text("k")
        with open(self.repo / ".git" / "info" / "exclude", "a") as e:
            e.write("*.secret\n")
        _, text = self.run_tool("tidy", code=0)
        self.assertTrue((f["part"] / "keep.secret").exists(), text)
        self.assertFalse(f["whole"].exists(), text)
        self.run_tool("tidy", "--discard-ignored", code=0)
        self.look(f)

    def test_ok_long_path_finish_removes_worktree(self):
        one = self.start("one", "--claim", "a.txt")
        rel = "/".join(["dir" + "x" * 30] * 7) + "/file.txt"
        p = subprocess.run(["git", "hash-object", "-w", "--stdin"], cwd=one, input="long\n", env=ENV,
                           capture_output=True, text=True, encoding="utf-8")
        self.assertEqual(0, p.returncode, p.stderr)
        blob = p.stdout.strip()
        sh("git", "-c", "core.longpaths=true", "update-index", "--add", "--cacheinfo",
           f"100644,{blob},{rel}", cwd=one)
        sh("git", "commit", "-qm", "long", cwd=one)
        sh("git", "-c", "core.longpaths=true", "reset", "--hard", "-q", cwd=one)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertEqual(0, code, out)
        self.assertFalse(one.exists(), out)
        p = sh("git", "-c", "core.longpaths=true", "cat-file", "-e", f"main:{rel}", cwd=self.repo, check=False)
        self.assertEqual(0, p.returncode)

    def test_ok_main_moved_on_remote_and_unicode_user_name(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        other = self.base / "other"
        sh("git", "clone", "-q", str(self.remote), str(other), cwd=self.base)
        for k, v in (("user.name", "o"), ("user.email", "o@example.invalid")):
            sh("git", "config", k, v, cwd=other)
        (other / "c.txt").write_text("c\n")
        sh("git", "add", "-A", cwd=other)
        sh("git", "commit", "-qm", "c", cwd=other)
        sh("git", "push", "-q", "origin", "HEAD:main", cwd=other)
        code, out = self.run_tool("finish", "one", "--test", OK)
        self.assertEqual(0, code, out)
        self.assertTrue(self.in_main("b.txt") and self.in_main("c.txt"))
        self.assertEqual(self.main(), sh("git", "rev-parse", "main", cwd=self.remote).stdout.strip())
        self.assertEqual("José Silva", sh("git", "log", "-1", "--format=%an", "main", cwd=self.repo).stdout.strip())

    def test_ok_git_dir_env_is_filtered(self):
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "b.txt", "task\n")
        env = dict(ENV, GIT_DIR=str(self.base / "nope"), GIT_INDEX_FILE=str(self.base / "nope.index"),
                   GIT_WORK_TREE=str(self.base / "nope.tree"))
        code, out = self.run_tool("finish", "one", "--test", OK, env=env)
        self.assertEqual(0, code, out)
        self.assertEqual("task\n", sh("git", "show", "main:b.txt", cwd=self.repo).stdout)

    def test_ok_conflicts_and_check_change_nothing(self):
        one = self.start("one", "--claim", "a.txt")
        self.start("two")
        self.commit(one, "a.txt", "ONE\n")
        two = self.repo / ".worktrees" / "two"
        self.commit(two, "a.txt", "TWO\n")

        def snapshot():
            return (self.main(),
                    sh("git", "rev-parse", "agent/omp/one", cwd=self.repo).stdout.strip(),
                    sh("git", "rev-parse", "agent/omp/two", cwd=self.repo).stdout.strip(),
                    sh("git", "status", "--porcelain", cwd=self.repo).stdout)

        before = snapshot()
        code, out = self.run_tool("conflicts", "two")
        self.assertIn("one: a.txt", out)
        code, out = self.run_tool("check", "two")
        self.assertNotEqual(0, code, out)
        self.assertIn("reserved by one", out)
        self.assertEqual(before, snapshot())


def parallel():
    """Each test has its own repository; four run at the same time."""
    names = unittest.TestLoader().getTestCaseNames(Hunt)

    def one(name):
        p = subprocess.run([sys.executable, "-B", __file__, f"Hunt.{name}"], capture_output=True, text=True,
                           encoding="utf-8", errors="replace")
        return name, p.returncode, p.stderr

    failed = 0
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        for name, code, text in pool.map(one, names):
            print("ok    " if code == 0 else "FAILED", name, "" if code == 0 else text.replace(str(TOOL.parents[1]), ""),
                  flush=True)
            failed += code != 0
    print(f"{len(names)} tests, {failed} failed")
    return 1 if failed or not names else 0


if __name__ == "__main__":
    if len(sys.argv) > 1:
        unittest.main()
    else:
        sys.exit(parallel())
