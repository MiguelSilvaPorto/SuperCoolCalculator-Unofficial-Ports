package io.github.miguelsilvaporto.sccport.gear;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemTool;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Stellar Drill adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StellarDrillItem.java. It is a pickaxe, axe and shovel with Forge tool classes
 * and harvest level 4 (netherite); it uses FE instead of durability and can never break.
 */
public class StellarDrillItem extends ItemTool implements StellarGearItem {

    public static final Set<String> TOOL_CLASSES;
    static {
        Set<String> classes = new HashSet<String>();
        classes.add("pickaxe");
        classes.add("axe");
        classes.add("shovel");
        TOOL_CLASSES = Collections.unmodifiableSet(classes);
    }

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;
    @SideOnly(Side.CLIENT)
    private IIcon[] designIcons;

    public StellarDrillItem() {
        super(2.0F, Item.ToolMaterial.EMERALD, Collections.<Block>emptySet());
        setMaxDamage(0);
        setMaxStackSize(1);
        setHasSubtypes(true);
        setUnlocalizedName("stellar_drill");
    }

    @Override
    public GearEffect.Kind kind() {
        return GearEffect.Kind.DRILL;
    }

    @Override
    public Set<String> getToolClasses(ItemStack stack) {
        return TOOL_CLASSES;
    }

    @Override
    public int getHarvestLevel(ItemStack stack, String toolClass) {
        if (stack != null && StellarGear.hasOmni(stack)) {
            return 1000;
        }
        if (toolClass != null && TOOL_CLASSES.contains(toolClass)) {
            return StellarGear.NETHERITE_HARVEST_LEVEL;
        }
        return super.getHarvestLevel(stack, toolClass);
    }

    @Override
    public boolean canHarvestBlock(Block block, ItemStack stack) {
        if (block == null || stack == null) {
            return false;
        }
        if (StellarGear.hasOmni(stack)) {
            return true;
        }
        String tool = block.getHarvestTool(0);
        if (tool != null) {
            return TOOL_CLASSES.contains(tool);
        }
        return true;
    }

    @Override
    public float func_150893_a(ItemStack stack, Block block) {
        return getDigSpeed(stack, block, 0);
    }

    @Override
    public float getDigSpeed(ItemStack stack, Block block, int metadata) {
        if (stack == null || block == null) {
            return 1.0F;
        }
        boolean effective = net.minecraftforge.common.ForgeHooks.isToolEffective(stack, block, metadata);
        if (!effective && StellarGear.hasOmni(stack)) {
            effective = block.getHarvestTool(metadata) != null;
        }
        if (!effective) {
            return super.getDigSpeed(stack, block, metadata);
        }
        float speed = StellarGear.DRILL_SPEED[StellarGear.tier(stack)];
        return StellarGear.energy(stack) > 0 ? speed : speed * 0.2F;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player != null && GearScreens.opensSettings(player.isSneaking()) && world != null && world.isRemote) {
            GearScreens.openTool(GearScreens.MAIN_HAND);
        }
        return stack;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null || world == null || player.isSneaking()) {
            return false;
        }
        return GearLink.tryLink(stack, world, x, y, z, player);
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z,
        EntityLivingBase entity) {
        if (!world.isRemote && block != null && block.getBlockHardness(world, x, y, z) != 0.0F) {
            int cost = (GearEvents.inVein() ? StellarGear.FE_VEIN : StellarGear.FE_BLOCK)
                + 10 * GearModules.level(stack, StellarModule.EFFICIENCY);
            EntityPlayer player = entity instanceof EntityPlayer ? (EntityPlayer) entity : null;
            if (!StellarGear.use(stack, cost, player)) {
                StellarGear.setEnergy(stack, 0);
            }
        }
        return true;
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        return true;
    }

    @Override
    public int getItemEnchantability() {
        return 15;
    }

    @Override
    public int getItemEnchantability(ItemStack stack) {
        return 15;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        int capacity = StellarGear.capacity(stack);
        if (capacity <= 0) {
            return 0.0D;
        }
        return 1.0D - (double) StellarGear.energy(stack) / (double) capacity;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return 0;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        StellarGear.tooltip(stack, GearEffect.Kind.DRILL, tooltip);
    }

    @Override
    public void getSubItems(Item item, net.minecraft.creativetab.CreativeTabs tab, List list) {
        StellarGear.addTieredCreativeStacks(item, list);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        icons = GearIcons.register(register, "stellar_drill");
        designIcons = GearIcons.registerDesign(register, "stellar_drill");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int metadata) {
        return icons == null ? null : icons[Math.max(0, Math.min(StellarGear.MAX_TIER, metadata))];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass) {
        return GearIcons.pick(icons, designIcons, stack);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconIndex(ItemStack stack) {
        return GearIcons.pick(icons, designIcons, stack);
    }
}
