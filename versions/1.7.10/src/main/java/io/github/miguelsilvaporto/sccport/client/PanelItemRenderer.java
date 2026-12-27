package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockWallTransferCalculator;
import io.github.miguelsilvaporto.sccport.parts.BlockWallRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;

/**
 * Flat blocks sit at the edge of their block space, so they hung at the edge of the slot. Their models in Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX) have an own gui transform: rotation 25/205, larger and moved to the middle.
 */
@SideOnly(Side.CLIENT)
public final class PanelItemRenderer implements IItemRenderer {

    /** Vanilla draws blocks in slots with this scale; the scales of the models include it. */
    private static final float GUI_SCALE = 0.625F;
    private static final int NORTH = 2;

    private final float toMiddle;
    private final float scale;
    private final float ownTurn;

    private PanelItemRenderer(double from, double to, double modelScale, float ownTurn) {
        this.toMiddle = (float) ((8.0D - (from + to) / 2.0D) / 16.0D);
        this.scale = (float) modelScale / GUI_SCALE;
        this.ownTurn = ownTurn;
    }

    /** After all blocks are registered. */
    public static void registerAll() {
        for (Object each : Block.blockRegistry) {
            PanelItemRenderer renderer = forBlock((Block) each);
            Item item = renderer == null ? null : Item.getItemFromBlock((Block) each);
            if (item != null) {
                MinecraftForgeClient.registerItemRenderer(item, renderer);
            }
        }
    }

    private static PanelItemRenderer forBlock(Block block) {
        if (block instanceof BlockWallTransferCalculator || block instanceof BlockWallProcessingCalculator) {
            return new PanelItemRenderer(0.2D, 2.0D, 0.95D, 90.0F);
        }
        if (block instanceof BlockTerminalPanel || block instanceof BlockWallRedstoneEmitter) {
            return new PanelItemRenderer(0.2D, 2.0D, 0.95D, 25.0F);
        }
        if (block instanceof BlockMonitor) {
            return new PanelItemRenderer(0.0D, 3.0D, 0.76D, 25.0F);
        }
        if (block instanceof BlockStorageConnector) {
            return new PanelItemRenderer(0.0D, 3.0D, 0.869D, 0.0F);
        }
        return null;
    }

    @Override
    public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
        return type == ItemRenderType.INVENTORY;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
        return type == ItemRenderType.INVENTORY && helper == ItemRendererHelper.INVENTORY_BLOCK;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
        Block block = Block.getBlockFromItem(stack.getItem());
        GL11.glPushMatrix();
        try {
            GL11.glScalef(scale, scale, scale);
            // Forge has turned by 210 and 45 degrees, the model wants 205 and 205.
            GL11.glRotatef(-45.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-5.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(205.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.0F, toMiddle);
            GL11.glRotatef(-ownTurn, 0.0F, 1.0F, 0.0F);
            RenderingRegistry.instance()
                .renderInventoryBlock((RenderBlocks) data[0], block, NORTH, block.getRenderType());
        } finally {
            GL11.glPopMatrix();
        }
    }
}
