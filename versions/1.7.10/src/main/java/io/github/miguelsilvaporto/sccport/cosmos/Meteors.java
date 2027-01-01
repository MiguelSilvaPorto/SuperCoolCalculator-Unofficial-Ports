/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Meteors adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/Meteors.java.
 * Loaded chunks only, natural ground only, protection through the port's existing Forge events
 * and SccProtection; see docs/research/sky-events.md §1, §9.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.parts.PartProtection;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.SkyConfig;
import io.github.miguelsilvaporto.sccport.sky.SkyHarvesterCore;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Natural and commanded meteors, catching harvesters, craters and loot. */
public final class Meteors {

    public static final int CATCH_FE = 10000;
    static final int MIN_DISTANCE = 24;
    static final int MAX_DISTANCE = 48;
    static final int FLIGHT_TICKS = 90;
    static final int CRATER_REACH = 6;
    private static final int CHECK_EVERY = 200;
    private static final int CHECKS_PER_NIGHT = 50;
    private static final UUID METEOR_UUID = UUID.nameUUIDFromBytes("scc:meteor".getBytes());
    private static final Map<UUID, Long> LAST_NIGHT = new HashMap<UUID, Long>();
    private static final Map<UUID, Long> SHOWER_COUNT = new HashMap<UUID, Long>();

    private Meteors() {}

    public static void clear() {
        LAST_NIGHT.clear();
        SHOWER_COUNT.clear();
    }

    public static void tick(MinecraftServer server) {
        if (server == null || server.worldServers == null
            || server.worldServers.length == 0
            || server.worldServers[0] == null) {
            return;
        }
        long total = server.worldServers[0].getTotalWorldTime();
        if (total % CHECK_EVERY != 0L) {
            return;
        }
        ControllerConfig config = ControllerConfig.get();
        if (!config.meteors()) {
            return;
        }
        double perCheck = config.meteorChance() / 100.0D / (double) CHECKS_PER_NIGHT;
        for (WorldServer world : server.worldServers) {
            if (world == null || !SkyWorld.isSkyWorld(world) || !night(world)) {
                continue;
            }
            long dayTime = world.getWorldTime();
            long day = dayTime / 24000L;
            boolean shower = MeteorShowers.active(dayTime) && config.meteorShowerMeteors() > 0;
            for (Object object : world.playerEntities) {
                if (!(object instanceof EntityPlayerMP)) {
                    continue;
                }
                EntityPlayerMP player = (EntityPlayerMP) object;
                if (player.capabilities.disableDamage) {
                    continue;
                }
                if (shower) {
                    showerTick(world, player, day, config.meteorShowerMeteors());
                } else if (config.meteorChance() > 0) {
                    Long last = LAST_NIGHT.get(player.getUniqueID());
                    if ((last == null || last.longValue() != day) && world.rand.nextDouble() < perCheck) {
                        LAST_NIGHT.put(player.getUniqueID(), Long.valueOf(day));
                        launchForPlayer(world, player);
                    }
                }
            }
        }
    }

    private static void showerTick(WorldServer world, EntityPlayerMP player, long day, int limit) {
        Long packed = SHOWER_COUNT.get(player.getUniqueID());
        int count = packed != null && packed.longValue() / 64L == day ? (int) (packed.longValue() % 64L) : 0;
        if (count >= limit) {
            return;
        }
        long time = world.getWorldTime() % 24000L;
        if (time >= 22000L) {
            return;
        }
        long slotsLeft = Math.max(1L, (22000L - time) / CHECK_EVERY);
        double chance = Math.min(1.0D, (double) (limit - count) / (double) slotsLeft * 1.3D);
        if (world.rand.nextDouble() < chance) {
            SHOWER_COUNT.put(player.getUniqueID(), Long.valueOf(day * 64L + count + 1L));
            LAST_NIGHT.put(player.getUniqueID(), Long.valueOf(day));
            launchForPlayer(world, player);
        }
    }

    public static boolean night(World world) {
        if (world == null) {
            return false;
        }
        long time = world.getWorldTime() % 24000L;
        return time >= 13000L && time < 23000L;
    }

    public static byte launchForPlayer(World world, EntityPlayerMP player) {
        return launch(world, player, null);
    }

    /**
     * Launch one meteor. target may be null (around the player) or an int[3] block position.
     * Returns 0 impact, 1 catch, 2 burn/fizzle.
     */
    public static byte launch(World world, EntityPlayer player, int[] target) {
        if (!(world instanceof WorldServer)) {
            return 2;
        }
        WorldServer serverWorld = (WorldServer) world;
        Random random = world.rand;
        int radius = 2 + random.nextInt(2);
        int[] spot = null;
        int[] aim = target == null ? null : new int[] { target[0], target[1], target[2] };
        if (aim != null) {
            int[] ground = groundAt(serverWorld, aim[0], aim[2]);
            if (ground != null && Crater.fits(serverWorld, ground[0], ground[1], ground[2], radius)) {
                spot = ground;
            } else if (ground != null) {
                aim = ground;
            }
        } else if (player != null) {
            for (int attempt = 0; attempt < 16 && spot == null; attempt++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double distance = MIN_DISTANCE + random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
                int x = (int) Math.floor(player.posX + Math.cos(angle) * distance);
                int z = (int) Math.floor(player.posZ + Math.sin(angle) * distance);
                int[] ground = groundAt(serverWorld, x, z);
                if (ground != null && Crater.fits(serverWorld, ground[0], ground[1], ground[2], radius)
                    && farFromPlayers(serverWorld, ground[0], ground[1], ground[2])
                    && allowed(serverWorld, ground[0], ground[1], ground[2], radius)) {
                    spot = ground;
                }
                if (aim == null && ground != null) {
                    aim = ground;
                }
            }
        }
        if (aim == null && spot == null) {
            return 2;
        }
        int[] destination = spot != null ? spot : aim;
        TileEntitySkyHarvester catcher = catcher(serverWorld, destination[0], destination[2]);
        byte mode;
        Vec3 arrive;
        if (catcher != null) {
            mode = 1;
            arrive = Vec3.createVectorHelper(
                catcher.xCoord + 0.5D,
                catcher.yCoord + catcher.core()
                    .lensHeight() + 0.6D,
                catcher.zCoord + 0.5D);
        } else if (spot != null && allowed(serverWorld, spot[0], spot[1], spot[2], radius)) {
            mode = 0;
            arrive = Vec3.createVectorHelper(spot[0] + 0.5D, spot[1] + 1.6D, spot[2] + 0.5D);
        } else {
            mode = 2;
            arrive = Vec3.createVectorHelper(
                destination[0] + 0.5D,
                destination[1] + 0.5D + 32 + random.nextInt(16),
                destination[2] + 0.5D);
        }
        double maxY = Math.min(arrive.yCoord + 150.0D, 255.0D + 40.0D);
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double distance = 55.0D + random.nextDouble() * 15.0D;
        Vec3 start = Vec3.createVectorHelper(
            arrive.xCoord + Math.cos(angle) * distance,
            maxY,
            arrive.zCoord + Math.sin(angle) * distance);
        for (int attempt = 0; attempt < 24; attempt++) {
            int sx = MathHelper.floor_double(start.xCoord);
            int sz = MathHelper.floor_double(start.zCoord);
            if (Crater.chunkLoaded(serverWorld, sx, sz)) {
                break;
            }
            angle += Math.PI / 4.0D;
            if (attempt % 8 == 7) {
                distance *= 0.6D;
            }
            start = Vec3.createVectorHelper(
                arrive.xCoord + Math.cos(angle) * distance,
                maxY,
                arrive.zCoord + Math.sin(angle) * distance);
        }
        final int[] landing = destination;
        final int[] finalAim = aim;
        final int craterRadius = radius;
        final TileEntitySkyHarvester harvester = catcher;
        MeteorEntity entity = new MeteorEntity(serverWorld);
        entity.setFlight(start, arrive, FLIGHT_TICKS, mode);
        entity.onArrive = new Runnable() {

            @Override
            public void run() {
                arrive(serverWorld, entity, mode, landing, craterRadius, harvester, finalAim);
            }
        };
        serverWorld.spawnEntityInWorld(entity);
        for (Object object : serverWorld.playerEntities) {
            if (!(object instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP viewer = (EntityPlayerMP) object;
            double dx = viewer.posX - arrive.xCoord;
            double dy = viewer.posY - arrive.yCoord;
            double dz = viewer.posZ - arrive.zCoord;
            if (dx * dx + dy * dy + dz * dz > 36864.0D) {
                continue;
            }
            if (viewer.playerNetServerHandler != null) {
                viewer.playerNetServerHandler.sendPacket(
                    new S29PacketSoundEffect(
                        CosmosMod.MODID + ":meteor_flyby",
                        viewer.posX + Math.cos(angle) * 12.0D,
                        viewer.posY + 4.0D,
                        viewer.posZ + Math.sin(angle) * 12.0D,
                        1.6F,
                        0.9F + random.nextFloat() * 0.2F));
            }
        }
        SccPort.LOG.info(
            "meteor launched at {}, {}, {} in dimension {} - {}",
            Integer.valueOf(landing[0]),
            Integer.valueOf(landing[1]),
            Integer.valueOf(landing[2]),
            Integer.valueOf(serverWorld.provider.dimensionId),
            mode == 1 ? "catch by harvester at " + (harvester == null ? "?" : harvester.xCoord + "," + harvester.zCoord)
                : mode == 2 ? "burn-up" : "impact r=" + radius);
        return mode;
    }

    public static int[] groundAt(World world, int x, int z) {
        if (!Crater.chunkLoaded(world, x, z)) {
            return null;
        }
        int y = world.getHeightValue(x, z) - 1;
        if (y <= 1) {
            return null;
        }
        while (y > 1 && Crater.soft(world, x, y, z)) {
            y--;
        }
        return new int[] { x, y, z };
    }

    private static boolean farFromPlayers(World world, int x, int y, int z) {
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) object;
            if (player.capabilities.disableDamage) {
                continue;
            }
            double dx = player.posX - (x + 0.5D);
            double dy = player.posY - (y + 0.5D);
            double dz = player.posZ - (z + 0.5D);
            if (dx * dx + dy * dy + dz * dz < 576.0D) {
                return false;
            }
        }
        return true;
    }

    /**
     * Claims and protected areas: when meteorsAvoidClaims is on, ask the same protection hooks the
     * rest of the port uses for every affected chunk, and the vanilla spawn protection.
     */
    public static boolean allowed(World world, int x, int y, int z, int radius) {
        if (!ControllerConfig.get()
            .meteorsAvoidClaims()) {
            return true;
        }
        if (!(world instanceof WorldServer)) {
            return true;
        }
        try {
            WorldServer serverWorld = (WorldServer) world;
            MinecraftServer server = MinecraftServer.getServer();
            if (server != null) {
                net.minecraftforge.common.util.FakePlayer fake = net.minecraftforge.common.util.FakePlayerFactory
                    .get(serverWorld, new com.mojang.authlib.GameProfile(METEOR_UUID, "[SCC Meteor]"));
                if (server.isBlockProtected(serverWorld, x, y + 1, z, fake)) {
                    return false;
                }
            }
            int reach = radius + CRATER_REACH;
            for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) {
                for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) {
                    if (!Crater.chunkLoaded(serverWorld, cx << 4, cz << 4)) {
                        continue;
                    }
                    int repX = Math.max(cx << 4, Math.min((cx << 4) + 15, x));
                    int repZ = Math.max(cz << 4, Math.min((cz << 4) + 15, z));
                    if (!PartProtection.canPlace(
                        serverWorld,
                        repX,
                        y + 1,
                        repZ,
                        serverWorld.getBlock(repX, y, repZ),
                        null,
                        null,
                        METEOR_UUID,
                        "[SCC Meteor]")) {
                        return false;
                    }
                    if (!PartProtection.canBreak(
                        serverWorld,
                        repX,
                        y,
                        repZ,
                        serverWorld.getBlock(repX, y, repZ),
                        serverWorld.getBlockMetadata(repX, y, repZ),
                        null,
                        null,
                        METEOR_UUID,
                        "[SCC Meteor]")) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Throwable error) {
            SccPort.LOG.warn("meteor claim check failed: {}", error.toString());
            return false;
        }
    }

    public static int catchRange(SccTier tier) {
        int ordinal = tier == null ? 0 : Math.max(0, tier.ordinal());
        return 64 + ordinal * 64 / 5;
    }

    private static TileEntitySkyHarvester catcher(WorldServer world, int x, int z) {
        int maxRange = catchRange(SccTier.SINGULARITY);
        TileEntitySkyHarvester best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int cx = x - maxRange >> 4; cx <= x + maxRange >> 4; cx++) {
            for (int cz = z - maxRange >> 4; cz <= z + maxRange >> 4; cz++) {
                if (!Crater.chunkLoaded(world, cx << 4, cz << 4)) {
                    continue;
                }
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (Object object : chunk.chunkTileEntityMap.values()) {
                    if (!(object instanceof TileEntitySkyHarvester)) {
                        continue;
                    }
                    TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) object;
                    SkyHarvesterCore core = harvester.core();
                    LensItem lens = core == null ? null : core.lens();
                    if (lens == null) {
                        continue;
                    }
                    int range = catchRange(lens.tier());
                    double dx = harvester.xCoord - x;
                    double dz = harvester.zCoord - z;
                    double distance = dx * dx + dz * dz;
                    if (distance <= (double) range * range && distance < bestDistance && ready(world, harvester)) {
                        best = harvester;
                        bestDistance = distance;
                    }
                }
            }
        }
        if (best != null && !pay(world, best)) {
            return null;
        }
        return best;
    }

    private static boolean ready(WorldServer world, TileEntitySkyHarvester harvester) {
        SkyHarvesterCore core = harvester.core();
        if (core == null || !core.formed() || !SkyWorld.isSkyWorld(world)) {
            return false;
        }
        int skyY = harvester.yCoord + core.masts() + 1;
        if (!world.canBlockSeeTheSky(harvester.xCoord, skyY, harvester.zCoord)) {
            return false;
        }
        if (!SkyConfig.power()) {
            return true;
        }
        return SkyPower
            .draw(
                world,
                harvester.xCoord,
                harvester.yCoord,
                harvester.zCoord,
                CATCH_FE,
                true,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.HARVESTERS)
            .drawn() >= CATCH_FE;
    }

    private static boolean pay(WorldServer world, TileEntitySkyHarvester harvester) {
        if (!SkyConfig.power()) {
            return true;
        }
        SkyPower.Draw check = SkyPower.draw(
            world,
            harvester.xCoord,
            harvester.yCoord,
            harvester.zCoord,
            CATCH_FE,
            true,
            io.github.miguelsilvaporto.sccport.controller.PowerGroups.HARVESTERS);
        if (check.drawn() < CATCH_FE) {
            return false;
        }
        SkyPower.draw(
            world,
            harvester.xCoord,
            harvester.yCoord,
            harvester.zCoord,
            CATCH_FE,
            false,
            io.github.miguelsilvaporto.sccport.controller.PowerGroups.HARVESTERS);
        return true;
    }

    private static void arrive(WorldServer world, MeteorEntity entity, byte mode, int[] pos, int radius,
        TileEntitySkyHarvester harvester, int[] aim) {
        Vec3 at = entity.at(1.0F);
        if (mode == 0) {
            if (!Crater.chunkLoaded(world, pos[0], pos[2]) || !Crater.fits(world, pos[0], pos[1], pos[2], radius)
                || !allowed(world, pos[0], pos[1], pos[2], radius)) {
                fizzle(world, Vec3.createVectorHelper(pos[0] + 0.5D, pos[1] + 2.5D, pos[2] + 0.5D));
                return;
            }
            int[] meteor = Crater.dig(world, pos[0], pos[1], pos[2], radius, world.rand);
            impactEffects(world, Vec3.createVectorHelper(meteor[0] + 0.5D, meteor[1] + 0.5D, meteor[2] + 0.5D), radius);
            tellWhere(world, Vec3.createVectorHelper(pos[0] + 0.5D, pos[1] + 0.5D, pos[2] + 0.5D));
        } else if (mode == 1) {
            if (harvester == null || harvester.isInvalid()
                || !world.blockExists(harvester.xCoord, harvester.yCoord, harvester.zCoord)) {
                fizzle(world, at);
                return;
            }
            deliver(world, harvester);
        } else {
            fizzle(world, at);
            int[] target = aim == null ? pos : aim;
            tell(
                world,
                Vec3.createVectorHelper(target[0] + 0.5D, target[1] + 0.5D, target[2] + 0.5D),
                "scc.meteor.burned");
        }
    }

    private static void deliver(WorldServer world, TileEntitySkyHarvester harvester) {
        LensItem lens = harvester.core()
            .lens();
        SccTier tier = lens == null ? SccTier.BASIC : lens.tier();
        List<net.minecraft.item.ItemStack> loot = MeteorLoot.caught(world, tier, world.rand);
        NetworkView view = NetworkCache.view(world, harvester.xCoord, harvester.yCoord, harvester.zCoord);
        if (view != null) {
            view.keepFresh(world);
        }
        for (net.minecraft.item.ItemStack stack : loot) {
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            net.minecraft.item.ItemStack rest = stack;
            if (view != null) {
                rest = view.insert(stack.copy(), false);
                if (rest == null || rest.stackSize <= 0) {
                    rest = null;
                }
            }
            if (rest != null && rest.stackSize > 0) {
                EntityItem item = new EntityItem(
                    world,
                    harvester.xCoord + 0.5D,
                    harvester.yCoord + 1.1D,
                    harvester.zCoord - 0.35D,
                    rest.copy());
                world.spawnEntityInWorld(item);
            }
        }
        double y = harvester.yCoord + harvester.core()
            .lensHeight();
        spark(world, "fireworksSpark", harvester.xCoord + 0.5D, y, harvester.zCoord + 0.5D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        spark(world, "magicCrit", harvester.xCoord + 0.5D, y, harvester.zCoord + 0.5D, 50, 0.3D, 0.3D, 0.3D, 0.25D);
        spark(
            world,
            "fireworksSpark",
            harvester.xCoord + 0.5D,
            y,
            harvester.zCoord + 0.5D,
            30,
            0.4D,
            0.4D,
            0.4D,
            0.15D);
        world.playSoundEffect(
            harvester.xCoord + 0.5D,
            harvester.yCoord + 3.5D,
            harvester.zCoord + 0.5D,
            CosmosMod.MODID + ":meteor_catch",
            2.0F,
            1.0F);
        tell(world, Vec3.createVectorHelper(harvester.xCoord + 0.5D, y, harvester.zCoord + 0.5D), "scc.meteor.caught");
        StarLog.awardNear(world, harvester.xCoord, harvester.yCoord, harvester.zCoord, 96.0D, "meteor");
        StarStats.addNear(world, harvester.xCoord, harvester.yCoord, harvester.zCoord, 96.0D, StarStats.METEORS, 1L);
        SccPort.LOG.info(
            "meteor caught by harvester at {}, {}, {}",
            Integer.valueOf(harvester.xCoord),
            Integer.valueOf(harvester.yCoord),
            Integer.valueOf(harvester.zCoord));
    }

    private static void impactEffects(WorldServer world, Vec3 at, int radius) {
        spark(world, "hugeexplosion", at.xCoord, at.yCoord + 0.5D, at.zCoord, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        spark(world, "lava", at.xCoord, at.yCoord + 0.5D, at.zCoord, 30, radius * 0.5D, 0.3D, radius * 0.5D, 0.2D);
        spark(
            world,
            "largesmoke",
            at.xCoord,
            at.yCoord + 0.8D,
            at.zCoord,
            40,
            radius * 0.6D,
            0.4D,
            radius * 0.6D,
            0.06D);
        spark(world, "flame", at.xCoord, at.yCoord + 0.6D, at.zCoord, 40, radius * 0.6D, 0.3D, radius * 0.6D, 0.08D);
        world.playSoundEffect(at.xCoord, at.yCoord, at.zCoord, CosmosMod.MODID + ":meteor_impact", 4.0F, 0.9F);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            at.xCoord - radius - 1.5D,
            at.yCoord - 2.5D,
            at.zCoord - radius - 1.5D,
            at.xCoord + radius + 1.5D,
            at.yCoord + 2.5D,
            at.zCoord + radius + 1.5D);
        @SuppressWarnings("unchecked")
        List<EntityLivingBase> hurt = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
        for (EntityLivingBase entity : hurt) {
            double dx = entity.posX - at.xCoord;
            double dz = entity.posZ - at.zCoord;
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length < 0.01D) {
                dx = 0.5D;
                dz = 0.0D;
                length = 0.5D;
            }
            entity.attackEntityFrom(DamageSource.inFire, 4.0F);
            entity.motionX += dx / length * 0.9D;
            entity.motionY += 0.5D;
            entity.motionZ += dz / length * 0.9D;
            entity.velocityChanged = true;
        }
    }

    private static void fizzle(WorldServer world, Vec3 at) {
        spark(world, "fireworksSpark", at.xCoord, at.yCoord, at.zCoord, 40, 0.8D, 0.8D, 0.8D, 0.12D);
        spark(world, "largesmoke", at.xCoord, at.yCoord, at.zCoord, 20, 0.6D, 0.6D, 0.6D, 0.04D);
        spark(world, "flame", at.xCoord, at.yCoord, at.zCoord, 20, 0.6D, 0.6D, 0.6D, 0.06D);
        world.playSoundEffect(at.xCoord, at.yCoord, at.zCoord, "fireworks.twinkle", 3.0F, 0.6F);
    }

    private static void spark(WorldServer world, String name, double x, double y, double z, int count, double sx,
        double sy, double sz, double speed) {
        // Vanilla 1.7.10 broadcast helper (Forge's WorldServer.func_147487_a).
        world.func_147487_a(name, x, y, z, count, sx, sy, sz, speed);
    }

    private static void tell(WorldServer world, Vec3 at, String key) {
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) object;
            double dx = player.posX - at.xCoord;
            double dy = player.posY - at.yCoord;
            double dz = player.posZ - at.zCoord;
            if (dx * dx + dy * dy + dz * dz < 9216.0D) {
                ChatComponentTranslation message = new ChatComponentTranslation(key);
                message.getChatStyle()
                    .setColor(EnumChatFormatting.GOLD);
                player.addChatMessage(message);
            }
        }
    }

    private static void tellWhere(WorldServer world, Vec3 at) {
        for (Object object : world.playerEntities) {
            if (!(object instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) object;
            double dx = at.xCoord - player.posX;
            double dz = at.zCoord - player.posZ;
            if (dx * dx + dz * dz >= 9216.0D) {
                continue;
            }
            int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
            ChatComponentTranslation message = new ChatComponentTranslation(
                "scc.meteor.impact.where",
                Integer.valueOf(distance),
                new ChatComponentTranslation("scc.compass." + compass(dx, dz)));
            message.getChatStyle()
                .setColor(EnumChatFormatting.GOLD);
            player.addChatMessage(message);
        }
    }

    public static String compass(double dx, double dz) {
        double degrees = Math.toDegrees(Math.atan2(-dz, dx));
        int index = (int) Math.floorMod(Math.round(degrees / 45.0D), 8L);
        String[] names = { "e", "ne", "n", "nw", "w", "sw", "s", "se" };
        return names[index];
    }

    /** Translation key of the result reported by the OP command. */
    public static String modeKey(byte mode) {
        if (mode == 1) {
            return "scc.meteor.command.mode.catch";
        }
        if (mode == 2) {
            return "scc.meteor.command.mode.burn";
        }
        return "scc.meteor.command.mode.impact";
    }
}
