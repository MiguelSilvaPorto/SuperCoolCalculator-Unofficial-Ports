/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side of the orbit package: renderers, keys, messages and the settings window.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.orbit.ConstellationPedestalBlock;
import io.github.miguelsilvaporto.sccport.orbit.OrbitClientData;
import io.github.miguelsilvaporto.sccport.orbit.OrbitCommonProxy;
import io.github.miguelsilvaporto.sccport.orbit.OrbitConfigMessage;
import io.github.miguelsilvaporto.sccport.orbit.OrbitHiddenMessage;
import io.github.miguelsilvaporto.sccport.orbit.OrbitHide;
import io.github.miguelsilvaporto.sccport.orbit.OrbitNotices;
import io.github.miguelsilvaporto.sccport.orbit.OrbitWardMessage;
import io.github.miguelsilvaporto.sccport.orbit.StarBoltEntity;

@SideOnly(Side.CLIENT)
public final class OrbitClientProxy extends OrbitCommonProxy {

    public static KeyBinding TOGGLE;
    public static KeyBinding SETTINGS;

    private final OrbitClientEvents events = new OrbitClientEvents();

    @Override
    public void preInit() {
        ConstellationPedestalBlock.renderId = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new OrbitPedestalRenderer(ConstellationPedestalBlock.renderId));
        RenderingRegistry.registerEntityRenderingHandler(StarBoltEntity.class, new StarBoltRenderer());
        TOGGLE = new KeyBinding("key.scc.orbit_toggle", Keyboard.KEY_NONE, "key.categories.scc");
        SETTINGS = new KeyBinding("key.scc.settings", Keyboard.KEY_F7, "key.categories.scc");
        ClientRegistry.registerKeyBinding(TOGGLE);
        ClientRegistry.registerKeyBinding(SETTINGS);
        MinecraftForgeEvents.register(events);
    }

    @Override
    public void notice(final OrbitNotices notice) {
        if (notice == null) {
            return;
        }
        final Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.func_152344_a(new Runnable() {

            @Override
            public void run() {
                if (minecraft.ingameGUI != null) {
                    minecraft.ingameGUI.func_110326_a(
                        notice.colour()
                            + StatCollector.translateToLocalFormatted(notice.key(), (Object[]) notice.arguments()),
                        false);
                }
            }
        });
    }

    @Override
    public void handleHidden(final OrbitHiddenMessage message) {
        final Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.func_152344_a(new Runnable() {

            @Override
            public void run() {
                OrbitHide.handleSync(message);
            }
        });
    }

    @Override
    public void handleConfig(final OrbitConfigMessage message) {
        if (message == null) {
            return;
        }
        final Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.func_152344_a(new Runnable() {

            @Override
            public void run() {
                OrbitClientData.visualsEnabled = message.visuals();
            }
        });
    }

    @Override
    public void handleWard(final OrbitWardMessage message) {
        if (message == null) {
            return;
        }
        final Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.func_152344_a(new Runnable() {

            @Override
            public void run() {
                OrbitClientData.wardEntity = message.entityId();
                OrbitClientData.wardAmount = message.amount();
                OrbitClientData.wardCap = message.cap();
            }
        });
    }

    /** Registers an event handler on both buses without touching the common proxy's class imports. */
    private static final class MinecraftForgeEvents {

        private static void register(OrbitClientEvents events) {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(events);
            FMLCommonHandler.instance()
                .bus()
                .register(events);
        }
    }
}
