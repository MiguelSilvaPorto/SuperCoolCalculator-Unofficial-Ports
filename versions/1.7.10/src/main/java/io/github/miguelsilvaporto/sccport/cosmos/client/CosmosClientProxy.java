/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side proxy of the cosmos package: screens, entity renderers and client caches.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.BlockSkySensor;
import io.github.miguelsilvaporto.sccport.cosmos.ContainerSkySensor;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosCommonProxy;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosMod;
import io.github.miguelsilvaporto.sccport.cosmos.MeteorEntity;

@SideOnly(Side.CLIENT)
public class CosmosClientProxy extends CosmosCommonProxy {

    @Override
    public void preInit() {
        RenderingRegistry.registerEntityRenderingHandler(MeteorEntity.class, new CosmosMeteorRenderer());
        cpw.mods.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(
            io.github.miguelsilvaporto.sccport.cosmos.TileEntityChronoDial.class,
            new CosmosChronoRenderer());
        cpw.mods.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(
            io.github.miguelsilvaporto.sccport.cosmos.TileEntityObservatory.class,
            new CosmosObservatoryRenderer());
        cpw.mods.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(
            io.github.miguelsilvaporto.sccport.cosmos.TileEntityPlanetarium.class,
            new CosmosPlanetariumRenderer());
        CosmosClient.init();
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == CosmosMod.GUI_SKY_SENSOR) {
            if (world == null || !world.blockExists(x, y, z) || !(world.getBlock(x, y, z) instanceof BlockSkySensor)) {
                return null;
            }
            return new GuiSkySensor(new ContainerSkySensor(player.inventory, world, x, y, z));
        }
        if (id == CosmosMod.GUI_CHRONO_DIAL) {
            if (world == null || !world.blockExists(x, y, z)
                || !(world.getBlock(x, y, z) instanceof io.github.miguelsilvaporto.sccport.cosmos.BlockChronoDial)) {
                return null;
            }
            return new GuiChronoDial(
                new io.github.miguelsilvaporto.sccport.cosmos.ContainerChronoDial(player.inventory, world, x, y, z));
        }
        if (id == CosmosMod.GUI_OBSERVATORY) {
            if (world == null || !world.blockExists(x, y, z)
                || !(world.getBlock(x, y, z) instanceof io.github.miguelsilvaporto.sccport.cosmos.BlockObservatory)) {
                return null;
            }
            return new GuiObservatory(
                new io.github.miguelsilvaporto.sccport.cosmos.ContainerObservatory(player.inventory, world, x, y, z));
        }
        if (id == CosmosMod.GUI_PEDESTAL) {
            if (world == null || !world.blockExists(x, y, z)
                || !(world.getBlock(
                    x,
                    y,
                    z) instanceof io.github.miguelsilvaporto.sccport.cosmos.BlockConstellationPedestal)) {
                return null;
            }
            return new GuiConstellationPedestal(
                new io.github.miguelsilvaporto.sccport.cosmos.ContainerConstellationPedestal(
                    player.inventory,
                    world,
                    x,
                    y,
                    z));
        }
        if (id == CosmosMod.GUI_PLANETARIUM) {
            if (world == null || !world.blockExists(x, y, z)
                || !(world.getBlock(x, y, z) instanceof io.github.miguelsilvaporto.sccport.cosmos.BlockPlanetarium)) {
                return null;
            }
            return new GuiPlanetarium(
                new io.github.miguelsilvaporto.sccport.cosmos.ContainerPlanetarium(player.inventory, world, x, y, z));
        }
        return null;
    }

    @Override
    public void receiveStarSync(String log, String stats, String fresh) {
        StarLogClient.receive(log, stats, fresh);
    }

    @Override
    public void receiveObservatory(int x, int y, int z, int window, NBTTagCompound data) {
        ObservatoryClient.receive(x, y, z, window, data);
    }

    @Override
    public void receiveOrbit(int entityId, int packed) {
        OrbitClient.receive(entityId, packed);
    }

    @Override
    public void openStarLog() {
        StarLogClient.open();
    }
}
