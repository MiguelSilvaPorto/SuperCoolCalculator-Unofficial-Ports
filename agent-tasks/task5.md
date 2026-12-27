# Task: document every command and setting of Super Cool Calculator 1.7.3 (reading and writing only)

The owner knows that the mod has commands that switch the need for energy off, raise energy use and change other things. Find and
explain ALL of them, so that the 1.7.10 port can offer what makes sense. No code in this task.

Material, read only, in `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc`:
- `fonte-1.7.3/de/scc/calculator/`: the mod decompiled to Java. Look for `Commands.literal`, `RegisterCommandsEvent`,
  `RegisterClientCommandsEvent`, `SccServerConfig`, `SccConfig`, `data/SccBalance` and what they call.
- `x/assets/scc/lang/en_us.json` (texts, for example `scc.cmd.*`) and `x/data` (balance files)
The mod is MIT licensed (XxRonaldxX), version 1.7.3. Nothing newer.

Write `docs/research/commands.md` in this worktree, in clear English:

1. **All commands** as a table: full syntax with arguments, allowed values and default; permission level; server or client command;
   what it changes exactly; for one player, one network or the whole server; kept after a restart or not, and in which file; an example.
   Follow the code of each one to the end: write what it really does, not what its name suggests.
2. **Energy**: a chapter of its own. Which commands and settings switch energy off, raise or lower it, with the exact formula and
   where it is applied. What happens to running jobs when it changes.
3. **All server settings** (name, type, default, range, effect), and which can be changed by command while the game runs.
4. **Dangerous ones**: what can delete or create items, break a world or cause lag, and what the mod does against it.
5. **For 1.7.10**: which commands make sense now (storage network, terminal, autocrafting), which later, which not; how to do them with
   `CommandBase`; tab completion; suggested names. A command must never create or delete items by accident.
6. **Not found or unclear.**

Every fact names its source as `File, method`. Mark guesses as GUESS. Do not invent. At the end compare your list with a search for every
`literal("...")` in the source, and write how many there are and that each one is covered.

## Rules

- Write only that one document in this worktree. No Gradle, no game, no git push, no merge, no other branches, no git settings.
  Other agents work on other branches at the same time.
- Commit on the current branch. Final answer: short summary, and what you could not find out.