# Bug hunt: finish, drop, adopt, conflicts, newest_main, forward, remove

Scope: `scripts/agents.py` on Windows 11, Python 3.12, git 2.56. All tests in `scripts/hunt_finish.py` use invented
repositories in a temporary folder; no real repository, remote or network was touched. The session harness exports
`GIT_CONFIG_COUNT`/`GIT_CONFIG_*` that disables pushes, so the hunt's test helper strips those variables from its own
child environments before running git; only local bare repositories are pushed to.

Run all tests: `python scripts/hunt_finish.py` (four tests run at a time, as in `scripts/test_agents.py`). Tests named
`test_bug_*` fail before a repair and are expected to pass after it. Tests named `test_ok_*` pass now and record attacks
that found no bug.

Verification: `python scripts/hunt_finish.py` was run three times; each run reported `31 tests, 19 failed` with the
same 19 `test_bug_*` tests failing for the reasons below and all 12 `test_ok_*` tests passing.

## Bugs, ordered by damage

### 1. `drop` and `finish` silently delete ignored files (lost work)

- Tests: `test_bug_drop_deletes_ignored_files`, `test_bug_finish_deletes_ignored_files`
- What happens: `cmd_drop` checks `git status --porcelain` (agents.py:369) and `cmd_finish` checks it before and after
  tests (agents.py:305,333). Neither asks for ignored files, so a worktree containing only ignored files looks clean.
  `remove()` then runs `git worktree remove --force` (agents.py:355), which deletes the ignored file. `drop` exits 0
  and forgets the task; `finish` exits 0 and deletes the file after publishing. The tests put `local.secret` in the
  worktree, add `*.secret` to `.git/info/exclude`, and observe that the file is gone while the command reports success.
- What should happen: do not delete ignored/untracked files silently. Check ignored files (`git status --porcelain
  --ignored` or `git ls-files --others --ignored --exclude-standard`) before `worktree remove --force` and stop with a
  message, or move/preserve them; at least require an explicit opt-in to discard them.
- Likelihood: medium. Ignored local configs, secrets, logs, test data and build outputs are common in a worktree.
- Damage: lost work (irreversible deletion of files that existed nowhere else).
- Line: agents.py:355 (`worktree remove --force`) reached from agents.py:305/333/369; status checks at agents.py:305,
  333, 369 lack `--ignored`.
- Proposal: before removing a worktree, refuse if `git status --porcelain --ignored` lists anything other than known
  build directories, or preserve such files in a backup/diagnostics folder; never use `--force` blindly.

### 2. Local `main` commits that were never pushed are published silently (wrong main)

- Test: `test_bug_local_main_ahead_is_published_silently`
- What happens: `newest_main()` only moves `main` when `origin/main` is not an ancestor of local `main`
  (agents.py:179). If local `main` has commits that were never pushed (or the remote was rolled back), it leaves local
  `main` ahead, starts the task branch from that local `main`, and `finish` later pushes `tested:refs/heads/main`
  (agents.py:342). The push fast-forwards the remote over the unpublished commits without ever fetching or testing
  them through the tool. The test commits `unpublished.txt` directly on local `main`, then finishes an unrelated task;
  `unpublished.txt` appears in the remote `main`.
- What should happen: `finish` must not publish commits that are only local `main` and were never part of the task or
  the fetched remote. Either refuse when local `main` is ahead of `origin/main` ("local main has unpushed commits"),
  or base the merge/push only on `origin/main` and leave local-only commits out; the reviewer must reconcile them
  explicitly. The same check should protect `start` (a new task based on an unpushed local main).
- Likelihood: medium. A reviewer or local experiment can commit on `main`; a force-pushed/rolled-back remote also leaves
  local `main` ahead.
- Damage: wrong `main` (unreviewed/non-building commits published silently).
- Line: agents.py:175-180 (`newest_main`), agents.py:319-343 (`cmd_finish` merges local `main` and pushes `tested`),
  agents.py:196-197 (`cmd_start` bases the new branch on local `main`).
- Proposal: after `fetch`, require `refs/heads/main == refs/remotes/origin/main` (or verify local `main` is an
  ancestor of `origin/main`) and stop otherwise; never include local-only `main` commits in the `finish` push.

### 3. A tag with the task branch's name shadows the branch and bypasses proof and tests (wrong main)

- Test: `test_bug_tag_with_branch_name_bypasses_proof_and_tests`
- What happens: `changed()` resolves unqualified names (`"main"`, `t["branch"]`) in `merge-base`/`diff`
  (agents.py:155-156). Git permits a tag and a branch with the same short name; in the test a tag `agent/omp/one`
  points at a side commit that changes only `docs/side.md`, while the real branch `agent/omp/one` changes
  `versions/1.7.10/src/main/java/A.java`. Git resolution uses the tag, so `changed()` reports only a `.md` file: the
  `/src/main/` check (agents.py:314) does not trigger, no `--proof` is required, and `tests()` returns no Gradle build.
  `finish` then pushes the real worktree `HEAD` (`tested`, agents.py:326/342), publishing untested mod code without a
  proof. A tag pointing at `main` produces the other symptom: `finish` says "nothing to publish" and refuses to publish
  a real task.
- What should happen: always qualify refs (`refs/heads/<branch>`, `refs/remotes/origin/main`) or resolve them with
  `git rev-parse --verify refs/heads/...`; a tag must never shadow the task branch or change what is tested or pushed.
  Also compare the commit tested with the commit pushed explicitly.
- Likelihood: low for a tag named exactly `agent/<agent>/<slug>`, but tags are cheap to create and any tag with that
  name silently disables the proof/test gate.
- Damage: wrong `main` (unproved, untested code published); wrong message/blocked in the benign case.
- Lines: agents.py:155-156 (`changed`), agents.py:165 and 266-267 (`clash` used by `conflicts`), agents.py:314-315
  (proof check sees the shadowed file list), agents.py:326-342 (tests see the shadowed file list, push uses `HEAD`),
  agents.py:360-361 (`branch -D`/`ls-remote` with the short name).
- Proposal: construct explicit refs once per task (`refs/heads/<branch>`) and use them in all merge-base, diff,
  merge-tree, rev-parse, branch and ls-remote calls.

### 4. Build files outside `versions/<version>/` trigger no test (wrong main, untested)

- Test: `test_bug_root_build_file_is_published_without_tests`
- What happens: `tests()` (agents.py:290-298) selects only first-two-components paths under `versions/` and paths under
  `scripts/`, and drops `.md`/`.txt` (agents.py:292). A changed root `build.gradle.kts` (or `settings.gradle.kts`,
  `gradle.properties`, wrapper files, shared sources, `versions/build.gradle`, etc.) is code according to line 292 but
  produces an empty test list. `cmd_finish` loops over `tests(changed(t))` (agents.py:327), runs nothing, pushes and
  prints `is in main`. The test puts a fake `versions/1.7.10/gradlew.bat` that writes a marker, commits a root
  `build.gradle.kts`, and the marker is never created.
- What should happen: build files that affect versions (root build/settings/gradle.properties/wrapper/shared source)
  must run the builds of every version (or a root build), or `finish` must stop and demand an explicit test command.
  Empty test selection for non-text code should never mean "tested".
- Likelihood: medium. Build files are edited frequently; the repository currently has one version folder, but shared
  build files are normal and any new top-level build file hits this.
- Damage: wrong `main` (untested code published with no warning).
- Lines: agents.py:290-298 (`tests`), agents.py:327-332 (`cmd_finish` accepts [] silently).
- Proposal: classify build/configuration paths outside `versions/` as affecting all versions and add a build/test for
  them; if a code file cannot be mapped to a test target, raise `Stop` instead of silently continuing.

### 5. `.txt` mod resources under `src/main` skip the build even though they need `--proof` (wrong main)

- Test: `test_bug_txt_mod_resource_is_published_without_tests`
- What happens: `tests()` removes every path ending in `.md`/`.txt` from `code` (agents.py:292), while `cmd_finish`
  considers any path containing `/src/main/` mod code and requires `--proof` (agents.py:314). The test changes
  `versions/1.7.10/src/main/resources/config.txt`, supplies `--proof`, and no Gradle build runs (fake wrapper marker is
  never written); `finish` exits 0. A `.txt` resource read by the mod is treated as code for proof but as documentation
  for testing.
- What should happen: only documentation text outside `src/main` (or a known docs list) is exempt; resources under
  `versions/*/src/main/` should trigger the version build like any other mod content, or at least `finish` should refuse
  to treat them as text.
- Likelihood: low-medium (mods do ship `.txt` configs/data; generated data can be large).
- Damage: wrong `main` (mod resource change published without a build).
- Lines: agents.py:292 (`endswith((".md", ".txt"))`), agents.py:314 (`"/src/main/"` proof check).
- Proposal: decide text by path as well as extension: never exempt `versions/*/src/main/**`; optionally restrict the
  exemption to `docs/**`, root `*.md`/`*.txt` and `README*`.

### 6. Successful test output is hidden, so zero tests / `NO-SOURCE` look green

- Test: `test_bug_successful_test_output_is_hidden_even_when_nothing_tested`
- What happens: `cmd_finish` runs the test command with `capture_output=True` (agents.py:329-330) and only prints the
  captured text when `p.returncode` is nonzero (agents.py:331-332). A passing test that prints `NO-SOURCE zero tests
  executed` produces no output at all; `finish` says `is in main` and exits 0. This applies to `--test` as well as to
  automatic Gradle builds, so the reviewer cannot count tests, see skipped tests or notice `NO-SOURCE` as required by
  `docs/WORKFLOW.md`.
- What should happen: on success, show the test output (or at least a summary and a warning when zero tests ran/NO-SOURCE
  appears); do not hide the evidence needed to decide whether anything was tested. Reject or flag `NO-SOURCE`/zero-test
  results if the workflow rule is enforced by the tool.
- Likelihood: medium. Gradle tasks with no tests or misconfigured source sets commonly print `NO-SOURCE` while exiting
  0; any `--test` command that does nothing looks successful.
- Damage: wrong `main` (untested change accepted as tested; false confidence).
- Lines: agents.py:329-332 (`subprocess.run(... capture_output=True)` and only printing in the error branch),
  agents.py:327 lexical `--test` branch.
- Proposal: write test output to a temporary file or capture it and print it on success too (or print a tail/summary);
  scan for zero-test/`NO-SOURCE` markers or record test counts and fail/warn.

### 7. Open changes in the main checkout leave the remote ahead and the local main behind (wrong state)

- Test: `test_bug_main_checkout_open_changes_leave_remote_ahead_of_local`
- What happens: `cmd_finish` pushes `tested` to `origin/main` (agents.py:342) before `forward(tested)` (agents.py:343).
  `forward()` runs `git merge --ff-only -q target` in the main checkout when it is on `main` (agents.py:186). If the
  main checkout has uncommitted changes in a file the task changed, git refuses the fast-forward; `finish` exits 1
  ("stopped: git merge --ff-only ..."), but the remote `main` has already moved and local `main` has not. The task stays
  registered and the next `finish` fails again until the user cleans the main checkout. The test leaves a dirty
  `a.txt` in the main checkout and observes `remote != local` and exit 1.
- What should happen: validate before pushing that the local main checkout can be fast-forwarded (or handle the local
  update failure and report that remote already moved, with a recovery command). A refused/failed `finish` must not
  leave remote `main` and local `main` split.
- Likelihood: medium-low (dirty main checkout happens during manual review; untracked file collisions behave the same).
- Damage: wrong state; command reports failure after publishing; task blocked until manual cleanup.
- Lines: agents.py:342-343 (push before forward), agents.py:183-190 (`forward` can fail after push).
- Proposal: preflight `forward` (check the main checkout is clean for paths in the diff / `git merge-tree` ff) before
  pushing; if local update fails after a successful push, report clearly which side moved and offer/perform repair
  (e.g., `git reset --keep`/stash guidance), and keep the state consistent.

### 8. A test that starts a child process (or hangs) blocks `finish` forever and holds the merge lock

- Test: `test_bug_child_process_in_test_hangs_finish`
- What happens: `subprocess.run(command, ..., capture_output=True)` (agents.py:329-330) has no timeout and uses pipes.
  A test command that spawns a background child inheriting stdout/stderr and then exits 0 never closes the pipe, so
  `subprocess.run` waits for the child (the test's child sleeps 90 s; `finish` is still blocked after 30 s). There is no
  timeout for a test that simply sleeps forever. While blocked, `finish` holds `merge.lock` (`wait=3600`, agents.py:317),
  so every other `finish` waits for up to an hour. On a timeout-kill, killing only the shell can leave descendants and
  still block on pipes unless the whole process tree is terminated.
- What should happen: bound test runtime (configurable timeout), redirect/capture output so inherited pipe handles of
  grandchildren cannot hang the parent, and on timeout terminate the process tree; release the lock promptly.
- Likelihood: medium. Tests/tools that start servers, daemons, Gradle daemons, JVMs or subprocesses are common; an
  orphan child keeping handles is easy on Windows.
- Damage: blocked for good (all finishes blocked by merge.lock until manual kill); test output lost.
- Lines: agents.py:317 (`locked("merge.lock", wait=3600)`), agents.py:329-330 (no timeout, pipes inherited by children).
- Proposal: specify `timeout=` on `subprocess.run`, capture via temporary files (or close read ends after the direct
  child if safe) and on timeout kill the process tree (Windows Job Object or `taskkill /T` via a small helper).

### 9. `finish` is not idempotent after local `main` already moved (killed before state save)

- Test: `test_bug_finish_after_main_already_moved_is_not_idempotent`
- What happens: `finish` moves local `main` with `forward(tested)` (agents.py:343) before it frees/pops the task state
  (agents.py:344-346). If the process is killed after the forward but before the state save (or the state write fails),
  `main` and the remote already contain the branch tip while the task is still registered. The next `finish` calls
  `changed(t)` (agents.py:155-156): `merge-base(main, branch)` is the branch tip and the diff is empty (the worktree is
  clean), so line 312 raises `Stop("nothing to publish; end the task with drop")`. The test reproduces exactly that
  state (remote/local main at branch tip, worktree/state untouched); rerunning `finish` exits 1, leaves the task,
  claims and worktree registered, and `drop` would keep the already-merged branch.
- What should happen: `finish` should recognize that the task branch is already merged into `main` (tested commit is an
  ancestor of `main`) and complete cleanup/free claims idempotently, rather than telling the reviewer there is nothing
  to publish. Also avoid leaving state behind: save the tested/target commit before moving refs or make state updates
  recoverable.
- Likelihood: low-medium (kill/crash/power loss in the small window between forward and state save, or a failed state
  write).
- Damage: blocked task/worktree; wrong message; manual drop needed (branch stays though it is in main).
- Lines: agents.py:344-346 (state pop after forward), agents.py:155-156 and 311-313 (`changed` empty -> Stop).
- Proposal: before the "nothing to publish" stop, if clean and `git merge-base --is-ancestor <branch> main` (or the
  recorded tested commit is in `main`), run the cleanup path; persist `tested`/`published` in the task state before
  moving refs so interrupted runs can be finished.

### 10. Another task reserving a changed file while the first is being tested is not rechecked

- Test: `test_bug_second_task_reserving_a_file_during_test_is_not_rechecked`
- What happens: `cmd_finish` loads state once at line 302, checks `strangers(data, slug, t)` at line 309 before the
  merge/test loop, and never reloads/rechecks after tests. The test's test command runs `agents.py claim x.txt --task
  two` while `finish one` is testing. `finish one` then publishes `x.txt` (changed by one) to `main` and frees one's
  claims; two now holds a claim on `x.txt` whose content is already in `main`, and the finish did not stop with "files
  of other tasks were changed".
- What should happen: after the tests and before pushing/forwarding, reload state under its lock and run the
  stranger/reservation check again (also recheck worktree cleanliness and `changed()`); another task's reservation made
  during testing must block publication or require resolution, and files reserved by another task must not land in
  `main` unnoticed.
- Likelihood: low-medium (reviewer runs finish while another agent claims/starts a task; tests can take minutes).
- Damage: coordination/wrong main (a file reserved by another task is published under that task's claim; future work by
  two is confused).
- Lines: agents.py:302 (`data = load()`), agents.py:309-310 (only early stranger check), agents.py:327-343 (no recheck
  before push).
- Proposal: after tests, before push, re-load state and repeat `strangers` check (and consider holding/rechecking state
  claims around the critical section); stop without publishing if any changed file is now reserved by another task.

### 11. `adopt` accepts the main checkout or an already registered worktree (broken task state)

- Tests: `test_bug_adopt_accepts_main_checkout_on_another_branch`,
  `test_bug_adopt_accepts_already_registered_worktree`
- What happens: `cmd_adopt` only rejects an empty branch, `main`, and a bad slug (agents.py:219); it never verifies
  that `a.folder` is a linked worktree of this repository, not the main working tree, and not already a task. The first
  test switches the main checkout to `feature`; `adopt` registers the repository itself as task `feat` (exit 0). The
  second registers the folder of existing task `one` again as task `two` (exit 0). Afterwards both tasks point at the
  same folder/branch; finishing one removes the worktree/branch and leaves the other task dangling, and `status` then
  stops with `git rev-list --count main..agent/omp/one: unknown revision` (probe). Dropping/finishing the main checkout
  cannot remove the main worktree either and leaves state inconsistent.
- What should happen: `adopt` must require a linked worktree belonging to this repository (`--show-toplevel` equals the
  resolved folder, `--git-common-dir` equals this repo's common dir, `--git-dir` is not the common dir), must reject
  the main working tree, and must reject a folder/branch already used by another task; also validate `a.agent` like
  `cmd_start` does.
- Likelihood: low-medium (operator adopts the main checkout after switching branches, or same worktree twice).
- Damage: state corruption / blocked commands / status crash; cleanup may touch the main checkout or delete a task's
  branch leaving another task dangling.
- Lines: agents.py:217-228 (`cmd_adopt` checks only branch/slug and reserves).
- Proposal: resolve and compare the common git dir and worktree top level in `cmd_adopt`, check no existing task has the
  same folder or branch, require a linked worktree, and validate the agent name.

### 12. `forward` moves `main` under another worktree that has `main` checked out, leaving it dirty

- Test: `test_bug_forward_leaves_main_worktree_stale`
- What happens: `forward()` chooses the `merge --ff-only` path only when the repository root checkout is on `main`
  (agents.py:185-186). Otherwise it runs `git update-ref refs/heads/main target` (agents.py:190) without checking
  whether another linked worktree currently has `main` checked out. In the test the root is switched to `other`, a
  linked worktree `mainwt` is added on `main`, and `finish` succeeds. `update-ref` moves the branch ref behind
  `mainwt`'s back; `mainwt`'s index and files still hold the old tree while `HEAD` points at the new commit, so
  `git status` in `mainwt` shows `M a.txt` (a staged revert of the publication). A later `git commit`/checkout there can
  easily undo or conflict with the published change.
- What should happen: find the worktree that has `main` checked out (`git worktree list --porcelain`) and fast-forward
  it with its own merge (failing before push if dirty/not fast-forwardable), or refuse to move `main` while it is
  checked out elsewhere; never silently update-ref a checked-out branch.
- Likelihood: low (needs a linked worktree on `main` while the root checkout is on another branch).
- Damage: wrong/stale main checkout; possible accidental revert of published work.
- Lines: agents.py:183-190 (`forward`, especially line 190 `update-ref`).
- Proposal: detect `main` checked out in any worktree and use `git -C <that worktree> merge --ff-only` (after preflight
  and before push); only use `update-ref` when `main` is not checked out anywhere.

### 13. Locked worktree: `finish`/`drop` delete task state before cleanup, then leave orphan worktree and branch

- Tests: `test_bug_finish_forgets_task_when_worktree_cannot_be_removed`,
  `test_bug_drop_forgets_task_when_worktree_cannot_be_removed`
- What happens: `finish` frees claims and removes the task from state (agents.py:344-346) and `drop` frees/pops state
  (agents.py:371-372) before calling `remove()` (agents.py:353-358). On Windows an open file handle in the worktree
  makes `git worktree remove --force` fail (agents.py:355); `remove()` prints "folder stays, remove it later" and
  returns, and because of the early return the local branch and remote branch deletion (agents.py:359-362) is skipped.
  Both commands exit 0 with state saying no task; the folder and branch remain, `start` refuses the same slug because
  the folder exists, and no tool command can retry the cleanup. For `finish` the work is already in main, but the
  worktree, local branch and possibly remote branch are orphaned; for `drop` the same happens before publishing.
- What should happen: perform the worktree removal while the task still exists (or keep a cleanup-pending task), report
  failure with nonzero exit and let `finish`/`drop` be retried after the handle is released; only free claims/pop state
  (and log success) after removal succeeds, and delete branches when the worktree is gone.
- Likelihood: medium on Windows (open files from editors, Gradle daemons, antivirus, test processes).
- Damage: blocked cleanup / manual git worktree repair; orphan branches; command reports success while cleanup failed.
- Lines: agents.py:344-346 (state changed before `remove`), agents.py:353-362 (`remove` returns before branch cleanup),
  agents.py:365-373 (`cmd_drop` frees/pops before `remove`).
- Proposal: reorder `finish`/`drop` so `remove` succeeds before popping state/freeing claims; on removal failure keep
  the task registered, leave claims intact, return nonzero and print how to retry; allow retry to remove branches once
  the folder is gone. (Long paths >260 with `core.longpaths=true` did work; only locks fail.)

### 14. `conflicts` exits 0 when the conflict is with another task

- Test: `test_bug_conflicts_with_another_task_exits_zero`
- What happens: `cmd_conflicts` prints every conflict but returns `1 if found[0][1] else 0` (agents.py:270), i.e. only
  when the first entry (main) has conflicts. In the test both tasks change `a.txt` differently; `conflicts two` prints
  `main: no conflict` and `one: a.txt`, then exits 0. A script or reviewer checking the exit status (as with `check`)
  treats the join as safe.
- What should happen: return 1 when any found pair has conflicts (main or another task), or document/return separate
  statuses; `conflicts` should be usable as a predicate.
- Likelihood: medium-low (reviewer reads human output, scripts may check status).
- Damage: wrong message/exit status; conflicts with another task overlooked.
- Line: agents.py:270 (`return 1 if found[0][1] else 0`).
- Proposal: `return 1 if any(files for _, files in found) else 0`.

### 15. Non-UTF-8 console crashes `status` (and any command printing non-ASCII paths)

- Test: `test_bug_non_utf8_console_crashes_status`
- What happens: file/state I/O uses UTF-8, but messages are printed with plain `print()` (e.g., `cmd_status`
  agents.py:273-285, `cmd_check`, `cmd_conflicts`, error messages). When stdout is redirected or uses a legacy code
  page (`PYTHONIOENCODING=cp1252` simulates it), printing a reserved path `docs/文件.txt` raises `UnicodeEncodeError`
  and `status` exits 1 with a traceback instead of showing the task. Commands that have already changed state can
  crash on their final message in the same way.
- What should happen: printing must never abort a command; encode with replacement or reconfigure stdout/stderr to
  UTF-8/`errors="replace"` when the console encoding cannot represent a path.
- Likelihood: low-medium on Windows (redirected output, legacy code page, users with non-Latin names/paths).
- Damage: crash/wrong message; user sees traceback instead of task status/result.
- Lines: agents.py:277-282 (`cmd_status` prints), agents.py:247-259 (`check`), agents.py:268-269 (`conflicts`),
  agents.py:398 (`stopped` print); all `print` calls.
- Proposal: at startup reconfigure `sys.stdout`/`sys.stderr` with `errors="replace"` (or wrap prints), and/or use
  UTF-8 output; keep state/log files UTF-8.

### 16. `finish` on a deleted worktree folder crashes with a traceback

- Test: `test_bug_finish_deleted_worktree_folder_traceback`
- What happens: `cmd_finish` calls `lines("status", "--porcelain", cwd=wt)` (agents.py:305) even when the folder was
  deleted. `subprocess.run(..., cwd=missing)` raises `FileNotFoundError`/`NotADirectoryError` in Python, which is not
  caught by the `Stop` handler, so the user gets a traceback instead of a clean message. The branch and commits still
  exist, so a friendly error/possible branch-only recovery is feasible. (`drop` on a deleted folder already works and
  keeps the branch, see `test_ok_drop_deleted_folder_keeps_branch_commits`.)
- What should happen: check `wt.is_dir()` before running git with `cwd=wt`; raise `Stop("the worktree folder is gone;
  ...")` or offer finishing the branch without a worktree (tests cannot run without it).
- Likelihood: low (folder manually deleted).
- Damage: crash/wrong message (no data loss; branch stays).
- Line: agents.py:305 (`cwd=wt` before checking it exists); `git()` line 30 `cwd=` raises.
- Proposal: early `if not wt.is_dir(): raise Stop(...)` in `cmd_finish` (and any command that runs git in the task
  folder); maybe support `finish --from-branch` or instruct to use `drop`/branch after review.

## Attacked without finding a bug

These tests pass now and document behavior that held in the hunt:

- `test_ok_drop_refuses_open_changes_and_keeps_branch` — `drop` refuses an untracked non-ignored file, leaves the
  worktree intact; after removing it, `drop` removes the worktree, keeps `agent/omp/one` with its commit and frees the
  claim.
- `test_ok_drop_deleted_folder_keeps_branch_commits` — `drop` on a manually deleted folder exits 0; the branch and its
  commits still exist (`git show agent/omp/one:b.txt`).
- `test_ok_push_refused_leaves_main_and_task_then_retries` — a refused push (broken `origin.pushurl`) exits 1, leaves
  local and remote `main` untouched, keeps the task/worktree registered; removing the broken pushurl lets a later
  `finish` succeed.
- `test_ok_remote_unreachable_leaves_main_and_task` — an unreachable remote fails the fetch in `newest_main` before
  publishing; local main, remote and task are unchanged.
- `test_ok_remote_main_rewritten_diverged_is_refused` — a force-pushed unrelated remote `main` makes `finish` stop
  before touching local or remote main and keeps the task.
- `test_ok_open_change_after_test_stops_publish` — a test command creating `loose.txt` in the worktree is caught by the
  post-test status check; main stays unchanged.
- `test_ok_finish_after_push_before_local_main_moves_recovers` — the state after a kill between remote push and local
  forward (remote `main` at task tip, local `main` old, task registered) is recovered by rerunning `finish`; it cleans
  up and leaves both mains equal.
- `test_ok_autocrlf_binary_renames_spaces_accents_and_two_versions` — `core.autocrlf=true`, a binary file, a rename, a
  path with spaces and `café.txt`, and changes in two `versions/` folders: both version wrappers run (with
  `--proof`), main receives all files with binary content intact and the rename applied.
- `test_ok_long_path_finish_removes_worktree` — a committed path with total worktree path length >260 (created via
  index + `core.longpaths`) is tested/published and the worktree is removed cleanly.
- `test_ok_main_moved_on_remote_and_unicode_user_name` — `main` moving ahead on the remote before `finish` is joined,
  both files end in main, remote/local agree; the merge commit uses the configured Unicode user name (`José Silva`).
  (All tests run with that user name and a temp path containing spaces.)
- `test_ok_git_dir_env_is_filtered` — bogus `GIT_DIR`, `GIT_INDEX_FILE` and `GIT_WORK_TREE` in the environment are
  stripped by `git()` and do not break `finish`.
- `test_ok_conflicts_and_check_change_nothing` — `conflicts` (even on a conflict with another task) and `check` change
  no refs, working tree, index or state: main/branch tips and `git status --porcelain` are identical before and after.

Not re-tested here because `scripts/test_agents.py` already covers them: queue hand-off on reserved paths, all-or-nothing
claims, failed tests/open changes/conflicts leaving main alone, two parts of one file joining, main moving during tests
being re-joined and retested, and mod changes requiring `--proof`.
