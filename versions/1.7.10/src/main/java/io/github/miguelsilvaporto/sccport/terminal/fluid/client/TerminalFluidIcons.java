/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid still-icon lookup adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccGui.java (fluidIcon).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid.client;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.util.IIcon;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Cache of fluid still icons. The cache is cleared on every TextureStitchEvent.Pre so a texture
 * pack or mod reload is picked up; a missing or throwing icon returns null and never crashes.
 */
@SideOnly(Side.CLIENT)
public final class TerminalFluidIcons {

    private static final Map<Fluid, IIcon> CACHE = new IdentityHashMap<Fluid, IIcon>();
    private static boolean registered;

    private TerminalFluidIcons() {}

    public static synchronized IIcon iconFor(Fluid fluid) {
        if (fluid == null) {
            return null;
        }
        if (CACHE.containsKey(fluid)) {
            return CACHE.get(fluid);
        }
        IIcon icon = null;
        try {
            icon = fluid.getStillIcon();
        } catch (RuntimeException e) {
            icon = null;
        } catch (LinkageError e) {
            icon = null;
        } catch (Throwable e) {
            icon = null;
        }
        CACHE.put(fluid, icon);
        return icon;
    }

    /** Clears every cached icon, so the next draw fetches it again. */
    public static synchronized void clear() {
        CACHE.clear();
    }

    /** Registers the texture reload listener once; called by the client proxy. */
    public static synchronized void registerReloadListener() {
        if (registered) {
            return;
        }
        registered = true;
        MinecraftForge.EVENT_BUS.register(new Reload());
    }

    public static final class Reload {

        @SubscribeEvent
        public void onTextureStitch(TextureStitchEvent.Pre event) {
            clear();
        }
    }
}
