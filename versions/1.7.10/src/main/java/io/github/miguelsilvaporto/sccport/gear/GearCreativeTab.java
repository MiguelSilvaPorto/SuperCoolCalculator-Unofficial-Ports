package io.github.miguelsilvaporto.sccport.gear;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

/** Creative tab "Stellar Gear": empty and full stacks of every tier plus all modules. */
public class GearCreativeTab extends CreativeTabs {

    public GearCreativeTab() {
        super("scc_unofficial_gear");
    }

    @Override
    public Item getTabIconItem() {
        return Gear.DRILL;
    }
}
