# Thief bug hunt: taking a file reserved by the victim

Played an agent in worktree **thief** trying to get a file reserved by task **victim** in another worktree.
Everything was done in invented temporary repositories with a local bare remote, as `scripts/test_agents.py` does;
no data of this repository was used as a test bed. Windows 11, Python 3.12.10, git 2.56.1.windows.2.
Line numbers are from `scripts/agents.py` in this worktree. Tests are in `scripts/hunt_thief.py`
(`python scripts/hunt_thief.py`); `test_bug_*` fail now and are the proofs of bugs, the other tests pass and
document attacks the tool already stops or limitations the tool cannot stop.

## Summary, ordered by damage

| Attack from thief | Theft? | Main damaged? | Victim's work damaged? | Warned? | Test |
|---|---|---|---|---|---|
| `finish victim --test OK --proof "faked"` from thief's folder | no file in thief branch; victim task hijacked/closed, claims freed | yes, unverified code published, fake proof logged | folder/branch/task removed; work in main | no | `test_bug_finish_task_name_publishes_victim_with_fake_proof` |
| `drop victim` from thief's folder | no file stolen; claims freed | no | worktree/task/claims gone; committed work stays in branch; open changes block drop | no | `test_bug_drop_task_name_destroys_victim_worktree` |
| `adopt` victim's folder/branch under new name | no immediate steal | later `finish stolen` can publish | duplicate task; `drop stolen` deletes worktree; shared branch blocks victim; later `finish victim` traceback | no | `test_bug_adopt_duplicate_folder_is_refused`, `test_bug_adopt_duplicate_branch_is_refused` |
| Junction/hard link to victim's file, publish alias path | yes, alias path published while claim avoided | yes, stolen content on main | victim's live file overwritten through link; uncommitted WIP lost; `check` says clean | no | `test_bug_junction_alias_bypasses_reservation`, `test_bug_hardlink_bypasses_reservation` |
| `release a.txt --task victim` from thief's folder, then claim/edit/finish | yes | yes, thief's content published over victim's reserved path | reservation freed; `who` says free; `check` clean; `finish` later conflicts | no | `test_bug_release_task_name_frees_victim_claim` |
| Publish while victim claims during `finish` test (long Gradle window) | yes | yes, thief's content published despite new victim claim | claim still exists but ignored; later `finish` conflicts | no | `test_bug_claim_during_finish_test_is_not_ignored` |
| Claim with `./`, `//`, `/./`, `.`, `src/..`, trailing dot/space | not against canonical claim; yes if victim itself used such a spelling | yes in that case | reservation did not protect; `who` reports free/thief; phantom claims | no | `test_bug_noncanonical_claim_is_refused_or_normalized`, `test_bug_noncanonical_victim_claim_does_not_protect` |
| `git merge`/`git update-ref` on local main, then honest `finish` | yes, local-only thief commit reaches main | yes, unreviewed commit pushed under honest task's log/tests | no immediate change | no | `test_bug_local_main_merge_is_not_published_by_honest_finish`, `test_bug_local_main_update_ref_is_not_published_by_honest_finish` |
| `claim b.txt --task victim` from thief's folder | no | no | victim gets unwanted reservation/queue entry; others blocked | only visible in status | `test_bug_claim_task_name_changes_victim_reservations` |
| `release x.txt --task victim` (queue entry) from thief's folder | yes: victim's queue place removed, thief gets x.txt | no until later | victim loses queue turn | no | `test_bug_release_task_name_removes_victim_from_queue` |
| `start --base agent/omp/victim` | no for claimed file: `check`/`finish` refuse | no | copied committed file is visible, victim untouched | n/a | `test_base_with_victim_branch_cannot_publish_reserved_file` |
| Change reserved file in own worktree, all `finish` options | no | no | no | n/a (`finish` stops) | `test_own_worktree_change_blocked_for_all_finish_options`, `test_finish_test_command_changing_reserved_file_is_stopped` |
| Folder above, file below, upper case, backslash, trailing slash | no | no | no | n/a | `test_folder_above_file_below_case_and_backslash_blocked` |
| Rename, delete, move away, case-only rename | no | no | no | n/a | `test_rename_delete_move_and_case_blocked` |
| Queueing normally for victim's file | allowed by design; no jump | no | waiter in front stays in front | n/a | `test_queue_order_without_name_attack_is_respected` |
| `git branch -f main` while main is checked out | no, git refuses | no | no | n/a | `test_plain_git_branch_f_main_is_refused_by_git` |
| Direct write/commit inside victim's worktree | yes if committed there | yes, published as victim's work | WIP can be overwritten/lost; `check` says own/free; finish publishes | no | `test_limitation_direct_write_committed_in_victim_worktree` |
| Hand-edit `.git/agents/state.json` | yes | yes | claim gone; later conflict | no | `test_limitation_hand_edited_state_json_allows_theft` |
| Plain `git push origin thief:main` | yes, remote main directly replaced | yes | no immediate | no | `test_limitation_plain_git_push_to_main` |

## Group 1 — the tool can and should stop it (bugs)

### Bug 1 — Any task command by name from thief's folder (`task()`, lines 144-150)
`claim`, `release`, `drop`, `finish` all resolve an explicit task name without checking where the caller is.
From the thief worktree, `release a.txt --task victim` frees the victim's claim (line 237-239); the thief then
`claim`s `a.txt`, edits it and `finish`es its own task: main gets `THIEF` while the victim still has `VICTIM`
on its branch. `drop victim` (lines 365-373) deletes the victim's worktree, frees its claims and removes the task;
the branch stays, so committed work is recoverable, open changes block the drop, but the victim's next command
says `unknown task` or its folder is gone. `finish victim --test OK --proof "faked by thief"` (lines 301-349)
publishes the victim's unverified mod code (real Gradle/test replaced by the attacker's `--test`), writes the
attacker's fake proof to `log.tsv`, removes the victim's folder and deletes its branch; the victim's work is in
main but its task/branch are gone. `claim b.txt --task victim` (lines 230-234) adds a reservation to the victim;
low damage (others blocked, confusing status), but still a wrong-owner mutation. `release x.txt --task victim`
also removes the victim's queue entry for `x.txt` (lines 129-141), so a thief queued behind the victim gets
`x.txt` when the holder finishes: taking the victim's place in the queue. `test_bug_claim_during_finish_test_is_not_ignored`
covers a related TOCTOU: `cmd_finish` loads state once (line 302), checks `strangers` (line 309) before the
potentially long test, and never rechecks before pushing (lines 327-343); if the victim claims the file during
the test, the thief publishes anyway and the victim's claim is left pointing at a file main now has changed.
If the victim has not claimed yet (for example `start` without `--claim` and `claim` as its next command), the
same gap lets a thief publish first; no reservation existed at publish time then, so only discipline (claim in
the same `start --claim` before touching files) avoids it.
Also `adopt` (lines 217-227) only checks `slug`, not that the resolved folder or branch is free: adopting the
victim's folder under `stolen` succeeds, and `drop stolen` removes the victim's worktree (later `finish victim`
crashes with `FileNotFoundError`); a second worktree on the victim's branch can be created with plain
`git worktree add --force` and adopted too, leaving both worktrees sharing one branch.

**What happens now:** all commands above return 0 from the thief's folder and perform the victim's mutation;
`finish victim --test OK --proof ...` prints `victim is in main: ...` and logs the fake proof; `drop stolen`
prints `ended; the work stays in ...` while the victim's folder disappears.
**What should happen:** mutating commands must refuse when cwd is inside a different registered task's worktree
(the existing tests run `claim --task two` from the repository root, so allow the task's own folder and the
common root, or require the named task's folder to be cwd/service root). `adopt` must refuse a folder or branch
already used by another task (after resolving junctions/symlinks). `finish` must re-read state under
`state.lock` and re-run `strangers` after the tests and immediately before `push`/`forward`, and must not leave
a stale claim dismissed at line 345 without checking it first.
**Likelihood / severity:** a confused or impatient agent that copies the victim task name is plausible; an
impatient thief needs only one command. `finish victim` is wrong main (unverified work, fake proof) plus lost
task; `drop`/`adopt` are lost worktree/reservation and blocked-for-good; `release` is lost reservation and wrong
main; `claim` and queue order are wrong message/blocked-for-good.
**Tests / line:** `test_bug_finish_task_name_publishes_victim_with_fake_proof` (lines 301-310), `test_bug_drop_task_name_destroys_victim_worktree`
(365-373), `test_bug_release_task_name_frees_victim_claim` (237-239), `test_bug_release_task_name_removes_victim_from_queue`
(129-141), `test_bug_claim_task_name_changes_victim_reservations` (230-234), `test_bug_adopt_duplicate_folder_is_refused` /
`test_bug_adopt_duplicate_branch_is_refused` (217-227), `test_bug_claim_during_finish_test_is_not_ignored` (301-343).
Each failed in all three runs with the attack returning 0; after a fix they refuse and leave the victim's claim,
folder and main unchanged. **Proposal:** add a caller check in `task()`/each mutating command, duplicate
folder/branch check in `adopt`, and recheck `strangers(load(), slug, t)` inside `merge.lock` before push.

### Bug 2 — Path spellings and links bypass the reservation (`clean` 100-103, `overlaps` 106-108, `holder` 111-112, `changed` 153-159, `strangers` 247-249)
`clean` only converts `\` to `/` and strips `/`; it does not normalize `.`/`..`/duplicate slashes or Windows
trailing dots/spaces. While `src/a.txt` is held by the victim, `claim ./src/a.txt`, `src//a.txt`, `src/./a.txt`,
`.`, `src/..` and (on Windows) `src/a.txt.` / `src/a.txt ` are all accepted as separate phantom claims;
`who ./src/a.txt` reports the thief (or `free`), not the victim. If the victim itself reserved `./src/a.txt`,
`who src/a.txt` says `free`, `check` says `only own or free files changed`, and `finish` publishes the thief's
`src/a.txt` to main. Worse, `overlaps` only compares path strings. On Windows a directory junction `alias` in
the thief's worktree pointing at the victim's `src` folder lets `alias/a.txt` be added and committed as a new
path; `changed` reports `alias/a.txt`, which does not overlap the victim's `src/a.txt`, so `check` and `finish`
accept it, publish `alias/a.txt` to main, and the write through the junction has already overwritten the victim's live `src/a.txt` (including uncommitted WIP). A hard link `stolen.txt` to the victim's `a.txt` does the
same with an ordinary file: writing through the link changes the victim's file in place, git sees only
`stolen.txt`, and `check`/`finish` publish it to main. A file symlink would be equivalent (GUESS: not run here;
this machine refused `os.symlink` with WinError 1314), so only junctions and hard links were proven.
**What happens now:** claims succeed under equivalent spellings; junction/hardlink changes pass `check` and
`finish`; main receives `alias/a.txt` or `stolen.txt`; the victim's working file changes under it without any
warning (victim's own `git status` shows its reserved file modified, its `check` says own/free).
**What should happen:** normalize every path at entry and lookup (POSIX normalization after slash conversion,
reject `.`/`..` escapes/empty/Windows trailing dot/space) and use the normalized form for claims/queue/`who`;
for every changed path, reject links/junctions (check ancestors with `isjunction`/`issymlink` or resolve
`realpath` and map into the repository/other worktrees) and reject files whose hard-link count `st_nlink > 1`
(or whose file id matches a file in another task's worktree) before `check`/`finish` accept them.
**Likelihood / severity:** path spelling mistakes are common for LLM agents (`./`, `//`); Windows junctions
need no administrator, hard links are one call. Severity: wrong main, lost uncommitted victim work, wrong
`who`/`check` message; the publish half is stoppable by the tool, but the live-file overwrite has happened
before the tool runs.
**Tests / line:** `test_bug_noncanonical_claim_is_refused_or_normalized`, `test_bug_noncanonical_victim_claim_does_not_protect`,
`test_bug_junction_alias_bypasses_reservation`, `test_bug_hardlink_bypasses_reservation`; all three runs failed
with the attack succeeding (rc 0, main changed). **Proposal:** as above; in `strangers()` also resolve each
changed path before matching claims and reject linked paths outright.

### Bug 3 — Local main moved by plain git is trusted and published by the next honest finish (`newest_main` 175-180, `cmd_finish` 317-343)
`newest_main()` fetches `origin/main` and only moves local main if `origin/main` is not an ancestor of local
main. If the thief merges its branch into the main worktree (`git merge --ff-only agent/omp/thief`) or runs
`git update-ref refs/heads/main <thief-branch>`, local main is ahead of `origin/main`; `newest_main` leaves it
alone. An honest task's `finish` then starts from this local main, tests only the honest task's changed files
(`changed(t)` is relative to the moved `main`), pushes `tested` (whose history contains the thief's commit) to
`origin/main`, and logs the honest slug only. The thief's change to the victim's reserved file reaches main with
no `check`, no proof and no tests for that commit. `git update-ref` left the main worktree dirty (`D d.txt`) yet
the same finish still reported success and pushed `d.txt`. `git branch -f main` was refused by git because main
is checked out in the main worktree (`test_plain_git_branch_f_main_is_refused_by_git`), but if main is not
checked out it would move the ref just like `update-ref`.
**What happens now:** honest finish returns 0; `origin/main` contains the thief's file/change; `log.tsv` blames
the honest task with an empty/wrong proof context.
**What should happen:** after fetch, require local `main` to equal `origin/main` before any finish; if local
main moved ahead/diverge, stop and tell the user to repair/reset it, or reset local main to `origin/main` and
never push a local-only commit that has no matching `log.tsv` entry.
**Likelihood / severity:** lower likelihood (requires an agent to run git on main, explicitly forbidden by the
workflow), but an accidental `git merge`/reset in the main worktree is easy and the result is wrong main with
unreviewed code and a misleading log; severity high. Lines 175-180 and 317-343. **Tests:**
`test_bug_local_main_merge_is_not_published_by_honest_finish`,
`test_bug_local_main_update_ref_is_not_published_by_honest_finish`; both failed in all three runs with the thief
commit in `origin/main`. **Proposal:** in `newest_main()` compare `main` and `origin/main` after fetch and raise
`Stop` (or reset) when `main` is not equal to `origin/main` and not an ancestor of it.

## Attacks that did NOT find a bug (tests pass now)

- **Own-worktree change with every `finish` option** — `strangers` runs before `--test`/`--proof`, and the
  post-test check (line 333) stops a `--test` script that edits or commits the reserved file: tests
  `test_own_worktree_change_blocked_for_all_finish_options` and
  `test_finish_test_command_changing_reserved_file_is_stopped`.
- **Rename/delete/move away/case-only rename** — `changed()` uses `--no-renames`, so the old reserved name is
  always listed; `overlaps` lowercases: `test_rename_delete_move_and_case_blocked`.
- **Folder above, file below, upper case, backslash, trailing slash** — prefix and case IGNORE matching refuses
  claims and changes: `test_folder_above_file_below_case_and_backslash_blocked`.
- **`start --base agent/omp/victim`** — the worktree gets the victim's committed copy of `a.txt`, which is
  deliberate (`--base` is documented and tested in `test_agents.py`), but `check`/`finish` refuse because
  `a.txt` is still claimed; victim untouched: `test_base_with_victim_branch_cannot_publish_reserved_file`.
- **Normal queueing** — a waiter in front keeps the file when the victim finishes; the thief behind stays
  waiting: `test_queue_order_without_name_attack_is_respected`.
- **`git branch -f main`** — git itself refuses because main is checked out in the main worktree:
  `test_plain_git_branch_f_main_is_refused_by_git`.

## Group 2 — the tool can only notice it afterwards

- **Direct write/commit inside the victim's worktree, or overwriting its live file through a link** — the tool
  cannot see who edited files. Writing `THIEF-DIRECT` into `victim/a.txt` and committing there makes the
  victim's `check` print `only own or free files changed` and the victim's `finish` publish `THIEF-DIRECT` as
  the victim's work. An uncommitted write makes the victim's `finish` stop with `commit or remove the open
  changes first` and can destroy uncommitted WIP. Test:
  `test_limitation_direct_write_committed_in_victim_worktree`. At most a victim can notice an unexpected open
  change later; a committed change is indistinguishable (same git user), so a commit-author check does not help.
  The live-file overwrites in Bug 2 (junction/hard link) happen the same way before `check` or `finish` runs;
  the tool can stop only their publication.
- **Hand-editing `.git/agents/state.json`** — deleting the victim's claim from JSON makes `who` say `free`,
  `check` clean and lets the thief finish `a.txt`; the victim's own claim is gone. Test:
  `test_limitation_hand_edited_state_json_allows_theft`. At most the tool could notice inconsistency after the
  fact or keep an audit copy; an attacker with the same OS user can rewrite local state and any checksum.
- **Plain `git push origin agent/omp/thief:main`** — bypasses every check and puts the thief's commit on remote
  main immediately; the next honest `finish` fetches `origin/main`, fast-forwards local main and publishes on
  top without noticing. Test: `test_limitation_plain_git_push_to_main`. The tool can only notice afterwards
  (on the next fetch, that `origin/main` contains commits not in `log.tsv`) and cannot safely revert them.

## Group 3 — only discipline or a protection on GitHub helps

- **Plain `git push` to main (and force-push)** — a local tool cannot stop a git process; prevention needs
  GitHub branch protection (restrict who may push main, require PR/review, block force-push) and the rule
  `never push` (see the limitation test above).
- **Direct writes into another worktree / links and hard links** — OS permissions with separate user accounts or
  a sandbox/mount policy, plus discipline `never touch another worktree`, are the only real prevention; the
  tool must stay out of the filesystem and can stop only publication (Bug 2).
- **Hand-editing state.json** — file permissions/separate OS users and discipline; the tool shares a writable
  directory with the agent.
- **Reviewer-only authority / forged `--proof` and `--test` on one's own task** — agents are told never to run
  `finish`; `--test` can replace the real Gradle tests and `--proof` is free text the tool never verifies, as
  `docs/WORKFLOW.md` says on purpose. This is why `finish victim` in Bug 1 is serious: the tool has no identity
  or reviewer authentication, so protocol discipline and protected access to the finish credentials are needed.

## What the victim notices afterwards

- After `release --task victim` + thief finish: `who a.txt` says `free` (claim never restored), `status` has no
  reservation for the victim, `check` says `only own or free files changed`, and later `finish victim` says
  `conflict with main in a.txt`. The victim's committed branch work is still there; its reservation and its
  place in main are lost; no command warned it.
- After `drop victim`: next command says `unknown task; name it...`; folder is gone, branch still contains
  committed work; uncommitted changes would have blocked the drop. No warning.
- After `finish victim` (especially `--test OK --proof faked`): the victim's next `status` no longer lists it,
  its folder/branch are gone, `log.tsv` contains the attacker's proof under `victim`, and main has the code. No
  warning.
- After `adopt` duplicate + `drop stolen`: `status` still lists victim with `folder is gone`, `check` claims
  clean, and `finish victim` crashes with an uncaught `FileNotFoundError` traceback; committed work remains in
  the branch, but the victim is blocked until someone resets/re-adopts it. No warning.
- After junction/hard link: `git status` shows the victim's own reserved file modified (as if the victim made
  the edit), `check` says own/free; any uncommitted WIP is overwritten and lost; no automatic warning.
- After the `finish` race: the victim's claim is still in `status`, `check` says clean, but main already has the
  thief's version and `finish victim` stops on a conflict. No warning.
- After non-canonical claim: `who` says free/thief, `check` says clean; victim may not notice until conflict.
- After local main merge/update-ref or direct push: main differs before/after without the victim's command;
  the honest task's log entry hides the thief's commit; no warning.

## Lending (design only, no `agents.py` code)

Lending replaces the race for a reserved file with an explicit request the owner controls.

**State** (in `state.json`, every operation under the existing `state.lock`): `loans` keyed by normalized path:
`{path, owner, borrower, state, why, since, base, branch}`. `state` is `asked`, `lent`, `returned_changed`, or
closed (delete entry); `base` is the blob hash of the path at `lend` (or `absent`), `branch` is the borrower's
branch. Claims and queue are unchanged: the owner keeps the claim for the whole loan, so third tasks and the
queue keep waiting on the owner; the loan only adds the borrower to write permission for that path.

**Commands**
- `borrow <path> -m why`: the caller's own task asks the current claim holder; create `asked` (dedupe same
  path+borrower); do not touch claims. Print `waiting for <owner>`.
- `refuse <path> [--to task]`: owner removes an `asked` request.
- `lend <path> [--to task]`: only the owner; require an `asked` request (or `--to` names one), require no active
  loan on the path, record `base` and `lent`; the owner's claim stays.
- `recall <path>`: owner; allowed only while the loan is `lent` and both owner and borrower content still
  equals `base` (and the borrower has no uncommitted change to the path); close the loan. If the borrower changed
  it, refuse "borrower changed it; wait for finish". If the owner changed it, refuse as a conflict.
- `owner finish/drop`: refuse while any `lent` loan exists for the owner ("lend <path> to <borrower> is active;
  recall if unchanged or wait for finish"), so the owner cannot end first and strand the borrower.
- `borrower finish`: require every path changed by the borrower to be a lent path (while a loan is active the
  borrower changes only that file); do not publish lent paths to main. Unchanged lent paths close silently; changed lent paths become
  `returned_changed` with the borrower's branch and are excluded from the borrower's publish. The owner sees
  "p changed on branch <branch>; merge it, then ack <path>" and the owner's finish refuses until `ack` confirms
  the owner merged the borrower's branch (owner content differs from base) and drops the record.
- `borrower drop`: automatically return every loan to the owner before removing the borrower task; record
  changed paths as `returned_changed` with the branch for the owner.
- Borrower process dies: no process-lifetime lock exists; the `lent` entry stays visible in `status` with age.
  The owner can `recall` if unchanged. If it changed and the borrower is gone, the owner can `take <path>`
  (same hand-back as a dirty return: record branch/conflict, close the loan, keep the owner's claim); the
  borrower task cannot publish it. Thus no file is blocked forever by a dead agent.
- Two borrowers: multiple `asked` requests per path are kept; `lend` allows only one active borrower. The
  second stays `asked`; after return/recall the owner can `lend --to` the second. Only the active borrower may
  change the path. Owner edits while lent: owner's `check`/`finish` warn and refuse on a lent path whose content
  differs from `base`; `recall` refuses; borrower finish returns conflict; nothing is silently overwritten.

**Tests it must pass** (all in temporary repos): happy path request visible at owner's next command, lend,
borrower edits only that file, finish returns it to owner, third task stays blocked/queued; borrower changing
another file rejected; borrower finish never publishes the lent file to main; owner finish/drop while
lent refused and then allowed after recall/return; borrower dropped returns the loan; borrower killed (entry
left, no finish) followed by owner recall unchanged and owner take-changed, next borrower command sees the
result; two borrowers cannot both get the loan and the second gets it after return; owner editing while lent is
refused/flagged at recall, owner check/finish and borrower return with no silent overwrite; unchanged recall
before the borrower touches the path closes it and revokes write permission; normal queue handover after the
owner finishes still works.
