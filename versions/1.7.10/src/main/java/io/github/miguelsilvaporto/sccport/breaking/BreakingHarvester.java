/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Non-"Fake"-named placeholder player used only to ask 1.7.10 blocks for their real drops.
 * Its class name deliberately avoids "Fake": GregTech's GTUtility.isRealPlayer checks for that
 * substring before passing Fortune to its ore drops.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.FoodStats;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.IExtendedEntityProperties;

import com.mojang.authlib.GameProfile;

import sun.misc.Unsafe;

/** A silent survival player holding the simulation tool copy, never added to the real world. */
public final class BreakingHarvester extends EntityPlayer {

    private static final UUID ID = UUID.nameUUIDFromBytes("scc:breaking_calculator".getBytes(StandardCharsets.UTF_8));
    private static final GameProfile PROFILE = new GameProfile(ID, "[SCC] Breaking");
    private static volatile boolean normalConstructorFailed;

    /**
     * Only for the way without a constructor. The field is found by its type: its name in a real game is not
     * {@code boundingBox}, and looking for that name kept every Breaking Calculator from working.
     */
    private static final class Raw {

        static final Unsafe UNSAFE;
        static final long BOUNDING_BOX_OFFSET;

        static {
            try {
                Field field = Unsafe.class.getDeclaredField("theUnsafe");
                field.setAccessible(true);
                UNSAFE = (Unsafe) field.get(null);
                Field box = null;
                for (Field each : Entity.class.getDeclaredFields()) {
                    if (each.getType() == AxisAlignedBB.class && !Modifier.isStatic(each.getModifiers())) {
                        box = each;
                        break;
                    }
                }
                if (box == null) {
                    throw new NoSuchFieldException("bounding box of Entity");
                }
                BOUNDING_BOX_OFFSET = UNSAFE.objectFieldOffset(box);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    public BreakingHarvester(World world) {
        super(world, PROFILE);
        this.capabilities.isCreativeMode = false;
        this.capabilities.allowFlying = false;
        this.capabilities.disableDamage = false;
        this.inventory.currentItem = 0;
        setPosition(0.5D, 65.0D, 0.5D);
    }

    /**
     * Creates the simulation player. In a running game the normal EntityPlayer constructor is used;
     * in headless unit tests vanilla item static initialization is unavailable, so the state needed
     * by block drop hooks is allocated directly.
     */
    public static BreakingHarvester create(World world) {
        // Blocks.air stays null until Minecraft Bootstrap runs; only take the normal EntityPlayer
        // constructor in a bootstrapped game so headless tests never poison CraftingManager.
        if (!normalConstructorFailed && Blocks.air != null) {
            try {
                return new BreakingHarvester(world);
            } catch (Throwable ignored) {
                normalConstructorFailed = true;
            }
        }
        return unsafeCreate(world);
    }

    private static BreakingHarvester unsafeCreate(World world) {
        try {
            BreakingHarvester harvester = (BreakingHarvester) Raw.UNSAFE.allocateInstance(BreakingHarvester.class);
            harvester.worldObj = world;
            harvester.dimension = world == null || world.provider == null ? 0 : world.provider.dimensionId;
            harvester.width = 0.6F;
            harvester.height = 1.8F;
            harvester.yOffset = 1.62F;
            harvester.ySize = 0.0F;
            harvester.eyeHeight = 1.62F;
            harvester.rand = new Random();
            harvester.entityUniqueID = ID;
            harvester.inventory = new InventoryPlayer(harvester);
            harvester.inventory.currentItem = 0;
            harvester.capabilities = new PlayerCapabilities();
            harvester.capabilities.isCreativeMode = false;
            harvester.capabilities.allowFlying = false;
            harvester.capabilities.disableDamage = false;
            harvester.foodStats = new FoodStats();
            harvester.dataWatcher = new DataWatcher(harvester);
            harvester.dataWatcher.addObject(0, Byte.valueOf((byte) 0));
            harvester.dataWatcher.addObject(1, Short.valueOf((short) 300));
            harvester.dataWatcher.addObject(6, Float.valueOf(20.0F));
            harvester.dataWatcher.addObject(7, Integer.valueOf(0));
            harvester.dataWatcher.addObject(8, Byte.valueOf((byte) 0));
            harvester.dataWatcher.addObject(9, Byte.valueOf((byte) 0));
            harvester.dataWatcher.addObject(16, Byte.valueOf((byte) 0));
            harvester.dataWatcher.addObject(17, Float.valueOf(0.0F));
            harvester.dataWatcher.addObject(18, Integer.valueOf(0));
            harvester.extendedProperties = new HashMap<String, IExtendedEntityProperties>();
            Raw.UNSAFE.putObject(
                harvester,
                Raw.BOUNDING_BOX_OFFSET,
                AxisAlignedBB.getBoundingBox(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D));
            harvester.setPosition(0.5D, 65.0D, 0.5D);
            return harvester;
        } catch (Throwable error) {
            throw new IllegalStateException("Could not allocate the breaking calculator harvester", error);
        }
    }

    @Override
    public GameProfile getGameProfile() {
        return PROFILE;
    }

    @Override
    public String getDisplayName() {
        return PROFILE.getName();
    }

    @Override
    public UUID getUniqueID() {
        return ID;
    }

    public void setSimulationTool(ItemStack tool) {
        this.inventory.mainInventory[0] = tool == null ? null : tool.copy();
        this.inventory.currentItem = 0;
    }

    public void reset() {
        this.inventory.mainInventory[0] = null;
        this.capabilities.isCreativeMode = false;
        this.capabilities.allowFlying = false;
        this.capabilities.disableDamage = false;
        this.addedToChunk = false;
        this.worldObj = worldObj;
    }

    @Override
    public void addStat(net.minecraft.stats.StatBase stat, int amount) {
        // No scoreboard in the simulation world.
    }

    @Override
    public void addExhaustion(float amount) {
        // No food stats involved in the simulation world.
    }

    @Override
    public void addChatMessage(net.minecraft.util.IChatComponent component) {
        // The placeholder player has no chat UI.
    }

    @Override
    public String getCommandSenderName() {
        return StatCollector.translateToLocal("scc.breaking.harvester");
    }

    @Override
    public void onUpdate() {
        // The harvester is never ticked.
    }

    @Override
    public boolean canCommandSenderUseCommand(int permissionLevel, String commandName) {
        return false;
    }

    @Override
    public net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
        return new net.minecraft.util.ChunkCoordinates(
            net.minecraft.util.MathHelper.floor_double(posX),
            net.minecraft.util.MathHelper.floor_double(posY),
            net.minecraft.util.MathHelper.floor_double(posZ));
    }
}
