# GregTech programmed circuits and recipe validation

Research note for the 1.7.10 port, checked with `javap --multi-release 17` against
`gregtech-5.09.54.279.jar` from GT New Horizons 2.9.3 (Java 17 instance). No game or server was
started for this note. The probe robot is in
[`docs/research/ProvaCircuito.java`](ProvaCircuito.java); section 6 explains how to run it in
the real pack and what it prints.

## 1. GregTech's circuit slot is a ghost slot

- `gregtech.api.interfaces.IConfigurationCircuitSupport` (`MTEBasicMachine` and
  `MTEHatchInputBus` implement it) exposes `int getCircuitSlot()`, `boolean allowSelectCircuit()`,
  `int getCircuitSlotX()` and `int getCircuitSlotY()`.
- `MTEBasicMachine.allowSelectCircuit()` returns `false`; `MTEBasicMachineWithRecipe` overrides
  it to `true`; `MTEBasicMachineBronze` inherits the base `false`. The base slot is index 3
  (`getSpecialSlotIndex()`), the circuit slot defaults to 4 (`getCircuitSlot()`), inputs start
  at 5 (`getInputSlot()`), and outputs follow the input slots (`getOutputSlot()`).
- `gregtech.api.util.item.GhostCircuitItemStackHandler` wraps the machine inventory. Its
  `isItemValid(0, stack)` only tests `stack.getItem() instanceof ItemIntegratedCircuit` (it does
  not restrict damage to 24). `setStackInSlot` forces `stack.stackSize = 0`. `getCircuitConfig()`
  returns `stack.getItemDamage()` or -1; `setCircuitConfig(n)` clears on -1/0 and creates
  `GTUtility.getIntegratedCircuit(n)` for 1..24.
- `GTUtility.getIntegratedCircuit(int)` returns a zero-size `ItemStack` (via
  `ItemList.Circuit_Integrated.getWithDamage(0, n)`); `GTUtility.getAllIntegratedCircuits()`
  is `ItemIntegratedCircuit.NON_ZERO_VARIANTS`, zero-size stacks with damage 1..24.
  `ItemIntegratedCircuit.MAX_CIRCUIT_NUMBER` is 24; `ALL_VARIANTS` is 0..24.
- `GTPacketSetConfigurationCircuit.process` checks `BaseTileEntity`,
  `getConfigurationCircuitSupport()`, `allowSelectCircuit()`, compares the packet circuit with
  `GTUtility.getAllIntegratedCircuits()` using `GTUtility.areStacksEqual` (stack size ignored)
  and writes the zero-size stack to the circuit slot.
- `MTEBasicMachine.getAllInputs()` returns the machine's normal input slots plus the circuit slot
  stack when `allowSelectCircuit()` is true. It does **not** include the special slot.
  `MTEBasicMachine.checkRecipe` calls
  `getRecipeMap().findRecipeQuery().items(getAllInputs()).fluids(getFillableStack())
  .specialSlot(getSpecialSlot()).voltage(GTValues.V[mTier]).cachedRecipe(mLastRecipe).find()`.
- The jar has no literal "bio circuit" or "breakthrough circuit" text. `ItemList` has
  `Circuit_Biowarecomputer`, `Circuit_Bioprocessor`, `Circuit_Biomainframe` etc. as ordinary
  items; the ghost slot only accepts `ItemIntegratedCircuit` instances. The port therefore
  classifies a circuit as ghost-capable when it is an `ItemIntegratedCircuit` instance (class
  check, any damage/NBT) or, outside the pack (unit fakes and legacy microtags), when its
  name is `integrated_circuit`/`programmed_circuit`. Any other circuit-like item (for example
  `bio_circuit`, `breakthrough_circuit`) is kept as a circuit but must be supplied as a real
  item stack.

## 2. Input buses and multiblocks

- `MTEHatchInputBus.allowSelectCircuit()` is `true`; its `getCircuitSlot()` is
  `getSlots(tier) = (tier + 1)^2`, and its inventory has one extra slot for the circuit. Normal
  slots are `0 .. size-2`; `isValidSlot(slot)` is false for the circuit slot.
- `MTEHatchCraftingInputME` (and its `MTEHatchCraftingInputSlave`) extends
  `MTEHatchInputBus` but is an ME crafting-pattern input: `allowPutStack`/`allowPullStack` are
  false and its manual slots 37..45 plus circuit slot 36 are shared pattern slots.
  `MTEHatchInputBusME` has virtual AE slots and never accepts normal direct item insertion;
  `MTEHatchInputBusCompressed` has no usable normal slots while idle. The port excludes all
  three from the list of usable feed buses.
- `MTEMultiBlockBase.doCheckRecipe` with input separation enabled loops each `mInputBusses`
  (excluding `MTEHatchCraftingInputME`) and builds the lookup from that single bus's slots
  (including its circuit slot) plus the controller slot. With separation off it collects
  `getStoredInputsForColor`, combining all input buses including their circuit slots. Either
  way, if the recipe contains consumed items, tools, a real circuit or a special item, the whole
  recipe belongs in one selected bus; the port's `beginRecipe` chooses one usable bus with enough
  normal slots and moves required tools/items into it before feeding consumed items, putting the
  ghost circuit on that same bus.
- `MTEMultiBlockBase` exposes `getMaxInputVoltage()`, `getAverageInputVoltage()`,
  `getMaxInputAmps()` and `getMaxInputEu()`; energy hatches are the power source. The port uses
  these for validation and refuses a multiblock with no energy hatch before touching storage.
- `MTEHatchInputBus.saveNBTData/loadNBTData` persists the inventory, including the zero-size
  ghost stack; the port also persists the player's previous ghost selection in the engine's NBT
  (item key) so a restart can restore it.

## 3. Recipe lookup and matching

- `RecipeMap.findRecipeQuery()` returns `FindRecipeQuery`; its chain is
  `.items(ItemStack[])`, `.fluids(FluidStack[])`, `.specialSlot(ItemStack)`, `.voltage(long)`,
  `.cachedRecipe(GTRecipe)` and `.find()`. `FindRecipeQuery.findAll()` filters
  `voltage * map.getAmperage() >= mEUt` and then `RecipeMapBackend.filterFindRecipe`
  (`mEnabled && !mFakeRecipe` and `isRecipeInputEqual`); if the map is special-slot sensitive,
  `mSpecialItems` must equal the query's special slot item.
- `GTRecipe.isRecipeInputEqual(true, fluids, items)` matches consumed positive-size inputs and
  zero-size tool inputs; zero-size input stacks are non-consumed tools (shapes/moulds/lenses,
  circuits). Extra items in the input list do not prevent a recipe match. A real integrated
  circuit item placed in an ordinary input slot matches the zero-size circuit requirement too.
- `GTRecipe` fields used by the port: `mInputs`, `mOutputs`, `mFluidInputs`, `mFluidOutputs`,
  `mSpecialItems` (normally an `ItemStack`), `mEUt`, `mDuration`, `mSpecialValue`,
  `mEnabled`, `mHidden`, `mFakeRecipe`. `mSpecialValue` -100/-200/-300 (low gravity, cleanroom
  etc.) is kept in `MachineRecipe`: the reader, planner and validation accept these recipes;
  the calculator does not model cleanroom/low-gravity environment, and the real machine still
  enforces it at runtime.
- Shapes/moulds/lenses can appear either as zero-size `mInputs` tools (ordinary input slots) or
  as `mSpecialItems` (special slot 3). The port reads `mSpecialItems` into
  `TaughtRecipe.specialItem()`; non-consumed `mInputs` tools remain regular tool keys.
- `GregTechValidation` uses this real chain to prove that GregTech finds **this** recipe before
  any insertion. It simulates the intended input stacks (positive consumed counts, one of each
  tool, zero-size ghost circuit when the slot accepts it, real circuit otherwise, fluids,
  special slot), applies the machine's voltage / amperage power (`maxEUInput` or multiblock
  `getMaxInputEu`), reads the recipe GT returns through `GregTechRecipeReader.readRecipes` and
  matches the `MachineRecipe` model (including alternatives, fluid-only outputs, multi-output
  targets and special values) against output/count, consumed items, fluids, tools, circuit,
  EU/t and duration. Different output, different circuit or too-low power are refused with a
  reason.

## 4. Port behaviour (files changed)

- `TaughtRecipe` carries `circuit`, `specialItem`, `gtEut`, `gtDuration`; `toolKeys()` excludes
  the circuit. `GregTechRecipes.convert` fills them; `RecipeNbt` persists them; `CraftRecipe`
  carries them and `MachineRecipes` round-trips them. A special item is added to the planner's
  tools requirement but stays a special-slot item in the engine.
- `MachineTarget` gained optional capability methods (`inputContents`, `clearsLeftovers`,
  `clearsInputFluids`, `beginRecipe`, selectable ghost circuit methods, special-slot methods).
  Existing targets keep their defaults.
- `GregTechMachineTarget` splits special slot 3, selectable circuit slot, ordinary input/tool
  slots and output slots; optional fluid input/output tanks are read with
  `getFillableStack`/`setFillableStack`/`fill` and `getDrainableStack`/`setDrainableStack`.
  `GregTechMultiTarget` filters unusable ME/crafting/compressed buses, selects one bus fitting
  all consumed items/tools/real circuit, moves tools from other buses/controller into it, puts
  the ghost circuit on a selectable bus, aggregates fluids across hatches (sum, not max), and
  cleans items/fluids across usable buses and controller.
- `NetworkMachines.Info` records `selectableCircuitTypes` from live targets;
  `OrderServer`/`OrderPlanning`/`OrderMaxPlanner`/`CraftPlanner` let the planner omit the
  circuit item only for those machine types when the recipe circuit is ghost-capable. Missing
  circuits are reported by exact `ItemKey` (item, damage/NBT), and the engine messages include
  the circuit number (`#n`). Non-ghost circuit kinds and special items still require a real
  item in storage.
- `ProcessingEngine.prepare` now, in order: (1) pure refusal + GregTech validation, (2) clears
  stale items/fluids/special slot into pending returns and flushes them, (3) multiblock
  `beginRecipe`, (4) captures the player's previous ghost selection once (persisted in NBT),
  sets the recipe circuit or clears the ghost slot, (5) fills/validates the special slot from
  storage, (6) inserts required tools/real circuits from storage (missing messages name circuit,
  special item or tool), (7) seeds, fluids, consumed items. Every failure rolls back partial
  insertions. Real circuits inserted for non-selectable slots are tracked separately and
  returned on final run end, cancel, failure, salvage and machine-gone; the previous ghost
  selection is restored on release (normal end, cancel, refusal, failure, machine gone, and
  after a restart when the saved machine id is rebound).
- `ProcessingEngine` persists `insertedCircuits`, `insertedSpecial`, `ghostSaved`,
  `ghostMachineId` and `savedGhostCircuit` in NBT alongside the existing pending/placed sets.

## 5. Tests added / updated

- `GregTechCircuitTest` (new) uses faithful single-block/multiblock fakes: a fake recipe map
  implementing `findRecipeQuery()` with real `GTRecipe` instances, a fake GtMeta with real slot
  layout (special 3, circuit 4, inputs 5..7, outputs 8..9), real zero-size ghost stack behavior,
  `maxEUInput`, fillable/drainable tanks, and a real-slot mode (`allowSelectCircuit=false`).
  It covers: free ghost circuit and restoration on end/cancel/machine-gone/restart; voltage
  refusal before insertion; wrong-circuit and wrong-output refusal from the real-style lookup;
  two recipes differing only by circuit alternating and across machines; missing exact circuit
  number; real circuit insert/return; special slot validation/cleanup/missing message; stale
  input/fluid return; separate/crafting/real-slot multiblock buses; two calculators sharing one
  multiblock; non-ghost `bio_circuit`/`breakthrough_circuit` real-item path; planner and NBT
  round trips; and 80 deterministic random prepare/cancel sequences checking every real item
  and fluid total plus ghost restoration.
- Existing `GregTechProcessingTest`, `GregTechMultiProcessingTest` and
  `ProcessingResourceSafetyTest` were updated where the intentional new behaviour changed
  expectations: circuits are separate from tools, ghost circuits are zero-size and free, the
  player's previous ghost selection is restored, and tools/shapes live in ordinary input slots
  while special-slot items live in slot 3.

## 6. Real-pack robot: `ProvaCircuito.java`

The probe source is [`ProvaCircuito.java`](ProvaCircuito.java) (package
`io.github.miguelsilvaporto.sccport.processing`). It is intentionally not in `src/test`: it
needs the real GTNH 2.9.3 bootstrap, which a plain JUnit run does not have and which this task
is not allowed to start here.

How to run in the real pack:

1. In a throwaway copy/workspace of the mod against GTNH 2.9.3, copy
   `docs/research/ProvaCircuito.java` into `versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/processing/`
   (or another dev-only source set on the server classpath).
2. Expose a throwaway server chat command (or dev-only post-init hook) that calls
   `ProvaCircuito.run()` on the server thread after GT post-init has registered recipe maps.
3. Read the `[ProvaCircuito] PASS/INFO/FAIL` lines in the server log. It walks
   `RecipeMaps.maceratorRecipes`, `assemblerRecipes`, `laserEngraverRecipes`,
   `extruderRecipes`, `formingPressRecipes`, `chemicalReactorRecipes`,
   `circuitAssemblerRecipes` and `multiblockChemicalReactorRecipes`, converts recipes with
   `GregTechRecipes.recipes`, finds real examples (a ghost-circuit recipe, a pair differing only
   by circuit, a special-slot recipe if present, a non-ghost circuit item if present), and for
   each runs GT's own `findRecipeQuery()` with the simulated input/fluid/special stacks. It
   checks that the found recipe converts back to the same recipe. For each ghost example it
   also runs the lookup with a real size-1 integrated circuit in an ordinary input stack (the
   real-slot path).

The probe prints the exact real items and circuits to use for the in-game checklist (item names
with damage). With those printed examples, run one of each in a real GTNH 2.9.3 single-player or
dedicated server with the Processing Calculator (never run by this task; reviewer proof):

1. **Ghost slot (single block, e.g. Macerator/Assembler/Laser Engraver):** put the printed
   circuit `n` as the recipe circuit, set the machine's ghost slot to a different number `m`
   (or leave empty). Put no circuit item in storage and stock only the recipe inputs. Teach or
   plan the recipe and start the calculator. While it runs, the machine's circuit slot must be
   a zero-size integrated circuit with damage `n`; storage must still contain no circuit item.
   When the order completes (or is cancelled), the slot must show `m` again (or be empty), and
   the printed output item must be in the calculator/network with exact counts.
2. **Two circuits, same inputs:** use the printed pair from the probe (`circuit n1 -> product A`,
   `circuit n2 -> product B`). Run A, then B, then A again, alternating and also on two
   machines of the same type. Each run must produce its own printed product; the ghost slot must
   switch `n1/n2/n1`; nothing from storage is consumed for the circuit.
3. **Recipe without circuit:** set a machine ghost slot to `m`, start a recipe whose circuit is
   none. While running the ghost slot must be empty; after completion/cancel it must be `m`
   again.
4. **Real-slot machine (no selectable circuit, e.g. a Bronze/steam single block or the
   `allowSelectCircuit() == false` machine):** stock only the wrong circuit number first; the
   calculator must refuse before inserting anything and report the missing circuit number
   (`#expected`). Stock the exact circuit item as a real stack; the machine must accept it in an
   ordinary input slot, produce the printed output, and return the real circuit item to storage
   at the end/cancel without loss or duplication. Confirm the storage count before/after.
5. **Special slot / stale leftovers:** use the printed special-slot recipe (lens/mould in slot
   3). Put a different lens/mould in slot 3 plus stale items and an unrelated fluid in the
   machine first. Starting the order must return the stale lens/items/fluid to storage/fluid
   storage, put the required special item in slot 3, and after a no-special recipe the old
   special item must come back. Check counts before/after.
6. **Multiblock (e.g. Large Chemical Reactor with two input buses and input separation ON):**
   place a formed multiblock with two input buses, one holding unrelated items and one with room,
   and two Processing Calculators facing different sides of the controller. Run two orders;
   only one calculator may drive the multiblock at a time; all recipe inputs/tools and the ghost
   circuit must end up together in the same chosen bus, the other bus/crafting ME input must not
   be fed by the calculator, fluids go to input hatches, outputs are collected only from output
   buses/hatches. Break/invalidate the controller or unload/reload the chunk mid-order: items,
   tools, real circuits, special items and fluids must be conserved exactly once and the
   previous ghost selection must be restored when the machine is available again.
7. **Voltage/validation:** use a machine tier below the printed recipe EU/t; the calculator must
   refuse before inserting any item/fluid and say the EU/t requirement. Force a wrong ghost
   circuit/recipe combination (without the probe's recipe) and confirm GregTech lookup refuses
   it; no inputs may be inserted.

Limits: this task did not start the GTNH game/server, so the real-pack robot and the in-game
checklist above are documented and the pack logic is covered by unit tests using real
`GTRecipe` objects and faithful slot/query fakes; the real world GUI/circuit packet, actual
multiblock structure formation, chunk unload/drop behavior and real GT recipe map initialization
are not executed here.
