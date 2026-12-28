package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;
import java.util.Locale;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;

/**
 * Star Quarry card. Stack size is one; the eight kinds match the original balance table and the
 * filter card keeps its 9 entries in the item's {@code QuarryFilter} NBT tag.
 */
public class QuarryCardItem extends Item {

    public static final String FILTER_KEY = "QuarryFilter";

    public enum Kind {

        VOID("void", 10),
        SILK("silk", 50),
        FORTUNE("fortune", 100),
        ORES("ores", 10),
        FLUIDS("fluids", 25),
        FILL("fill", 25),
        ORBITAL("orbital", 0),
        FILTER("filter", 10);

        public final String id;
        public final int surcharge;

        Kind(String id, int surcharge) {
            this.id = id;
            this.surcharge = surcharge;
        }

        public String itemName() {
            return "quarry_card_" + id;
        }
    }

    private final Kind kind;

    public QuarryCardItem(Kind kind) {
        this.kind = kind == null ? Kind.VOID : kind;
        setUnlocalizedName(this.kind.itemName());
        setTextureName(SccPort.MODID + ":" + this.kind.itemName());
        setMaxStackSize(1);
    }

    public Kind kind() {
        return kind;
    }

    public static ItemFilter filterOf(ItemStack stack) {
        ItemFilter filter = new ItemFilter();
        if (stack != null && stack.stackTagCompound != null && stack.stackTagCompound.hasKey(FILTER_KEY, 10)) {
            filter.load(stack.stackTagCompound.getCompoundTag(FILTER_KEY));
        }
        return filter;
    }

    public static void writeFilter(ItemStack stack, ItemFilter filter) {
        if (stack == null || filter == null) {
            return;
        }
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        NBTTagCompound tag = new NBTTagCompound();
        filter.save(tag);
        if (filter.isEmpty() && !filter.blacklist()) {
            stack.stackTagCompound.removeTag(FILTER_KEY);
        } else {
            stack.stackTagCompound.setTag(FILTER_KEY, tag);
        }
        if (stack.stackTagCompound.hasNoTags()) {
            stack.stackTagCompound = null;
        }
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines
            .add(tooltip, EnumChatFormatting.GRAY + SkyText.tr("scc.tip.quarry_card." + kind.id, defaultCardTip(kind)));
        if (kind == Kind.FILTER) {
            ItemFilter filter = filterOf(stack);
            int count = 0;
            for (int i = 0; i < filter.size(); i++) {
                String entry = filter.entry(i);
                if (entry == null) {
                    continue;
                }
                count++;
                String tag = ItemFilter.tagOf(entry);
                Item item = ItemFilter.iconOf(entry);
                String label = tag != null ? "#" + tag
                    : (item != null ? new ItemStack(item, 1, 0).getDisplayName() : entry);
                TooltipLines.add(tooltip, EnumChatFormatting.AQUA + " " + label);
            }
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_GRAY + SkyText.tr(
                    count == 0 ? "scc.tip.quarry_card.filter.empty"
                        : (filter.blacklist() ? "scc.tip.quarry_card.filter.black"
                            : "scc.tip.quarry_card.filter.white"),
                    count == 0 ? "No filter entries yet"
                        : (filter.blacklist() ? "Blacklist: listed items are skipped"
                            : "Whitelist: only listed items are mined")));
        }
        if (kind == Kind.ORBITAL) {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_GRAY + SkyText.trf(
                    "scc.tip.quarry_card.orbital_cost",
                    "Every haul costs %s FE",
                    String.format(Locale.ROOT, "%,d", SkyConfig.ORBITAL_FE)));
        } else {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_GRAY
                    + SkyText.trf("scc.tip.quarry_card.cost", "+%s%% energy per block", kind.surcharge));
        }
    }

    private static String defaultCardTip(Kind kind) {
        switch (kind) {
            case VOID:
                return "Void: filler blocks vanish instead of filling the buffer.";
            case SILK:
                return "Silk Touch: drops every block as itself.";
            case FORTUNE:
                return "Fortune: drops more from ores (the tier decides the level).";
            case ORES:
                return "Ores only: skips every non-ore block.";
            case FLUIDS:
                return "Fluids: clears liquids and seals leaks on the area boundary.";
            case FILL:
                return "Fill Holes: puts filler back where blocks were mined.";
            case ORBITAL:
                return "Orbital: pays FE regularly for a loot haul instead of digging.";
            case FILTER:
                return "Filter: a 9 entry whitelist or blacklist.";
            default:
                return "";
        }
    }
}
