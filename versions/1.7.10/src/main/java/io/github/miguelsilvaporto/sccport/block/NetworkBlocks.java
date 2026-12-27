package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.block.Block;

/**
 * The one list of blocks that belong to a cable network. The server scans and the client draws
 * through {@link #isNetworkBlock(Block)}, so a new kind of network block only has to be added
 * here and both sides follow the same rule.
 */
public final class NetworkBlocks {

    private NetworkBlocks() {}

    public static boolean isNetworkBlock(Block block) {
        return block instanceof BlockCable || block instanceof BlockStorageConnector;
    }
}
