package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** A window without slots that can be resized at its lower right corner; {@link SccWindowEvents} draws the corner. */
@SideOnly(Side.CLIENT)
public abstract class SizedScreen extends GuiScreen implements SizedWindow {

    private final SizeGrip sizeGrip = new SizeGrip();

    @Override
    public final SizeGrip sizeGrip() {
        return sizeGrip;
    }

    @Override
    public void handleMouseInput() {
        if (!sizeGrip.takesInput(this, this)) {
            super.handleMouseInput();
        }
    }
}
