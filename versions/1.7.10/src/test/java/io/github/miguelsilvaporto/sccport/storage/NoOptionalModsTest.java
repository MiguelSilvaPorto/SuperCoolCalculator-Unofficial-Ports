package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;

import org.junit.jupiter.api.Test;

class NoOptionalModsTest {

    @Test
    void storageClassesLoadAndWorkWhenOptionalModsAreAbsent() throws Exception {
        URL mainLocation = StorageLogic.class.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        assertNotNull(mainLocation);
        try (IsolatedLoader loader = new IsolatedLoader(mainLocation)) {
            Class<?> logicClass = loader.loadClass(StorageLogic.class.getName());
            Method listMethod = logicClass.getMethod("list", List.class);
            Method insertMethod = logicClass.getMethod("insert", List.class, ItemStack.class, boolean.class);

            Item item = new Item().setMaxStackSize(64);
            FakeInventory inventory = new FakeInventory(2, 64);
            inventory.put(0, new ItemStack(item, 7, 0));
            List<IInventory> inventories = Arrays.<IInventory>asList(inventory);

            Map<?, ?> listed = (Map<?, ?>) listMethod.invoke(null, inventories);
            assertEquals(1, listed.size());
            assertEquals(
                Long.valueOf(7L),
                listed.values()
                    .iterator()
                    .next());

            ItemStack input = new ItemStack(item, 10, 0);
            Object remainder = insertMethod.invoke(null, inventories, input, Boolean.FALSE);
            assertNull(remainder);
            assertEquals(17, inventory.getStackInSlot(0).stackSize);

            Class<?> finderClass = loader.loadClass(StorageNetworkFinder.class.getName());
            Method isStorage = finderClass
                .getDeclaredMethod("isStorageInventory", net.minecraft.tileentity.TileEntity.class);
            isStorage.setAccessible(true);
            assertFalse((Boolean) isStorage.invoke(null, new TileEntityFurnace()));
            assertTrue((Boolean) isStorage.invoke(null, new TileEntityChest()));

            assertTrue(
                loader.blockedRequests.contains("com.jaquadro.minecraft.storagedrawers.api.storage.IDrawerGroup"));
            assertTrue(loader.blockedRequests.contains("powercrystals.minefactoryreloaded.api.IDeepStorageUnit"));
            assertTrue(loader.blockedRequests.contains("gregtech.crossmod.ae2.IMEAwareItemInventory"));
            for (String loaded : loader.loadedMainClasses) {
                assertFalse(loaded.contains("Compat"), "compat class loaded without its mod: " + loaded);
                assertFalse(loaded.contains("DrawerBulkStorage"), "drawer adapter loaded without its mod");
            }
        }
    }

    private static final class IsolatedLoader extends URLClassLoader {

        private final Set<String> loadedMainClasses = new HashSet<String>();
        private final Set<String> blockedRequests = new HashSet<String>();

        private IsolatedLoader(URL mainLocation) {
            super(new URL[] { mainLocation }, NoOptionalModsTest.class.getClassLoader());
        }

        @Override
        protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (isOptionalModClass(name)) {
                blockedRequests.add(name);
                throw new ClassNotFoundException(name);
            }
            if (name.startsWith("io.github.miguelsilvaporto.sccport.")) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = findClass(name);
                    loadedMainClasses.add(name);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
            return super.loadClass(name, resolve);
        }

        private static boolean isOptionalModClass(String name) {
            return name.startsWith("com.jaquadro.minecraft.storagedrawers.")
                || name.startsWith("codechicken.enderstorage.")
                || name.startsWith("mcp.mobius.betterbarrels.")
                || name.startsWith("powercrystals.minefactoryreloaded.")
                || name.startsWith("gregtech.");
        }
    }
}
