/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Expansion I/II items adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ConstellationExpansionItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/** Right-click a Constellation Pedestal to unlock satellite slot 5 or 6. */
public class ItemConstellationExpansion extends Item {

    private final int slots;

    public ItemConstellationExpansion(int slots, EnumRarity rarity) {
        this.slots = slots;
        setMaxStackSize(16);
        setUnlocalizedName(slots >= 6 ? "constellation_expansion_ii" : "constellation_expansion_i");
        setTextureName(CosmosMod.MODID + (slots >= 6 ? ":constellation_expansion_ii" : ":constellation_expansion_i"));
    }

    public int slots() {
        return slots;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return slots >= 6 ? EnumRarity.rare : EnumRarity.uncommon;
    }

    @Override
    public boolean hasEffect(ItemStack stack, int pass) {
        return slots >= 6;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockConstellationPedestal)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityConstellationPedestal)) {
            return false;
        }
        TileEntityConstellationPedestal pedestal = (TileEntityConstellationPedestal) tile;
        int current = pedestal.slots();
        if (current >= slots) {
            player.addChatMessage(
                ItemOrbitFormation.Chat.line(
                    CosmosText.tr("scc.pedestal.expansion.already", "This pedestal already has that slot"),
                    EnumChatFormatting.YELLOW));
            return true;
        }
        if (current < slots - 1) {
            player.addChatMessage(
                ItemOrbitFormation.Chat.line(
                    CosmosText.tr("scc.pedestal.expansion.need_i", "Use a Constellation Expansion I first"),
                    EnumChatFormatting.YELLOW));
            return true;
        }
        pedestal.setSlots(slots);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
            if (player.inventory != null) {
                player.inventory.markDirty();
            }
        }
        ServerSounds.playAt(world, x + 0.5D, y + 0.8D, z + 0.5D, SccSoundEvents.AMETHYST_RESONATE, 1.0F, 1.4F);
        ServerSounds.playAt(world, x + 0.5D, y + 0.8D, z + 0.5D, SccSoundEvents.BEACON_SELECT, 0.8F, 1.2F);
        Sparks.burst(world, SparkKind.END_ROD, x + 0.5D, y + 1.1D, z + 0.5D, 20, 0.35D, 0.35D, 0.35D, 0.05D);
        player.addChatMessage(
            ItemOrbitFormation.Chat.line(
                CosmosText.trf(
                    "scc.pedestal.expansion.done",
                    "Constellation Pedestal now has %s satellite slots",
                    Integer.valueOf(slots)),
                EnumChatFormatting.GOLD));
        return true;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        lines.add(
            EnumChatFormatting.GRAY
                + CosmosText.trf("scc.pedestal.expansion.tip", "Unlocks satellite slot %s", Integer.valueOf(slots)));
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + CosmosText.tr(slots >= 6 ? "scc.pedestal.expansion.tip_ii" : "scc.pedestal.expansion.tip_i", ""));
    }
}
