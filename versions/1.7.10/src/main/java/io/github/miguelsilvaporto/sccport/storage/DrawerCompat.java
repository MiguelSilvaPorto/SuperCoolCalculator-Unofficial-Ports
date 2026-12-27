package io.github.miguelsilvaporto.sccport.storage;

import java.lang.reflect.Method;
import java.util.Set;

import net.minecraft.inventory.IInventory;

import com.jaquadro.minecraft.storagedrawers.api.storage.IDrawerGroup;

/** Isolated access to Storage Drawers' public API. */
final class DrawerCompat {

    private DrawerCompat() {}

    static boolean isDrawer(Object tileEntity) {
        return tileEntity instanceof IDrawerGroup;
    }

    static IInventory wrap(Object tileEntity, Set<Object> seenDrawers) {
        if (!(tileEntity instanceof IDrawerGroup)) {
            return null;
        }
        if (isCreativeTile(tileEntity)) {
            return null;
        }
        DrawerBulkStorage storage = DrawerBulkStorage.create((IDrawerGroup) tileEntity, seenDrawers);
        if (storage == null || !storage.hasNonCreativeSlot()) {
            return null;
        }
        return storage;
    }

    private static boolean isCreativeTile(Object tileEntity) {
        String[] names = { "isUnlimited", "isVending" };
        for (String name : names) {
            try {
                Method method = tileEntity.getClass()
                    .getMethod(name);
                if (method.getParameterTypes().length == 0 && method.getReturnType() == boolean.class) {
                    if (Boolean.TRUE.equals(method.invoke(tileEntity))) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // Not this kind of storage.
            }
        }
        return false;
    }
}
