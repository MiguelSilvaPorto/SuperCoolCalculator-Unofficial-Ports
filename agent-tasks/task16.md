# Task: hunt bugs in the file reservations and the queue

`scripts/agents.py` lets many AI agents work at the same time. Attack its **reservations, queue and state file**. Write `docs/research/agents-bugs-reservations.md` (report) and `scripts/hunt_reservations.py` (unittest).

Ideas, not a limit: two processes that claim the same file, a folder and a file in it, or crossed pairs at the same moment; a process killed (`TerminateProcess`) while it holds the lock or between writing the temporary file and `os.replace`; `os.replace`
refused because another process or a virus scanner has `state.json` open; readers (`status`, `who`, `check`) that read while it is written, since they take no lock; damaged or empty `state.json`; queue order, a waiting task that is dropped, a file waited for
twice, folder and file waiting for each other, starvation, a circle of two tasks that wait for each other; `release` of a folder's inner file; names that differ only in case, `./a`, `a//b`, `a/../b`, trailing dot or space, accents composed and decomposed, short 8.3 names, `/`
as path; a worktree folder deleted by hand; `start` that fails half way (branch exists already, `git worktree add` fails, killed) and what stays reserved; `start` holding the state lock while git works, with 20 starts at once and the 60 second limit; tasks with the same
folder; the command started inside a subfolder or inside another worktree; reserved files that are renamed or deleted; changed files that are not reserved by anyone, changed by two tasks.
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