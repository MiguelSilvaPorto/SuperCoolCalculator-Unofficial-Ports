/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GUI ids of the network parts, registered under the scc_parts mod id so they never collide
 * with SccPort's connector/terminal/transfer ids or TerminalGuiHandler's ids.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

public final class PartsGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return null;
        }
        if (player instanceof EntityPlayerMP && player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D) {
            return null;
        }
        if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return null;
        }
        if (id == PartsMod.GUI_INTERFACE) {
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityInterface)) {
                return null;
            }
            return new InterfaceMenu(player, world, x, y, z);
        }
        if (id == PartsMod.GUI_REQUESTER) {
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityRequester)) {
                return null;
            }
            return new RequesterMenu(player, world, x, y, z);
        }
        if (id == PartsMod.GUI_EMITTER) {
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityRedstoneEmitter)) {
                return null;
            }
            return new EmitterMenu(player, world, x, y, z);
        }
        if (id == PartsMod.GUI_COLLECTOR) {
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityItemCollector)) {
                return null;
            }
            return new ItemCollectorMenu(player, world, x, y, z);
        }
        if (id == PartsMod.GUI_CONSTRUCTOR) {
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityConstructor)) {
                return null;
            }
            return new ConstructorMenu(player, world, x, y, z);
        }
        if (id == PartsMod.GUI_DESTRUCTOR) {
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityDestructor)) {
                return null;
            }
            return new DestructorMenu(player, world, x, y, z);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return PartsMod.proxy == null ? null : PartsMod.proxy.getClientGuiElement(id, player, world, x, y, z);
    }
}
