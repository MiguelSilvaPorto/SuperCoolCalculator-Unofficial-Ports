# Real-pack plans G1–G4: Electronic Circuit and Vacuum Tube

The data comes from the read-only real-pack dump in `receitas-reais` (93,982 item rows,
180,005 recipe lines: 60,134 table and 119,871 machine recipes) loaded by the test-only
`RealRecipes` source when `scc.real.recipes` points at that folder. `redes.tsv` has no
fluid lines, so these plans use `FluidStore.empty()`; the in-game `MapaTeste` fills six
fluids (`water`, `lava`, `molten.rubber`, `molten.redstone`, `molten.tin`, `creosote`), none
of which is the `molten.brass` or `molten.steel` needed by the Vacuum Tube mould chain.
Every plan below was produced through `OrderPlanning.planCraft` (the target is removed from
planning stock first, as an order would do) and then checked recipe by recipe against
`receitas.tsv.gz`.

Network summary: G1 has a table crafter and no machines or tools; G2 has all 16 LV machine
types and no tools; G3 has only `metal bender`, `assembler` and `alloy smelter` (no lathe,
no fluid solidifier) and no tools; G4 has all 16 machines plus one steel tool of each common
kind in stock. Tool kinds in the plan listings: `type=10` Saw, `type=12` Hammer, `type=18`
File, `type=22` Screwdriver, `type=26` Wire Cutter (all NBT-wear tools unless noted).
`tools=1` on a recipe line means the recipe has one kept tool slot (a mould/shape or the
free programmed circuit); it is not an extra consumable crafted tool. In a partial
(`possible=false`) plan, `TAKEN` is the real stock consumed by the planned steps and
`LEFT` is what would be left **if the listed missing items were supplied**; `MISSING` is
the authoritative gap. A free machine circuit (`gregtech:gt.integrated_circuit` in a
machine kept-tool slot) is never reported as missing or crafted.

## Recipe facts from the dump

**Vacuum Tube (`gregtech:gt.metaitem.01:32700`, number 4479)**

- Table: `1 Vacuum Tube` from `3x 1x Copper Wire + 2x Fine Copper Wire + 1x Glass Tube +
  2x Steel Rod + 1x Red Alloy Bolt` (one output, no tools).
- Five assembler variants (`2`, `4`, `8`, `8`, `16` outputs) all need 4 Glass Tubes, four
  copper/annealed-copper wires, four Steel Rods, a free Programmed Circuit 5 and a missing
  molten fluid (`molten.redstone`, `molten.redalloy` or `molten.redstonealloy`). The table
  recipe is the cheaper missing plan for one item.
- `Glass Tube`: fluid solidifier (`molten.glass 144` or `glass.molten 1000`, kept tool
  `Mold (Ball)`), or alloy smelter (`1 Glass Dust`, kept tool `Mold (Ball)`). The G1/G2/G3/G4
  plans use the alloy smelter with 1 Glass Dust (in stock in every G network).
- `Mold (Ball)`: fluid solidifier with kept tool `Casting Form (Ball Mold)` and
  `576 mB molten.steel`.
- `Casting Form (Ball Mold)`: table: `1 Blank Cast + 1 Hammer + 1 File` (tools reusable).
- `Blank Cast`: fluid solidifier with free `Programmed Circuit 1` and `144 mB molten.brass`.
- Table support: `Oak Wood -> 2 Oak Wood Planks`; `2 planks -> 2 Sticks` (or a lathe if
  present; the lathe uses only 1 plank for 2 sticks); `1 Copper Ingot` with a Hammer -> 1
  Copper Plate for 2 ingots in a table (the metal bender makes 1 plate from 1 ingot);
  `1 Copper Plate -> 1 Copper Wire` with a Wire Cutter; `1 Copper Plate -> 2 Copper Foil`
  with a Hammer; `1 Copper Foil -> 1 Fine Copper Wire` with a Wire Cutter; `1 Steel Ingot ->
  1 Steel Rod` with a File (lathe 1:1); `1 Red Alloy Ingot -> 1 Red Alloy Rod` with a
  File (lathe 1:1); `1 Red Alloy Rod -> 2 Red Alloy Bolts` with a Saw (the table recipe
  produces two bolts, so one bolt remains); `2 Silver Ingots -> 1 Silver Plate` with a
  Hammer (metal bender 1:1); `2 Silver Plates -> 1 Silver Saw Blade` with a File and a
  Hammer; `1 Silver Saw Blade + 1 Stick -> 1 Saw` (assembler needs only the free circuit);
  `2 Silver Plates + 1 Stick -> 1 File`; `6 Diamond + 1 Stick -> 1 Hammer` (six material
  units plus one handle). The Wire Cutter table recipe is `3 Stainless Steel Plate + 2
  Stainless Steel Rod + 1 Stainless Steel Screw + File + Hammer + Screwdriver`; each
  Stainless Steel Plate costs 2 Stainless Steel Ingots in the table (1 in
  the bender); each Stainless Steel Rod costs 1 Stainless Steel Ingot; each Stainless
  Steel Bolt recipe doubles a rod into two bolts, and the Stainless Steel Screw consumes
  two bolts; the Screwdriver is `2 Magnetic Iron Rod + 1 Stick`, each Magnetic Iron Rod is
  1 Iron Rod + 4 Redstone, and each Iron Rod is 1 Iron Ingot with a File.

**Electronic Circuit (`IC2:itemPartCircuit:0`, number 4466)**

- Table main: `2 Resistor + 2 Vacuum Tube + 1 Steel Casing + 1 Circuit Board + 3 x 1x Red
  Alloy Cable` (nine slots, no tools). All those subcomponents are expensive and several
  require fluids (circuit board needs glue/plastic, etc.) in the real pack.
- Table shortcut: `1 Programmed Circuit -1` (the wildcard integrated-circuit row, damage
  32767) -> 1 Electronic Circuit.
- `Programmed Circuit 0` table recipe accepts one of `Electronic Circuit`, `Any LV
  Circuit`, `Integrated Logic Circuit`, `Microprocessor`, `Basic Electronic Circuit`.
  `Any LV Circuit` is a pack placeholder; `Electronic Circuit` is the requested item
  (a loop); `Integrated Logic Circuit` has no recipe in the dump, so it is the raw missing
  item. `Microprocessor`/`Basic Electronic Circuit` are other raw/unavailable circuits.
- Eleven assembler recipes make Electronic Circuit from `1` IC2-NuclearControl sensor card
  with kept free `Programmed Circuit 1`; output is 1 from Counter/Liquid Sensor Location
  Card, 2 from most other cards, 3 from `GregTech Sensor Card`. `Counter Sensor Location
  Card` itself has no recipe in the dump, so it is a real raw missing item. None needs a
  fluid.
- No recipe in the dump produces the placeholder `Any LV Circuit`; it is never reported as
  missing.

## Vacuum Tube, by hand

The common table target for one Vacuum Tube is exactly:
`3 1x Copper Wire + 2 Fine Copper Wire + 1 Glass Tube + 2 Steel Rod + 1 Red Alloy Bolt`.

- **G1 (no machines, no stock tools):** Glass Tube has only alloy-smelter/fluid-solidifier
  recipes, so it is missing immediately. Every table tool slot in the sub-recipes must be
  filled by crafting reusable tools from G1 stock:
  - 2 Oak Wood -> 4 planks -> 4 sticks (table uses 2 planks for 2 sticks; sticks go to
    Hammer, File, Screwdriver, Saw).
  - Hammer: 6 Diamond + 1 Stick.
  - Copper Plate: 4 needed, each table recipe takes Hammer + 2 Copper Ingots -> 8 ingots;
    3 plates become 3 Copper Wire with the Wire Cutter, 1 plate becomes 2 Copper Foil with
    Hammer and then 2 Fine Copper Wire (one per foil) with the Wire Cutter.
  - File: 2 Silver Plates + 1 Stick; Silver Plate needs 2 silver ingots each -> 4 plates =
    8 silver ingots (2 for File, 2 for Silver Saw Blade).
  - Silver Saw Blade: 2 Silver Plates + File + Hammer; Saw: Silver Saw Blade + Stick.
  - Red Alloy Rod: Red Alloy Ingot + File; Red Alloy Bolt: Red Alloy Rod + Saw, yielding
    2 bolts (1 left).
  - Steel Rod: 2 Steel Ingots + File (twice).
  - Screwdriver: 2 Magnetic Iron Rod + Stick; Magnetic Iron Rod: Iron Rod + 4 Redstone;
    Iron Rod: Iron Ingot + File -> 2 iron ingots + 8 redstone.
  - Wire Cutter: 3 Stainless Steel Plate + 2 Stainless Steel Rod + 1 Stainless Steel Screw
    + File + Hammer + Screwdriver. Table plates cost 2 stainless ingots each (3 plates = 6
    ingots), 3 rods = 3 ingots; a bolt recipe doubles a rod to 2 bolts and a screw uses 2
    bolts, so total 9 Stainless Steel Ingots.
  - Tool use counts stay well below NBT durability; all five tools (Hammer 15 uses, File 12,
    Screwdriver 1, Saw 2, Wire Cutter 5) are crafted once and returned. No machine step is
    allowed in G1. Total stock taken: 6 diamond, 2 oak logs, 8 copper, 9 stainless steel,
    8 silver, 2 iron, 8 redstone, 2 steel, 1 red alloy. One extra Red Alloy Bolt remains.
    `Missing: 1 Glass Tube`.
- **G2 (all 16 LV machines, no tools):** Machines make the same intermediate amounts with
  less waste: metal bender makes 4 Silver Plate from 4 silver ingots and 1 Copper Plate
  from 1 copper ingot in G3; wire mill makes 1 Copper Wire per ingot (2 runs for 4 wires,
  one spare wire used by the fine-wire recipe) and 1 Fine Copper Wire recipe consumes that
  spare wire (4 fine wires made, 2 used, 2 left); lathe makes Steel Rod 1:1 and Sticks 2
  per plank (2 planks -> 4 sticks, 1 left). File (2 Silver Plates + Stick), Hammer (6
  Diamond + Stick), and Saw (assembler from Silver Saw Blade + Stick + free circuit) are
  crafted once. Silver Saw Blade uses 2 Silver Plates + File + Hammer; Red Alloy Bolt uses
  Red Alloy Rod + Saw -> 2 bolts (1 left). Blank Cast cannot run without 144 mB
  molten.brass; Casting Form needs Hammer + File + Blank Cast; Mold (Ball) needs Casting
  Form + 576 mB molten.steel; Glass Tube alloy smelter needs 1 Glass Dust + Mold (Ball).
  Thus the plan reaches the whole chain and stops on the two missing fluids. Stock taken:
  2 copper ingots, 6 diamond, 1 oak log, 4 silver, 1 glass dust, 2 steel, 1 red alloy;
  leftovers: 2 fine copper wire, 1 Casting Form, 1 Mold, 1 stick, 1 red alloy bolt and the
  crafted Hammer/File/Saw.
- **G3 (bender + assembler + alloy smelter only):** Bender makes the plates/foil; no lathe,
  so Sticks use the table recipe (2 planks -> 2 sticks, 4 planks from 2 logs -> 4 sticks
  for File, Hammer, Screwdriver, Saw). Tools are crafted by table/assembler as in G1
  (File, Hammer, Screwdriver, Saw, Wire Cutter) with 4 copper, 6 stainless, 4 silver, 6
  diamond, 2 iron, 8 redstone, 2 steel, 1 red alloy and 2 logs. Glass Tube alloy smelter
  needs a `Mold (Ball)` kept tool, but there is no fluid solidifier in G3, so the only
  Mold recipe (fluid solidifier) cannot run; the missing item is therefore 1 Mold (Ball)
  (no fluid is reported because the machine that would consume it is absent). Glass Dust is
  in stock; 2 Copper Foil left over from the bender's 4-foil recipe, plus the extra Red
  Alloy Bolt.
- **G4 (all 16 machines + ten stock steel tools):** Same machine chain as G2, but Hammer,
  File and Saw are taken from stock (one each, used once and returned), not crafted. The
  plan uses 2 copper ingots for the wire mill, no logs/planks/sticks are needed because
  the tools are in stock; 1 Glass Dust, 2 steel ingots, 1 red alloy ingot; the
  Casting Form uses the stock Hammer/File, Red Alloy Bolt uses the stock Saw. Missing
  fluids are the same 144 mB molten.brass and 576 mB molten.steel. Stock taken: 2 copper,
  2 steel, 1 glass dust, 1 red alloy, plus 1 each Hammer/File/Saw; leftovers include 2
  fine copper wire, Casting Form, Mold, 1 red alloy bolt, the three stock tools and the
  target.

## Vacuum Tube, by machine

Format: `runs x output [recipe] (items used)`; `toolUses` are the reusable/table tool uses;
`tools=1` on a machine line is its kept free circuit or kept mould. Full undigested TAKEN/
LEFT/MISSING lines are included for checking conservation.

### G1 — possible=false, problem=NONE, 23 steps, 513 ms (cold first use)

```text
2x -> Oak Wood Planks [mesa] used=2x Oak Wood
2x -> Stick [mesa] used=4x Oak Wood Planks
1x -> Hammer [mesa] used=6x Diamond, 1x Stick
4x -> Copper Plate [mesa] used=8x Copper Ingot toolUses: Hammer=4
3x -> Stainless Steel Plate [mesa] used=6x Stainless Steel Ingot toolUses: Hammer=3
4x -> Silver Plate [mesa] used=8x Silver Ingot toolUses: Hammer=4
1x -> File [mesa] used=2x Silver Plate, 1x Stick
2x -> Iron Rod [mesa] used=2x Iron Ingot toolUses: File=2
2x -> Magnetic Iron Rod [mesa] used=2x Iron Rod, 8x Redstone
1x -> Screwdriver [mesa] used=2x Magnetic Iron Rod, 1x Stick toolUses: File=1, Hammer=1
3x -> Stainless Steel Rod [mesa] used=3x Stainless Steel Ingot toolUses: File=3
1x -> Silver Saw Blade [mesa] used=2x Silver Plate toolUses: File=1, Hammer=1
1x -> Saw [mesa] used=1x Silver Saw Blade, 1x Stick
1x -> Stainless Steel Bolt [mesa] used=1x Stainless Steel Rod toolUses: Saw=1
1x -> Stainless Steel Screw [mesa] used=2x Stainless Steel Bolt toolUses: File=1
1x -> Wire Cutter [mesa] used=3x Stainless Steel Plate, 2x Stainless Steel Rod, 1x Stainless Steel Screw toolUses: File=1, Hammer=1, Screwdriver=1
3x -> 1x Copper Wire [mesa] used=3x Copper Plate toolUses: Wire Cutter=3
1x -> Copper Foil [mesa] used=1x Copper Plate toolUses: Hammer=1
2x -> Fine Copper Wire [mesa] used=2x Copper Foil toolUses: Wire Cutter=2
2x -> Steel Rod [mesa] used=2x Steel Ingot toolUses: File=2
1x -> Red Alloy Rod [mesa] used=1x Red Alloy Ingot toolUses: File=1
1x -> Red Alloy Bolt [mesa] used=1x Red Alloy Rod toolUses: Saw=1
1x -> Vacuum Tube [mesa] used=3x 1x Copper Wire, 2x Fine Copper Wire, 1x Glass Tube, 2x Steel Rod, 1x Red Alloy Bolt
MISSING 1x Glass Tube
TAKEN 6x Diamond, 2x Oak Wood, 8x Copper Ingot, 9x Stainless Steel Ingot, 8x Silver Ingot, 2x Iron Ingot, 8x Redstone, 2x Steel Ingot, 1x Red Alloy Ingot
LEFT 1x Red Alloy Bolt, 1x Hammer, 1x File, 1x Screwdriver, 1x Saw, 1x Wire Cutter, 1x Vacuum Tube
TOOLS Hammer uses=15 crafted=1 returned=1; Wire Cutter uses=5 crafted=1 returned=1; File uses=12 crafted=1 returned=1; Screwdriver uses=1 crafted=1 returned=1; Saw uses=2 crafted=1 returned=1
```

Each table tool slot is filled by the named crafted tool; no tool is taken from stock
(there is none), and none is missing. The plan shows `Vacuum Tube` in `LEFT` only as the
hypothetical output once the missing Glass Tube is supplied (partial-plan convention).

### G2 — possible=false, problem=NONE, 17 steps, 150 ms

```text
2x -> 1x Copper Wire [wiremill] used=2x Copper Ingot tools=1
1x -> Fine Copper Wire [wiremill] used=1x 1x Copper Wire tools=1
1x -> Oak Wood Planks [mesa] used=1x Oak Wood
2x -> Stick [lathe] used=2x Oak Wood Planks
1x -> Hammer [mesa] used=6x Diamond, 1x Stick
4x -> Silver Plate [metalbender] used=4x Silver Ingot tools=1
1x -> File [mesa] used=2x Silver Plate, 1x Stick
1x -> Blank Cast [fluidsolidifier] used=- tools=1 fluids=144mB molten.brass
1x -> Casting Form (Ball Mold) [mesa] used=1x Blank Cast toolUses: Hammer=1, File=1
1x -> Mold (Ball) [fluidsolidifier] used=- tools=1 fluids=576mB molten.steel
1x -> Glass Tube [alloysmelter] used=1x Glass Dust tools=1
2x -> Steel Rod [lathe] used=2x Steel Ingot
1x -> Silver Saw Blade [mesa] used=2x Silver Plate toolUses: File=1, Hammer=1
1x -> Saw [assembler] used=1x Stick, 1x Silver Saw Blade tools=1
1x -> Red Alloy Rod [lathe] used=1x Red Alloy Ingot
1x -> Red Alloy Bolt [mesa] used=1x Red Alloy Rod toolUses: Saw=1
1x -> Vacuum Tube [mesa] used=3x 1x Copper Wire, 2x Fine Copper Wire, 1x Glass Tube, 2x Steel Rod, 1x Red Alloy Bolt
MISSING fluids=144mB molten.brass, 576mB molten.steel
TAKEN 2x Copper Ingot, 6x Diamond, 1x Oak Wood, 4x Silver Ingot, 1x Glass Dust, 2x Steel Ingot, 1x Red Alloy Ingot
LEFT 2x Fine Copper Wire, 1x Casting Form (Ball Mold), 1x Mold (Ball), 1x Stick, 1x Red Alloy Bolt, 1x Hammer, 1x File, 1x Saw, 1x Vacuum Tube
TOOLS Hammer uses=2 crafted=1; File uses=2 crafted=1; Saw uses=1 crafted=1 (all returned)
```

The `tools=1` on Blank Cast/Mold are the free programmed circuit / kept Casting Form;
the alloy smelter on Glass Tube uses the kept Mold. The 4 Silver Ingots make 4 Silver
Plates (2 for File, 2 for Silver Saw Blade), 2 Copper Ingots make 4 Copper Wires (3 target
+ 1 fine-wire recipe), the fine-wire wiremill makes 4 Fine Copper Wires (2 target + 2
left), and the lathe's 2 Stick runs leave 1 Stick. Missing fluids stop Blank Cast and
Mold before they can run, hence the partial-plan `LEFT` entries are hypothetical.

### G3 — possible=false, problem=NONE, 24 steps, 139 ms

```text
3x -> Copper Plate [metalbender] used=3x Copper Ingot tools=1
3x -> Stainless Steel Plate [metalbender] used=3x Stainless Steel Ingot tools=1
4x -> Silver Plate [metalbender] used=4x Silver Ingot tools=1
2x -> Oak Wood Planks [mesa] used=2x Oak Wood
2x -> Stick [mesa] used=4x Oak Wood Planks
1x -> File [mesa] used=2x Silver Plate, 1x Stick
1x -> Hammer [mesa] used=6x Diamond, 1x Stick
2x -> Iron Rod [mesa] used=2x Iron Ingot toolUses: File=2
2x -> Magnetic Iron Rod [mesa] used=2x Iron Rod, 8x Redstone
1x -> Screwdriver [mesa] used=2x Magnetic Iron Rod, 1x Stick toolUses: File=1, Hammer=1
3x -> Stainless Steel Rod [mesa] used=3x Stainless Steel Ingot toolUses: File=3
1x -> Silver Saw Blade [mesa] used=2x Silver Plate toolUses: File=1, Hammer=1
1x -> Saw [assembler] used=1x Stick, 1x Silver Saw Blade tools=1
1x -> Stainless Steel Bolt [mesa] used=1x Stainless Steel Rod toolUses: Saw=1
1x -> Stainless Steel Screw [mesa] used=2x Stainless Steel Bolt toolUses: File=1
1x -> Wire Cutter [mesa] used=3x Stainless Steel Plate, 2x Stainless Steel Rod, 1x Stainless Steel Screw toolUses: File=1, Hammer=1, Screwdriver=1
3x -> 1x Copper Wire [mesa] used=3x Copper Plate toolUses: Wire Cutter=3
1x -> Copper Foil [metalbender] used=1x Copper Ingot tools=1
2x -> Fine Copper Wire [mesa] used=2x Copper Foil toolUses: Wire Cutter=2
1x -> Glass Tube [alloysmelter] used=1x Glass Dust tools=1
2x -> Steel Rod [mesa] used=2x Steel Ingot toolUses: File=2
1x -> Red Alloy Rod [mesa] used=1x Red Alloy Ingot toolUses: File=1
1x -> Red Alloy Bolt [mesa] used=1x Red Alloy Rod toolUses: Saw=1
1x -> Vacuum Tube [mesa] used=3x 1x Copper Wire, 2x Fine Copper Wire, 1x Glass Tube, 2x Steel Rod, 1x Red Alloy Bolt
MISSING 1x Mold (Ball)
TAKEN 4x Copper Ingot, 6x Stainless Steel Ingot, 4x Silver Ingot, 2x Oak Wood, 6x Diamond, 2x Iron Ingot, 8x Redstone, 1x Glass Dust, 2x Steel Ingot, 1x Red Alloy Ingot
LEFT 2x Copper Foil, 1x Mold (Ball), 1x Red Alloy Bolt, 1x File, 1x Hammer, 1x Screwdriver, 1x Saw, 1x Wire Cutter, 1x Vacuum Tube
TOOLS Wire Cutter uses=5 crafted=1; File uses=12 crafted=1; Hammer uses=3 crafted=1; Screwdriver uses=1 crafted=1; Saw uses=2 crafted=1
```

G3 has no lathe, so sticks come from 2 plank slots per table recipe (4 planks from 2 logs
give 4 sticks); the metal bender's Copper Foil recipe makes 4 foils from 1 copper ingot
(2 foils become 2 Fine Copper Wire and 2 foils are left, as the plan shows). Glass Tube's
alloy smelter step is prepared with 1 Glass Dust, but its kept tool
`Mold (Ball)` has only a fluid-solidifier recipe and G3 has no fluid solidifier; the
missing list correctly says 1 Mold (Ball), not a fluid. All tool uses stay within
durability and tools are returned.

### G4 — possible=false, problem=NONE, 10 steps, 21 ms

```text
2x -> 1x Copper Wire [wiremill] used=2x Copper Ingot tools=1
1x -> Fine Copper Wire [wiremill] used=1x 1x Copper Wire tools=1
1x -> Blank Cast [fluidsolidifier] used=- tools=1 fluids=144mB molten.brass
1x -> Casting Form (Ball Mold) [mesa] used=1x Blank Cast toolUses: Hammer=1, File=1
1x -> Mold (Ball) [fluidsolidifier] used=- tools=1 fluids=576mB molten.steel
1x -> Glass Tube [alloysmelter] used=1x Glass Dust tools=1
2x -> Steel Rod [lathe] used=2x Steel Ingot
1x -> Red Alloy Rod [lathe] used=1x Red Alloy Ingot
1x -> Red Alloy Bolt [mesa] used=1x Red Alloy Rod toolUses: Saw=1
1x -> Vacuum Tube [mesa] used=3x 1x Copper Wire, 2x Fine Copper Wire, 1x Glass Tube, 2x Steel Rod, 1x Red Alloy Bolt
MISSING fluids=144mB molten.brass, 576mB molten.steel
TAKEN 2x Copper Ingot, 1x Hammer, 1x File, 1x Glass Dust, 2x Steel Ingot, 1x Saw, 1x Red Alloy Ingot
LEFT 2x Fine Copper Wire, 1x Casting Form (Ball Mold), 1x Mold (Ball), 1x Red Alloy Bolt, 1x Hammer, 1x File, 1x Saw, 1x Vacuum Tube
TOOLS Hammer uses=1 taken=1 returned=1; File uses=1 taken=1 returned=1; Saw uses=1 taken=1 returned=1; crafted=0
```

G4 takes the three stock steel tools instead of crafting any; the rest is the G2 machine
chain with the same missing fluids. Stock tools are returned (worn fractions are tiny).

## Electronic Circuit, by hand

- **G1:** No machines. The main nine-slot table recipe needs two Vacuum Tubes (not
  producible in G1), Circuit Board (needs fluids/machines), Resistors, Steel Casing and
  Red Alloy Cables, so it has a much larger missing gap. The table wildcard recipe
  `Programmed Circuit -1 -> Electronic Circuit` is available; its Programmed Circuit 0
  recipe accepts `Any LV Circuit` (placeholder, skipped), `Integrated Logic Circuit` (no
  recipe in the dump, raw missing), `Electronic Circuit` (loop back to asked item), plus
  other circuits. Adopting `Integrated Logic Circuit` gives exactly 2 table steps and
  `Missing: 1 Integrated Logic Circuit`; neither step has a tool slot, so no tools are
  needed. `Microprocessor`/`Basic Electronic Circuit` are also raw-unavailable circuits,
  but the recipe alternative order selects `Integrated Logic Circuit` first.
- **G2/G3/G4:** The assembler exists in all three. Its 11 sensor-card recipes need one
  card + free Programmed Circuit 1; the cards have no recipe in the dump (raw missing).
  The cheapest output-1 card is `Counter Sensor Location Card` (1 step -> 1 Electronic
  Circuit, missing 1 card); the other card recipes output 2 or 3 circuits and therefore
  offer no lower missing total. No tool or fluid is needed; G4's stock tools are irrelevant.
  The main table route still needs a much larger missing set, so the one-step assembler
  plan wins.

## Electronic Circuit, by machine

### G1 — possible=false, problem=NONE, 2 steps, 12 ms

```text
1x -> Programmed Circuit 0 [mesa] used=1x Integrated Logic Circuit
1x -> Electronic Circuit [mesa] used=1x Programmed Circuit 0
MISSING 1x Integrated Logic Circuit
TAKEN -
LEFT 1x Electronic Circuit
TOOLS []
```

Recipe check: the Programmed Circuit 0 recipe is `mesa 43592*1` with accepted alternatives
`Electronic Circuit`, `Any LV Circuit`, `Integrated Logic Circuit`, `Microprocessor`,
`Basic Electronic Circuit`; the plan selects Integrated Logic Circuit (number 4468, no
recipe). The second recipe is `mesa 4466*1` from the wildcard programmed-circuit row; both
are table steps with no tool slots. With the one missing integrated circuit supplied, the
first step yields 1 Programmed Circuit 0 and the second yields 1 Electronic Circuit; the
`LEFT` entry is the usual partial-plan hypothetical target.

### G2 — possible=false, problem=NONE, 1 step, 5 ms

```text
1x -> Electronic Circuit [assembler] used=1x Counter Sensor Location Card tools=1
MISSING 1x Counter Sensor Location Card
TAKEN -
LEFT 1x Electronic Circuit
TOOLS []
```

The assembler recipe is `4466*1` from `Counter Sensor Location Card` with kept free
`Programmed Circuit 1` (`tools=1` is not a missing or crafted circuit). One card yields one
circuit; the card has no recipe in the dump, so it is the only missing raw item.

### G3 — possible=false, problem=NONE, 1 step, 4 ms

```text
1x -> Electronic Circuit [assembler] used=1x Counter Sensor Location Card tools=1
MISSING 1x Counter Sensor Location Card
TAKEN -
LEFT 1x Electronic Circuit
TOOLS []
```

G3 has an assembler; identical amounts and free-circuited kept tool.

### G4 — possible=false, problem=NONE, 1 step, 4 ms

```text
1x -> Electronic Circuit [assembler] used=1x Counter Sensor Location Card tools=1
MISSING 1x Counter Sensor Location Card
TAKEN -
LEFT 1x Electronic Circuit
TOOLS []
```

G4 has the same assembler recipe and does not use or need any stock tool.

## Line-by-line check summary

| Target | Net | Possible | Problem | Steps | Missing | Tool outcome | Stock conservation check |
|---|---|---:|---|---:|---|---|---|
| Vacuum Tube | G1 | false | NONE | 23 | 1 Glass Tube | 5 tools crafted from stock, 0 taken, 0 missing | TAKEN matches every table input; only extra is 1 Red Alloy Bolt from the 2-output bolt recipe |
| Vacuum Tube | G2 | false | NONE | 17 | 144 mB molten.brass + 576 mB molten.steel | Hammer/File/Saw crafted once, returned | 4 silver ingots -> 4 plates, 2 copper -> 4 wires -> 4 fine wires (2 used, 2 left), 2 planks -> 4 sticks (1 left) |
| Vacuum Tube | G3 | false | NONE | 24 | 1 Mold (Ball) | 5 tools crafted once, returned | Same 2-log->4-plank->4-stick table path; bender 4 foil leaves 2 foil; no fluid solidifier so Mold is raw-to-network missing |
| Vacuum Tube | G4 | false | NONE | 10 | 144 mB molten.brass + 576 mB molten.steel | Hammer/File/Saw taken from stock once, returned; 0 crafted | 2 copper -> 4 wires -> 4 fine wires (2 left), 2 steel rods used in target, 1 red alloy bolt extra |
| Electronic Circuit | G1 | false | NONE | 2 | 1 Integrated Logic Circuit | none needed/used | table wildcard -> Programmed Circuit 0 -> Electronic Circuit; no tool slots |
| Electronic Circuit | G2 | false | NONE | 1 | 1 Counter Sensor Location Card | free Programmed Circuit 1 in assembler; no tools | 1 card -> 1 circuit (partial target) |
| Electronic Circuit | G3 | false | NONE | 1 | 1 Counter Sensor Location Card | free Programmed Circuit 1 in assembler; no tools | same |
| Electronic Circuit | G4 | false | NONE | 1 | 1 Counter Sensor Location Card | free Programmed Circuit 1 in assembler; no tools | same |

No listed step invents an item: every produced quantity is a multiple of the stored recipe's
output count, every consumed quantity is its slot count times the run count, table tool
slots are satisfied by the named tools (with their `toolUses`), machine kept tools are the
free circuit or the specified mould/shape, and all missing entries are real raw items or
real absent fluids, never a pack placeholder such as `dreamcraft:CircuitLV` or
`Any LV Circuit`. The only deliberate overproduction is where a recipe's output count is
indivisible (2 Red Alloy Bolts per bolt recipe; 2/4/8 fine wires per wiremill run; 2 sticks
per lathe/table run; 2 Copper Foil from a 1-plate table run), shown in `LEFT`.
