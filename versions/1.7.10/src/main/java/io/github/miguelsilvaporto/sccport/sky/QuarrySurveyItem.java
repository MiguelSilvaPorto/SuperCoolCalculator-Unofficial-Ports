/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Survey Tool of the Star Quarry adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/QuarrySurveyItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/**
 * Survey Tool of the Star Quarry: links to a quarry, sets the area fields in a window, marks
 * corner A and B in the world and stores everything in the item's NBT.
 */
public class QuarrySurveyItem extends Item {

    public static final String KEY = "SccSurvey";

    /** Plain integer position used by the survey (1.7.10 has no BlockPos). */
    public static final class Pos {

        private final int x;
        private final int y;
        private final int z;

        public Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Pos)) {
                return false;
            }
            Pos other = (Pos) obj;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            return (x * 31 + y) * 31 + z;
        }
    }

    public static final class Survey {

        private final int dimension;
        private final int coreX;
        private final int coreY;
        private final int coreZ;
        private final int facing;
        private final int tier;
        private final int maxSide;
        private final int maxDepth;
        private final int maxSize;
        private final int minY;
        private final int maxY;
        private final int[] fields;
        private final Pos a;
        private final Pos b;
        private final boolean custom;

        public Survey(int dimension, int coreX, int coreY, int coreZ, int facing, int tier, int maxSide, int maxDepth,
            int[] fields) {
            this(
                dimension,
                coreX,
                coreY,
                coreZ,
                facing,
                tier,
                maxSide,
                maxDepth,
                QuarryEngine.surveySide(Math.max(1, maxSide)),
                0,
                255,
                fields,
                null,
                null,
                false);
        }

        public Survey(int dimension, int coreX, int coreY, int coreZ, int facing, int tier, int maxSide, int maxDepth,
            int maxSize, int minY, int maxY, int[] fields, Pos a, Pos b, boolean custom) {
            this.dimension = dimension;
            this.coreX = coreX;
            this.coreY = coreY;
            this.coreZ = coreZ;
            this.facing = facing & 3;
            this.tier = Math.max(0, Math.min(SccTier.values().length - 1, tier));
            this.maxSide = Math.max(1, maxSide);
            this.maxDepth = Math.max(1, maxDepth);
            this.maxSize = Math.max(1, maxSize);
            this.minY = Math.min(minY, maxY);
            this.maxY = maxY;
            this.fields = fields == null || fields.length != 6 ? new int[] { 8, 8, 8, 1, -3, 0 } : fields.clone();
            this.a = a;
            this.b = b;
            this.custom = custom;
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

        public int maxSize() {
            return maxSize;
        }

        public int minY() {
            return minY;
        }

        public int maxY() {
            return maxY;
        }

        public int[] fields() {
            return fields.clone();
        }

        public Pos a() {
            return a;
        }

        public Pos b() {
            return b;
        }

        public boolean custom() {
            return custom;
        }

        public SccTier sccTier() {
            SccTier[] values = SccTier.values();
            return values[Math.max(0, Math.min(values.length - 1, tier))];
        }

        /** Direction of the area behind the core (the block's facing points at the player). */
        public int back() {
            return (facing + 2) & 3;
        }

        /** Direction to the right when looking at the front of the core. */
        public int right() {
            return (back() + 1) & 3;
        }

        private static int dirX(int face) {
            switch (face & 3) {
                case 1:
                    return 1;
                case 3:
                    return -1;
                default:
                    return 0;
            }
        }

        private static int dirZ(int face) {
            switch (face & 3) {
                case 0:
                    return -1;
                case 2:
                    return 1;
                default:
                    return 0;
            }
        }

        public int along(Pos pos) {
            int back = back();
            return (pos.x() - coreX) * dirX(back) + (pos.z() - coreZ) * dirZ(back);
        }

        public int across(Pos pos) {
            int right = right();
            return (pos.x() - coreX) * dirX(right) + (pos.z() - coreZ) * dirZ(right);
        }

        public int maxHeight() {
            return Math.max(0, maxY - coreY);
        }

        public int reachMin() {
            return -maxSide;
        }

        public int reachMax() {
            return maxSide + maxSize - 1;
        }

        public int lowestTop() {
            return Math.max(minY, coreY - maxDepth);
        }

        public boolean reaches(Pos pos) {
            if (pos == null) {
                return false;
            }
            int along = along(pos);
            int across = across(pos);
            return along >= reachMin() && along <= reachMax()
                && across >= reachMin()
                && across <= reachMax()
                && pos.y() >= lowestTop()
                && pos.y() <= maxY;
        }

        public boolean reaches(int x, int y, int z) {
            return reaches(new Pos(x, y, z));
        }

        public boolean fitsB(Pos first, Pos second) {
            return reaches(second) && Math.abs(along(second) - along(first)) < maxSize
                && Math.abs(across(second) - across(first)) < maxSize;
        }

        public int clamp(int field, int value, int[] source) {
            int length = source != null && source.length == 6 ? source[1] : fields[1];
            int width = source != null && source.length == 6 ? source[0] : fields[0];
            return QuarryEngine.clampField(field, value, maxSide, maxSize, maxDepth, maxHeight(), length, width);
        }

        public int[] clampAll(int[] values) {
            int[] out = values == null || values.length != 6 ? fields.clone() : values.clone();
            int[] order = new int[] { QuarryEngine.F_WIDTH, QuarryEngine.F_LENGTH, QuarryEngine.F_DEPTH,
                QuarryEngine.F_HEIGHT, QuarryEngine.F_AHEAD, QuarryEngine.F_SIDE };
            for (int field : order) {
                int length = QuarryEngine.clampField(
                    QuarryEngine.F_LENGTH,
                    out[QuarryEngine.F_LENGTH],
                    maxSide,
                    maxSize,
                    maxDepth,
                    maxHeight(),
                    1,
                    1);
                int width = QuarryEngine.clampField(
                    QuarryEngine.F_WIDTH,
                    out[QuarryEngine.F_WIDTH],
                    maxSide,
                    maxSize,
                    maxDepth,
                    maxHeight(),
                    1,
                    1);
                out[field] = QuarryEngine
                    .clampField(field, out[field], maxSide, maxSize, maxDepth, maxHeight(), length, width);
            }
            return out;
        }

        public QuarryEngine.Area area() {
            return QuarryEngine.areaOf(coreX, coreY, coreZ, facing, clampAll(fields), minY, maxY, 1);
        }

        public AxisAlignedBB box(int along1, int along2, int across1, int across2, int y1, int y2) {
            int back = back();
            int right = right();
            int bx = dirX(back);
            int bz = dirZ(back);
            int rx = dirX(right);
            int rz = dirZ(right);
            int x1 = coreX + along1 * bx + across1 * rx;
            int z1 = coreZ + along1 * bz + across1 * rz;
            int x2 = coreX + along2 * bx + across2 * rx;
            int z2 = coreZ + along2 * bz + across2 * rz;
            return AxisAlignedBB.getBoundingBox(
                Math.min(x1, x2),
                Math.min(y1, y2),
                Math.min(z1, z2),
                Math.max(x1, x2) + 1,
                Math.max(y1, y2) + 1,
                Math.max(z1, z2) + 1);
        }

        public AxisAlignedBB reachBox(int top) {
            return box(reachMin(), reachMax(), reachMin(), reachMax(), lowestTop(), Math.min(maxY, top));
        }

        public AxisAlignedBB boxForB(Pos first, int top) {
            int along = along(first);
            int across = across(first);
            return box(
                Math.max(reachMin(), along - maxSize + 1),
                Math.min(reachMax(), along + maxSize - 1),
                Math.max(reachMin(), across - maxSize + 1),
                Math.min(reachMax(), across + maxSize - 1),
                lowestTop(),
                Math.min(maxY, top));
        }

        public AxisAlignedBB areaBox() {
            QuarryEngine.Area area = area();
            return AxisAlignedBB.getBoundingBox(
                area.minX(),
                area.minY(),
                area.minZ(),
                area.maxX() + 1,
                area.maxY() + 1,
                area.maxZ() + 1);
        }

        public int[] fieldsFor(Pos first, Pos second) {
            int[] out = new int[6];
            int alongA = along(first);
            int alongB = along(second);
            int acrossA = across(first);
            int acrossB = across(second);
            out[3] = Math.min(alongA, alongB);
            out[1] = Math.abs(alongA - alongB) + 1;
            out[4] = Math.min(acrossA, acrossB);
            out[0] = Math.abs(acrossA - acrossB) + 1;
            out[5] = Math.max(first.y(), second.y()) - coreY;
            out[2] = maxDepth;
            return clampAll(out);
        }

        public Survey withFields(int[] nextFields) {
            return new Survey(
                dimension,
                coreX,
                coreY,
                coreZ,
                facing,
                tier,
                maxSide,
                maxDepth,
                maxSize,
                minY,
                maxY,
                nextFields,
                a,
                b,
                custom);
        }

        public Survey withPoints(Pos nextA, Pos nextB, int[] nextFields, boolean nextCustom) {
            return new Survey(
                dimension,
                coreX,
                coreY,
                coreZ,
                facing,
                tier,
                maxSide,
                maxDepth,
                maxSize,
                minY,
                maxY,
                nextFields,
                nextA,
                nextB,
                nextCustom);
        }
    }

    private static Pos readPos(NBTTagCompound tag, String key) {
        if (!tag.hasKey(key, 4)) {
            return null;
        }
        long packed = tag.getLong(key);
        return new Pos(WirelessLink.unpackX(packed), WirelessLink.unpackY(packed), WirelessLink.unpackZ(packed));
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
        int maxSide = tag.hasKey("side") ? tag.getInteger("side") : 32;
        int maxDepth = tag.hasKey("depth") ? tag.getInteger("depth") : 64;
        int maxSize = tag.hasKey("size") ? tag.getInteger("size") : QuarryEngine.surveySide(Math.max(1, maxSide));
        int minY = tag.hasKey("minY") ? tag.getInteger("minY") : 0;
        int maxY = tag.hasKey("maxY") ? tag.getInteger("maxY") : 255;
        return new Survey(
            tag.hasKey("dim") ? tag.getInteger("dim") : 0,
            tag.getInteger("x"),
            tag.getInteger("y"),
            tag.getInteger("z"),
            tag.getInteger("facing"),
            tag.getInteger("tier"),
            maxSide,
            maxDepth,
            maxSize,
            minY,
            maxY,
            fields,
            readPos(tag, "a"),
            readPos(tag, "b"),
            tag.getBoolean("custom"));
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
            tag.setInteger("size", survey.maxSize());
            tag.setInteger("minY", survey.minY());
            tag.setInteger("maxY", survey.maxY());
            tag.setIntArray("f", survey.fields());
            if (survey.a() != null) {
                tag.setLong(
                    "a",
                    WirelessLink.packPosition(
                        survey.a()
                            .x(),
                        survey.a()
                            .y(),
                        survey.a()
                            .z()));
            }
            if (survey.b() != null) {
                tag.setLong(
                    "b",
                    WirelessLink.packPosition(
                        survey.b()
                            .x(),
                        survey.b()
                            .y(),
                        survey.b()
                            .z()));
            }
            if (survey.custom()) {
                tag.setBoolean("custom", true);
            }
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
        write(stack, survey.withPoints(null, null, survey.clampAll(fields), true));
    }

    /** Links the tool to a Star Quarry block, storing its tier, size and current fields. */
    public static Survey link(ItemStack stack, World world, int x, int y, int z, EntityPlayer player) {
        if (stack == null || world == null) {
            return null;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockStarQuarry)) {
            return null;
        }
        SccTier tier = ((BlockStarQuarry) block).tier();
        QuarryEngine.Stats stats = QuarryEngine.statsFor(tier);
        int facing = BlockStarQuarry.facingOf(world.getBlockMetadata(x, y, z));
        int[] fields = new int[] { 8, 8, 8, 1, -3, 0 };
        if (world.getTileEntity(x, y, z) instanceof TileEntityStarQuarry) {
            TileEntityStarQuarry tile = (TileEntityStarQuarry) world.getTileEntity(x, y, z);
            for (int i = 0; i < 6; i++) {
                fields[i] = tile.core()
                    .effective(i);
            }
            if (player != null) {
                tile.core()
                    .setOwner(player);
            }
        }
        Survey survey = new Survey(
            world.provider == null ? 0 : world.provider.dimensionId,
            x,
            y,
            z,
            facing,
            tier.ordinal(),
            stats.maxSide,
            stats.maxDepth,
            QuarryEngine.surveySide(stats.maxSide),
            0,
            Math.max(0, world.getHeight() - 1),
            fields,
            null,
            null,
            false);
        write(stack, survey);
        return survey;
    }

    private static void say(EntityPlayer player, String key, Object... args) {
        if (player == null) {
            return;
        }
        ChatComponentTranslation component = new ChatComponentTranslation(key, args);
        ChatStyle style = new ChatStyle();
        style.setColor(EnumChatFormatting.AQUA);
        component.setChatStyle(style);
        player.addChatMessage(component);
    }

    private static void fail(EntityPlayer player, String key, Object... args) {
        if (player == null) {
            return;
        }
        ChatComponentTranslation component = new ChatComponentTranslation(key, args);
        ChatStyle style = new ChatStyle();
        style.setColor(EnumChatFormatting.RED);
        component.setChatStyle(style);
        player.addChatMessage(component);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack == null || player == null || world == null) {
            return false;
        }
        if (!player.isSneaking()) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (world.getBlock(x, y, z) instanceof BlockStarQuarry) {
            Survey survey = link(stack, world, x, y, z, player);
            if (survey == null) {
                return false;
            }
            PlayerItems.changed(player);
            ServerSounds.playAt(
                world,
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                SoundCues.QUARRY_SURVEY_LINK.withVolume(0.9F)
                    .withPitch(1.4F));
            say(
                player,
                "scc.msg.survey.linked",
                new ChatComponentTranslation(
                    "scc.tier." + survey.sccTier()
                        .id()),
                ChatNumbers.number(x),
                ChatNumbers.number(y),
                ChatNumbers.number(z),
                ChatNumbers.number(survey.maxSize()),
                ChatNumbers.number(survey.maxSize()));
            return true;
        }
        Survey survey = survey(stack);
        if (survey == null) {
            fail(player, "scc.msg.survey.unlinked");
            return false;
        }
        if (world.provider != null && survey.dimension() != world.provider.dimensionId) {
            fail(player, "scc.msg.survey.dimension");
            return false;
        }
        Pos clicked = new Pos(x, y, z);
        boolean waitingB = survey.a() != null && survey.b() == null;
        if (!waitingB) {
            if (!survey.reaches(clicked)) {
                fail(
                    player,
                    "scc.msg.survey.reach",
                    new ChatComponentTranslation(
                        "scc.tier." + survey.sccTier()
                            .id()));
                return false;
            }
            write(stack, survey.withPoints(clicked, null, survey.fields(), survey.custom()));
            PlayerItems.changed(player);
            say(
                player,
                "scc.msg.survey.a",
                ChatNumbers.number(x),
                ChatNumbers.number(y),
                ChatNumbers.number(z),
                ChatNumbers.number(survey.maxSize()),
                ChatNumbers.number(survey.maxSize()));
            ServerSounds.playAt(
                world,
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                SoundCues.ANVIL_RESONANCE_AMETHYST.withVolume(0.8F)
                    .withPitch(1.2F));
            return true;
        }
        if (!survey.reaches(clicked)) {
            fail(
                player,
                "scc.msg.survey.reach",
                new ChatComponentTranslation(
                    "scc.tier." + survey.sccTier()
                        .id()));
            return false;
        }
        if (!survey.fitsB(survey.a(), clicked)) {
            fail(
                player,
                "scc.msg.survey.toofar",
                ChatNumbers.number(survey.maxSize()),
                ChatNumbers.number(survey.maxSize()));
            return false;
        }
        int[] fields = survey.fieldsFor(survey.a(), clicked);
        write(stack, survey.withPoints(survey.a(), clicked, fields, true));
        PlayerItems.changed(player);
        QuarryEngine.Area area = survey(stack).area();
        say(
            player,
            "scc.msg.survey.b",
            ChatNumbers.number(area.sizeX()),
            ChatNumbers.number(area.sizeZ()),
            ChatNumbers.number(area.sizeY()),
            ChatNumbers.number(area.maxY()));
        ServerSounds.playAt(
            world,
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            SoundCues.QUARRY_SURVEY_LINK.withVolume(1.0F)
                .withPitch(1.8F));
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (stack == null || world == null || player == null) {
            return stack;
        }
        if (player.isSneaking()) {
            if (!world.isRemote) {
                Survey survey = survey(stack);
                if (survey != null) {
                    write(stack, survey.withPoints(null, null, survey.fields(), survey.custom()));
                    PlayerItems.changed(player);
                    say(player, "scc.msg.survey.reset");
                }
            }
            return stack;
        }
        Survey survey = survey(stack);
        if (survey == null) {
            if (!world.isRemote) {
                fail(player, "scc.msg.survey.unlinked");
            }
            return stack;
        }
        if (world.isRemote && SccPort.proxy != null) {
            SccPort.proxy.openSurvey(stack);
        }
        return stack;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        Survey survey = survey(stack);
        if (survey == null) {
            TooltipLines.add(tooltip, EnumChatFormatting.GOLD + StatCollector.translateToLocal("scc.tip.survey.none"));
        } else {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GOLD + StatCollector.translateToLocalFormatted(
                    "scc.tip.survey.linked",
                    StatCollector.translateToLocal(
                        "scc.tier." + survey.sccTier()
                            .id()),
                    Integer.valueOf(survey.coreX()),
                    Integer.valueOf(survey.coreY()),
                    Integer.valueOf(survey.coreZ())));
            QuarryEngine.Area area = survey.area();
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.tip.survey.area",
                    Integer.valueOf(area.sizeX()),
                    Integer.valueOf(area.sizeZ()),
                    Integer.valueOf(area.sizeY()),
                    Integer.valueOf(area.maxY())));
            if (survey.a() != null && survey.b() == null) {
                TooltipLines.add(
                    tooltip,
                    EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted(
                        "scc.tip.survey.pointa",
                        Integer.valueOf(
                            survey.a()
                                .x()),
                        Integer.valueOf(
                            survey.a()
                                .y()),
                        Integer.valueOf(
                            survey.a()
                                .z())));
            }
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocalFormatted(
                    "scc.tip.survey.max",
                    Integer.valueOf(survey.maxSize()),
                    Integer.valueOf(survey.maxSize()),
                    Integer.valueOf(survey.maxSide()),
                    Integer.valueOf(survey.maxDepth())));
        }
        TooltipLines.add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.survey.link"));
        TooltipLines
            .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.survey.points"));
        TooltipLines
            .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.survey.reset"));
        TooltipLines
            .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.survey.window"));
        TooltipLines.add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.tip.survey.slot"));
    }
}
