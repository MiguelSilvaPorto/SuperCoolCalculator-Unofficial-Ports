# Game tests, agent tasks and study robot

This branch has no common history with `main` and is never merged. It keeps what is needed to go on with the work on another computer.

- `game-tests/`: small mods that play the port in a real client or on a full GT New Horizons server and check the result (lines with `[PROVA]`). Copy one into the sources of a clean checkout, run it, never commit it there.
- `scripts/`: clean build of one commit, starting a game test, starting a coding agent, backup to this repository.
- `agent-tasks/`: the task given to each coding agent, and the notes with rules for later tasks.
- `study-robot/`: the robot that opens and photographs the windows of the original SCC 1.7.3 on Minecraft 1.21.1.
- `data/`: the crafting recipes of GT New Horizons 2.9.3 that our autocrafting did not understand yet.

Not included: files, code and pictures of the original mod, the modpack, server data and keys. Paths of the home folder were replaced by `USER`.

## Safety copies of unfinished work

They are on GitHub but not in the list of branches. To get all of them on another computer:

```text
git fetch origin "refs/backup/*:refs/heads/*"
```
