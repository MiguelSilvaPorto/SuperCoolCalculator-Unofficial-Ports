/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared structure view over Minecraft worlds; never loads a chunk. Rules adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import net.minecraft.block.Block;
import net.minecraft.world.World;

/** A {@link StructureView} over a Minecraft world that checks blockExists before reads. */
public final class StructureWorld implements StructureView {

    private static final StructureView EMPTY = new StructureWorld(null);

    private final World world;

    private StructureWorld(World world) {
        this.world = world;
    }

    public static StructureView of(World world) {
        return world == null ? EMPTY : new StructureWorld(world);
    }

    @Override
    public boolean loaded(int x, int y, int z) {
        return world != null && world.blockExists(x, y, z);
    }

    @Override
    public Block block(int x, int y, int z) {
        return loaded(x, y, z) ? world.getBlock(x, y, z) : null;
    }
}
