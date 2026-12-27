package io.github.miguelsilvaporto.sccport.storage;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import powercrystals.minefactoryreloaded.api.IDeepStorageUnit;

/** Isolated access to deep storage units, including JABBA barrels. */
final class DeepStorageCompat {

    private DeepStorageCompat() {}

    static boolean isDeepStorage(Object tileEntity) {
        return tileEntity instanceof IDeepStorageUnit;
    }

    static IInventory wrap(Object tileEntity) {
        if (!(tileEntity instanceof IDeepStorageUnit)) {
            return null;
        }
        DeepStorageAccess access = new DeepStorageAccess((IDeepStorageUnit) tileEntity, tileEntity);
        if (access.isCreative()) {
            return null;
        }
        return new SingleItemBulkStorage(access);
    }

    private static Method publicMethod(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            if (method.getParameterTypes().length != 0) {
                return null;
            }
            if (!Modifier.isPublic(
                method.getDeclaringClass()
                    .getModifiers())) {
                try {
                    method.setAccessible(true);
                } catch (RuntimeException ignored) {
                    return null;
                }
            }
            return method;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object invoke(Method method, Object target) {
        if (method == null || target == null) {
            return null;
        }
        try {
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final class DeepStorageAccess implements SingleItemStorageAccess {

        private final IDeepStorageUnit unit;
        private final Object tileEntity;
        private final Object barrelInfo;
        private final Method creativeMethod;
        private final Method voidMethod;
        private final Method maxStacksMethod;

        private DeepStorageAccess(IDeepStorageUnit unit, Object tileEntity) {
            this.unit = unit;
            this.tileEntity = tileEntity;
            Method storageMethod = publicMethod(tileEntity.getClass(), "getStorage");
            this.barrelInfo = invoke(storageMethod, tileEntity);
            Class<?> infoType = barrelInfo == null ? null : barrelInfo.getClass();
            this.creativeMethod = infoType == null ? null : publicMethod(infoType, "isCreative");
            this.voidMethod = infoType == null ? null : publicMethod(infoType, "isVoid");
            this.maxStacksMethod = infoType == null ? null : publicMethod(infoType, "getMaxStacks");
        }

        private boolean readBoolean(Method method) {
            Object value = invoke(method, barrelInfo);
            return Boolean.TRUE.equals(value);
        }

        private long readMaxStacks() {
            Object value = invoke(maxStacksMethod, barrelInfo);
            if (value instanceof Number) {
                return ((Number) value).longValue();
            }
            return 0L;
        }

        @Override
        public ItemStack getPrototype() {
            ItemStack stored = unit.getStoredItemType();
            if (stored == null || stored.getItem() == null || stored.stackSize <= 0) {
                return null;
            }
            ItemStack prototype = stored.copy();
            prototype.stackSize = 1;
            return prototype;
        }

        @Override
        public long getCount() {
            ItemStack stored = unit.getStoredItemType();
            if (stored == null || stored.getItem() == null || stored.stackSize <= 0) {
                return 0L;
            }
            return stored.stackSize;
        }

        @Override
        public long getCapacity(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return 0L;
            }
            long maxStacks = readMaxStacks();
            if (maxStacks > 0L) {
                return maxStacks * Math.max(1, stack.getMaxStackSize());
            }
            long capacity = Math.max(0L, unit.getMaxStoredCount());
            if (isVoid() && capacity > 0L) {
                ItemStack stored = unit.getStoredItemType();
                if (stored != null && stored.getItem() != null && stored.stackSize > 0) {
                    ItemKey key = ItemKey.of(stack);
                    if (key != null && key.matches(stored)) {
                        capacity = Math.max(0L, capacity - Math.max(1, stored.getMaxStackSize()));
                    }
                }
            }
            return capacity;
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            if (isCreative()) {
                return false;
            }
            // JABBA barrels can be ghosted; the storage still only accepts its current item.
            return stack != null && stack.getItem() != null;
        }

        @Override
        public void setStoredItem(ItemStack prototype, long count) {
            if (count <= 0L || prototype == null || prototype.getItem() == null) {
                unit.setStoredItemCount(0);
                return;
            }
            ItemStack stored = prototype.copy();
            if (stored.stackSize <= 0) {
                stored.stackSize = 1;
            }
            int amount = (int) Math.min(Integer.MAX_VALUE, count);
            ItemStack current = getPrototype();
            ItemKey requestedKey = ItemKey.of(stored);
            if (current != null && requestedKey != null && requestedKey.equals(ItemKey.of(current))) {
                unit.setStoredItemCount(amount);
            } else {
                unit.setStoredItemType(stored, amount);
            }
        }

        @Override
        public boolean isVoid() {
            return readBoolean(voidMethod);
        }

        @Override
        public boolean isCreative() {
            return readBoolean(creativeMethod);
        }

        @Override
        public void markDirty() {
            if (tileEntity instanceof TileEntity) {
                ((TileEntity) tileEntity).markDirty();
            }
        }

        @Override
        public Object getIdentity() {
            return barrelInfo != null ? barrelInfo : unit;
        }
    }
}
