/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound names and volumes taken from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files network/SccSounds.java, client/SccSoundGate.java and client/screen/SccButton.java.
 * The sound files terminal_open.ogg, terminal_close.ogg and ui_click.ogg are copied from 1.7.3.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Interface sounds of the original SCC: button clicks, terminal opening and closing. */
@SideOnly(Side.CLIENT)
public final class SccSounds {

    public static final ResourceLocation UI_CLICK = new ResourceLocation(SccPort.MODID, "ui_click");
    public static final ResourceLocation TERMINAL_OPEN = new ResourceLocation(SccPort.MODID, "terminal_open");
    public static final ResourceLocation TERMINAL_CLOSE = new ResourceLocation(SccPort.MODID, "terminal_close");
    public static final ResourceLocation ITEM_STORED = new ResourceLocation(SccPort.MODID, "item_stored");
    public static final ResourceLocation ITEM_TAKEN = new ResourceLocation(SccPort.MODID, "item_taken");

    private SccSounds() {}

    public static void uiClick() {
        play(UI_CLICK, 0.7F, 1.0F);
    }

    public static void terminalOpen() {
        play(TERMINAL_OPEN, 0.55F, 1.0F);
    }

    public static void terminalClose() {
        play(TERMINAL_CLOSE, 0.5F, 1.0F);
    }

    public static void play(ResourceLocation sound, float volume, float pitch) {
        if (sound == null) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.getSoundHandler() == null) {
                return;
            }
            if (!TerminalClientConfig.get()
                .isSounds()) {
                return;
            }
            mc.getSoundHandler()
                .playSound(new InterfaceSound(sound, volume, pitch));
        } catch (Throwable ignored) {
            // Missing LWJGL in unit tests or a broken sound handler must never break the screen.
        }
    }

    /** Plays at the original volume with no positional attenuation. */
    private static final class InterfaceSound extends PositionedSoundRecord {

        private InterfaceSound(ResourceLocation sound, float volume, float pitch) {
            super(sound, volume, pitch, 0.0F, 0.0F, 0.0F);
            this.field_147666_i = ISound.AttenuationType.NONE;
        }
    }
}
