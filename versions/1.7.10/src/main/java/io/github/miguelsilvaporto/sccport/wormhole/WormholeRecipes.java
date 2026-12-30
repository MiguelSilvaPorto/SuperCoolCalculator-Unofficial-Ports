/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipes adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * data/scc/recipe/wormhole_gate.json and wormhole_remote.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;

import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.terminal.TerminalMod;
import io.github.miguelsilvaporto.sccport.tier.TierItems;
import io.github.miguelsilvaporto.sccport.wireless.WirelessItems;

/** The two shaped crafting recipes of the wormhole feature. */
public final class WormholeRecipes {

    /** The items needed by the definitions; injectable for headless NEI tests. */
    public static final class GameItems {

        final Item gate;
        final Item remote;
        final Item antenna;
        final Item wirelessTerminal;
        final Item dimensionalUpgrade;
        final Item darkMatter;
        final Item enderEye;
        final Item enderPearl;
        final Item obsidian;
        final Item cryingObsidian;

        public GameItems(Item gate, Item remote, Item antenna, Item wirelessTerminal, Item dimensionalUpgrade,
            Item darkMatter, Item enderEye, Item enderPearl, Item obsidian, Item cryingObsidian) {
            this.gate = gate;
            this.remote = remote;
            this.antenna = antenna;
            this.wirelessTerminal = wirelessTerminal;
            this.dimensionalUpgrade = dimensionalUpgrade;
            this.darkMatter = darkMatter;
            this.enderEye = enderEye;
            this.enderPearl = enderPearl;
            this.obsidian = obsidian;
            this.cryingObsidian = cryingObsidian;
        }

        public static GameItems dummy() {
            Item dummy = new Item();
            return new GameItems(dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy, dummy);
        }
    }

    private WormholeRecipes() {}

    public static GameItems gameItems() {
        Item gate = WormholeMod.wormholeGate == null ? null : Item.getItemFromBlock(WormholeMod.wormholeGate);
        Item antenna = TerminalMod.networkAntenna == null ? null : Item.getItemFromBlock(TerminalMod.networkAntenna);
        Item obsidian = Blocks.obsidian == null ? null : Item.getItemFromBlock(Blocks.obsidian);
        return new GameItems(
            gate,
            WormholeMod.wormholeRemote,
            antenna,
            WirelessItems.WIRELESS_TERMINAL,
            TierItems.DIMENSIONAL_UPGRADE,
            ForgeMaterials.DARK_MATTER,
            Items.ender_eye,
            Items.ender_pearl,
            obsidian,
            obsidian);
    }

    public static List<ForgeCrafting.Definition> definitions(GameItems items) {
        if (items == null) {
            items = GameItems.dummy();
        }
        List<ForgeCrafting.Definition> definitions = new ArrayList<ForgeCrafting.Definition>();
        Map<Character, ForgeIngredient> gateKey = new LinkedHashMap<Character, ForgeIngredient>();
        gateKey.put('E', ForgeIngredient.item("Ender Eye", items.enderEye));
        gateKey.put('M', ForgeIngredient.item("Dark Matter", items.darkMatter));
        gateKey.put('C', ForgeIngredient.item("Obsidian", items.obsidian));
        gateKey.put('A', ForgeIngredient.item("Network Antenna", items.antenna));
        gateKey.put('D', ForgeIngredient.item("Ender Pearl", items.enderPearl));
        definitions.add(
            ForgeCrafting
                .shaped("wormhole_gate", new ItemStack(items.gate, 1), Arrays.asList("EME", "CAC", "CDC"), gateKey));

        Map<Character, ForgeIngredient> remoteKey = new LinkedHashMap<Character, ForgeIngredient>();
        remoteKey.put('M', ForgeIngredient.item("Dark Matter", items.darkMatter));
        remoteKey.put('D', ForgeIngredient.item("Dimensional Upgrade", items.dimensionalUpgrade));
        remoteKey.put('E', ForgeIngredient.item("Ender Eye", items.enderEye));
        remoteKey.put('T', ForgeIngredient.item("Wireless Terminal", items.wirelessTerminal));
        remoteKey.put(
            'C',
            ForgeIngredient.compat(
                "Crying Obsidian",
                null,
                items.cryingObsidian == null ? items.obsidian : items.cryingObsidian,
                "etfuturum:crying_obsidian"));
        remoteKey.put('G', ForgeIngredient.item("Wormhole Gate", items.gate));
        definitions.add(
            ForgeCrafting.shaped(
                "wormhole_remote",
                new ItemStack(items.remote, 1),
                Arrays.asList("MDM", "ETE", "CGC"),
                remoteKey));
        return definitions;
    }

    public static List<ForgeCrafting.Definition> definitions() {
        return definitions(gameItems());
    }

    public static int register(Configuration config) {
        return ForgeCrafting.register(config, definitions());
    }

    public static int register(Configuration config, GameItems items) {
        return ForgeCrafting.register(config, definitions(items));
    }
}
