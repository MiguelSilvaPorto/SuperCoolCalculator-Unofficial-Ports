/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stand-alone job board screen opened by the finished-order toast, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) client/screen/JobBoardScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage;
import io.github.miguelsilvaporto.sccport.jobs.JobSource;

/** Stand-alone screen around JobsPanel in toast (finished order) mode. */
@SideOnly(Side.CLIENT)
public final class JobBoardScreen extends GuiScreen {

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final JobSource source;
    private final long jobId;
    private final JobsPanel panel = new JobsPanel();

    public JobBoardScreen(int x, int y, int z, JobSource source, long jobId) {
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
        this.source = source;
        this.jobId = jobId;
    }

    public JobsPanel panel() {
        return panel;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        panel.setSource(JobDetailRequestMessage.VIA_TOAST, terminalX, terminalY, terminalZ);
        panel.open(width / 2, height / 2, null);
        if (jobId != 0L) {
            panel.showFinished(jobId, source);
        }
    }

    @Override
    public void onGuiClosed() {
        panel.close();
    }

    @Override
    public void updateScreen() {
        panel.refresh(true);
        if (!panel.isOpen()) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        panel.render(fontRendererObj, mouseX, mouseY, width, height);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        panel.mouseClicked(mouseX, mouseY, mouseButton);
        if (!panel.isOpen()) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            panel.mouseScrolled(wheel);
            return;
        }
        super.handleMouseInput();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_BACK) {
            panel.keyPressed(keyCode);
            if (!panel.isOpen()) {
                mc.displayGuiScreen(null);
            }
            return;
        }
        panel.keyPressed(keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
