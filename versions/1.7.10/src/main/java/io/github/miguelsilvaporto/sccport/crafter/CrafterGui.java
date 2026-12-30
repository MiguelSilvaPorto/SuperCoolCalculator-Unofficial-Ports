package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/** Server-side GUI opener; no client class is referenced here (the client proxy resolves the screen). */
public final class CrafterGui {

    private CrafterGui() {}

    public static void openGreat(EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null || world.isRemote) {
            return;
        }
        if (CrafterMod.instance == null) {
            return;
        }
        if (!io.github.miguelsilvaporto.sccport.security.SccSecurity
            .check(player, world, x, y, z, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.BUILD)) {
            return;
        }
        player.openGui(CrafterMod.instance, CrafterMod.GUI_GREAT_CRAFTER, world, x, y, z);
    }
}
