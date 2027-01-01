/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Lifetime of one terminal screen: the first open sound, child windows that only suspend it
 * and the closing sound of a real close.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Open/suspend/close state of a terminal screen, separate from Minecraft so rules are testable. */
@SideOnly(Side.CLIENT)
public final class TerminalLifecycle {

    public enum CloseResult {
        SUSPENDED,
        CLOSED,
        IGNORED
    }

    private boolean opened;
    private boolean closed;
    private boolean suspended;
    private boolean openSoundPending;
    private boolean closeSoundPending;

    public boolean onInitGui() {
        if (closed) {
            return false;
        }
        boolean first = !opened;
        opened = true;
        if (first) {
            openSoundPending = true;
        } else if (suspended) {
            suspended = false;
        }
        return first;
    }

    public boolean consumeOpenSound() {
        boolean due = openSoundPending;
        openSoundPending = false;
        return due;
    }

    public CloseResult onGuiClosed(boolean containerStillOpen) {
        if (closed) {
            return CloseResult.IGNORED;
        }
        if (containerStillOpen) {
            suspended = true;
            return CloseResult.SUSPENDED;
        }
        closed = true;
        suspended = false;
        closeSoundPending = true;
        return CloseResult.CLOSED;
    }

    public boolean consumeCloseSound() {
        boolean due = closeSoundPending;
        closeSoundPending = false;
        return due;
    }

    public boolean isSuspended() {
        return suspended;
    }

    public boolean isClosed() {
        return closed;
    }
}
