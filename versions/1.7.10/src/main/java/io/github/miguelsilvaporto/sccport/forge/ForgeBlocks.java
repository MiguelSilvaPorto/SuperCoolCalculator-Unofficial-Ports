package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.block.Block;

import cpw.mods.fml.common.registry.GameRegistry;

/** Registration of the Star Anvil and Star Forge blocks. */
public final class ForgeBlocks {

    public static Block STAR_ANVIL;
    public static Block STAR_FORGE;
    public static Block STAR_FORGE_FRAME;
    public static Block FOCUS_PYLON;

    private ForgeBlocks() {}

    public static void init() {
        STAR_FORGE = new BlockStarForge();
        STAR_FORGE_FRAME = new BlockStarForgeFrame();
        FOCUS_PYLON = new BlockFocusPylon();
        STAR_ANVIL = new BlockStarAnvil();
        STAR_FORGE.setCreativeTab(Forge.TAB);
        STAR_FORGE_FRAME.setCreativeTab(Forge.TAB);
        FOCUS_PYLON.setCreativeTab(Forge.TAB);
        STAR_ANVIL.setCreativeTab(Forge.TAB);
        GameRegistry.registerBlock(STAR_FORGE, ItemForgeBlock.class, "star_forge");
        GameRegistry.registerBlock(STAR_FORGE_FRAME, ItemForgeBlock.class, "star_forge_frame");
        GameRegistry.registerBlock(FOCUS_PYLON, ItemForgeBlock.class, "focus_pylon");
        GameRegistry.registerBlock(STAR_ANVIL, ItemForgeBlock.class, "star_anvil");
    }
}
