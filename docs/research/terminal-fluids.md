# Fluids in the terminal (1.7.10 port, task terminal-fluids)

Sources read (read-only):

- Original Super Cool Calculator **1.7.3** (MIT, XxRonaldxX), decompiled tree at
  `scratchpad/scc/fonte-1.7.3/de/scc/calculator/`: `network/FluidBuckets.java`,
  `network/TerminalItemPayload.java`, `network/TerminalMenu.java`,
  `client/screen/NetworkTerminalScreen.java`, `network/TerminalBlockEntity.java`,
  `client/screen/SccGui.java`, `network/StorageMonitorBlockEntity.java`,
  `client/screen/TerminalFilters.java`, `client/screen/TerminalCategory.java`,
  `client/screen/SortMode.java` and the texts in `scratchpad/scc/x/assets/scc/lang/en_us.json`.
- The fluid engine branch study `../fluids/docs/research/fluids.md` and its `fluid` package
  (`FluidNetwork`, `FluidKey`, `FluidSide`, `FluidContainers`), read only; that branch is not
  finished and was not changed.
- Forge 1.7.10 `net.minecraftforge.fluids.*` in the Gradle cache
  (`Fluid`, `FluidStack`, `FluidRegistry`, `FluidContainerRegistry`, `IFluidContainerItem`).

## Behaviour taken from the original 1.7.3

- The terminal fluid list is a snapshot of `NetworkView.fluidContents()` sorted by amount
  descending and then registry name. It is refreshed and sent only when the snapshot changed.
- Left click on a fluid row fills one bucket/container from the network and puts it on the
  cursor; Shift puts it into the player's inventory. Right click on a fluid row does the same
  (the original sends mode 4/5 for every button except middle click). The original checks a
  filled container exists (`nobucket`), at least 1000 mB exists (`toolittle`), the cursor is
  empty when not Shift (`handfull`), and takes one empty bucket from storage (`noempty`).
- A container on the cursor clicked on a fluid row is filled from the network with
  `fillCarried`: left click fills up to its capacity, right click at most 1000 mB. On the grid
  with a carried item the original rule is: **left click stores the item stack as an item;
  right click drains one fluid container into the network** (Shift: at most 1000 mB, Ctrl: the
  empty container goes to storage) and otherwise stores one item. Emptying an empty bucket or
  a non-fluid item therefore stores one item; storing a stack works one item at a time on right
  click.
- The original's empty-container return order is cursor (when the stack becomes empty and not
  Ctrl), then player inventory, then network item storage, then dropping. The original's
  `FluidBuckets.empty` pumps whatever fits; this port deliberately does not pour a part: if
  the fluid storage accepts less than the container holds, nothing is moved (`notank`).
- Original messages kept: `scc.msg.fluid.nobucket`, `scc.msg.fluid.toolittle`,
  `scc.msg.fluid.noempty`, `scc.msg.fluid.handfull`, `scc.msg.fluid.notank` (plus the order
  texts in the language files, currently unused by the port).
- Original fluid texts and format kept: short slot amount `shortNumber(amount)` (1000 -> `1K`,
  truncated, no decimals); tooltip amount `num(amount) + " mB  (" + num(amount / 1000) +
  " x bucket)"`; tooltip name, amount, `scc.gui.terminal.fluid.tip`, tank tip and optional
  order line; slot icon 16x16 still icon tinted by the fluid colour with a fallback colour
  `-12882016` and dark top/bottom borders; amount drawn at the top-left inside the slot.
- Slot drawing, icon and amount rules were adapted from `client/screen/SccGui.java`; texts and
  behaviour from `network/FluidBuckets.java`, `network/TerminalMenu.java`,
  `network/TerminalItemPayload.java`, `client/screen/NetworkTerminalScreen.java` and
  `network/TerminalBlockEntity.java`. See the credit header in each file and
  `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.

## What 1.7.10 changes (and why)

- **Fluid lookup by `FluidRegistry`, never by a list of names.** Fluids are `Fluid` objects;
  packets carry the registry name plus optional NBT. `FluidContainerRegistry` provides fixed
  containers (vanilla water/lava buckets, water bottle, GT cells, ...). The adapter prefers a
  vanilla bucket (`FluidContainerRegistry.EMPTY_BUCKET.getItem()`) and rejects registrations
  whose empty container does not round-trip to the same filled item (the null-container
  sentinel of two-argument registrations). `IFluidContainerItem` items (tanks, cells, EnderIO /
  OpenBlocks / Railcraft tank items) are supported too, including partly filled tanks.
  Milk is not a registered fluid in vanilla, so a milk bucket is just an item.
- **NBT identity.** `TerminalFluidKey` is `(Fluid, NBTTagCompound)`; NBT variants are distinct
  everywhere (list, codec, fill, drain, tank items). The legacy `FluidContainerRegistry` cannot
  distinguish NBT variants, so an NBT fluid needs an `IFluidContainerItem`/tank; a vanilla
  bucket is not used for a tagged key and the click says `scc.msg.fluid.nobucket` otherwise.
- **Amounts are `long` mB** in the list, tracker and `TerminalFluids`; Forge stacks clamp to
  `int` only at the item-container boundary.
- **Other registered containers when the player holds one.** Besides taking an empty
  registered container from the network, an empty bucket/cell in the player's main inventory is
  used too; a fillable `IFluidContainerItem` in the player's inventory can be topped up (bounded
  to 1000 mB per click, partly filled tanks included). With a tank on the cursor, left click
  fills up to capacity and right click at most 1000 mB, as the original `fillCarried`.
 - **Room check on a fluid row.** If the cursor holds something that is not a fluid container and
  Shift is not down, a click on a fluid row does nothing and says `scc.msg.fluid.handfull`.
  With Shift the inventory room is checked instead, the cursor stack stays untouched, and the
  filled bucket goes to the inventory. Clicks on the grid with a carried item still follow the
  original left-store / right-empty-or-store-one rule.
- **No dropping, all-or-nothing.** The port never drops items on the ground and never takes a
  container without room for its result: full inventory / full cursor / full item storage makes
  the click do nothing. Before any real step, capacity, bucket availability and fluid amount
  are simulated. Real item moves use `StorageLogic` with a snapshot restore on a throwing
  inventory; real fluid moves are measured by the `list()` delta so a storage that returns a
  wrong number or throws after changing is rolled back or handled by the measured amount. If
  the tanks accept only part of a bucket, nothing is poured.
- **Right-click partial rule.** As above: a filled container whose full content does not fit
  the network stays on the cursor unchanged (`notank`); a non-fluid item or an empty bucket
  still follows the original right-click fallback of storing one item.
 - **List transport.** Server `ContainerTerminal` polls fluids with the item list (10 ticks) and
   after every click; a list is sent only when the sorted snapshot/limit flag changed. Default
   row limit is 1024, packet data is capped at 30,000 bytes, unencodable fluids are logged and
   skipped, and the message has a monotonic global sequence. The item list and its packets are
   untouched. Messages 6 and 7 are registered by `TerminalFluidNetwork.register()` from the
   proxies' `registerRenderers()` hook (`SccPort.preInit` already calls it on both sides);
   `SccPort.java` was reserved by another task, so it is not edited.
- **Fluid texts live in their own language folder** (`assets/scc_unofficial/terminal_fluid/lang/
  en_US.lang` and `pt_BR.lang`), so this task does not touch the shared
  `assets/scc_unofficial/lang` files reserved by another task. FML's language scan matches any
  `assets/<...>/lang/<locale>.lang` inside the mod and merges both folders.
- **Client drawing.** Icons are fetched lazily from `Fluid.getStillIcon()`; the cache is cleared
  on every `TextureStitchEvent.Pre` (registered by `ClientProxy.registerRenderers`). Missing or
  throwing icons are cached as missing and never crash. Names use the registered container's
  display name, then the fluid's localized `fluid.<name>` translation, then the registry name,
  all through `StatCollector` (player language). Empty state text is new:
  `scc.gui.terminal.fluid.empty`.
- **Search / sort / filter / category.** `TerminalFluidSearch` reuses `TerminalSearch.matches`
  (case-insensitive words, `@mod`), `TerminalSearch.SortMode` and `TerminalRecency` rules on
  `TerminalFluidEntry`. Category ALL and FLUIDS include every fluid; other categories exclude
  fluids. `TerminalFluidFilters` mirrors mod counts and mod filtering. ID sort uses the Forge
  fluid registry name (1.7.10 has no namespaced fluid ResourceLocation and numeric IDs depend on
  registration order).
- **Middle click order / Just Transformation Calculator** do not exist in this port yet. The
  order texts are present in the language files, and the fluid tooltip builder only adds the
  order line when the caller passes `canOrder = true` (the example below passes `false`).
- The fluid engine is not merged on this branch. `ContainerTerminal` has
  `setTerminalFluids(TerminalFluids)` and defaults to `TerminalFluids.EMPTY`; the list and click
  paths are tested with an invented `TerminalFluids` and `FluidContainerAccess`.

## Narrow interface and engine adapter (about 50 lines later)

```java
public interface TerminalFluids {
    Map<TerminalFluidKey, Long> list();
    long drain(TerminalFluidKey fluid, long amount, boolean simulate);
    long fill(TerminalFluidKey fluid, long amount, boolean simulate);
    TerminalFluids EMPTY = ...; // returns empty/0
}
```

Adapter sketch for the finished `fluid` engine (do not add before that branch is joined):

```java
final class NetworkTerminalFluids implements TerminalFluids {

    private final FluidNetwork network;

    NetworkTerminalFluids(FluidNetwork network) {
        this.network = network;
    }

    private static FluidKey engineKey(TerminalFluidKey key) {
        return FluidKey.of(key.getFluid(), key.getTag());
    }

    private static TerminalFluidKey terminalKey(FluidKey key) {
        return TerminalFluidKey.of(key.getFluid(), key.getTag());
    }

    @Override
    public Map<TerminalFluidKey, Long> list() {
        Map<TerminalFluidKey, Long> result = new LinkedHashMap<TerminalFluidKey, Long>();
        for (Map.Entry<FluidKey, Long> entry : network.list().entrySet()) {
            result.put(terminalKey(entry.getKey()), entry.getValue());
        }
        return result;
    }

    @Override
    public long drain(TerminalFluidKey fluid, long amount, boolean simulate) {
        return network.drain(engineKey(fluid), amount, simulate);
    }

    @Override
    public long fill(TerminalFluidKey fluid, long amount, boolean simulate) {
        return network.fill(engineKey(fluid), amount, simulate);
    }
}
```

Then attach it where the terminal's network view is built:
`terminalContainer.setTerminalFluids(new NetworkTerminalFluids(network));`.
The adapter needs no terminal, world, GUI or packet code, and all item/container moves stay in
`TerminalFluidClicks` using the port's existing `StorageLogic`/`ItemKey`.

## How `GuiTerminal` calls the fluid pieces (at most 30 lines)

`ClientProxy` already routes `TerminalFluidListMessage` into `TerminalFluidClientState`; no
handler method is needed in `GuiTerminal`. Add these calls where they belong in the screen:

```java
// field: private final TerminalFluidRecency fluidRecency = new TerminalFluidRecency();
// initGui(): drop the old snapshot of this terminal, then the server sends the current list
TerminalFluidClientState.clear(terminalX, terminalY, terminalZ);
// view beside the item view (or merged into it); also use TerminalFluidFilters.applyMod
List<TerminalFluidEntry> fluids = TerminalFluidClient.view(terminalX, terminalY, terminalZ,
    searchField.getText(), sortMode, category, filterMod, fluidRecency);
// slot drawing (x/y are the 16x16 icon origin inside the grid slot)
for (int i = 0; i < fluids.size(); i++) {
    TerminalFluidEntry row = fluids.get(i);
    int x = TerminalLayout.GRID_X + (i % cols()) * CELL + 1;
    int y = listY() + (i / cols() - scrollRow) * CELL + 1;
    TerminalFluidClient.drawSlot(fontRendererObj, row.getKey(), row.getAmount(), x, y);
}
// hovering a fluid row
drawTooltip(TerminalFluidClient.tooltipLines(row.getKey(), row.getAmount(), false), mouseX, mouseY);
// empty state when neither items nor fluids match
TerminalFluidClient.drawEmpty(fontRendererObj, guiLeft + xSize / 2, guiTop + listY() + 16,
    SccGui.LIGHT_TEXT);
// clicking a fluid row (left/right fill; shift into inventory)
TerminalFluidClient.sendRowClick(terminalX, terminalY, terminalZ, row.getKey(), mouseButton,
    GuiScreen.isShiftKeyDown(), GuiScreen.isCtrlKeyDown());
// clicking the grid while carrying a container (left stores, right empties one into the network)
TerminalFluidClient.sendCarriedClick(terminalX, terminalY, terminalZ,
    mc.thePlayer.inventory.getItemStack(), mouseButton, GuiScreen.isShiftKeyDown(),
    GuiScreen.isCtrlKeyDown());
```

## Tests and what is not tested

Tests in `versions/1.7.10/src/test/java/.../terminal/fluid` cover:

- water, lava, a mod fluid (registered cell), a fluid without a bucket (nobucket, then a held
  partly filled `IFluidContainerItem` tank), NBT fluids, vanilla-bucket rejection for NBT;
- no empty bucket (network and player inventory paths), last bucket with two players at the
  same moment, bucket taken between simulation and extraction, 999 mB, full inventory, full or
  partly full tanks, cursor with another item, stacks of filled and empty buckets one by one,
  Shift and Ctrl, left store / right empty rule;
- false packets: malformed list and click buffers, trailing/truncated/oversized data, unknown
  fluids, wrong amounts and modifier/amount mismatches, bad modes/buttons, oversized names;
- throwing and lying storage: throwing list/drain/fill, throwing after mutation, wrong return
  amounts with measured list deltas, throwing container operations, lying container fill,
  throwing item inventory writes, throwing `markDirty`, full destinations;
- 2,000 random steps with a fixed seed checking item/bucket count and total fluid per key
  across network, storage, player inventory and cursor;
- list tracker diff/limit, codec round-trip/NBT/byte limit/corrupt data, client state sequence,
  search/sort/filter/category/mod counts/recency/names, amount/tooltip/empty formats, icon
  cache invalidation and throwing/missing icons, language keys in English and Portuguese.

Not tested here (needs the game or the merged fluid engine): actual OpenGL drawing in the
terminal screen, real `FluidContainerRegistry` vanilla bucket/cell items under game bootstrap
(the adapter path is exercised with an in-memory `FluidContainerAccess`), the real
`FluidNetwork` adapter, the real dedicated-server/client packet flow, and the gameside look of
the tooltip and icon. The reviewer wires `GuiTerminal`, the engine adapter and tests those in
the game.
