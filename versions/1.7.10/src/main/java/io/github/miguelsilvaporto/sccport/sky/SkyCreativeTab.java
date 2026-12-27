package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

/** Creative tab of the sky package. */
public final class SkyCreativeTab extends CreativeTabs {

    public SkyCreativeTab() {
        super("scc_sky");
    }

    @Override
    public Item getTabIconItem() {
        return Sky.STAR_CHART;
    }
}
