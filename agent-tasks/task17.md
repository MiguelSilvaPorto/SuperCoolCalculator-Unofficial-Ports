# Task: hunt bugs in finish, drop and the git handling on Windows

`scripts/agents.py` publishes the work of many AI agents to `main`, one at a time. Attack **`finish`, `drop`, `adopt`, `conflicts`, `newest_main`, `forward`, `remove`**. Write `docs/research/agents-bugs-finish.md` (report) and `scripts/hunt_finish.py` (unittest).

Ideas, not a limit: killed at every step of `finish` (while joining, testing, after the push but before the local `main` moves, before the state is saved) and what the next command makes of it; push refused, remote unreachable, remote `main` rewritten or behind,
local `main` ahead with commits that were never pushed (are they published silently?); the main checkout has open changes in the same files, is on another branch, or detached; open changes that appear in the worktree after the test; a test that hangs for ever, starts child
processes or prints 100 MB; a second agent that reserves or changes a file while the first is being tested; `drop` or a deleted folder when commits or files exist nowhere else; **any way to lose uncommitted or ignored files** through `worktree remove --force` or `branch -D`;
a folder that cannot be removed because a program has a file open, or because paths are longer than 260 characters, and whether the branch and the task data still fit afterwards; branch names with a slash that collide; tags with the name of a branch; renames, binary files, line endings (`core.autocrlf`), files that
differ only in case, submodules, hooks of the repository that fail; paths with spaces and accents; changes in several `versions/` folders; build files outside `versions/` that affect every version but trigger no test; code changes that are taken for text; `--test` that hides that nothing was tested; user names, `GIT_*` variables, a console that is not
UTF-8.
## Rules

- Read `docs/WORKFLOW.md`, `scripts/agents.py` and `scripts/test_agents.py` first. Windows 11, Python 3.12, git 2.56.
- **Change no existing file.** Write only the two files named above. You hunt and prove, the reviewer repairs.
- Work only with invented repositories in a temporary folder, as `test_agents.py` does. **Never run `agents.py` against this real repository**: other agents
  work with its data right now. Never push, never use the network, end every process you start, at most 4 processes at the same time.
- A bug counts only with a test that **fails now** for exactly that reason and would pass after a repair. Run it three times. State what happens, what should
  happen, how likely it is in real use, how bad it is (lost work, wrong main, blocked for good, wrong message), the line in `agents.py` and a short proposal.
- Also list what you attacked **without** finding a bug, with the test that shows it. No guesses as facts; mark them GUESS. Do not count style, missing features
  or things the documents say on purpose.
- Order the report by damage. A short true list is worth more than a long one.
- Commit both files on the current branch. English.