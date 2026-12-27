package io.github.miguelsilvaporto.sccport.tier;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/**
 * Range Upgrade, Infinite Range Upgrade and Dimensional Upgrade. In Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX) these are plain items consumed by the Network Antenna and Wireless Transmitter
 * block code ({@code NetworkAntennaBlock.useItemOn}, {@code WirelessTransmitterBlock.useItemOn})
 * and inserted in the Stellar Distributor's range module slot
 * ({@code StellarDistributorBlockEntity.moduleCandidates}). The block side does not exist in the
 * port yet, so this class registers the items and carries their texts and constants.
 */
public class NetworkUpgradeItem extends Item {

    public enum Kind {

        RANGE("range_upgrade", 64, 32, 4),
        INFINITE("infinite_range_upgrade", 1, -1, 40),
        DIMENSIONAL("dimensional_upgrade", 1, -2, 96);

        private final String id;
        private final int maxStackSize;
        private final int reachSpecial;
        private final int powerFePerTick;

        Kind(String id, int maxStackSize, int reachSpecial, int powerFePerTick) {
            this.id = id;
            this.maxStackSize = maxStackSize;
            this.reachSpecial = reachSpecial;
            this.powerFePerTick = powerFePerTick;
        }

        public String id() {
            return id;
        }

        public int maxStackSize() {
            return maxStackSize;
        }

        /** -1 means unlimited in this dimension, -2 means every dimension. */
        public int reachSpecial() {
            return reachSpecial;
        }

        public int powerFePerTick() {
            return powerFePerTick;
        }
    }

    /** Antenna/Transmitter: base 32 blocks, +32 per Range Upgrade, at most 8. */
    public static final int BASE_ANTENNA_RANGE = 32;
    public static final int RANGE_PER_UPGRADE = 32;
    public static final int MAX_RANGE_UPGRADES = 8;
    /** Stellar Distributor: 16 blocks without an upgrade, then 32 per Range Upgrade (max 8). */
    public static final int BASE_DISTRIBUTOR_RANGE = 16;
    public static final int MAX_DISTRIBUTOR_RANGE = 256;

    private final Kind kind;

    public NetworkUpgradeItem(Kind kind) {
        if (kind == null) {
            throw new IllegalArgumentException("kind");
        }
        this.kind = kind;
        setUnlocalizedName(kind.id());
        setTextureName(SccPort.MODID + ":" + kind.id());
        setMaxStackSize(kind.maxStackSize());
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        TooltipLines.add(tooltip, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip." + kind.id()));
        TooltipLines
            .add(tooltip, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.tip.range.distributor"));
    }

    public static int antennaRange(int rangeUpgrades) {
        return BASE_ANTENNA_RANGE + clampUpgrades(rangeUpgrades) * RANGE_PER_UPGRADE;
    }

    public static int distributorRange(int rangeUpgrades) {
        int count = clampUpgrades(rangeUpgrades);
        return count == 0 ? BASE_DISTRIBUTOR_RANGE : count * RANGE_PER_UPGRADE;
    }

    public static int clampUpgrades(int count) {
        return Math.max(0, Math.min(MAX_RANGE_UPGRADES, count));
    }
}
