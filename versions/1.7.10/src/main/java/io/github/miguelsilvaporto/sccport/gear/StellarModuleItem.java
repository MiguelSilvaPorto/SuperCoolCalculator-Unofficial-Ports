package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;

/**
 * Stellar Module item adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * StellarModuleItem.java. This port builds no module window: sneak + use installs
 * one level into the first compatible gear piece in the inventory, and a normal
 * use removes one level back into the module stack.
 */
public class StellarModuleItem extends Item {

    private final StellarModule module;

    public StellarModuleItem(StellarModule module) {
        this.module = module;
        setMaxStackSize(16);
        setHasSubtypes(false);
        setUnlocalizedName("stellar_module_" + module.id);
        setTextureName(StellarGear.MODID + ":stellar_module_" + module.id);
    }

    public StellarModule module() {
        return module;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        if (module.forgeTier >= 3) {
            return EnumRarity.rare;
        }
        if (module.forgeTier >= 2) {
            return EnumRarity.uncommon;
        }
        return EnumRarity.common;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote || player == null) {
            return stack;
        }
        if (player.isSneaking()) {
            install(stack, player);
        } else {
            remove(stack, player);
        }
        return stack;
    }

    private void install(ItemStack moduleStack, EntityPlayer player) {
        ItemStack target = null;
        for (ItemStack candidate : gearStacks(player)) {
            if (GearModules.fits(candidate, module) && GearModules.canInstall(candidate, module)) {
                target = candidate;
                break;
            }
        }
        if (target == null) {
            String why = null;
            for (ItemStack candidate : gearStacks(player)) {
                if (GearModules.fits(candidate, module)) {
                    why = GearModules.installProblem(candidate, module);
                    break;
                }
            }
            player.addChatMessage(
                new ChatComponentTranslation(
                    why != null ? why : "scc.module.why.fits",
                    new ChatComponentTranslation("scc.module." + module.id)));
            return;
        }
        boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
        int paySlot = -1;
        if (!creative) {
            paySlot = GearInventory.find(player.inventory.mainInventory, this);
            if (paySlot < 0 && moduleStack.stackSize <= 0) {
                return;
            }
        }
        if (GearModules.install(target, module)) {
            if (!creative) {
                if (paySlot >= 0) {
                    ItemStack paid = player.inventory.mainInventory[paySlot];
                    paid.stackSize--;
                    if (paid.stackSize <= 0) {
                        player.inventory.mainInventory[paySlot] = null;
                    }
                } else {
                    moduleStack.stackSize--;
                }
                sync(player);
            }
            ServerSounds.playAtEntity(player.worldObj, player, SoundCues.MODULE_ACTION_INSTALL_BEACON);
            ServerSounds.playAtEntity(player.worldObj, player, SoundCues.MODULE_ACTION_INSTALL_TABLE);
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.module.msg.installed",
                    new ChatComponentTranslation("scc.module." + module.id),
                    new ChatComponentTranslation(target.getUnlocalizedName() + ".name")));
        }
    }

    private void remove(ItemStack moduleStack, EntityPlayer player) {
        for (ItemStack candidate : gearStacks(player)) {
            if (GearModules.count(candidate, module) > 0 && GearModules.remove(candidate, module)) {
                if (player.capabilities == null || !player.capabilities.isCreativeMode) {
                    if (moduleStack != null && moduleStack.stackSize < moduleStack.getMaxStackSize()) {
                        moduleStack.stackSize++;
                    } else {
                        GearInventory.giveOrDrop(player, new ItemStack(this, 1, 0));
                    }
                    sync(player);
                }
                ServerSounds.playAtEntity(player.worldObj, player, SoundCues.MODULE_ACTION_REMOVE_BEACON);
                player.addChatMessage(
                    new ChatComponentTranslation(
                        "scc.module.msg.removed",
                        new ChatComponentTranslation("scc.module." + module.id)));
                return;
            }
        }
        player.addChatMessage(
            new ChatComponentTranslation(
                "scc.module.msg.none",
                new ChatComponentTranslation("scc.module." + module.id)));
    }

    private static void sync(EntityPlayer player) {
        if (player instanceof net.minecraft.entity.player.EntityPlayerMP) {
            net.minecraft.entity.player.EntityPlayerMP server = (net.minecraft.entity.player.EntityPlayerMP) player;
            if (server.inventoryContainer != null) {
                server.inventoryContainer.detectAndSendChanges();
            }
        }
    }

    private static java.util.List<ItemStack> gearStacks(EntityPlayer player) {
        java.util.List<ItemStack> list = new java.util.ArrayList<ItemStack>();
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            if (StellarGear.isGear(stack)) {
                list.add(stack);
            }
        }
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            if (StellarGear.isGear(stack)) {
                list.add(stack);
            }
        }
        return list;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced) {
        String description = module.description();
        if (description != null && !description.isEmpty() && !description.startsWith("scc.")) {
            for (String line : description.split("\\\\n|\n")) {
                TooltipLines.add(tooltip, EnumChatFormatting.GRAY + line);
            }
        }
        StringBuilder fits = new StringBuilder();
        for (GearEffect.Kind kind : module.kinds()) {
            if (fits.length() > 0) {
                fits.append(", ");
            }
            fits.append(StatCollector.translateToLocal("scc.module.part." + kind.key()));
        }
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.AQUA + StatCollector.translateToLocalFormatted("scc.module.tip.fits", fits));
        String color = StellarGear.tierFormat(module.forgeTier)
            .toString();
        TooltipLines.add(
            tooltip,
            color + StatCollector.translateToLocalFormatted("scc.module.tip.max", StellarModule.roman(module.max())));
        TooltipLines.add(
            tooltip,
            EnumChatFormatting.DARK_AQUA + StatCollector.translateToLocalFormatted("scc.module.tip.load", module.load));
        for (int level = 1; level <= module.max(); level++) {
            TooltipLines.add(
                tooltip,
                color + "  "
                    + StellarModule.roman(level)
                    + " "
                    + EnumChatFormatting.WHITE
                    + ModuleInfo.effect(module, level, null)
                    + EnumChatFormatting.DARK_GRAY
                    + " \u00b7 "
                    + ModuleInfo.costText(module, level));
        }
        if (StellarGear.SHIFT.getAsBoolean()) {
            TooltipLines
                .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.module.tip.stack"));
            TooltipLines
                .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.module.tip.how"));
        } else {
            TooltipLines
                .add(tooltip, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gear.tip.shift"));
        }
    }
}
