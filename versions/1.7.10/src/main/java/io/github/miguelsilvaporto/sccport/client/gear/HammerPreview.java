/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Area mining block outlines adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/HammerPreview.java. The target list comes from GearMining.hammerTargets, the
 * same pure rules the server break loop uses. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearMining;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Outlines the blocks the Stellar Drill Hammer will break at the target block. The outline
 * colour is the original (0.5, 0.91, 1.0, 0.75), blended, line width 2.5, depth test on without depth
 * writes. The outline is computed only while a powered drill is held and the crosshair is on
 * a block; no memory of players or worlds is kept.
 */
@SideOnly(Side.CLIENT)
public final class HammerPreview {

    public static final float RED = 0.5F;
    public static final float GREEN = 0.91F;
    public static final float BLUE = 1.0F;
    public static final float ALPHA = 0.75F;

    /** Vanilla 1.21 line width: 2.5, wider on screens above 1920 pixels. */
    public static float lineWidth(int displayWidth) {
        return Math.max(2.5F, displayWidth / 1920.0F * 2.5F);
    }

    private boolean hasKey;
    private int keyX;
    private int keyY;
    private int keyZ;
    private int keyFace;
    private int keyMode;
    private int keyTier;
    private int keyOff;
    private boolean keyPowered;
    private long keyTick;
    private int keyDimension;
    private List<GearMining.Pos> last = Collections.emptyList();

    public HammerPreview() {}

    public void clear() {
        hasKey = false;
        last = Collections.emptyList();
    }

    /**
     * Target list for the current crosshair, cached for the same block, face, mode, tier,
     * switches, powered state and tick. {@code hit} is {@code Minecraft.objectMouseOver}.
     */
    public List<GearMining.Pos> targets(Minecraft mc, World world, EntityPlayer player, ItemStack stack,
        MovingObjectPosition hit) {
        if (mc == null || world == null
            || player == null
            || stack == null
            || hit == null
            || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
            || !(stack.getItem() instanceof StellarDrillItem)) {
            return Collections.emptyList();
        }
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (y < 0 || y > 255 || !world.blockExists(x, y, z)) {
            return Collections.emptyList();
        }
        Block block = world.getBlock(x, y, z);
        if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
            return Collections.emptyList();
        }
        Vec3 look = player.getLookVec();
        ForgeDirection face = GearMining.hitFace(
            player.posX,
            ClientEyes.serverY(player),
            player.posZ,
            look.xCoord,
            look.yCoord,
            look.zCoord,
            x,
            y,
            z);
        if (face == null) {
            return Collections.emptyList();
        }
        int mode = StellarGear.mode(stack);
        int tier = StellarGear.tier(stack);
        int off = StellarGear.off(stack);
        boolean powered = StellarGear.energy(stack) > 0;
        long tick = world.getTotalWorldTime();
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        int faceOrdinal = face.ordinal();
        if (hasKey && keyX == x
            && keyY == y
            && keyZ == z
            && keyFace == faceOrdinal
            && keyMode == mode
            && keyTier == tier
            && keyOff == off
            && keyPowered == powered
            && keyTick == tick
            && keyDimension == dimension) {
            return last;
        }
        boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
        List<GearMining.Pos> computed = GearMining.hammerTargets(
            GearMining.viewOf(world, stack),
            new GearMining.Pos(x, y, z),
            face,
            stack,
            player.isSneaking(),
            creative);
        keyX = x;
        keyY = y;
        keyZ = z;
        keyFace = faceOrdinal;
        keyMode = mode;
        keyTier = tier;
        keyOff = off;
        keyPowered = powered;
        keyTick = tick;
        keyDimension = dimension;
        hasKey = true;
        last = computed;
        return computed;
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null
            || mc.thePlayer == null
            || mc.gameSettings == null
            || mc.gameSettings.hideGUI) {
            return;
        }
        World world = mc.theWorld;
        EntityPlayer player = mc.thePlayer;
        List<GearMining.Pos> targets = targets(mc, world, player, player.getCurrentEquippedItem(), mc.objectMouseOver);
        if (targets == null || targets.isEmpty()) {
            return;
        }
        Entity view = mc.renderViewEntity != null ? mc.renderViewEntity : player;
        float partial = event == null ? 1.0F : event.partialTicks;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glLineWidth(lineWidth(mc.displayWidth));
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawing(GL11.GL_LINES);
            tessellator.setColorRGBA_F(RED, GREEN, BLUE, ALPHA);
            for (int i = 0; i < targets.size(); i++) {
                GearMining.Pos pos = targets.get(i);
                if (pos == null || !world.blockExists(pos.x, pos.y, pos.z)) {
                    continue;
                }
                Block block = world.getBlock(pos.x, pos.y, pos.z);
                if (block == null) {
                    continue;
                }
                // The outline shape, not the collision box: plants and torches have none, yet they break.
                block.setBlockBoundsBasedOnState(world, pos.x, pos.y, pos.z);
                AxisAlignedBB box = block.getSelectedBoundingBoxFromPool(world, pos.x, pos.y, pos.z);
                if (box == null) {
                    continue;
                }
                // Camera offset in doubles: a float translation trembles far from the origin.
                addEdges(
                    tessellator,
                    box.expand(0.002D, 0.002D, 0.002D)
                        .getOffsetBoundingBox(-camX, -camY, -camZ));
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    private static void addEdges(Tessellator tessellator, AxisAlignedBB box) {
        line(tessellator, box.minX, box.minY, box.minZ, box.maxX, box.minY, box.minZ);
        line(tessellator, box.maxX, box.minY, box.minZ, box.maxX, box.minY, box.maxZ);
        line(tessellator, box.maxX, box.minY, box.maxZ, box.minX, box.minY, box.maxZ);
        line(tessellator, box.minX, box.minY, box.maxZ, box.minX, box.minY, box.minZ);
        line(tessellator, box.minX, box.maxY, box.minZ, box.maxX, box.maxY, box.minZ);
        line(tessellator, box.maxX, box.maxY, box.minZ, box.maxX, box.maxY, box.maxZ);
        line(tessellator, box.maxX, box.maxY, box.maxZ, box.minX, box.maxY, box.maxZ);
        line(tessellator, box.minX, box.maxY, box.maxZ, box.minX, box.maxY, box.minZ);
        line(tessellator, box.minX, box.minY, box.minZ, box.minX, box.maxY, box.minZ);
        line(tessellator, box.maxX, box.minY, box.minZ, box.maxX, box.maxY, box.minZ);
        line(tessellator, box.maxX, box.minY, box.maxZ, box.maxX, box.maxY, box.maxZ);
        line(tessellator, box.minX, box.minY, box.maxZ, box.minX, box.maxY, box.maxZ);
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
