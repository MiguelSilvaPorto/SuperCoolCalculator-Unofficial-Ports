/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Achievement milestones adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccAdvancements.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.achievement;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraftforge.common.AchievementPage;

/** The 26 SCC milestones as 1.7.10 achievements. */
public final class SccAchievements {

    public static Achievement ROOT;
    public static Achievement TERMINAL;
    public static Achievement STORED;
    public static Achievement AUTOCRAFT;
    public static Achievement MULTISTEP;
    public static Achievement BIG_JOB;
    public static Achievement UPGRADE;
    public static Achievement WIRELESS;
    public static Achievement BRIDGE;
    public static Achievement WORMHOLE;
    public static Achievement CONTROLLER;
    public static Achievement CRAFTER;
    public static Achievement PROCESSING;
    public static Achievement SKY_HARVESTER;
    public static Achievement GREAT_HARVESTER;
    public static Achievement PHOTONS;
    public static Achievement STAR_FORGE;
    public static Achievement SUPERNOVA;
    public static Achievement SINGULARITY;
    public static Achievement CRADLE;
    public static Achievement PULSAR;
    public static Achievement DISTRIBUTOR;
    public static Achievement STANDING_ORDER;
    public static Achievement BIG_NETWORK;
    public static Achievement SINGULARITY_STORAGE;
    public static Achievement STORAGE_BLOCK;

    private static boolean inited;

    private SccAchievements() {}

    public static void init() {
        if (inited) {
            return;
        }
        inited = true;
        ROOT = make("root", 0, 0, new ItemStack(Items.book), null, false);
        TERMINAL = make("terminal", 2, 0, new ItemStack(Blocks.crafting_table), ROOT, false);
        STORED = make("stored", 4, 0, new ItemStack(Blocks.chest), TERMINAL, false);
        AUTOCRAFT = make("autocraft", 2, 2, new ItemStack(Items.redstone), TERMINAL, false);
        MULTISTEP = make("multistep", 4, 2, new ItemStack(Items.repeater), AUTOCRAFT, false);
        BIG_JOB = make("big_job", 6, 2, new ItemStack(Items.clock), MULTISTEP, false);
        UPGRADE = make("upgrade", 0, 2, new ItemStack(Items.iron_ingot), ROOT, false);
        WIRELESS = make("wireless", -2, 2, new ItemStack(Items.ender_pearl), ROOT, false);
        BRIDGE = make("bridge", -4, 2, new ItemStack(Blocks.ender_chest), WIRELESS, false);
        WORMHOLE = make("wormhole", -2, 4, new ItemStack(Items.ender_eye), WIRELESS, false);
        CONTROLLER = make("controller", 0, -2, new ItemStack(Blocks.redstone_block), ROOT, false);
        CRAFTER = make("crafter", 2, -2, new ItemStack(Blocks.piston), CONTROLLER, false);
        PROCESSING = make("processing", 4, -2, new ItemStack(Blocks.furnace), CONTROLLER, false);
        SKY_HARVESTER = make("sky_harvester", -2, -2, new ItemStack(Blocks.glass), ROOT, false);
        GREAT_HARVESTER = make("great_harvester", -4, -2, new ItemStack(Blocks.obsidian), SKY_HARVESTER, false);
        PHOTONS = make("photons", -2, -4, new ItemStack(Items.glowstone_dust), SKY_HARVESTER, false);
        STAR_FORGE = make("star_forge", 0, -4, new ItemStack(Blocks.anvil), ROOT, false);
        SUPERNOVA = make("supernova", 2, -4, new ItemStack(Items.fire_charge), STAR_FORGE, false);
        SINGULARITY = make("singularity", 4, -4, new ItemStack(Items.nether_star), SUPERNOVA, true);
        CRADLE = make("cradle", -4, -4, new ItemStack(Items.magma_cream), STAR_FORGE, false);
        PULSAR = make("pulsar", -6, -4, new ItemStack(Items.diamond), CRADLE, false);
        DISTRIBUTOR = make("distributor", 6, 0, new ItemStack(Blocks.hopper), STORED, false);
        STANDING_ORDER = make("standing_order", 6, -2, new ItemStack(Items.paper), DISTRIBUTOR, false);
        BIG_NETWORK = make("big_network", 2, 4, new ItemStack(Items.comparator), TERMINAL, false);
        SINGULARITY_STORAGE = make("singularity_storage", 4, 4, new ItemStack(Blocks.ender_chest), BIG_NETWORK, true);
        STORAGE_BLOCK = make("storage_block", 0, 4, new ItemStack(Blocks.iron_block), ROOT, false);

        AchievementPage.registerAchievementPage(new AchievementPage("Super Cool Calculator", all()));
    }

    private static Achievement make(String id, int x, int y, ItemStack icon, Achievement parent, boolean special) {
        Achievement a = new Achievement("scc." + id, "scc." + id, x, y, icon, parent);
        if (special) {
            a.setSpecial();
        }
        a.registerStat();
        return a;
    }

    public static Achievement[] all() {
        return new Achievement[] { ROOT, TERMINAL, STORED, AUTOCRAFT, MULTISTEP, BIG_JOB, UPGRADE, WIRELESS, BRIDGE,
            WORMHOLE, CONTROLLER, CRAFTER, PROCESSING, SKY_HARVESTER, GREAT_HARVESTER, PHOTONS, STAR_FORGE, SUPERNOVA,
            SINGULARITY, CRADLE, PULSAR, DISTRIBUTOR, STANDING_ORDER, BIG_NETWORK, SINGULARITY_STORAGE, STORAGE_BLOCK };
    }

    public static void award(EntityPlayer player, Achievement achievement) {
        if (player == null || achievement == null) {
            return;
        }
        if (ROOT != null && achievement != ROOT) {
            player.triggerAchievement(ROOT);
        }
        player.triggerAchievement(achievement);
    }

    public static void awardRoot(EntityPlayer player) {
        award(player, ROOT);
    }

    public static void awardTerminal(EntityPlayer player) {
        award(player, TERMINAL);
    }

    public static void awardStored(EntityPlayer player) {
        award(player, STORED);
    }

    public static void awardAutocraft(EntityPlayer player) {
        award(player, AUTOCRAFT);
    }

    public static void awardMultistep(EntityPlayer player) {
        award(player, MULTISTEP);
    }

    public static void awardBigJob(EntityPlayer player) {
        award(player, BIG_JOB);
    }

    public static void awardUpgrade(EntityPlayer player) {
        award(player, UPGRADE);
    }

    public static void awardWireless(EntityPlayer player) {
        award(player, WIRELESS);
    }

    public static void awardBridge(EntityPlayer player) {
        award(player, BRIDGE);
    }

    public static void awardWormhole(EntityPlayer player) {
        award(player, WORMHOLE);
    }

    public static void awardController(EntityPlayer player) {
        award(player, CONTROLLER);
    }

    public static void awardCrafter(EntityPlayer player) {
        award(player, CRAFTER);
    }

    public static void awardProcessing(EntityPlayer player) {
        award(player, PROCESSING);
    }

    public static void awardSkyHarvester(EntityPlayer player) {
        award(player, SKY_HARVESTER);
    }

    public static void awardGreatHarvester(EntityPlayer player) {
        award(player, GREAT_HARVESTER);
    }

    public static void awardPhotons(EntityPlayer player) {
        award(player, PHOTONS);
    }

    public static void awardStarForge(EntityPlayer player) {
        award(player, STAR_FORGE);
    }

    public static void awardSupernova(EntityPlayer player) {
        award(player, SUPERNOVA);
    }

    public static void awardSingularity(EntityPlayer player) {
        award(player, SINGULARITY);
    }

    public static void awardCradle(EntityPlayer player) {
        award(player, CRADLE);
    }

    public static void awardPulsar(EntityPlayer player) {
        award(player, PULSAR);
    }

    public static void awardDistributor(EntityPlayer player) {
        award(player, DISTRIBUTOR);
    }

    public static void awardStandingOrder(EntityPlayer player) {
        award(player, STANDING_ORDER);
    }

    public static void awardBigNetwork(EntityPlayer player) {
        award(player, BIG_NETWORK);
    }

    public static void awardSingularityStorage(EntityPlayer player) {
        award(player, SINGULARITY_STORAGE);
    }

    public static void awardStorageBlock(EntityPlayer player) {
        award(player, STORAGE_BLOCK);
    }
}
