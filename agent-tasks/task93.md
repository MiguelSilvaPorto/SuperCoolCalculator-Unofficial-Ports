# Task: finish the repairs of the vault's own file

Another agent worked on this in your worktree and was cut off when the computer went to sleep. Look at `git log`, `git show --stat HEAD` (its unfinished work is the last commit) and the code before you change anything; do not trust that a point is done until a test shows it.

Read the full task file `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/port/task86.md` with its rules: they hold for you. Go through its 12 points one by one, find the test of each, finish what is missing. No item may be lost, doubled or locked: the random test (games of placing, breaking, saving, crashing and loading) has to run with many seeds and pass.

Commit after every step that works. Take out the wording "Unfinished" by finishing the work, never by rewriting history. At the end run `./gradlew spotlessApply build` in `versions/1.7.10`; timing tests that fail while the computer is busy must pass when run alone, name them. Remove HANDOVER.md in your last commit if there is one. Report: each point with its test, what is open, the number of tests from the XML files. No push, no merge into other branches, no game or server.
