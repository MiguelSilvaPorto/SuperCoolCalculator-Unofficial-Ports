# Planner choice: which recipe and what is missing

This note records the rule the 1.7.10 planner uses when several ways exist, and how it
follows the original Super Cool Calculator 1.7.3 (`CraftSim`, `MissingReasons`, seeds and
loops). Original sources are the decompiled 1.7.3 tree under
`scratchpad/scc/fonte-1.7.3/de/scc/calculator` (MIT, XxRonaldxX).

## 1. What the original does

- `CraftSim.check` copies the live stock into a `Sim`, removes the target key into `seed`
  and calls `resolve`. Stock is consumed first; when it is short the recipes of the key are
  tried (`resolveRest`).
- `CraftSim.candidatesFor` builds the usable recipes for a key and sorts them by
  `scoreOf`: fewer ingredient slots first, stock that covers an input is cheaper, missing or
  uncraftable inputs are penalized (+4 craftable, +40 not craftable, plus the needed runs),
  the current best recipe gets a bonus, machine priority and custom priorities adjust the
  score, and a recipe that is only a detour/unpack loop gets a large penalty (`loopOnly`
  +400, other `unpackDetour` +30).
- `resolveRest` tries the candidates on copies of the `Sim` and compares the resulting
  missing maps with `betterGap`:
  1. a gap whose keys intersect the active recursion path (`loops`) is worse than one that
     does not;
  2. an unpack detour (`unpackDetour` recipe whose sole consumed input appears in the gap)
     is worse than a normal gap;
  3. otherwise the smaller total number of missing pieces wins (`total`).
  A recipe that finishes with an empty gap is accepted; recipes that cannot finish return
  the remaining items and are merged into the gap of their parent.
- A recipe whose output is also an input is not treated as a normal recipe. `attemptOnce`
  checks `selfInput` (consumed seed) and `selfTool` (kept tool) against stock/lent/seed
  items and records `@seed:N` needs instead of recursing forever.
- `MissingReasons.dig` explains why an item is missing: it uses the analysis plan's best
  recipe first, tries up to 4 runnable recipes, prefers plain smelting, keeps the active
  path (`var4`) and a budget, reports `MACHINE` when no recipe can run, `RAW` when no recipe
  exists, `LOOP` when the active path is hit, and promotes the root cause to
  `ROOT_RAW`/`ROOT_MACHINE` when it is not the asked item.

## 2. Rule of this port

The 1.7.10 `CraftPlanner` keeps all candidate recipes and compares complete trial states
with the same idea, extended so large searches stay deterministic and bounded:

1. **A possible way always wins** over any way with missing items, regardless of the order
   in which the recipes are stored. `Quality.possible` is the first comparison key.
2. **Among possible ways the one that uses the least material wins.** Material is the
   number of items consumed from the initial stock, including items used as intermediates.
   Ties prefer fewer craft runs (`sum of step times`), fewer steps and then the recipe order
   from the source. Recipes are therefore not chosen just because they were tried first;
   every recipe for the key is evaluated unless a limit stops the search.
   When several plain recipes compete for shared stock (or the same item can be made by
   combining recipes), the ordinary recursive pass can make a locally good choice that
   blocks a later ingredient. For small plain graphs the planner therefore also runs a
   bounded exact state search over stock and crafted counts, including mixing recipes for
   one item, and uses its plan when the recursive pass was missing or when it gives a
   strictly better material/craft/step result. The exact pass keeps the same stock-first
   delivered-target rule and stays bounded (`16` items, `48` recipes, `64` stock, `8000`
   states); larger graphs keep the bounded recursive result.
3. **Only when no way exists** the plan shows what is missing, from the way that lacks
   least. The comparison follows the original `betterGap` tuple:
   - a way whose added missing items contain a key from the active recursion path (a loop)
     is worse;
   - an unpack detour (the recipe's sole consumed input has a recipe that consumes this
     recipe's output, and that input is in the gap) is worse;
   - then the lower total added missing items/fluids wins; ties use material, crafts,
     steps and recipe order as in rule 2.
   Missing amounts of different items are not compared as if they were interchangeable:
   the loop and detour checks run before any count, so a loop through a compressed block
   cannot win merely because it reports one block instead of three base items.
4. **Recipe loops are not an answer.** When a recipe's dependency reaches the same key
   again (directly or through a chain), that candidate is rejected. If a key has only such
   recipes, the planner reports the amount of that key that was needed (for example
   `3x Gravel` for flint with only the `9 Gravel <-> Compressed Gravel` pair), not another
   member of the loop. A loop to an ancestor propagates upward until the first key that is
   not itself on the path decides. Self-consuming machine recipes still use the seed rule:
   a recipe with positive net gain reserves a seed (`seedStock`/stock) and never consumes
   its own output as a normal ingredient.
   A recipe whose sole input only leads back to its output is also detected structurally
   (`isUnpackDetour`), which matches the original `unpackDetour`/`loopOnly` idea, and is
   only considered after non-loop ways.
5. **Missing plans keep their work.** A plan that cannot be completed still keeps the
   steps, items taken, items made, fluids and tools it planned, with `possible = false`
   and the missing items/fluids. The order window and `OrderExecution` never execute such
   a plan; `OrderPlanData.fromPlan` turns its steps and missing map into the original
   stored/crafted/missing material list.

## 3. Packed/unpacked example

The network has wood for a chest; the chest needs `4 logs, 4 planks, 1 flint`. Flint needs
`3 gravel`; gravel has the recipe `9 gravel -> 1 compressed gravel` and compressed gravel
has `1 compressed gravel -> 9 gravel`.

Trying the unpack recipe while gravel is on the active path leads back to gravel. It is a
loop (and an unpack detour), so it is rejected instead of being reported as
`1x Compressed Gravel` because 1 is less than 3. The plan reports `3x Gravel` and keeps
the log/plank/flint steps it already planned. The same logic applies to blocks, nuggets,
dusts and several compression levels in either recipe order: the base item amount is
reported, never the packed item that only leads back to it.

## 4. Limits

The planner stays bounded (`MAX_DEPTH`, `MAX_STEPS`, `MAX_VISITED_NODES`). When a limit is
reached it returns the matching `PlanProblem` (`DEPTH_LIMIT`, `STEP_LIMIT`,
`VISITED_LIMIT`, `ARITHMETIC_OVERFLOW`); `OrderKeys.reasonKey` tells the player
"search too large" (`REASON_TOO_COMPLEX`). A limit is never reported as missing materials
and a limit result has no partial missing list.

## 5. Measurements

`OrderPlannerScaleTest` builds 60,000 generated recipes (28 chain layers with 20 recipes
each, filler recipes up to 60,000, a material-NBT tool recipe with 100 uses and the target
that needs the chain item plus the tool) and plans amounts 1, 64, 4096, 256000, 1000000 and
the largest allowed order amount (`OrderLimits.MAX_AMOUNT` = 1,000,000). Every plan has
30 steps (28 chain steps, one batch tool-craft step and the target step), correct step
counts and tool counts; the time is the best of three runs on the development machine
(2026-12-27, other builds were running, so absolute milliseconds vary):

| Amount | Plan time (ms) | Steps | Tools crafted | Tools broken | Tools returned |
|---:|---:|---:|---:|---:|---:|
| 1 | 23.845 | 30 | 1 | 0 | 1 |
| 64 | 27.052 | 30 | 1 | 0 | 1 |
| 4,096 | 31.142 | 30 | 41 | 40 | 1 |
| 256,000 | 30.501 | 30 | 2,560 | 2,560 | 0 |
| 1,000,000 | 30.565 | 30 | 10,000 | 10,000 | 0 |
| max allowed (1,000,000) | 32.953 | 30 | 10,000 | 10,000 | 0 |

The time is essentially flat in the amount because tool wear is consumed in blocks (one
container simulation per distinct tool state, then arithmetic blocks), stock is kept as an
overlay on the original snapshot instead of copying the full stock map per branch, and
sub-results that did not touch stock, fluids, tools or the active path are remembered in a
per-search memo. The 200-step plan over 50,000 recipes in `MachineRecipeSpeedTest` stays
under its 50 ms limit as well. `CraftHugeOrderTest` also runs a 1,000,000-item order with
10,000 tools in portions through `CrafterJob` and rolls back to the exact input counts when
the output space is refused.
