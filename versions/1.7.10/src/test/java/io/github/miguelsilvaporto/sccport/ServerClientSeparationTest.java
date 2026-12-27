package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/** Classes a dedicated server loads must not pull in Minecraft client classes. */
class ServerClientSeparationTest {

    @Test
    void serverEntryClassesLoadWithoutMinecraftClient() throws Exception {
        URL mainLocation = StorageLogic.class.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        assertNotNull(mainLocation);
        try (IsolatedLoader loader = new IsolatedLoader(mainLocation)) {
            List<String> names = Arrays.asList(
                "io.github.miguelsilvaporto.sccport.block.BlockCable",
                "io.github.miguelsilvaporto.sccport.block.BlockStorageConnector",
                "io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal",
                "io.github.miguelsilvaporto.sccport.block.ItemCable",
                "io.github.miguelsilvaporto.sccport.block.ItemStorageConnector",
                "io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController",
                "io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController",
                "io.github.miguelsilvaporto.sccport.controller.ControllerActionMessage",
                "io.github.miguelsilvaporto.sccport.controller.ControllerActionMessage$Handler",
                "io.github.miguelsilvaporto.sccport.ConnectorInfoMessage",
                "io.github.miguelsilvaporto.sccport.ConnectorInfoMessage$Handler",
                "io.github.miguelsilvaporto.sccport.GuiHandler",
                "io.github.miguelsilvaporto.sccport.ModNetwork",
                "io.github.miguelsilvaporto.sccport.NetworkEvents",
                "io.github.miguelsilvaporto.sccport.SccPort",
                "io.github.miguelsilvaporto.sccport.proxy.CommonProxy",
                "io.github.miguelsilvaporto.sccport.terminal.network.TerminalListHandler",
                "io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaHandler",
                "io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutHandler",
                "io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncHandler",
                "io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncHandler",
                "io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickHandler",
                "io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidClickHandler",
                "io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListHandler",
                "io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidNetwork");
            for (String name : names) {
                try {
                    Class<?> type = Class.forName(name, true, loader);
                    assertNotNull(type);
                } catch (Throwable error) {
                    throw new AssertionError("server class " + name + " failed: " + error, error);
                }
            }
            for (String constructible : Arrays.asList(
                "io.github.miguelsilvaporto.sccport.block.BlockCable",
                "io.github.miguelsilvaporto.sccport.block.BlockStorageConnector",
                "io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal",
                "io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController",
                "io.github.miguelsilvaporto.sccport.GuiHandler",
                "io.github.miguelsilvaporto.sccport.NetworkEvents")) {
                Class<?> type = Class.forName(constructible, true, loader);
                assertNotNull(
                    type.getDeclaredConstructor()
                        .newInstance());
            }
        }
    }

    private static final class IsolatedLoader extends URLClassLoader {

        private IsolatedLoader(URL mainLocation) {
            super(new URL[] { mainLocation }, ServerClientSeparationTest.class.getClassLoader());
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
