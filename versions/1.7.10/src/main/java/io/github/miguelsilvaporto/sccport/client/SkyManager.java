package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.sky.SkyInstallPolicy;
import io.github.miguelsilvaporto.sccport.sky.SkySettings;

/**
 * Installs and removes the client sky renderer. It only touches the client world provider, never replaces a provider
 * that already has a sky renderer and gives the normal sky back when disabled or after a failure.
 */
@SideOnly(Side.CLIENT)
public final class SkyManager {

    private static WorldProvider installedProvider;
    private static SccSkyRenderer installedRenderer;
    private static volatile boolean failed;
    private static volatile float partialTicks;

    private SkyManager() {}

    public static boolean isFailed() {
        return failed;
    }

    public static float getPartialTicks() {
        return partialTicks;
    }

    static void setPartialTicks(float value) {
        partialTicks = value;
    }

    public static void onWorldLoad(WorldEvent.Load event) {
        if (event == null || !isClientWorld(event.world)) {
            return;
        }
        reconcile(((WorldClient) event.world).provider);
    }

    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event == null || !isClientWorld(event.world)) {
            return;
        }
        WorldProvider provider = ((WorldClient) event.world).provider;
        if (provider == installedProvider) {
            detach();
        }
    }

    public static void tick() {
        if (failed) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient world = mc == null ? null : mc.theWorld;
        if (world == null) {
            if (installedProvider != null) {
                detach();
            }
            return;
        }
        reconcile(world.provider);
    }

    private static boolean isClientWorld(World world) {
        return world instanceof WorldClient && world.isRemote;
    }

    private static void reconcile(WorldProvider provider) {
        if (provider == null) {
            return;
        }
        if (installedProvider != null && installedProvider != provider) {
            detach();
        }

        SkySettings settings = SccClientConfig.get();
        boolean wanted = !failed && settings.isEnabledFor(provider.dimensionId);
        IRenderHandler current = provider.getSkyRenderer();

        if (wanted) {
            if (current == null) {
                if (SkyInstallPolicy.canInstall(failed, settings, provider.dimensionId, false)) {
                    SccSkyRenderer renderer = new SccSkyRenderer(null);
                    provider.setSkyRenderer(renderer);
                    installedProvider = provider;
                    installedRenderer = renderer;
                }
            } else if (installedRenderer != null && current == installedRenderer) {
                installedProvider = provider;
            } else {
                // Another mod or vanilla already owns this dimension's sky: leave it alone.
                if (installedProvider == provider) {
                    installedProvider = null;
                    installedRenderer = null;
                }
            }
        } else {
            if (installedRenderer != null && current == installedRenderer) {
                provider.setSkyRenderer(installedRenderer.getDelegate());
            }
            if (installedProvider == provider) {
                installedProvider = null;
                installedRenderer = null;
            } else if (installedRenderer != null && current != installedRenderer) {
                installedProvider = null;
                installedRenderer = null;
            }
        }
    }

    private static void detach() {
        if (installedProvider != null && installedRenderer != null
            && installedProvider.getSkyRenderer() == installedRenderer) {
            installedProvider.setSkyRenderer(installedRenderer.getDelegate());
        }
        installedProvider = null;
        installedRenderer = null;
    }

    /** Called once when drawing fails: log a single line, disable the sky and put the normal sky back. */
    public static void onRenderFailure(WorldProvider provider, SccSkyRenderer renderer, Throwable cause) {
        if (!failed) {
            failed = true;
            SccPort.LOG.error("SCC sky rendering failed and was disabled for this session: {}", oneLine(cause));
        }
        if (renderer != null && provider != null && provider.getSkyRenderer() == renderer) {
            provider.setSkyRenderer(renderer.getDelegate());
        }
        if (renderer == null || installedRenderer == renderer) {
            installedProvider = null;
            installedRenderer = null;
        }
    }

    private static String oneLine(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        return String.valueOf(t)
            .replace('\n', ' ')
            .replace('\r', ' ');
    }
}
