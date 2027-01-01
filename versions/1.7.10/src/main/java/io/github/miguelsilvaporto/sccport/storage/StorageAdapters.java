package io.github.miguelsilvaporto.sccport.storage;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.fluid.FluidSide;

/**
 * Guards all optional mod integrations. Classes that reference another mod are only loaded after
 * its API class was found, so the mod works (and loads no mod classes) when they are absent.
 */
final class StorageAdapters {

    private static final boolean HAS_DRAWERS = classExists(
        "com.jaquadro.minecraft.storagedrawers.api.storage.IDrawerGroup");
    private static final boolean HAS_DEEP_STORAGE = classExists(
        "powercrystals.minefactoryreloaded.api.IDeepStorageUnit");
    private static final boolean HAS_GREGTECH = classExists("gregtech.crossmod.ae2.IMEAwareItemInventory");

    static final boolean HAS_AE2 = classExists("appeng.api.networking.storage.IStorageGrid")
        && classExists("appeng.api.storage.ICellProvider");
    private static final Object NO_SHARED_STORAGE = new Object();
    private static final ConcurrentHashMap<Class<?>, Object> SHARED_STORAGE_METHODS = new ConcurrentHashMap<Class<?>, Object>();

    private StorageAdapters() {}

    static boolean isKnownStorage(Object tileEntity) {
        if (tileEntity == null) {
            return false;
        }
        try {
            if (HAS_DRAWERS && DrawerCompat.isDrawer(tileEntity)) {
                return true;
            }
            if (HAS_DEEP_STORAGE && DeepStorageCompat.isDeepStorage(tileEntity)) {
                return true;
            }
            if (HAS_GREGTECH && GregTechCompat.isGTChest(tileEntity)) {
                return true;
            }
        } catch (RuntimeException e) {
            StorageFailures.logOnce(
                tileEntity.getClass()
                    .getName(),
                e);
        } catch (LinkageError e) {
            // An optional mod is half present; treat it as absent instead of breaking the network.
            StorageFailures.logOnce(
                tileEntity.getClass()
                    .getName(),
                e);
        }
        return false;
    }

    /** The whole ME network behind a block of Applied Energistics 2, or null. */
    static BulkStorage meNetwork(TileEntity tile, int side) {
        if (!HAS_AE2) {
            return null;
        }
        try {
            return Ae2Compat.networkAt(tile, side);
        } catch (RuntimeException e) {
            StorageFailures.logOnce(StorageFailures.typeName(tile), e);
        } catch (LinkageError e) {
            StorageFailures.logOnce(StorageFailures.typeName(tile), e);
        }
        return null;
    }

    static FluidSide meFluids(TileEntity tile, int side) {
        if (!HAS_AE2) {
            return null;
        }
        try {
            return Ae2Compat.fluidsAt(tile, side);
        } catch (RuntimeException e) {
            StorageFailures.logOnce(StorageFailures.typeName(tile), e);
        } catch (LinkageError e) {
            StorageFailures.logOnce(StorageFailures.typeName(tile), e);
        }
        return null;
    }

    static boolean isMeNetwork(BulkStorage storage) {
        return HAS_AE2 && storage instanceof Ae2NetworkStorage;
    }

    /** Tells an ME network which storages are read without it, so that they are counted once. */
    static void readDirectly(BulkStorage storage, Set<Object> identities) {
        if (isMeNetwork(storage)) {
            ((Ae2NetworkStorage) storage).readDirectly(identities);
        }
    }

    static IInventory wrapKnownStorage(Object tileEntity, Set<Object> seenDrawers) {
        return wrapKnownStorage(tileEntity, seenDrawers, null);
    }

    static IInventory wrapKnownStorage(Object tileEntity, Set<Object> seenDrawers,
        StorageAccess.ItemVisibility visibility) {
        try {
            if (HAS_DRAWERS && DrawerCompat.isDrawer(tileEntity)) {
                return DrawerCompat.wrap(tileEntity, seenDrawers, visibility);
            }
            if (HAS_DEEP_STORAGE && DeepStorageCompat.isDeepStorage(tileEntity)) {
                return DeepStorageCompat.wrap(tileEntity);
            }
            if (HAS_GREGTECH && GregTechCompat.isGTChest(tileEntity)) {
                return GregTechCompat.wrap(tileEntity);
            }
        } catch (RuntimeException e) {
            StorageFailures.logOnce(
                tileEntity.getClass()
                    .getName(),
                e);
        } catch (LinkageError e) {
            // See isKnownStorage.
            StorageFailures.logOnce(
                tileEntity.getClass()
                    .getName(),
                e);
        }
        return null;
    }

    /**
     * Ender Storage chests (and similar blocks) expose their real, shared inventory through a
     * no-argument {@code getStorage()} method. Use that object so two chests of the same frequency
     * count as one even when they are empty.
     */
    static IInventory sharedStorage(IInventory inventory) {
        if (inventory == null) {
            return null;
        }
        Class<?> type = inventory.getClass();
        Object cached = SHARED_STORAGE_METHODS.get(type);
        if (cached == null) {
            Method method = null;
            try {
                Method candidate = type.getMethod("getStorage");
                if (candidate.getParameterTypes().length == 0) {
                    if (!Modifier.isPublic(
                        candidate.getDeclaringClass()
                            .getModifiers())) {
                        try {
                            candidate.setAccessible(true);
                        } catch (RuntimeException ignored) {
                            // Invocation below will fail and be ignored.
                        }
                    }
                    method = candidate;
                }
            } catch (NoSuchMethodException ignored) {
                // Not a shared storage provider.
            } catch (RuntimeException ignored) {
                // Not accessible.
            }
            cached = method == null ? NO_SHARED_STORAGE : method;
            SHARED_STORAGE_METHODS.putIfAbsent(type, cached);
        }
        if (cached == NO_SHARED_STORAGE) {
            return null;
        }
        try {
            Object result = ((Method) cached).invoke(inventory);
            if (result instanceof IInventory && result != inventory) {
                return (IInventory) result;
            }
        } catch (Throwable ignored) {
            // Fall back to the inventory itself.
        }
        return null;
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, StorageAdapters.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
