/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finished-order toast and the "Details of the last finished order" key, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) client/JobToast.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.jobs.JobToastMessage;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Toast box in the top right and the key opening the details of the last finished order. */
@SideOnly(Side.CLIENT)
public final class JobToast {

    public static final KeyBinding KEY = new KeyBinding("key.scc.job_details", Keyboard.KEY_J, "key.categories.scc");
    private static final long SHOW_MILLIS = 7000L;
    private static final long LAST_VALID_MILLIS = 30L * 60L * 1000L;
    private static final int W = 200;
    private static final int H = 32;

    private static JobToastMessage last;
    private static long lastAt;
    private static final Deque<JobToastMessage> QUEUE = new ArrayDeque<JobToastMessage>();
    private static JobToastMessage shown;
    private static long shownAt;

    public JobToast() {}

    /** Stores the last finished order and shows it when the toast/notice settings allow. */
    public static void show(JobToastMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        last = message;
        lastAt = System.currentTimeMillis();
        if (wanted(message.isFailed())) {
            if (shown == null) {
                shown = message;
                shownAt = lastAt;
            } else if (QUEUE.size() < 4) {
                QUEUE.addLast(message);
            }
        }
    }

    public static boolean wanted(boolean failed) {
        boolean toast;
        try {
            toast = TerminalClientConfig.get()
                .isJobToast();
        } catch (Throwable ignored) {
            toast = true;
        }
        if (!toast) {
            return false;
        }
        String level = JobNoticeSettings.level();
        if (JobNoticeSettings.OFF.equals(level)) {
            return false;
        }
        return failed || JobNoticeSettings.ALL.equals(level);
    }

    /** Height that the box takes in the top right now, 0 when none is shown; other notices go below it. */
    public static int room() {
        return shown == null || System.currentTimeMillis() - shownAt >= SHOW_MILLIS ? 0 : H + 4;
    }

    public static JobToastMessage last() {
        return last;
    }

    public static void reset() {
        last = null;
        lastAt = 0L;
        shown = null;
        shownAt = 0L;
        QUEUE.clear();
    }

    private static void openLast() {
        if (last == null || System.currentTimeMillis() - lastAt >= LAST_VALID_MILLIS) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        if (mc.currentScreen != null) {
            // closeScreen (not closeContainer): closes the container screen and sends its close packet.
            mc.thePlayer.closeScreen();
        }
        mc.displayGuiScreen(new JobBoardScreen(last.getX(), last.getY(), last.getZ(), last.getSource(), last.getJob()));
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event == null || event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        renderToast();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        long now = System.currentTimeMillis();
        if (shown != null && now - shownAt >= SHOW_MILLIS) {
            shown = QUEUE.pollFirst();
            shownAt = now;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        boolean open = false;
        while (KEY.isPressed()) {
            open = true;
        }
        if (open && mc.currentScreen == null) {
            openLast();
        }
    }

    /** Draws the current toast in the top right corner. Called from ClientProxy's overlay hook. */
    public void renderToast() {
        if (shown == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - shownAt >= SHOW_MILLIS) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.fontRenderer == null) {
            return;
        }
        ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        FontRenderer font = mc.fontRenderer;
        int x = resolution.getScaledWidth() - W - 4;
        int y = 4;
        int color = shown.isFailed() ? SccGui.BAD : SccGui.GOOD;
        SccGui.panel(x, y, W, H, SccGui.BG);
        SccGui.rect(x, y, x + W, y + 1, color);
        SccGui.rect(x, y + H - 1, x + W, y + H, color);
        SccGui.rect(x, y, x + 1, y + H, color);
        SccGui.rect(x + W - 1, y, x + W, y + H, color);
        ItemStack icon = shown.getItem() == null ? null
            : shown.getItem()
                .toStack(1);
        if (icon != null) {
            RenderItem itemRender = RenderItem.getInstance();
            if (itemRender != null) {
                ItemLight.gui();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
                itemRender.zLevel = 200.0F;
                itemRender.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), icon, x + 8, y + 8);
                itemRender.zLevel = 0.0F;
                RenderHelper.disableStandardItemLighting();
            }
        }
        String name = icon == null ? "?" : icon.getDisplayName();
        String title = (shown.getCount() > 1L ? ClientLanguage.grouped(shown.getCount()) + "x " : "") + name;
        String keyText = "[" + (KEY.getKeyCode() == Keyboard.KEY_NONE ? "?" : Keyboard.getKeyName(KEY.getKeyCode()))
            + "]";
        final int keyWidth = font.getStringWidth(keyText);
        final String shownTitle = font.trimStringToWidth(title, 166 - keyWidth - 4);
        final FontRenderer toastFont = font;
        final int toastX = x;
        final int toastY = y;
        SccGui.aboveItem(() -> {
            toastFont.drawString(shownTitle, toastX + 30, toastY + 7, SccGui.TEXT);
            toastFont.drawString(keyText, toastX + W - 4 - keyWidth, toastY + 7, SccGui.MUTED);
        });
        String line;
        if (shown.isFailed()) {
            String status = shown.getStatus();
            String reason;
            if (status.startsWith("scc.") || status.startsWith("scc_")) {
                reason = Localized.translate(status);
            } else {
                reason = I18n.format("scc.msg.job.reason." + (status.isEmpty() ? "failed" : status));
            }
            line = I18n.format("scc.toast.job.failed", reason);
        } else if (shown.getMillis() > 0L) {
            line = I18n.format(
                "scc.toast.job.done.time",
                ClientLanguage.grouped(shown.getSteps()),
                duration(shown.getMillis()));
        } else {
            line = I18n.format("scc.toast.job.done", ClientLanguage.grouped(shown.getSteps()));
        }
        final String shownLine = font.trimStringToWidth(line, 164);
        final int lineColor = color;
        SccGui.aboveItem(() -> toastFont.drawString(shownLine, toastX + 30, toastY + 18, lineColor));
    }

    static String duration(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600L;
        long minutes = seconds % 3600L / 60L;
        long secs = seconds % 60L;
        return hours > 0L ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs)
            : String.format(Locale.ROOT, "%d:%02d", minutes, secs);
    }
}
