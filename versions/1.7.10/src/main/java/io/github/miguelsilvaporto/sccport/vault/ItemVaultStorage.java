package io.github.miguelsilvaporto.sccport.vault;

import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * Item of a vault storage block. Placement restores the contents saved by
 * {@code BlockVaultStorage.getDrops()}; tooltips show capacity and contents like Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code client/SccTooltips.java}.
 */
public class ItemVaultStorage extends ItemBlock {

    public ItemVaultStorage(Block block) {
        super(block);
        setMaxDamage(0);
        setMaxStackSize(1);
        setHasSubtypes(false);
    }

    @Override
    public int getMetadata(int damage) {
        return 0;
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (!super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, 0)) {
            return false;
        }
        if (world == null || world.isRemote) {
            return true;
        }
        Block placed = world.getBlock(x, y, z);
        if (!(placed instanceof BlockVaultStorage)) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityVaultStorage)) {
            return true;
        }
        VaultStorage.applyItemStore(stack, (TileEntityVaultStorage) tile);
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        if (!(field_150939_a instanceof BlockVaultStorage)) {
            return;
        }
        BlockVaultStorage block = (BlockVaultStorage) field_150939_a;
        StorageTier tier = block.storageTier();
        String size = null;
        switch (block.vaultKind()) {
            case ITEM:
                if (tier.items() >= 0L) {
                    size = StatCollector.translateToLocalFormatted(
                        "scc.gui.connector.fill.items",
                        String.format(Locale.ROOT, "%,d", Long.valueOf(tier.items())));
                }
                break;
            case FLUID:
                if (tier.tanks() >= 0 || tier.perTank() >= 0) {
                    String tanks = tier.tanks() < 0 ? "\u221e" : String.valueOf(tier.tanks());
                    String each = tier.perTank() < 0 ? "\u221e" : mB(tier.perTank());
                    size = tanks + " x " + each;
                }
                break;
            default:
                if (tier.energy() >= 0L) {
                    size = StatCollector.translateToLocalFormatted(
                        "scc.gui.connector.fill.fe",
                        String.format(Locale.ROOT, "%,d", Long.valueOf(tier.energy())));
                }
                break;
        }
        if (size == null) {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocal("scc.tip.storage.endless"));
        } else {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocalFormatted("scc.tip.storage.size", size));
        }
        long stored = VaultStorage.storedInItem(stack);
        if (stored > 0L) {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GRAY + StatCollector
                    .translateToLocalFormatted("scc.tip.storage.filled", unit(block.vaultKind(), stored)));
        }
    }

    private static String mB(long amount) {
        return amount % 1000L == 0L ? String.format(Locale.ROOT, "%,d B", Long.valueOf(amount / 1000L))
            : StatCollector.translateToLocalFormatted(
                "scc.gui.connector.fill.mb",
                String.format(Locale.ROOT, "%,d", Long.valueOf(amount)));
    }

    private static String unit(VaultKind kind, long amount) {
        String formatted = String.format(Locale.ROOT, "%,d", Long.valueOf(amount));
        switch (kind) {
            case ITEM:
                return StatCollector.translateToLocalFormatted("scc.gui.connector.fill.items", formatted);
            case FLUID:
                return StatCollector.translateToLocalFormatted("scc.gui.connector.fill.mb", formatted);
            default:
                return StatCollector.translateToLocalFormatted("scc.gui.connector.fill.fe", formatted);
        }
    }
}
