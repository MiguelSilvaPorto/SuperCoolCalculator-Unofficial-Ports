/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client tooltip line for block items carrying saved settings.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.settings.client;

import java.util.List;

import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;

@SideOnly(Side.CLIENT)
public final class SettingsTooltipHandler {

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        if (event == null || event.itemStack == null || event.toolTip == null) {
            return;
        }
        if (!BlockSettings.hasSavedSettings(event.itemStack)) {
            return;
        }
        String line = StatCollector.translateToLocal("scc.tip.settings_saved");
        if (line != null && !line.isEmpty() && !line.equals("scc.tip.settings_saved")) {
            List<String> tooltip = event.toolTip;
            tooltip.add(EnumChatFormatting.GRAY + line);
        }
    }
}
