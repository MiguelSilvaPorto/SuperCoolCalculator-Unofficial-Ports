/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/SccAdvancements.java and its advancements.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.achievement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatisticsFile;
import net.minecraft.world.World;
import net.minecraftforge.common.AchievementPage;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.cosmos.StarLog;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** The achievements of the original; each one also fills its line of the star log. */
public final class SccAchievements {

    private static final int BIG_NETWORK = 100;
    private static final int LONG_JOB = 10;

    private static final Map<String, Achievement> ALL = new LinkedHashMap<String, Achievement>();

    public static final class Events {

        /** Blocks that count as soon as they stand. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void placed(BlockEvent.PlaceEvent event) {
            if (event.player == null || event.world == null || event.world.isRemote || event.placedBlock == null) {
                return;
            }
            for (String id : idsOfPlaced(pathOf(Block.blockRegistry.getNameForObject(event.placedBlock)))) {
                award(event.player, id);
            }
        }
    }

    private SccAchievements() {}

    /** After all items are registered, for the icons. */
    public static void init() {
        if (!ALL.isEmpty()) {
            return;
        }
        make("root", null, 0, 10, "guide", false);
        make("controller", "root", 1, 10, "calculator_controller", false);
        make("terminal", "controller", 2, 10, "storage_terminal", false);
        make("stored", "terminal", 3, 3, "storage_connector", false);
        make("crafter", "stored", 4, 2, "calculation_crafter", false);
        make("autocraft", "crafter", 5, 1, "crafting_terminal", false);
        make("multistep", "autocraft", 6, 0, "crafting_monitor", false);
        make("big_job", "multistep", 7, 0, "job_accelerator", true);
        make("standing_order", "autocraft", 6, 1, "calculator_controller", false);
        make("processing", "crafter", 5, 2, "processing_calculator", false);
        make("storage_block", "stored", 4, 3, "item_storage", false);
        make("singularity_storage", "storage_block", 5, 3, "item_storage_singularity", true);
        make("upgrade", "stored", 4, 6, "upgrade_basic_to_red_dwarf", false);
        make("big_network", "upgrade", 5, 4, "network_tool", true);
        make("sky_harvester", "upgrade", 5, 6, "sky_harvester", false);
        make("great_harvester", "sky_harvester", 6, 5, "big_sky_harvester", false);
        make("photons", "sky_harvester", 6, 6, "lens_basic", false);
        make("star_forge", "sky_harvester", 6, 8, "star_forge", false);
        make("cradle", "star_forge", 7, 7, "stellar_cradle", false);
        make("pulsar", "cradle", 8, 7, "blue_giant_seed", true);
        make("supernova", "star_forge", 7, 8, "neutronium", true);
        make("singularity", "supernova", 8, 8, "dark_matter", true);
        make("wireless", "terminal", 3, 10, "wireless_terminal", false);
        make("bridge", "wireless", 4, 9, "wireless_transmitter", false);
        make("wormhole", "bridge", 5, 9, "wormhole_gate", true);
        make("distributor", "wireless", 4, 10, "stellar_distributor", false);
        AchievementPage.registerAchievementPage(
            new AchievementPage(
                "Super Cool Calculator",
                ALL.values()
                    .toArray(new Achievement[0])));
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    private static void make(String id, String parent, int x, int y, String icon, boolean special) {
        Achievement achievement = new Achievement(
            "scc." + id,
            "scc." + id,
            x * 2 - 8,
            y * 2 - 10,
            icon(icon),
            parent == null ? null : ALL.get(parent));
        if (special) {
            achievement.setSpecial();
        }
        achievement.registerStat();
        ALL.put(id, achievement);
    }

    private static ItemStack icon(String path) {
        for (Object name : Item.itemRegistry.getKeys()) {
            if (path.equals(pathOf(name))) {
                return new ItemStack((Item) Item.itemRegistry.getObject(name));
            }
        }
        SccPort.LOG.warn("No item {} for an achievement", path);
        return new ItemStack(Items.book);
    }

    /** The name without the mod for our own things, else empty. */
    static String pathOf(Object registryName) {
        String name = String.valueOf(registryName);
        int colon = name.indexOf(':');
        return colon > 0 && name.startsWith("scc") ? name.substring(colon + 1) : "";
    }

    static List<String> idsOfPlaced(String path) {
        List<String> ids = new ArrayList<String>();
        if ("calculator_controller".equals(path)) {
            ids.add("controller");
        } else if (path.startsWith("calculation_crafter")) {
            ids.add("crafter");
        } else if (path.matches("(item|fluid|energy)_storage(_red_dwarf|_yellow_star|_blue_giant|_neutron_star)?")) {
            ids.add("storage_block");
        } else if (path.matches("(item|fluid|energy)_storage_singularity")) {
            ids.add("storage_block");
            ids.add("singularity_storage");
        }
        return ids;
    }

    public static Map<String, Achievement> all() {
        return ALL;
    }

    /** As in the original a later achievement does not ask for the ones before it. */
    public static void award(EntityPlayer player, String id) {
        Achievement achievement = ALL.get(id);
        if (!(player instanceof EntityPlayerMP) || achievement == null) {
            return;
        }
        try {
            StarLog.award(player, StarLog.milestoneForAdvancement(id));
            StatisticsFile file = ((EntityPlayerMP) player).func_147099_x();
            if (!file.hasAchievementUnlocked(achievement)) {
                file.func_150873_a(player, achievement, 1);
                file.func_150876_a((EntityPlayerMP) player);
            }
        } catch (Throwable broken) {
            SccPort.LOG.warn("Achievement {} could not be given", id, broken);
        }
    }

    /** True when somebody was near enough. */
    public static boolean awardNear(World world, int x, int y, int z, String id) {
        if (world == null || world.isRemote || world.playerEntities == null) {
            return false;
        }
        boolean given = false;
        for (Object each : world.playerEntities) {
            EntityPlayer player = (EntityPlayer) each;
            if (player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 1024.0D) {
                award(player, id);
                given = true;
            }
        }
        return given;
    }

    public static void terminalOpened(EntityPlayer player, NetworkView network) {
        if (network == null) {
            return;
        }
        if (!network.storages()
            .isEmpty()) {
            award(player, "terminal");
        }
        if (network.nodeCount() >= BIG_NETWORK) {
            award(player, "big_network");
        }
    }

    public static void orderFinished(EntityPlayer player, int steps) {
        award(player, "autocraft");
        if (steps > 1) {
            award(player, "multistep");
        }
        if (steps >= LONG_JOB) {
            award(player, "big_job");
        }
    }
}
