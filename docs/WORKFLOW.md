# How the work gets into main

The code is written by several AI agents (OMP running DeepSeek) and checked by a separate reviewer.
`main` must always build.

## One agent, one task, one branch

1. Each task is small and lists the files it may change. Two tasks running at the same time never share a file.
2. Shared files (mod registration, network messages, language files) are changed first, in a task of their own.
3. Each agent works in its own git worktree, on a branch named `<minecraft version>/<task>`,
   for example `1.7.10/storage-network`.
4. Agents may run builds and tests inside their worktree. They do not push, merge, change `main` or touch
   anything outside it.

## Joining the work

Branches go in **one at a time**, even when ten agents finish together:

1. Update the branch with the current `main`.
2. The reviewer reads the diff and runs the checks below.
3. If they pass, the branch is merged through a pull request. If there is a conflict or a failure, it goes back to
   an agent with the real error output.
4. The next branch starts again from step 1, on top of the new `main`.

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

What was not tested is written in the pull request as "not tested".
