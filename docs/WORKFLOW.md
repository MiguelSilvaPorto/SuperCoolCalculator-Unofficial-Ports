# How the work gets into main

The code is written by several AI agents (OMP running DeepSeek) and checked by a separate reviewer.
`main` must always build.

## One agent, one task, one worktree

`scripts/agents.py` coordinates the agents (git and Python only, `python scripts/agents.py --help`). The idea comes from the
`scripts/agents` of WineRust. Its data lies in `.git/agents` and is shared by all worktrees of this computer.

1. `status` shows what is going on. A task that exists already is not started twice.
2. `start <agent> <task> -m "what" --claim <files>` makes a worktree from the newest `main`, on a branch `agent/<agent>/<task>`,
   and reserves the files. Reserve single files, not whole folders. If one is taken, nothing is reserved; with `--queue` the task
   waits for it and gets it when the other task ends. `--base <branch>` starts on top of work that is not in `main` yet.
3. `claim`, `release` and `who` change and show reservations. Never edit a file that another task has reserved.
4. `check` shows changed files that belong to another task. `conflicts` tries the join with `main` and with every other task and
   changes nothing. Run both before a big step and at the end.
5. Agents may build and test inside their worktree. They never push, never touch `main` or another worktree, and never run
   `finish`; the reviewer does.

Keep tasks small and close them early: an open worktree holds files that others need. A repair that is not part of the task becomes
a task of its own.

## Joining the work

The reviewer reads the diff, runs the checks below and then runs `finish <task> --proof "what was tried in the game"`. One at a time:

1. it joins the newest `main` into the branch; a conflict stops it and `main` stays as it was;
2. it builds and tests each Minecraft version that changed, or its own tests when `scripts/` changed; texts need no test;
3. if `main` moved meanwhile, it starts again;
4. it moves `main` forward, on GitHub first, without ever forcing;
5. it frees the files, hands them to the next task in the queue and removes the worktree and the branch;
6. it does the same for every other task whose commits came to `main` with this one. `tidy` does only this step. A folder with
   open changes, or of a task that has no commit yet, stays.

`drop <task>` ends a task without publishing; its branch stays.

What the tool refuses, because it has gone wrong before:

- a command for one task from the worktree of another, and reservations under a second name (`./a`, a link, `A.TXT`);
- a wait that would never end because two tasks wait for each other;
- `main` with commits that never went through `finish`, and open changes in the main folder that stand in the way;
- a file that another task reserved while the tests were running;
- losing ignored files in the worktree: it names them, `--discard-ignored` lets them go. Build and game folders do not count;
- a test that takes longer than 45 minutes (`--minutes`). It prints how many tests ran; zero is not a proof.

If `finish` stops after it has published, for example because a program still uses the folder, run it again.

It cannot see an agent that uses git beside it, writes into the folder of another task or edits `.git/agents` by hand.

## A separate branch instead of main

`main` is the normal way. Only when the user asks for it, the reviewer runs `send [task]`: it pushes the branch of the task to GitHub
under its own name and nothing else, opens no pull request and never forces. It stops at open changes, files of other tasks, possible keys in the
new commits and commits on GitHub that are not here. The task goes on; `finish` later removes the branch, `drop` leaves it.
`start ... --branch <name>` chooses the name, for example `1.7.10/quarry`.

The tool does not see whether the code is good, and `--proof` only records what the reviewer wrote. The rules below still count.

## An agent saying "it works" is not proof

Agents have reported success on checks that never tested anything. So:

- **The reviewer runs everything again** from a clean checkout of the commit. The agent's summary is not evidence.
- **A test must be able to fail.** Break the code it covers on purpose: if the test still passes, the test is
  rejected.
- **Count the tests.** "BUILD SUCCESSFUL" with zero tests, skipped tests or `NO-SOURCE` means not tested.
- **Look for shortcuts in the diff:** removed or weakened tests, swallowed exceptions, fixed return values, empty
  methods, checks turned off in the build.
- **The author of the code does not approve it.** Expected results are written in the task before the code exists.
- **Building is not working.** A feature is done only after it was seen working in the game and on a dedicated
  server, with item counts before and after: nothing lost, nothing duplicated.

What was not tested is written in the proof of `finish` as "not tested".
