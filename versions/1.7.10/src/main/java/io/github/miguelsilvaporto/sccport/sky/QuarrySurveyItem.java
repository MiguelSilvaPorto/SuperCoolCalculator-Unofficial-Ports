package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Survey Tool of the Star Quarry. Linking it (shift right click on a quarry) stores the core,
 * facing, tier and area fields in the item's NBT; inserting the linked tool into a matching
 * quarry unlocks the 150 % survey side limit and reapplies its fields.
 */
public class QuarrySurveyItem extends Item {

    public static final String KEY = "SccSurvey";

    public static final class Survey {

        private final int dimension;
        private final int coreX;
        private final int coreY;
        private final int coreZ;
        private final int facing;
        private final int tier;
        private final int maxSide;
        private final int maxDepth;
        private final int[] fields;

        public Survey(int dimension, int coreX, int coreY, int coreZ, int facing, int tier, int maxSide, int maxDepth,
            int[] fields) {
            this.dimension = dimension;
            this.coreX = coreX;
            this.coreY = coreY;
            this.coreZ = coreZ;
            this.facing = facing;
            this.tier = tier;
            this.maxSide = Math.max(1, maxSide);
            this.maxDepth = Math.max(1, maxDepth);
            this.fields = fields == null || fields.length != 6 ? new int[] { 8, 8, 8, 1, -3, 0 } : fields.clone();
        }

        public int dimension() {
            return dimension;
        }

        public int coreX() {
            return coreX;
        }

        public int coreY() {
            return coreY;
        }

        public int coreZ() {
            return coreZ;
        }

        public int facing() {
            return facing;
        }

        public int tier() {
            return tier;
        }

        public int maxSide() {
            return maxSide;
        }

        public int maxDepth() {
            return maxDepth;
        }

        public int[] fields() {
            return fields.clone();
        }
    }

    public QuarrySurveyItem() {
        setUnlocalizedName("quarry_survey_tool");
        setTextureName(SccPort.MODID + ":quarry_survey_tool");
        setMaxStackSize(1);
    }

    public static Survey survey(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof QuarrySurveyItem)
            || stack.stackTagCompound == null
            || !stack.stackTagCompound.hasKey(KEY, 10)) {
            return null;
        }
        NBTTagCompound tag = stack.stackTagCompound.getCompoundTag(KEY);
        int[] fields = tag.getIntArray("f");
        if (fields.length != 6) {
            return null;
        }
        return new Survey(
            tag.hasKey("dim") ? tag.getInteger("dim") : 0,
            tag.getInteger("x"),
            tag.getInteger("y"),
            tag.getInteger("z"),
            tag.getInteger("facing"),
            tag.getInteger("tier"),
            tag.hasKey("side") ? tag.getInteger("side") : 32,
            tag.hasKey("depth") ? tag.getInteger("depth") : 64,
            fields);
    }

    public static void write(ItemStack stack, Survey survey) {
        if (stack == null) {
            return;
        }
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        if (survey == null) {
            stack.stackTagCompound.removeTag(KEY);
        } else {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("dim", survey.dimension());
            tag.setInteger("x", survey.coreX());
            tag.setInteger("y", survey.coreY());
            tag.setInteger("z", survey.coreZ());
            tag.setInteger("facing", survey.facing());
            tag.setInteger("tier", survey.tier());
            tag.setInteger("side", survey.maxSide());
            tag.setInteger("depth", survey.maxDepth());
            tag.setIntArray("f", survey.fields());
            stack.stackTagCompound.setTag(KEY, tag);
        }
        if (stack.stackTagCompound.hasNoTags()) {
            stack.stackTagCompound = null;
        }
    }

    public static void setFields(ItemStack stack, int[] fields) {
        Survey survey = survey(stack);
        if (survey == null || fields == null || fields.length != 6) {
            return;
        }
        write(
            stack,
            new Survey(
                survey.dimension(),
                survey.coreX(),
                survey.coreY(),
                survey.coreZ(),
                survey.facing(),
                survey.tier(),
                survey.maxSide(),
                survey.maxDepth(),
                fields));
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (world == null || player == null) {
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockStarQuarry)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!player.isSneaking()) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int facing = BlockStarQuarry.facingOf(meta);
        SccTier tier = ((BlockStarQuarry) world.getBlock(x, y, z)).tier();
        QuarrySurveyItem.Survey survey = new QuarrySurveyItem.Survey(
            world.provider == null ? 0 : world.provider.dimensionId,
            x,
            y,
            z,
            facing,
            tier.ordinal(),
            BlockStarQuarry.statsFor(tier).maxSide,
            BlockStarQuarry.statsFor(tier).maxDepth,
            new int[] { 8, 8, 8, 1, -3, 0 });
        if (world.getTileEntity(x, y, z) instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry tile = (TileEntityStarQuarry) world.getTileEntity(x, y, z);
            int[] fields = new int[6];
            for (int i = 0; i < 6; i++) {
                fields[i] = tile.core()
                    .field(i);
            }
            survey = new QuarrySurveyItem.Survey(
                world.provider == null ? 0 : world.provider.dimensionId,
                x,
                y,
                z,
                facing,
                tier.ordinal(),
                BlockStarQuarry.statsFor(tier).maxSide,
                BlockStarQuarry.statsFor(tier).maxDepth,
                fields);
            tile.core()
                .setOwner(player);
        }
        write(stack, survey);
        PlayerItems.changed(player);
        io.github.miguelsilvaporto.sccport.sound.ServerSounds.playAt(
            world,
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            io.github.miguelsilvaporto.sccport.sound.SoundCues.QUARRY_SURVEY_LINK);
        if (!world.isRemote) {
            player.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation(
                    "scc.msg.survey.linked",
                    tier.id(),
                    x,
                    y,
                    z,
                    survey.maxSide())
                        .setChatStyle(new net.minecraft.util.ChatStyle().setColor(EnumChatFormatting.AQUA)));
        }
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        Survey survey = survey(stack);
        if (survey == null) {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GRAY + SkyText
                    .tr("scc.tip.quarry_survey.unlinked", "Unlinked. Shift right-click a Star Quarry to link it."));
        } else {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.AQUA + SkyText.trf(
                    "scc.tip.quarry_survey.linked",
                    "Linked to %s %s %s %s",
                    survey.coreX(),
                    survey.coreY(),
                    survey.coreZ(),
                    SccTier.values()[Math.max(0, Math.min(SccTier.values().length - 1, survey.tier()))].id()));
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GRAY + SkyText.trf(
                    "scc.tip.quarry_survey.size",
                    "Allows up to %s blocks per side",
                    BlockStarQuarry.surveySide(survey.maxSide())));
        }
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.DARK_GRAY
                + SkyText.tr("scc.tip.quarry_survey.tip", "Put it in the survey slot of the quarry."));
    }
}
