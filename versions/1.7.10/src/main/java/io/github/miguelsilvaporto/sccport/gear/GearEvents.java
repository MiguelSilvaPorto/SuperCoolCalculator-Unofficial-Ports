package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.BlockOre;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.sparks.Sparks;

/**
 * Drill mining, drops, blade combat and shared gear triggers adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), GearEvents.java, BladeAbilities.java.
 */
public class GearEvents {

    private static boolean busy;
    private static GearMining.Pos veinOrigin;

    static boolean inVein() {
        return busy && veinOrigin != null;
    }

    /** Shift disables the area/vein hammer, as in the original. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (busy || event.isCanceled()) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || !(stack.getItem() instanceof StellarDrillItem) || StellarGear.energy(stack) <= 0) {
            return;
        }
        if (player.isSneaking()) {
            return;
        }
        final World world = event.world;
        final EntityPlayerMP mp = (EntityPlayerMP) player;
        if (!GearMining.canHarvest(world, event.x, event.y, event.z, stack)) {
            return;
        }
        GearMining.Pos origin = new GearMining.Pos(event.x, event.y, event.z);
        boolean vein = StellarGear.active(stack, GearEffect.BLACK_HOLE)
            && GearMining.isVeinBlock(world, event.x, event.y, event.z);
        List<GearMining.Pos> targets;
        GearMining.WorldView view = GearMining.viewOf(world, stack);
        if (vein) {
            targets = GearMining.vein(view, origin, StellarGear.VEIN_MAX - 1);
        } else {
            if (!StellarGear.active(stack, GearEffect.HAMMER)) {
                return;
            }
            Vec3 look = player.getLookVec();
            ForgeDirection face = GearMining.hitFace(
                player.posX,
                player.posY + player.getEyeHeight(),
                player.posZ,
                look.xCoord,
                look.yCoord,
                look.zCoord,
                event.x,
                event.y,
                event.z);
            targets = GearMining.area(
                view,
                origin,
                face,
                StellarGear.areaSize(stack),
                StellarGear.deep(stack),
                StellarGear.active(stack, GearEffect.PLASMA_CUTTER));
        }
        if (targets.isEmpty()) {
            return;
        }
        final int baseCost = vein ? StellarGear.FE_VEIN : StellarGear.FE_BLOCK;
        busy = true;
        veinOrigin = vein ? origin : null;
        int broken = 0;
        try {
            broken = GearMining.breakInOrder(targets, new GearMining.HeldCheck() {

                @Override
                public boolean canBreak(int x, int y, int z, int cost) {
                    ItemStack held = mp.getCurrentEquippedItem();
                    if (held == null || !(held.getItem() instanceof StellarDrillItem)) {
                        return false;
                    }
                    if (mp.capabilities.isCreativeMode) {
                        return true;
                    }
                    return StellarGear.energy(held) >= cost;
                }
            }, new GearMining.BlockBreaker() {

                @Override
                public boolean breakAt(int x, int y, int z) {
                    ItemStack held = mp.getCurrentEquippedItem();
                    if (held == null || !(held.getItem() instanceof StellarDrillItem)) {
                        return false;
                    }
                    if (!mp.worldObj.blockExists(x, y, z)) {
                        return false;
                    }
                    if (!GearMining.allowed(GearMining.viewOf(world, held), x, y, z)) {
                        return false;
                    }
                    boolean didBreak = mp.theItemInWorldManager.tryHarvestBlock(x, y, z);
                    if (didBreak && vein) {
                        Sparks.burst(
                            world,
                            SparkKind.REVERSE_PORTAL,
                            x + 0.5D,
                            y + 0.5D,
                            z + 0.5D,
                            6,
                            0.3D,
                            0.3D,
                            0.3D,
                            0.05D);
                    }
                    return didBreak;
                }
            }, baseCost);
            if (vein && broken > 0) {
                Sparks.burst(
                    world,
                    SparkKind.SQUID_INK,
                    origin.x + 0.5D,
                    origin.y + 0.5D,
                    origin.z + 0.5D,
                    20,
                    0.25D,
                    0.25D,
                    0.25D,
                    0.02D);
                Sparks.burst(
                    world,
                    SparkKind.PORTAL,
                    origin.x + 0.5D,
                    origin.y + 0.5D,
                    origin.z + 0.5D,
                    60,
                    1.2D,
                    1.2D,
                    1.2D,
                    0.6D);
            }
        } catch (Throwable ignored) {
            // Never let a foreign block take down the server.
        } finally {
            busy = false;
            veinOrigin = null;
        }
        if (vein && broken > 0) {
            ServerSounds.playAt(world, origin.x + 0.5D, origin.y + 0.5D, origin.z + 0.5D, SoundCues.GEAR_VEIN_DEPLETE);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {
        EntityPlayer player = event.harvester;
        if (player == null) {
            return;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || !(stack.getItem() instanceof StellarDrillItem) || StellarGear.energy(stack) <= 0) {
            return;
        }
        try {
            // Trash Filter (module) discards known junk after the block's own drops.
            if (GearModules.level(stack, StellarModule.TRASH_FILTER, player) > 0) {
                for (int i = event.drops.size() - 1; i >= 0; i--) {
                    ItemStack drop = event.drops.get(i);
                    if (drop != null && isTrash(drop)) {
                        event.drops.remove(i);
                    }
                }
            }
            boolean virtual = StellarGear.active(stack, GearEffect.SILK_FORTUNE);
            boolean virtualSilk = virtual && !StellarGear.fortuneMode(stack);
            if (virtualSilk) {
                ArrayList<ItemStack> silk = new ArrayList<ItemStack>();
                if (event.block.canSilkHarvest(event.world, player, event.x, event.y, event.z, event.blockMetadata)) {
                    Item item = Item.getItemFromBlock(event.block);
                    if (item != null) {
                        int meta = item.getHasSubtypes() ? event.blockMetadata : 0;
                        silk.add(new ItemStack(item, 1, meta));
                    }
                } else {
                    silk.addAll(event.block.getDrops(event.world, event.x, event.y, event.z, event.blockMetadata, 0));
                }
                event.drops.clear();
                event.drops.addAll(silk);
            } else {
                int moduleLevel = GearModules.moduleFortune(stack);
                int level = Math.max(event.fortuneLevel, moduleLevel);
                if (virtual) {
                    level = Math.max(level, 3);
                }
                if (!event.isSilkTouching || virtual) {
                    if (level > event.fortuneLevel || virtual && event.isSilkTouching) {
                        ArrayList<ItemStack> recomputed = event.block
                            .getDrops(event.world, event.x, event.y, event.z, event.blockMetadata, level);
                        event.drops.clear();
                        event.drops.addAll(recomputed);
                    }
                }
            }
            if (StellarGear.active(stack, GearEffect.EMBER) && StellarGear.hasEnergy(stack, StellarGear.FE_SMELT)) {
                float xp = 0.0F;
                boolean smelted = false;
                FurnaceRecipes recipes = FurnaceRecipes.smelting();
                ArrayList<ItemStack> processed = new ArrayList<ItemStack>(event.drops.size());
                for (int i = 0; i < event.drops.size(); i++) {
                    ItemStack drop = event.drops.get(i);
                    if (drop == null) {
                        processed.add(null);
                        continue;
                    }
                    ItemStack input = drop.copy();
                    input.stackSize = 1;
                    if (!isAutosmelt(input)) {
                        processed.add(drop);
                        continue;
                    }
                    ItemStack result = recipes.getSmeltingResult(input);
                    if (result == null || result.getItem() == null || result.stackSize <= 0) {
                        processed.add(drop);
                        continue;
                    }
                    xp += recipes.func_151398_b(input) * drop.stackSize;
                    long total = (long) result.stackSize * drop.stackSize;
                    int max = Math.max(1, result.getMaxStackSize());
                    while (total > 0L) {
                        int size = (int) Math.min(max, total);
                        ItemStack cooked = result.copy();
                        cooked.stackSize = size;
                        processed.add(cooked);
                        total -= size;
                    }
                    smelted = true;
                }
                if (smelted && StellarGear.use(stack, StellarGear.FE_SMELT, player)) {
                    event.drops.clear();
                    event.drops.addAll(processed);
                    if (!event.world.isRemote) {
                        Sparks.burst(
                            event.world,
                            SparkKind.FLAME,
                            event.x + 0.5D,
                            event.y + 0.5D,
                            event.z + 0.5D,
                            4,
                            0.2D,
                            0.2D,
                            0.2D,
                            0.01D);
                    }
                    int whole = (int) xp;
                    if (event.world.rand.nextFloat() < xp - whole) {
                        whole++;
                    }
                    if (whole > 0 && !event.world.isRemote) {
                        event.world.spawnEntityInWorld(
                            new EntityXPOrb(event.world, event.x + 0.5D, event.y + 0.5D, event.z + 0.5D, whole));
                    }
                }
            }
            if (!event.drops.isEmpty() && StellarGear.active(stack, GearEffect.NETWORK)
                && StellarGear.hasEnergy(stack, StellarGear.FE_NETWORK)) {
                io.github.miguelsilvaporto.sccport.storage.NetworkView view = GearLink
                    .view(player, stack, io.github.miguelsilvaporto.sccport.security.SccSecurity.Right.PUT);
                if (view != null) {
                    int moved = GearNetworkDrops.insertInto(view, event.drops);
                    if (moved > 0) {
                        StellarGear.use(stack, StellarGear.FE_NETWORK, player);
                        if (!event.world.isRemote) {
                            Sparks.burst(
                                event.world,
                                SparkKind.ELECTRIC_SPARK,
                                event.x + 0.5D,
                                event.y + 0.5D,
                                event.z + 0.5D,
                                3,
                                0.2D,
                                0.2D,
                                0.2D,
                                0.05D);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // A block of another mod that throws must never take the server down.
        }
    }

    /** Matches the 1.7.3 tag scc:stellar_trash (cobblestone, dirt, netherrack, gravel, granite/diorite/andesite). */
    static boolean isTrash(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        return isTrash(
            stack.getItem(),
            stack.getItemDamage(),
            Item.getItemFromBlock(Blocks.cobblestone),
            Item.getItemFromBlock(Blocks.dirt),
            Item.getItemFromBlock(Blocks.netherrack),
            Item.getItemFromBlock(Blocks.gravel),
            Item.getItemFromBlock(Blocks.stone));
    }

    static boolean isTrash(Item item, int metadata, Item cobblestone, Item dirt, Item netherrack, Item gravel,
        Item stone) {
        if (item == null) {
            return false;
        }
        if (item == cobblestone || item == dirt || item == netherrack || item == gravel) {
            return true;
        }
        if (item == stone) {
            int meta = metadata & 7;
            return meta == 1 || meta == 3 || meta == 5;
        }
        return false;
    }

    /**
     * Matches the 1.7.3 tag scc:stellar_autosmelt: ores, raw materials and sands.
     * 1.7.10 has no raw-material items, so ore blocks and sand are the applicable parts.
     */
    static boolean isAutosmelt(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        net.minecraft.block.Block block = net.minecraft.block.Block.getBlockFromItem(stack.getItem());
        return block instanceof BlockOre || block == Blocks.sand;
    }

    @SubscribeEvent
    public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        EntityPlayer player = event.entityPlayer;
        if (player == null || event.block == null) {
            return;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        float speed = event.newSpeed;
        if (stack != null && stack.getItem() instanceof StellarDrillItem && StellarGear.energy(stack) > 0) {
            boolean effective;
            if (event.y >= 0) {
                effective = GearMining.canHarvest(event.entityPlayer.worldObj, event.x, event.y, event.z, stack);
            } else {
                effective = ForgeHooks.isToolEffective(stack, event.block, event.metadata)
                    || (StellarGear.hasOmni(stack) && event.block.getHarvestTool(event.metadata) != null);
            }
            int level = GearModules.level(stack, StellarModule.EFFICIENCY, player);
            if (level > 0 && effective) {
                speed += level * level + 1;
            }
            if (effective && StellarGear.active(stack, GearEffect.PLASMA_CUTTER)) {
                float hardness;
                try {
                    hardness = event.y >= 0 ? event.block.getBlockHardness(player.worldObj, event.x, event.y, event.z)
                        : event.block.getBlockHardness(null, 0, 0, 0);
                } catch (Throwable ignored) {
                    hardness = 0.0F;
                }
                if (hardness > 1.5F) {
                    speed *= Math.min(40.0F, hardness / 1.5F);
                }
            }
            if (StellarGear.active(stack, GearEffect.SUNPOWER) && sunny(player)) {
                speed *= 2.0F;
            }
        }
        if (!player.onGround && GearProtection.fullSingularitySet(player.inventory.armorInventory)) {
            speed *= 5.0F;
        }
        event.newSpeed = speed;
    }

    public static boolean sunny(EntityPlayer player) {
        return player.worldObj.isDaytime() && !player.worldObj.isRaining()
            && player.worldObj.canBlockSeeTheSky(
                MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posY + player.getEyeHeight()),
                MathHelper.floor_double(player.posZ));
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        EntityPlayer player = event.entityPlayer;
        if (player == null || player.worldObj.isRemote) {
            return;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack != null && stack.getItem() instanceof StellarBladeItem) {
            double distance = player.getDistanceToEntity(event.target);
            if (distance > 3.0D + event.target.width / 2.0D) {
                event.setCanceled(true);
                return;
            }
            if (!player.worldObj.isRemote && StellarGear.energy(stack) > 0) {
                if (event.target instanceof EntityLivingBase && BladeAbilities.isFoe(player, event.target)) {
                    BladeAbilities.gravity(player, stack, (EntityLivingBase) event.target);
                }
                BladeAbilities.sickle(player, stack, event.target);
            }
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        if (event.source == null || !(event.source.getEntity() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.source.getEntity();
        if (player.worldObj.isRemote) {
            return;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack != null && stack.getItem() instanceof StellarBladeItem
            && StellarGear.energy(stack) > 0
            && StellarGear.active(stack, GearEffect.RED_HARVEST)) {
            player.heal(1.0F);
        }
    }

    @SubscribeEvent
    public void onHurt(LivingHurtEvent event) {
        if (event.source == null) {
            return;
        }
        Entity attacker = event.source.getEntity();
        if (attacker instanceof EntityPlayer && !attacker.worldObj.isRemote
            && event.source.getSourceOfDamage() == attacker
            && event.entityLiving != attacker) {
            EntityPlayer player = (EntityPlayer) attacker;
            ItemStack stack = player.getCurrentEquippedItem();
            if (stack != null && stack.getItem() instanceof StellarBladeItem && StellarGear.energy(stack) <= 0) {
                event.ammount *= 0.5F;
            }
        }
    }

    public static boolean trySunFlash(EntityPlayer player, ItemStack stack) {
        return BladeAbilities.flash(player, stack);
    }

    static boolean isFoe(EntityPlayer player, Entity entity) {
        return BladeAbilities.isFoe(player, entity);
    }
}
