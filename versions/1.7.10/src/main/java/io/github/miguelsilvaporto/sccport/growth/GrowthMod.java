/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.Tags;
import io.github.miguelsilvaporto.sccport.breaking.BreakingBlocks;
import io.github.miguelsilvaporto.sccport.forge.ForgeCrafting;
import io.github.miguelsilvaporto.sccport.forge.ForgeIngredient;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

@Mod(
    modid = GrowthMod.MODID,
    version = Tags.VERSION,
    name = "SCC - Super Cool Calculator (Unofficial Port)",
    dependencies = "after:scc_unofficial;after:scc_breaking")
public final class GrowthMod implements IGuiHandler {

    public static final String MODID = "scc_growth";

    @Mod.Instance(MODID)
    public static GrowthMod instance;

    @SidedProxy(
        clientSide = "io.github.miguelsilvaporto.sccport.growth.client.GrowthClientProxy",
        serverSide = "io.github.miguelsilvaporto.sccport.growth.GrowthProxy")
    public static GrowthProxy proxy;

    private File configDirectory;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDirectory = event.getModConfigurationDirectory();
        for (SccTier tier : SccTier.values()) {
            BlockGrowthCalculator block = new BlockGrowthCalculator(tier);
            block.setCreativeTab(SccPort.tabStorage != null ? SccPort.tabStorage : CreativeTabs.tabMisc);
            block.setHarvestLevel("pickaxe", 1);
            GameRegistry.registerBlock(block, ItemGrowthCalculator.class, BlockGrowthCalculator.blockName(tier));
        }
        GameRegistry.registerTileEntity(TileEntityGrowthCalculator.class, MODID + ":growth_calculator");
        NetworkRegistry.INSTANCE.registerGuiHandler(instance, this);
        proxy.start();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Configuration config = new Configuration(new File(configDirectory, MODID + ".cfg"));
        config.load();
        config.setCategoryComment(SccRecipes.CATEGORY, "Every crafting table recipe of this mod can be switched off.");
        ForgeCrafting.register(
            config,
            recipes(
                Item.getItemFromBlock(BlockGrowthCalculator.forTier(SccTier.BASIC)),
                BreakingBlocks.item(SccTier.BASIC)));
        if (config.hasChanged()) {
            config.save();
        }
    }

    public static List<ForgeCrafting.Definition> recipes(Item growth, Item breaking) {
        Map<Character, ForgeIngredient> key = new LinkedHashMap<Character, ForgeIngredient>();
        key.put('G', ForgeIngredient.vanillaBlock("minecraft:glass", Blocks.glass));
        key.put('D', ForgeIngredient.vanillaBlock("minecraft:dirt", Blocks.dirt));
        key.put('B', ForgeIngredient.item("scc:breaking_calculator", breaking));
        key.put('I', ForgeIngredient.vanilla("minecraft:iron_ingot", Items.iron_ingot));
        key.put('W', ForgeIngredient.vanilla("minecraft:water_bucket", Items.water_bucket));
        return Collections.singletonList(
            ForgeCrafting
                .shaped("growth_calculator", new ItemStack(growth, 1), Arrays.asList("GGG", "DBD", "IWI"), key));
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        GrowthSamples.clear();
        GrowthSimulator.clear();
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity tile = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
        if (!(tile instanceof TileEntityGrowthCalculator) || player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 64.0D
            || !SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return null;
        }
        return new GrowthMenu(player, (TileEntityGrowthCalculator) tile);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityGrowthCalculator ? proxy.window(player, (TileEntityGrowthCalculator) tile)
            : null;
    }
}
