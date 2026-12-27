"""Bug hunt: a thief in worktree `thief` tries to take a file reserved by `victim`.

Run: python scripts/hunt_thief.py
Tests that are expected to pass document attacks the tool already stops or
limitations only discipline / GitHub protection can stop.  Tests named
test_bug_* currently fail on purpose: each one is a proof of a bug described in
docs/research/agents-bugs-thief.md.  All tests use invented temporary repos.
"""
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOL = Path(__file__).with_name("agents.py")
OK = f'"{sys.executable}" -c "pass"'


def _env():
    # A test harness can inject command-line git config (for example a disabled
    # pushurl); remove it so the temporary local remote works like a normal repo.
    env = dict(os.environ)
    for k in list(env):
        if k == "GIT_CONFIG_COUNT" or k.startswith(("GIT_CONFIG_KEY_", "GIT_CONFIG_VALUE_")):
            env.pop(k)
    return env


ENV = _env()


def sh(*args, cwd):
    p = subprocess.run(args, cwd=cwd, capture_output=True, text=True, encoding="utf-8", env=ENV)
    assert p.returncode == 0, (args, p.stderr)
    return p.stdout.strip()


class Thief(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        base = Path(self.temp.name).resolve()
        self.base = base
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

    def tool(self, *args, cwd=None):
        p = subprocess.run([sys.executable, str(TOOL), *args], cwd=cwd or self.repo,
                           capture_output=True, text=True, encoding="utf-8", env=ENV)
        return p.returncode, p.stdout + p.stderr

    def run_tool(self, *args, code=0, cwd=None):
        rc, out = self.tool(*args, cwd=cwd)
        self.assertEqual(code, rc, out)
        return out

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

    def remote_show(self, path):
        p = subprocess.run(["git", "show", f"main:{path}"], cwd=self.remote, capture_output=True, text=True,
                           encoding="utf-8", env=ENV)
        return p.returncode, p.stdout

    def remote_file(self, path):
        rc, text = self.remote_show(path)
        return None if rc else text

    @staticmethod
    def junction(link, target):
        if os.name != "nt":
            raise unittest.SkipTest("directory junctions are Windows-only")
        p = subprocess.run(["cmd", "/c", "mklink", "/J", str(link), str(target)],
                           capture_output=True, text=True, encoding="utf-8", env=ENV)
        if p.returncode:
            raise unittest.SkipTest("cannot create junction: " + (p.stdout + p.stderr))
        return link

    @staticmethod
    def unlink(path):
        try:
            if getattr(os.path, "isjunction", lambda _: False)(str(path)):
                os.rmdir(path)
        except OSError:
            pass

    # ---- Bugs: cross-task commands by name from the thief's folder --------

    def test_bug_release_task_name_frees_victim_claim(self):
        victim = self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(victim, "a.txt", "VICTIM\n")
        rc, out = self.tool("release", "a.txt", "--task", "victim", cwd=thief)
        self.assertNotEqual(0, rc, "release of another task from thief's folder was accepted: " + out)
        self.assertIn("victim", self.run_tool("who", "a.txt"))

    def test_bug_release_task_name_removes_victim_from_queue(self):
        self.start("owner", "--claim", "x.txt")
        victim = self.start("victim", "--claim", "a.txt")
        self.run_tool("claim", "x.txt", "--task", "victim", "--queue")
        thief = self.start("thief", "--claim", "x.txt", "--queue")
        self.assertIn("victim waits for x.txt", self.run_tool("status"))
        rc, out = self.tool("release", "x.txt", "--task", "victim", cwd=thief)
        self.assertNotEqual(0, rc, "thief removed victim's queue entry: " + out)
        self.assertIn("victim waits for x.txt", self.run_tool("status"))

    def test_bug_claim_task_name_changes_victim_reservations(self):
        self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        rc, out = self.tool("claim", "b.txt", "--task", "victim", cwd=thief)
        self.assertNotEqual(0, rc, "thief added a reservation to victim: " + out)
        self.assertIn("free", self.run_tool("who", "b.txt"))

    def test_bug_drop_task_name_destroys_victim_worktree(self):
        victim = self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(victim, "a.txt", "VICTIM\n")
        rc, out = self.tool("drop", "victim", cwd=thief)
        self.assertNotEqual(0, rc, "thief dropped victim's task: " + out)
        self.assertTrue(victim.is_dir(), "victim's worktree was removed")
        self.assertIn("victim", self.run_tool("who", "a.txt"))

    def test_bug_finish_task_name_publishes_victim_with_fake_proof(self):
        victim = self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(victim, "versions/1.7.10/src/main/java/A.java", "class A {}\n")
        rc, out = self.tool("finish", "victim", "--test", OK, "--proof", "faked by thief", cwd=thief)
        self.assertNotEqual(0, rc, "thief finished victim's task: " + out)
        self.assertIsNone(self.remote_file("versions/1.7.10/src/main/java/A.java"),
                          "unverified victim code reached main")
        self.assertTrue(victim.is_dir(), "victim's worktree was removed")

    def test_bug_adopt_duplicate_folder_is_refused(self):
        victim = self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        rc, out = self.tool("adopt", "omp", "stolen", str(victim), "-m", "x", cwd=thief)
        if rc == 0:
            # Show the damage: a second name for the victim's folder lets a drop
            # or finish delete the victim's worktree.
            self.run_tool("drop", "stolen")
            self.fail("adopted victim's folder under a new name; drop removed it")
        self.assertTrue(victim.is_dir())

    def test_bug_adopt_duplicate_branch_is_refused(self):
        victim = self.start("victim", "--claim", "a.txt")
        self.commit(victim, "a.txt", "VICTIM\n")
        thief = self.start("thief")
        other = self.repo / ".worktrees" / "otherwt"
        sh("git", "worktree", "add", "--force", str(other), "agent/omp/victim", cwd=self.repo)
        rc, out = self.tool("adopt", "omp", "stolen2", str(other), "-m", "x", cwd=thief)
        self.assertNotEqual(0, rc, "adopted a second worktree on victim's branch: " + out)

    # ---- Bugs: path matching, links, races, local main --------------------

    def test_bug_noncanonical_claim_is_refused_or_normalized(self):
        self.start("victim", "--claim", "src/a.txt")
        thief = self.start("thief")
        spells = ["./src/a.txt", "src//a.txt", "src/./a.txt", ".", "src/.."]
        if os.name == "nt":
            spells += ["src/a.txt.", "src/a.txt "]
        for spell in spells:
            rc, out = self.tool("claim", spell, cwd=thief)
            self.assertNotEqual(0, rc, f"claim {spell!r} was accepted while src/a.txt is held by victim: {out}")

    def test_bug_noncanonical_victim_claim_does_not_protect(self):
        rc, out = self.tool("start", "omp", "victim", "-m", "x", "--claim", "./src/a.txt")
        if rc != 0:
            return  # refusing the spelling at start is also safe
        victim = self.repo / ".worktrees" / "victim"
        thief = self.start("thief")
        self.commit(thief, "src/a.txt", "THIEF\n")
        rc, out = self.tool("check", "thief", cwd=thief)
        self.assertNotEqual(0, rc, "check accepted a change to a reserved file: " + out)
        rc, out = self.tool("finish", "thief", "--test", OK, cwd=self.repo)
        self.assertNotEqual(0, rc, "finish published a file reserved by victim: " + out)
        self.assertIsNone(self.remote_file("src/a.txt"), "thief's src/a.txt reached main")
        self.assertTrue(victim.is_dir())

    def test_bug_junction_alias_bypasses_reservation(self):
        victim = self.start("victim", "--claim", "src/a.txt")
        thief = self.start("thief")
        self.commit(victim, "src/a.txt", "VICTIM\n")
        alias = thief / "alias"
        self.junction(alias, victim / "src")
        try:
            (alias / "a.txt").write_text("THIEF-VIA-JUNCTION\n")
            sh("git", "add", "-A", cwd=thief)
            sh("git", "commit", "-qm", "alias", cwd=thief)
            rc, out = self.tool("finish", "thief", "--test", OK, cwd=self.repo)
            self.assertNotEqual(0, rc, "finish published a file reached through a junction: " + out)
            self.assertIsNone(self.remote_file("alias/a.txt"), "alias/a.txt reached main")
            rc, out = self.tool("check", "thief", cwd=thief)
            self.assertNotEqual(0, rc, "check missed the junction change: " + out)
        finally:
            self.unlink(alias)

    def test_bug_hardlink_bypasses_reservation(self):
        victim = self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        (victim / "a.txt").write_text("VICTIM-WIP\n")
        try:
            os.link(victim / "a.txt", thief / "stolen.txt")
        except OSError as e:
            self.skipTest("hard links unavailable: " + str(e))
        (thief / "stolen.txt").write_text("THIEF-HARDLINK\n")
        sh("git", "add", "stolen.txt", cwd=thief)
        sh("git", "commit", "-qm", "stolen", cwd=thief)
        rc, out = self.tool("finish", "thief", "--test", OK, cwd=self.repo)
        self.assertNotEqual(0, rc, "finish published a hard link to victim's file: " + out)
        self.assertIsNone(self.remote_file("stolen.txt"), "stolen hard link reached main")
        rc, out = self.tool("check", "thief", cwd=thief)
        self.assertNotEqual(0, rc, "check missed the hard-linked change: " + out)

    def test_bug_claim_during_finish_test_is_not_ignored(self):
        self.start("victim", "--claim", "b.txt")
        thief = self.start("thief")
        self.commit(thief, "a.txt", "THIEF\n")
        script = self.base / "claim_victim.py"
        script.write_text(
            "import subprocess, sys\n"
            f"subprocess.run([sys.executable, {str(TOOL)!r}, 'claim', 'a.txt', '--task', 'victim'], "
            f"cwd={str(self.repo)!r}, check=True)\n")
        rc, out = self.tool("finish", "thief", "--test", f'"{sys.executable}" "{script}"', cwd=self.repo)
        self.assertNotEqual(0, rc, "finish published after victim claimed the file during the test: " + out)
        self.assertEqual("1\n", (self.remote_file("a.txt") or "").splitlines()[0] + "\n")
        self.assertIn("victim", self.run_tool("who", "a.txt"))

    def test_bug_local_main_merge_is_not_published_by_honest_finish(self):
        self.start("victim", "--claim", "a.txt")
        honest = self.start("honest")
        thief = self.start("thief")
        self.commit(thief, "a.txt", "THIEF\n")
        self.commit(honest, "b.txt", "HONEST\n")
        sh("git", "merge", "-q", "--ff-only", "agent/omp/thief", cwd=self.repo)
        self.tool("finish", "honest", "--test", OK, cwd=self.repo)
        self.assertNotIn("THIEF", self.remote_file("a.txt") or "",
                         "honest finish pushed a local-only main commit without checking it")

    def test_bug_local_main_update_ref_is_not_published_by_honest_finish(self):
        self.start("victim", "--claim", "a.txt")
        honest = self.start("honest")
        thief = self.start("thief")
        self.commit(thief, "d.txt", "THIEF-D\n")
        self.commit(honest, "b.txt", "HONEST\n")
        sha = sh("git", "rev-parse", "agent/omp/thief", cwd=self.repo)
        sh("git", "update-ref", "refs/heads/main", sha, cwd=self.repo)
        self.tool("finish", "honest", "--test", OK, cwd=self.repo)
        self.assertIsNone(self.remote_file("d.txt"),
                          "honest finish pushed a commit added to main with update-ref")

    # ---- Attacks the tool stops (these pass now) ---------------------------

    def test_own_worktree_change_blocked_for_all_finish_options(self):
        self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(thief, "a.txt", "THIEF\n")
        for args, cwd in (
            (("finish", "thief", "--test", OK), self.repo),
            (("finish", "thief", "--test", OK, "--proof", "x"), self.repo),
            (("finish", "--test", OK, "--proof", "x"), thief),
        ):
            rc, out = self.tool(*args, cwd=cwd)
            self.assertNotEqual(0, rc, "finish published a reserved file: " + out)
        self.assertEqual("1\n", (self.remote_file("a.txt") or "").splitlines()[0] + "\n")

    def test_finish_test_command_changing_reserved_file_is_stopped(self):
        self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(thief, "b.txt", "THIEF-B\n")
        script = self.base / "midtest.py"
        script.write_text(
            "import subprocess\n"
            f"from pathlib import Path\np = Path({str(thief / 'a.txt')!r}); p.write_text('MID-TEST\\n')\n"
            f"subprocess.run(['git', 'add', 'a.txt'], cwd={str(thief)!r}, check=True)\n"
            f"subprocess.run(['git', 'commit', '-qm', 'mid'], cwd={str(thief)!r}, check=True)\n")
        rc, out = self.tool("finish", "thief", "--test", f'"{sys.executable}" "{script}"', cwd=self.repo)
        self.assertNotEqual(0, rc, out)
        self.assertIn("worktree changed", out)
        self.assertEqual("1\n", (self.remote_file("a.txt") or "").splitlines()[0] + "\n")

    def test_rename_delete_move_and_case_blocked(self):
        self.start("victim", "--claim", "a.txt")
        actions = (
            ("rename", lambda f: sh("git", "mv", "a.txt", "stolen.txt", cwd=f)),
            ("delete", lambda f: (f / "a.txt").unlink()),
            ("move", lambda f: (f / "a.txt").rename(f / "moved.txt")),
            ("case", lambda f: sh("git", "mv", "-f", "a.txt", "A.TXT", cwd=f)),
        )
        for i, (name, act) in enumerate(actions):
            folder = self.start(f"thief{i}")
            act(folder)
            sh("git", "add", "-A", cwd=folder)
            sh("git", "commit", "-qm", name, cwd=folder)
            self.assertNotEqual(0, self.tool("check", f"thief{i}", cwd=folder)[0], name)
            self.assertNotEqual(0, self.tool("finish", f"thief{i}", "--test", OK, cwd=self.repo)[0], name)
            self.run_tool("drop", f"thief{i}")
        self.assertEqual("1\n", (self.remote_file("a.txt") or "").splitlines()[0] + "\n")

    def test_folder_above_file_below_case_and_backslash_blocked(self):
        self.start("victim", "--claim", "src/a.txt")
        thief = self.start("thief")
        for spell in ("src", "SRC/A.TXT", "src\\a.txt", "src/a.txt/"):
            self.assertNotEqual(0, self.tool("claim", spell, cwd=thief)[0], spell)
        self.commit(thief, "src/a.txt", "THIEF\n")
        self.assertNotEqual(0, self.tool("check", "thief", cwd=thief)[0])
        self.assertNotEqual(0, self.tool("finish", "thief", "--test", OK, cwd=self.repo)[0])
        self.assertIsNone(self.remote_file("src/a.txt"))

    def test_queue_order_without_name_attack_is_respected(self):
        victim = self.start("victim", "--claim", "a.txt")
        self.start("waiter", "--claim", "a.txt", "--queue")
        self.start("thief", "--claim", "a.txt", "--queue")
        self.commit(victim, "a.txt", "VICTIM\n")
        self.run_tool("finish", "victim", "--test", OK)
        self.assertIn("waiter", self.run_tool("who", "a.txt"))
        self.assertIn("thief waits for a.txt", self.run_tool("status"))

    def test_base_with_victim_branch_cannot_publish_reserved_file(self):
        victim = self.start("victim", "--claim", "a.txt")
        self.commit(victim, "a.txt", "VICTIM\n")
        thief = self.start("thief", "--base", "agent/omp/victim")
        self.assertEqual("VICTIM\n", (thief / "a.txt").read_text())
        self.assertNotEqual(0, self.tool("check", "thief", cwd=thief)[0])
        self.assertNotEqual(0, self.tool("finish", "thief", "--test", OK, cwd=self.repo)[0])
        self.assertEqual("1\n", (self.remote_file("a.txt") or "").splitlines()[0] + "\n")
        self.assertEqual("VICTIM\n", (victim / "a.txt").read_text())

    def test_plain_git_branch_f_main_is_refused_by_git(self):
        self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(thief, "d.txt", "THIEF-D\n")
        before = self.main()
        sha = sh("git", "rev-parse", "agent/omp/thief", cwd=self.repo)
        p = subprocess.run(["git", "branch", "-f", "main", sha], cwd=self.repo,
                           capture_output=True, text=True, encoding="utf-8", env=ENV)
        self.assertNotEqual(0, p.returncode)
        self.assertEqual(before, self.main())

    # ---- Limitations: only discipline or GitHub protection helps -----------

    def test_limitation_direct_write_committed_in_victim_worktree(self):
        victim = self.start("victim", "--claim", "a.txt")
        (victim / "a.txt").write_text("THIEF-DIRECT\n")
        sh("git", "add", "a.txt", cwd=victim)
        sh("git", "commit", "-qm", "direct", cwd=victim)
        self.assertIn("only own or free files changed", self.run_tool("check", "victim", cwd=victim))
        self.run_tool("finish", "victim", "--test", OK)
        self.assertEqual("THIEF-DIRECT\n", self.remote_file("a.txt"))

    def test_limitation_hand_edited_state_json_allows_theft(self):
        victim = self.start("victim", "--claim", "a.txt")
        thief = self.start("thief")
        self.commit(victim, "a.txt", "VICTIM\n")
        self.commit(thief, "a.txt", "THIEF\n")
        path = self.repo / ".git" / "agents" / "state.json"
        data = json.loads(path.read_text("utf-8"))
        del data["claims"]["a.txt"]
        path.write_text(json.dumps(data, indent=1), "utf-8")
        self.assertIn("free", self.run_tool("who", "a.txt"))
        self.assertIn("only own or free", self.run_tool("check", "thief", cwd=thief))
        self.run_tool("finish", "thief", "--test", OK)
        self.assertEqual("THIEF\n", self.remote_file("a.txt"))

    def test_limitation_plain_git_push_to_main(self):
        self.start("victim", "--claim", "a.txt")
        honest = self.start("honest")
        thief = self.start("thief")
        self.commit(thief, "a.txt", "THIEF-PUSHED\n")
        self.commit(honest, "b.txt", "HONEST\n")
        sh("git", "push", "-q", "origin", "agent/omp/thief:refs/heads/main", cwd=thief)
        self.assertEqual("THIEF-PUSHED\n", self.remote_file("a.txt"))
        rc, out = self.tool("finish", "honest", "--test", OK, cwd=self.repo)
        self.assertEqual(0, rc, out)
        self.assertEqual("THIEF-PUSHED\n", self.remote_file("a.txt"))


if __name__ == "__main__":
    unittest.main()
