/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side of the package,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/cosmos/CosmosClient.java and
 * client/gear/GadgetClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.gravity.BlockGravityLift;
import io.github.miguelsilvaporto.sccport.gravity.Gadgets;
import io.github.miguelsilvaporto.sccport.gravity.GravityCommonProxy;
import io.github.miguelsilvaporto.sccport.gravity.GravityContent;
import io.github.miguelsilvaporto.sccport.gravity.GravityGrenadeEntity;
import io.github.miguelsilvaporto.sccport.gravity.GravityLift;
import io.github.miguelsilvaporto.sccport.gravity.GravityNotices;
import io.github.miguelsilvaporto.sccport.gravity.LiftRide;
import io.github.miguelsilvaporto.sccport.gravity.LiftedBlockEntity;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;
import io.github.miguelsilvaporto.sccport.gravity.TileEntityGravityLift;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

@SideOnly(Side.CLIENT)
public final class GravityClientProxy extends GravityCommonProxy {

    private final LiftClient lift = new LiftClient();

    @Override
    public void preInit() {
        GravityLift.clientPass = lift;
        FMLCommonHandler.instance()
            .bus()
            .register(lift);
        BlockGravityLift.renderId = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new GravityLiftBlockRenderer(BlockGravityLift.renderId));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityGravityLift.class, new GravityLiftRenderer());
        RenderingRegistry.registerEntityRenderingHandler(LiftedBlockEntity.class, new LiftedBlockRenderer());
        RenderingRegistry
            .registerEntityRenderingHandler(GravityGrenadeEntity.class, new GrenadeRenderer(GravityContent.GRENADE));
        RenderingRegistry.registerEntityRenderingHandler(LittleStarEntity.class, new LittleStarRenderer());
    }

    @Override
    public void ride(final LiftRide ride) {
        Minecraft.getMinecraft()
            .func_152344_a(new Runnable() {

                @Override
                public void run() {
                    lift.start(ride);
                }
            });
    }

    @Override
    public void notice(final GravityNotices notice) {
        final Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.func_152344_a(new Runnable() {

            @Override
            public void run() {
                if (minecraft.ingameGUI != null) {
                    minecraft.ingameGUI.func_110326_a(
                        notice.colour() + StatCollector
                            .translateToLocalFormatted(notice.key(), notice.localizedArguments(ClientLanguage.code())),
                        false);
                }
            }
        });
    }

    @Override
    public void swirl(Entity grenade, int tick) {
        World world = grenade.worldObj;
        double radius = Gadgets.GRENADE_RADIUS;
        double x = grenade.posX;
        double y = grenade.posY;
        double z = grenade.posZ;
        for (int i = 0; i < 4; i++) {
            double angle = tick * 0.35D + i * Math.PI / 2.0D;
            double out = radius * (1.0D - (tick * 3 + i * 7) % 20 / 20.0D);
            double px = x + Math.cos(angle) * out;
            double pz = z + Math.sin(angle) * out;
            spark(
                world,
                SparkKind.REVERSE_PORTAL,
                px,
                y + (i - 1.5D) * 0.15D,
                pz,
                (x - px) * 0.08D,
                0.0D,
                (z - pz) * 0.08D);
        }
        spark(
            world,
            SparkKind.PORTAL,
            x,
            y,
            z,
            (world.rand.nextDouble() - 0.5D) * 1.5D,
            (world.rand.nextDouble() - 0.5D) * 1.5D,
            (world.rand.nextDouble() - 0.5D) * 1.5D);
        if (tick % 3 == 0) {
            spark(world, SparkKind.END_ROD, x, y, z, 0.0D, 0.0D, 0.0D);
        }
    }

    /** Count 0 is one particle with exactly this movement. */
    private static void spark(World world, SparkKind kind, double x, double y, double z, double mx, double my,
        double mz) {
        SparkClient.spawnBurst(world, kind, x, y, z, 0, mx, my, mz, 1.0D, 0xFFFFFF, 1.0F, false);
    }
}
