package foreign.test;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

/** A block from another mod; the SCC wrench must never touch it. */
public class WrenchForeignBlock extends Block {

    public WrenchForeignBlock() {
        super(Material.rock);
        setBlockName("foreign_wrench_test_block");
        setHardness(1.0F);
    }
}
