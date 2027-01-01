/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crosshair text for the core the player is looking at; texts adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX) assets/scc/lang/en_us.json and pt_br.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.structure.StructureBuilder;
import io.github.miguelsilvaporto.sccport.structure.StructureHintText;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;

/**
 * Short construction hint for the core at the crosshair. It only computes anything when the
 * crosshair is on a core and the player holds a part for that core; the survey comes from the
 * same cached shared definition as the ghosts (at most two scans per second).
 */
@SideOnly(Side.CLIENT)
public final class StructureHintHud {

    private StructureSurvey cachedSurvey;
    private StructureKind cachedKind;
    private int cachedSize;
    private String cachedLanguage;
    private String cachedTitle;
    private String cachedMissing;

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.currentScreen != null
            || minecraft.thePlayer == null
            || minecraft.theWorld == null) {
            return;
        }
        EntityPlayer player = minecraft.thePlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() == null) {
            return;
        }
        MovingObjectPosition hit = minecraft.objectMouseOver;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return;
        }
        World world = minecraft.theWorld;
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (!world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        StructureKind kind = StructureKind.ofCore(block);
        if (kind == null) {
            return;
        }
        int size = kind.sizeOf(block);
        if (!kind.holdsPart(held.getItem(), size, block)) {
            return;
        }
        StructureSurvey survey = StructureGhostCache.get(world, x, y, z, kind, size);
        if (survey == null || survey.missing()
            .isEmpty()) {
            return;
        }
        String language = minecraft.gameSettings == null ? "" : minecraft.gameSettings.language;
        if (survey != cachedSurvey || kind != cachedKind || size != cachedSize || !language.equals(cachedLanguage)) {
            cachedSurvey = survey;
            cachedKind = kind;
            cachedSize = size;
            cachedLanguage = language;
            cachedTitle = StructureHintText.title(kind, size, survey);
            cachedMissing = StructureHintText.missingLine(survey);
        }
        StructurePartKind part = StructureBuilder.part(kind, size, held.getItem());
        String build = part == null || survey.missingCount(part) == 0 ? null
            : StructureHintText.tr("scc.hud.structure.build", "Hold right-click here: the parts go to their places");
        draw(event, minecraft.fontRenderer, cachedTitle, cachedMissing, build);
    }

    private static void draw(RenderGameOverlayEvent.Post event, FontRenderer font, String title, String missing,
        String build) {
        if (font == null) {
            return;
        }
        int titleWidth = title == null ? 0 : font.getStringWidth(title);
        int width = Math.max(titleWidth, font.getStringWidth(missing));
        width = Math.max(width, build == null ? 0 : font.getStringWidth(build));
        int lines = (title == null ? 1 : 2) + (build == null ? 0 : 1);
        int scaledWidth = event.resolution.getScaledWidth();
        int scaledHeight = event.resolution.getScaledHeight();
        int x = (scaledWidth - width) / 2;
        int y = scaledHeight - 59 - lines * 10;
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LINE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Gui.drawRect(x - 4, y - 3, x + width + 4, y + lines * 10 + 1, 0x90000000);
            int lineY = y;
            if (title != null) {
                font.drawStringWithShadow(title, x, lineY, 0xFFD27A);
                lineY += 10;
            }
            font.drawStringWithShadow(missing, x, lineY, 0xE6F7FF);
            if (build != null) {
                font.drawStringWithShadow(build, x, lineY + 10, 0x7DE08A);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            cachedSurvey = null;
            cachedTitle = null;
            cachedMissing = null;
            StructureGhostCache.clear();
        }
    }
}
