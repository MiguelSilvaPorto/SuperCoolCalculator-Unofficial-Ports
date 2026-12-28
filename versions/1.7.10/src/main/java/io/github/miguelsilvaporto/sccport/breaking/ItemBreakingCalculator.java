/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item form of the Breaking Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/BreakingCalculatorBlock.java, client/SccTooltips.java and
 * client/screen/BreakingCalculatorScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;

/** Block item of the six Breaking Calculator tiers. */
public class ItemBreakingCalculator extends ItemBlock {

    public ItemBreakingCalculator(Block block) {
        super(block);
        setHasSubtypes(false);
    }

    public BreakingGrade grade() {
        return field_150939_a instanceof BlockBreakingCalculator ? ((BlockBreakingCalculator) field_150939_a).grade()
            : BreakingGrade.BASIC;
    }

    @Override
    public int getMetadata(int damage) {
        return 0;
    }

    /**
     * Player horizontal look, opposite (vanilla furnace placement): yaw 0 (looking south) -> north,
     * 90 (west) -> east, 180 (north) -> south, 270 (east) -> west.
     */
    public static int facingFromYaw(float yaw) {
        int index = net.minecraft.util.MathHelper.floor_double(yaw * 4.0F / 360.0F + 0.5D) & 3;
        switch (index) {
            case 1:
                return ForgeDirection.EAST.ordinal();
            case 2:
                return ForgeDirection.SOUTH.ordinal();
            case 3:
                return ForgeDirection.WEST.ordinal();
            default:
                return ForgeDirection.NORTH.ordinal();
        }
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        if (!SccSecurity.checkJoin(player, world, x, y, z)) {
            return false;
        }
        int facing = player == null ? ForgeDirection.NORTH.ordinal() : facingFromYaw(player.rotationYaw);
        return super.placeBlockAt(
            stack,
            player,
            world,
            x,
            y,
            z,
            side,
            hitX,
            hitY,
            hitZ,
            BlockBreakingCalculator.metadata(facing, false));
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        addLine(tooltip, BlockBreakingCalculator.tooltipKey());
        TooltipLines.add(tooltip, EnumChatFormatting.DARK_AQUA + breakingLine(grade()));
    }

    static String breakingLine(BreakingGrade grade) {
        if (grade == null) {
            grade = BreakingGrade.BASIC;
        }
        StringBuilder line = new StringBuilder();
        line.append(seconds(grade.configuredTicks()))
            .append(tr("scc.tip.per_check"));
        line.append("  -  ")
            .append(grade.configuredBlocks())
            .append(tr("scc.tip.blocks"));
        if (grade.bonusFortune() > 0) {
            line.append("  -  +")
                .append(grade.bonusFortune())
                .append(tr("scc.tip.fortune"));
        }
        line.append("  (")
            .append(BreakingOverdrive.shown(grade.blocksPerSecond()))
            .append(tr("scc.tip.per_second"))
            .append(")");
        if (BreakingOverdrive.available(grade) && BreakingChronon.obtainable()) {
            line.append("  -  ")
                .append(trFormatted("scc.tip.overdrive", BreakingOverdrive.shown(BreakingOverdrive.rate(grade, 4))));
        }
        return line.toString();
    }

    private static String seconds(int ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0D) + " s";
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String trFormatted(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    static void addLine(List<String> tooltip, String key) {
        String line = StatCollector.translateToLocal(key);
        if (line != null && !line.isEmpty() && !line.equals(key)) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + line);
        }
    }

    @Override
    public IIcon getIconFromDamage(int metadata) {
        Block block = Block.getBlockFromItem(this);
        if (block instanceof BlockBreakingCalculator) {
            return block.getIcon(ForgeDirection.NORTH.ordinal(), 0);
        }
        return super.getIconFromDamage(metadata);
    }

    /** Creates the item of a calculator carrying every filter and setting. */
    public static ItemStack stackFor(Item item, NBTTagCompound state) {
        ItemStack stack = new ItemStack(item, 1, 0);
        if (item == null) {
            return stack;
        }
        if (state != null && !state.hasNoTags()) {
            stack.setTagCompound((NBTTagCompound) state.copy());
        }
        return stack;
    }
}
