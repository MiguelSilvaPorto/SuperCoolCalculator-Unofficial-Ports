/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side proxy of the scc_tools package; never names a client class.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/** Server-safe proxy, overridden on the physical client. */
public class ToolsCommonProxy {

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public void preInit() {}

    public void postInit() {}

    public void handleScannerView(ScannerViewMessage message) {}

    public void handleBlockDesigns(BlockDesignsMessage message) {}
}
