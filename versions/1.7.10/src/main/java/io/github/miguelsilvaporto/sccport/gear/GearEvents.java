package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.BlockOre;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityGhast;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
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

/**
 * Drill mining, drops, blade combat and shared gear triggers adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), GearEvents.java, BladeAbilities.java.
 */
public class GearEvents {

    private static boolean busy;
    private static GearMining.Pos veinOrigin;
    private static final Map<UUID, Long> FLASH_READY = new HashMap<UUID, Long>();
    private static final long[] TIER_COLORS = { 0x8A6C0EL, 0xD24FBA, 0xF0B36C, 0x3F7FF2, 0xD8F3F4, 0xFFB018 };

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
        try {
            GearMining.breakInOrder(targets, new GearMining.HeldCheck() {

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
                    return mp.theItemInWorldManager.tryHarvestBlock(x, y, z);
                }
            }, baseCost);
        } catch (Throwable ignored) {
            // Never let a foreign block take down the server.
        } finally {
            busy = false;
            veinOrigin = null;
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
            if (GearModules.level(stack, StellarModule.TRASH_FILTER) > 0) {
                for (int i = event.drops.size() - 1; i >= 0; i--) {
                    ItemStack drop = event.drops.get(i);
                    if (drop != null && isTrash(drop)) {
                        event.drops.remove(i);
                    }
                }
            }
            boolean virtual = StellarGear.active(stack, GearEffect.SILK_FORTUNE);
            if (virtual && StellarGear.fortuneMode(stack)) {
                int level = Math.max(
                    Math.max(3, GearModules.moduleFortune(stack)),
                    GearModules.level(stack, StellarModule.FORTUNE));
                if (level > event.fortuneLevel || event.isSilkTouching) {
                    ArrayList<ItemStack> recomputed = event.block
                        .getDrops(event.world, event.x, event.y, event.z, event.blockMetadata, level);
                    event.drops.clear();
                    event.drops.addAll(recomputed);
                }
            } else if (virtual) {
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
        } catch (Throwable ignored) {
            // A block of another mod that throws must never take the server down.
        }
    }

    /** Matches the 1.7.3 tag scc:stellar_trash (cobblestone, dirt, netherrack, gravel, granite/diorite/andesite). */
    static boolean isTrash(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        Item item = stack.getItem();
        if (item == Item.getItemFromBlock(Blocks.cobblestone) || item == Item.getItemFromBlock(Blocks.dirt)
            || item == Item.getItemFromBlock(Blocks.netherrack)
            || item == Item.getItemFromBlock(Blocks.gravel)) {
            return true;
        }
        if (item == Item.getItemFromBlock(Blocks.stone)) {
            int meta = stack.getItemDamage() & 7;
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
            int level = GearModules.level(stack, StellarModule.EFFICIENCY);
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
            if (StellarGear.energy(stack) > 0 && StellarGear.active(stack, GearEffect.RED_HARVEST)
                && event.target instanceof EntityLivingBase) {
                // The Looting +1 is applied in the drops hook when available; healing is on death.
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
        if (player == null || stack == null || !StellarGear.active(stack, GearEffect.SUN_FLASH)) {
            return false;
        }
        World world = player.worldObj;
        long now = world.getTotalWorldTime();
        Long ready = FLASH_READY.get(player.getUniqueID());
        if (ready != null && ready > now) {
            return false;
        }
        if (!StellarGear.hasEnergy(stack, StellarGear.FE_FLASH)) {
            return false;
        }
        if (!StellarGear.use(stack, StellarGear.FE_FLASH, player)) {
            return false;
        }
        long cooldown = player.capabilities.isCreativeMode ? 40 : StellarGear.CD_FLASH;
        FLASH_READY.put(player.getUniqueID(), now + cooldown);
        if (world.isRemote) {
            return true;
        }
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLookVec();
        look.normalize();
        double range = 8.0D;
        double cos = Math.cos(Math.toRadians(50.0D));
        List<?> entities = world
            .getEntitiesWithinAABB(EntityLivingBase.class, player.boundingBox.expand(range, range, range));
        for (Object object : entities) {
            if (!(object instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase target = (EntityLivingBase) object;
            if (target == player || !target.isEntityAlive() || !isFoe(player, target)) {
                continue;
            }
            Vec3 delta = Vec3.createVectorHelper(
                target.posX - eye.xCoord,
                target.posY + target.getEyeHeight() - eye.yCoord,
                target.posZ - eye.zCoord);
            double length = delta.lengthVector();
            if (length > range || length < 0.01D) {
                continue;
            }
            if (delta.normalize()
                .dotProduct(look) < cos) {
                continue;
            }
            if (!player.canEntityBeSeen(target)) {
                continue;
            }
            if (target instanceof EntityDragon || target instanceof EntityWither) {
                target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 20, 0));
            } else {
                target.addPotionEffect(new PotionEffect(Potion.blindness.id, 60, 0));
                target.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 60, 1));
                if (target instanceof EntityLiving) {
                    EntityLiving living = (EntityLiving) target;
                    living.setAttackTarget(null);
                    living.getNavigator()
                        .clearPathEntity();
                }
            }
        }
        world.playSoundEffect(player.posX, player.posY, player.posZ, "random.explode", 0.35F, 1.8F);
        return true;
    }

    static boolean isFoe(EntityPlayer player, Entity entity) {
        if (entity == null || entity == player || !(entity instanceof EntityLivingBase)) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) entity;
        if (!living.isEntityAlive() || living instanceof EntityPlayer) {
            return false;
        }
        if (living instanceof EntityMob || living instanceof EntitySlime
            || living instanceof EntityGhast
            || living instanceof EntityDragon
            || living instanceof EntityWither) {
            return true;
        }
        if (living instanceof EntityLiving && ((EntityLiving) living).getAttackTarget() == player) {
            return true;
        }
        return false;
    }
}
