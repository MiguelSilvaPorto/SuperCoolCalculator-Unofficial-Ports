package io.github.miguelsilvaporto.sccport.storage;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import gregtech.crossmod.ae2.IMEAwareItemInventory;

/** Isolated access to GregTech super and quantum chests. */
final class GregTechCompat {

    private GregTechCompat() {}

    static boolean isGTChest(Object tileEntity) {
        return support(tileEntity) != null;
    }

    static IInventory wrap(Object tileEntity) {
        Support support = support(tileEntity);
        if (support == null) {
            return null;
        }
        return new SingleItemBulkStorage(new GregTechAccess(support.meta, support.chest, support.tileEntity));
    }

    private static Support support(Object tileEntity) {
        if (!(tileEntity instanceof TileEntity)) {
            return null;
        }
        Method method = publicMethod(tileEntity.getClass(), "getMetaTileEntity");
        Object meta = invoke(method, tileEntity);
        if (!(meta instanceof IMEAwareItemInventory)) {
            return null;
        }
        String name = meta.getClass()
            .getName();
        if (name.indexOf("Debug") >= 0) {
            return null;
        }
        boolean supported = false;
        Class<?> type = meta.getClass();
        while (type != null) {
            if (type.getName()
                .equals("gregtech.common.tileentities.storage.MTEQuantumChest")) {
                supported = true;
                break;
            }
            type = type.getSuperclass();
        }
        if (!supported) {
            return null;
        }
        return new Support((TileEntity) tileEntity, meta, (IMEAwareItemInventory) meta);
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

    private static ItemStack invokeStack(Method method, Object target) {
        Object value = invoke(method, target);
        return value instanceof ItemStack ? (ItemStack) value : null;
    }

    private static boolean invokeBoolean(Method method, Object target) {
        Object value = invoke(method, target);
        return Boolean.TRUE.equals(value);
    }

    private static long invokeLong(Method method, Object target) {
        Object value = invoke(method, target);
        return value instanceof Number ? ((Number) value).longValue() : Long.MIN_VALUE;
    }

    private static final class Support {

        private final TileEntity tileEntity;
        private final Object meta;
        private final IMEAwareItemInventory chest;

        private Support(TileEntity tileEntity, Object meta, IMEAwareItemInventory chest) {
            this.tileEntity = tileEntity;
            this.meta = meta;
            this.chest = chest;
        }
    }

    private static final class GregTechAccess implements SingleItemStorageAccess {

        private final Object meta;
        private final IMEAwareItemInventory chest;
        private final TileEntity tileEntity;
        private final Method getStoredItemType;
        private final Method getTrueItemCount;
        private final Method isVoidOverflow;
        private final Method isVoidFull;
        private final Method isLocked;
        private final Method getLockedItem;
        private final Method markDirty;

        private GregTechAccess(Object meta, IMEAwareItemInventory chest, TileEntity tileEntity) {
            this.meta = meta;
            this.chest = chest;
            this.tileEntity = tileEntity;
            Class<?> type = meta.getClass();
            this.getStoredItemType = publicMethod(type, "getStoredItemType");
            this.getTrueItemCount = publicMethod(type, "getTrueItemCount");
            this.isVoidOverflow = publicMethod(type, "isVoidOverflow");
            this.isVoidFull = publicMethod(type, "isVoidFull");
            this.isLocked = publicMethod(type, "isLocked");
            this.getLockedItem = publicMethod(type, "getLockedItem");
            this.markDirty = publicMethod(type, "func_70296_d");
        }

        private long trueCount() {
            if (getTrueItemCount != null) {
                long value = invokeLong(getTrueItemCount, meta);
                if (value != Long.MIN_VALUE) {
                    return value;
                }
            }
            long count = chest.getItemCount();
            ItemStack extra = chest.getExtraItemStack();
            ItemStack stored = currentStored();
            if (extra != null && stored != null) {
                ItemKey extraKey = ItemKey.of(extra);
                ItemKey storedKey = ItemKey.of(stored);
                if (extraKey != null && extraKey.equals(storedKey)) {
                    count += extra.stackSize;
                }
            }
            return count;
        }

        private ItemStack currentStored() {
            if (getStoredItemType != null) {
                ItemStack stored = invokeStack(getStoredItemType, meta);
                if (stored != null) {
                    return stored;
                }
            }
            if (chest.getItemCount() > 0) {
                return chest.getItemStack();
            }
            return chest.getExtraItemStack();
        }

        @Override
        public ItemStack getPrototype() {
            ItemStack stored = currentStored();
            if (stored == null || stored.getItem() == null || trueCount() <= 0L) {
                return null;
            }
            ItemStack prototype = stored.copy();
            prototype.stackSize = 1;
            return prototype;
        }

        @Override
        public long getCount() {
            if (currentStored() == null) {
                return 0L;
            }
            return Math.max(0L, trueCount());
        }

        @Override
        public long getCapacity(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return 0L;
            }
            return Math.max(0L, chest.getItemCapacity());
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return false;
            }
            if (invokeBoolean(isLocked, meta)) {
                ItemStack locked = invokeStack(getLockedItem, meta);
                if (locked != null && locked.getItem() != null) {
                    ItemKey lockedKey = ItemKey.of(locked);
                    ItemKey stackKey = ItemKey.of(stack);
                    if (lockedKey == null || stackKey == null || !lockedKey.equals(stackKey)) {
                        return false;
                    }
                }
            }
            return true;
        }

        @Override
        public void setStoredItem(ItemStack prototype, long count) {
            long total = Math.max(0L, count);
            if (total <= 0L) {
                clear(prototype);
                markDirty();
                return;
            }
            if (prototype == null || prototype.getItem() == null) {
                clear(null);
                markDirty();
                return;
            }
            ItemStack stored = prototype.copy();
            if (stored.stackSize <= 0) {
                stored.stackSize = 1;
            }
            long mainCount = Math.min(total, Integer.MAX_VALUE);
            long extraCount = total - mainCount;
            chest.setItemStack(stored);
            chest.setItemCount((int) mainCount);
            ItemStack oldExtra = chest.getExtraItemStack();
            if (extraCount > 0L) {
                ItemStack extra = stored.copy();
                extra.stackSize = (int) Math.min(Integer.MAX_VALUE, extraCount);
                chest.setExtraItemStack(extra);
            } else if (oldExtra != null) {
                ItemKey extraKey = ItemKey.of(oldExtra);
                ItemKey storedKey = ItemKey.of(stored);
                if (extraKey != null && extraKey.equals(storedKey)) {
                    chest.setExtraItemStack(null);
                }
            }
            markDirty();
        }

        private void clear(ItemStack prototype) {
            chest.setItemCount(0);
            chest.setItemStack(null);
            ItemStack extra = chest.getExtraItemStack();
            if (extra != null) {
                if (prototype == null) {
                    return;
                }
                ItemKey extraKey = ItemKey.of(extra);
                ItemKey prototypeKey = ItemKey.of(prototype);
                if (extraKey != null && extraKey.equals(prototypeKey)) {
                    chest.setExtraItemStack(null);
                }
            }
        }

        @Override
        public boolean isVoid() {
            return invokeBoolean(isVoidOverflow, meta) || invokeBoolean(isVoidFull, meta);
        }

        @Override
        public void markDirty() {
            invoke(markDirty, meta);
            tileEntity.markDirty();
        }

        @Override
        public Object getIdentity() {
            return meta != null ? meta : tileEntity;
        }
    }
}
