# Task: explain the star system and the sky of Super Cool Calculator 1.7.3 (reading and writing only)

The owner loves the sky of the original mod (singularity, black hole, blue, yellow and dwarf stars) and how stars are
collected. Find out exactly how it works, so that it can be brought to Minecraft 1.7.10 and improved later. No code in this task.

Material, read only, in `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc`:
- `fonte-1.7.3/de/scc/calculator/`: the whole mod decompiled to Java. Start with `star/`, `client/star/`, `cosmos/`, `client/cosmos/`, then follow
  what they use. Comments and some local names are lost. If a method looks wrong, compare with `estrelas/javap/` (bytecode).
- `estrelas/assets/shaders/`: the two shaders; `estrelas/texturas/`: related textures; `estrelas/textos-en.txt`: the texts of the mod
- `x/data`: recipes and other data files
The mod is MIT licensed (XxRonaldxX), version 1.7.3, which this project may use with credit. Nothing newer.
Write `docs/research/star-system.md` in this worktree, in clear English:

1. **What the player does**, step by step: blocks, items, multiblocks (sizes), where stars come from, how one is collected,
   what decides which star, tiers, times, power, events (conjunctions, supernova, black hole, meteors) and what one gets.
2. **All star types** in a table: name, colours (hex), size, rarity or condition, output. Exact values from the code.
3. **How the sky is drawn**: hook in the render order, geometry, numbers of vertices, blending, what is a texture and what is
   calculated, animation formulas, seeds, how the black hole ring and bending are done, what the shaders do (line by line).
4. **How server and client agree** on the sky (seed, time, packets).
5. **How to do it in 1.7.10** (OpenGL 2.1, GLSL 1.20, Forge `IRenderHandler` / `RenderWorldLastEvent`), in small steps with
   the visible result of each step, first step as small as possible: a new sky with stars and one black hole. Name the risks,
   above all that GregTech: New Horizons ships Angelica (shader packs, own render path) and dimension skies of other mods.
6. **What can be reused** as it is (textures, constants, formulas), what must be new, and ideas to improve it.

Every fact names its source as `File, method`. Mark guesses as GUESS. If something is not in the material, say so. Do not invent.

## Rules

- Write only that one document (and `docs/research/` pictures if needed) in this worktree. No Gradle, no game, no git push, no merge,
  no other branches, no git settings. Other agents work on other branches at the same time.
- Commit on the current branch. Final answer: short summary, and what you could not find out.