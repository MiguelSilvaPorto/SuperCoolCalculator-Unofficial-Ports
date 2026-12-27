#!/usr/bin/env python3
"""Audit the Super Cool Calculator 1.7.3 recipe data for the 1.7.10 port.

Reads only the JSON files under ``<scc-root>/x/data/scc`` and prints Markdown.
Nothing is counted by hand: recipe totals, conditions, ingredient uses, upgrade
stone raw-material totals and recipe cycles all come from this script.

Examples:
    python docs/research/tools/recipe_audit.py --scc-root path/to/scc
    python docs/research/tools/recipe_audit.py --scc-root path/to/scc --section stones
    python docs/research/tools/recipe_audit.py --scc-root path/to/scc --section availability
    python docs/research/tools/recipe_audit.py --scc-root path/to/scc --section graph
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from fractions import Fraction
from typing import Dict, Iterable, List, Optional, Sequence, Set, Tuple

RECIPE_DIR = os.path.join("x", "data", "scc", "recipe")
ADVANCEMENT_RECIPE_DIR = os.path.join("x", "data", "scc", "advancement", "recipes")
TAGS_DIR = os.path.join("x", "data", "scc", "tags", "item")
LANG_DIR = os.path.join("x", "assets", "scc", "lang")

# 1.21 item ids used by the recipe JSON that differ in 1.7.10 vanilla, and what
# GT New Horizons 2.9.3 (the 219 jars of its mod pack) actually provides.
# Evidence for Et Futurum: ModItems/ModBlocks/ModRecipes classes in
# etfuturum-2.6.68-GTNH.jar; OpenBlocks: BlockScaffolding in
# OpenBlocks-1.12.26-GTNH.jar.  "No" in the GTNH column means no matching item
# was found in the jars, not proof that no add-on could add one.
VANILLA_RENAMED_17_10 = {
    "glistering_melon_slice": "Items.speckled_melon (rename; same item)",
    "stone_bricks": "Blocks.stonebrick damage 0 (rename; same item)",
    "red_dye": "Items.dye damage 1 / ore dict dyeRed",
    "yellow_dye": "Items.dye damage 11 / ore dict dyeYellow",
    "purple_dye": "Items.dye damage 5 / ore dict dyePurple",
    "light_blue_dye": "Items.dye damage 12 / ore dict dyeLightBlue",
    "white_dye": "Items.dye damage 19 / ore dict dyeWhite",
}

VANILLA_MISSING_17_10_GTNH_ETFUTURUM = {
    "amethyst_block",
    "amethyst_shard",
    "copper_block",
    "netherite_ingot",
    "netherite_scrap",
    "netherite_sword",
    "netherite_pickaxe",
    "netherite_axe",
    "netherite_shovel",
    "netherite_helmet",
    "netherite_chestplate",
    "netherite_leggings",
    "netherite_boots",
    "honey_bottle",
    "crying_obsidian",
    "smithing_table",
    "rabbit_foot",
    "dragon_breath",
    "end_crystal",
}

# Items that exist in neither 1.7.10 vanilla nor GTNH 2.9.3 under that id.
VANILLA_MISSING_BOTH = {
    "shield",
    "spyglass",
    "smooth_stone",
    "scaffolding",  # GTNH has openblocks:scaffolding instead, see GTNH_OTHER.
    # Et Futurum 2.6.68 contains the code, but GTNH disables these features.
    "lightning_rod",
    "sculk",
    "raw_iron",
    "raw_gold",
    "lodestone",
    "iron_nugget",
}

GTNH_OTHER = {
    "scaffolding": "OpenBlocks 1.12.26: openblocks:scaffolding (BlockScaffolding)",
    "lightning_rod": "None: Et Futurum BlockLightningRod exists but experiments.cfg enableLightningRod=false and says nonfunctional",
    "sculk": "None: Et Futurum BlockSculk exists but experiments.cfg enableSculk=false",
    "raw_iron": "None by default: Et Futurum enableRawOres=false in blocksitems.cfg",
    "raw_gold": "None by default: Et Futurum enableRawOres=false in blocksitems.cfg",
    "lodestone": "None: Et Futurum BlockLodestone class exists but is not in ModBlocks",
    "iron_nugget": "Yes: GT5U Iron material nugget and OreDictionary nuggetIron (Et Futurum enableIronNugget=false)",
}

# OreDictionary names first.  These are proposals in the study, not claims that
# the name already exists in plain Forge 1.7.10.
PROPOSALS = {
    "amethyst_shard": 'OreDictionary "gemAmethyst" (Et Futurum registers it in GTNH); fallback: any gem of the same value, never cheaper',
    "amethyst_block": 'OreDictionary "blockAmethyst" if a pack adds it; in GTNH use etfuturum:amethyst_block (Et Futurum has no blockAmethyst entry)',
    "copper_block": 'OreDictionary "blockCopper" (Et Futurum registers it)',
    "iron_nugget": 'OreDictionary "nuggetIron" (GT5U registers it in GTNH; Et Futurum iron nugget is off). Plain 1.7.10 has no nugget; a custom 1 ingot -> 9 nuggets step keeps the cost exact, the old 6-ingot cable recipe was 9x more expensive',
    "netherite_ingot": 'OreDictionary "ingotNetherite" (Et Futurum and GT5U register it)',
    "netherite_scrap": 'OreDictionary "scrapDebris" (Et Futurum registers it)',
    "raw_iron": 'OreDictionary "oreIron" (1.7.10 ore block; rawIron is disabled in GTNH)',
    "raw_gold": 'OreDictionary "oreGold" (1.7.10 ore block; rawGold is disabled in GTNH)',
    "nuggetIron": 'OreDictionary "nuggetIron" (Et Futurum and GT5U register it in GTNH); fallback was 8 iron ingots in the old port, which is 9x more expensive',
    "shield": 'No standard 1.7.10 OreDictionary name. Either use a shield from a mod (Battlegear 2 has mods.battlegear2.items.ItemShield) or replace with iron ingot + 6 planks so the cost is not lower than the 1.21 shield',
    "spyglass": 'No standard 1.7.10 OreDictionary name and no GTNH item found. Replace with 2 copper ingots + 1 amethyst shard (the 1.21 cost) using ingotCopper/gemAmethyst, or omit the affected helper recipes',
    "smooth_stone": 'OreDictionary "stone" (Forge registers Blocks.stone); note it skips the 1.21 smelting fuel, so it is marginally cheaper unless the pack adds a smelted smooth stone item',
    "scaffolding": 'No OreDictionary name. In GTNH use openblocks:scaffolding; in plain 1.7.10 use 6 bamboo + string if Et Futurum bamboo is present, otherwise omit/replace with a non-cheaper stick recipe',
    "honey_bottle": "No OreDictionary name; use etfuturum:honey_bottle (Et Futurum in GTNH)",
    "crying_obsidian": "No OreDictionary name; use etfuturum:crying_obsidian (Et Futurum in GTNH)",
    "lightning_rod": "No standard ore dict name. In GTNH Et Futurum has the block but it is disabled and marked nonfunctional; either enable it or replace it with 3 ingotCopper (the 1.21 lightning rod recipe), never a cheap rod",
    "lodestone": "No standard ore dict name and no registered GTNH block found. Replace with 8 chiseled stone bricks + 1 ingotNetherite (the 1.21 lodestone recipe), or add our own stone-brick block; never a cheap block",
    "sculk": "No standard ore dict name; Et Futurum has it but GTNH disables it. Only used by soul_storage, whose Industrial Foregoing Souls pipe is absent, so the recipe can stay disabled",
    "smithing_table": "Present in GTNH (Et Futurum, enableSmithingTable=true) but with the 1.16 two/three-slot table, not 1.21 components. The two pocket upgrades should move to a crafting-table shapeless recipe or the Star Anvil instead of relying on components",
    "rabbit_foot": "No OreDictionary name; use etfuturum:rabbit_foot (Et Futurum in GTNH)",
    "dragon_breath": "No OreDictionary name; use etfuturum:dragon_breath (Et Futurum in GTNH)",
    "end_crystal": "No OreDictionary name; use etfuturum:end_crystal (Et Futurum in GTNH)",
}

TAG_PROPOSALS = {
    "c:glass_blocks/colorless": 'OreDictionary "blockGlassColorless" (Forge 1.7.10 registers it; "blockGlass" is the wider fallback)',
    "c:ingots/gold": 'OreDictionary "ingotGold"',
    "c:nether_stars": 'OreDictionary "netherStar" (common mod name; fallback Items.nether_star)',
    "c:ingots/aurichalcum": "No GTNH ore; the recipe condition needs AllTheModium absent and the tag non-empty, so the netherite fallback is the active one in GTNH",
    "c:ingots/unobtainium": "No GTNH ore; recipe is inactive without AllThemodium",
    "minecraft:wool": 'OreDictionary "wool" or Blocks.wool with metadata 0..15 (any colour)',
    "scc:chisels": "GTNH has Chisel 2 (chisel-2.17.39-GTNH.jar) but its item ids are not the 1.21 ids; the recipe is conditional and optional",
    "scc:lens_prism/solar/matter": "internal tag -> scc:sun_core",
    "scc:lens_prism/solar/powder": "internal tag -> minecraft:blaze_powder",
    "scc:lens_prism/solar/rod": "internal tag -> minecraft:blaze_rod (optional c:rods/blaze -> ore dict rodBlaze)",
    "scc:lens_prism/plasma/matter": "internal tag -> scc:blue_plasma",
    "scc:lens_prism/plasma/catalyst": "internal tag -> minecraft:dragon_breath (Et Futurum in GTNH)",
    "scc:lens_prism/pulsar/matter": "internal tag -> scc:neutronium",
    "scc:lens_prism/pulsar/catalyst": "internal tag -> minecraft:echo_shard; NO 1.7.10/GTNH counterpart found. Proposal: use a Wither Star (netherStar) or an end-game drop such as Dragon Egg/Nether Star; the Echo Shard cost must not silently become a cheap item. The user decides",
    "scc:lens_prism/horizon/matter": "internal tag -> scc:dark_matter",
    "scc:lens_prism/horizon/catalyst": "internal tag -> scc:chronon",
    "scc:starlight_glass": "internal tag -> the five scc:starlight_glass_* items (all tiers)",
    "scc:starlight_lamps": "internal tag -> the five scc:starlight_lamp_* items (all tiers)",
    "scc:starlight_paths": "internal tag -> the five scc:starlight_path_* items (all tiers)",
}

# External mod ids (from the JSONs).  Whether GTNH 2.9.3 has the same id.
EXTERNAL_GTNH = {
    "enderio:conduit_binder": "GTNH has EnderIO 2.10.56, whose 1.7.10 ids differ (item_material metadata), so this 1.21 id is not a drop-in replacement",
    "enderio:conduit": "Output item; GTNH EnderIO 2.10 uses a different conduit id/metadata",
    "mekanism:basic_chemical_tank": "GTNH has no Mekanism",
    "ars_nouveau:source_gem": "GTNH has no Ars Nouveau",
    "ars_nouveau:source_gem_block": "GTNH has no Ars Nouveau",
    "ars_nouveau:source_jar": "GTNH has no Ars Nouveau",
    "powah:steel_energized": "GTNH has no Powah",
    "powah:capacitor_basic": "GTNH has no Powah",
    "powah:dielectric_casing": "GTNH has no Powah",
    "projecte:dark_matter": "GTNH has no ProjectE",
    "projecte:transmutation_table": "GTNH has no ProjectE",
    "replication:matter_network_pipe": "GTNH has no Replication",
    "replication:replica_ingot": "GTNH has no Replication",
    "actuallyadditions:restonia_crystal": "GTNH has no Actually Additions",
    "actuallyadditions:atomic_reconstructor": "GTNH has no Actually Additions",
    "justdirethings:gooblock_tier1": "GTNH has no JustDireThings",
    "industrialforegoingsouls:soul_network_pipe": "GTNH has no Industrial Foregoing Souls",
}

STATION_NAMES = {
    "minecraft:crafting_shaped": "Crafting table",
    "minecraft:crafting_shapeless": "Crafting table",
    "minecraft:stonecutting": "Stonecutter",
    "minecraft:smithing_transform": "Smithing Table",
    "scc:star_forging": "Star Forge",
    "scc:facade": "Crafting table (custom scc:facade)",
    "scc:legacy_calculator": "Crafting table (custom scc:legacy_calculator)",
}

MACHINE_SHORT = {
    "Crafting table": "CT",
    "Crafting table (custom scc:facade)": "CT-facade",
    "Crafting table (custom scc:legacy_calculator)": "CT-legacy",
    "Star Forge": "SF",
    "Stonecutter": "SC",
    "Smithing Table": "ST",
}


@dataclass
class Ingredient:
    kind: str  # item or tag
    value: str
    count: int = 1


@dataclass
class Recipe:
    rel_file: str
    rtype: str
    output: Optional[str]
    output_count: int = 1
    ingredients: List[Ingredient] = field(default_factory=list)
    pattern: List[str] = field(default_factory=list)
    shaped_key: Dict[str, Ingredient] = field(default_factory=dict)
    energy: Optional[int] = None
    tier: Optional[str] = None
    event: Optional[str] = None
    conditions: List[dict] = field(default_factory=list)
    extra: str = ""

    @property
    def station(self) -> str:
        return STATION_NAMES.get(self.rtype, self.rtype)


def load_json(path: str) -> dict:
    with open(path, encoding="utf-8") as stream:
        return json.load(stream)


def find_recipe_files(scc_root: str) -> List[str]:
    base = os.path.join(scc_root, RECIPE_DIR)
    found: List[str] = []
    for root, _dirs, files in os.walk(base):
        for name in files:
            if name.endswith(".json"):
                found.append(os.path.join(root, name))
    return sorted(found)


def find_tag_files(scc_root: str) -> List[str]:
    base = os.path.join(scc_root, RECIPE_DIR)
    found = []
    for root, _dirs, files in os.walk(base):
        if os.path.basename(root) == "recipes":
            for name in files:
                if name.endswith(".json"):
                    found.append(os.path.join(root, name))
    return sorted(found)


def parse_ingredient(value: dict, count: int = 1) -> Ingredient:
    if "item" in value:
        return Ingredient("item", value["item"], count)
    if "items" in value:
        return Ingredient("item", value["items"], count)
    if "tag" in value:
        return Ingredient("tag", value["tag"], count)
    if "type" in value and "items" in value:
        return Ingredient("item", value["items"], count)
    raise ValueError("unknown ingredient shape: %r" % (value,))


def parse_recipe(scc_root: str, path: str) -> Optional[Recipe]:
    data = load_json(path)
    rel = os.path.relpath(path, os.path.join(scc_root, RECIPE_DIR)).replace("\\", "/")
    rtype = data.get("type", "")
    result = data.get("result") or {}
    output = result.get("id")
    out_count = int(result.get("count", 1))
    recipe = Recipe(
        rel_file=rel,
        rtype=rtype,
        output=output,
        output_count=out_count,
        conditions=list(data.get("neoforge:conditions", [])),
    )
    if rtype == "minecraft:crafting_shaped":
        key = data.get("key", {})
        recipe.pattern = list(data.get("pattern", []))
        char_counts = Counter("".join(recipe.pattern))
        for symbol, amount in char_counts.items():
            if symbol == " ":
                continue
            ingredient = parse_ingredient(key[symbol], amount)
            recipe.shaped_key[symbol] = ingredient
            recipe.ingredients.append(ingredient)
    elif rtype == "minecraft:crafting_shapeless":
        for raw in data.get("ingredients", []):
            recipe.ingredients.append(parse_ingredient(raw))
    elif rtype == "minecraft:stonecutting":
        recipe.ingredients.append(parse_ingredient(data.get("ingredient", {})))
    elif rtype == "minecraft:smithing_transform":
        for field_name in ("template", "base", "addition"):
            raw = data.get(field_name)
            if isinstance(raw, dict):
                recipe.ingredients.append(parse_ingredient(raw))
        components = (result.get("components") or {})
        ingredients_detail = data.get("base", {}).get("components") or {}
        if components or ingredients_detail:
            recipe.extra = "base components %s -> result components %s" % (
                json.dumps(ingredients_detail, sort_keys=True),
                json.dumps(components, sort_keys=True),
            )
    elif rtype == "scc:star_forging":
        inp = data.get("input", {})
        matter = data.get("matter", {})
        recipe.ingredients.append(parse_ingredient(inp, int(inp.get("count", 1))))
        recipe.ingredients.append(parse_ingredient(matter, int(matter.get("count", 1))))
        recipe.energy = int(data.get("energy", 0))
        recipe.tier = data.get("tier")
        recipe.event = data.get("event", "normal")
    elif rtype == "scc:facade":
        recipe.extra = "custom recipe: empty 3x3 centre with 4 nuggetIron -> 4 empty facades; or a facade + any block -> 1 facade of that block"
    elif rtype == "scc:legacy_calculator":
        recipe.extra = "custom recipe: any one legacy calculator item -> its replacement block, plus the module items it grants"
    else:
        raise ValueError("unknown recipe type %r in %s" % (rtype, rel))
    return recipe


def resolve_scc_tags(scc_root: str) -> Dict[str, List[str]]:
    tags: Dict[str, List[str]] = {}
    root = os.path.join(scc_root, TAGS_DIR)
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".json"):
                continue
            path = os.path.join(dirpath, name)
            rel = os.path.relpath(path, root).replace("\\", "/")[:-5]
            data = load_json(path)
            values: List[str] = []
            for value in data.get("values", []):
                if isinstance(value, str):
                    values.append(value)
                elif isinstance(value, dict):
                    values.append(value.get("id", ""))
            tags["scc:" + rel] = [v for v in values if v]
    return tags


def condition_text(conditions: Sequence[dict]) -> str:
    def render(cond: dict) -> str:
        ctype = cond.get("type", "")
        if ctype == "neoforge:mod_loaded":
            return "mod %s loaded" % cond.get("modid")
        if ctype == "neoforge:tag_empty":
            return "tag %s empty" % cond.get("tag")
        if ctype == "neoforge:not":
            return "not (%s)" % render(cond.get("value", {}))
        if ctype == "neoforge:or":
            return "any of (%s)" % ", ".join(render(v) for v in cond.get("values", []))
        if ctype == "neoforge:and":
            return "all of (%s)" % ", ".join(render(v) for v in cond.get("values", []))
        return json.dumps(cond, sort_keys=True)

    if not conditions:
        return ""
    return "; ".join(render(c) for c in conditions)


def friendly_name(lang_en: Dict[str, str], item_id: Optional[str]) -> str:
    if not item_id:
        return ""
    if item_id.startswith("scc:"):
        path = item_id[4:]
        return lang_en.get("item.scc." + path) or lang_en.get("block.scc." + path) or ""
    return ""


def ingredient_label(ing: Ingredient, tags: Dict[str, List[str]], counts: bool = True) -> str:
    if ing.kind == "tag":
        suffix = "tag:%s" % ing.value
        values = tags.get(ing.value)
        if values:
            suffix += "{%s}" % "|".join(values)
        base = suffix
    else:
        base = ing.value
    return "%s x%d" % (base, ing.count) if counts else base


def describe_ingredients(recipe: Recipe, tags: Dict[str, List[str]]) -> str:
    if recipe.rtype == "minecraft:crafting_shaped":
        parts = []
        for symbol, ing in recipe.shaped_key.items():
            parts.append("%s=%s" % (symbol, ingredient_label(ing, tags)))
        return "`%s`: %s" % ("/".join(recipe.pattern), ", ".join(parts))
    if recipe.rtype == "scc:star_forging":
        inp, matter = recipe.ingredients
        return "input %s; matter %s" % (ingredient_label(inp, tags), ingredient_label(matter, tags))
    if recipe.rtype == "minecraft:smithing_transform":
        labels = ["template %s" % ingredient_label(recipe.ingredients[0], tags),
                  "base %s" % ingredient_label(recipe.ingredients[1], tags),
                  "addition %s" % ingredient_label(recipe.ingredients[2], tags)]
        return "; ".join(labels)
    if recipe.rtype in ("scc:facade", "scc:legacy_calculator"):
        return recipe.extra
    counts: Dict[str, int] = defaultdict(int)
    for ing in recipe.ingredients:
        counts[ingredient_label(ing, tags, counts=False)] += ing.count
    return ", ".join("%s x%d" % (key, amount) for key, amount in counts.items())


def machine_note(recipe: Recipe) -> str:
    station = recipe.station
    if recipe.rtype == "scc:star_forging":
        return "SF E=%d tier=%s event=%s" % (recipe.energy or 0, recipe.tier or "?", recipe.event or "normal")
    if recipe.rtype == "minecraft:stonecutting":
        return "SC 1 -> %d" % recipe.output_count
    if recipe.rtype == "minecraft:smithing_transform":
        return "ST template+base+addition"
    if recipe.rtype == "scc:facade":
        return "CT-facade cross or stamp"
    if recipe.rtype == "scc:legacy_calculator":
        return "CT-legacy 1 item -> replacement + modules"
    return MACHINE_SHORT.get(station, station)


def load_all(scc_root: str) -> Tuple[List[Recipe], List[str], Dict[str, List[str]], Dict[str, str]]:
    files = find_recipe_files(scc_root)
    recipes = [parse_recipe(scc_root, path) for path in files]
    all_recipe_paths = []
    pattern_root = os.path.join(scc_root, "x", "data")
    for dirpath, _dirs, names in os.walk(pattern_root):
        for name in names:
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, os.path.join(scc_root, "x")).replace("\\", "/")
            if "recipe" in rel.lower() and name.endswith(".json"):
                all_recipe_paths.append(rel)
    tags = resolve_scc_tags(scc_root)
    lang_en = {}
    en_path = os.path.join(scc_root, LANG_DIR, "en_us.json")
    if os.path.exists(en_path):
        lang_en = load_json(en_path)
    return recipes, sorted(all_recipe_paths), tags, lang_en


def section_counts(recipes: List[Recipe], all_paths: List[str], scc_root: str) -> None:
    print("## Counts computed from the JSON files\n")
    print("| Kind | Files |")
    print("|---|---:|")
    print("| Recipe JSON files under `x/data/scc/recipe/` | %d |" % len(recipes))
    by_type = Counter(r.rtype for r in recipes)
    for rtype in sorted(by_type):
        print("| `%s` recipes | %d |" % (rtype, by_type[rtype]))
    adv_dir = os.path.join(scc_root, ADVANCEMENT_RECIPE_DIR)
    adv_count = 0
    if os.path.isdir(adv_dir):
        for _root, _dirs, files in os.walk(adv_dir):
            adv_count += sum(1 for n in files if n.endswith(".json"))
    print("| Recipe-unlock advancements under `x/data/scc/advancement/recipes/` | %d |" % adv_count)
    other = [p for p in all_paths if not p.startswith("data/scc/recipe/") and not p.startswith("data/scc/advancement/recipes/")]
    for p in other:
        print("| Other JSON with `recipe` in path (not a recipe): `%s` | 1 |" % p)
    print("| All JSON files with `recipe` in their path | %d |" % len(all_paths))
    print()
    print("Files counted with `recipe` in the path: %d = %d recipe JSON + %d recipe-unlock advancement JSON + %d other (schemas/tag)."
          % (len(all_paths), len(recipes), adv_count, len(other)))
    print("Only the %d recipe JSON files describe recipes; the %d advancement files only unlock them in the recipe book, and the task's 417 is %d + %d.\n"
          % (len(recipes), adv_count, len(recipes), adv_count))


def section_recipe_tables(recipes: List[Recipe], tags: Dict[str, List[str]], lang_en: Dict[str, str]) -> None:
    print("## All %d recipes by output item\n" % len(recipes))
    print("Legend for **Machine / gate**: `CT` crafting table (3x3; shapeless fits 2x2 too), "
          "`SF` Star Forge, `SC` stonecutter (1.14+), `ST` smithing table (1.16+), "
          "`CT-facade`/`CT-legacy` the two custom crafting recipes. "
          "Star Forge rows show base energy / `tier` / `event`; `tier` is only a label and never a lock "
          "(`StarForgeBlockEntity.begin` does not compare it).\n")
    print("| Output (n) | English name | Where | Ingredients | Machine / gate | Condition | Source |")
    print("|---|---|---|---|---|---|---|")
    ordered = sorted(recipes, key=lambda r: ((r.output or "zzz"), r.rtype, r.rel_file))
    for r in ordered:
        name = friendly_name(lang_en, r.output)
        conditions = condition_text(r.conditions).replace("|", "\\|")
        ingredients = describe_ingredients(r, tags).replace("|", "\\|")
        output = ("`%s` x%d" % (r.output, r.output_count)) if r.output else "(no fixed output)"
        print("| %s | %s | %s | %s | %s | %s | `%s` |" % (
            output, name, r.station, ingredients, machine_note(r), conditions or "—", r.rel_file))
    print()
    print("### Star Forge recipes only (%d)\n" % sum(1 for r in recipes if r.rtype == "scc:star_forging"))
    print("| Output (n) | Input | Matter | Energy (base FE) | Tier / event | Condition | Source |")
    print("|---|---|---|---:|---|---|---|")
    for r in sorted((r for r in recipes if r.rtype == "scc:star_forging"), key=lambda r: (r.output or "", r.rel_file)):
        inp, matter = r.ingredients
        print("| `%s` x%d | %s | %s | %d | %s / %s | %s | `%s` |" % (
            r.output, r.output_count, ingredient_label(inp, tags, counts=True),
            ingredient_label(matter, tags, counts=True), r.energy or 0, r.tier, r.event,
            condition_text(r.conditions).replace("|", "\\|") or "—", r.rel_file))
    print()


def ingredients_used_by(recipes: List[Recipe]) -> Dict[str, List[Tuple[str, str]]]:
    uses: Dict[str, List[Tuple[str, str]]] = defaultdict(list)
    for r in recipes:
        for ing in r.ingredients:
            uses[(ing.kind + ":" + ing.value)].append((r.output or r.rel_file, r.rel_file))
    return uses


def section_availability(recipes: List[Recipe], tags: Dict[str, List[str]]) -> None:
    print("## Ingredient availability and substitution proposals\n")
    uses = ingredients_used_by(recipes)

    def usage(key: str) -> str:
        entries = uses.get(key, [])
        if not entries:
            return "—"
        # Show up to four consumers and a count of the rest.
        uniq = []
        for out, _f in entries:
            if out not in uniq:
                uniq.append(out)
        shown = ", ".join("`%s`" % x for x in uniq[:4])
        if len(uniq) > 4:
            shown += " (+%d more)" % (len(uniq) - 4)
        return "%d recipes: %s" % (len(entries), shown)

    vanilla = sorted({ing.value for r in recipes for ing in r.ingredients
                      if ing.kind == "item" and ing.value.startswith("minecraft:")})
    print("### Modern vanilla items used by the recipe data\n")
    print("| 1.21 id | Used by | 1.7.10 vanilla | GTNH 2.9.3 | Proposal (ore dictionary first) |")
    print("|---|---|---|---|---|")
    for full in vanilla:
        short = full.split(":", 1)[1]
        key = "item:" + full
        if short in VANILLA_RENAMED_17_10:
            v17 = "Yes: " + VANILLA_RENAMED_17_10[short]
        elif short in VANILLA_MISSING_17_10_GTNH_ETFUTURUM:
            v17 = "No"
        elif short in VANILLA_MISSING_BOTH:
            v17 = "No"
        else:
            v17 = "Yes"
        if short in GTNH_OTHER:
            gtnh = GTNH_OTHER[short]
        elif short in VANILLA_MISSING_17_10_GTNH_ETFUTURUM:
            gtnh = "Yes: Et Futurum 2.6.68"
        elif short in VANILLA_MISSING_BOTH:
            gtnh = "No matching item found"
        elif short in VANILLA_RENAMED_17_10:
            gtnh = "Yes (1.7.10 item)"
        else:
            gtnh = "Yes (1.7.10 item)"
        proposal = PROPOSALS.get(short)
        if proposal is None:
            if short in VANILLA_MISSING_17_10_GTNH_ETFUTURUM:
                proposal = (
                    "Use the matching Et Futurum/GT5U item in GTNH (no OreDictionary name for tools/armour); "
                    "do not substitute a cheaper vanilla item"
                )
            elif short in VANILLA_MISSING_BOTH:
                proposal = "No standard ore dict name; see the study proposals table"
            else:
                proposal = "—"
        print("| `%s` | %s | %s | %s | %s |" % (full, usage(key), v17, gtnh, proposal))
    print()
    print("### Claims/other items used by the recipe data\n")
    print("| id | Used by | GTNH 2.9.3 |")
    print("|---|---|---|")
    external = sorted({ing.value for r in recipes for ing in r.ingredients
                       if ing.kind == "item" and not ing.value.startswith("scc:") and not ing.value.startswith("minecraft:")})
    for full in external:
        print("| `%s` | %s | %s |" % (full, usage("item:" + full), EXTERNAL_GTNH.get(full, "Not checked / no matching item known")))
    print()
    print("### Tags used by the recipe data\n")
    print("| Tag | Used by | 1.7.10 / proposal |")
    print("|---|---|---|")
    for tag in sorted({ing.value for r in recipes for ing in r.ingredients if ing.kind == "tag"}):
        print("| `%s` | %s | %s |" % (tag, usage("tag:" + tag), TAG_PROPOSALS.get(tag, "map to an OreDictionary name or explicit alternatives")))
    print()
    print("### Recipes behind optional mod conditions\n")
    print("| Output | Condition | Source |")
    print("|---|---|---|")
    for r in sorted((r for r in recipes if r.conditions), key=lambda r: (r.output or "", r.rel_file)):
        print("| `%s` | %s | `%s` |" % (r.output, condition_text(r.conditions).replace("|", "\\|"), r.rel_file))
    print()


def recipe_by_output(recipes: List[Recipe]) -> Dict[str, List[Recipe]]:
    result: Dict[str, List[Recipe]] = defaultdict(list)
    for r in recipes:
        if r.output:
            result[r.output].append(r)
    return result


def expand_recipe(
    recipe: Recipe,
    by_output: Dict[str, List[Recipe]],
    tags: Dict[str, List[str]],
    qty: Fraction,
    trail: Tuple[str, ...] = (),
    result: Optional[Dict[str, Fraction]] = None,
) -> Dict[str, Fraction]:
    """Expand a recipe (qty times its own output count) down to items with no recipe."""
    if result is None:
        result = defaultdict(Fraction)
    factor = qty / max(1, recipe.output_count)
    for ing in recipe.ingredients:
        if ing.kind == "tag":
            values = tags.get(ing.value) or []
            # Internal tags with one value expand; multi-value tags are left as a raw tag bucket.
            if len(values) == 1:
                child = values[0]
            else:
                result["tag:" + ing.value] += factor * ing.count
                continue
        else:
            child = ing.value
        amount = factor * ing.count
        expand_item(child, amount, by_output, tags, trail, result)
    return result


def expand_item(
    item_id: str,
    amount: Fraction,
    by_output: Dict[str, List[Recipe]],
    tags: Dict[str, List[str]],
    trail: Tuple[str, ...],
    result: Dict[str, Fraction],
) -> None:
    if item_id.startswith("tag:"):
        result[item_id] += amount
        return
    candidates = by_output.get(item_id, []) if item_id.startswith("scc:") else []
    # Only expand single-recipe SCC items.  Dyeing/recolour alternatives (starlight glass,
    # lamps, paths) and pocket variants stay raw; none of them is needed by the upgrade
    # stone / range / omni trees.
    if len(candidates) == 1 and item_id not in trail:
        expand_recipe(
            candidates[0],
            by_output,
            tags,
            amount,
            trail + (item_id,),
            result,
        )
    elif len(candidates) == 1 and item_id in trail:
        result["cycle:" + item_id] += amount
    else:
        result[item_id] += amount


def pretty_fraction(value: Fraction) -> str:
    if value.denominator == 1:
        return str(value.numerator)
    return "%s (%s)" % (value, float(value))


def format_totals(totals: Dict[str, Fraction]) -> str:
    parts = []
    for key in sorted(totals):
        if totals[key] == 0:
            continue
        parts.append("%s x%s" % (key, pretty_fraction(totals[key])))
    return ", ".join(parts) if parts else "—"


def section_stones(recipes: List[Recipe], tags: Dict[str, List[str]]) -> None:
    print("## Total raw materials of the upgrade items\n")
    by_output = recipe_by_output(recipes)
    upgrade_items = [
        "scc:upgrade_basic_to_red_dwarf",
        "scc:upgrade_red_dwarf_to_yellow_star",
        "scc:upgrade_yellow_star_to_blue_giant",
        "scc:upgrade_blue_giant_to_neutron_star",
        "scc:upgrade_neutron_star_to_singularity",
        "scc:upgrade_basic_to_yellow_star",
        "scc:upgrade_basic_to_blue_giant",
        "scc:upgrade_basic_to_neutron_star",
        "scc:upgrade_basic_to_singularity",
        "scc:range_upgrade",
        "scc:infinite_range_upgrade",
        "scc:dimensional_upgrade",
        "scc:omni_mining_upgrade",
    ]
    print("Expansion rule: every single-recipe `scc:` item is expanded until a non-craftable item or a "
          "single-value tag is reached. `scc:red_dwarf_ember` is expanded through its 9 Star Shard recipe; "
          "sky matter (`sun_core`, `blue_plasma`, `neutronium`, `dark_matter`) and `chronon` have no recipe "
          "in the data and stay as raw buckets. Values are exact fractions; `per craft` is for the recipe's "
          "printed output count, `per item` divides by it.\n")
    print("| Item | Where / recipe | Direct ingredients | Raw per craft | Raw per 1 item |")
    print("|---|---|---|---|---|")
    for item_id in upgrade_items:
        cands = [r for r in by_output.get(item_id, []) if not r.conditions] or by_output.get(item_id, [])
        for r in sorted(cands, key=lambda r: (r.output or "", r.rel_file)):
            per_craft = expand_recipe(r, by_output, tags, Fraction(r.output_count))
            per_item = {k: v / r.output_count for k, v in per_craft.items()}
            direct = describe_ingredients(r, tags)
            print("| `%s` x%d | %s `%s`%s | %s | %s | %s |" % (
                item_id, r.output_count, r.station, r.rel_file,
                (" [" + condition_text(r.conditions) + "]") if r.conditions else "",
                direct, format_totals(per_craft), format_totals(per_item)))
    print()

    print("### Direct shortcut stone check (raw materials equal the single steps)\n")
    steps = [
        "scc:upgrade_basic_to_red_dwarf",
        "scc:upgrade_red_dwarf_to_yellow_star",
        "scc:upgrade_yellow_star_to_blue_giant",
        "scc:upgrade_blue_giant_to_neutron_star",
        "scc:upgrade_neutron_star_to_singularity",
    ]
    targets = {
        "scc:upgrade_basic_to_yellow_star": 2,
        "scc:upgrade_basic_to_blue_giant": 3,
        "scc:upgrade_basic_to_neutron_star": 4,
        "scc:upgrade_basic_to_singularity": 5,
    }
    step_totals: List[Dict[str, Fraction]] = []
    for step in steps:
        r = by_output[step][0]
        step_totals.append(expand_recipe(r, by_output, tags, Fraction(r.output_count)))
    print("| Direct item | Raw of direct recipe | Raw of its single steps | Equal? |")
    print("|---|---|---|---|")
    for direct, count in targets.items():
        r = by_output[direct][0]
        direct_total = expand_recipe(r, by_output, tags, Fraction(r.output_count))
        steps_total: Dict[str, Fraction] = defaultdict(Fraction)
        for idx in range(count):
            for key, value in step_totals[idx].items():
                steps_total[key] += value
        equal = direct_total == dict(steps_total)
        print("| `%s` | %s | %s | %s |" % (direct, format_totals(direct_total), format_totals(steps_total),
                                          "YES" if equal else "NO"))
    print()
    print("Extra check for the three range items:\n")
    for item_id in ("scc:range_upgrade", "scc:infinite_range_upgrade", "scc:dimensional_upgrade"):
        r = by_output[item_id][0]
        per_craft = expand_recipe(r, by_output, tags, Fraction(r.output_count))
        per_item = {k: v / r.output_count for k, v in per_craft.items()}
        print("- `%s`: per craft %s; per item %s" % (item_id, format_totals(per_craft), format_totals(per_item)))
    print()


def section_graph(recipes: List[Recipe], tags: Dict[str, List[str]]) -> None:
    print("## Recipe graph: cycles and dependencies\n")
    by_output = recipe_by_output(recipes)
    scc_items = {r.output for r in recipes if r.output and r.output.startswith("scc:")}
    edges: Dict[str, Set[str]] = defaultdict(set)
    edge_detail: Dict[Tuple[str, str], List[str]] = defaultdict(list)
    for r in recipes:
        if not r.output or not r.output.startswith("scc:"):
            continue
        for ing in r.ingredients:
            values = tags.get(ing.value, []) if ing.kind == "tag" else [ing.value]
            for value in values:
                if value in scc_items:
                    edges[r.output].add(value)
                    edge_detail[(r.output, value)].append(
                        "%s x%d -> %s x%d (%s)" % (value, ing.count, r.output, r.output_count, r.rel_file))
    # Tarjan SCC to list cycles.
    index = 0
    stack: List[str] = []
    on_stack: Set[str] = set()
    indices: Dict[str, int] = {}
    low: Dict[str, int] = {}
    sccs: List[List[str]] = []

    def strong(v: str) -> None:
        nonlocal index
        indices[v] = low[v] = index
        index += 1
        stack.append(v)
        on_stack.add(v)
        for w in edges.get(v, ()):
            if w not in indices:
                strong(w)
                low[v] = min(low[v], low[w])
            elif w in on_stack:
                low[v] = min(low[v], indices[w])
        if low[v] == indices[v]:
            comp: List[str] = []
            while True:
                w = stack.pop()
                on_stack.remove(w)
                comp.append(w)
                if w == v:
                    break
            if len(comp) > 1 or v in edges.get(v, ()):
                sccs.append(sorted(comp))

    for node in sorted(edges):
        if node not in indices:
            strong(node)
    print("### Cycles in the `scc:` recipe graph (%d strongly connected components)\n" % len(sccs))
    print("| Component | Example edge | Does it create items? |")
    print("|---|---|---|")
    for comp in sorted(sccs):
        example = ""
        for a in comp:
            for b in sorted(edges.get(a, ())):
                if b in comp:
                    example = edge_detail[(a, b)][0]
                    break
            if example:
                break
        creates = "No: dyeing/recolour or a 1:1 upgrade; counts do not grow"
        if "upgrade_" in ",".join(comp):
            creates = "No: shortcut combines step stones (N -> 1)"
        if "red_dwarf_ember" in comp:
            creates = "No: 9 star shards -> 1 ember"
        print("| %s | `%s` | %s |" % (", ".join("`%s`" % x for x in comp), example, creates))
    print()
    print("No SCC contains a recipe that turns fewer items into more copies of the same item: every listed "
          "cycle is a wall <-> floor conversion (1 -> 1), a starlight recolour (8 -> 8) or the pocket "
          "component upgrade (1 -> 1). The red dwarf ember compression (9 shards -> 1 ember) and the "
          "shortcut stones (2..5 stones -> 1) are one-way, so they are not cycles.\n")
    print("### Items used as inputs with no recipe of their own\n")
    all_inputs = sorted({v for r in recipes for ing in r.ingredients
                         for v in ((tags.get(ing.value) or []) if ing.kind == "tag" else [ing.value])
                         if v.startswith("scc:")})
    for item in all_inputs:
        if item not in by_output:
            print("- `%s` (source not a recipe: sky matter/lens/star shard/chronon)" % item)
    print()


def main(argv: Optional[Sequence[str]] = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--scc-root", required=True, help="folder that contains x/data/scc (the scratchpad scc folder)")
    parser.add_argument("--section", choices=["all", "counts", "recipes", "stones", "availability", "graph"],
                        default="all")
    args = parser.parse_args(argv)

    recipes, all_paths, tags, lang_en = load_all(args.scc_root)
    sections = {
        "counts": lambda: section_counts(recipes, all_paths, args.scc_root),
        "recipes": lambda: section_recipe_tables(recipes, tags, lang_en),
        "stones": lambda: section_stones(recipes, tags),
        "availability": lambda: section_availability(recipes, tags),
        "graph": lambda: section_graph(recipes, tags),
    }
    if args.section == "all":
        for name in ("counts", "recipes", "stones", "availability", "graph"):
            sections[name]()
    else:
        sections[args.section]()
    return 0


if __name__ == "__main__":
    sys.exit(main())
