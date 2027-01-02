/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth.client;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.TextureStitchEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.growth.PlantLook;
import io.github.miguelsilvaporto.sccport.growth.PlantStage;
import io.github.miguelsilvaporto.sccport.growth.TileEntityGrowthCalculator;

/**
 * The plant of a Growth Calculator in small on top of it. Its real blocks are drawn once into a list for the graphics
 * card; after that a hall full of these blocks costs one call each.
 */
@SideOnly(Side.CLIENT)
public final class PlantRenderer extends TileEntitySpecialRenderer {

    private static final int MOST_LISTS = 256;

    private static final class Key {

        private final int look;
        private final int frame;
        private final int light;

        Key(int look, int frame, int light) {
            this.look = look;
            this.frame = frame;
            this.light = light;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key && ((Key) other).look == look
                && ((Key) other).frame == frame
                && ((Key) other).light == light;
        }

        @Override
        public int hashCode() {
            return (look * 31 + frame) * 31 + light;
        }
    }

    /** The list numbers; 0 stands for a picture that could not be drawn. */
    private final Map<Key, Integer> lists = new LinkedHashMap<Key, Integer>(64, 0.75F, true);

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityGrowthCalculator)) {
            return;
        }
        TileEntityGrowthCalculator tile = (TileEntityGrowthCalculator) entity;
        PlantLook look = tile.look();
        World world = tile.getWorldObj();
        if (look == null || world == null || !world.isAirBlock(tile.xCoord, tile.yCoord + 1, tile.zCoord)) {
            return;
        }
        PlantStage stage = PlantStage.of(look.frames(), tile.growth(partialTicks));
        int light = world.getLightBrightnessForSkyBlocks(tile.xCoord, tile.yCoord + 1, tile.zCoord, 0);
        int list = list(world, look, stage.frame(), light);
        if (list == 0) {
            return;
        }
        bindTexture(TextureMap.locationBlocksTexture);
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5D, y + 1.0D, z + 0.5D);
        GL11.glScalef(stage.scale(), stage.scale(), stage.scale());
        GL11.glTranslatef(-stage.middleX(), -PlantScene.FLOOR, -stage.middleZ());
        RenderHelper.disableStandardItemLighting();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        // The blocks give both faces of a leaf themselves; without this they flicker through each other.
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glCallList(list);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glPopAttrib();
        RenderHelper.enableStandardItemLighting();
        GL11.glPopMatrix();
    }

    private int list(World world, PlantLook look, int frame, int light) {
        Key key = new Key(look.id(), frame, light);
        Integer known = lists.get(key);
        if (known != null) {
            return known.intValue();
        }
        if (lists.size() >= MOST_LISTS) {
            Iterator<Integer> oldest = lists.values()
                .iterator();
            delete(oldest.next());
            oldest.remove();
        }
        int made = draw(world, look, frame, light);
        lists.put(key, Integer.valueOf(made));
        return made;
    }

    private static int draw(World world, PlantLook look, int frame, int light) {
        PlantScene scene;
        byte[] cells = look.frames()
            .get(frame);
        try {
            scene = new PlantScene(world, look, cells, light);
        } catch (RuntimeException | LinkageError error) {
            tell(error);
            return 0;
        }
        int list = GLAllocation.generateDisplayLists(1);
        Tessellator tessellator = Tessellator.instance;
        boolean drawn = false;
        GL11.glNewList(list, GL11.GL_COMPILE);
        tessellator.startDrawingQuads();
        try {
            RenderBlocks blocks = new RenderBlocks(scene);
            List<PlantLook.Kind> kinds = look.kinds();
            for (int at = 0; at < cells.length; at += 4) {
                Block block = kinds.get(cells[at + 3])
                    .block();
                drawn |= blocks
                    .renderBlockByRenderType(block, cells[at], cells[at + 1] + PlantScene.FLOOR, cells[at + 2]);
            }
        } catch (RuntimeException | LinkageError error) {
            drawn = false;
            tell(error);
        } finally {
            try {
                tessellator.draw();
            } catch (IllegalStateException alreadyDrawn) {
                // The block that failed had ended the drawing itself.
            }
            GL11.glEndList();
        }
        if (!drawn) {
            GLAllocation.deleteDisplayLists(list);
            return 0;
        }
        return list;
    }

    private static void tell(Throwable error) {
        SccLog.warning(SccLog.Part.PROCESSING, "A plant could not be drawn on its Growth Calculator", error);
    }

    private static void delete(Integer list) {
        if (list.intValue() != 0) {
            GLAllocation.deleteDisplayLists(list.intValue());
        }
    }

    /** Other textures lie in other places of the picture. */
    @SubscribeEvent
    public void texturesChanged(TextureStitchEvent.Post event) {
        for (Integer list : lists.values()) {
            delete(list);
        }
        lists.clear();
    }
}
