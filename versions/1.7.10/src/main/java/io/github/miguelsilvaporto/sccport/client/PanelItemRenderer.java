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
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.BlockWallTransferCalculator;
import io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil;
import io.github.miguelsilvaporto.sccport.parts.BlockInterface;
import io.github.miguelsilvaporto.sccport.parts.BlockItemCollector;
import io.github.miguelsilvaporto.sccport.parts.BlockPartMachine;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.parts.BlockRequester;
import io.github.miguelsilvaporto.sccport.parts.BlockToggleBus;
import io.github.miguelsilvaporto.sccport.parts.BlockWallRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;

/**
 * Blocks in slots, turned like the gui transforms of the models of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX):
 * the front to the right, and flat blocks larger and in the middle of the slot.
 */
@SideOnly(Side.CLIENT)
public final class PanelItemRenderer implements IItemRenderer {

    /** Vanilla draws blocks in slots with this scale; the scales of the models include it. */
    private static final float GUI_SCALE = 0.625F;
    private static final int NORTH = 2;

    private final float toMiddle;
    private final float scale;
    private final float pitch;
    private final float yaw;
    private final float ownTurn;
    private final int metadata;

    private PanelItemRenderer(double from, double to, double modelScale, float pitch, float yaw, float ownTurn,
        int metadata) {
        this.toMiddle = (float) ((8.0D - (from + to) / 2.0D) / 16.0D);
        this.scale = (float) modelScale / GUI_SCALE;
        this.pitch = pitch;
        this.yaw = yaw;
        this.ownTurn = ownTurn;
        this.metadata = metadata;
    }

    private static PanelItemRenderer panel(double from, double to, double modelScale, float ownTurn) {
        return new PanelItemRenderer(from, to, modelScale, 25.0F, 205.0F, ownTurn, NORTH);
    }

    /** The turn of every block model of later versions; 1.7.10 shows the other side, without the front. */
    private static PanelItemRenderer block(float ownTurn, int metadata) {
        return new PanelItemRenderer(0.0D, 16.0D, GUI_SCALE, 30.0F, 225.0F, ownTurn, metadata);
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
            return panel(0.2D, 2.0D, 0.95D, 90.0F);
        }
        if (block instanceof BlockTerminalPanel || block instanceof BlockWallRedstoneEmitter
            || block instanceof io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal) {
            return panel(0.2D, 2.0D, 0.95D, 25.0F);
        }
        if (block instanceof BlockMonitor) {
            return panel(0.0D, 3.0D, 0.76D, 25.0F);
        }
        if (block instanceof BlockStorageConnector) {
            return panel(0.0D, 3.0D, 0.869D, 0.0F);
        }
        if (block instanceof BlockStorageTerminal || block instanceof BlockTransferCalculator
            || block instanceof BlockProcessingCalculator
            || block instanceof BlockInterface
            || block instanceof BlockRequester
            || block instanceof BlockPartMachine) {
            return block(90.0F, NORTH);
        }
        if (block instanceof BlockStarQuarry) {
            return block(90.0F, 0);
        }
        if (block instanceof BlockToggleBus || block instanceof BlockRedstoneEmitter
            || block instanceof BlockItemCollector
            || block instanceof BlockNetworkAntenna
            || block instanceof BlockWirelessTransmitter
            || block instanceof BlockWirelessReceiver) {
            return block(25.0F, 0);
        }
        if (block instanceof BlockCable || block instanceof BlockStarAnvil || block instanceof BlockEnergizingSocket) {
            return block(0.0F, 0);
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
            // Forge has turned by 210 and by 45 - 90 degrees.
            GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(pitch - 30.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.0F, toMiddle);
            GL11.glRotatef(-ownTurn, 0.0F, 1.0F, 0.0F);
            RenderBlocks blocks = (RenderBlocks) data[0];
            if (block.getRenderType() == 0) {
                blocks.renderBlockAsItem(block, metadata, 1.0F);
            } else {
                RenderingRegistry.instance()
                    .renderInventoryBlock(blocks, block, metadata, block.getRenderType());
            }
        } finally {
            GL11.glPopMatrix();
        }
    }
}
