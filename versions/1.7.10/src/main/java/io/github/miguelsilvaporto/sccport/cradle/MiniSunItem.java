/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mini Sun item adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file gear/MiniSunItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Mini Sun item: place it on a block or right-click the air to throw it. Keeps 250k FE in NBT. */
public class MiniSunItem extends ItemBlock {

    public static final int COOLDOWN = 20;
    private static final Map<UUID, Long> READY = new HashMap<UUID, Long>();

    @SideOnly(Side.CLIENT)
    private IIcon itemIcon;

    public MiniSunItem(net.minecraft.block.Block block) {
        super(block);
        setMaxStackSize(1);
        setHasSubtypes(false);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return true;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1.0D - (double) StellarGear.energy(stack) / StellarGear.CAPACITY[0];
    }

    @Override
    public int getItemStackLimit(ItemStack stack) {
        return 1;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        int placedX = x + Facing.offsetsXForSide[side];
        int placedY = y + Facing.offsetsYForSide[side];
        int placedZ = z + Facing.offsetsZForSide[side];
        if (!super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ)) {
            return false;
        }
        if (!world.isRemote && world.blockExists(placedX, placedY, placedZ)) {
            TileEntity tile = world.getTileEntity(placedX, placedY, placedZ);
            if (tile instanceof TileEntityMiniSun) {
                TileEntityMiniSun sun = (TileEntityMiniSun) tile;
                sun.setEnergy(StellarGear.energy(stack));
                if (player != null) {
                    sun.setOwner(player.getUniqueID());
                }
            }
            ServerSounds.playAt(
                world,
                placedX + 0.5D,
                placedY + 0.5D,
                placedZ + 0.5D,
                SccSoundEvents.AMETHYST_RESONATE,
                1.0F,
                1.4F);
        }
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world == null || player == null || stack == null || stack.stackSize <= 0) {
            return stack;
        }
        if (world.isRemote) {
            player.swingItem();
            return stack;
        }
        if (cooling(player, world)) {
            return stack;
        }
        MiniSunEntity entity = new MiniSunEntity(world, player);
        entity.setItem(stack.copy());
        entity.getItem().stackSize = 1;
        entity.setOwner(player.getUniqueID(), player.getCommandSenderName());
        entity.setPositionAndRotationFromThrower();
        entity.shoot();
        if (!world.spawnEntityInWorld(entity)) {
            return stack;
        }
        ServerSounds
            .playAt(world, player.posX, player.boundingBox.minY, player.posZ, SccSoundEvents.VANILLA_BOW, 0.5F, 0.5F);
        cool(player, world);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            PlayerItems.changed(player);
        }
        return stack.stackSize <= 0 ? null : stack;
    }

    private static boolean cooling(EntityPlayer player, World world) {
        Long ready = READY.get(player.getUniqueID());
        if (ready == null) {
            return false;
        }
        long left = ready.longValue() - world.getTotalWorldTime();
        return left > 0L && left <= COOLDOWN;
    }

    private static void cool(EntityPlayer player, World world) {
        READY.put(player.getUniqueID(), Long.valueOf(world.getTotalWorldTime() + COOLDOWN));
    }

    public static void clearCooldowns() {
        READY.clear();
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        int energy = StellarGear.energy(stack);
        lines.add(
            (energy > 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.RED) + CradleText.trf(
                "scc.gear.tip.energy",
                "Energy: %s / %s FE",
                StellarGear.fe(energy),
                StellarGear.fe(StellarGear.CAPACITY[0])));
        lines.add(
            EnumChatFormatting.GRAY + CradleText
                .tr("scc.gadget.mini_sun.tip1", "Right-click a block: place it. Right-click into the air: throw it."));
        lines.add(
            EnumChatFormatting.GRAY + CradleText.tr(
                "scc.gadget.mini_sun.tip2",
                "Light 15 all around, no monster spawns within 16 blocks, plants below grow faster."));
        lines.add(
            EnumChatFormatting.GRAY + CradleText
                .tr("scc.gadget.mini_sun.tip3", "10 FE/t while lit (250k FE buffer). Recharges from an SCC network."));
        lines.add(
            EnumChatFormatting.GRAY + CradleText
                .tr("scc.gadget.mini_sun.tip4", "Right-click the sun: on/off. A redstone signal switches it off."));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        itemIcon = register.registerIcon(SccPort.MODID + ":mini_sun");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int damage) {
        return itemIcon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconIndex(ItemStack stack) {
        return itemIcon;
    }
}
