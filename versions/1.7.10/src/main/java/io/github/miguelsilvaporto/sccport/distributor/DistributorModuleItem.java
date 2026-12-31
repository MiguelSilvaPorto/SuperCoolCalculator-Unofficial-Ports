package io.github.miguelsilvaporto.sccport.distributor;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** FE, Source and Charging modules of the Stellar Distributor; stackable to 16 like the original. */
public class DistributorModuleItem extends Item {

    public enum Kind {

        FE("fe_module", "scc.tip.fe_module"),
        SOURCE("source_module", "scc.tip.source_module"),
        CHARGING("charging_module", "scc.tip.charging_module");

        private final String id;
        private final String tipKey;

        Kind(String id, String tipKey) {
            this.id = id;
            this.tipKey = tipKey;
        }

        public String id() {
            return id;
        }

        public String tipKey() {
            return tipKey;
        }
    }

    private final Kind kind;

    public DistributorModuleItem(Kind kind) {
        this.kind = kind;
        setMaxStackSize(16);
        setUnlocalizedName(kind.id());
        setTextureName(DistributorMod.MODID + ":" + kind.id());
    }

    public Kind kind() {
        return kind;
    }

    @SuppressWarnings("unchecked")
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        if (tooltip == null) {
            return;
        }
        String tip = StatCollector.translateToLocal(kind.tipKey());
        if (tip != null && !tip.isEmpty() && !tip.equals(kind.tipKey())) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + tip);
        }
        if (kind == Kind.SOURCE) {
            TooltipLines.add(
                tooltip,
                EnumChatFormatting.DARK_RED + StatCollector.translateToLocal("scc.tip.source_module.requires"));
        }
    }

}
