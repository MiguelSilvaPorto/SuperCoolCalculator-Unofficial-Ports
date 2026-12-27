package io.github.miguelsilvaporto.sccport.forge;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

/** Creative tab "Star Forge": star materials, the anvil, the forge parts and its upgrades. */
public class ForgeCreativeTab extends CreativeTabs {

    public ForgeCreativeTab() {
        super("scc_unofficial_forge");
    }

    @Override
    public Item getTabIconItem() {
        if (ForgeBlocks.STAR_FORGE != null) {
            return Item.getItemFromBlock(ForgeBlocks.STAR_FORGE);
        }
        if (ForgeBlocks.STAR_ANVIL != null) {
            return Item.getItemFromBlock(ForgeBlocks.STAR_ANVIL);
        }
        return ForgeMaterials.RED_DWARF_EMBER;
    }
}
