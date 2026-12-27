"""Bug hunt for reservations, the queue and state.json in agents.py.

Run: python scripts/hunt_reservations.py
Run one: python scripts/hunt_reservations.py HuntReservations.test_name

The tests named test_bug_* or described as bugs in docs/research/agents-bugs-reservations.md fail on the
current scripts/agents.py for the reason given there; the other tests pass and show attacks that found no bug.
Every test uses its own temporary repository, never the repository containing this file.
"""
import concurrent.futures
import ctypes
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
import unicodedata
import unittest
from pathlib import Path

TOOL = Path(__file__).with_name("agents.py")
OK = f'"{sys.executable}" -c "pass"'
CLEAN_ENV = {
    k: v for k, v in os.environ.items()
    if not k.startswith("GIT_CONFIG_") and k not in ("GIT_DIR", "GIT_INDEX_FILE", "GIT_WORK_TREE")
}


class HuntReservations(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.template_temp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        base = Path(cls.template_temp.name).resolve()
        repo = base / "repo"
        repo.mkdir()

        def sh(*args, cwd=repo):
            p = subprocess.run(args, cwd=cwd, capture_output=True, text=True, encoding="utf-8", env=CLEAN_ENV)
            assert p.returncode == 0, (args, p.stdout, p.stderr)
            return p.stdout.strip()

        sh("git", "init", "-q", "-b", "main")
        sh("git", "config", "user.name", "t")
        sh("git", "config", "user.email", "t@example.invalid")
        sh("git", "config", "core.autocrlf", "false")
        (repo / ".gitignore").write_text(".worktrees/\n", encoding="utf-8")
        (repo / "a.txt").write_text("a\n", encoding="utf-8")
        (repo / "b.txt").write_text("b\n", encoding="utf-8")
        (repo / "c.txt").write_text("c\n", encoding="utf-8")
        (repo / "longfilename.txt").write_text("long\n", encoding="utf-8")
        (repo / "sub").mkdir()
        (repo / "sub" / "file.txt").write_text("sub\n", encoding="utf-8")
        sh("git", "add", "-A")
        sh("git", "commit", "-qm", "first")
        cls.template = repo

    @classmethod
    def tearDownClass(cls):
        cls.template_temp.cleanup()

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.base = Path(self.temp.name).resolve()
        self.repo = self.base / "repo"
        shutil.copytree(self.template, self.repo)
        self.env = dict(CLEAN_ENV)

    def tearDown(self):
        self.temp.cleanup()

    # helpers

    def sh(self, *args, cwd=None):
        p = subprocess.run(args, cwd=cwd or self.repo, capture_output=True, text=True, encoding="utf-8", env=self.env)
        self.assertEqual(0, p.returncode, p.stdout + p.stderr)
        return p.stdout.strip()

    def raw_tool(self, *args, cwd=None, env=None, timeout=30):
        return subprocess.run([sys.executable, str(TOOL), *args], cwd=cwd or self.repo, capture_output=True, text=True,
                              encoding="utf-8", env=env or self.env, timeout=timeout)

    def run_tool(self, *args, code=0, cwd=None, env=None):
        p = self.raw_tool(*args, cwd=cwd, env=env)
        self.assertEqual(code, p.returncode, p.stdout + p.stderr)
        return p.stdout + p.stderr

    def start(self, slug, *more, code=0, cwd=None):
        self.run_tool("start", "omp", slug, "-m", "x", *more, code=code, cwd=cwd)
        return self.repo / ".worktrees" / slug

    def commit(self, folder, name, text):
        (folder / name).parent.mkdir(parents=True, exist_ok=True)
        (folder / name).write_text(text, encoding="utf-8")
        self.sh("git", "add", "-A", cwd=folder)
        self.sh("git", "commit", "-qm", name, cwd=folder)

    def main(self):
        return self.sh("git", "rev-parse", "main")

    def who(self, path):
        return self.run_tool("who", path).strip()

    # ------------------------------------------------------------------
    # Bugs: each of these fails now for the reason in the report.
    # ------------------------------------------------------------------

    def test_bug_finish_state_write_fails_when_state_json_is_open(self):
        """Windows os.replace is refused while a reader/virus scanner has state.json open; finish crashes
        after main moved, leaving the task, its claims and its worktree behind."""
        one = self.start("one", "--claim", "a.txt")
        self.commit(one, "a.txt", "changed\n")
        state = self.repo / ".git" / "agents" / "state.json"
        temp = state.with_suffix(".tmp")
        self.assertTrue(state.exists())
        self.assertFalse(temp.exists())
        with open(state, "rb") as held:
            p = subprocess.Popen([sys.executable, str(TOOL), "finish", "one", "--test", OK], cwd=self.repo,
                                 stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, encoding="utf-8",
                                 env=self.env)
            deadline = time.time() + 20
            while not temp.exists() and p.poll() is None and time.time() < deadline:
                time.sleep(0.02)
            saw_temp = temp.exists()
            time.sleep(0.4)  # keep state.json open until after the first os.replace attempt
        out, err = p.communicate(timeout=20)
        text = out + err
        self.assertTrue(saw_temp, "finish never reached its final state write:\n" + text)
        self.assertEqual(0, p.returncode, "finish crashed while state.json was open:\n" + text)
        self.assertNotIn("Traceback", text)
        self.assertEqual("changed\n", (self.repo / "a.txt").read_text(encoding="utf-8"))
        self.assertIn("free", self.who("a.txt"))
        self.assertIn("no task", self.run_tool("status"))
        self.assertFalse(one.exists())

    def test_bug_finish_ignores_reservation_taken_during_tests(self):
        """finish reads state before it runs the tests, then publishes without checking reservations again."""
        one = self.start("one")
        self.commit(one, "a.txt", "changed\n")
        self.start("two")
        before = self.main()
        script = self.base / "late_claim.py"
        script.write_text(
            "import subprocess, sys\n"
            f"p = subprocess.run([sys.executable, {str(TOOL)!r}, 'claim', 'a.txt', '--task', 'two'], "
            f"cwd={str(self.repo)!r}, capture_output=True, text=True)\n"
            "print('late claim:', p.returncode, p.stdout, p.stderr)\n"
            "raise SystemExit(p.returncode)\n",
            encoding="utf-8")
        p = self.raw_tool("finish", "one", "--test", f'"{sys.executable}" "{script}"')
        text = p.stdout + p.stderr
        self.assertNotEqual(0, p.returncode, "finish published after another task took a reservation:\n" + text)
        self.assertEqual(before, self.main(), "main moved despite the new reservation:\n" + text)

    def test_bug_path_aliases_bypass_reservation(self):
        """clean() does not collapse ./ or // or ./, and accepts root spellings that protect nothing."""
        self.start("one", "--claim", "a.txt", "sub/file.txt")
        self.start("two")
        accepted = []
        for alias in ("./a.txt", "sub//file.txt", "sub/./file.txt", "a/..", "."):
            p = self.raw_tool("claim", alias, "--task", "two")
            if p.returncode == 0:
                accepted.append(alias)
        self.assertEqual([], accepted, "path aliases were accepted as a different reservation: " + repr(accepted))

    def test_bug_windows_trailing_dot_and_space_bypass_reservation(self):
        """Windows drops trailing dots/spaces, but clean() keeps them as different reservation names."""
        self.start("one", "--claim", "a.txt")
        self.start("two")
        self.assertTrue(os.path.samefile(self.repo / "a.txt", self.repo / "a.txt."))
        self.assertTrue(os.path.samefile(self.repo / "a.txt", self.repo / "a.txt "))
        accepted = []
        for alias in ("a.txt.", "a.txt "):
            p = self.raw_tool("claim", alias, "--task", "two")
            if p.returncode == 0:
                accepted.append(alias)
        self.assertEqual([], accepted, "Windows aliases were accepted as a different reservation: " + repr(accepted))

    def test_bug_windows_short_83_name_bypasses_reservation(self):
        """A file can be claimed by its 8.3 short name while another task holds its long name."""
        if os.name != "nt":
            self.skipTest("8.3 names are a Windows feature")
        long_path = self.repo / "longfilename.txt"

        def short(path):
            buf = ctypes.create_unicode_buffer(1024)
            n = ctypes.windll.kernel32.GetShortPathNameW(str(path), buf, len(buf))
            self.assertGreater(n, 0)
            self.assertLess(n, len(buf))
            return buf.value

        short_file, short_repo = short(long_path), short(self.repo)
        alias = os.path.relpath(short_file, short_repo).replace("\\", "/")
        if alias.lower() == long_path.name.lower():
            self.skipTest("8.3 short names are disabled on this volume")
        self.assertTrue(os.path.samefile(long_path, short_file))
        self.start("one", "--claim", "longfilename.txt")
        self.start("two")
        p = self.raw_tool("claim", alias, "--task", "two")
        self.assertNotEqual(0, p.returncode,
                            f"8.3 alias {alias!r} was accepted while longfilename.txt was held:\n{p.stdout + p.stderr}")

    def test_bug_release_is_case_sensitive_and_keeps_waiter_blocked(self):
        """free() removes claims and queue entries by exact string, not Windows-case-insensitively."""
        self.start("one", "--claim", "A.txt")
        self.start("two", "--claim", "a.txt", "--queue")
        self.run_tool("release", "a.txt", "--task", "one")
        out = self.who("A.txt")
        self.assertIn("two", out, "release with another case did nothing: " + out)

    def test_bug_release_of_folder_inner_path_silently_does_nothing(self):
        """A task holding folder 'sub' releasing 'sub/file.txt' returns success but keeps blocking the waiter."""
        self.start("one", "--claim", "sub")
        self.start("two", "--claim", "sub/file.txt", "--queue")
        p = self.raw_tool("release", "sub/file.txt", "--task", "one")
        text = p.stdout + p.stderr
        if p.returncode == 0:
            out = self.who("sub/file.txt")
            self.assertIn("two", out, "release reported success but the inner file stayed reserved: " + out)
        else:
            self.assertIn("stopped", text)

    def test_bug_new_claim_jumps_ahead_of_queued_folder(self):
        """reserve() ignores earlier queued waiters, so a newcomer takes a child under a waiting folder."""
        self.start("one", "--claim", "sub/Main.java")
        self.run_tool("start", "omp", "two", "-m", "x", "--claim", "sub", "--queue")
        self.run_tool("start", "omp", "three", "-m", "x", "--claim", "sub/Helper.java", "--queue")
        self.run_tool("release", "sub/Main.java", "--task", "one")
        out = self.who("sub")
        self.assertIn("two", out, "queued folder waiter was jumped by a new claim: " + out)

    def test_bug_mutual_wait_cycle_is_accepted(self):
        """Two tasks can wait for each other's claims (including folder vs child) without any warning."""
        self.start("one", "--claim", "sub/Main.java")
        self.start("two", "--claim", "b.txt")
        self.run_tool("claim", "b.txt", "--task", "one", "--queue")
        p = self.raw_tool("claim", "sub", "--task", "two", "--queue")
        text = p.stdout + p.stderr
        self.assertNotEqual(0, p.returncode, "mutual wait was accepted silently:\n" + text)
        status = self.run_tool("status")
        self.assertNotIn("two waits for sub", status)

    def test_bug_slow_start_holds_state_lock_past_the_60s_limit(self):
        """cmd_start holds state.lock while git worktree add runs; a slow hook blocks every other command."""
        marker = self.base / "hook-ran"
        hook = self.repo / ".git" / "hooks" / "post-checkout"
        hook.write_text(
            "#!/bin/sh\n"
            "case \"$PWD\" in\n"
            f"  */one) touch \"{marker.as_posix()}\"; sleep 4;;\n"
            "esac\n"
            "exit 0\n",
            encoding="utf-8")
        # Scale time.monotonic 100x so locked(..., wait=60) gives up in ~0.6 real seconds.
        (self.base / "sitecustomize.py").write_text(
            "import time\n"
            "_real = time.monotonic\n"
            "_start = _real()\n"
            "def fast():\n"
            "    return _start + (_real() - _start) * 100\n"
            "time.monotonic = fast\n",
            encoding="utf-8")
        first = subprocess.Popen([sys.executable, str(TOOL), "start", "omp", "one", "-m", "x", "--claim", "a.txt"],
                                 cwd=self.repo, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True,
                                 encoding="utf-8", env=self.env)
        try:
            deadline = time.time() + 10
            while not marker.exists() and time.time() < deadline:
                time.sleep(0.05)
            self.assertTrue(marker.exists(), "post-checkout hook did not run")
            env_b = dict(self.env)
            old_pp = env_b.get("PYTHONPATH")
            env_b["PYTHONPATH"] = str(self.base) + (os.pathsep + old_pp if old_pp else "")
            began = time.time()
            p = self.raw_tool("start", "omp", "two", "-m", "x", "--claim", "b.txt", env=env_b)
            text = p.stdout + p.stderr
            self.assertEqual(0, p.returncode,
                             f"second start failed after {time.time() - began:.1f}s while the first was in git: {text}")
            self.assertIsNone(first.poll(), "second start waited for the first start's git worktree add to finish")
        finally:
            out_a, err_a = first.communicate(timeout=20)
        self.assertEqual(0, first.returncode, out_a + err_a)

    def test_bug_adopt_same_worktree_twice_is_allowed(self):
        """Two tasks can be registered for one folder/branch; commands then pick the first one."""
        old = self.repo / ".worktrees" / "old"
        self.sh("git", "worktree", "add", "-q", "-b", "topic/old", str(old), "main")
        self.run_tool("adopt", "omp", "first", str(old), "-m", "x")
        p = self.raw_tool("adopt", "omp", "second", str(old), "-m", "x")
        self.assertNotEqual(0, p.returncode, "the same worktree was adopted twice:\n" + p.stdout + p.stderr)
        self.assertNotIn("second", self.run_tool("status"))

    def test_bug_start_failure_after_git_created_worktree_leaves_nothing(self):
        """A post-checkout hook failure makes git worktree add return 1 after creating the worktree and branch;
        cmd_start has no cleanup for that path, so the folder and branch stay and retry says 'exists already'."""
        hook = self.repo / ".git" / "hooks" / "post-checkout"
        hook.write_text("#!/bin/sh\nexit 1\n", encoding="utf-8")
        p = self.raw_tool("start", "omp", "one", "-m", "x", "--claim", "a.txt")
        self.assertNotEqual(0, p.returncode)
        folder = self.repo / ".worktrees" / "one"
        self.assertFalse(folder.exists(), "failed start left its worktree folder behind")
        self.assertEqual("", self.sh("git", "branch", "--list", "agent/omp/one"),
                         "failed start left its branch behind")
        self.assertNotIn(".worktrees/one", self.sh("git", "worktree", "list").replace("\\", "/"))
        self.assertIn("free", self.who("a.txt"))
        self.assertIn("no task", self.run_tool("status"))

    def test_bug_finish_on_hand_deleted_worktree_crashes(self):
        """finish runs git status in a folder that is gone and dies with FileNotFoundError traceback."""
        one = self.start("one", "--claim", "a.txt")
        shutil.rmtree(one)
        p = self.raw_tool("finish", "one", "--test", OK)
        text = p.stdout + p.stderr
        self.assertNotEqual(0, p.returncode)
        self.assertNotIn("Traceback", text, "finish crashed instead of stopping:\n" + text)

    def test_bug_empty_or_damaged_state_json_crashes_with_traceback(self):
        """load() has no guard: empty or corrupt state.json raises JSONDecodeError tracebacks."""
        agents = self.repo / ".git" / "agents"
        agents.mkdir(exist_ok=True)
        state = agents / "state.json"
        for text, args in (("", ("status",)), ("{broken", ("who", "a.txt"))):
            state.write_text(text, encoding="utf-8")
            p = self.raw_tool(*args)
            out = p.stdout + p.stderr
            self.assertNotEqual(0, p.returncode)
            self.assertNotIn("Traceback", out, f"damaged state.json crashed {args}:\n{out}")

    # ------------------------------------------------------------------
    # Attacks that did not find a bug (passing tests).
    # ------------------------------------------------------------------

    def test_slash_and_parent_paths_are_refused(self):
        for bad in ("/", "../x", "C:/x", "a/../../x", "a/../b"):
            p = self.raw_tool("who", bad)
            self.assertNotEqual(0, p.returncode, f"{bad!r} was accepted")
            self.assertIn("stopped", p.stdout + p.stderr)

    def test_unicode_composed_and_decomposed_are_distinct_on_ntfs(self):
        nfc = unicodedata.normalize("NFC", "caf\u00e9.txt")
        nfd = unicodedata.normalize("NFD", "caf\u00e9.txt")
        (self.repo / nfc).write_text("1\n", encoding="utf-8")
        (self.repo / nfd).write_text("2\n", encoding="utf-8")
        self.assertFalse(os.path.samefile(self.repo / nfc, self.repo / nfd))
        self.start("one", "--claim", nfc)
        self.assertIn("one", self.who(nfc))
        self.assertEqual("free", self.who(nfd))

    def test_parallel_same_file_claim_and_crossed_pairs(self):
        self.start("one")
        self.start("two")
        with concurrent.futures.ThreadPoolExecutor(2) as pool:
            results = list(pool.map(lambda t: self.raw_tool("claim", "a.txt", "--task", t), ("one", "two")))
        self.assertEqual([0, 1], sorted(p.returncode for p in results),
                         [p.stdout + p.stderr for p in results])
        holder = self.who("a.txt").split()[0]
        self.assertIn(holder, ("one", "two"))
        self.run_tool("release", "a.txt", "--task", holder)
        with concurrent.futures.ThreadPoolExecutor(2) as pool:
            f1 = pool.submit(self.raw_tool, "claim", "b.txt", "c.txt", "--task", "one")
            f2 = pool.submit(self.raw_tool, "claim", "c.txt", "b.txt", "--task", "two")
            r1, r2 = f1.result(), f2.result()
        self.assertEqual([0, 1], sorted([r1.returncode, r2.returncode]),
                         [r1.stdout + r1.stderr, r2.stdout + r2.stderr])
        wb, wc = self.who("b.txt").split()[0], self.who("c.txt").split()[0]
        self.assertEqual(wb, wc)
        self.assertIn(wb, ("one", "two"))

    def test_killed_lock_holder_and_leftover_tmp_are_harmless(self):
        agents = self.repo / ".git" / "agents"
        agents.mkdir(exist_ok=True)
        helper = self.base / "locker.py"
        helper.write_text(
            "import msvcrt, sys, time\n"
            "f = open(sys.argv[1], 'a+b')\n"
            "f.seek(0)\n"
            "msvcrt.locking(f.fileno(), msvcrt.LK_NBLCK, 1)\n"
            "print('locked', flush=True)\n"
            "time.sleep(60)\n",
            encoding="utf-8")
        p = subprocess.Popen([sys.executable, str(helper), str(agents / "state.lock")],
                             stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, encoding="utf-8",
                             env=self.env)
        line = p.stdout.readline()
        self.assertEqual("locked", line.strip())
        p.kill()
        p.wait(timeout=10)
        p.stdout.close()
        p.stderr.close()
        (agents / "state.tmp").write_text("{left behind", encoding="utf-8")
        self.start("one", "--claim", "a.txt")
        self.assertFalse((agents / "state.tmp").exists())
        data = json.loads((agents / "state.json").read_text(encoding="utf-8"))
        self.assertIn("one", data["tasks"])
        self.assertIn("one", self.who("a.txt"))

    def test_branch_exists_failure_leaves_nothing_reserved(self):
        self.start("one", "--claim", "a.txt")
        self.run_tool("drop", "one")
        p = self.raw_tool("start", "omp", "one", "-m", "x", "--claim", "a.txt")
        self.assertNotEqual(0, p.returncode)
        self.assertFalse((self.repo / ".worktrees" / "one").exists())
        self.assertIn("free", self.who("a.txt"))
        self.assertIn("no task", self.run_tool("status"))

    def test_base_merge_failure_cleans_up_worktree_and_claims(self):
        side = self.base / "side"
        self.sh("git", "worktree", "add", "-q", "-b", "side", str(side), "main")
        (side / "a.txt").write_text("side\n", encoding="utf-8")
        self.sh("git", "add", "-A", cwd=side)
        self.sh("git", "commit", "-qm", "side", cwd=side)
        (self.repo / "a.txt").write_text("main\n", encoding="utf-8")
        self.sh("git", "add", "-A")
        self.sh("git", "commit", "-qm", "main")
        p = self.raw_tool("start", "omp", "one", "-m", "x", "--claim", "b.txt", "--base", "side")
        self.assertNotEqual(0, p.returncode)
        self.assertFalse((self.repo / ".worktrees" / "one").exists())
        self.assertEqual("", self.sh("git", "branch", "--list", "agent/omp/one"))
        self.assertIn("free", self.who("b.txt"))
        self.assertIn("no task", self.run_tool("status"))

    def test_queue_fifo_dropped_waiter_and_file_waited_twice(self):
        self.start("one", "--claim", "a.txt")
        self.start("two")
        self.start("three")
        self.run_tool("claim", "a.txt", "--task", "two", "--queue")
        self.run_tool("claim", "a.txt", "--task", "three", "--queue")
        status = self.run_tool("status")
        self.assertIn("two waits for a.txt", status)
        self.assertIn("three waits for a.txt", status)
        self.run_tool("drop", "two")
        self.run_tool("release", "a.txt", "--task", "one")
        out = self.who("a.txt")
        self.assertIn("three", out)
        self.assertNotIn("two", out)

    def test_commands_from_subfolder_and_other_worktree_use_common_state(self):
        one = self.start("one", "--claim", "a.txt")
        nested = one / "nested"
        nested.mkdir()
        p = self.raw_tool("claim", "b.txt", cwd=nested)
        self.assertEqual(0, p.returncode, p.stdout + p.stderr)
        self.assertIn("one", self.who("b.txt"))
        p = self.raw_tool("start", "omp", "two", "-m", "x", "--claim", "c.txt", cwd=one)
        self.assertEqual(0, p.returncode, p.stdout + p.stderr)
        self.assertTrue((self.repo / ".worktrees" / "two").is_dir())
        self.assertIn("two", self.run_tool("status"))


if __name__ == "__main__":
    unittest.main()
