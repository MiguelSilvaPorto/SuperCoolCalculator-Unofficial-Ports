package foreign.test;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

/** Non-null foreign blocks for distributor tests that run without Minecraft's Bootstrap. */
public final class DistributorTestBlocks {

    public static final Block STONE = new TestBlock(Material.rock, "distributor_test_block");
    public static final Block AIR = new TestBlock(Material.air, "distributor_test_air");

    private DistributorTestBlocks() {}

    private static final class TestBlock extends Block {

        TestBlock(Material material, String name) {
            super(material);
            setBlockName(name);
        }
    }
}
