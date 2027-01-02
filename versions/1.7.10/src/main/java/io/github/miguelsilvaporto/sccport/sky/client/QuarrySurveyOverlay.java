/*
 * Part of Super Cool Calculator (Unofficial Port).
 * World boxes and corner marks of the Quarry Survey Tool adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), client/QuarrySurveyOverlay.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.QuarryEngine;
import io.github.miguelsilvaporto.sccport.sky.QuarrySurveyItem;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;

/** Glowing reach, area and corner boxes of a held Quarry Survey Tool. */
@SideOnly(Side.CLIENT)
public final class QuarrySurveyOverlay {

    public static final int ZONE = 0x58D5FF;
    public static final int AREA = 0x7DFFE0;
    public static final int BAD = 0xFF5A5A;
    public static final int CURRENT = 0xE8D24E;

    /** Where the eye is, and how far from it a line may be drawn; set for each picture. */
    private static double eyeX;
    private static double eyeY;
    private static double eyeZ;
    private static double far = 384.0D;
    private static int[] preview;

    public QuarrySurveyOverlay() {}

    public static void preview(int[] fields) {
        preview = fields == null ? null : fields.clone();
    }

    static int[] previewFields() {
        return preview == null ? null : preview.clone();
    }

    private static ItemStack held(Minecraft mc) {
        if (mc == null || mc.thePlayer == null) {
            return null;
        }
        ItemStack stack = mc.thePlayer.getCurrentEquippedItem();
        return stack != null && stack.getItem() instanceof QuarrySurveyItem ? stack : null;
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.theWorld == null
                || mc.thePlayer == null
                || mc.renderViewEntity == null
                || event == null) {
                return;
            }
            World world = mc.theWorld;
            ItemStack held = held(mc);
            QuarrySurveyItem.Survey survey = QuarrySurveyItem.survey(held);
            if (survey == null || world.provider == null || survey.dimension() != world.provider.dimensionId) {
                preview = null;
                return;
            }
            boolean previewing = preview != null && mc.currentScreen instanceof QuarrySurveyScreen
                && preview.length == 6;
            if (!previewing) {
                preview = null;
            } else {
                survey = survey.withPoints(null, null, preview, true);
            }
            EntityLivingBase view = mc.renderViewEntity;
            float partial = event.partialTicks;
            double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
            double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
            double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
            eyeX = camX;
            eyeY = camY;
            eyeZ = camZ;
            // The game cuts off what lies further away; the original draws up to this distance as well.
            far = Math.max(48.0D, mc.gameSettings.renderDistanceChunks * 16.0D * 1.6D);
            float ticks = (world.getTotalWorldTime() % 24000L) + (float) (world.getWorldTime() % 24000L) * 0.0F;
            float pulse = 0.78F + 0.22F * (float) Math.sin(ticks * 0.14F);
            int tierColor = StarQuarryRenderer.colour(survey.sccTier()) & 0xFFFFFF;
            QuarryEngine.Area area = survey.area();
            QuarrySurveyItem.Pos a = survey.a();
            boolean waitingB = a != null && survey.b() == null;
            int top = Math.max(survey.coreY(), area.maxY()) + 6;
            if (a != null) {
                top = Math.max(top, a.y() + 4);
            }
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GL11.glPushMatrix();
            try {
                GL11.glTranslated(-camX, -camY, -camZ);
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_FOG);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false);
                GL11.glLineWidth(2.0F);
                if (waitingB) {
                    drawBox(survey.reachBox(top), tierColor, 0.32F * pulse, false);
                    drawBox(survey.boxForB(a, top), ZONE, 0.95F * pulse, true);
                    drawPoint(a);
                } else if (survey.custom()) {
                    drawBox(survey.reachBox(top), tierColor, 0.30F * pulse, false);
                    drawBox(survey.areaBox(), AREA, 0.95F * pulse, true);
                    if (survey.a() != null) {
                        drawPoint(survey.a());
                    }
                    if (survey.b() != null) {
                        drawPoint(survey.b());
                    }
                } else {
                    drawBox(survey.reachBox(top), tierColor, 0.90F * pulse, true);
                    drawBox(survey.areaBox(), CURRENT, 0.45F * pulse, false);
                }
                if (!previewing && mc.objectMouseOver != null
                    && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                    int hx = mc.objectMouseOver.blockX;
                    int hy = mc.objectMouseOver.blockY;
                    int hz = mc.objectMouseOver.blockZ;
                    TileEntity tile = world.blockExists(hx, hy, hz) ? world.getTileEntity(hx, hy, hz) : null;
                    boolean quarry = tile instanceof TileEntityStarQuarry
                        || (world.blockExists(hx, hy, hz) && world.getBlock(hx, hy, hz) instanceof BlockStarQuarry);
                    if (!quarry) {
                        QuarrySurveyItem.Pos hovered = new QuarrySurveyItem.Pos(hx, hy, hz);
                        boolean ok = waitingB ? survey.fitsB(a, hovered) : survey.reaches(hovered);
                        drawBox(
                            AxisAlignedBB.getBoundingBox(hx, hy, hz, hx + 1, hy + 1, hz + 1)
                                .expand(0.01D, 0.01D, 0.01D),
                            ok ? (waitingB ? AREA : ZONE) : BAD,
                            0.9F,
                            false);
                        if (waitingB && ok) {
                            int[] fields = survey.fieldsFor(a, hovered);
                            QuarrySurveyItem.Survey shown = survey.withPoints(null, null, fields, true);
                            drawBox(shown.areaBox(), AREA, 0.4F * pulse, false);
                        }
                    }
                }
            } finally {
                GL11.glPopMatrix();
                GL11.glPopAttrib();
            }
            drawLabels(mc, survey, area, camX, camY, camZ, waitingB, top);
        } catch (Throwable ignored) {
            // A world overlay must never break rendering.
        }
    }

    private static void drawBox(AxisAlignedBB box, int rgb, float alpha, boolean glow) {
        if (box == null) {
            return;
        }
        double x1 = box.minX - 0.02D;
        double y1 = box.minY - 0.02D;
        double z1 = box.minZ - 0.02D;
        double x2 = box.maxX + 0.02D;
        double y2 = box.maxY + 0.02D;
        double z2 = box.maxZ + 0.02D;
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        if (glow && box.maxX - box.minX <= far
            && box.maxZ - box.minZ <= far
            && inReach(x1, y1, z1)
            && inReach(x2, y2, z2)) {
            Tessellator faces = Tessellator.instance;
            faces.startDrawingQuads();
            faces.setColorRGBA_F(r, g, b, alpha * 0.12F);
            quad(faces, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
            quad(faces, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2);
            quad(faces, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1);
            quad(faces, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
            quad(faces, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
            quad(faces, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1);
            faces.draw();
        }
        Tessellator lines = Tessellator.instance;
        lines.startDrawing(GL11.GL_LINES);
        lines.setColorRGBA_F(r, g, b, Math.max(0.05F, Math.min(1.0F, alpha)));
        edge(lines, x1, y1, z1, x2, y1, z1);
        edge(lines, x2, y1, z1, x2, y1, z2);
        edge(lines, x2, y1, z2, x1, y1, z2);
        edge(lines, x1, y1, z2, x1, y1, z1);
        edge(lines, x1, y2, z1, x2, y2, z1);
        edge(lines, x2, y2, z1, x2, y2, z2);
        edge(lines, x2, y2, z2, x1, y2, z2);
        edge(lines, x1, y2, z2, x1, y2, z1);
        edge(lines, x1, y1, z1, x1, y2, z1);
        edge(lines, x2, y1, z1, x2, y2, z1);
        edge(lines, x2, y1, z2, x2, y2, z2);
        edge(lines, x1, y1, z2, x1, y2, z2);
        lines.draw();
    }

    private static void quad(Tessellator tessellator, double ax, double ay, double az, double bx, double by, double bz,
        double cx, double cy, double cz, double dx, double dy, double dz) {
        tessellator.addVertex(ax, ay, az);
        tessellator.addVertex(bx, by, bz);
        tessellator.addVertex(cx, cy, cz);
        tessellator.addVertex(dx, dy, dz);
    }

    private static boolean inReach(double x, double y, double z) {
        return distance(x, y, z) <= far;
    }

    private static double distance(double x, double y, double z) {
        double dx = x - eyeX;
        double dy = y - eyeY;
        double dz = z - eyeZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * One line in short pieces. The reach of a high tier is a thousand blocks wide: drawn as it is, the game cuts
     * the line where the view ends, and that end walks along with the player. What is too far is pulled closer on
     * the same line of sight instead, as the original does, so that the whole box is seen in its real direction.
     */
    private static void edge(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2,
        double z2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        int pieces = (int) Math.max(1.0D, Math.min(200.0D, Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / 10.0D)));
        double[] from = pull(x1, y1, z1, eyeX, eyeY, eyeZ, far);
        for (int piece = 1; piece <= pieces; piece++) {
            double part = (double) piece / pieces;
            double[] to = pull(x1 + dx * part, y1 + dy * part, z1 + dz * part, eyeX, eyeY, eyeZ, far);
            tessellator.addVertex(from[0], from[1], from[2]);
            tessellator.addVertex(to[0], to[1], to[2]);
            from = to;
        }
    }

    /** The point itself, or the one at the given distance from the eye in the same direction. */
    static double[] pull(double x, double y, double z, double fromX, double fromY, double fromZ, double most) {
        double dx = x - fromX;
        double dy = y - fromY;
        double dz = z - fromZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double scale = distance > most ? most / distance : 1.0D;
        return new double[] { fromX + dx * scale, fromY + dy * scale, fromZ + dz * scale };
    }

    private static void drawPoint(QuarrySurveyItem.Pos point) {
        if (point == null) {
            return;
        }
        drawBox(
            AxisAlignedBB.getBoundingBox(point.x(), point.y(), point.z(), point.x() + 1, point.y() + 1, point.z() + 1)
                .expand(0.03D, 0.03D, 0.03D),
            ZONE,
            1.0F,
            false);
    }

    private void drawLabels(Minecraft mc, QuarrySurveyItem.Survey survey, QuarryEngine.Area area, double camX,
        double camY, double camZ, boolean waitingB, int top) {
        FontRenderer font = mc.fontRenderer;
        if (font == null) {
            return;
        }
        EntityPlayer player = mc.thePlayer;
        if (survey.a() != null) {
            drawLabel(
                font,
                player,
                "A",
                survey.a()
                    .x() + 0.5D,
                survey.a()
                    .y() + 2.2D,
                survey.a()
                    .z() + 0.5D,
                ZONE,
                camX,
                camY,
                camZ);
        }
        if (survey.b() != null) {
            drawLabel(
                font,
                player,
                "B",
                survey.b()
                    .x() + 0.5D,
                survey.b()
                    .y() + 2.2D,
                survey.b()
                    .z() + 0.5D,
                AREA,
                camX,
                camY,
                camZ);
        }
        if (waitingB) {
            String size = area.sizeX() + " \u00d7 " + area.sizeZ() + " \u00d7 " + area.sizeY();
            drawLabel(
                font,
                player,
                size,
                survey.coreX() + 0.5D,
                top + 1.0D,
                survey.coreZ() + 0.5D,
                AREA,
                camX,
                camY,
                camZ);
            return;
        }
        String size = area.sizeX() + " \u00d7 " + area.sizeZ() + " \u00d7 " + area.sizeY();
        double labelX = (area.minX() + area.maxX() + 1) / 2.0D;
        double labelY = Math
            .min(area.maxY() + 2.5D, area.maxY() + Math.min(40.0D, Math.max(area.sizeX(), area.sizeZ()) * 0.12D));
        double labelZ = (area.minZ() + area.maxZ() + 1) / 2.0D;
        drawLabel(font, player, size, labelX, labelY, labelZ, survey.custom() ? AREA : CURRENT, camX, camY, camZ);
    }

    private static void drawLabel(FontRenderer font, EntityPlayer player, String text, double wx, double wy, double wz,
        int rgb, double camX, double camY, double camZ) {
        if (text == null || text.isEmpty()) {
            return;
        }
        double dx = wx - camX;
        double dy = wy - camY;
        double dz = wz - camZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float scale = 0.025F * (float) Math.max(1.0D, Math.min(16.0D, distance / 8.0D));
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(dx, dy, dz);
            GL11.glNormal3f(0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-player.rotationYaw, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(player.rotationPitch, 1.0F, 0.0F, 0.0F);
            GL11.glScalef(-scale, -scale, scale);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            int width = font.getStringWidth(text);
            font.drawStringWithShadow(text, -width / 2, 0, 0xFF000000 | rgb);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
