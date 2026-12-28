# Crafting and terminals that never slow the server or the picture

Design and measurements of task 80. It starts from `storage-speed.md`: keyed storage and one shared stock with a version.

## Shift crafting

Before, a shift click searched all recipes for every craft and took the nine ingredients one by one.

**Finding the recipe** (`CraftingRecipeCache`, one for the server). For the set of items in a grid, no matter where they
lie and how worn, charged or enchanted they are, the few recipes that could match are remembered in the order of the game.
A worn tool, moved items and a grid without a recipe ask only those. Recipe classes of other mods with a matching rule of
their own are always asked. GregTech's classes only add conditions to those of Forge and are sorted by their ingredients.
The memory is emptied when recipes are prepared anew, and when the list has another size or another last recipe.
Repairing two tools comes first, as in the game.

**Groups** (`ShiftCraftSession`). When the result depends only on the kinds in the grid (the four plain classes of Minecraft
and Forge) and no ingredient leaves something behind, the number of crafts is calculated from the room of the player, the
grid and the stock. The ingredients of each kind are really taken with one extract **before** anything is given out. A
stock smaller than announced makes the group shorter; nothing can be doubled. Everything else is done one by one: buckets,
tools, GregTech recipes (their result copies charge and NBT), other mods.

**Time.** A click gets 2 ms in a tick, all players together 6 ms; the rest follows in the next ticks while the window is
open. Between two ticks the job holds no items. It ends when somebody else changes the grid, the block is gone or the player
clicks something else. One shift click at a time, one step in a tick, forty requests of a player in a tick; more are dropped,
there is no queue.

**Events.** `ItemCraftedEvent`, `onCreated`, statistics and achievements come once for each single craft, with the grid as
it is at that craft. A crafting table does the same for a shift click, and listeners look at the grid, count crafts or give
something back for each call. Before this work the terminal sent no event at all. When a listener changes the grid or the
inventory, the group is dissolved and calculated again. A listener that changes the stack changes what the player gets.

## Terminals

- `StockLog`: each network is compared once for all windows, and only when its version changed. If comparing is
  expensive the next one waits, so that it stays near a twentieth of the time.
- `TerminalFeed`: the first list and all changes go out in parts of 64 KB before packing, one in a tick for each window, 1 ms
  each and 4 ms together. The window can be used from the first part on.
- Clicks no longer make a list at once; the next tick makes one for all of them.
- "Only with ingredients": a pass goes on to its end when the stock changes and the next one follows a second later. Before,
  every change stopped it, so beside a mob trap it never ended.

## The window

`TerminalViewModel` keeps the list in order instead of making it anew. Changes are merged in, names are asked in portions
and remembered, another order or search is worked out in steps between pictures while the old list stays visible (1.5 ms in
a picture). Lines without a name yet stand last by name and are found by a search as soon as they have one. Pictures of
items are made only for visible places and can be given up by the memory.

## Orders, crafters, safety net

- All orders of a network share one list of machines in a tick. Waiting orders are looked at every 8 ticks, in turns, with
  2 ms for each world and 6 ms together. One broken order no longer stops the others of its world.
- Crafters tell their progress at most every 10 ticks, and always when they are finished.
- `WorkLoad` adds up what each network costs in a second. Above its share (2 ms in a tick on average) its background checks
  get rarer, up to 20 times; `/scc status` names place and cause. All limits are in the group `load` of the settings file.

## Before and after

Measured by hand with 60,000 recipes (plain shaped ones, so the old search is shown rather too fast) and 50,000 kinds of
enchanted swords. Eight other builds ran on the computer (processor at 100 %), so single times are far too high and vary;
the relation and the counted operations are what matters. Best and worst of four rounds, the first (cold) round left out.

| Case | Before | After |
| --- | --- | --- |
| Shift click, 3x3 recipe, 2,304 crafts | 52,900 - 70,100 ms in one tick, 20,736 storage calls | 1.4 - 3.3 ms in 1 - 2 ticks, 12 - 16 storage calls |
| Shift click with a tool that wears out, 256 crafts | 6,600 - 10,700 ms in one tick | 21 - 46 ms, spread over 7 - 14 ticks |
| Reading 60,000 new recipes once (at the start of the server) and the first search | - | 10 - 21 ms (cold: 113 ms) |
| Terminal looks, nothing changed, each window | 22 - 39 ms | 0.01 - 0.13 ms |
| Terminal looks, one kind changed | 59 - 86 ms for each window | 10 - 20 ms once for all, 0.1 - 0.3 ms for each window |
| Opening 50,000 kinds, server | everything in one tick | 180 - 220 parts of 1 ms |
| Window with 50,000 kinds, one change | 290 - 450 ms in one picture | 3 - 9 ms in one picture |
| Window, another order or search | the same again | 45 - 230 pictures of 1.5 ms, the old list stays visible |

Counted in tests, independent of the computer: 50,000 kinds arrive in 76 packets with 792 KB together, the largest 10 KB, the
first with 668 kinds. Twenty new kinds in a second cost each window 552 bytes in a second. Ten windows compare once.

## After the review

The numbers above stay as measured; the counted test numbers above were the same before and after these repairs.

- A failing container ingredient is asked before the craft event. A craft that does not happen fires no event, gives
  nothing and consumes nothing, for both a click and a shift click. Ingredients are still consumed after the event, as in
  `SlotCrafting.onPickupFromSlot`.
- The recipe cache is emptied when the server-start capture of the recipes becomes ready as well as when the list is
  announced as changed. A recipe replaced in the middle of the list during the quiet period is seen.
- A first list stays marked as loading for every part while the initial kinds are still being sent; kinds that changed
  during loading do not shorten it.
- While a stock comparison is paused, a window skips its fluid list, order poll, feed and cost record and checks again
  when the pause ends; after the pause the window goes on.
- A crafter tells its progress on the tick any job finishes, even when another job remains.
- Stack sizes were not added to the recipe cache. The 1.7.10 `ShapedRecipes`, `ShapelessRecipes`, `ShapedOreRecipe` and
  `ShapelessOreRecipe` count occupied slots and ignore stack sizes, and the recipe classes of the pack behave the same.
  Classes whose matching rule is not known to ignore the size are not repeatable: `matches` is asked again for every
  lookup and every count change, so their behaviour is unchanged.

## Left open

- Comparing 50,000 kinds after a change still walks over all of them, once for all windows. A list of changed kinds from
  `NetworkView` itself would remove that; the `storage` package was not touched here.
- `NetworkView.recordMutation` reads foreign chests again after every single extract. One-by-one crafting with
  ingredients from ordinary chests pays for that with each kind.
- Classes of other mods that extend a Forge recipe without a matching rule of their own are taken as what they extend.
