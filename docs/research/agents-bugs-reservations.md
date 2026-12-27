# Bug hunt: reservations, queue and state.json of `scripts/agents.py`

Scope: the reservations (`claims`), the waiting queue and `.git/agents/state.json` in `scripts/agents.py`
(branch `agent/omp/hunt-reservations`, starting at commit `f847aad`).
Environment during the hunt: Windows 11, Python 3.12, git 2.56.1 (Git for Windows).
Every test in `scripts/hunt_reservations.py` creates its own invented repository in a temporary directory; no test
runs `agents.py` against this repository. Network and real remotes were not used.

How to read the tests: tests named `test_bug_*` fail on the current code for the reason described here and are expected
to pass after the repair. The other tests pass now and record attacks that found no bug. Each bug test was run three times;
see the last section for the observed results.

## Findings, ordered by damage

### 1. State write crashes while `state.json` is being read; `finish` aborts after main already moved

- **Test:** `test_bug_finish_state_write_fails_when_state_json_is_open`
- **What happens:** The state save (`scripts/agents.py:88-96`) writes `state.tmp` and calls
  `os.replace(temp, path)` at line 96. On Windows `os.replace` fails with `PermissionError: [WinError 5] Access is
  denied` if another process has `state.json` open without delete sharing. Python's ordinary `open()`/`Path.read_text`
  does that, so `load()` at lines 83-85 (called without a lock by `status` at line 273, `who` at line 243, `check` at
  line 252) and a virus scanner can cause this. `state()` does not catch `PermissionError`, and `main()` only catches
  `Stop`, so the command dies with a traceback.
  In the test a reader holds `state.json` open while `finish one` runs. `finish` has already merged, tested and moved
  `main`/pushed `a.txt` (`scripts/agents.py:341-343`), then the state cleanup at lines 344-346 fails at
  `os.replace`. Observed: exit code 1 with `Traceback ... PermissionError`, `a.txt` is already changed in `main`, but
  `who a.txt` still says `one`, `status` still shows task `one`, the worktree stays and no `log.tsv` entry is written.
  By the same code path, `claim` loses its state update and `start` reaches `os.replace` after `git worktree add`,
  leaving an unregistered worktree and no saved claims (inferred from the code; the committed test exercises `finish`).
- **What should happen:** State saving must tolerate a transiently open `state.json` (retry `os.replace` with a short
  bounded backoff, or read with delete-sharing/use a lock, and report a clean `Stop` if it still cannot save). A state
  update must not be lost, and `finish` must not report failure after `main` moved while leaving stale task/claims.
- **How likely (judgment, GUESS):** Low per single write, but `status`/`who`/`check` run often in a busy multi-agent
  repo and antivirus scans open files at random; a long `finish` is especially visible.
- **Damage:** High: crash after a successful publish, stale reservation/task blocks files, queue not handed on, worktree
  and log left behind; other commands can lose their state update.
- **Lines:** `load` 83-85, `state` 88-96, readers `cmd_who` 243, `cmd_check` 252-255, `cmd_status` 273-274,
  `cmd_finish` 302 and cleanup 344-346.
- **Proposal:** Wrap `os.replace(temp, path)` in a retry loop on `PermissionError`/`OSError` (e.g. several seconds), then
  raise `Stop("could not save state: ...")` if still refused. Keep the temp file write atomic and make `finish` cleanup
  idempotent/retryable.

### 2. `finish` publishes a file after another task reserved it during the tests

- **Test:** `test_bug_finish_ignores_reservation_taken_during_tests`
- **What happens:** `cmd_finish` calls `data = load()` once at line 302 and checks `strangers(data, slug, t)` at line
  309, before holding `merge.lock` and running tests at lines 317-337. It never reloads state before publishing
  (`push`/`forward` at 341-343) or before freeing at 344. The test commits a change to unreserved `a.txt` in task
  `one`, then starts task `two` and uses `finish one --test <script>`; the script runs
  `agents.py claim a.txt --task two` while the test runs. That claim succeeds, then `finish one` exits 0 and publishes
  `a.txt` to `main`; `who a.txt` afterwards says `two`. The reservation of `two` did not stop the publish.
- **What should happen:** Before publishing (or accepting a claim for a changed file), re-check changed files against
  current reservations under the state lock; if a new reservation overlaps the task's changed files, stop with `main`
  unchanged and the task still open. The test accepts either repair (refusing the late claim makes the test exit
  non-zero, or refusing finish stops publication); it requires that `finish` not return 0 with new `main` while `two`
  holds the reservation.
- **How likely (judgment, GUESS):** Medium: `finish` tests can take minutes; another task can start/claim a file that
  was free when the first task changed it. It needs an unreserved file changed by task A and claimed by B during A's
  test run.
- **Damage:** High: wrong `main` contains changes to a file another task now owns; reservation contract broken, later
  conflict/lost work.
- **Lines:** `cmd_finish` 302, 309, 317-343, 344.
- **Proposal:** Load/verify state and `strangers` again under `state.lock` immediately before `push`/`forward`; do not
  hold state lock during tests. Optionally let `claim` warn/refuse paths already changed by another task.

### 3. Dot segments, repeated slashes and root spellings bypass reservations

- **Test:** `test_bug_path_aliases_bypass_reservation`
- **What happens:** `clean()` (`scripts/agents.py:99-103`) only converts `\` to `/`, strips `/` from the ends and rejects
  `..` prefixes, `/../` and `:`. It leaves `./`, `//` and `/./` in place and accepts `.` and `a/..` as paths. `overlaps()`
  (`106-108`) only lowercases and compares string prefixes. In the test task `one` holds `a.txt` and `sub/file.txt`;
  task `two` successfully claims `./a.txt`, `sub//file.txt`, `sub/./file.txt`, `a/..` and `.` (exit 0 for each), though
  the first three name the same files on Windows/POSIX and the last two name the repository root (root claims overlap
  nothing). `who` reports the alias reservation instead of the real holder.
- **What should happen:** Canonicalize each path before storing/using it: collapse `.` and duplicate separators, reject
  the repository root spellings (`.`, `a/..`) just as `/` is rejected, and use the canonical key in
  `reserve`/`free`/`holder`/`who`. Test expects every alias to be refused while the real file is held.
- **How likely (judgment, GUESS):** Medium for `./` and `//` (paths copied from shells/build output); low for root
  spellings.
- **Damage:** Medium/high: a reservation bypass lets two tasks edit one file; `who` can report `free` wrongly.
- **Lines:** `clean` 99-103, `overlaps` 106-108, `holder` 111-112, `reserve` 115-126, `free` 129-141.
- **Proposal:** Use `posixpath.normpath` (after converting `/`) plus explicit rejection of `.`/empty/`..` escapes,
  and use the normalized path as the claim/queue key.

### 4. Windows trailing dot and trailing space are different reservation names for one file

- **Test:** `test_bug_windows_trailing_dot_and_space_bypass_reservation`
- **What happens:** Windows drops trailing dots and spaces from path components (the test verifies `os.path.samefile`
  for `a.txt.` and `a.txt ` against `a.txt`). `clean()` keeps them, and `overlaps()` compares literal strings. Task
  `one` holds `a.txt`; task `two` claims `a.txt.` and `a.txt ` successfully (exit 0), so two tasks can write the same
  file.
- **What should happen:** Normalize/reject trailing dots and spaces the way Windows does, so those spellings cannot be
  claimed as distinct paths.
- **How likely (judgment, GUESS):** Low to medium: trailing spaces arrive easily from copy/paste; trailing dots from
  old Windows tools. Agents normally use clean paths, so the chance is lower.
- **Damage:** Medium: reservation bypass on Windows; two tasks write one file.
- **Lines:** `clean` 99-103, `overlaps` 106-108.
- **Proposal:** Strip trailing dots/spaces per path component (or reject such component names) in `clean`.

### 5. Failed `start` can leave an unregistered worktree and branch that blocks retrying

- **Test:** `test_bug_start_failure_after_git_created_worktree_leaves_nothing`
- **What happens:** `cmd_start` calls `git("worktree", "add", ...)` at line 202 inside `with state()`. That `git` call
  can fail after creating the worktree and branch (the test uses a failing `post-checkout` hook; `git worktree add`
  returns 1 but `.worktrees/one`, branch `agent/omp/one` and the worktree registration exist). The only cleanup is for
  a failing `--base` merge at lines 203-209; there is no cleanup when `worktree add` itself fails. Because the exception
  exits `state()` before its write, no task/claim is saved, but the folder/branch stay. Observed: `start` exits 1 with
  `stopped: git worktree add -q:`, yet `status` says `no task`, `.worktrees/one` exists, and retry says
  `stopped: one exists already`.
- **What should happen:** If worktree creation fails after creating anything, remove the worktree and branch (with
  `--force`/`-D`, ignoring harmless missing pieces) before raising, so no orphan blocks the slug. The test asserts no
  folder, no branch, no worktree registration, no claim and no task remain.
- **How likely (judgment, GUESS):** Low/medium: hooks, filters, checkout errors, locked files or a crash/state-save
  failure between `worktree add` and the state save can trigger it.
- **Damage:** Medium: the slug is blocked with a misleading `exists already`; user must clean git worktree/branch by
  hand; no work lost (fresh task).
- **Lines:** `cmd_start` 198-211 (worktree add line 202, cleanup only 203-209).
- **Proposal:** Put `worktree add` in try/except `Stop` and clean up `git worktree remove --force` / `git branch -D`
  (check=False) before re-raising; do the same if saving state fails after creation.

### 6. `release` with a different case does nothing and keeps queue waiters blocked

- **Test:** `test_bug_release_is_case_sensitive_and_keeps_waiter_blocked`
- **What happens:** Claims and queue keys keep the case typed by the user; `reserve`/`holder` match with `overlaps()`
  which lowercases, but `free()` filters claims and queue entries with exact string membership (`p in paths` at line 131
  and `q[1] not in paths` at line 133). Task `one` claims `A.txt`; task `two` queues `a.txt`. `release a.txt --task one`
  exits 0 but does not remove the claim `A.txt` and does not promote `two`; `who A.txt` still reports `one`.
- **What should happen:** `release` must match claims and queued paths case-insensitively (as Windows does), free them
  and hand the path to the queue waiter. Test expects `two` to hold `A.txt` after `release a.txt`.
- **How likely (judgment, GUESS):** Medium on Windows: one task writes `src/Main.java`, another types `src/main.java`
  or `A.txt`/`a.txt`; case-only mismatch is easy with mixed-case filenames.
- **Damage:** Medium: reservation never freed, waiter blocked indefinitely, `who`/`status` disagree with command.
- **Lines:** `free` 129-133 (and `reserve` 115-126 stores case as typed); `clean` 99-103.
- **Proposal:** Store canonical (e.g. lowercased on Windows) keys or compare with `overlaps`/casefold in `free` for
  claims and queue entries.

### 7. A new claim jumps ahead of an earlier queued folder waiter and can starve it

- **Test:** `test_bug_new_claim_jumps_ahead_of_queued_folder`
- **What happens:** `reserve()` (`scripts/agents.py:115-126`) appends `[slug, path]` to `data["queue"]` when a path is
  taken, but never checks existing queue entries when granting a free path. Test: task `one` holds `sub/Main.java`,
  task `two` waits for `sub` (`--queue`), then task `three` asks for `sub/Helper.java --queue`. Because `Helper` does
  not overlap `one`'s current claim, `three` is granted immediately, ahead of `two`. When `one` releases
  `sub/Main.java`, `two` is still blocked by `three`'s child claim: `who sub` says `three` instead of `two` (and
  repeated newcomers can starve `two` forever). This contradicts WORKFLOW's "with `--queue` the task waits for it and
  gets it when the other task ends".
- **What should happen:** A queue waiter for a path/directory must have priority over later claims that overlap it:
  `reserve` should queue/refuse a later request overlapping an existing queued path, and only grant paths in queue
  order (as `free` already tries to do among queue entries). Test expects `two` to hold `sub` after `one` releases.
- **How likely (judgment, GUESS):** Medium: tasks often reserve a folder/subsystem (the existing tests do) while
  others claim files inside it.
- **Damage:** Medium: queued task loses its turn, can starve; reservation contract violated.
- **Lines:** `reserve` 115-126, `free` promotion 134-141.
- **Proposal:** In `reserve`, check requested paths against `data["queue"]` entries (overlaps) before claiming; if
  overlapping, append to queue (with `--queue`) or refuse. In `free`, keep the FIFO check.

### 8. Two tasks waiting for each other (including folder vs child) are accepted silently

- **Test:** `test_bug_mutual_wait_cycle_is_accepted`
- **What happens:** Task `one` holds `sub/Main.java`; task `two` holds `b.txt`; `one` queues for `b.txt`; then `two`
  queues for `sub` (`scripts/agents.py` reserve 115-126 uses `overlaps` so `sub` is waiting on `one`'s child). Both
  commands exit 0 and `status` shows `one waits for b.txt` and `two waits for sub` forever; neither can get its file
  until a human releases/drops one. No cycle check exists in `reserve`.
- **What should happen:** When a new `--queue` request would close a wait-for cycle (following holder tasks and queue
  dependencies, using `overlaps` for folder/file), refuse it with a clear `Stop` message and leave the queue unchanged.
  Test expects the second claim to exit non-zero and not appear as `two waits for sub` in `status`. (Pure file/file
  circles have the same root cause.)
- **How likely (judgment, GUESS):** Low/medium: agents may queue for each other's files; folder/child overlap makes
  the cycle less obvious.
- **Damage:** Medium: blocked for good until manual `release`/`drop`, wasting agents.
- **Lines:** `reserve` 115-126, `free` 134-141, `holder`/`overlaps` 106-112.
- **Proposal:** In `reserve` when queueing, build a small wait-for graph (new task -> holders of overlapping paths,
  then queued waiters) and `Stop` if it reaches the requesting task.

### 9. Releasing a path inside a held folder silently succeeds without releasing anything

- **Test:** `test_bug_release_of_folder_inner_path_silently_does_nothing`
- **What happens:** Task `one` claims folder `sub`; task `two` queues for `sub/file.txt`. `free()` at lines 129-133
  only deletes claims whose key exactly equals a released path (`p in paths`), not claims that overlap it. Running
  `release sub/file.txt --task one` exits 0 with no message, leaves claim `sub` in place, and leaves `two` waiting.
- **What should happen:** Either release the matching reservation (removing/splitting the overlapping claim) and hand
  the inner path to the waiter, or refuse with a clean `Stop` saying the path is not separately reserved. The test
  accepts a non-zero `stopped:` response or a zero exit only if `who sub/file.txt` then says `two`; it fails on the
  current silent no-op.
- **How likely (judgment, GUESS):** Low/medium: folder claims are used (existing tests claim `src`); trying to free one
  inner file is a natural action when another task asks for it.
- **Damage:** Medium-low: waiter stays blocked; user is told nothing failed.
- **Lines:** `free` 129-133.
- **Proposal:** Match released paths against claims with canonical `overlaps`, or document/validate that release must
  name an exact claim and fail clearly otherwise.

### 10. `start` holds `state.lock` while git runs, so one slow worktree add makes others fail after 60 s

- **Test:** `test_bug_slow_start_holds_state_lock_past_the_60s_limit`
- **What happens:** `cmd_start` enters `with state()` at line 198 and runs `git worktree add` at line 202 (and a
  possible `git merge` at line 204) before leaving the context. `state()` holds `locked("state.lock")` (`locked` default
  `wait=60`, lines 49-81). With a `post-checkout` hook sleeping 3 s, a second `start` waits on the lock; the test scales
  `time.monotonic` 100x to reach the 60 s limit in ~0.6 real seconds. Observed: second `start` exits 1 with
  `stopped: another command holds state.lock; try again later` after ~1.3 s, while the first start is still inside its
  hook. The same lock blocks `claim`, `release`, `drop`, `adopt` and `finish` cleanup. With 20 starts at once or a
  slower repo/Gradle hook, later starts fail even though they only need a quick state update.
- **What should happen:** Do not hold the global state lock while git creates/merges a worktree. Reserve slug/claims
  under the lock, release it, run git, then reacquire to record the task (or use a per-slug lock); on failure clean up.
  Test expects the second start to exit 0 while the first hook is still sleeping.
- **How likely (judgment, GUESS):** Low/medium: local small worktree adds take ~1 s here; large repos, hooks, filters,
  antivirus or a `--base` merge can make one take much longer, and 20 simultaneous starts serialize.
- **Damage:** Medium-low: unrelated commands fail for a while (retry works), but a long hook/merge can make a whole
  batch of starts/claims appear broken; no data loss.
- **Lines:** `locked` 52-80 (wait 60 at line 53), `state` 88-96, `cmd_start` 198-211.
- **Proposal:** Keep the lock only for state read/modify/write; reserve slug/claims, release lock during git, reacquire
  and handle cleanup; or at least move `worktree add`/base merge outside `state.lock`.

### 11. Windows 8.3 short names bypass reservations

- **Test:** `test_bug_windows_short_83_name_bypasses_reservation`
- **What happens:** An existing tracked file `longfilename.txt` has an 8.3 alias (`LONGFI~1.TXT`, found with
  `GetShortPathNameW` and confirmed `os.path.samefile`). `clean`/`overlaps` treat it as a different string. Task `one`
  holds `longfilename.txt`; task `two` successfully claims `LONGFI~1.TXT` (exit 0), so both can write the same file.
- **What should happen:** Resolve existing paths to their long/final names (`GetLongPathNameW` or
  `GetFinalPathNameByHandleW`) before claiming/matching, or detect 8.3 equivalence. The test skips only if the volume
  disables 8.3 names; on this machine it fails now.
- **How likely (judgment, GUESS):** Very low: agents normally type real names; 8.3 names are uncommon, but some older
  tools print them.
- **Damage:** Medium: reservation bypass on Windows if used.
- **Lines:** `clean` 99-103, `overlaps` 106-108.
- **Proposal:** Canonicalize existing paths with Windows long/final path APIs (casefold after that); handle
  nonexistent paths lexically.

### 12. `adopt` lets two tasks share one worktree and branch

- **Test:** `test_bug_adopt_same_worktree_twice_is_allowed`
- **What happens:** `cmd_adopt` (`scripts/agents.py:217-227`) checks only that the slug is new; it never checks that
  another task already points at the same folder (or branch). The test creates one worktree `old` on branch
  `topic/old` and runs `adopt omp first ... old` and `adopt omp second ... old`; both exit 0 and `status` lists both
  tasks with `topic/old`. Commands inside `old` default to the first task (`task()` at 144-150), and dropping/finishing
  one removes the worktree/branch out from under the other.
- **What should happen:** Refuse adopting a folder/branch that already belongs to another task, with a clear `Stop`.
  Test expects the second adopt to exit non-zero and `second` not to appear in `status`.
- **How likely (judgment, GUESS):** Low/medium: copy-pasting an adopt command for the same worktree is plausible.
- **Damage:** Medium-low: two task records share one worktree; one task's finish/drop deletes the other's working
  directory/branch, losing uncommitted state and confusing reservations.
- **Lines:** `cmd_adopt` 217-227, `task` 144-150, `remove` 353-362.
- **Proposal:** Under state lock, compare resolved folder and branch against existing tasks before adding; reject dupes.

### 13. `finish` on a hand-deleted worktree folder crashes with a traceback

- **Test:** `test_bug_finish_on_hand_deleted_worktree_crashes`
- **What happens:** After the worktree folder is removed by hand, `status` tolerates it (`folder is gone,` at line 277),
  but `cmd_finish` immediately runs `lines("status", "--porcelain", cwd=wt)` at line 305 with a nonexistent cwd, raising
  `FileNotFoundError` (traceback, exit 1); task/claims remain. `drop` handles the missing folder, but `finish` cannot
  give a useful error.
- **What should happen:** Check `Path(t["folder"]).is_dir()` before running git in it and raise a clear `Stop` (e.g.
  "worktree folder is gone; use drop") instead of an uncaught traceback; or support finishing from the branch when the
  folder is gone if that is intended. Test expects non-zero exit without `Traceback`.
- **How likely (judgment, GUESS):** Low: manual deletion/cleanup happens, but not common.
- **Damage:** Low: wrong message/crash; committed branch work remains safe, but the reviewer gets a traceback.
- **Lines:** `cmd_finish` 301-306 (also `status` 277).
- **Proposal:** Guard missing folder in `cmd_finish` (and consider `changed`/`status` messaging) and raise `Stop`.

### 14. Empty or damaged `state.json` crashes every command with `JSONDecodeError`

- **Test:** `test_bug_empty_or_damaged_state_json_crashes_with_traceback`
- **What happens:** `load()` (`scripts/agents.py:83-85`) calls `json.loads(path.read_text())` without catching JSON or
  file errors. With an empty `state.json` or `{broken`, `status`/`who` exit 1 with a Python traceback and
  `JSONDecodeError`, not a `stopped:` message; no command can run.
- **What should happen:** Detect an unreadable/empty/corrupt state file and raise a clear `Stop` explaining it is
  damaged (do not silently overwrite it with an empty state, which would lose reservations), exit 1 without traceback.
  Test expects non-zero exit and no `Traceback` for both cases.
- **How likely (judgment, GUESS):** Low: atomic replace prevents usual corruption, but manual edits, disk issues or
  external cleanup can leave it empty/corrupt.
- **Damage:** Low: no data loss caused by agents, but every command crashes with the wrong message until repaired.
- **Lines:** `load` 83-85; `state` 88-96.
- **Proposal:** Wrap `read_text`/`json.loads` in try/except `(OSError, ValueError)` and raise
  `Stop("state file ... is damaged; restore .git/agents/state.json")`.

## Attacked without finding a bug (passing tests)

These tests pass on the current code and document what was checked:

- `test_slash_and_parent_paths_are_refused` - `/`, `../x`, `C:/x`, `a/../../x` and `a/../b` are refused with
  `stopped: not a path inside the repository`.
- `test_unicode_composed_and_decomposed_are_distinct_on_ntfs` - NFC and NFD `café.txt` are two distinct files on NTFS
  (not `os.path.samefile`); the tool keeps them distinct and `who` reports free for the other, matching Windows.
- `test_parallel_same_file_claim_and_crossed_pairs` - two processes claiming `a.txt` at the same time leave exactly
  one winner and one `stopped: nothing reserved` (state lock works); crossed all-or-nothing claims (`a b` vs `b a`)
  leave one task with both files and no partial claim.
- `test_killed_lock_holder_and_leftover_tmp_are_harmless` - a helper process killed with `TerminateProcess` while
  holding `state.lock` releases the OS lock (next `start` succeeds); a leftover `state.tmp` is overwritten and the
  resulting `state.json` is valid.
- `test_branch_exists_failure_leaves_nothing_reserved` - after `drop` keeps the branch, retrying `start` with the same
  slug fails on the existing branch but leaves no worktree, no task and a free file (no reservation leak).
- `test_base_merge_failure_cleans_up_worktree_and_claims` - when `--base` has a merge conflict, `start` removes the new
  worktree and branch, saves nothing, task absent and claims free.
- `test_queue_fifo_dropped_waiter_and_file_waited_twice` - a file waited on by two tasks is handed to the first in
  order; dropping a waiting task removes its queue entry; the next waiter gets the file when the holder releases.
- `test_commands_from_subfolder_and_other_worktree_use_common_state` - running `claim` inside a subfolder of a task
  worktree resolves that task and the shared state; running `start` inside another worktree creates the worktree in
  the main repository root and records both tasks.
- Existing `scripts/test_agents.py` also covers case-only overlap (`src` vs `SRC/Main.java`), all-or-nothing claims,
  concurrent starts/finishes, two parts of one file, and ordinary queue handoff; those passed before this hunt and were
  not changed.

## Test runs

All runs below were against the unmodified `scripts/agents.py` on Windows 11, Python 3.12, git 2.56.1:

- `python scripts/hunt_reservations.py -v` while the file had 21 tests (before the last start-failure test was added):
  `Ran 21 tests in 104.492s`, `FAILED (failures=13)`. All 13 failures were the bug tests below; all 8 non-bug tests
  reported `ok`.
- `python scripts/hunt_reservations.py -k test_bug` was run three times in separate processes after the last test was
  added:
  - run 1: `Ran 14 tests in 47.629s`, `FAILED (failures=14)`
  - run 2: `Ran 14 tests in 55.444s`, `FAILED (failures=14)`
  - run 3: `Ran 14 tests in 47.674s`, `FAILED (failures=14)`
  Every failure was the assertion for the bug described above, not an error or hang.
- After adding the explicit "did the second start finish before the first start's git call?" assertion to
  `test_bug_slow_start_holds_state_lock_past_the_60s_limit`, that test alone was run three more times:
  `Ran 1 test in 7.257s` / `8.257s` / `7.474s`, `FAILED (failures=1)` each time, with observed messages
  `second start failed after 1.1s` / `1.5s` / `1.3s ... stopped: another command holds state.lock; try again later`.
- The 8 non-bug tests were run together again after the last edit: `Ran 8 tests in 43.126s`, `OK`.
