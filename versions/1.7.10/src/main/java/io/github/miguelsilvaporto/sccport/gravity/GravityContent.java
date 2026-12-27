/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Blocks and items of the package,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/Cosmos.java and gear/StarGadgets.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

public final class GravityContent {

    public static BlockGravityLift LIFT;
    public static Item GAUNTLET;
    public static Item LASSO;
    public static Item BUBBLE;
    public static Item GRENADE;
    public static Item LITTLE_STAR;

    private GravityContent() {}

    static void register(CreativeTabs tab) {
        LIFT = new BlockGravityLift();
        LIFT.setCreativeTab(tab);
        GameRegistry.registerBlock(LIFT, ItemGravityLift.class, "gravity_lift");
        GameRegistry.registerTileEntity(TileEntityGravityLift.class, GravityMod.MODID + ":gravity_lift");
        GAUNTLET = item(new GravityGauntletItem(), "gravity_gauntlet", tab);
        LASSO = item(new StarLassoItem(), "star_lasso", tab);
        BUBBLE = item(new StarBubbleItem(), "star_bubble", tab);
        GRENADE = item(new GravityGrenadeItem(), "gravity_grenade", tab);
        LITTLE_STAR = item(new LittleStarItem(), "little_star", tab);
    }

    private static Item item(Item item, String name, CreativeTabs tab) {
        item.setCreativeTab(tab);
        GameRegistry.registerItem(item, name);
        return item;
    }
}
