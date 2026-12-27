/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Pocket rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/StellarPocket.java, gear/PocketMenu.java and client/gear/PocketWheelScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Pure-data pocket rules (NBT contents, fits, take/putAway/best tool) and server actions. */
public final class StellarPocket {

    public static final int ROW = 9;
    public static final int DEFAULT_SLOTS = 9;
    public static final int MAX_SLOTS = 27;
    public static final int TAKE = 0;
    public static final int PUT_AWAY = 1;
    public static final int OPEN = 2;
    public static final int BEST_TOOL = 3;
    public static final String TAG_SLOTS = "PocketSlots";
    public static final String TAG_ITEMS = "PocketItems";
    public static final int REACH = 5;

    private StellarPocket() {}

    public static boolean isPocket(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemStellarPocket;
    }

    public static int size(ItemStack pocket) {
        if (!isPocket(pocket)) {
            return 0;
        }
        NBTTagCompound tag = pocket.stackTagCompound;
        int value = tag != null && tag.hasKey(TAG_SLOTS) ? tag.getInteger(TAG_SLOTS) : DEFAULT_SLOTS;
        return Math.max(1, Math.min(MAX_SLOTS, value));
    }

    public static boolean setSlots(ItemStack pocket, int slots) {
        if (!isPocket(pocket)) {
            return false;
        }
        int clamped = Math.max(1, Math.min(MAX_SLOTS, slots));
        int old = size(pocket);
        if (clamped <= old) {
            // Never silently drop items when shrinking; tests only upgrade, but guard the data.
            for (int i = clamped; i < old; i++) {
                ItemStack stack = getSlot(pocket, i);
                if (stack != null && stack.stackSize > 0) {
                    return false;
                }
            }
        }
        NBTTagCompound tag = tag(pocket, true);
        tag.setInteger(TAG_SLOTS, clamped);
        return true;
    }

    /** Returns the stored stack in a slot (a fresh copy), or null for an empty/invalid slot. */
    public static ItemStack getSlot(ItemStack pocket, int slot) {
        int size = size(pocket);
        if (slot < 0 || slot >= size) {
            return null;
        }
        NBTTagCompound tag = tag(pocket, false);
        if (tag == null) {
            return null;
        }
        NBTTagList list = tag.getTagList(TAG_ITEMS, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if ((entry.getByte("Slot") & 255) == slot) {
                ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
                return stack == null || stack.stackSize <= 0 ? null : stack;
            }
        }
        return null;
    }

    public static boolean setSlot(ItemStack pocket, int slot, ItemStack stack) {
        int size = size(pocket);
        if (!isPocket(pocket) || slot < 0 || slot >= size) {
            return false;
        }
        if (stack != null && stack.stackSize > 0 && !fits(stack)) {
            return false;
        }
        NBTTagList old = tag(pocket, false) == null ? new NBTTagList()
            : tag(pocket, false).getTagList(TAG_ITEMS, 10);
        NBTTagList next = new NBTTagList();
        for (int i = 0; i < old.tagCount(); i++) {
            NBTTagCompound entry = old.getCompoundTagAt(i);
            if ((entry.getByte("Slot") & 255) != slot) {
                next.appendTag(entry.copy());
            }
        }
        if (stack != null && stack.stackSize > 0) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) slot);
            stack.writeToNBT(entry);
            next.appendTag(entry);
        }
        tag(pocket, true).setTag(TAG_ITEMS, next);
        return true;
    }

    public static ItemStack[] contents(ItemStack pocket) {
        int size = size(pocket);
        ItemStack[] result = new ItemStack[size];
        NBTTagCompound tag = tag(pocket, false);
        if (tag != null) {
            NBTTagList list = tag.getTagList(TAG_ITEMS, 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                int slot = entry.getByte("Slot") & 255;
                if (slot < 0 || slot >= size) {
                    continue;
                }
                ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
                if (stack != null && stack.stackSize > 0) {
                    result[slot] = stack;
                }
            }
        }
        return result;
    }

    /** Writes all contents, refusing the whole write when any stack cannot fit. */
    public static boolean setContents(ItemStack pocket, ItemStack[] contents) {
        if (!isPocket(pocket) || contents == null) {
            return false;
        }
        int size = size(pocket);
        for (int i = 0; i < contents.length && i < size; i++) {
            if (contents[i] != null && contents[i].stackSize > 0 && !fits(contents[i])) {
                return false;
            }
        }
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < contents.length && i < size; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            stack.writeToNBT(entry);
            list.appendTag(entry);
        }
        tag(pocket, true).setTag(TAG_ITEMS, list);
        return true;
    }

    public static int used(ItemStack pocket) {
        int count = 0;
        for (ItemStack stack : contents(pocket)) {
            if (stack != null && stack.stackSize > 0) {
                count++;
            }
        }
        return count;
    }

    /** First empty slot, or -1. */
    public static int firstEmpty(ItemStack pocket) {
        ItemStack[] array = contents(pocket);
        for (int i = 0; i < array.length; i++) {
            if (array[i] == null || array[i].stackSize <= 0) {
                return i;
            }
        }
        return -1;
    }

    public static boolean fits(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof Item)) {
            return false;
        }
        if (stack.getItem() instanceof ItemStellarPocket) {
            return false;
        }
        return !holdsContent(stack);
    }

    /** 1.7.10 stand-in for ItemContainerContents / BundleContents: non-empty inventory NBT. */
    public static boolean holdsContent(ItemStack stack) {
        if (stack == null || stack.stackTagCompound == null) {
            return false;
        }
        return hasList(stack.stackTagCompound, "Items") || hasList(stack.stackTagCompound, "Inventory")
            || hasList(stack.stackTagCompound, "PocketItems")
            || hasNestedList(stack.stackTagCompound, "BlockEntityTag");
    }

    private static boolean hasNestedList(NBTTagCompound tag, String key) {
        if (tag == null || !tag.hasKey(key, 10)) {
            return false;
        }
        NBTTagCompound nested = tag.getCompoundTag(key);
        return hasList(nested, "Items") || hasList(nested, "Inventory");
    }

    private static boolean hasList(NBTTagCompound tag, String key) {
        if (tag == null || !tag.hasKey(key, 9)) {
            return false;
        }
        return tag.getTagList(key, 10)
            .tagCount() > 0;
    }

    // ------------------------------------------------------------------ item discovery

    public static ItemStack find(EntityPlayer player) {
        if (player == null || player.inventory == null) {
            return null;
        }
        ItemStack offhand = OffhandCompat.getOffhand(player);
        if (isPocket(offhand)) {
            return offhand;
        }
        InventoryPlayer inventory = player.inventory;
        for (int i = 0; i < inventory.mainInventory.length; i++) {
            if (i == inventory.currentItem) {
                continue;
            }
            ItemStack stack = inventory.mainInventory[i];
            if (isPocket(stack)) {
                return stack;
            }
        }
        ItemStack held = player.getCurrentEquippedItem();
        return isPocket(held) ? held : null;
    }

    /** Exact identity search used by the open pocket container. */
    public static boolean stillHas(EntityPlayer player, ItemStack pocket) {
        if (player == null || player.inventory == null || pocket == null) {
            return false;
        }
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack == pocket) {
                return true;
            }
        }
        ItemStack offhand = OffhandCompat.getOffhand(player);
        return offhand == pocket;
    }

    /** Stack for the container opened with the slot encoded in the GUI x argument (-1 = offhand). */
    public static ItemStack pocketForContainer(EntityPlayer player, int slot) {
        if (player == null || player.inventory == null) {
            return null;
        }
        if (slot == -1) {
            ItemStack offhand = OffhandCompat.getOffhand(player);
            return isPocket(offhand) ? offhand : null;
        }
        if (slot < 0 || slot >= player.inventory.mainInventory.length) {
            return null;
        }
        ItemStack stack = player.inventory.mainInventory[slot];
        return isPocket(stack) ? stack : null;
    }

    public static int slotOf(EntityPlayer player, ItemStack pocket) {
        if (player == null || player.inventory == null || pocket == null) {
            return -1;
        }
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            if (player.inventory.mainInventory[i] == pocket) {
                return i;
            }
        }
        return OffhandCompat.getOffhand(player) == pocket ? -1 : -2;
    }

    // ------------------------------------------------------------------ server actions

    public static void handle(EntityPlayer player, int action, int slot) {
        if (player == null || player.isDead || player.inventory == null) {
            return;
        }
        if (player.openContainer instanceof ContainerPocket) {
            return;
        }
        ItemStack pocket = find(player);
        if (pocket == null) {
            message(player, "scc.pocket.none");
            return;
        }
        switch (action) {
            case TAKE:
                take(player, pocket, slot);
                break;
            case PUT_AWAY:
                putAway(player, pocket);
                break;
            case OPEN:
                open(player, pocket);
                break;
            case BEST_TOOL:
                bestTool(player, pocket);
                break;
            default:
                break;
        }
    }

    public static void open(EntityPlayer player, ItemStack pocket) {
        if (player == null || player.worldObj == null || ToolsMod.instance == null || !isPocket(pocket)) {
            return;
        }
        int slot = slotOf(player, pocket);
        if (slot == -2) {
            return;
        }
        player.openGui(ToolsMod.instance, ToolsGuiHandler.GUI_POCKET, player.worldObj, slot, 0, 0);
    }

    public static boolean take(EntityPlayer player, ItemStack pocket, int slot) {
        if (player == null || player.inventory == null || !isPocket(pocket)) {
            return false;
        }
        ItemStack[] array = contents(pocket);
        if (slot < 0 || slot >= array.length) {
            return false;
        }
        ItemStack picked = array[slot];
        if (picked == null || picked.stackSize <= 0) {
            return false;
        }
        InventoryPlayer inventory = player.inventory;
        int selected = inventory.currentItem;
        ItemStack hand = player.getCurrentEquippedItem();
        if (hand == null || hand.stackSize <= 0) {
            array[slot] = null;
        } else if (hand != pocket && fits(hand)) {
            array[slot] = hand;
        } else {
            int free = freeSlot(inventory);
            if (free < 0) {
                message(player, "scc.pocket.invfull");
                return false;
            }
            inventory.mainInventory[free] = hand;
        }
        if (!setContents(pocket, array)) {
            return false;
        }
        inventory.mainInventory[selected] = picked;
        inventory.markDirty();
        playSound(player, 1.3F);
        ToolsSync.syncHand(player);
        int pocketSlot = slotOf(player, pocket);
        if (pocketSlot >= 0) {
            ToolsSync.syncMain(player, pocketSlot);
        }
        return true;
    }

    public static boolean putAway(EntityPlayer player, ItemStack pocket) {
        if (player == null || player.inventory == null || !isPocket(pocket)) {
            return false;
        }
        ItemStack hand = player.getCurrentEquippedItem();
        if (hand == null || hand.stackSize <= 0 || hand == pocket) {
            return false;
        }
        if (!fits(hand)) {
            message(player, "scc.pocket.nofit", hoverName(hand));
            return false;
        }
        ItemStack[] array = contents(pocket);
        int empty = -1;
        for (int i = 0; i < array.length; i++) {
            if (array[i] == null || array[i].stackSize <= 0) {
                empty = i;
                break;
            }
        }
        if (empty < 0) {
            message(player, "scc.pocket.full");
            return false;
        }
        array[empty] = hand;
        if (!setContents(pocket, array)) {
            return false;
        }
        InventoryPlayer inventory = player.inventory;
        inventory.mainInventory[inventory.currentItem] = null;
        inventory.markDirty();
        playSound(player, 0.9F);
        ToolsSync.syncHand(player);
        int pocketSlot = slotOf(player, pocket);
        if (pocketSlot >= 0) {
            ToolsSync.syncMain(player, pocketSlot);
        }
        return true;
    }

    private static int freeSlot(InventoryPlayer inventory) {
        for (int i = 0; i < inventory.mainInventory.length; i++) {
            if (i == inventory.currentItem) {
                continue;
            }
            ItemStack stack = inventory.mainInventory[i];
            if (stack == null || stack.stackSize <= 0) {
                return i;
            }
        }
        return -1;
    }

    /** Picks and takes the best tool for the block in the player's crosshair. Returns chosen pocket slot or -1. */
    public static int bestTool(EntityPlayer player, ItemStack pocket) {
        if (player == null || player.worldObj == null || !isPocket(pocket)) {
            return -1;
        }
        World world = player.worldObj;
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        Vec3 end = eye.addVector(look.xCoord * REACH, look.yCoord * REACH, look.zCoord * REACH);
        MovingObjectPosition hit = world.rayTraceBlocks(eye, end, false);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            tapFallback(player, pocket, null);
            return -1;
        }
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        Block block = world.getBlock(x, y, z);
        if (block == null || block.getMaterial() == null || block.getMaterial().isLiquid()
            || world.getBlockMetadata(x, y, z) < 0 || block.getBlockHardness(world, x, y, z) < 0.0F) {
            tapFallback(player, pocket, null);
            return -1;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (block.isAir(world, x, y, z)) {
            tapFallback(player, pocket, null);
            return -1;
        }
        String blockName = blockName(block);
        ItemStack[] array = contents(pocket);
        ItemStack hand = player.getCurrentEquippedItem();
        ItemStack handTool = hand == pocket ? null : hand;
        double handScore = score(player, world, x, y, z, block, meta, handTool);
        int chosen = -1;
        double best = handScore;
        for (int i = 0; i < array.length; i++) {
            ItemStack stack = array[i];
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            double value = score(player, world, x, y, z, block, meta, stack);
            if (value > best + 1.0E-6D) {
                chosen = i;
                best = value;
            }
        }
        if (chosen < 0) {
            tapFallback(player, pocket, blockName);
            return -1;
        }
        ItemStack chosenStack = array[chosen];
        take(player, pocket, chosen);
        ItemStack now = player.getCurrentEquippedItem();
        if (now == chosenStack || sameStack(now, chosenStack)) {
            message(player, "scc.pocket.best", blockName, hoverName(chosenStack));
            return chosen;
        }
        return -1;
    }

    private static void tapFallback(EntityPlayer player, ItemStack pocket, String blockName) {
        ItemStack hand = player.getCurrentEquippedItem();
        if (hand != null && hand.stackSize > 0 && hand != pocket && fits(hand)) {
            putAway(player, pocket);
        } else if (blockName != null) {
            message(player, "scc.pocket.nobetter", blockName);
        }
    }

    public static String blockName(Block block) {
        if (block == null) {
            return "?";
        }
        try {
            String name = block.getLocalizedName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            // Fall through.
        }
        String unlocalized = block.getUnlocalizedName();
        if (unlocalized == null || unlocalized.isEmpty()) {
            return "?";
        }
        String translated = StatCollector.translateToLocal(unlocalized + ".name");
        return translated == null || translated.isEmpty() || translated.equals(unlocalized + ".name") ? unlocalized
            : translated;
    }

    // ------------------------------------------------------------------ tool scoring

    public static double score(EntityPlayer player, World world, int x, int y, int z, Block block, int meta,
        ItemStack tool) {
        if (block == null) {
            return 0.0D;
        }
        boolean harvestable = canHarvest(tool, block, meta);
        boolean ore = isOre(block, meta);
        int fortune = 0;
        boolean silk = false;
        int efficiency = 0;
        boolean hasTool = tool != null && tool.getItem() != null && tool.stackSize > 0;
        if (hasTool) {
            try {
                fortune = EnchantmentHelper.getEnchantmentLevel(Enchantment.fortune.effectId, tool);
                silk = EnchantmentHelper.getEnchantmentLevel(Enchantment.silkTouch.effectId, tool) > 0;
                efficiency = EnchantmentHelper.getEnchantmentLevel(Enchantment.efficiency.effectId, tool);
            } catch (Throwable ignored) {
                fortune = 0;
                silk = false;
                efficiency = 0;
            }
        }
        float speed = hasTool ? digSpeed(tool, block, meta) : 1.0F;
        return score(hasTool, harvestable, ore, fortune, silk, speed, efficiency);
    }

    /** Pure score formula matching the original toolScore, without any game object. */
    public static double score(boolean hasTool, boolean harvestable, boolean ore, int fortune, boolean silk,
        float speed, int efficiency) {
        double total = harvestable ? 1000000.0D : 0.0D;
        if (hasTool && ore) {
            total += 10000.0D * Math.max(0, fortune);
            if (silk) {
                total -= 100000.0D;
            }
        }
        float effective = hasTool ? (Float.isNaN(speed) || speed < 0.0F ? 1.0F : speed) : 1.0F;
        if (effective > 1.0F && hasTool && efficiency > 0) {
            effective += (float) (efficiency * efficiency + 1);
        }
        return total + effective;
    }

    public static float digSpeed(ItemStack tool, Block block, int meta) {
        if (tool == null || tool.getItem() == null || block == null) {
            return 1.0F;
        }
        try {
            float speed = tool.getItem()
                .getDigSpeed(tool, block, meta);
            return Float.isNaN(speed) || speed < 0.0F ? 1.0F : speed;
        } catch (Throwable ignored) {
            return 1.0F;
        }
    }

    public static boolean canHarvest(ItemStack tool, Block block, int meta) {
        if (block == null) {
            return false;
        }
        try {
            if (block.getMaterial().isToolNotRequired()) {
                return true;
            }
            if (tool == null || tool.getItem() == null || tool.stackSize <= 0) {
                return false;
            }
            String harvestTool = block.getHarvestTool(meta);
            if (harvestTool != null) {
                int level = tool.getItem()
                    .getHarvestLevel(tool, harvestTool);
                if (level >= 0) {
                    return level >= block.getHarvestLevel(meta);
                }
            }
            return tool.getItem()
                .canHarvestBlock(block, tool);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isOre(Block block, int meta) {
        if (block == null) {
            return false;
        }
        if (block instanceof BlockOre) {
            return true;
        }
        try {
            Item item = Item.getItemFromBlock(block);
            if (item == null) {
                return false;
            }
            int[] ids = OreDictionary.getOreIDs(new ItemStack(item, 1, meta));
            if (ids == null) {
                return false;
            }
            for (int id : ids) {
                String name = OreDictionary.getOreName(id);
                if (name != null && name.toLowerCase(java.util.Locale.ROOT).contains("ore")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Headless tests without a bootstrapped ore dictionary.
        }
        return false;
    }

    public static boolean sameStack(ItemStack first, ItemStack second) {
        if (first == second) {
            return true;
        }
        if (first == null || second == null) {
            return false;
        }
        return first.getItem() == second.getItem() && first.getItemDamage() == second.getItemDamage()
            && ItemStack.areItemStackTagsEqual(first, second);
    }

    // ------------------------------------------------------------------ helpers

    private static NBTTagCompound tag(ItemStack pocket, boolean create) {
        if (pocket == null) {
            return null;
        }
        if (pocket.stackTagCompound == null && create) {
            pocket.stackTagCompound = new NBTTagCompound();
        }
        return pocket.stackTagCompound;
    }

    private static String hoverName(ItemStack stack) {
        if (stack == null) {
            return "?";
        }
        try {
            return stack.getDisplayName();
        } catch (Throwable ignored) {
            return "?";
        }
    }

    public static void message(EntityPlayer player, String key, Object... args) {
        if (player != null) {
            player.addChatMessage(new ChatComponentTranslation(key, args));
        }
    }

    private static void playSound(EntityPlayer player, float pitch) {
        if (player != null && player.worldObj != null) {
            ServerSounds.playAt(player.worldObj, player.posX, player.posY, player.posZ, "mob.horse.leather", 0.6F, pitch);
        }
    }
}
