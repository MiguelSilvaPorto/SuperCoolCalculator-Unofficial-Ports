/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Pocket wheel adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/PocketWheelScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tools.PocketActionMessage;
import io.github.miguelsilvaporto.sccport.tools.StellarPocket;
import io.github.miguelsilvaporto.sccport.tools.ToolsClientKeys;
import io.github.miguelsilvaporto.sccport.tools.ToolsNetwork;

/** Radial G-key tool wheel with tap, hold, page and sticky behaviour of the original. */
@SideOnly(Side.CLIENT)
public final class GuiPocketWheel extends GuiScreen {

    public static final float INNER = 30.0F;
    public static final float OUTER = 72.0F;
    public static final float DEAD_ZONE = 24.0F;
    public static final long TAP_MS = 250L;
    public static final float ITEM_RADIUS = 51.0F;
    public static final int SLOTS_PER_PAGE = 9;

    /** ChatFormatting.GRAY of the original. */
    private static final int GRAY = 0xAAAAAA;
    private static final RenderItem ITEM_RENDER = new RenderItem();

    private final ItemStack pocket;
    private final ItemStack[] items;
    private final long openedAt = System.currentTimeMillis();
    private int page;
    private int hovered = -1;
    private boolean centre;
    private boolean sticky;
    private boolean released;
    private int ticks;

    private GuiPocketWheel(ItemStack pocket) {
        this.pocket = pocket;
        this.items = StellarPocket.contents(pocket);
    }

    public static void open() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        if (mc.currentScreen != null) {
            return;
        }
        EntityPlayer player = mc.thePlayer;
        ItemStack pocket = StellarPocket.find(player);
        if (pocket == null) {
            SccNotices.actionBar(
                player,
                new net.minecraft.util.ChatComponentTranslation("scc.pocket.none")
                    .setChatStyle(new net.minecraft.util.ChatStyle().setColor(EnumChatFormatting.GRAY)));
            return;
        }
        mc.displayGuiScreen(new GuiPocketWheel(pocket));
    }

    public static int pagesFor(int size) {
        return Math.max(1, (size + SLOTS_PER_PAGE - 1) / SLOTS_PER_PAGE);
    }

    public static int slotAt(double dx, double dy, float wedgeAngle, int first, int count) {
        if (dx * dx + dy * dy < DEAD_ZONE * DEAD_ZONE || dx * dx + dy * dy >= 102.0D * 102.0D) {
            return -1;
        }
        double angle = Math.toDegrees(Math.atan2(dx, -dy));
        if (angle < 0.0D) {
            angle += 360.0D;
        }
        int local = (int) Math.round(angle / wedgeAngle) % Math.max(1, count);
        return first + local;
    }

    @Override
    public void initGui() {
        super.initGui();
        if (fontRendererObj == null && mc != null) {
            fontRendererObj = mc.fontRenderer;
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private int pages() {
        return pagesFor(items.length);
    }

    private int first() {
        return page * SLOTS_PER_PAGE;
    }

    private int count() {
        return Math.min(SLOTS_PER_PAGE, Math.max(0, items.length - first()));
    }

    private boolean empty(int index) {
        return index < 0 || index >= items.length || items[index] == null || items[index].stackSize <= 0;
    }

    private boolean handFits() {
        Minecraft mc = mc();
        if (mc == null || mc.thePlayer == null) {
            return false;
        }
        return StellarPocket.fits(mc.thePlayer.getCurrentEquippedItem());
    }

    private boolean aimsAtBlock() {
        Minecraft mc = mc();
        return mc != null && mc.theWorld != null
            && mc.objectMouseOver != null
            && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
    }

    private boolean hasTools() {
        for (ItemStack stack : items) {
            if (stack != null && stack.stackSize > 0) {
                return true;
            }
        }
        return false;
    }

    private Minecraft mc() {
        return mc;
    }

    private static int keyCode() {
        return ToolsClientKeys.POCKET.getKeyCode();
    }

    static boolean keyStillDown() {
        int code = keyCode();
        if (code > 0) {
            return Keyboard.isKeyDown(code);
        }
        if (code < 0) {
            return Mouse.isButtonDown(code + 100);
        }
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ticks++;
        if (!sticky && !released && ticks >= 2 && mc != null) {
            int code = keyCode();
            if (code != 0 && !keyStillDown()) {
                onRelease();
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (sticky && keyCode == keyCode()) {
            if (handFits()) {
                send(StellarPocket.PUT_AWAY, 0);
            }
            close();
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
            return;
        }
        int digit = -1;
        if (typedChar >= '1' && typedChar <= '9') {
            digit = typedChar - '1';
        } else if (keyCode >= Keyboard.KEY_1 && keyCode <= Keyboard.KEY_9) {
            digit = keyCode - Keyboard.KEY_1;
        }
        if (digit >= 0) {
            int absolute = first() + digit;
            if (absolute < items.length && !empty(absolute)) {
                send(StellarPocket.TAKE, absolute);
                close();
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && pages() > 1) {
            page = ((page + (wheel > 0 ? -1 : 1)) % pages() + pages()) % pages();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        updateHover(mouseX, mouseY);
        if (button == 0) {
            if (openButton(mouseX, mouseY)) {
                send(StellarPocket.OPEN, 0);
                close();
                return;
            }
            if (centre) {
                if (handFits()) {
                    send(StellarPocket.PUT_AWAY, 0);
                }
                close();
                return;
            }
            if (hovered >= 0 && !empty(hovered)) {
                send(StellarPocket.TAKE, hovered);
                close();
                return;
            }
        }
        if (sticky && keyCode() < 0 && button + 100 == keyCode()) {
            if (handFits()) {
                send(StellarPocket.PUT_AWAY, 0);
            }
            close();
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void close() {
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    private void send(int action, int slot) {
        ToolsNetwork.sendToServer(new PocketActionMessage(action, slot));
    }

    private void onRelease() {
        if (released) {
            return;
        }
        released = true;
        boolean tap = System.currentTimeMillis() - openedAt < TAP_MS;
        if (hovered >= 0 && !empty(hovered)) {
            send(StellarPocket.TAKE, hovered);
            close();
        } else if (tap && aimsAtBlock() && hasTools()) {
            send(StellarPocket.BEST_TOOL, 0);
            close();
        } else if (tap && handFits()) {
            send(StellarPocket.PUT_AWAY, 0);
            close();
        } else if (tap) {
            sticky = true;
        } else {
            close();
        }
    }

    private int buttonY() {
        return height / 2 + 72 + 14;
    }

    private boolean openButton(double mouseX, double mouseY) {
        if (fontRendererObj == null) {
            return false;
        }
        String text = StatCollector.translateToLocal("scc.pocket.open");
        int width = fontRendererObj.getStringWidth(text) + 10;
        int y = buttonY();
        return mouseX >= this.width / 2.0D - width / 2.0D && mouseX <= this.width / 2.0D + width / 2.0D
            && mouseY >= y - 2
            && mouseY <= y + 10;
    }

    private void updateHover(int mouseX, int mouseY) {
        float cx = width / 2.0F;
        float cy = height / 2.0F;
        int visible = Math.max(1, count());
        float wedge = 360.0F / visible;
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        centre = dx * dx + dy * dy < DEAD_ZONE * DEAD_ZONE;
        hovered = centre ? -1 : slotAt(dx, dy, wedge, first(), visible);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateHover(mouseX, mouseY);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        try {
            float cx = width / 2.0F;
            float cy = height / 2.0F;
            int visible = Math.max(1, count());
            float wedge = 360.0F / visible;
            for (int i = 0; i < visible; i++) {
                int absolute = first() + i;
                boolean has = !empty(absolute);
                boolean hot = hovered == absolute && has;
                int color = hot ? (SccGui.ACCENT & 0xFFFFFF) | 0xE0000000
                    : (has ? (SccGui.HEADER & 0xFFFFFF) | 0xC8000000 : (SccGui.PANEL & 0xFFFFFF) | 0x90000000);
                wedge(
                    cx,
                    cy,
                    hot ? 28.0F : INNER,
                    hot ? 76.0F : OUTER,
                    i * wedge - wedge / 2.0F + 1.0F,
                    i * wedge + wedge / 2.0F - 1.0F,
                    color);
            }
            wedge(
                cx,
                cy,
                0.0F,
                26.0F,
                0.0F,
                360.0F,
                centre && handFits() ? (SccGui.ACCENT & 0xFFFFFF) | 0xC0000000 : (SccGui.BG & 0xFFFFFF) | 0xC8000000);
            // Only the wedges are plain colour; items and letters need their texture.
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            // Items on the ring, then the main-hand item in the middle, with item light.
            ItemLight.gui();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            ITEM_RENDER.zLevel = 200.0F;
            for (int i = 0; i < visible; i++) {
                int absolute = first() + i;
                double angle = Math.toRadians(i * wedge);
                int x = Math.round(cx + (float) Math.sin(angle) * ITEM_RADIUS) - 8;
                int y = Math.round(cy - (float) Math.cos(angle) * ITEM_RADIUS) - 8;
                if (!empty(absolute)) {
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    ITEM_RENDER
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), items[absolute], x, y);
                    ITEM_RENDER
                        .renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), items[absolute], x, y);
                }
            }
            Minecraft minecraft = mc();
            ItemStack main = minecraft != null && minecraft.thePlayer != null
                ? minecraft.thePlayer.getCurrentEquippedItem()
                : null;
            if (main != null && main.stackSize > 0) {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                ITEM_RENDER.renderItemAndEffectIntoGUI(
                    fontRendererObj,
                    mc.getTextureManager(),
                    main,
                    (int) cx - 8,
                    (int) cy - 8);
            }
            ITEM_RENDER.zLevel = 0.0F;
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            for (int i = 0; i < visible; i++) {
                int absolute = first() + i;
                double angle = Math.toRadians(i * wedge);
                int x = Math.round(cx + (float) Math.sin(angle) * ITEM_RADIUS) - 8;
                int y = Math.round(cy - (float) Math.cos(angle) * ITEM_RADIUS) - 8;
                if (empty(absolute)) {
                    drawCenteredString(fontRendererObj, String.valueOf(i + 1), x + 8, y + 4, 0x60FFFFFF);
                } else if (i < 9) {
                    fontRendererObj.drawStringWithShadow(String.valueOf(i + 1), x + 13, y - 4, SccGui.MUTED);
                }
            }

            String desc;
            int descColor = SccGui.TEXT;
            if (hovered >= 0 && !empty(hovered)) {
                desc = safeName(items[hovered]);
            } else if (centre && handFits()) {
                ItemStack hand = minecraft.thePlayer.getCurrentEquippedItem();
                desc = String.format(StatCollector.translateToLocal("scc.pocket.putaway"), safeName(hand));
                descColor = 0xFFFF55;
            } else if (StellarPocket.used(pocket) == 0) {
                desc = StatCollector.translateToLocal("scc.pocket.empty");
                descColor = GRAY;
            } else {
                desc = StatCollector.translateToLocal(sticky ? "scc.pocket.hint.click" : "scc.pocket.hint.hold");
                descColor = GRAY;
            }
            int descY = (int) (cy - OUTER - 20.0F);
            int descWidth = fontRendererObj.getStringWidth(desc);
            SccGui.rect(
                (int) cx - descWidth / 2 - 4,
                descY - 3,
                (int) cx + descWidth / 2 + 4,
                descY + 10,
                (SccGui.BG & 0xFFFFFF) | 0xD8000000);
            drawCenteredString(fontRendererObj, desc, (int) cx, descY, descColor);

            int openY = buttonY();
            if (pages() > 1) {
                drawCenteredString(fontRendererObj, (page + 1) + " / " + pages(), (int) cx, openY - 12, SccGui.MUTED);
            }
            String openText = StatCollector.translateToLocal("scc.pocket.open");
            int openWidth = fontRendererObj.getStringWidth(openText) + 10;
            boolean overOpen = openButton(mouseX, mouseY);
            SccGui.rect(
                (int) cx - openWidth / 2,
                openY - 2,
                (int) cx + openWidth / 2,
                openY + 10,
                overOpen ? (SccGui.ACCENT & 0xFFFFFF) | 0xE0000000 : (SccGui.HEADER & 0xFFFFFF) | 0xD0000000);
            drawCenteredString(fontRendererObj, openText, (int) cx, openY, SccGui.TEXT);
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    private static String safeName(ItemStack stack) {
        if (stack == null) {
            return "";
        }
        try {
            return stack.getDisplayName();
        } catch (Throwable ignored) {
            return "?";
        }
    }

    private static void wedge(float cx, float cy, float inner, float outer, float from, float to, int argb) {
        int segments = Math.max(2, (int) Math.ceil((to - from) / 4.0F));
        float step = (to - from) / segments;
        float alpha = ((argb >>> 24) & 0xFF) / 255.0F;
        float red = ((argb >> 16) & 0xFF) / 255.0F;
        float green = ((argb >> 8) & 0xFF) / 255.0F;
        float blue = (argb & 0xFF) / 255.0F;
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (int i = 0; i < segments; i++) {
            double a = Math.toRadians(from + i * step);
            double b = Math.toRadians(from + (i + 1) * step);
            float sa = (float) Math.sin(a);
            float ca = (float) Math.cos(a);
            float sb = (float) Math.sin(b);
            float cb = (float) Math.cos(b);
            tessellator.setColorRGBA_F(red, green, blue, alpha);
            tessellator.addVertex(cx + sa * inner, cy - ca * inner, 0.0D);
            tessellator.addVertex(cx + sb * inner, cy - cb * inner, 0.0D);
            tessellator.addVertex(cx + sb * outer, cy - cb * outer, 0.0D);
            tessellator.addVertex(cx + sa * outer, cy - ca * outer, 0.0D);
        }
        tessellator.draw();
    }
}
