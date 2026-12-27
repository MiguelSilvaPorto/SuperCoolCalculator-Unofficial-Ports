package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.world.BlockEvent;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import sun.misc.Unsafe;

/** Module effects, Fortune/Looting hooks and attribute cleanup against the original values. */
class GearModuleEffectsTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class FakeWorld extends World {

        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.isRemote = false;
                world.rand = new Random(1L) {

                    @Override
                    public float nextFloat() {
                        return 0.0F;
                    }
                };
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }

        @Override
        public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {}
    }

    private static void setField(Class<?> type, Object target, String name, Object value) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("field " + name, e);
        }
    }

    private static final class EffectPlayer extends net.minecraft.entity.player.EntityPlayer {

        private EffectPlayer() {
            super(null, null);
        }

        @Override
        public net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            return new net.minecraft.util.ChunkCoordinates(0, 64, 0);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return false;
        }

        @Override
        public void addChatMessage(net.minecraft.util.IChatComponent message) {}
    }

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.entity.player.EntityPlayer> T init(T player, FakeWorld world) {
        player.worldObj = world;
        player.inventory = new InventoryPlayer(player);
        player.capabilities = new PlayerCapabilities();
        player.stepHeight = 0.5F;
        setField(Entity.class, player, "entityUniqueID", UUID.randomUUID());
        DataWatcher watcher = new DataWatcher(player);
        watcher.addObject(0, Byte.valueOf((byte) 0));
        watcher.addObject(1, Short.valueOf((short) 300));
        watcher.addObject(6, Float.valueOf(20.0F));
        watcher.addObject(7, Integer.valueOf(0));
        watcher.addObject(8, Byte.valueOf((byte) 0));
        watcher.addObject(9, Byte.valueOf((byte) 0));
        setField(Entity.class, player, "dataWatcher", watcher);
        setField(EntityLivingBase.class, player, "activePotionsMap", new HashMap<Integer, PotionEffect>());
        player.getAttributeMap()
            .registerAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(20.0D);
        player.getAttributeMap()
            .registerAttribute(SharedMonsterAttributes.movementSpeed)
            .setBaseValue(0.1D);
        return player;
    }

    private static EntityPlayerMP player(FakeWorld world) {
        try {
            return init((EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class), world);
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static EffectPlayer effectPlayer(FakeWorld world) {
        try {
            return init((EffectPlayer) UNSAFE.allocateInstance(EffectPlayer.class), world);
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static EntityZombie zombie(FakeWorld world) {
        try {
            EntityZombie zombie = (EntityZombie) UNSAFE.allocateInstance(EntityZombie.class);
            zombie.worldObj = world;
            return zombie;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ItemStack gear(StellarGearItem item, int tier, StellarModule... modules) {
        ItemStack stack = new ItemStack((Item) item, 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        for (StellarModule module : modules) {
            assertTrue(GearModules.install(stack, module));
        }
        return stack;
    }

    private static ItemStack drill(int tier) {
        return gear(new StellarDrillItem(), tier);
    }

    private static ItemStack blade(int tier) {
        return gear(new StellarBladeItem(), tier);
    }

    @Test
    void vitalityAndSpeedFollowGearEnergyAndNeverPileUp() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack chest = gear(
            new StellarExoItem(GearEffect.Kind.EXO_CHEST),
            5,
            StellarModule.VITALITY,
            StellarModule.VITALITY);
        ItemStack legs = gear(
            new StellarExoItem(GearEffect.Kind.EXO_LEGS),
            5,
            StellarModule.SPEED,
            StellarModule.SPEED);
        player.inventory.armorInventory[2] = chest;
        player.inventory.armorInventory[1] = legs;

        ModuleEvents.attributes(player);
        ModuleEvents.attributes(player);
        ModuleEvents.attributes(player);
        assertEquals(28.0F, player.getMaxHealth(), 0.001F, "two Vitality levels add eight HP once");
        IAttributeInstance health = player.getEntityAttribute(SharedMonsterAttributes.maxHealth);
        IAttributeInstance speed = player.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        assertEquals(
            1,
            health.func_111122_c()
                .size(),
            "same UUID is not stacked again");
        assertEquals(
            1,
            speed.func_111122_c()
                .size());
        assertEquals(0.13D, speed.getAttributeValue(), 0.0001D, "two Speed levels add 30% of base");

        new ModuleEvents().onPlayerLoggedIn(new PlayerLoggedInEvent(player));
        new ModuleEvents().onPlayerRespawn(new PlayerRespawnEvent(player));
        new ModuleEvents().onPlayerChangedDimension(new PlayerChangedDimensionEvent(player, 0, 1));
        assertEquals(
            1,
            health.func_111122_c()
                .size());
        assertEquals(28.0F, player.getMaxHealth(), 0.001F);

        player.inventory.armorInventory[2] = null;
        StellarGear.setEnergy(legs, 0);
        ModuleEvents.attributes(player);
        assertEquals(20.0F, player.getMaxHealth(), 0.001F, "empty or missing gear removes Vitality");
        assertTrue(
            health.func_111122_c()
                .isEmpty());
        assertEquals(0.1D, speed.getAttributeValue(), 0.0001D, "empty gear removes Speed");
        assertTrue(
            speed.func_111122_c()
                .isEmpty());

        player.inventory.armorInventory[2] = chest;
        StellarGear.setEnergy(legs, StellarGear.CAPACITY[5]);
        ModuleEvents.attributes(player);
        ModuleEvents.clearAttributes(player);
        assertEquals(20.0F, player.getMaxHealth(), 0.001F);
        assertTrue(
            health.func_111122_c()
                .isEmpty());
        assertTrue(
            speed.func_111122_c()
                .isEmpty());

        ModuleEvents.attributes(player);
        new ModuleEvents().onLivingDeath(new LivingDeathEvent(player, DamageSource.generic));
        assertEquals(20.0F, player.getMaxHealth(), 0.001F, "death removes the attributes");
        assertTrue(
            health.func_111122_c()
                .isEmpty());
    }

    @Test
    void stepAssistSetsFullBlockStepAndRestoresSneakOrEmptyEnergy() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack boots = gear(new StellarExoItem(GearEffect.Kind.EXO_BOOTS), 5, StellarModule.STEP_ASSIST);
        player.inventory.armorInventory[0] = boots;
        player.stepHeight = 0.5F;

        ModuleEvents.stepAssist(player);
        assertEquals(1.0F, player.stepHeight, 0.001F);
        player.setSneaking(true);
        ModuleEvents.stepAssist(player);
        assertEquals(0.5F, player.stepHeight, 0.001F);
        player.setSneaking(false);
        ModuleEvents.stepAssist(player);
        assertEquals(1.0F, player.stepHeight, 0.001F);
        StellarGear.setEnergy(boots, 0);
        ModuleEvents.stepAssist(player);
        assertEquals(0.5F, player.stepHeight, 0.001F);
        StellarGear.setEnergy(boots, StellarGear.CAPACITY[5]);
        ModuleEvents.stepAssist(player);
        ModuleEvents.clearAttributes(player);
        assertEquals(0.5F, player.stepHeight, 0.001F, "logout/death/dimension cleanup restores step height");
    }

    @Test
    void jumpAndFallUseTwoLevelsOfTheModuleValues() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack legs = gear(new StellarExoItem(GearEffect.Kind.EXO_LEGS), 5, StellarModule.JUMP, StellarModule.JUMP);
        player.inventory.armorInventory[1] = legs;
        ModuleEvents events = new ModuleEvents();

        player.motionY = 0.42D;
        events.onJump(new LivingJumpEvent(player));
        assertEquals(0.62D, player.motionY, 0.0001D);
        assertEquals(StellarGear.CAPACITY[5] - 40, StellarGear.energy(legs));

        LivingFallEvent fall = new LivingFallEvent(player, 20.0F);
        events.onFall(fall);
        assertEquals(16.0F, fall.distance, 0.001F);

        StellarGear.setEnergy(legs, 0);
        player.motionY = 0.42D;
        events.onJump(new LivingJumpEvent(player));
        assertEquals(0.42D, player.motionY, 0.0001D);
        LivingFallEvent noEnergy = new LivingFallEvent(player, 20.0F);
        events.onFall(noEnergy);
        assertEquals(20.0F, noEnergy.distance, 0.001F);
    }

    @Test
    void regenerationAddsThePotionWhileHurtPaysAndCleansOnlyItsOwnEffect() {
        FakeWorld world = FakeWorld.create();
        EffectPlayer player = effectPlayer(world);
        ItemStack chest = gear(
            new StellarExoItem(GearEffect.Kind.EXO_CHEST),
            5,
            StellarModule.REGENERATION,
            StellarModule.REGENERATION);
        player.inventory.armorInventory[2] = chest;
        player.setHealth(10.0F);

        ModuleEvents.regeneration(player, 20);
        PotionEffect effect = player.getActivePotionEffect(Potion.regeneration);
        assertNotNull(effect);
        assertEquals(1, effect.getAmplifier());
        assertEquals(60, effect.getDuration());
        assertEquals(StellarGear.CAPACITY[5] - 120, StellarGear.energy(chest));

        StellarGear.setEnergy(chest, 0);
        ModuleEvents.regeneration(player, 40);
        assertNull(player.getActivePotionEffect(Potion.regeneration), "empty energy clears our own regen");

        // A player's own regeneration is left alone when the module is off.
        PotionEffect own = new PotionEffect(Potion.regeneration.id, 200, 2, false);
        player.addPotionEffect(own);
        ModuleEvents.regeneration(player, 60);
        assertNotNull(player.getActivePotionEffect(Potion.regeneration));
        assertEquals(0, GearModules.level(chest, StellarModule.REGENERATION));
    }

    @Test
    void sharpnessCriticalAndFortuneUseTheOriginalModuleValues() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack blade = gear(
            new StellarBladeItem(),
            5,
            StellarModule.SHARPNESS,
            StellarModule.SHARPNESS,
            StellarModule.CRITICAL,
            StellarModule.CRITICAL,
            StellarModule.CRITICAL);
        player.inventory.mainInventory[0] = blade;
        player.inventory.currentItem = 0;
        EntityZombie target = zombie(world);
        int before = StellarGear.energy(blade);
        LivingHurtEvent hurt = new LivingHurtEvent(target, DamageSource.causePlayerDamage(player), 10.0F);
        new ModuleEvents().onHurt(hurt);
        assertEquals(22.5F, hurt.ammount, 0.001F, "10 + 5 sharpness, then 45% critical at 1.5x");
        assertEquals(before - 100, StellarGear.energy(blade), "sharpness 50 + critical 50");

        ItemStack drillLow = drill(0);
        assertTrue(GearModules.install(drillLow, StellarModule.FORTUNE));
        player.inventory.mainInventory[0] = drillLow;
        FortuneBlock block = new FortuneBlock();
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        BlockEvent.HarvestDropsEvent event = new BlockEvent.HarvestDropsEvent(
            0,
            64,
            0,
            world,
            block,
            0,
            0,
            1.0F,
            drops,
            player,
            false);
        new GearEvents().onHarvestDrops(event);
        assertEquals(1, block.observedFortune, "Fortune works before Silk/Fortune is unlocked");
        assertEquals(1, event.drops.size());
        assertEquals(2, event.drops.get(0).stackSize);
    }

    @Test
    void virtualSilkRestSFortuneModuleAndFortuneSwitchAllowsAtLeastThree() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack drill = drill(5);
        assertTrue(GearModules.install(drill, StellarModule.FORTUNE));
        player.inventory.mainInventory[0] = drill;
        player.inventory.currentItem = 0;
        FortuneBlock block = new FortuneBlock();

        StellarGear.setMode(drill, 0);
        BlockEvent.HarvestDropsEvent silk = new BlockEvent.HarvestDropsEvent(
            0,
            64,
            0,
            world,
            block,
            0,
            0,
            1.0F,
            new ArrayList<ItemStack>(),
            player,
            false);
        new GearEvents().onHarvestDrops(silk);
        assertEquals(-1, block.observedFortune, "virtual Silk Touch must not roll Fortune");

        StellarGear.setMode(drill, StellarGear.MODE_FORTUNE);
        BlockEvent.HarvestDropsEvent fortune = new BlockEvent.HarvestDropsEvent(
            0,
            64,
            0,
            world,
            block,
            0,
            0,
            1.0F,
            new ArrayList<ItemStack>(),
            player,
            false);
        new GearEvents().onHarvestDrops(fortune);
        assertEquals(3, block.observedFortune);
        assertEquals(4, fortune.drops.get(0).stackSize);
    }

    @Test
    void lootingBoostChangesOnlyTheVanillaEnchantmentDuringTheDropRoll() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack blade = gear(new StellarBladeItem(), 5, StellarModule.LOOTING, StellarModule.LOOTING);
        player.inventory.mainInventory[0] = blade;
        player.inventory.currentItem = 0;
        assertEquals(3, GearLooting.desired(blade, GearEffect.RED_HARVEST), "Looting II + Red Harvest +1");
        GearLooting.Boost boost = GearLooting.raise(blade, 3);
        assertNotNull(boost);
        assertEquals(3, EnchantmentHelper.getLootingModifier(player));
        assertEquals(StellarGear.CAPACITY[5], StellarGear.energy(blade));
        assertEquals(2, GearModules.count(blade, StellarModule.LOOTING));
        GearLooting.restore(boost);
        assertEquals(0, EnchantmentHelper.getLootingModifier(player));
        assertEquals(StellarGear.CAPACITY[5], StellarGear.energy(blade));
        assertEquals(2, GearModules.count(blade, StellarModule.LOOTING));

        boostExistingEnchantmentIsRestored(blade);

        ItemStack bow = gear(new StellarBowItem(), 5, StellarModule.LOOTING);
        assertEquals(2, GearLooting.desired(bow, GearEffect.EMBER_SHOT), "Looting I + Ember Shot +1");
        StellarGear.setOff(bow, 1 << GearEffect.EMBER_SHOT.ordinal());
        assertEquals(1, GearLooting.desired(bow, GearEffect.EMBER_SHOT), "bonus needs Ember Shot active");
    }

    private static void boostExistingEnchantmentIsRestored(ItemStack stack) {
        NBTTagCompound root = stack.getTagCompound() == null ? new NBTTagCompound() : stack.getTagCompound();
        NBTTagList ench = new NBTTagList();
        NBTTagCompound looting = new NBTTagCompound();
        looting.setShort("id", (short) Enchantment.looting.effectId);
        looting.setShort("lvl", (short) 1);
        ench.appendTag(looting);
        NBTTagCompound sharpness = new NBTTagCompound();
        sharpness.setShort("id", (short) Enchantment.sharpness.effectId);
        sharpness.setShort("lvl", (short) 2);
        ench.appendTag(sharpness);
        root.setTag("ench", ench);
        stack.setTagCompound(root);
        GearLooting.Boost boost = GearLooting.raise(stack, 3);
        assertNotNull(boost);
        assertEquals(3, EnchantmentHelper.getEnchantmentLevel(Enchantment.looting.effectId, stack));
        assertEquals(2, EnchantmentHelper.getEnchantmentLevel(Enchantment.sharpness.effectId, stack));
        GearLooting.restore(boost);
        assertEquals(1, EnchantmentHelper.getEnchantmentLevel(Enchantment.looting.effectId, stack));
        assertEquals(2, EnchantmentHelper.getEnchantmentLevel(Enchantment.sharpness.effectId, stack));
    }

    @Test
    void livingDeathBoostsLootingAndLivingDropsRestoresTheItem() {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = player(world);
        ItemStack blade = gear(new StellarBladeItem(), 5, StellarModule.LOOTING);
        player.inventory.mainInventory[0] = blade;
        player.inventory.currentItem = 0;
        EntityZombie victim = zombie(world);
        DamageSource source = DamageSource.causePlayerDamage(player);

        ModuleEvents events = new ModuleEvents();
        events.onLivingDeath(new LivingDeathEvent(victim, source));
        assertEquals(2, EnchantmentHelper.getLootingModifier(player), "Looting I + Red Harvest +1");
        LivingDropsEvent drops = new LivingDropsEvent(victim, source, new ArrayList<EntityItem>(), 2, true, 0);
        events.onLivingDrops(drops);
        assertEquals(0, EnchantmentHelper.getLootingModifier(player), "original NBT is restored");
        assertEquals(1, GearModules.count(blade, StellarModule.LOOTING));

        // If another mod cancels the death after us, the next server tick restores the stack.
        events.onLivingDeath(new LivingDeathEvent(victim, source));
        assertEquals(2, EnchantmentHelper.getLootingModifier(player));
        ModuleEvents.flushLooting();
        assertEquals(0, EnchantmentHelper.getLootingModifier(player));
    }

    @Test
    void trashFilterMatchesOnlyTheOriginalTagItemsAndVariants() {
        Item cobblestone = new Item();
        Item dirt = new Item();
        Item netherrack = new Item();
        Item gravel = new Item();
        Item stone = new Item();
        Item other = new Item();
        assertTrue(GearEvents.isTrash(cobblestone, 0, cobblestone, dirt, netherrack, gravel, stone));
        assertTrue(GearEvents.isTrash(dirt, 0, cobblestone, dirt, netherrack, gravel, stone));
        assertTrue(GearEvents.isTrash(netherrack, 0, cobblestone, dirt, netherrack, gravel, stone));
        assertTrue(GearEvents.isTrash(gravel, 0, cobblestone, dirt, netherrack, gravel, stone));
        assertTrue(GearEvents.isTrash(stone, 1, cobblestone, dirt, netherrack, gravel, stone));
        assertTrue(GearEvents.isTrash(stone, 3, cobblestone, dirt, netherrack, gravel, stone));
        assertTrue(GearEvents.isTrash(stone, 5, cobblestone, dirt, netherrack, gravel, stone));
        assertFalse(GearEvents.isTrash(stone, 0, cobblestone, dirt, netherrack, gravel, stone));
        assertFalse(GearEvents.isTrash(other, 0, cobblestone, dirt, netherrack, gravel, stone));
        assertFalse(GearEvents.isTrash(null, 0, cobblestone, dirt, netherrack, gravel, stone));
    }

    private static final class FortuneBlock extends Block {

        int observedFortune = -1;

        private FortuneBlock() {
            super(Material.rock);
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
            observedFortune = fortune;
            ArrayList<ItemStack> list = new ArrayList<ItemStack>();
            list.add(new ItemStack(new Item(), 1, 0));
            list.get(0).stackSize = fortune + 1;
            return list;
        }

        @Override
        public boolean canSilkHarvest(World world, net.minecraft.entity.player.EntityPlayer player, int x, int y, int z,
            int metadata) {
            return true;
        }
    }
}
