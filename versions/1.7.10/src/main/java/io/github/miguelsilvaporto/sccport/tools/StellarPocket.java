/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Pocket rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/StellarPocket.java, gear/PocketMenu.java and client/gear/PocketWheelScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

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
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.breaking.BlockItems;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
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
        ItemStack[] contents = contents(pocket);
        for (int i = clamped; i < contents.length; i++) {
            if (contents[i] != null) {
                return false;
            }
        }
        NBTTagCompound tag = tag(pocket, true);
        tag.setInteger(TAG_SLOTS, clamped);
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

    /**
     * Writes the content as it is. What may enter a pocket is asked before with {@link #fits}; refusing here would
     * lose or double a stack that already moved.
     */
    public static void setContents(ItemStack pocket, ItemStack[] contents) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < contents.length; i++) {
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

    /** Slots of the main inventory without the off hand slot that Backhand puts behind them. */
    private static int ownSlots(InventoryPlayer inventory) {
        return Math.min(36, inventory.mainInventory.length);
    }

    /** Off hand first, then the inventory, the held item last. */
    public static ItemStack find(EntityPlayer player) {
        ItemStack offhand = OffhandCompat.getOffhand(player);
        if (isPocket(offhand)) {
            return offhand;
        }
        InventoryPlayer inventory = player.inventory;
        for (int i = 0; i < ownSlots(inventory); i++) {
            if (i != inventory.currentItem && isPocket(inventory.mainInventory[i])) {
                return inventory.mainInventory[i];
            }
        }
        ItemStack held = player.getCurrentEquippedItem();
        return isPocket(held) ? held : null;
    }

    /** Slot of the main inventory (the off hand of Backhand is its last one) that holds this pocket, or -1. */
    public static int slotOf(EntityPlayer player, ItemStack pocket) {
        ItemStack[] main = player.inventory.mainInventory;
        for (int i = 0; i < main.length; i++) {
            if (main[i] == pocket && pocket != null) {
                return i;
            }
        }
        return -1;
    }

    /** The pocket in a slot of the main inventory, or null. */
    public static ItemStack pocketAt(EntityPlayer player, int slot) {
        ItemStack[] main = player.inventory.mainInventory;
        return slot >= 0 && slot < main.length && isPocket(main[slot]) ? main[slot] : null;
    }

    // ------------------------------------------------------------------ server actions

    public static void handle(EntityPlayer player, int action, int slot) {
        if (!player.isEntityAlive() || player.openContainer instanceof ContainerPocket) {
            return;
        }
        ItemStack pocket = find(player);
        if (pocket == null) {
            message(player, EnumChatFormatting.GRAY, "scc.pocket.none");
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
        int slot = slotOf(player, pocket);
        if (slot >= 0) {
            player.openGui(ToolsMod.instance, ToolsGuiHandler.GUI_POCKET, player.worldObj, slot, size(pocket), 0);
        }
    }

    /** Puts a tool of the pocket in the hand; what was held goes into its place or into the inventory. */
    public static boolean take(EntityPlayer player, ItemStack pocket, int slot) {
        ItemStack[] contents = contents(pocket);
        InventoryPlayer inventory = player.inventory;
        int selected = inventory.currentItem;
        if (slot < 0 || slot >= contents.length || contents[slot] == null || selected < 0 || selected >= 9) {
            return false;
        }
        ItemStack picked = contents[slot];
        ItemStack hand = inventory.mainInventory[selected];
        if (hand == null || hand.stackSize <= 0) {
            contents[slot] = null;
        } else if (hand != pocket && fits(hand)) {
            contents[slot] = hand;
        } else {
            int free = freeSlot(inventory);
            if (free < 0) {
                message(player, EnumChatFormatting.RED, "scc.pocket.invfull");
                return false;
            }
            inventory.mainInventory[free] = hand;
            contents[slot] = null;
        }
        setContents(pocket, contents);
        inventory.mainInventory[selected] = picked;
        PlayerItems.changed(player);
        playSound(player, 1.3F);
        return true;
    }

    /** Puts the held item into the first free slot of the pocket. */
    public static boolean putAway(EntityPlayer player, ItemStack pocket) {
        InventoryPlayer inventory = player.inventory;
        int selected = inventory.currentItem;
        ItemStack hand = selected < 0 || selected >= 9 ? null : inventory.mainInventory[selected];
        if (hand == null || hand.stackSize <= 0 || hand == pocket) {
            return false;
        }
        if (!fits(hand)) {
            message(player, EnumChatFormatting.GRAY, "scc.pocket.nofit", nameOf(hand));
            return false;
        }
        ItemStack[] contents = contents(pocket);
        int empty = 0;
        while (empty < contents.length && contents[empty] != null) {
            empty++;
        }
        if (empty >= contents.length) {
            message(player, EnumChatFormatting.RED, "scc.pocket.full");
            return false;
        }
        contents[empty] = hand;
        setContents(pocket, contents);
        inventory.mainInventory[selected] = null;
        PlayerItems.changed(player);
        playSound(player, 0.9F);
        return true;
    }

    private static int freeSlot(InventoryPlayer inventory) {
        for (int i = 0; i < ownSlots(inventory); i++) {
            if (i != inventory.currentItem && inventory.mainInventory[i] == null) {
                return i;
            }
        }
        return -1;
    }

    /** Picks and takes the best tool for the block in the player's crosshair. Returns chosen pocket slot or -1. */
    public static int bestTool(EntityPlayer player, ItemStack pocket) {
        World world = player.worldObj;
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        Vec3 end = eye.addVector(look.xCoord * REACH, look.yCoord * REACH, look.zCoord * REACH);
        MovingObjectPosition hit = world.rayTraceBlocks(eye, end, false);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            tapFallback(player, pocket, null);
            return -1;
        }
        return bestToolFor(player, pocket, hit.blockX, hit.blockY, hit.blockZ);
    }

    static int bestToolFor(EntityPlayer player, ItemStack pocket, int x, int y, int z) {
        World world = player.worldObj;
        Block block = world.getBlock(x, y, z);
        if (block.isAir(world, x, y, z) || block.getBlockHardness(world, x, y, z) < 0.0F) {
            tapFallback(player, pocket, null);
            return -1;
        }
        int meta = world.getBlockMetadata(x, y, z);
        IChatComponent name = blockNameAt(world, x, y, z);
        ItemStack[] contents = contents(pocket);
        ItemStack hand = player.getCurrentEquippedItem();
        double best = score(player, world, x, y, z, block, meta, hand == pocket ? null : hand);
        int chosen = -1;
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] == null) {
                continue;
            }
            double value = score(player, world, x, y, z, block, meta, contents[i]);
            if (value > best + 1.0E-6D) {
                chosen = i;
                best = value;
            }
        }
        if (chosen < 0) {
            tapFallback(player, pocket, name);
            return -1;
        }
        IChatComponent tool = nameOf(contents[chosen]);
        if (!take(player, pocket, chosen)) {
            return -1;
        }
        message(player, EnumChatFormatting.GOLD, "scc.pocket.best", name, tool);
        return chosen;
    }

    private static void tapFallback(EntityPlayer player, ItemStack pocket, IChatComponent block) {
        ItemStack hand = player.getCurrentEquippedItem();
        if (hand != pocket && fits(hand)) {
            putAway(player, pocket);
        } else if (block != null) {
            message(player, EnumChatFormatting.GRAY, "scc.pocket.nobetter", block);
        }
    }

    /** Name of a block in the world; blocks that keep their kind in a tile entity are asked through their item. */
    public static IChatComponent blockNameAt(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        try {
            Item item = Item.getItemFromBlock(block);
            if (item != null) {
                IChatComponent name = nameOf(new ItemStack(item, 1, block.getDamageValue(world, x, y, z)));
                if (!name.getUnformattedText()
                    .isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // A foreign block without a usable item falls back to its own name.
        }
        return new ChatComponentTranslation(block.getUnlocalizedName() + ".name");
    }

    /** Name of a stack, translated by the reader's game where the name is a plain language key. */
    public static IChatComponent nameOf(ItemStack stack) {
        String shown = stack.getDisplayName();
        String key = stack.getUnlocalizedName() + ".name";
        if (!stack.hasDisplayName() && StatCollector.canTranslate(key)
            && StatCollector.translateToLocal(key)
                .equals(shown)) {
            return new ChatComponentTranslation(key);
        }
        return new ChatComponentText(shown);
    }

    // ------------------------------------------------------------------ tool scoring

    public static double score(EntityPlayer player, World world, int x, int y, int z, Block block, int meta,
        ItemStack tool) {
        if (block == null) {
            return 0.0D;
        }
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
        boolean harvestable = canHarvest(tool, block, meta)
            && dropsSomething(player, world, x, y, z, block, meta, fortune, silk);
        float speed = hasTool ? digSpeed(tool, block, meta) : 1.0F;
        return score(hasTool, harvestable, ore, fortune, silk, speed, efficiency);
    }

    /** A tool that breaks the block without a drop is worth no more than the bare hand. */
    private static boolean dropsSomething(EntityPlayer player, World world, int x, int y, int z, Block block, int meta,
        int fortune, boolean silk) {
        try {
            return silk && block.canSilkHarvest(world, player, x, y, z, meta)
                || !block.getDrops(world, x, y, z, meta, fortune)
                    .isEmpty();
        } catch (Throwable ignored) {
            return true;
        }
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
            if (block.getMaterial()
                .isToolNotRequired()) {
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

    /** "oreIron", "oreNetherIron", but not "coreX" or "oreganoLeaf". */
    static boolean isOreName(String name) {
        return name.length() > 3 && name.startsWith("ore") && Character.isUpperCase(name.charAt(3));
    }

    public static boolean isOre(Block block, int meta) {
        if (block == null) {
            return false;
        }
        if (block instanceof BlockOre) {
            return true;
        }
        try {
            ItemStack stack = BlockItems.of(block, meta);
            if (stack == null) {
                return false;
            }
            int[] ids = OreDictionary.getOreIDs(stack);
            if (ids == null) {
                return false;
            }
            for (int id : ids) {
                String name = OreDictionary.getOreName(id);
                if (name != null && name.toLowerCase(java.util.Locale.ROOT)
                    .contains("ore")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Headless tests without a bootstrapped ore dictionary.
        }
        return false;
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

    public static void message(EntityPlayer player, EnumChatFormatting color, String key, Object... args) {
        if (player == null) {
            return;
        }
        ChatComponentTranslation line = new ChatComponentTranslation(
            key,
            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(args));
        line.getChatStyle()
            .setColor(color);
        SccNotices.actionBar(player, line);
    }

    private static void playSound(EntityPlayer player, float pitch) {
        if (player != null && player.worldObj != null) {
            ServerSounds
                .playAt(player.worldObj, player.posX, player.posY, player.posZ, "mob.horse.leather", 0.6F, pitch);
        }
    }
}
