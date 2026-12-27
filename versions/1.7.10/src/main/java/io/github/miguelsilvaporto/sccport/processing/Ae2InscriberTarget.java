/*
 * Part of Super Cool Calculator (Unofficial Port).
 * AE2 Inscriber rules (slots 0/1 tools, 2 input, 3 output; never insert while pressing)
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), compat/ae2/Ae2Inscribers.java
 * and network/CraftJob.java. Uses reflection so AE2 stays optional.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.inventory.IInventory;

/**
 * Wraps the real AE2 Inscriber (and the Advanced Inscriber from AE2 unofficial) without a
 * compile-time dependency. The slot roles match the real TileInscriber:
 * slots 0 and 1 are the two press/tool slots, slot 2 is the middle input and slot 3 the output.
 */
public final class Ae2InscriberTarget extends InventoryMachineTarget {

    public static final String MACHINE_TYPE = "ae2:inscriber";

    private final Method smashMethod;
    private final Method processingTimeMethod;

    private Ae2InscriberTarget(Object tile, String id, IInventory inventory, int top, int bottom, int input, int output,
        Method smashMethod, Method processingTimeMethod) {
        super(tile, id, MACHINE_TYPE, inventory, new int[] { input }, new int[] { top, bottom }, new int[] { output });
        this.smashMethod = smashMethod;
        this.processingTimeMethod = processingTimeMethod;
        strictSlots(false);
        busy(new BusyCheck() {

            @Override
            public boolean busy() {
                return isPressing();
            }
        });
        running(new RunningCheck() {

            @Override
            public boolean running() {
                return isPressing();
            }
        });
    }

    /** Returns null when {@code tile} is not an AE2 Inscriber. */
    public static Ae2InscriberTarget wrap(Object tile, String id) {
        if (tile == null) {
            return null;
        }
        String className = tile.getClass()
            .getName();
        boolean oldInscriber = "appeng.tile.misc.TileInscriber".equals(className);
        boolean advanced = "appeng.tile.misc.TileAdvancedInscriber".equals(className);
        if (!oldInscriber && !advanced) {
            return null;
        }
        IInventory inventory = inventoryOf(tile);
        if (inventory == null) {
            return null;
        }
        int top;
        int bottom;
        int input;
        int output;
        if (advanced) {
            // TileAdvancedInscriber: SLOT_TOP=0, SLOT_MIDDLE=1, SLOT_BOTTOM=2, SLOT_OUTPUT=3.
            top = 0;
            bottom = 2;
            input = 1;
            output = 3;
        } else {
            // TileInscriber: top=0, bottom=1, middle/input=2, output=3.
            top = 0;
            bottom = 1;
            input = 2;
            output = 3;
        }
        return new Ae2InscriberTarget(
            tile,
            id,
            inventory,
            top,
            bottom,
            input,
            output,
            noArgMethod(tile.getClass(), "isSmash"),
            noArgMethod(tile.getClass(), "getProcessingTime"));
    }

    private boolean isPressing() {
        try {
            if (smashMethod != null) {
                Object value = smashMethod.invoke(host);
                return Boolean.TRUE.equals(value);
            }
        } catch (Throwable ignored) {
            // fall through to processing time
        }
        try {
            if (processingTimeMethod != null) {
                Object value = processingTimeMethod.invoke(host);
                return value instanceof Number && ((Number) value).intValue() > 0;
            }
        } catch (Throwable ignored) {
            // no progress information
        }
        return false;
    }

    private static IInventory inventoryOf(Object tile) {
        try {
            Method method = tile.getClass()
                .getMethod("getInternalInventory");
            Object value = method.invoke(tile);
            if (value instanceof IInventory) {
                return (IInventory) value;
            }
        } catch (Throwable ignored) {
            // fall through to the field
        }
        Class<?> type = tile.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField("inv");
                field.setAccessible(true);
                Object value = field.get(tile);
                if (value instanceof IInventory) {
                    return (IInventory) value;
                }
            } catch (Throwable ignored) {
                // try superclass
            }
            type = type.getSuperclass();
        }
        return null;
    }

    private static Method noArgMethod(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            if (method.getParameterTypes().length == 0) {
                method.setAccessible(true);
                return method;
            }
        } catch (Throwable ignored) {
            // optional
        }
        return null;
    }
}
