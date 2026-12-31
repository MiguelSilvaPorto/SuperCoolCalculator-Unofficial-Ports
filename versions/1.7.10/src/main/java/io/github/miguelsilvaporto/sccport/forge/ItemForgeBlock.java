package io.github.miguelsilvaporto.sccport.forge;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/** Block item of the Star Anvil and Star Forge parts; adds the original one-line tooltip. */
public class ItemForgeBlock extends ItemBlock {

    private final String blockId;

    public ItemForgeBlock(Block block) {
        super(block);
        String unlocalized = block.getUnlocalizedName();
        this.blockId = unlocalized != null && unlocalized.startsWith("tile.") ? unlocalized.substring(5) : unlocalized;
        if (Forge.TAB != null) {
            setCreativeTab(Forge.TAB);
        }
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        String key = "scc.tip." + blockId;
        String line = ForgeText.tr(key, "");
        if (line != null && !line.isEmpty()) {
            TooltipLines.add(tooltip, EnumChatFormatting.GRAY + line);
        }
    }
}
