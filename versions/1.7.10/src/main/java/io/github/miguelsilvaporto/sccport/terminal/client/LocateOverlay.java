/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT), client/LocateOverlay.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.network.LocateReplyMessage;

/** Boxes, visible through walls, around the storages that hold what was looked for; gold holds the most. */
@SideOnly(Side.CLIENT)
public final class LocateOverlay {

    private static final long SHOW_MILLIS = 20000L;
    private static final long FADE_MILLIS = 3000L;
    private static final int LINES = 5;

    private static final List<LocateReplyMessage.Spot> SPOTS = new ArrayList<LocateReplyMessage.Spot>();
    private static long shownAt;
    /** What the last question was about, for the answer in the chat. */
    private static String asked = "";

    static void asking(String name) {
        asked = name == null ? "" : name;
    }

    public static void clear() {
        SPOTS.clear();
    }

    /** How many storages are shown right now. */
    public static int shown() {
        return System.currentTimeMillis() - shownAt > SHOW_MILLIS ? 0 : SPOTS.size();
    }

    public static void receive(LocateReplyMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        final EntityClientPlayerMP player = mc.thePlayer;
        SPOTS.clear();
        if (player == null) {
            return;
        }
        if (message.spots()
            .isEmpty()) {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.locate.none", asked));
            return;
        }
        SPOTS.addAll(message.spots());
        shownAt = System.currentTimeMillis();
        if (mc.currentScreen instanceof GuiTerminal) {
            player.closeScreen();
        }
        say(
            player,
            EnumChatFormatting.AQUA,
            new ChatComponentTranslation(
                "scc.msg.locate.head",
                asked,
                SccGui.num(message.total()),
                Integer.valueOf(message.places())));
        List<LocateReplyMessage.Spot> near = new ArrayList<LocateReplyMessage.Spot>(SPOTS);
        Collections.sort(near, new Comparator<LocateReplyMessage.Spot>() {

            @Override
            public int compare(LocateReplyMessage.Spot first, LocateReplyMessage.Spot second) {
                boolean firstHere = first.dimension == player.dimension;
                if (firstHere != (second.dimension == player.dimension)) {
                    return firstHere ? -1 : 1;
                }
                return Double.compare(
                    player.getDistanceSq(first.x + 0.5D, first.y + 0.5D, first.z + 0.5D),
                    player.getDistanceSq(second.x + 0.5D, second.y + 0.5D, second.z + 0.5D));
            }
        });
        for (int i = 0; i < near.size() && i < LINES; i++) {
            LocateReplyMessage.Spot spot = near.get(i);
            say(
                player,
                EnumChatFormatting.GRAY,
                new ChatComponentTranslation(
                    spot.dimension == player.dimension ? "scc.msg.locate.line" : "scc.msg.locate.line.dim",
                    SccGui.num(spot.count),
                    nameOf(spot),
                    Integer.valueOf(spot.x),
                    Integer.valueOf(spot.y),
                    Integer.valueOf(spot.z),
                    Integer.valueOf(spot.dimension)));
        }
    }

    private static void say(EntityClientPlayerMP player, EnumChatFormatting color, IChatComponent text) {
        text.getChatStyle()
            .setColor(color);
        player.addChatMessage(text);
    }

    private static String nameOf(LocateReplyMessage.Spot spot) {
        Block block = Block.getBlockById(spot.block);
        if (block == null) {
            return "?";
        }
        try {
            Item item = Item.getItemFromBlock(block);
            return item == null ? block.getLocalizedName()
                : new ItemStack(item, 1, block.damageDropped(spot.meta)).getDisplayName();
        } catch (Throwable foreign) {
            return block.getLocalizedName();
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        long age = System.currentTimeMillis() - shownAt;
        if (SPOTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (age > SHOW_MILLIS || mc.theWorld == null || mc.renderViewEntity == null) {
            SPOTS.clear();
            return;
        }
        long left = SHOW_MILLIS - age;
        float fade = left < FADE_MILLIS ? left / (float) FADE_MILLIS : 1.0F;
        float alpha = Math.max(0.0F, Math.min(1.0F, fade * (0.75F + 0.25F * (float) Math.sin(age / 250.0D))));
        EntityLivingBase view = mc.renderViewEntity;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * event.partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * event.partialTicks;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * event.partialTicks;
        long most = 1L;
        for (LocateReplyMessage.Spot spot : SPOTS) {
            most = Math.max(most, spot.count);
        }
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        try {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glLineWidth(3.0F);
            for (LocateReplyMessage.Spot spot : SPOTS) {
                if (spot.dimension != mc.theWorld.provider.dimensionId) {
                    continue;
                }
                float full = SPOTS.size() < 2 ? 0.0F : (float) Math.sqrt((double) spot.count / most);
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                box(spot.x - camX, spot.y - camY, spot.z - camZ, full, alpha);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                label(mc, spot, spot.x + 0.5D - camX, spot.y + 1.35D - camY, spot.z + 0.5D - camZ, alpha);
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void box(double x, double y, double z, float full, float alpha) {
        Tessellator t = Tessellator.instance;
        double a = -0.01D;
        double b = 1.01D;
        t.startDrawing(GL11.GL_LINES);
        t.setColorRGBA_F(0.39F + 0.61F * full, 0.78F, 0.94F - 0.76F * full, alpha);
        for (int i = 0; i < 4; i++) {
            double p = (i & 1) == 0 ? a : b;
            double q = (i & 2) == 0 ? a : b;
            t.addVertex(x + a, y + p, z + q);
            t.addVertex(x + b, y + p, z + q);
            t.addVertex(x + p, y + a, z + q);
            t.addVertex(x + p, y + b, z + q);
            t.addVertex(x + p, y + q, z + a);
            t.addVertex(x + p, y + q, z + b);
        }
        t.draw();
    }

    private static void label(Minecraft mc, LocateReplyMessage.Spot spot, double x, double y, double z, float alpha) {
        String text = TerminalNumbers.shortNumber(spot.count);
        double far = Math.sqrt(x * x + y * y + z * z);
        float size = 0.025F * (float) Math.max(1.0D, Math.min(6.0D, far / 8.0D));
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(-RenderManager.instance.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(RenderManager.instance.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(-size, -size, size);
        int width = mc.fontRenderer.getStringWidth(text);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(0.0F, 0.0F, 0.0F, alpha * 0.4F);
        t.addVertex(-width / 2 - 1, -1, 0);
        t.addVertex(-width / 2 - 1, 8, 0);
        t.addVertex(width / 2 + 1, 8, 0);
        t.addVertex(width / 2 + 1, -1, 0);
        t.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        mc.fontRenderer
            .drawString(text, -width / 2, 0, Math.max(8, (int) (alpha * 255.0F)) << 24 | (SccGui.ACCENT & 0xFFFFFF));
        GL11.glPopMatrix();
    }
}
