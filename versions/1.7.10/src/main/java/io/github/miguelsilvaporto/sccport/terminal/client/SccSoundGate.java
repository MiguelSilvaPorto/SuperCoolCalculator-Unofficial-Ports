/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound gating adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/SccSoundGate.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Applies the "All SCC sounds" switch to server-sent and client SCC sounds. */
@SideOnly(Side.CLIENT)
public final class SccSoundGate {

    public static final SccSoundGate INSTANCE = new SccSoundGate();

    private SccSoundGate() {}

    @SubscribeEvent
    public void onPlaySound(PlaySoundEvent17 event) {
        if (event == null || event.sound == null) {
            return;
        }
        if (shouldSilence(event.sound.getPositionedSoundLocation(), soundsEnabled())) {
            event.result = null;
        }
    }

    public static boolean shouldSilence(ResourceLocation location, boolean soundsEnabled) {
        return !soundsEnabled && location != null && SccPort.MODID.equals(location.getResourceDomain());
    }

    private static boolean soundsEnabled() {
        try {
            return TerminalClientConfig.get()
                .isSounds();
        } catch (Throwable ignored) {
            return true;
        }
    }
}
