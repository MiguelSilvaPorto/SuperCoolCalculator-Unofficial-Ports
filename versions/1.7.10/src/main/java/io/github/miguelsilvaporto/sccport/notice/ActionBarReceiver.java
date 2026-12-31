/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.notice;

import net.minecraft.util.IChatComponent;

/** Test players and other local receivers of action-bar lines (above the hotbar). */
public interface ActionBarReceiver {

    void showActionBar(IChatComponent component);
}
