package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;

/** Dedicated server entry classes must load when no Minecraft client class exists. */
class WormholeDedicatedSideTest {

    @Test
    void wormholeServerClassesLoadWithoutMinecraftClient() throws Exception {
        URL mainLocation = SccPort.class.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        assertNotNull(mainLocation);
        try (IsolatedLoader loader = new IsolatedLoader(mainLocation)) {
            List<String> names = Arrays.asList(
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeMod",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeCommonProxy",
                "io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate",
                "io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate",
                "io.github.miguelsilvaporto.sccport.wormhole.ItemWormholeGate",
                "io.github.miguelsilvaporto.sccport.wormhole.ItemWormholeRemote",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholePortalEntity",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeTravel",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeRemote",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeRules",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeLanding",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeGates",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeGuiHandler",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeNetwork",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeOpenMessage$Handler",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeActionMessage$Handler",
                "io.github.miguelsilvaporto.sccport.wormhole.WormholeWindowMessage$Handler");
            for (String name : names) {
                try {
                    assertNotNull(Class.forName(name, true, loader));
                } catch (Throwable error) {
                    throw new AssertionError("server class " + name + " failed: " + error, error);
                }
            }
        }
    }

    private static final class IsolatedLoader extends URLClassLoader {

        private IsolatedLoader(URL mainLocation) {
            super(new URL[] { mainLocation }, WormholeDedicatedSideTest.class.getClassLoader());
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("net.minecraft.client.") || name.startsWith("cpw.mods.fml.client.")) {
                throw new ClassNotFoundException(name);
            }
            if (name.startsWith("io.github.miguelsilvaporto.sccport.")) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = findClass(name);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
            return super.loadClass(name, resolve);
        }
    }
}
