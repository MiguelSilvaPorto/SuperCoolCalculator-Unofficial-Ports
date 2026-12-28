/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-only renderer binding for the CoFH socket tile subclass.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocketCoFh;

/** Binds the same TESR to the CoFH tile subclass; only called when CoFH is present. */
@SideOnly(Side.CLIENT)
public final class SocketCoFhClient {

    private SocketCoFhClient() {}

    public static void bind() {
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityEnergizingSocketCoFh.class, new SocketTileRenderer());
    }
}
