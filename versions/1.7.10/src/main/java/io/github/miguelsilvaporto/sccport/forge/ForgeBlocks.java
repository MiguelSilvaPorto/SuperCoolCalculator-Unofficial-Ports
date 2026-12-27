package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.block.Block;

import cpw.mods.fml.common.registry.GameRegistry;

/** Registration of the Star Anvil and Star Forge blocks. */
public final class ForgeBlocks {

    public static Block STAR_ANVIL;

    private ForgeBlocks() {}

    public static void init() {
        STAR_ANVIL = new BlockStarAnvil();
        GameRegistry.registerBlock(STAR_ANVIL, ItemForgeBlock.class, "star_anvil");
    }
}
