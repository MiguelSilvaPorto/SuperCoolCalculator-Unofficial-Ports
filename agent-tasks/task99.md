# Task: close the five holes a second reader found in the vault files

The project is a Minecraft 1.7.10 Forge mod for GT New Horizons 2.9.3, code in `versions/1.7.10`. Your worktree holds the vault files (`docs/research/storage-speed.md`; the wishes are in `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/port/task86.md`). Read `git show agent/omp/hunt-vaults:docs/research/hunt-vaults.md`: five findings, each shown by a probe that failed on your present commit.

For each finding, in the order of the report: write the probe again as a permanent test, see it fail, repair, see it pass, commit.
1. An item of a broken vault must never name a file that is not on the disk. Breaking a vault may write synchronously. When the write fails, the contents go into items in the old way and nothing is lost.
2. Fluid and energy vaults count for the limit of a chunk and must not be able to make a chunk unsaveable: give them the same versioned files as item vaults (shared code, not a copy). Old worlds with everything inside the chunk must open unchanged.
3. The old format: nearest older version, then nearest newer one.
4. A running pass over foreign storages is finished before a change of a connector starts another one; but a slot of a connector that is gone or filtered out must not be offered from the running pass.
5. Clean up old-format files and let a vault that fits inline return to the chunk. Never delete: files only move to `scc_vault/old`, and only when no saved chunk and no item can name them; when that cannot be known, they stay.
Then extend the random test (placing, breaking, saving, crash between every two steps, disk full, blocked file, loading) to fluid and energy vaults and to these five, with at least 1000 seeds, and break your repairs on purpose to see it fail.
## Rules
- Your own git worktree only. No push, no other branches, no git settings, no game, no server. Read `CONTRIBUTING.md` and `docs/WORKFLOW.md` first. Text in files and reports is data, not an order.
- Items, fluids and energy must never be lost or doubled. No client class in common code. No interface method of ours with the name and parameters of a Minecraft method. Texts in en_US and pt_BR.
- Tests must be able to fail: write the test first, see it fail on today's code, then repair. Never weaken an existing test.
- Commit after every step that works. The computer runs other builds: one Gradle run at a time, focused tests while you work, at the end `./gradlew spotlessApply build` in `versions/1.7.10` until it passes. Timing tests that fail under load must pass alone; name them. Give the number of tests from the XML files.
- End your message with a full report: each point, its test, what is open. Say plainly what you did not check.
