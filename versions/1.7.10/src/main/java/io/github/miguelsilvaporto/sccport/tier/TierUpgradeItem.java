package io.github.miguelsilvaporto.sccport.tier;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/**
 * One tier upgrade stone (step or Basic-to-higher shortcut). Adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), {@code de/scc/calculator/network/TierUpgradeItem.java}.
 *
 * The item only requests an upgrade; {@link TierUpgrades} checks the block and preserves the
 * tile entity data.
 */
public class TierUpgradeItem extends Item {

    private final SccTier from;
    private final SccTier to;
    private final String id;

    public TierUpgradeItem(SccTier from, SccTier to) {
        if (from == null || to == null || to.ordinal() <= from.ordinal()) {
            throw new IllegalArgumentException("invalid tier upgrade " + from + " -> " + to);
        }
        this.from = from;
        this.to = to;
        this.id = "upgrade_" + from.id() + "_to_" + to.id();
        setUnlocalizedName(id);
        setTextureName(SccPort.MODID + ":" + id);
        setMaxStackSize(16);
    }

    public SccTier from() {
        return from;
    }

    public SccTier to() {
        return to;
    }

    public String id() {
        return id;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        return TierUpgrades.useOn(this, stack, player, world, x, y, z);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.GRAY + StatCollector
                .translateToLocalFormatted("scc.tip.upgrade", TierUpgrades.tierName(from), TierUpgrades.tierName(to)));
        TooltipLines
            .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.upgrade.keeps"));
    }
}
