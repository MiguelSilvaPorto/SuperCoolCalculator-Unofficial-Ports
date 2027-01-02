package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

/**
 * Seam over the world for the Star Quarry logic. Every block read must be checked with
 * {@link #blockLoaded(int, int, int)} first; the game implementation answers through
 * {@code World.blockExists} and never loads or generates a chunk. Tests can provide a map.
 */
public interface QuarryWorld {

    boolean blockLoaded(int x, int y, int z);

    /**
     * Null when this place can be dug, otherwise why it has to wait. The game loads the chunk for it and keeps at most
     * so many of them.
     */
    default String reach(int x, int y, int z, int most) {
        return blockLoaded(x, y, z) ? null : "unloaded";
    }

    Block blockAt(int x, int y, int z);

    int metaAt(int x, int y, int z);

    float hardness(int x, int y, int z, Block block, int meta);

    boolean isAir(int x, int y, int z);

    boolean isFluid(int x, int y, int z);

    boolean isSourceFluid(int x, int y, int z);

    /**
     * Puts the bucket's worth of the source block here into the fluid storage of the network, as far as there is room.
     */
    default void storeFluid(int x, int y, int z) {}

    boolean isNetworkBlock(int x, int y, int z);

    boolean holdsItems(int x, int y, int z);

    boolean hasEntities(int x, int y, int z);

    boolean isRedstonePowered(int x, int y, int z);

    void setAir(int x, int y, int z);

    void setBlock(int x, int y, int z, Block block, int meta);

    boolean fireBreakEvent(int x, int y, int z, Block block, int meta, UUID owner, String ownerName);

    List<ItemStack> drops(int x, int y, int z, int fortune, boolean silk, UUID owner, String ownerName);

    boolean powerEnabled();

    long drawPower(long wanted, boolean simulate);

    ItemStack insertNetwork(ItemStack stack);

    ItemStack insertAdjacent(ItemStack stack);

    ItemStack extractNetwork(ItemStack prototype, int amount);

    long gameTime();

    int maxBuildHeight();

    void setActive(int x, int y, int z, boolean active);

    /** Counts mined blocks for the owner, and the finished pit. */
    default void count(UUID owner, long blocks, boolean finished) {}

    void notice(UUID owner, String ownerName, int x, int y, int z, boolean filled);

    void sync();

    boolean watched();

    String blockKey(int x, int y, int z);

    void playSound(String key, double x, double y, double z, float volume, float pitch);
}
