package io.github.miguelsilvaporto.sccport.terminal;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable description of a click sent by the client and validated by the server. */
public final class TerminalClick {

    public static final int AREA_STORAGE = 0;
    public static final int AREA_PLAYER = 1;

    public static final int BUTTON_LEFT = 0;
    public static final int BUTTON_RIGHT = 1;

    private final int area;
    private final int button;
    private final boolean shift;
    private final int slot;
    private final ItemKey target;

    private TerminalClick(int area, int button, boolean shift, int slot, ItemKey target) {
        this.area = area;
        this.button = button;
        this.shift = shift;
        this.slot = slot;
        this.target = target;
    }

    public static TerminalClick of(int area, int button, boolean shift, int slot, ItemKey target) {
        return new TerminalClick(area, button, shift, slot, target);
    }

    public static TerminalClick storage(int button, boolean shift, ItemKey target) {
        return new TerminalClick(AREA_STORAGE, button, shift, -1, target);
    }

    public static TerminalClick player(int slot, int button, boolean shift) {
        return new TerminalClick(AREA_PLAYER, button, shift, slot, null);
    }

    public int getArea() {
        return area;
    }

    public int getButton() {
        return button;
    }

    public boolean isShift() {
        return shift;
    }

    /** Player main inventory index (0 to 35) when the area is {@link #AREA_PLAYER}. */
    public int getSlot() {
        return slot;
    }

    /** Clicked storage item identity when the area is {@link #AREA_STORAGE}; may be null. */
    public ItemKey getTarget() {
        return target;
    }
}
