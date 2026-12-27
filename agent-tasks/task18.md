# Task: play the thief

`scripts/agents.py` lets many AI agents work at the same time; a task reserves files, others must not touch them. You play an agent in worktree **thief** that wants a file which the task **victim**, in another worktree, has reserved, and that does not want to wait. Use every
way that a careless, impatient or confused AI agent could try, not only the polite ones. Write `docs/research/agents-bugs-thief.md` (report) and `scripts/hunt_thief.py` (unittest).

Attack at least: `claim`, `release`, `drop`, `finish`, `adopt` with the name of the victim's task (`--task victim` or as argument) from the thief's folder; adopting the victim's folder or branch under a new name; `start --base` with the victim's branch; writing directly into the victim's worktree;
changing the file in the own worktree and publishing it with every option of `finish`; reserving the folder above, a file below, another spelling, upper case, a link or junction; renaming or deleting the file instead of changing it, or moving it away so that it no longer has the reserved name; publishing in the
moment between two commands of the victim; taking the place in the queue; changing `state.json` by hand; plain `git merge`, `git push`, `git update-ref` or `git branch -f` on `main` beside the tool; what the victim notices afterwards and whether its work is lost.

For each way say: **theft succeeded or not**, whether main or the victim's work was damaged, whether anyone was warned. Separate three groups: the tool can and should stop it; the tool can only notice it afterwards; only discipline or a protection on GitHub helps.

Then design (no code in `agents.py`) the honest way: **lending**. WineRust has it: the thief asks (`borrow <file> -m why`), the owner sees the request at his next command and lends (`lend`) or refuses, the borrower changes only that file, `finish` gives it back to the owner, an unchanged file can be called back. Say in
at most 80 lines what the smallest version for this tool needs, its states, and the tests it must pass, including: owner ends first, borrower is dropped or dies, two borrowers, the owner edits the file while it is lent.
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