/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared structure view so the server survey and the client ghost preview read the world
 * through the same loaded-chunk-safe path. Rules adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX). See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import net.minecraft.block.Block;

/** Minimal block read view; every implementation checks loaded chunks before reading. */
public interface StructureView {

    boolean loaded(int x, int y, int z);

    Block block(int x, int y, int z);
}
