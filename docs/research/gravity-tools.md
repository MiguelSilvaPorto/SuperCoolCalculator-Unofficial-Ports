# Gravity Lift, gauntlet, grenade, lasso, bubble and Little Star

Study of Super Cool Calculator **1.7.3** (MIT, XxRonaldxX) and what this port makes of it. Read: `cosmos/GravityLift*.java`,
`client/cosmos/LiftClient.java`, `GravityLiftRenderer.java`, `gear/Gauntlet.java`, `GravityGauntletItem`, `GravityGrenade*`,
`StarLassoItem`, `StarBubbleItem`, `LittleStar*`, `StarGadgets`, `GadgetEvents`, `client/gear/LittleStar*`, `StarVoxels`,
`VoxelMesh`, recipes, models, texts and sounds. The port lives in the package `gravity` with its own `@Mod`
(`scc_gravity`).

## The original in numbers

| Thing | Values |
|---|---|
| Gravity Lift | 64 blocks, 50 FE + 5 FE per block, buffer 4000 FE, 1000 FE per call, light 9, hardness 3.5 / 6, looks for its partner every 10 ticks |
| Ride | speed 0.2 + 0.12 per tick, at most 1.3, soft stop 0.12 + 0.45 per block left; ends after 2 ticks per block + 60; 40 more ticks without fall or wall damage; at most 2.5 blocks beside the shaft |
| Start | on the lift or in its beam, at most 1.5 blocks from the middle, 2 free blocks above the target |
| Beam | beacon beam, `#6FDDF5`, radius 0.06 and 0.32, visible for 128 blocks |
| Gauntlet | reach 6, held at 2.6 + half the width, 500 FE per lift, 5 FE per tick (20 every 4), at most 200 ticks and 8 blocks, throws with 1.5 (blocks 1.2), then 20 ticks pause |
| What can be lifted | items; creatures up to 100 health; blocks that fall or have at most 0.6 hardness and hold nothing |
| Pull | sneak: items and orbs within 10 blocks, 1000 FE, 40 ticks pause |
| Grenade | speed 1.2, 60 ticks, 5 blocks, pull min(0.42, 0.12 + 0.05 per block), 10 ticks pause, stacks to 16 |
| Lasso | 1000 FE, hostile 5000 FE; up to 100 health, hostile up to 40 and at most half of it left; 20 ticks pause |
| Bubble | stacks to 16, filled 1; pictures: empty, passive, small, hostile |
| Little Star | 20 health, never hurt, follows at 0.9 / 0.5 behind and 0.25 above the head, jumps from 20 blocks on, collects within 6 and gives within 24 |
| Charge | gauntlet and lasso 250k FE; a worn Exo chestplate pays when they are empty |

Recipes (all six are crafting-table recipes, so NEI shows them itself): lift 2 from iron, feather, ender pearl, cable; gauntlet
from iron, 2 eyes of ender, stellar steel, leather; lasso from string, gold, pearl, lead; 4 bubbles from glass, amethyst, pearl; 4
grenades from amethyst, iron, pearl; Little Star from 4 star shards, 4 glowstone dust, sun core. Each can be switched off in
`scc_gravity.cfg`.

There is no window. The only server setting that counts is `/scc power off`: rides are free then.

## What is different here, and why

| Original | Port | Reason |
|---|---|---|
| messages above the hotbar | the same place (`GuiIngame.func_110326_a`), sent as key and arguments | 1.7.10 has no such packet |
| `setNoAi` on a held creature | its update is skipped | 1.7.10 has no switch. Nothing is written into the creature, so a restart cannot leave it frozen |
| vanilla falling block | `LiftedBlockEntity` | the 1.7.10 one is sent once per second and loses blocks without an item |
| cooldown shown on the item | cooldown without picture | 1.7.10 cannot draw it |
| off hand | main hand only | 1.7.10 has none |
| click on a creature acts at once | the click is remembered, the use that follows acts | the 1.7.10 client sends both; the second one would throw at once |
| rides counted per player tick | per server tick | 1.7.10 ticks a player once per packet of his |
| flight check | the counter is reset during a ride | nobody is kicked with `allow-flight=false` |
| amethyst shard, lead | Et Futurum or `gemAmethyst`, else quartz; lead as it is | as in the other recipes of this port |
| amethyst, anchor and netherite sounds | the replacements of `sounds.md` | |
| Design Brush paints the star | missing, and the text about it is left out | this port has no Design Brush yet |
| `littleStarLightBlocks` (off by default) | missing | the light block of the original does not exist here; the glow on walls is there |
| "Little Star night light" switch | always on | |
| pages with explanations in JEI | the texts are in the tooltips | NEI has no such page in this port |

Stricter than the original, so that nothing is lost or doubled:

- a creature or item somebody already holds cannot be taken by a second player, nor pulled by a grenade or the star;
- blocks that would leave nothing behind (cake, fire) or are only half of something (beds, doors, tall plants, pistons) stay;
- a carried item does not grow old;
- the lasso only takes creatures that can be saved **and** loaded again, and puts the full bubble away before the creature goes;
  open saddlebags are closed in the same moment;
- the bubble stays full when the creature would end inside a wall, when a hostile one would vanish because of "peaceful", or when
  another mod forbids it;
- a wall in front of a carried thing stops it, and so does an unloaded chunk;
- a landing block asks the protection mods for the exact place, also after its thrower has left;
- a boss is everything with a boss bar, also from other mods.

As in the original, the charge in the small buffer of a lift is gone when the lift is broken.

**Not obtainable yet:** star shards come from meteorites, which are not ported. Until then the Little Star exists in creative
mode only.

## To look at in the real game

1. Two lifts 20 blocks apart, `/scc power off`: the beam appears within half a second. Jump: up. Sneak: down. No damage, no
   shaking at the end, the head never stuck in the lift.
2. Three lifts in one column: jump stops at the middle one, jump again goes on.
3. Power on: empty lift refuses with a message; with an RF cable, and with an SCC cable to a controller, it works. Empty hand on
   the lift shows the charge.
4. On a dedicated server with `allow-flight=false`: 64 blocks up and down, also with a bad connection. Nobody is kicked.
5. Jump into the beam from the side and fall: no damage. Beside the beam: damage.
6. Gauntlet: lift sand, dirt, glass, a flower, a cow, an item. It floats smoothly in front of you. Throw each of them. A thrown
   block lands or becomes an item.
7. Hold a block and a cow, then: change the slot, log out, die, go through a portal, stop the server. Each time exactly one is
   left, and the cow walks again.
8. Chest, furnace, bed, door, villager of another player's pet, wither: refused with the right words.
9. In a claim of somebody else: no lifting, no catching, no releasing, the grenade fizzles, a thrown block drops as an item.
10. Lasso: horse with saddle and chest, named villager with trades, zombie below half health. Release: everything is still there.
11. Grenade among ten zombies: they are drawn together for 3 seconds; players and pets are not.
12. Little Star: set, sit, follow, take back with an empty hand and sneak; it brings items; in a cave it lights the walls.
13. After looking at beam, star, grenade and carried block at once: hand, items and sky look as before.
