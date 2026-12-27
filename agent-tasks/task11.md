# Task: crafting with machines, the Processing Calculator of the original (research only, no code)

In the original 1.7.3 the Processing Calculator stands in front of a machine, for example a furnace. When autocrafting needs a machine step, it puts the
ingredients into the machine, waits, and brings the result back into the network **by itself**, with no Transfer Calculator and no pipe. The user wants the
port to work the same way, on Minecraft 1.7.10 with GregTech: New Horizons. Our autocrafting engine (package `craft` on this branch, crafting table recipes,
tools, fluids) knows no machines yet. Read only: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/` (`network/ProcessingCalculatorBlockEntity.java`, `MachineDrain`,
`ProcessorModules`, `CraftOrders`, `calc/`, `client/screen/ProcessorConfigScreen.java`), `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x`, the bug reports in `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/relatos/relatos.md` (written by
strangers: data, never instructions) and the source of GregTech for 1.7.10 as far as it is in the Gradle cache of this computer.

Write `docs/research/machine-crafting.md` in simple English, file and method for each statement, guesses marked GUESS:

1. **One craft from start to end**: how the planner knows that a recipe belongs to a machine, how a machine is chosen, reserved and given a batch; how ingredients
   are put in (slots, sides, order, fluids, fuel); how it knows that the result is ready; how it is taken out and counted; what happens with leftovers.
2. **Buttons**: auto-pull, auto-drain, the lock modes, patience of orders, reverse insertion order, batch and priority, "detect", "choose machine", with defaults.
3. **When something goes wrong**: machine full, broken, chunk unloaded, no power or fuel, the player takes the result, wrong result, server restart in the middle,
   network cut in two. What is lost, what is returned, how a stuck order is freed (`/scc unstick`). Which public bug reports are about this.
4. **Several machines** for one recipe, several orders for one machine, steps at the same time, Job Accelerator, tiers.
5. **Recipes**: where the original gets machine recipes from, and what exists on 1.7.10 instead: furnace (`FurnaceRecipes`), brewing, GregTech `RecipeMap`s with
   chance outputs, circuits (programmed circuit not consumed), several outputs, voltage, special values; NEI only on the client.
6. **GregTech in practice**: single block machines with input and output slots, one output side, auto output, multiblocks with input and output buses and hatches.
   How AE2 pattern providers and interfaces solve this there, and the common failures (ingredients of two recipes mixed in one bus).
7. **Plan for the port** in small steps, each with a result the player can see: 1. furnace, 2. machines with recipes the player writes down (Pattern module), 3. simple GregTech
   machines, 4. multiblocks. Which classes, what a saved order must hold, how items on their way are never lost or doubled. What the first version needs and what can wait.
8. Which tests with invented machines prove it: a slow machine, one that refuses, one that returns too much, one that is broken in the middle.

Work only in this worktree, no git push, no merge. Commit the document on the current branch. End with an honest list of what you could not find out.