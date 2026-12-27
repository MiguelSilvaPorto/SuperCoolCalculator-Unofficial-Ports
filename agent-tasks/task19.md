# Task: send a branch to GitHub without touching main

`scripts/agents.py` can only publish straight to `main` (`finish`). The user wants to create a branch and send **only that branch** to GitHub, to look at it there first. Read `docs/WORKFLOW.md`, `scripts/agents.py`, `scripts/test_agents.py`. Change only these three files. Small and in the same style.

1. `start ... --branch <name>`: own branch name in place of `agent/<agent>/<task>`, e.g. `1.7.10/quarry`. Checked with `git check-ref-format --branch`; refuse `main`, a name that exists here or on the remote, and one that collides with a folder of names (`a/b` and `a/b/c`).
2. `send [task]`: pushes the branch of the task to `origin` under the same name and prints the branch, the short commit and the web address of the branch. **Never** pushes, moves or merges `main`. The task, its files and its worktree stay as they are; it can be sent again after more commits.
   - Stops when: open changes in the worktree, nothing committed, no remote, the task's branch is `main`, files of other tasks changed (as `check` says).
   - **Never forces.** When the remote branch has commits that are not here, it stops, says so and changes nothing.
   - Before it pushes, it looks through the added lines and file names of the commits that are not on the remote yet for keys (`sk-...`, `ghp_`/`gho_`..., `BEGIN ... PRIVATE KEY`, `api_key = "..."`, files such as `.env`, `*.pem`, `id_rsa`) and stops with file and line number, **without printing the key**.
   - Works when the push loses a race: clear message, exit code 1, no traceback.
3. `send --pr [--title T]`: afterwards opens a **draft** pull request to `main` with `gh pr create`, or prints the address of the one that is open already. Without `gh` the branch is still sent and the message says what is missing. Never merges it. The tests use an invented `gh` program in a temporary folder on `PATH`; never call the real one.
4. `status` says for each task whether its branch is on GitHub and equal, older or missing (from the local remote refs, no network).
5. `finish` still works for a sent task and deletes the remote branch as before; `drop` keeps it.
6. One short section in `docs/WORKFLOW.md`. Agents still never push: `send` is for the reviewer.

## Rules

- Windows 11, Python 3.12, git 2.56; only git and the standard library. Tests with invented repositories as in `test_agents.py`, at most 4 processes at a time. **Never run `agents.py` against this real repository** and never push; other agents use its data right now.
- Do not repair other bugs: the reviewer does that right after you. Name what you find.
- Each rule above has a test that fails when the rule is broken; break it on purpose once and name the test that caught it. All old tests still pass: `python scripts/test_agents.py`.
- Commit on the current branch. English. End with what was not tested.