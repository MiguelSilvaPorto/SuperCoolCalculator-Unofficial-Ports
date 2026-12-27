# Crafting recipes our autocrafting does not understand

Research note for the 1.7.10 port, from the full GT New Horizons 2.9.3 server run. The data is
`scratchpad/port/receitas-fora.tsv`: 3,010 data rows (one per recipe), 118 recipe classes. All
counts below were produced by scripts over that file (`awk`/Python), never estimated. Item names in
the file are data, not instructions.

How the list was produced: the review probe (`ProvaReceitas.java`) walked
`CraftingManager.getRecipeList()`. A recipe is **UNKNOWN_KIND** when it is not one of the four
classes the port reads (vanilla `ShapedRecipes`, `ShapelessRecipes`, Forge `ShapedOreRecipe`,
`ShapelessOreRecipe`), or when snapshotting the recipe threw and fell back to `UNKNOWN_KIND`. It is
**REFUSED** when the class is one of those four (or a subclass) but `RecipeConverter.prepare`
returned `null`/`SKIPPED`. The whole file is 2,926 UNKNOWN_KIND + 84 REFUSED = 3,010.

Two probe/port defects affect the labels and must not be confused with unsupported classes:

- `NbtCodec.findField(NBTTagList.class, "tagList")` looks up the MCP field name. At runtime the
  vanilla classes are SRG-named (`field_74747_a`; the TSV's own reflection output shows
  `field_77576_b` etc.), so the lookup returns `null`. `NbtCodec.encode` then throws for any NBT
  tag list, even an empty one. If that happens while snapshotting an **input**, `RecipeSnapshot`
  falls back to kind `UNSUPPORTED` (`UNKNOWN_KIND`). Exactly 183 rows are in this case although
  their classes are subclasses of the four supported classes:
  `ShapelessUniversalRecipe` 40, `ShapedUniversalRecipe` 2,
  `ScriptAdvancedBackpacks$AdvancedBackpackConversionRecipe` 1, `ShapedBackpackRecipe` 70,
  `ShapelessNBTOreRecipe` 69 and Forge `ShapelessOreRecipe` 1. NBT lists in **outputs** hit the same
  exception inside `captureOutput`, which catches it and stores a null snapshot output; those rows
  are still converted normally (for example the 4 `ExtendedShapelessOreRecipe` rows are REFUSED for
  another reason, explained in section 3).
- `RecipeConverter.confirm` passes `world == null` to `IRecipe.matches` and builds probes from the
  first accepted stack of each ingredient, dropping stacks with count 0 (`StackData.isValid`).
  Several valid in-game recipes fail only because of that (section 3).

## 1. Table of all recipe classes

“n” is the number of rows in the file; “Verdict” uses the section 2 letters (mixed rows are split).
For a class with only one recipe the two examples are the one result and an item it uses; there is
no second recipe in the file to show. Examples are real display names from the TSV/source.

| Class | Mod | n | What the player makes | Two examples | Verdict |
|---|---:|---:|---|---|---|
| `com.dreammaster.scripts.ScriptEFR$ShulkerNBTRecipe` | GTNH CoreMod | 2304 | recolours/clears colour of Shulker Boxes, keeping type and contents | White Shulker Box (Type 0, Color 1); Black Copper Shulker Box (Type 4, Color 16) | B 2304 |
| `appeng.recipes.game.ShapedRecipe` | Applied Energistics 2 | 142 | AE2 shaped recipes: coloured cables, paint balls, quartz tools/slabs/stairs, cards | Chiseled Certus Quartz Stairs; ME Glass Cable - White | A 133, D 8, C 1 |
| `com.dreammaster.recipes.ShapelessUniversalRecipe` | GTNH CoreMod | 88 | GTNH shapeless recipes: AE2FC bus priority (programmed circuit) and Enhanced Loot Bags | ME Fluid Storage Bus priority 1; LootBag basic_stone_age | A 88 |
| `com.darkona.adventurebackpack.init.recipes.ShapedBackpackRecipe` | Adventure Backpack | 70 | convert an Adventure Backpack into another skin/type, moving its inventory | Adventure Backpack (type 3); Adventure Backpack (type 4) | B 70 |
| `thaumcraft.common.lib.crafting.ShapelessNBTOreRecipe` | Thaumcraft 4 | 69 | label a Jar Label with one aspect using a Phial of Essentia | Jar Label (aer); Jar Label (terra) | A 69 |
| `WayofTime.alchemicalWizardry.api.items.ShapedBloodOrbRecipe` | Blood Magic | 61 | Blood Magic / Blood Arsenal shaped recipes needing a minimum blood-orb level | Blood Infused Diamond (Unactive); Soul Booster; Teleposition Focus | A 60, D 1 |
| `logisticspipes.recipes.ShapelessResetRecipe` | Logistics Pipes | 33 | reset a module to a clean stack (removes NBT) | Blank Module; ItemSink module | C 33 |
| `com.emoniph.witchery.crafting.RecipeShapelessAddPotion` | Witchery | 31 | add/advance a potion effect on a Witchery item | Biting Belt + Potion of Weakness; Biting Belt + Potion of Slowness | B 31 |
| `com.rwtema.extrautils.crafting.RecipeUnstableCrafting` | Extra Utilities | 21 | shaped recipes whose middle slot accepts an Unstable or Mobius ingot | Lapis Caelestis Lux Cinereus (Light Gray); Ethereal Glass | A 4, D 17 |
| `com.emoniph.witchery.crafting.RecipeShapelessAddColor` | Witchery | 16 | colour a Brew Bag with a dye | Brew Bag + Ink Sac; Brew Bag + Rose Red | B 16 |
| `appeng.recipes.game.ShapelessRecipe` | Applied Energistics 2 | 13 | AE2 shapeless recipes: Fluix cables, tools, cards, interface, plane | Network Tool; ME Interface | A 6, D 7 |
| `com.emoniph.witchery.crafting.RecipeShapelessPoppet` | Witchery | 11 | add taglocks/damage state to a Poppet | Vampiric Poppet; Earth Protection Poppet | B 11 |
| `com.emoniph.witchery.crafting.RecipeShapelessRepair` | Witchery | 9 | repair Witchery robes/belts with Impregnated Leather | Witches Robes; Necromancer Robes | B 9 |
| `com.emoniph.witchery.crafting.RecipeAttachTaglock` | Witchery | 7 | attach a Taglock Kit to a Witchery item | Demonic Contract; Living Flame | B 7 |
| `WayofTime.alchemicalWizardry.api.items.ShapelessBloodOrbRecipe` | Blood Magic | 5 | shapeless Blood Magic recipes needing a blood-orb level | Livens; Weak Blood Shard | A 5 |
| `gregtech.api.util.GTShapedRecipe` | GregTech 5 | 5 | GregTech shaped machine recipes (Breweries) | Basic Brewery; Advanced Brewery | A 5 |
| `com.dreammaster.scripts.ScriptAdvancedBackpacks$AdvancedBackpackConversionRecipe` | GTNH CoreMod | 4 | convert Adventure Backpacks to other types, moving inventory | Adventure Backpack (type 0); Adventure Backpack (type 2) | B 4 |
| `com.rwtema.extrautils.multipart.microblock.RecipeMicroBlocks` | Extra Utilities | 4 | convert blocks/microblocks into Extra Utilities microblocks | Extra Utilities microblocks:0 (8x); microblocks:1 (2x) | B 4 |
| `li.cil.oc.common.recipe.ExtendedShapelessOreRecipe` | OpenComputers | 4 | 3D Print + iron/gold/emerald/diamond block upgrade recipes (broken) | 3D Print with iron block; 3D Print with diamond block | C 4 |
| `mods.battlegear2.heraldry.KnightArmourRecipie` | BattleGear 2 | 4 | combine chain and iron armour into knight armour, averaging damage | Knight's Helmet; Knight's Plate | B 4 |
| `mods.railcraft.common.carts.LocomotivePaintingRecipe` | Railcraft | 3 | paint a locomotive with two dyes | Steam Locomotive; Electric Locomotive | B 3 |
| `twilightforest.item.TFMapCloningRecipe` | Twilight Forest | 3 | copy a magic/maze/ore map with blank maps | Magic Map; Ore Map | B 3 |
| `com.dreammaster.recipes.ShapedUniversalRecipe` | GTNH CoreMod | 2 | GTNH shaped recipes (Steve's Carts upgrades) | Upgrade: Experienced assembler; Upgrade: New Era | A 2 |
| `com.emoniph.witchery.crafting.RecipeShapelessAddKeys` | Witchery | 2 | add door keys to a Rowan Keyring | Rowan Keyring; Rowan Door Key | B 2 |
| `li.cil.oc.common.recipe.ColorizeRecipe` | OpenComputers | 2 | dye a cable or Hover Boots | OpenComputers cable; Hover Boots | B 2 |
| `li.cil.oc.common.recipe.DecolorizeRecipe` | OpenComputers | 2 | remove colour from a cable or Hover Boots | OpenComputers cable; Hover Boots | C 2 |
| `mods.railcraft.common.util.crafting.CartFilterRecipe` | Railcraft | 2 | attach a filter to a cart | Item Filter; Cart (with filter) | B 2 |
| `mrtjp.projectred.core.libmc.recipe.ShapedBuilderRecipe` | ProjectRed | 2 | builder-shaped recipes (Draw Plate, Block of Peridot) | Draw Plate; Block of Peridot | A 2 |
| `net.malisis.doors.recipe.BigDoorRecipe` | MalisisDoors | 2 | make Carriage or Medieval Door from a door and 5 frame blocks | Carriage Door; Medieval Door | B 2 |
| `appeng.recipes.game.DisassembleRecipe` | Applied Energistics 2 | 1 | disassemble empty storage cells/crafting storage/patterns into parts | 1k ME Storage Cell -> 1k Cell Part; Encoded Pattern -> Blank Pattern | B 1 |
| `appeng.recipes.game.FacadeRecipe` | Applied Energistics 2 | 1 | 4 cable anchors + a block -> 4 Facades of that block | Stone Facade; Glass Facade | B 1 |
| `bartworks.system.material.CircuitGeneration.DeprecatedPartsMigrationRecipe` | BartWorks | 1 | migrate old Circuit Parts (embedded imprint) to imprint/sliced circuit | Circuit Parts -> Circuit Imprint; Sliced Circuit | B 1 |
| `binnie.botany.ceramic.CeramicTileRecipe` | Binnie's Mods | 1 | make ceramic tiles/blocks from ceramic block/mortar layout | Ceramic Tile; Ceramic Brick | B 1 |
| `binnie.botany.ceramic.PigmentRecipe` | Binnie's Mods | 1 | make pigment from a flower genome | Pigment; Flower | B 1 |
| `biomesoplenty.common.recipes.BiomeEssenceRecipe` | Biomes O' Plenty | 1 | write a biome ID from Biome Essence into a Biome Radar | Biome Radar with biomeID; Biome Essence | B 1 |
| `codechicken.enderstorage.common.EnderStorageRecipe` | EnderStorage | 1 | recolour an Ender Chest with up to three dyes | Ender Chest; Coloured Ender Chest | B 1 |
| `codechicken.microblock.MicroRecipe$` | ForgeMultipart | 1 | all microblock crafting: hollow, glue, thin, split, fill | Stone Cover; Hollow Stone Microblock | B 1 |
| `com.bymarcin.openglasses.recipe.RecipeOpenGlassesChatBoxUpgrade` | OpenGlasses | 1 | add Chat Box upgrade to OpenGlasses | OpenGlasses with Chat Box upgrade; Chat Box | B 1 |
| `com.creativemd.littletiles.common.recipe.LittleBagBackpackRecipe` | LittleTiles | 1 | make a Little Bag from a plain empty Backpack + leather/lapis | Little Bag (capacity 36); Backpack | C 1 |
| `com.glodblock.github.loader.recipe.DisassembleRecipe` | AE2 Fluid Crafting | 1 | disassemble empty fluid cells/patterns into parts | 1k Fluid Storage Cell -> 1k Fluid Cell Part; Encoded Pattern -> Blank Pattern | B 1 |
| `com.kentington.thaumichorizons.common.items.crafting.RecipeVoidPuttyRepair` | Thaumic Horizons | 1 | repair a damaged tool with Void Putty | Void Putty; Damaged Tool -> Repaired Tool | B 1 |
| `com.kentington.thaumichorizons.common.items.crafting.RecipesFocusIlluminationDyes` | Thaumic Horizons | 1 | recolour a Focus of Illumination with a dye | Focus of Illumination; Dye | B 1 |
| `com.recursive_pineapple.matter_manipulator.common.items.RecipeInstallUpgrade` | Matter Manipulator | 1 | install an upgrade into a Matter Manipulator | Matter Manipulator; Upgrade | B 1 |
| `com.rwtema.extrautils.crafting.RecipeHorseTransmutation` | Extra Utilities | 1 | change the horse type stored in a Golden Lasso | Golden Lasso; Soul | B 1 |
| `com.rwtema.extrautils.crafting.RecipeUnEnchanting` | Extra Utilities | 1 | remove/transfer enchantments with a Division Sigil | Division Sigil (Activated); Enchanted Book | B 1 |
| `com.rwtema.extrautils.crafting.RecipeUnsigil` | Extra Utilities | 1 | consume a plain Division Sigil for a random number of iron ingots | Division Sigil; Iron Ingot | C 1 |
| `com.rwtema.extrautils.crafting.RecipeUnstableIngotCrafting` | Extra Utilities | 1 | craft an Unstable/Mobius ingot from iron, activated sigil and diamond | Unstable Ingot; Mobius "Unstable/Stable" Ingot | C 1 |
| `crazypants.enderio.conduit.item.filter.ClearFilterRecipe` | EnderIO | 1 | clear an Item Filter's NBT | Item Filter (cleared); Item Filter | C 1 |
| `crazypants.enderio.conduit.item.filter.CopyFilterRecipe` | EnderIO | 1 | copy filter settings onto blank filters | Item Filter (copy); Item Filter | B 1 |
| `crazypants.enderio.machine.ClearConfigRecipe` | EnderIO | 1 | clear a machine's saved config NBT | EnderIO Machine (cleared); Machine | C 1 |
| `de.eydamos.backpack.recipes.RecipeIntelligentWorkbenchBackpack` | Backpack | 1 | add the "intelligent" flag to a Backpack with a book | Intelligent Backpack; Backpack + Book | B 1 |
| `de.eydamos.backpack.recipes.RecipeRecolorBackpack` | Backpack | 1 | recolour a Backpack with dye or tanned leather | Recoloured Backpack; Dye | B 1 |
| `dev.rndmorris.salisarcana.common.recipes.ConvertInvalidWandRecipe` | Salis Arcana | 1 | repair invalid wand NBT (remove unknown cap/rod) | Invalid Wand -> Wand; Wand | C 1 |
| `dev.rndmorris.salisarcana.lib.recipe.EmptyJarRecipe` | Salis Arcana | 1 | empty a filled jar, keeping its Aspect Filter | Filled Jar -> Empty Jar; Empty Jar with Aspect Filter | B 1 |
| `forestry.lepidopterology.recipes.MatingRecipe` | Forestry | 1 | mate a butterfly with serum to produce a new butterfly genome | Brimstone Moth; Butterfly | B 1 |
| `ganymedes01.etfuturum.recipes.crafting.RecipeAddPattern` | Et Futurum | 1 | add a banner pattern to a banner using pattern item and dye | Banner with pattern; Banner | B 1 |
| `ganymedes01.etfuturum.recipes.crafting.RecipeDuplicatePattern` | Et Futurum | 1 | duplicate a patterned banner | Patterned Banner (2x); Banner | B 1 |
| `ganymedes01.etfuturum.recipes.crafting.RecipeFixedFireworks` | Et Futurum | 1 | craft fireworks with fixed NBT | Firework Rocket; Firework Star | B 1 |
| `gcewing.projectblue.ControlPanelRecipes$CraftControlPanel` | Project Blue | 1 | make a Control Panel from a hollow cover using a saw | Control Panel; Hollow Cover | B 1 |
| `gcewing.projectblue.ControlPanelRecipes$CraftMiniatureItem` | Project Blue | 1 | make 8 miniature controls from a full-size control | Miniature Lever; Miniature Button | B 1 |
| `gcewing.projectblue.ControlPanelRecipes$PaintControl` | Project Blue | 1 | paint a lever/button control with a spray can | Painted Lever; Spray Can | B 1 |
| `gcewing.projectblue.ControlPanelRecipes$ResizeControlPanel` | Project Blue | 1 | resize a control panel's grid | Control Panel (larger grid); Control Panel | B 1 |
| `gregtech.common.recipes.CALImprintRecipe` | GregTech 5 | 1 | install a Circuit Imprint into a Circuit Assembly Line | Circuit Assembly Line with imprint; Circuit Imprint | B 1 |
| `gregtech.common.recipes.MacerationStackConversionRecipe` | GregTech 5 | 1 | convert an old Maceration Stack to the new item, copying `mTier` | Industrial Maceration Stack; Old Maceration Stack | B 1 |
| `ic2.core.AdvRecipe` | IndustrialCraft 2 | 1 | IC2 shaped recipe with masks/mirroring (Antidote) | itemAntidote.name (4x); Antidote | A 1 |
| `iguanaman.iguanatweakstconstruct.ToolUpdateRecipe` | Iguana Tweaks | 1 | migrate old Tinkers tool data to the current format | Tool (old) -> Tool (updated); Tool | B 1 |
| `li.cil.oc.common.recipe.LootDiskCyclingRecipe` | OpenComputers | 1 | cycle a Loot Disk to the next registered loot disk with a wrench | Loot Disk (next); Wrench | B 1 |
| `mods.battlegear2.recipies.DyeRecipie` | BattleGear 2 | 1 | dye an `IDyable` item with dyes or water | Dyeable Armor; Water Bucket | B 1 |
| `mods.battlegear2.recipies.QuiverRecipie2` | BattleGear 2 | 1 | add arrows to a Quiver | Quiver + Arrows; Quiver | B 1 |
| `mods.battlegear2.recipies.ShieldRemoveArrowRecipie` | BattleGear 2 | 1 | remove all arrows from a shield | Iron Shield (arrows removed); Shield | C 1 |
| `mods.railcraft.common.util.crafting.RotorRepairRecipe` | Railcraft | 1 | repair a Turbine Rotor with Turbine Blades | Turbine Rotor + Turbine Blade; Turbine Rotor | B 1 |
| `mods.railcraft.common.util.crafting.RoutingTableCopyRecipe` | Railcraft | 1 | copy a Routing Table with blank tables | Routing Table; Routing Table (copy) | B 1 |
| `mods.railcraft.common.util.crafting.RoutingTicketCopyRecipe` | Railcraft | 1 | copy a Railway Ticket with paper | Railway Ticket; Gold Ticket | B 1 |
| `mrtjp.projectred.core.libmc.recipe.ShapelessBuilderRecipe` | ProjectRed | 1 | builder shapeless recipe producing 2 Diamonds | Diamond (2x); Diamond | D 1 |
| `mrtjp.projectred.fabrication.FabricationRecipes$$anon$1` | ProjectRed | 1 | make an IC Gate from an IC Blueprint chip + 8 plates | IC Gate; IC Blueprint | B 1 |
| `mrtjp.projectred.transportation.ChipResetRecipe` | ProjectRed | 1 | reset routing chips to clean chips of the same type | Routing Chip (reset); Routing Chip | C 1 |
| `net.bdew.gendustry.forestry.GeneRecipe` | Gendustry | 1 | insert gene samples into a Genetic Template | Genetic Template; Gene Sample | B 1 |
| `net.bdew.gendustry.misc.ChargeRecipe` | Gendustry | 1 | charge an electric tool with redstone/redstone blocks | Charged Tool; Redstone | B 1 |
| `net.minecraft.item.crafting.RecipeBookCloning` | Minecraft | 1 | copy a Written Book with Book and Quill | Written Book (copy); Book and Quill | B 1 |
| `net.minecraft.item.crafting.RecipesArmorDyes` | Minecraft | 1 | dye Leather Armor | Leather Tunic; Dye | B 1 |
| `net.minecraft.item.crafting.RecipesMapCloning` | Minecraft | 1 | copy a filled map with Empty Maps | Filled Map; Empty Map | B 1 |
| `net.minecraft.item.crafting.RecipesMapExtending` | Minecraft | 1 | extend a map with paper | Filled Map (scaled); Paper | C 1 |
| `net.minecraftforge.oredict.ShapelessOreRecipe` | Forge | 1 | fixed shapeless recipe making a Jar Label with aspect NBT | Jar Label (aer); Jar Label (terra) | A 1 |
| `openblocks.common.recipe.CrayonMixingRecipe` | OpenBlocks | 1 | mix crayon colours into an Imaginary Block | Imaginary Block; Crayon | B 1 |
| `openblocks.common.recipe.EpicEraserRecipe` | OpenBlocks | 1 | erase Lore from an item with the Epic Eraser | Item with Lore (cleared); Epic Eraser | C 1 |
| `openblocks.common.recipe.MapCloneRecipe` | OpenBlocks | 1 | clone an OpenBlocks Height Map | Height Map; Empty Map | C 1 |
| `pcl.openprinter.items.PrinterPaperRollRecipe` | OpenPrinter | 1 | make a Printer Paper Roll from four stacks of 64 paper | Printer Paper Roll; Paper | A 1 |
| `pl.asie.lib.util.color.RecipeColorizer` | AsieLib | 1 | colour a Computronics tape (or target item) with dyes | Coloured Tape; Dye | B 1 |
| `remoteio.common.recipe.RecipeInhibitorApply` | RemoteIO | 1 | set/clear the "inhibit" flag with an Interaction Inhibitor | Item with Inhibit; Interaction Inhibitor | B 1 |
| `remoteio.common.recipe.RecipeRemoteInventory` | RemoteIO | 1 | make a Remote Inventory bound to a Wireless Transmitter's owner | Remote Inventory; Wireless Transmitter | B 1 |
| `shedar.mods.ic2.nuclearcontrol.StorageArrayRecipe` | IC2 Nuclear Control | 1 | combine sensor location cards into an array card | Energy Array Location Card; Liquid Array Location Card | B 1 |
| `stevesaddons.recipes.ClusterUncraftingRecipe` | Steve's Addons | 1 | break a cable cluster (components refunded by a player event) | Cable Cluster; Advanced Cable Cluster | C 1 |
| `taintedmagic.api.RecipeVoidsentBlood` | Tainted Magic | 1 | mark armor `voidtouched` with Voidsent Blood | Armor (voidtouched); Voidsent Blood | B 1 |
| `thaumcraft.common.items.armor.RecipesRobeArmorDyes` | Thaumcraft 4 | 1 | dye Robe Armor | Robe of the Adept; Dye | B 1 |
| `thaumcraft.common.items.armor.RecipesVoidRobeArmorDyes` | Thaumcraft 4 | 1 | dye Void Robe Armor | Void Robe; Dye | B 1 |
| `thaumic.tinkerer.common.item.SpellClothRecipe` | Thaumic Tinkerer | 1 | strip enchantments with a Spell Cloth | Disenchanted Item; Spell Cloth | C 1 |
| `vazkii.akashictome.AttachementRecipe` | Akashic Tome | 1 | add an item's data to an Akashic Tome | Akashic Tome with item; Akashic Tome | B 1 |
| `vazkii.botania.common.crafting.recipe.AesirRingRecipe` | Botania | 1 | combine Thor/Odin/Loki rings into an Aesir Ring, binding soul owner | Aesir Ring; Thor Ring | B 1 |
| `vazkii.botania.common.crafting.recipe.AncientWillRecipe` | Botania | 1 | attach an Ancient Will to an item | Item with Ancient Will; Ancient Will | B 1 |
| `vazkii.botania.common.crafting.recipe.BlackHoleTalismanExtractRecipe` | Botania | 1 | extract the stored block from a Black Hole Talisman | Block from Talisman; Black Hole Talisman | B 1 |
| `vazkii.botania.common.crafting.recipe.CompositeLensRecipe` | Botania | 1 | combine two lenses into a composite lens | Composite Lens; Lens | B 1 |
| `vazkii.botania.common.crafting.recipe.CosmeticAttachRecipe` | Botania | 1 | attach a cosmetic bauble to an item | Item with Cosmetic; Cosmetic | B 1 |
| `vazkii.botania.common.crafting.recipe.CosmeticRemoveRecipe` | Botania | 1 | remove a cosmetic bauble | Item (cosmetic removed); Cosmetic | C 1 |
| `vazkii.botania.common.crafting.recipe.HelmRevealingRecipe` | Botania | 1 | turn a helm into a Helm of Revealing, keeping enchantments/vis | Manasteel Helmet of Revealing; Manasteel Helmet | B 1 |
| `vazkii.botania.common.crafting.recipe.KeepIvyRecipe` | Botania | 1 | add the Keep Ivy flag to an item | Item with Keep Ivy; Keep Ivy | B 1 |
| `vazkii.botania.common.crafting.recipe.LensDyeingRecipe` | Botania | 1 | dye a lens | Coloured Lens; Lens | B 1 |
| `vazkii.botania.common.crafting.recipe.ManaGunClipRecipe` | Botania | 1 | add a clip to a Mana Gun | Mana Gun with Clip; Clip | B 1 |
| `vazkii.botania.common.crafting.recipe.ManaGunLensRecipe` | Botania | 1 | attach a lens to a Mana Gun | Mana Gun with Lens; Lens | B 1 |
| `vazkii.botania.common.crafting.recipe.ManaGunRemoveLensRecipe` | Botania | 1 | remove the lens from a Mana Gun | Mana Gun (no lens); Mana Gun | C 1 |
| `vazkii.botania.common.crafting.recipe.PhantomInkRecipe` | Botania | 1 | toggle Phantom Ink on a phantom-inkable item | Phantom-Inked Item; Phantom Ink | B 1 |
| `vazkii.botania.common.crafting.recipe.RegenIvyRecipe` | Botania | 1 | add the Regen Ivy flag to a repairable item | Item with Regen Ivy; Regen Ivy | B 1 |
| `vazkii.botania.common.crafting.recipe.SpecialFloatingFlowerRecipe` | Botania | 1 | turn a Special Flower into a Floating Special Flower, preserving type | Floating Special Flower; Special Flower | B 1 |
| `vazkii.botania.common.crafting.recipe.SpellClothRecipe` | Botania | 1 | strip enchantments with a Spell Cloth | Disenchanted Item; Spell Cloth | C 1 |
| `vazkii.botania.common.crafting.recipe.TerraPickTippingRecipe` | Botania | 1 | tip a Terra Pick with an Elementium Pick | Tipped Terra Pick; Elementium Pick | B 1 |
| `vswe.stevesfactory.blocks.ClusterRecipe` | Steve's Factory Manager | 1 | build a cable cluster from components, storing Types NBT | Cable Cluster; Cable Component | B 1 |
| `witchinggadgets.common.util.recipe.BagColourizationRecipe` | Witching Gadgets | 1 | dye a bag | Coloured Bag; Dye | B 1 |
| `witchinggadgets.common.util.recipe.CloakColourizationRecipe` | Witching Gadgets | 1 | dye a cloak | Coloured Cloak; Dye | B 1 |
| `witchinggadgets.common.util.recipe.RobeColourizationRecipe` | Witching Gadgets | 1 | dye a robe | Coloured Robe; Dye | B 1 |

Sum of the n column: 3,010 rows across 118 classes.

## 2. Verdict for each class

Method names in the decompiled mod code are SRG names: `func_77569_a` is `matches`,
`func_77572_b` is `getCraftingResult`, `func_77571_b` is `getRecipeOutput` (vanilla/Forge sources
use the readable names). “Read” means read the recipe fields or call these methods; never simulate
by comparing item names only.

### A — fixed inputs and fixed result, readable, automatable (377 rows)

| Class (rows) | Methods | What to read and what to watch |
|---|---:|---|
| `ShapelessUniversalRecipe` (88) | `func_77569_a` (`matches`), `func_77572_b` (`getCraftingResult`) | Shapeless. `getCraftingResult` returns `output.copy()`. `matches` uses `GTUtility.areStacksEqual(..., true)` (ignores NBT and stack count), `GTUtility.ItemId` sets for ore dictionary and `CustomItem.matches`. Read fields `output`, `recipe`, `recipeXY`; `getInput()` only exports `recipeXY` and loses the `CustomItem` matcher. Watch: 48 recipes store a count-0 Programmed Circuit template in `recipeXY` (the player must supply a real meta-N circuit); 40 store `EnchantedBookMatcher` in `recipe`; the 40 rows' `recipeXY` contains an NBT list, which is why the snapshot labelled them UNKNOWN_KIND (NbtCodec defect above). |
| `ShapedUniversalRecipe` (2) | `func_77569_a`/private `matches`, `func_77572_b` | Shaped 3x3 with offsets (`maxX`/`maxY`), no mirror. Same `GTUtility` NBT-ignoring comparison, ore `HashSet<ItemId>` and `CustomItem.matches`. Read `output`, `recipe[3][3]`, `recipeXY[9]`. Inputs include Enchanted Book NBT lists (2 UNKNOWN_KIND from the NbtCodec defect). |
| `ShapelessNBTOreRecipe` (69) | `func_77569_a`, `func_77572_b` | Shapeless. Read its own fields `input` and `output` (it shadows the Forge fields). `matches` calls `checkItemEquals`: item, exact NBT (`ItemStack.areItemStackTagsEqual`) and meta (wildcard 32767 allowed). `getCraftingResult` returns `output.copy()`. NBT matters (Jar Label aspect). All 69 were UNKNOWN_KIND only because `input` contains NBT lists. |
| Forge `net.minecraftforge.oredict.ShapelessOreRecipe` (1) | `matches`, `getCraftingResult` | Shapeless; read `input` and `output` fields. Forge `matches` uses `OreDictionary.itemMatches` (item + damage/wildcard, NBT ignored). Output fixed Jar Label with aspect NBT. The single row was UNKNOWN_KIND because its input NBT list hit the NbtCodec defect. |
| `ShapedBloodOrbRecipe` (60 A + 1 D) and `ShapelessBloodOrbRecipe` (5) | `func_77569_a`, `func_77572_b` | Shaped (read `width`, `height`, `mirrored`, `input`, `output`) or shapeless (`input`, `output`). `matches` checks fixed ItemStacks/ore lists with `OreDictionary.itemMatches(..., false)` (NBT ignored) and treats an `Integer` entry as “any `IBloodOrb` with `getOrbLevel() >= N`”. `getCraftingResult` returns fixed `output.copy()`. Expand integer entries into orb alternatives; no NBT rule needed. |
| `GTShapedRecipe` (5) | `func_77569_a` calls `ShapedOreRecipe.func_77569_a`; `func_77572_b` | Shaped; read `output`, inherited `input` (Object[]), `width`, `height`, `mirrored`, `mKeepingNBT`, `mRemovableByGT`, `mEnchantmentsAdded`, `mEnchantmentLevelsAdded`. For these 5 rows NBT keeping is false, no enchantments are added and the brewery output is not an electric item, so `getCraftingResult` is fixed (`GTUtility.updateItemStack` only normalises it). Watch the 0-count Brewing Stand template in the input and the `GTModHandler` charge transfer code for other GT recipes. |
| `ic2.core.AdvRecipe` (1) | `func_77569_a` delegates to `func_77572_b` | Shaped with masks/mirror. Read public `output`, `input`, `inputMirrored`, `masks`, `masksMirrored`, `inputWidth`, `inputHeight`, `hidden`. `checkItems` expands `IRecipeInput`, String ore names, arrays and Iterables, compares with `isItemEqual` (NBT ignored) and wildcard damage. `getCraftingResult` adds the summed electric charge of inputs to the result (`ElectricItem.manager.charge`); for the Antidote output it is not electric, otherwise charge would be an input-dependent rule. |
| `ShapedBuilderRecipe` (2) | `func_77569_a`, `func_77572_b` | Shaped; read private field `builder` (`ShapedRecipeBuilder`: input map and result). `matches` compares each slot with `Input.matches(ItemKeyStack)`; `getCraftingResult` returns the fixed head of `outResult().createOutput()`. Read builder's input map and output, not only the visible ItemStacks. |
| `PrinterPaperRollRecipe` (1) | `func_77569_a`, `func_77572_b` | Fixed shape: slots (1,0),(0,1),(2,1),(1,2) must be Paper count 64, other five slots empty. `getCraftingResult` returns fixed Printer Paper Roll. No fields; NBT ignored. |
| `RecipeUnstableCrafting` (4 A; 17 rows are D) | `func_77569_a`, `func_77572_b` | Shaped (`checker` is an inner `ShapedOreRecipe`, `input` inherited, read `width`/`height`/`mirrored`, `output`, `stableOutput`). `stableOutput` is null in all 21 rows, so the result is always the fixed `output.copy()`. `matches` needs a non-null `World` and applies `hasExpired` (reads `time`/`dimension` NBT of unstable ingots); plain or Mobius ingots have no timer. Use the server world/current time when checking timed ingots. |

### B — result depends on the input items; possible with a rule (2,543 rows)

| Classes (rows) | Methods | Rule / what to read |
|---|---:|---|
| `ScriptEFR$ShulkerNBTRecipe` (2304) | `func_77569_a`, `func_77572_b` | Read `output`, `reqItem`, `expectedColor`, `expectedType`, `dye`. `matches` scans slots: one Shulker Box with NBT `Color`/`Type` equal to the expected pair and, when `dye != null`, one item in that ore dictionary (`dyeWhite`…); no dye means a single Shulker Box. `getCraftingResult` copies the fixed output and copies `Items` from the input Shulker into it, sets `Type` from the input and `Color` from the fixed output (or omits `Color` when dye is null). Rule: recolor/clear color preserving contents; 2,304 recipes collapse to recolor/clear rules. Do not mark D: the base item id is craftable, but the Color/Type/Items NBT is the point. |
| `ShapedBackpackRecipe` (70), `ScriptAdvancedBackpacks$AdvancedBackpackConversionRecipe` (4) | `func_77569_a`, `func_77572_b` | Shaped fixed pattern; read `output`/`input`. `getCraftingResult` copies the input Adventure Backpack's `wearableData.inventory` NBT into the fixed output backpack type. Advanced variant additionally requires input `wearableData.type == inType` and sets `outType`. Rule: copy inventory list; output type fixed per recipe. |
| Witchery: `com.emoniph.witchery.crafting.RecipeShapelessAddPotion` (31), `com.emoniph.witchery.crafting.RecipeShapelessAddColor` (16), `com.emoniph.witchery.crafting.RecipeShapelessPoppet` (11), `com.emoniph.witchery.crafting.RecipeShapelessRepair` (9), `com.emoniph.witchery.crafting.RecipeAttachTaglock` (7), `com.emoniph.witchery.crafting.RecipeShapelessAddKeys` (2) | `func_77569_a`, `func_77572_b` | Shapeless pattern arrays `prototype`/`pattern`; matches compares items and damages (NBT ignored). `getCraftingResult` copies `prototype` (or the matching input) and changes NBT/damage: potion effect (`WITCPotion`/`WITCPotion2`), brew color, poppet taglocks/taglock kit, repair to damage 0, keyring `doorKeys` list. Rule per class: copy the item and update the NBT tag; the output is always an existing item with changed NBT, never a new item. |
| `twilightforest.item.TFMapCloningRecipe` (3) | `func_77569_a`, `func_77572_b` | Read public `fullMapID` and `blankMapID`. `matches` requires exactly one full-map item and ≥1 blank map and no other item; `getCraftingResult` returns `fullMapID` with count `blankCount + 1`, copies the input map's damage and, if it has a custom display name, copies that name; `getRecipeOutput` is null. Rule: copy map item/damage/name and set the count. |
| `codechicken.microblock.MicroRecipe$` (1) | `func_77569_a` delegates to `func_77572_b`; `func_77572_b` | Singleton Scala recipe. Result is computed by `getHollowResult`, `getGluingResult`, `getThinningResult`, `getSplittingResult` or `getHollowFillResult`; the saw's material/class/micro size and the input block/microblock metadata decide the output microblock and its `mat` NBT. `getRecipeOutput` is only a placeholder `create(1, 1, "tile.stone")` (Stone Cover). Read the layout and saw/material rules; shape/NBT-dependent. |
| Adventure/Backpack: `RecipeIntelligentWorkbenchBackpack` (1), `RecipeRecolorBackpack` (1) | `func_77569_a`, `func_77572_b` | `matches` sets `result` from input Backpack; `getCraftingResult` copies it and sets `intelligent` NBT, or computes damage from tier + dye. Rule: copy input and set/recolour. |
| Botania B classes: `AesirRingRecipe`, `AncientWillRecipe`, `BlackHoleTalismanExtractRecipe`, `CompositeLensRecipe`, `CosmeticAttachRecipe`, `HelmRevealingRecipe`, `KeepIvyRecipe`, `LensDyeingRecipe`, `ManaGunClipRecipe`, `ManaGunLensRecipe`, `PhantomInkRecipe`, `RegenIvyRecipe`, `SpecialFloatingFlowerRecipe`, `TerraPickTippingRecipe` (14) | `func_77569_a`, `func_77572_b` | Every one copies an input item/lens/gun/helm/ring and writes NBT (soulbind, will, stored block, composite lens, cosmetic, keep/regen ivy, lens colour, clip/lens, phantom ink toggle, flower type, tipped flag); `getCraftingResult` returns a copy of the input, not a fixed output. Rules are the individual tags; `BlackHoleTalismanExtractRecipe` creates the stored block from NBT counts. Read each class's `prototype`/item fields or call `getCraftingResult` on a real matching probe. |
| Thaumcraft/Witching/BattleGear/Thaumic dye & repair & NBT combine: `thaumcraft.common.items.armor.RecipesRobeArmorDyes`, `thaumcraft.common.items.armor.RecipesVoidRobeArmorDyes`, `witchinggadgets.common.util.recipe.BagColourizationRecipe`, `witchinggadgets.common.util.recipe.CloakColourizationRecipe`, `witchinggadgets.common.util.recipe.RobeColourizationRecipe`, `mods.battlegear2.recipies.DyeRecipie`, `mods.battlegear2.heraldry.KnightArmourRecipie`, `mods.battlegear2.recipies.QuiverRecipie2`, `com.kentington.thaumichorizons.common.items.crafting.RecipeVoidPuttyRepair`, `com.kentington.thaumichorizons.common.items.crafting.RecipesFocusIlluminationDyes`, `taintedmagic.api.RecipeVoidsentBlood` | `func_77569_a`, `func_77572_b` | Matches the item/dye/armor/repair inputs; `getCraftingResult` copies the target and averages dye/armor colour, repairs damage to 0, adds enchantment/quiver contents, sets `voidtouched`, or changes focus meta. Read the prototype/target item and dye list; rule = copy + calculate. |
| EnderStorage/BattleGear/EnderIO filter copying: `EnderStorageRecipe`, `CopyFilterRecipe` | `func_77569_a`, `func_77572_b` | EnderStorage `offsetMatchesDyes` accepts chest + up to 3 dyes and `recolour` puts colours in damage; CopyFilter copies filter NBT onto blank filters and sets count. Rule: copy input stack and update damage/NBT; output is the input item. |
| Railcraft: `LocomotivePaintingRecipe`, `CartFilterRecipe`, `RotorRepairRecipe`, `RoutingTableCopyRecipe`, `RoutingTicketCopyRecipe` | `func_77569_a`, `func_77571_b`/`func_77572_b` | `matches` checks fixed roles; `getCraftingResult` copies input locomotive/cart/rotor/table/ticket and changes colour NBT, adds filter NBT, subtracts `2500*blades` damage, copies NBT, or increments count. Rules are “copy input and modify NBT/damage/count”. |
| GregTech/BartWorks: `CALImprintRecipe`, `MacerationStackConversionRecipe`, `bartworks...DeprecatedPartsMigrationRecipe`, `iguanaman...ToolUpdateRecipe` | `func_77569_a`, `func_77572_b` | `matches` searches slots; `getCraftingResult` copies the machine/tool/part and writes `id_imprint`, copies `mTier`, looks up the circuit imprint from NBT or updates old tool NBT. Rule: translate input NBT to output; not fixed inputs. |
| Gendustry/Forestry/Binnie/Biomes: `GeneRecipe`, `ChargeRecipe`, `MatingRecipe`, `CeramicTileRecipe`, `PigmentRecipe`, `BiomeEssenceRecipe` | `func_77569_a`, `func_77572_b` | `GeneRecipe`/`MatingRecipe` combine genome/sample NBT; `ChargeRecipe` charges a tool from input charge + redstone count; `CeramicTileRecipe` reads a ceramic/mortar layout and returns the matching TileType; `PigmentRecipe` maps flower genome primary colour to pigment meta; `BiomeEssenceRecipe` copies biome ID from essence NBT into radar NBT. Rules require reading item NBT and the mod's lookup tables; complex but deterministic. |
| ProjectBlue (4): `gcewing.projectblue.ControlPanelRecipes$CraftControlPanel`, `gcewing.projectblue.ControlPanelRecipes$ResizeControlPanel`, `gcewing.projectblue.ControlPanelRecipes$CraftMiniatureItem`, `gcewing.projectblue.ControlPanelRecipes$PaintControl` | `func_77569_a`, `func_77572_b` | Rules copy/read material from hollow cover or control panel NBT, resize `gridSize`, make 8 miniatures, or copy spray-can colour onto a control. |
| AE2/AE2FC uncrafting: `appeng.recipes.game.DisassembleRecipe`, `FacadeRecipe`, `com.glodblock...DisassembleRecipe` | `func_77569_a` calls private `getOutput`; `func_77572_b` returns `getOutput` | `DisassembleRecipe.getOutput` maps one cell/crafting-storage/pattern item to its part, only if the cell inventory is empty (`IMEInventory.getAvailableItems` empty); `FacadeRecipe` maps 4 anchors + center block to 4 facades with block NBT. Read the maps/definitions and the emptiness check; rule = translate input item/NBT to output. |
| Extra Utilities: `RecipeMicroBlocks` (4), `RecipeHorseTransmutation` (1), `RecipeUnEnchanting` (1) | `func_77569_a`, `func_77572_b` | `RecipeMicroBlocks.checkMatch` accepts Integer recipe entries as material-carrying microblocks (`MicroRecipe.findMaterial`), and `getCraftingResult` copies `mat` NBT from an input microblock; `HorseTransmutation` copies golden lasso NBT and changes `Type`; `UnEnchanting` merges/subtracts enchantment maps. Rule = copy/modify NBT and material. |
| OpenComputers: `ColorizeRecipe` (2), `LootDiskCyclingRecipe` (1) | `func_77569_a`, `func_77572_b` | Colorize averages dye colours and sets colour NBT on cable/boots; LootDiskCycling finds the input loot disk's factory name and returns the next `Loot.disksForCycling()` stack. Rule = copy input and set colour / select next entry; read target/source item lists and settings namespace. |
| `openblocks.common.recipe.CrayonMixingRecipe`, `pl.asie.lib.util.color.RecipeColorizer`, `remoteio...RecipeInhibitorApply`, `remoteio...RecipeRemoteInventory`, `shedar...StorageArrayRecipe`, `vswe...ClusterRecipe`, `salisarcana...EmptyJarRecipe`, `mrtjp...FabricationRecipes$$anon$1`, `com.bymarcin...RecipeOpenGlassesChatBoxUpgrade`, `com.recursive_pineapple...RecipeInstallUpgrade`, `net.malisis.doors.recipe.BigDoorRecipe`, `vazkii.akashictome.AttachementRecipe` | `func_77569_a`, `func_77572_b` | All copy/modify NBT: mix crayon colours (average RGB/uses), colour target items, set inhibit byte, copy transmitter `targetPlayer`, combine sensor cards into an array card, write cable `Types`, empty jar keeping `AspectFilter`, copy IC blueprint to gate, set glasses chat-box flag, save manipulator upgrade state, copy block state to door, add tome item NBT. Read input NBT + class fields; rule per class. |
| Vanilla/Forge/EtFuturum NBT recipes: `RecipeBookCloning`, `RecipesArmorDyes`, `RecipesMapCloning`, `RecipeAddPattern`, `RecipeDuplicatePattern`, `RecipeFixedFireworks` | `matches`, `getCraftingResult` | Copy/combine NBT: written-book generation, leather armor colour, filled-map copy, banner pattern list, banner copy count 2, firework explosion/colour NBT. Rule = copy/merge NBT; not fixed. |

### C — cannot or should not be automated (56 rows)

| Class (rows) | Methods | Reason |
|---|---:|---|
| `logisticspipes.recipes.ShapelessResetRecipe` (33) | `func_77569_a`, `func_77572_b` | Only clears an item: returns `new ItemStack(item, nmatches, meta)` from copies, discarding NBT. |
| `ExtendedShapelessOreRecipe` (4) | `func_77572_b` | Broken recipe: the template output already has `isBeaconBase:1b`; when the input matches the beacon block (iron/gold/emerald/diamond), `ExtendedRecipe.addNBTToResult` sees `isBeaconBase()` true and throws a Scala `NonLocalReturnControl` whose value is `null`; `getCraftingResult` returns null, so crafting yields nothing. |
| `li.cil.oc.common.recipe.DecolorizeRecipe` (2) | `func_77569_a`, `func_77572_b` | Only removes colour (`ItemColorizer.removeColor`). |
| `crazypants.enderio.conduit.item.filter.ClearFilterRecipe`, `crazypants.enderio.machine.ClearConfigRecipe` (2) | `func_77569_a`, `func_77572_b` | Only clear filter/machine NBT (ClearConfig sets `clearedConfig`). |
| `thaumic.tinkerer.common.item.SpellClothRecipe`, `vazkii.botania.common.crafting.recipe.SpellClothRecipe` (2) | `func_77569_a`, `func_77572_b` | Only remove `ench` NBT. |
| `vazkii.botania.common.crafting.recipe.CosmeticRemoveRecipe`, `ManaGunRemoveLensRecipe` (2) | `func_77569_a`, `func_77572_b` | Only remove a cosmetic/lens from the input item. |
| `mods.battlegear2.recipies.ShieldRemoveArrowRecipie` (1) | `func_77569_a`, `func_77572_b` | Only sets the shield's arrow count to 0. |
| `mrtjp.projectred.transportation.ChipResetRecipe` (1) | `func_77569_a`, `func_77572_b` | Resets routing chips to a clean stack of the same type; clears state. |
| `openblocks.common.recipe.EpicEraserRecipe` (1) | `func_77569_a`, `func_77572_b` | Only removes `Lore`/`SillyLore` NBT. |
| `dev.rndmorris.salisarcana.common.recipes.ConvertInvalidWandRecipe` (1) | `func_77569_a`, `func_77572_b` | Only repairs/removes invalid cap/rod NBT from a wand. |
| `stevesaddons.recipes.ClusterUncraftingRecipe` (1) | `func_77569_a`, `func_77572_b`, player event | Refunds cable components in a `PlayerEvent.ItemCraftedEvent` handler; the recipe result is just a cleared cluster stack. |
| `com.rwtema.extrautils.crafting.RecipeUnsigil` (1) | `func_77569_a`, `func_77572_b` | Random output: consumes a plain Division Sigil for a random 1–64 iron ingots (`rand.nextInt`). |
| `com.rwtema.extrautils.crafting.RecipeUnstableIngotCrafting` (1) | `func_77569_a`, `func_77572_b` | Non-stable path inspects `Thread.getStackTrace()` and returns null unless `ContainerWorkbench` is in the stack; the result also depends on sigil NBT (`stable`). Needs a real crafting-table context; the stable Mobius path is a possible chosen rule only. |
| `net.minecraft.item.crafting.RecipesMapExtending` (1) | `matches`, `getCraftingResult` | Needs a real world MapData (`Items.filled_map.getMapData(stack, world)`) to check scale; also the template uses a count-0 filled map and a count-0 output placeholder. |
| `openblocks.common.recipe.MapCloneRecipe` (1) | `func_77569_a`, `func_77572_b` | Needs world MapData (`MapDataManager.getMapData(world, mapId)`) to compare map scale. |
| `com.creativemd.littletiles.common.recipe.LittleBagBackpackRecipe` (1) | `func_77569_a`, `func_77572_b` | Needs the server backpack save (`Backpack.saveFileHandler`) to prove the Backpack inventory is empty; the registry template's damage 32767 fails `isPlainBackpack` in the converter probe. Result tier is 0–2. |

### D — the same item is already made by an understood recipe, or a machine (34 rows)

| Classes (rows) | Methods | Why it does not matter |
|---|---:|---|
| `appeng.recipes.game.ShapedRecipe` (8 of 142: the eight stair recipes) | `matches`/`checkMatch`, `getCraftingResult` | The same vanilla quartz/fluix/skystone stairs are already produced by understood recipes (same item, no NBT). |
| `appeng.recipes.game.ShapelessRecipe` (7 of 13: five Fluix cable variants, two P2P ME Interface recipes) | `func_77569_a`, `func_77572_b` | Same item already made by understood recipes; no NBT difference. |
| `com.rwtema.extrautils.crafting.RecipeUnstableCrafting` (17 of 21: the Lapis Caelestis blocks) | `func_77569_a`, `func_77572_b` | Same block/item already made by understood recipes; the unstable-ingot route is an alternative. |
| `WayofTime.alchemicalWizardry.api.items.ShapedBloodOrbRecipe` (1 of 61: Teleposition Focus) | `func_77569_a`, `func_77572_b` | Same item is already made by an understood recipe. |
| `mrtjp.projectred.core.libmc.recipe.ShapelessBuilderRecipe` (1: 2 Diamonds) | `func_77569_a`, `func_77572_b` | Same item (`minecraft:diamond:0`) is already made by an understood recipe. |

The TSV's “same item” column says `true` for 2,471 rows, but it compares only `item:damage` and
never NBT. After reading the code only these 34 rows have an equivalent result with no meaningful
NBT difference; the rest of the `true` rows are NBT-dependent or otherwise need their own rule
(Shulker Box colour/type/contents 2,304; Jar Label aspect 69; AE2FC storage-bus priority 48;
3D Print recipes; backpack inventory/type; locomotive painting; Helm Revealing; Quiver;
ShieldRemoveArrow; Logistics reset; Unstable Ingot; custom shaped/shapeless recipes), so they are
classified A/B/C rather than D. `true` cannot be used as a shortcut for D.

## 3. The 84 REFUSED recipes (known kinds)

The eight REFUSED classes, with the exact condition in `RecipeConverter`/the recipe method that
caused refusal. All 84 rows have a class that `RecipeSnapshot` recognised as one of the four
supported kinds; failure happened in `RecipeConverter.prepare`/`confirm`.

| Class | Rows | Exact reason (method) | Is it valid in game? |
|---|---:|---|---|
| `com.dreammaster.recipes.ShapelessUniversalRecipe` | 48 | `RecipeConverter.convertShapelessOre` -> `ingredientFrom` returns null for the count-0 stack `0x gregtech:gt.integrated_circuit:N` (Programmed Circuit). `StackData.isValid` requires `count > 0`, so conversion stops before `matches`. The recipe's own `matches` uses `GTUtility.areStacksEqual(..., true)`, which ignores stack size and NBT: the player must put a real Programmed Circuit N in the grid. | Valid; output is the fixed AE2FC part NBT with priority N. |
| `com.rwtema.extrautils.crafting.RecipeUnstableCrafting` | 21 | `RecipeConverter.confirm` calls `matches(probe, null)`. `RecipeUnstableCrafting.func_77569_a` starts `par2World != null && ...`; `hasExpired` also needs world time/dimension for timed unstable ingots. Null world returns false; `getCraftingResult` is never reached. `stableOutput` is null in all 21 rows, so the result is fixed. | Valid with a world; plain/Mobius ingots do not carry a timer, timed unstable ingots depend on world time. |
| `gregtech.api.util.GTShapedRecipe` | 5 | `convertShapedOre` drops the count-0 stack `0x minecraft:brewing_stand:0` from the 3x3 input; the probe therefore has an empty slot where the shape requires a Brewing Stand, and `ShapedOreRecipe.matches` fails. | Valid; the player must put a Brewing Stand (stack size ignored by `matches`). `mKeepingNBT=false`, no enchants, output fixed. |
| `li.cil.oc.common.recipe.ExtendedShapelessOreRecipe` | 4 | `matches` passes, then `func_77572_b` calls `ExtendedRecipe.addNBTToResult`. The template output has `isBeaconBase:1b`, and the input block is one of the beacon blocks (iron/gold/emerald/diamond). `PrintData.isBeaconBase()` is true, so `addNBTToResult` throws `NonLocalReturnControl` with value `null`; `func_77572_b` returns null, so `ToolLogic.isValid` fails. | **Broken in game too**: the crafting result is null. |
| `com.dreammaster.scripts.ScriptAdvancedBackpacks$AdvancedBackpackConversionRecipe` | 3 | `matches` calls `super.matches` then requires the input Adventure Backpack stack to have NBT `wearableData.type == inType`. The probe backpack comes from the recipe template `adventureBackpack:0` with no NBT; it fails. | Valid for a real typed backpack; result copies the input inventory NBT. |
| `net.minecraft.item.crafting.RecipesMapExtending` | 1 | The ShapedRecipes template has count-0 `filled_map:32767` in the centre and a count-0 Empty Map output. `convertShapedVanilla` skips the count-0 centre stack, so `ShapedRecipes.matches` fails; even with a map, the method needs a world `MapData` and returns a copied map with `map_is_scaling`. | Valid with a filled map and a world; count-0 template is a vanilla placeholder. |
| `com.creativemd.littletiles.common.recipe.LittleBagBackpackRecipe` | 1 | `matches` calls `super.matches` then `isPlainBackpack(backpack)`: the probe uses the template meta 32767, and `32767/100 = 327 >= 3` fails; the recipe also calls `isEmpty` through the player's backpack save file. | Valid for tier 0–2 backpacks with an empty saved inventory. |
| `com.rwtema.extrautils.crafting.RecipeUnstableIngotCrafting` | 1 | `matches` delegates to `getCraftingResult`, which for a division sigil without `stable` NBT calls `makeResult` and returns null unless `ContainerWorkbench` appears in the Java stack trace; the probe has no such frame. | Only works from a real crafting table; stable-Mobius path depends on sigil NBT. |

The 183 other supported-class rows mislabelled UNKNOWN_KIND (listed at the top) are not part of
these 84; they failed while reading the recipe because the input contains an NBT list and
`NbtCodec` cannot read lists at runtime.

## 4. What the player loses

There are 539 rows whose result item+meta is not produced by any understood recipe. Of those, 155
rows return no fixed result (`getRecipeOutput() == null`, result `-` in the TSV); most are dynamic
transformations of an input item (copy/repair/colour/uncraft or a lookup result) and are discussed
under section 2B/2C. The other 384 rows represent 383 unique fixed `item:damage` results (one
duplicate: Pattern Capacity Card appears twice); one is the placeholder `minecraft:fire` from
Gendustry's `ChargeRecipe`, not a real crafted item. The real missing fixed outputs are 382 unique
item/meta pairs. Counted by namespace:

- Applied Energistics 2: 138
- Adventure Backpack: 73
- Blood Magic (AWWayOfTime 37 + Blood Arsenal 26 + dreamcraft 2 from Blood Magic recipes): 65
- Enhanced Loot Bags: 40
- Logistics Pipes: 32
- Extra Utilities: 8
- GregTech 5: 5
- BattleGear 2: 4
- Railcraft 2; MalisisDoors 2; Steve's Carts 2
- single items: ProjectRed (Draw Plate, Block of Peridot, IC Gate), ForgeMultipart Stone Cover, LittleTiles Little Bag, OpenPrinter Printer Paper Roll, EnderStorage Ender Chest, GraviSuite Antidote, Gendustry Genetic Template, Forestry Brimstone Moth, RemoteIO Remote Inventory, plus the `minecraft:fire` placeholder.

**Most important first for GTNH progress:**

1. **AE2 core items (138 missing item/meta pairs, high priority).** The essential crafting
   components are `ME Interface`, `Pattern Capacity Card`, `Advanced Blocking Card`, `Locking Card`,
   `Network Tool`, `Advanced Network Tool` and `ME Identity Annihilation Plane`. All are made by
   `appeng.recipes.game.ShapedRecipe`/`ShapelessRecipe` and none by an understood recipe. Also
   missing are 80 coloured cables (16 colours × 5 families: glass, covered, smart, dense smart,
   dense covered), 32 Paint Balls (16 colours + 16 Lumen Fluix), 10 quartz tools, 8 quartz/skystone
   slabs and a Certus Quartz Pillar. The five **Fluix** cable variants and the eight quartz/
   skystone stairs are already understood, so AE2 networks can still be wired with Fluix cables,
   but ME Interface itself is missing, and any recipe that needs a coloured cable, a card, a
   network tool or a quartz tool must be made by hand. Priority order inside AE2: ME Interface and
   the cards/tools first; cables/paint balls/quartz tools/slabs lower.
2. **Blood Magic components (65 missing items, high priority).** `WayofTime` shaped recipes give
   the four braces (Wooden, Stone, Obsidian, Living), `Paradigm Plate`, `Tool Core`, all spell cores
   (Fire, Icy, Gusty, Earthen, Projectile, Self, Melee, Unattuned, Offensive, Defensive,
   Environmental, Power, Reduction, Potency), Input/Output Spell Cable, the four spell paradigm
   blocks (Particle Generator, Self Augmentator, Melee Aggregator, Tool Forger), Spell Conduit,
   Teleposer and Teleposer Frame, Demonic and Reinforced Teleposition Focus, Energy Blaster II/III,
   the four incenses (Byrrus, Livens, Viridis, Purpura), Weak Blood Shard, Raw Blaster; Blood Arsenal
   adds 26 items (glass armor pieces/daggers, amulets, Soul Booster/Nullifier, Vampire Ring, Blood
   Infused tools/weapon and Blood Infused Diamond (Unactive)). The 5 shapeless Blood Magic recipes
   add Livens, Purpura, Viridis, Byrrus and Weak Blood Shard. These are core Blood Magic altar
   progression items; only Teleposition Focus is already made by an understood recipe.
3. **Adventure Backpacks (73 variants, early/mid priority).** All 70 `ShapedBackpackRecipe` types
   and the 3 advanced conversion types (`adventureBackpack:0/2/62` outputs) are absent; the
   player can still use a backpack if one exists, but cannot autocraft an Adventure Backpack of a
   chosen type or convert one. Early-game storage/fluid/oxygen utility, moderate priority.
4. **GregTech Breweries (5 machines, mid priority).** Basic Brewery and Advanced Brewery I–IV.
   They are GT single-block machines (brewing recipes); if an assembler recipe exists it is a
   machine alternative not covered by this crafting-table data, which is not verified here
   (GUESS only for the alternative). The crafting-table route is missing.
5. **ProjectRed (3 items, mid/low).** `Draw Plate` (used to draw Red Alloy wire/plates),
   `IC Gate` (ProjectRed Fabrication) and decorative `Block of Peridot`. The Draw Plate and IC Gate
   can block ProjectRed automation; the Peridot block is decorative.
6. **Steve's Carts upgrades (2, mid):** `Upgrade: Experienced assembler` and `Upgrade: New Era`.
7. **Extra Utilities (8, low/mid):** 3 Ethereal Glass variants (useful for mob farms, listed in
   `RecipeUnstableCrafting` as the 4 non-D outputs including Sonar Goggles), 4 microblock items and
   Sonar Goggles. Microblocks are decorative/construction.
8. **BattleGear 2 knight armour (4, low/mid):** Knight's Helmet, Plate, Leggings, Boots.
9. **Enhanced Loot Bags (40, low for progression):** the 40 loot bag groups (stone age, steam
   age, tiers, magic, bees, witchery, etc.) have no understood recipe; mostly rewards/cosmetics.
10. **Logistics Pipes modules (32, low/mid):** the missing class is only the
    `ShapelessResetRecipe` (clears NBT), but the TSV shows no understood recipe making those module
    metas either; module creation is outside the understood crafting table set (machine/LP recipe
    not checked here).
11. **Railcraft (2) & EnderStorage (1):** Perpetuum Locomotive (creative item) and Railway Ticket;
    Ender Chest. Low except the Ender Chest as storage.
12. **Single low-impact items:** MalisisDoors Carriage/Medieval Door, OpenPrinter Printer Paper
    Roll, LittleTiles Little Bag, Gendustry Genetic Template, Forestry Brimstone Moth, RemoteIO
    Remote Inventory, GraviSuite Antidote, ForgeMultipart Stone Cover, and the `minecraft:fire`
    placeholder from ChargeRecipe (not a real loss).

## 5. Result: counts, reachability and order of work

Totals across the 3,010 rows (script-verified; class splits in section 2):

| Verdict | Rows | Share | Meaning |
|---|---:|---:|---|
| A | 377 | 12.52% | fixed, readable recipes; implement readers |
| B | 2,543 | 84.49% | input-dependent result; rule per family |
| C | 56 | 1.86% | should stay out (clear-only, broken, world/player/random) |
| D | 34 | 1.13% | already obtainable by understood recipe; no work |
| **Total** | **3,010** | **100%** | |

B is dominated by `ScriptEFR$ShulkerNBTRecipe`: **2,304 of the 2,543 B rows** are one family
(recolour/clear-color Shulker Boxes). The other B rows are 239. So:

- **Immediate / very high return:** implement one Shulker Box rule (recolor/clear Color, copy
  `Items`/`Type`) → 2,304 rows = 76.54% of the missing file (but note the result NBT is the point;
  this is B).
- **A readers:** 377 rows = 12.52%. Main blocks:
  - Fix NbtCodec's `NBTTagList` reflection (`field_74747_a`/SRG-aware) and zero-count template
    handling. Together with exact-NBT and universal-field readers this covers 165 A rows:
    69+1 exact-NBT jar-label rows, 2+40 universal rows hit by the NBT-list defect, 48 universal
    rows refused for count-0 circuits, and 5 GTShapedRecipe rows refused for the count-0 Brewing
    Stand. The same snapshot/converter fixes also make the 70+1 backpack B rows readable (their
    NBT-copy rule is counted under B below). Separately, passing the server world to `matches`
    reaches the 4 `RecipeUnstableCrafting` A rows and can verify its 17 D rows.
  - Add readers for AE2 `Ingredient`/`IngredientSet`/`GroupIngredient`: 139 A rows (133 shaped +
    6 shapeless) plus the 1 disabled C row; the active 133 are the largest A family.
  - Add Blood Orb level matching for `ShapedBloodOrbRecipe`/`ShapelessBloodOrbRecipe`: 65 A rows.
  - Add `ShapelessUniversalRecipe`/`ShapedUniversalRecipe` field reader (`recipe`/`recipeXY`,
    `CustomItem` matcher, `GTUtility.areStacksEqual(...,true)` NBT-ignoring, zero-count templates):
    90 A rows (part of the 165 above).
  - Small A readers outside the 165: ProjectRed `ShapedBuilderRecipe` (2), IC2 `AdvRecipe` (1),
    OpenPrinter `PrinterPaperRollRecipe` (1), plus the server-world check for unstable crafting
    (4); 8 rows. Sum: 139+65+165+8 = 377.
- **Simple B rules:** the 239 non-Shulker B rows are mostly copy-NBT/dye/repair families. Largest
  families: Witchery 76, Adventure Backpacks 74 (70+4), Botania 14, Thaumcraft/Witching/Thaumic
  dye/repair/NBT ~20, Railcraft 5, Extra Utilities 6, Backpack 2, GregTech/BartWorks 3, etc. A
  family rule for each family reaches most; complex cases (AE2 uncrafting 3, Gendustry/Forestry/
  Binnie/Biomes 6, ProjectBlue 4, ProjectRed blueprint 1, microblocks 5, etc.) need more work or
  can be limited to chosen examples.
- **C (56 rows, 1.86%) should stay out** for the reasons listed: 33 only-clear resets, 4 broken
  3D Print recipes, 2 decolour, and 17 singletons needing world/player/random/clear-only.
- **D (34 rows, 1.13%) needs no work.**

**Effort estimates (all man-day/percentage-with-effort figures are `GUESS`):**

| Work (non-overlapping rows) | Exact rows | Share | Effort GUESS | Cumulative rows / share |
|---|---:|---:|---|---:|
| Shulker Box colour/clear rule | 2,304 | 76.54% | 0.5–1 day | 2,304 / 76.54% |
| AE2 Ingredient reader | 139 | 4.62% | 2–3 days | 2,443 / 81.16% |
| Blood Orb level rule | 65 | 2.16% | 0.5–1 day | 2,508 / 83.32% |
| NBT-list/zero-count fixes + universal/GT/exact-NBT readers | 165 | 5.48% | 2–4 days | 2,673 / 88.80% |
| Small A readers (ProjectRed builder, IC2, OpenPrinter) + server-world check (unstable) | 8 | 0.27% | 1–2 days | 2,681 / 89.07% |
| Backpack NBT-copy rule (70 shaped + 4 advanced) | 74 | 2.46% | 1–2 days | 2,755 / 91.53% |
| Remaining B copy/NBT/dye/repair families (most of 165) | approx. 150 (GUESS) | ~5.0% | 5–10 days | ~2,905 / ~96.5% |
| Hard B lookups/uncrafting (AE2/AE2FC, Gendustry/Forestry/Binnie/Biomes, ProjectBlue, ProjectRed blueprint, microblocks, GT migration, etc.) | approx. 15 (GUESS) | ~0.5% | 5–10 days | 2,920 / 97.01% if all B |
| C (does not get done) | 56 | 1.86% | none | — |
| D (already covered) | 34 | 1.13% | none | — |

So A + Shulker = **2,681 rows = 89.07%** is the realistic first milestone (`GUESS` ~6–11 engineer-days).
All A+B = **2,920 rows = 97.01%** is the ceiling if every B rule is implemented (`GUESS` ~3.5–6.5
engineer-weeks);
the 56 C rows (1.86%) should stay out, and the 34 D rows (1.13%) already work. The order that gives
the most players the most items for the least code:

1. Fix the NBT-list snapshot defect and the count-0 placeholder rule (recipe preparation) and the
   universal/exact-NBT readers.
2. Shulker Box recolor/clear rule (2,304 rows, one class/family).
3. AE2 `Ingredient` reader for shaped/shapeless fixed recipes (139 rows, plus 1 disabled to flag).
4. Blood Orb level rule for shaped/shapeless Blood Magic (65 rows).
5. Small A readers: ProjectRed builder (2), IC2 AdvRecipe (1), OpenPrinter (1), server-world check
   for unstable crafting (4).
6. Backpack NBT-copy rule (74 rows): ShapedBackpackRecipe + AdvancedBackpackConversionRecipe.
7. Simple B families in decreasing payoff: Witchery (76), Botania (14), dye/repair families
   (Thaumcraft, Witching Gadgets, Thaumic Horizons, Tainted Magic, BattleGear, EnderStorage,
   EnderIO), then the rest; leave C out.

## 6. How original Super Cool Calculator 1.7.3 treats these recipes

Read from `scratchpad/scc/fonte-1.7.3/de/scc/calculator/calc/` (paths relative to that folder).
The original is a modern-Minecraft mod, so “vanilla” here means modern `Recipe`/`Ingredient`
objects; the mechanisms are in `RecipeUtil.java`, `VanillaRecipeSource.java`, `ViewerRecipeSource.java`,
`RecipeBook.java`, `SccExtraRecipes.java`, `AnalysisJob.java`, `ItemGraph.java`.

- **No `matches`/`getCraftingResult` execution for vanilla recipes.** `VanillaRecipeSource.convert`
  calls `CraftOrders.usable(recipe)` first: `usable` is `!recipe.isSpecial()` or shaped/shapeless
  or `RecipeUtil.shapedPattern(recipe) != null` (`network/CraftOrders.java`, but referenced by the
  calc API). Thus modern special recipes (dyeing, map cloning, book cloning, fireworks, etc. that
  report `isSpecial()`) are **skipped**, not guessed. For ordinary/mod recipes it reads a single
  result with `RecipeUtil.result(recipe, registries)`: `recipe.getResultItem(registries)`; if that
  is empty or throws, `RecipeUtil.reflectResult`/`scanForStack` scans declared fields for an
  `ItemStack` (preferring names containing `result`/`output`, then non-input fields). Empty result
  → recipe skipped. It never invokes `getCraftingResult`/`assemble`, so input-dependent results
  (NBT copy, dye, repair, dynamic output) are not modelled: either skipped as special, or — if
  accepted — only the fixed declared result is stored.
- **Ingredients by reflection fallback.** `RecipeUtil.ingredients` first checks NeoForge
  `SizedIngredient` objects (`collectSized`), then `recipe.getIngredients()` (non-empty entries),
  then `collectPlain` scanning object fields for `Ingredient`, `Optional`, `Iterable` and arrays.
  `RecipeUtil.shapedPattern` reflects a `ShapedRecipePattern` field for shaped-display geometry.
  This lets ordinary shaped/shapeless mod recipes be read without knowing their class, but a class
  with only custom matcher objects (like 1.7.10 `CustomItem`, `appeng.recipes.Ingredient`, or the
  grid-size-dependent `MicroRecipe`) has no standard `Ingredient`, so nothing is found unless the
  viewer supplies a recipe (`ViewerRecipeSource`).
- **Options, colours and materials.** `RecipeUtil.options(Ingredient)` maps stacks to `StackKey`s;
  if the stack has components/NBT it returns exact keys, otherwise it caches by item/damage and
  `capOptions` caps at 512 (vanilla first, namespace diversity, then order). `ItemGraph.withoutColours`
  removes coloured variants when an uncoloured form exists; `RecipeUtil.isColourVariantOf` /
  `hasColourWord` recognise colour names; `AnalysisJob.isDecolour` gives decolour recipes rank 90
  so stripping colour is a last resort; `CraftSim.ownMaterial` / `RecipeUtil.ownMaterial` picks the
  material matching the output (e.g. same wood type). `RecipeBook.noGain` blocks recipes whose
  only consumed inputs are the output (reset/duplication), and `clean` drops blocked options.
- **Tools, containers and remaining items.** `RecipeUtil.keptBy` checks whether the recipe class
  overrides `getRemainingItems`: if yes, it builds `CraftingInput.of(1, ingredientCount,
  [first item of each ingredient])`, calls `getRemainingItems` inside a try/catch, and records
  items whose remainder returns the same item (`returnsItself`); a throwing class is cached in
  `THROWS_ON_REMAINING` and treated as having no own remainders, and `loudOnRemaining`/fluid-aware
  classes are skipped too. If no override, `remainsCached`/`remainsItself` uses
  `ItemStack.copyWithCount(1).getCraftingRemainingItem()` (copy first, avoiding the 1.6.4 mutation
  bug); `selfTool`/`isConsumed` classifications use damageability, `RecipeUtil.ownRemainders`,
  `Consumption.isConsumed` and `SccConfig.nonConsumedItems`. `RecipeUtil.containerReturn` and
  `ownRemainders` feed `SccExtraRecipes`: generated fill-bucket recipes and `withoutBuckets` rewrite
  container-based crafting recipes into fluid-from-tank recipes when the container returns an empty
  item; `consumeReturnedOutput` reclassifies a kept input as consumed when its container returns
  the recipe output. These handle buckets, cells and similar containers generically; a class whose
  custom behaviour lives in `getCraftingResult` (not in remaining items) is still not simulated.
- **Viewer recipes.** `ViewerRecipeSource` (in the calc package) converts recipes supplied by
  recipe-viewer integrations into `SccRecipe`s: it resolves fluids/chemicals/catalysts, merges
  inputs with `RecipeUtil.mergeInputs`, keeps chance recipes, adds fluid-only/chemical recipes when
  no items are present, skips or keeps unresolved recipes depending on the `keepUnfeedableRecipes`
  setting, and logs `unresolvedNames`; it does not call `matches`/`getCraftingResult` either. So
  special recipes outside the recipe manager can enter only if the viewer reports static inputs,
  result, fluids and chance.
- **Net effect on the 1.7.10 special classes.** The original's model is “declared ingredients +
  one declared result, special recipes skipped unless shaped/shapeless”. That is suited to fixed
  A-like recipes and simple container remainders, but it has no rule matching for NBT-dependent
  results, colour averages, repair, copy-NBT, cell uncrafting, minigame/player checks or broken
  recipes. It would skip or misclassify most of the C and B classes above; it also would not
  reproduce the 183 NbtCodec-style read failures because it does not use the 1.7.10 NBT codec.
  For the 1.7.10 port, the practical comparison is: keep the original's reflection fallbacks for
  fixed recipes, but implement explicit type readers for the A classes and explicit NBT rules for
  the B families (or leave C out), as in section 5.

## 7. What I could not find out

- I did not individually hand-verify all 2,304 Shulker variants, all 80 AE2 cable colours, all 40
  loot bags or all 70 backpack skins; I checked the constructor/fields and representative rows,
  and the source gives the uniform rule and counts from the TSV.
- The exact in-game availability of the missing GTNH items through **machines/assemblers** (for
  example the five Breweries, AE2 cable presses, or GTNH recipe overhauls) was not looked up; the
  382 missing fixed outputs are only relative to understood **crafting-table** recipes.
- The exact cause of the 4 `ExtendedShapelessOreRecipe` refusals was derived from the decompiled
  `ExtendedRecipe$.java`, `PrintData.java`, `PrintData$.java` and the TSV NBT; I did not run the
  live server to watch the exception (the source path is unambiguous: `isBeaconBase` is true in
  the template and the input is a beacon block).
- Whether some apparent “broken” or unused recipes are intentional GTNH placeholders (for example
  `RecipesMapExtending` count-0 outputs, the disabled AE2 Iron Ingot recipe, the 40 loot-bag
  recipes, or the `minecraft:fire` result from Gendustry `ChargeRecipe`) is not documented in the
  jars; marked where it matters.
- The 150/15 split of the remaining B rows and all durations in section 5 are `GUESS`; the exact
  totals used for cumulative percentages were computed from the 3,010-row classification.
- Some low-impact items' mod names/display names are absent from the TSV because their
  `getRecipeOutput()` is null (result `-`), especially the 155 dynamic recipes; their output names
  were derived from the decompiled code, not the running server.
- The importance ordering in section 4 for optional mods (Blood Arsenal, Adventure Backpack,
  ProjectRed, Logistics Pipes, Enhanced Loot Bags) is a judgement based on GTNH progression; the
  counts and item categories are exact, the priority is a recommendation. All effort sizes,
  engineer-days and the “approx. 150/15 remaining B rows” split in section 5 are `GUESS`; the
  totals 2,304, 139, 65, 165, 8, 74 and 377 are script-verified, and 2,920 minus 165 minus 74 = 2,681.
- Original SCC 1.7.3 is a modern-Minecraft codebase; I read the calc sources directly but did not
  run it against a 1.7.10 server (they are different game versions), so section 6 is source reading,
  not an observed run.
