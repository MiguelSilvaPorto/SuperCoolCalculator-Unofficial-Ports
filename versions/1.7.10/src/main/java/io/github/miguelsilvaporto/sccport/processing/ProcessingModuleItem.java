/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Processing Calculator module item, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessorModules.java and network/SccRegistry.java (module items, stack size 16).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** One installable module of the Processing Calculator (Routing, Supply or Pattern). */
public final class ProcessingModuleItem extends Item {

    private final int bit;
    private final String moduleId;

    public ProcessingModuleItem(int bit, String moduleId, String texture) {
        if (bit == 0 || moduleId == null || moduleId.isEmpty()) {
            throw new IllegalArgumentException("module");
        }
        this.bit = bit;
        this.moduleId = moduleId;
        setUnlocalizedName(moduleId);
        setTextureName(SccPort.MODID + ":" + texture);
        setMaxStackSize(16);
    }

    public int bit() {
        return bit;
    }

    public String moduleId() {
        return moduleId;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        TooltipLines
            .add(tooltip, EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc_processing.tip." + moduleId));
    }
}
