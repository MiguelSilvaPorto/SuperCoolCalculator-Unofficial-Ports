/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Star Sight ore and mob outlines adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/StarSightClient.java. 1.7.10 has no Blocks.ORES tag: BlockOre and OreDictionary
 * ore* entries are the equivalent. See licenses/SuperCoolCalculator-1.7.3-LICENSE.md.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.oredict.OreDictionary;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearMining;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;

/**
 * The Star Sight helmet module draws the outlines of ores (nearest 400 within 8/16/24 blocks,
 * refreshed every 20 ticks or after moving 4 blocks) and of nearby living entities. It only
 * scans while the helmet module is active and clears everything when the player looks away
 * from it, leaves the world or dies.
 */
@SideOnly(Side.CLIENT)
public final class StarSightClient {

    private static final List<GearMining.Pos> ORES = new ArrayList<GearMining.Pos>();
    private static final Map<Long, Boolean> ORE_CACHE = new HashMap<Long, Boolean>();
    private static long scannedAt = -1000L;
    private static int scannedX;
    private static int scannedY;
    private static int scannedZ;
    private static boolean scanned;
    private static WeakReference<World> scannedWorld;

    public StarSightClient() {}

    public static int range(EntityPlayer player) {
        if (player == null || player.inventory == null
            || player.inventory.armorInventory == null
            || player.inventory.armorInventory.length < 4) {
            return 0;
        }
        ItemStack head = player.inventory.armorInventory[3];
        if (head == null) {
            return 0;
        }
        int level = GearModules.level(head, StellarModule.STAR_SIGHT, player);
        return StarSightRules.rangeForLevel(level);
    }

    public static int oreCount() {
        return ORES.size();
    }

    public static void clear() {
        ORES.clear();
        scanned = false;
        scannedAt = -1000L;
        scannedWorld = null;
    }

    /** Original scan: every ore in the cube ±range around the player, nearest 400 kept. */
    static void scan(World world, int px, int py, int pz, int range) {
        List<GearMining.Pos> found = new ArrayList<GearMining.Pos>();
        if (world == null || range <= 0) {
            ORES.clear();
            return;
        }
        int yMin = Math.max(0, py - range);
        int yMax = Math.min(255, py + range);
        for (int x = px - range; x <= px + range; x++) {
            for (int z = pz - range; z <= pz + range; z++) {
                if (!world.blockExists(x, 0, z)) {
                    continue;
                }
                for (int y = yMin; y <= yMax; y++) {
                    Block block = world.getBlock(x, y, z);
                    if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                        continue;
                    }
                    if (isOreBlock(block, world.getBlockMetadata(x, y, z))) {
                        found.add(new GearMining.Pos(x, y, z));
                    }
                }
            }
        }
        ORES.clear();
        ORES.addAll(StarSightRules.limitNearest(found, px, py, pz));
    }

    /**
     * 1.7.10 equivalent of the 1.21 Blocks.ORES tag: any BlockOre, and any block registered as
     * an OreDictionary entry whose name starts with "ore" (all modded ores of GTNH). The result
     * is cached per block id and metadata; blocks are part of the static registry, not worlds.
     */
    public static boolean isOreBlock(Block block, int metadata) {
        if (block == null) {
            return false;
        }
        if (block instanceof BlockOre) {
            return true;
        }
        long key = ((long) Block.getIdFromBlock(block) << 16) | (metadata & 0xFFFF);
        Boolean cached = ORE_CACHE.get(Long.valueOf(key));
        if (cached != null) {
            return cached.booleanValue();
        }
        boolean ore = false;
        try {
            Item item = Item.getItemFromBlock(block);
            if (item != null) {
                // Ores of GregTech that grew with the world have a metadata of their own, which the
                // dictionary does not know: ask for the block's name and for what it drops as well.
                ore = StarSightRules.gregTechOre(block.getUnlocalizedName())
                    || inDictionary(new ItemStack(block, 1, metadata))
                    || inDictionary(new ItemStack(block, 1, block.damageDropped(metadata)));
            }
        } catch (Throwable ignored) {
            ore = false;
        }
        ORE_CACHE.put(Long.valueOf(key), Boolean.valueOf(ore));
        return ore;
    }

    private static boolean inDictionary(ItemStack stack) {
        for (int id : OreDictionary.getOreIDs(stack)) {
            String name = OreDictionary.getOreName(id);
            if (name != null && name.regionMatches(true, 0, "ore", 0, 3)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || mc.thePlayer == null || mc.renderViewEntity == null) {
            return;
        }
        World world = mc.theWorld;
        EntityPlayer player = mc.thePlayer;
        int range = range(player);
        if (range <= 0) {
            ORES.clear();
            return;
        }
        int px = (int) Math.floor(player.posX);
        int py = (int) Math.floor(player.boundingBox.minY);
        int pz = (int) Math.floor(player.posZ);
        WeakReference<World> ref = scannedWorld;
        boolean sameWorld = ref != null && ref.get() == world;
        int move = Math.abs(px - scannedX) + Math.abs(py - scannedY) + Math.abs(pz - scannedZ);
        long gameTime = world.getTotalWorldTime();
        if (!sameWorld || !scanned || StarSightRules.shouldRescan(gameTime, scannedAt, move)) {
            scan(world, px, py, pz, range);
            scannedAt = gameTime;
            scannedX = px;
            scannedY = py;
            scannedZ = pz;
            scanned = true;
            scannedWorld = new WeakReference<World>(world);
        }
        long millis = Minecraft.getSystemTime();
        float oreAlpha = StarSightRules.oreAlpha(millis);
        Entity view = mc.renderViewEntity;
        float partial = event == null ? 1.0F : event.partialTicks;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        AxisAlignedBB area = player.boundingBox.expand(range, range, range);
        List<?> entities = world.getEntitiesWithinAABB(EntityLivingBase.class, area);
        boolean hasMobs = false;
        for (int i = 0; i < entities.size(); i++) {
            Object value = entities.get(i);
            if (value instanceof EntityLivingBase && value != player && ((EntityLivingBase) value).isEntityAlive()) {
                hasMobs = true;
                break;
            }
        }
        if (ORES.isEmpty() && !hasMobs) {
            return;
        }
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glLineWidth(StarSightRules.LINE_WIDTH);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawing(GL11.GL_LINES);
            for (int i = 0; i < ORES.size(); i++) {
                GearMining.Pos ore = ORES.get(i);
                double x1 = ore.x - camX + StarSightRules.ORE_INSET;
                double y1 = ore.y - camY + StarSightRules.ORE_INSET;
                double z1 = ore.z - camZ + StarSightRules.ORE_INSET;
                double x2 = ore.x - camX + 1.0D - StarSightRules.ORE_INSET;
                double y2 = ore.y - camY + 1.0D - StarSightRules.ORE_INSET;
                double z2 = ore.z - camZ + 1.0D - StarSightRules.ORE_INSET;
                addBox(
                    tessellator,
                    x1,
                    y1,
                    z1,
                    x2,
                    y2,
                    z2,
                    StarSightRules.ORE_RED,
                    StarSightRules.ORE_GREEN,
                    StarSightRules.ORE_BLUE,
                    oreAlpha);
            }
            for (int i = 0; i < entities.size(); i++) {
                Object value = entities.get(i);
                if (!(value instanceof EntityLivingBase)) {
                    continue;
                }
                EntityLivingBase entity = (EntityLivingBase) value;
                if (entity == player || !entity.isEntityAlive()) {
                    continue;
                }
                double ix = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partial;
                double iy = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partial;
                double iz = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partial;
                double dx = ix - entity.posX - camX;
                double dy = iy - entity.posY - camY;
                double dz = iz - entity.posZ - camZ;
                AxisAlignedBB box = entity.boundingBox;
                boolean hostile = entity instanceof IMob;
                addBox(
                    tessellator,
                    box.minX + dx,
                    box.minY + dy,
                    box.minZ + dz,
                    box.maxX + dx,
                    box.maxY + dy,
                    box.maxZ + dz,
                    hostile ? StarSightRules.HOSTILE_RED : StarSightRules.PASSIVE_RED,
                    hostile ? StarSightRules.HOSTILE_GREEN : StarSightRules.PASSIVE_GREEN,
                    hostile ? StarSightRules.HOSTILE_BLUE : StarSightRules.PASSIVE_BLUE,
                    StarSightRules.MOB_ALPHA);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    private static void addBox(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2,
        double z2, float red, float green, float blue, float alpha) {
        tessellator.setColorRGBA_F(red, green, blue, alpha);
        // Bottom face.
        line(tessellator, x1, y1, z1, x2, y1, z1);
        line(tessellator, x2, y1, z1, x2, y1, z2);
        line(tessellator, x2, y1, z2, x1, y1, z2);
        line(tessellator, x1, y1, z2, x1, y1, z1);
        // Top face.
        line(tessellator, x1, y2, z1, x2, y2, z1);
        line(tessellator, x2, y2, z1, x2, y2, z2);
        line(tessellator, x2, y2, z2, x1, y2, z2);
        line(tessellator, x1, y2, z2, x1, y2, z1);
        // Vertical edges.
        line(tessellator, x1, y1, z1, x1, y2, z1);
        line(tessellator, x2, y1, z1, x2, y2, z1);
        line(tessellator, x2, y1, z2, x2, y2, z2);
        line(tessellator, x1, y1, z2, x1, y2, z2);
    }

    private static void line(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2,
        double z2) {
        tessellator.addVertex(x1, y1, z1);
        tessellator.addVertex(x2, y2, z2);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event != null && event.world != null && event.world.isRemote) {
            clear();
        }
    }
}
