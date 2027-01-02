package io.github.miguelsilvaporto.sccport.breaking;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A tiny single-block World used to ask the real 1.7.10 block pipeline for drops. Only the
 * origin (0, 64, 0) exists; anything that needs a chunk, a neighbor, light, biome, entities,
 * tile entities or time/weather beyond the copied safe context marks the simulation unsafe and
 * the caller refuses the block instead of guessing.
 */
public class BreakingDropWorld extends World {

    static final int ORIGIN_X = 0;
    static final int ORIGIN_Y = 64;
    static final int ORIGIN_Z = 0;

    /** A non-null air block even when the unit-test JVM has not run Minecraft Bootstrap. */
    private static final Block AIR = new Block(Material.air) {};

    private Block originBlock = AIR;
    private int originMeta;
    private boolean capturing;
    private boolean unsafe;
    private String unsafeReason;
    private String unsafeDetail;
    private final List<ItemStack> captured = new ArrayList<ItemStack>();
    private final Random fallbackRand = new Random(0x5CC0BEA7L);

    private static final class FakeSaveHandler implements ISaveHandler {

        private final WorldInfo info;

        private FakeSaveHandler(WorldInfo info) {
            this.info = info;
        }

        @Override
        public WorldInfo loadWorldInfo() {
            return info;
        }

        @Override
        public void checkSessionLock() {}

        @Override
        public net.minecraft.world.chunk.storage.IChunkLoader getChunkLoader(WorldProvider provider) {
            return null;
        }

        @Override
        public void saveWorldInfoWithPlayer(WorldInfo info, net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void saveWorldInfo(WorldInfo info) {}

        @Override
        public net.minecraft.world.storage.IPlayerFileData getSaveHandler() {
            return null;
        }

        @Override
        public void flush() {}

        @Override
        public File getWorldDirectory() {
            return new File(".");
        }

        @Override
        public File getMapFileFromName(String name) {
            return null;
        }

        @Override
        public String getWorldDirectoryName() {
            return "scc_breaking_drop";
        }
    }

    private static final class FakeProvider extends WorldProvider {

        private FakeProvider(int dimension) {
            this.dimensionId = dimension;
            this.hasNoSky = false;
            this.isHellWorld = false;
        }

        @Override
        protected void registerWorldChunkManager() {
            this.worldChunkMgr = null;
        }

        @Override
        public IChunkProvider createChunkGenerator() {
            return null;
        }

        @Override
        public String getDimensionName() {
            return "SCC Breaking Drop";
        }
    }

    protected BreakingDropWorld(World real) {
        super(
            new FakeSaveHandler(copyInfo(real)),
            "scc_breaking_drop",
            new WorldSettings(copyInfo(real)),
            new FakeProvider(real == null || real.provider == null ? 0 : real.provider.dimensionId),
            null);
        this.isRemote = false;
        this.restoringBlockSnapshots = false;
    }

    private static WorldInfo copyInfo(World real) {
        WorldInfo info;
        if (real == null || real.getWorldInfo() == null) {
            info = new WorldInfo(
                new WorldSettings(0L, WorldSettings.GameType.SURVIVAL, true, false, WorldType.DEFAULT),
                "scc_breaking_drop");
            info.setServerInitialized(true);
            info.getGameRulesInstance()
                .setOrCreateGameRule("doTileDrops", "true");
        } else {
            WorldInfo source = real.getWorldInfo();
            info = new WorldInfo(new WorldSettings(source), "scc_breaking_drop");
            info.setWorldTime(real.getWorldTime());
            info.incrementTotalWorldTime(real.getTotalWorldTime());
            info.setServerInitialized(true);
            info.getGameRulesInstance()
                .setOrCreateGameRule(
                    "doTileDrops",
                    real.getGameRules()
                        .getGameRuleStringValue("doTileDrops"));
        }
        info.setSpawnPosition(ORIGIN_X, ORIGIN_Y, ORIGIN_Z);
        return info;
    }

    protected final void prepare(World real, Block block, int metadata) {
        this.capturing = false;
        this.unsafe = false;
        this.unsafeReason = null;
        this.unsafeDetail = null;
        this.captured.clear();
        this.isRemote = false;
        this.restoringBlockSnapshots = false;
        WorldInfo info = copyInfo(real);
        this.worldInfo = info;
        if (real != null) {
            this.rand = real.rand != null ? real.rand : fallbackRand;
            if (real.provider != null && this.provider instanceof FakeProvider) {
                FakeProvider fake = (FakeProvider) this.provider;
                fake.dimensionId = real.provider.dimensionId;
                fake.isHellWorld = real.provider.isHellWorld;
                fake.hasNoSky = real.provider.hasNoSky;
            }
        } else {
            this.rand = fallbackRand;
        }
        this.originBlock = block == null ? AIR : block;
        this.originMeta = metadata;
        this.capturing = true;
    }

    protected final void finish() {
        this.capturing = false;
    }

    boolean isOrigin(int x, int y, int z) {
        return x == ORIGIN_X && y == ORIGIN_Y && z == ORIGIN_Z;
    }

    boolean unsafe() {
        return unsafe;
    }

    String unsafeReason() {
        return unsafeReason == null ? "world_query" : unsafeReason;
    }

    String unsafeDetail() {
        return unsafeDetail;
    }

    protected final List<ItemStack> captured() {
        return captured;
    }

    private void markUnsafe(String reason) {
        if (!capturing || unsafe) {
            return;
        }
        this.unsafe = true;
        this.unsafeReason = reason == null ? "world_query" : reason;
        StackTraceElement[] stack = Thread.currentThread()
            .getStackTrace();
        StringBuilder detail = new StringBuilder();
        if (stack != null) {
            for (int i = 0; i < stack.length && detail.length() < 160; i++) {
                String name = stack[i].getClassName();
                if (name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.")) {
                    continue;
                }
                if (detail.length() > 0) {
                    detail.append(" <- ");
                }
                detail.append(name)
                    .append('.')
                    .append(stack[i].getMethodName());
            }
        }
        this.unsafeDetail = detail.length() == 0 ? null : detail.toString();
    }

    // --- block access -------------------------------------------------------

    @Override
    public Block getBlock(int x, int y, int z) {
        if (isOrigin(x, y, z)) {
            return originBlock == null ? AIR : originBlock;
        }
        markUnsafe("world_query");
        return AIR;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        if (isOrigin(x, y, z)) {
            return originBlock == null || originBlock == AIR ? 0 : originMeta;
        }
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        if (isOrigin(x, y, z)) {
            return originBlock == null || originBlock == AIR;
        }
        markUnsafe("world_query");
        return true;
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        markUnsafe("world_query");
        return null;
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        if (isOrigin(x, y, z)) {
            return true;
        }
        markUnsafe("world_query");
        return false;
    }

    @Override
    public boolean chunkExists(int x, int z) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public net.minecraft.world.chunk.Chunk getChunkFromChunkCoords(int x, int z) {
        markUnsafe("world_query");
        return null;
    }

    @Override
    public IChunkProvider getChunkProvider() {
        markUnsafe("world_query");
        return null;
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return null;
    }

    @Override
    protected int func_152379_p() {
        return 0;
    }

    @Override
    public int getBlockLightValue(int x, int y, int z) {
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public int getFullBlockLightValue(int x, int y, int z) {
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public int getBlockLightValue_do(int x, int y, int z, boolean checkingNeighbor) {
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public int getSavedLightValue(net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public float getLightBrightness(int x, int y, int z) {
        markUnsafe("world_query");
        return 0.0F;
    }

    @Override
    public boolean canBlockSeeTheSky(int x, int y, int z) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public int getHeightValue(int x, int z) {
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoords(int x, int z) {
        markUnsafe("world_query");
        return null;
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
        markUnsafe("world_query");
        return defaultValue;
    }

    @Override
    public boolean isBlockIndirectlyGettingPowered(int x, int y, int z) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public boolean getIndirectPowerOutput(int x, int y, int z, int direction) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public int getIndirectPowerLevelTo(int x, int y, int z, int direction) {
        markUnsafe("world_query");
        return 0;
    }

    @Override
    public boolean canBlockFreeze(int x, int y, int z, boolean byWater) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public boolean canSnowAtBody(int x, int y, int z, boolean checkLight) {
        markUnsafe("world_query");
        return false;
    }

    @Override
    public float getWeightedThunderStrength(float delta) {
        markUnsafe("world_query");
        return 0.0F;
    }

    @Override
    public float getRainStrength(float delta) {
        return 0.0F;
    }

    // --- writes -------------------------------------------------------------

    @Override
    public boolean setBlock(int x, int y, int z, Block block) {
        return setBlock(x, y, z, block, 0, 3);
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block, int metadata, int flags) {
        if (isOrigin(x, y, z)) {
            this.originBlock = block == null ? AIR : block;
            this.originMeta = metadata;
            return true;
        }
        markUnsafe("setBlock");
        return false;
    }

    @Override
    public boolean setBlockToAir(int x, int y, int z) {
        if (isOrigin(x, y, z)) {
            this.originBlock = AIR;
            this.originMeta = 0;
            return true;
        }
        markUnsafe("setBlockToAir");
        return false;
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int metadata, int flags) {
        if (isOrigin(x, y, z)) {
            this.originMeta = metadata;
            return true;
        }
        markUnsafe("setBlockMetadata");
        return false;
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        if (isOrigin(x, y, z)) {
            return;
        }
        markUnsafe("removeTileEntity");
    }

    @Override
    public void setTileEntity(int x, int y, int z, TileEntity tile) {
        markUnsafe("setTileEntity");
    }

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void markBlockForUpdate(int x, int y, int z) {}

    @Override
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

    @Override
    public void notifyBlockChange(int x, int y, int z, Block block) {}

    @Override
    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {}

    @Override
    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int side) {}

    @Override
    public void notifyBlockOfNeighborChange(int x, int y, int z, Block block) {}

    @Override
    public void scheduleBlockUpdate(int x, int y, int z, Block block, int delay) {}

    // --- entities, sound and effects ---------------------------------------

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        if (!capturing) {
            return false;
        }
        if (entity instanceof EntityItem) {
            ItemStack stack = ((EntityItem) entity).getEntityItem();
            if (stack != null) {
                captured.add(stack.copy());
            }
            return true;
        }
        if (entity instanceof EntityXPOrb) {
            // Item-only calculator: experience orbs are ignored, never converted to items.
            return true;
        }
        if (entity != null) {
            markUnsafe("non_item_entity");
        }
        return true;
    }

    @Override
    public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {}

    @Override
    public void playSound(double x, double y, double z, String sound, float volume, float pitch,
        boolean distanceDelay) {}

    @Override
    public void playSoundAtEntity(Entity entity, String sound, float volume, float pitch) {}

    @Override
    public void playSoundToNearExcept(net.minecraft.entity.player.EntityPlayer player, String sound, float volume,
        float pitch) {}

    @Override
    public void playRecord(String name, int x, int y, int z) {}

    @Override
    public void spawnParticle(String particle, double x, double y, double z, double velocityX, double velocityY,
        double velocityZ) {}

    @Override
    public <T> List<T> getEntitiesWithinAABB(Class<T> clazz, net.minecraft.util.AxisAlignedBB box) {
        markUnsafe("world_query");
        return new ArrayList<T>();
    }

    @Override
    public List<Entity> getEntitiesWithinAABBExcludingEntity(Entity entity, net.minecraft.util.AxisAlignedBB box) {
        markUnsafe("world_query");
        return new ArrayList<Entity>();
    }

    @Override
    public net.minecraft.entity.player.EntityPlayer getClosestPlayer(double x, double y, double z, double distance) {
        markUnsafe("world_query");
        return null;
    }

    @Override
    public Entity getEntityByID(int id) {
        return null;
    }

    @Override
    public GameRules getGameRules() {
        return worldInfo == null ? new GameRules() : worldInfo.getGameRulesInstance();
    }

    @Override
    public void updateWeatherBody() {}

    @Override
    public boolean updateLightByType(net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
        return false;
    }
}
