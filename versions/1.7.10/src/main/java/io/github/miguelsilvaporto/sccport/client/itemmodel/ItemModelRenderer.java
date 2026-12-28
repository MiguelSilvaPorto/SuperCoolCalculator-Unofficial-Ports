/*
 * Part of Super Cool Calculator (Unofficial Port).
 * IItemRenderer drawing the original 1.7.3 item models in 1.7.10:
 * display transforms converted to the matrices already applied by 1.7.10, cached vertex
 * batches, item atlas icons, full-bright emissive parts, design tint, animation and glint.
 * See docs/research/item-models.md and licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.itemmodel;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.itemmodel.FirstPersonUse;
import io.github.miguelsilvaporto.sccport.itemmodel.ItemModelCatalog;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelBatch;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelNode;
import io.github.miguelsilvaporto.sccport.tools.BrushDesigns;
import io.github.miguelsilvaporto.sccport.tools.DesignBrushItem;

@SideOnly(Side.CLIENT)
public final class ItemModelRenderer implements IItemRenderer {

    private static final ResourceLocation GLINT_TEXTURE = new ResourceLocation(
        "textures/misc/enchanted_item_glint.png");
    private static final FloatBuffer MATRIX_BUFFER = ByteBuffer.allocateDirect(64)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer();

    private static final int PUSH_ATTRIB_BITS = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_DEPTH_BUFFER_BIT
        | GL11.GL_CURRENT_BIT
        | GL11.GL_TEXTURE_BIT
        | GL11.GL_LIGHTING_BIT
        | GL11.GL_TRANSFORM_BIT
        | GL11.GL_POLYGON_BIT
        | GL11.GL_LINE_BIT
        | GL11.GL_POINT_BIT;

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return ItemModelClient.handles(item, type);
    }

    /** Decide from the catalog entry alone; the GUI item of flat models stays the vanilla icon. */
    public static boolean handlesEntry(ItemModelCatalog.Entry entry, ItemRenderType type) {
        if (entry == null) {
            return false;
        }
        if (type == ItemRenderType.INVENTORY) {
            return !entry.flatGui;
        }
        return type == ItemRenderType.ENTITY || type == ItemRenderType.EQUIPPED
            || type == ItemRenderType.EQUIPPED_FIRST_PERSON;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        switch (helper) {
            case ENTITY_ROTATION:
                return true;
            case ENTITY_BOBBING:
                // Forge subtracts the bob only when this is false: keep the bob on the ground,
                // cancel RenderItem's 0.1 bob inside an item frame.
                return !(type == ItemRenderType.ENTITY && RenderItem.renderInFrame);
            case BLOCK_3D:
                // In an item frame the plain 0.5 scale is used (no block-only 1.25/rotate frame
                // transform); elsewhere RenderEntityItem scales 0.5 for the 3D model.
                return !(type == ItemRenderType.ENTITY && RenderItem.renderInFrame);
            case EQUIPPED_BLOCK:
                return type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON;
            case INVENTORY_BLOCK:
            default:
                return false;
        }
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        if (item == null || item.getItem() == null) {
            return;
        }
        ItemModelCatalog.Entry entry = ItemModelClient.entryFor(item.getItem());
        if (entry == null) {
            return;
        }
        int context;
        if (type == ItemRenderType.INVENTORY) {
            context = ModelNode.CONTEXT_GUI;
        } else if (type == ItemRenderType.EQUIPPED) {
            context = ModelNode.CONTEXT_EQUIPPED;
        } else if (type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            context = ModelNode.CONTEXT_FIRST_PERSON;
        } else if (type == ItemRenderType.ENTITY) {
            context = RenderItem.renderInFrame ? ModelNode.CONTEXT_FRAME : ModelNode.CONTEXT_GROUND;
        } else {
            return;
        }

        EntityLivingBase living = null;
        World world = null;
        if (data != null && data.length > 1 && data[1] != null) {
            if (data[1] instanceof EntityLivingBase) {
                living = (EntityLivingBase) data[1];
                world = living.worldObj;
            } else if (data[1] instanceof EntityItem) {
                world = ((EntityItem) data[1]).worldObj;
            }
        }
        ModelNode view = ItemModelClient.select(item, entry, living, world, context);
        if (view == null || view.batches.isEmpty()) {
            return;
        }
        float[] matrix = view.matrix(context);
        if (context == ModelNode.CONTEXT_FIRST_PERSON && living instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) living;
            if (player.getItemInUseCount() > 0 && item.getItemUseAction() == EnumAction.bow) {
                float used = item.getMaxItemUseDuration()
                    - (player.getItemInUseCount() - ItemModelClient.partialTicks + 1.0F);
                matrix = view.firstPersonMatrix(FirstPersonUse.bowBase(used));
            }
        }
        draw(view, item, type, context, matrix);
    }

    private static void applyMatrix(float[] matrix) {
        MATRIX_BUFFER.clear();
        MATRIX_BUFFER.put(matrix);
        MATRIX_BUFFER.flip();
        GL11.glMultMatrix(MATRIX_BUFFER);
    }

    private static void draw(ModelNode view, ItemStack stack, ItemRenderType type, int context, float[] matrix) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return;
        }
        TextureManager textureManager = minecraft.getTextureManager();
        boolean inventory = context == ModelNode.CONTEXT_GUI;
        boolean frontGui = view.frontGui;
        int design = ItemModelClient.designColor(stack);
        boolean brush = stack.getItem() instanceof DesignBrushItem;
        if (brush) {
            design = BrushDesigns.color(DesignBrushItem.design(stack));
        }
        float designR = design < 0 ? 1.0F : (design >> 16 & 255) / 255.0F;
        float designG = design < 0 ? 1.0F : (design >> 8 & 255) / 255.0F;
        float designB = design < 0 ? 1.0F : (design & 255) / 255.0F;

        GL11.glPushAttrib(PUSH_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            applyMatrix(matrix);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            textureManager.bindTexture(TextureMap.locationItemsTexture);

            for (int i = 0; i < view.batches.size(); i++) {
                ModelBatch batch = view.batches.get(i);
                IIcon icon = ItemModelClient.iconFor(batch.texture);
                if (icon == null) {
                    continue;
                }
                float shade = batch.shadeFactor;
                if (inventory && (frontGui || !batch.shaded)) {
                    shade = 1.0F;
                }
                float r = shade;
                float g = shade;
                float b = shade;
                if ((batch.tintIndex == 1 || brush && batch.tintIndex == 0) && design >= 0) {
                    r *= designR;
                    g *= designG;
                    b *= designB;
                }
                GL11.glColor4f(r, g, b, 1.0F);
                if (batch.translucent) {
                    GL11.glEnable(GL11.GL_BLEND);
                    OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
                    GL11.glDepthMask(false);
                } else {
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glDepthMask(true);
                }
                Tessellator tessellator = Tessellator.instance;
                tessellator.startDrawingQuads();
                if (inventory || batch.emissive) {
                    tessellator.setBrightness(0xF000F0);
                }
                int count = batch.vertexCount();
                for (int v = 0; v < count; v++) {
                    int p = v * 3;
                    int t = v * 2;
                    tessellator.setNormal(batch.normals[p], batch.normals[p + 1], batch.normals[p + 2]);
                    double u = icon.getInterpolatedU((double) batch.uvs[t] * 16.0D);
                    double vv = icon.getInterpolatedV((double) batch.uvs[t + 1] * 16.0D);
                    tessellator
                        .addVertexWithUV(batch.positions[p], batch.positions[p + 1], batch.positions[p + 2], u, vv);
                }
                tessellator.draw();
            }

            if (stack.hasEffect()) {
                drawGlint(view, textureManager, inventory);
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDepthMask(true);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** Draws the enchantment glint over the same cached vertices; UV matrix is done on the CPU. */
    private static void drawGlint(ModelNode view, TextureManager textureManager, boolean inventory) {
        GL11.glDepthFunc(GL11.GL_EQUAL);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE, 1, 0);
        textureManager.bindTexture(GLINT_TEXTURE);
        float glintR = 0.5F * 0.76F;
        float glintG = 0.25F * 0.76F;
        float glintB = 0.8F * 0.76F;
        GL11.glColor4f(glintR, glintG, glintB, 1.0F);

        long now = System.currentTimeMillis();
        for (int pass = 0; pass < 2; pass++) {
            float period = pass == 0 ? 3000.0F : 4873.0F;
            float shift = (now % (long) period) / period * 8.0F;
            float translate = pass == 0 ? shift : -shift;
            float angle = pass == 0 ? -50.0F : 10.0F;
            double radians = Math.toRadians(angle);
            float cos = (float) Math.cos(radians);
            float sin = (float) Math.sin(radians);
            for (int i = 0; i < view.batches.size(); i++) {
                ModelBatch batch = view.batches.get(i);
                if (ItemModelClient.iconFor(batch.texture) == null) {
                    continue;
                }
                Tessellator tessellator = Tessellator.instance;
                tessellator.startDrawingQuads();
                if (inventory) {
                    tessellator.setBrightness(0xF000F0);
                }
                int count = batch.vertexCount();
                for (int v = 0; v < count; v++) {
                    int p = v * 3;
                    int t = v * 2;
                    float u = batch.uvs[t];
                    float vv = batch.uvs[t + 1];
                    float ru = u * cos - vv * sin;
                    float rv = u * sin + vv * cos;
                    float gu = (ru + translate) * 0.125F;
                    float gv = rv * 0.125F;
                    tessellator.setNormal(batch.normals[p], batch.normals[p + 1], batch.normals[p + 2]);
                    tessellator
                        .addVertexWithUV(batch.positions[p], batch.positions[p + 1], batch.positions[p + 2], gu, gv);
                }
                tessellator.draw();
            }
        }
        GL11.glDepthMask(true);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
    }
}
