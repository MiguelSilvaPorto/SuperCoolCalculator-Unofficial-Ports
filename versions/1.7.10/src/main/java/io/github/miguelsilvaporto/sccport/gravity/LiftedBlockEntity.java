/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The block a Gravity Gauntlet carries or has thrown,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), the FallingBlockEntity uses of gear/Gauntlet.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;

/**
 * An entity of our own: the falling block of 1.7.10 only tells the clients its place once a second, removes the block
 * itself a tick later and loses blocks that have no item. posY is the lower edge.
 */
public class LiftedBlockEntity extends Entity implements IEntityAdditionalSpawnData {

    private static final int HELD = 16;
    static final int MAX_AGE = 600;

    private Block block;
    private int meta;
    private int age;
    private List<ItemStack> drops = new ArrayList<ItemStack>();
    private UUID owner;
    private String ownerName = "";
    /** The chunk the protection mods allowed last. */
    private long allowedChunk;
    private boolean chunkAllowed;

    private int steps;
    private double targetX;
    private double targetY;
    private double targetZ;

    public LiftedBlockEntity(World world) {
        super(world);
        setSize(0.98F, 0.98F);
        preventEntitySpawning = true;
        // The picture runs ahead of the box while the player turns quickly; it must not vanish then.
        ignoreFrustumCheck = true;
    }

    LiftedBlockEntity(World world, int x, int y, int z, Block block, int meta, List<ItemStack> drops,
        EntityPlayer owner) {
        this(world);
        this.block = block;
        this.meta = meta;
        for (ItemStack each : drops) {
            this.drops.add(each.copy());
        }
        this.owner = owner == null ? null : owner.getUniqueID();
        this.ownerName = owner == null ? "" : owner.getCommandSenderName();
        setPosition(x + 0.5D, y, z + 0.5D);
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(HELD, Integer.valueOf(0));
    }

    /** Only while a player holds it; never saved, so it falls after a restart. */
    void setHolder(EntityPlayer holder) {
        dataWatcher.updateObject(HELD, Integer.valueOf(holder == null ? 0 : holder.getEntityId() + 1));
    }

    /** From now on it is placed in the name of the player who caught it. */
    void caughtBy(EntityPlayer player) {
        owner = player.getUniqueID();
        ownerName = player.getCommandSenderName();
        chunkAllowed = false;
        setHolder(player);
    }

    boolean held() {
        return dataWatcher.getWatchableObjectInt(HELD) != 0;
    }

    public Block block() {
        return block;
    }

    public int meta() {
        return meta;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return !isDead;
    }

    @Override
    public void onUpdate() {
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        if (worldObj.isRemote) {
            followServer();
            return;
        }
        if (block == null || block.getMaterial() == Material.air) {
            drop();
            return;
        }
        if (held()) {
            age = 0;
            return;
        }
        age++;
        motionY -= 0.04D;
        moveEntity(motionX, motionY, motionZ);
        motionX *= 0.98D;
        motionY *= 0.98D;
        motionZ *= 0.98D;
        int x = MathHelper.floor_double(posX);
        int y = MathHelper.floor_double(posY + 0.001D);
        int z = MathHelper.floor_double(posZ);
        if (!allowed(x, y, z, false)) {
            drop();
        } else if (onGround) {
            motionX *= 0.7D;
            motionZ *= 0.7D;
            motionY *= -0.5D;
            if (worldObj.getBlock(x, y, z) != Blocks.piston_extension) {
                land(x, y, z);
            }
        } else if (age > 100 && (y < 1 || y > 256) || age > MAX_AGE) {
            drop();
        }
    }

    private boolean allowed(int x, int y, int z, boolean exactly) {
        long chunk = (long) (x >> 4) << 32 | z >> 4 & 0xFFFFFFFFL;
        if (!exactly && chunkAllowed && chunk == allowedChunk) {
            return true;
        }
        chunkAllowed = GravityProtection.mayPlace(owner, ownerName, worldObj, x, y, z);
        allowedChunk = chunk;
        return chunkAllowed;
    }

    /**
     * Stands where it came down. When only an edge of it met something, it settles on that block, or slips off beside
     * it when there is no room on top. On a cable, a torch or another part of a block it breaks, as sand does.
     */
    private void land(int x, int y, int z) {
        boolean hangsOver = BlockFalling.func_149831_e(worldObj, x, y - 1, z);
        if (!hangsOver) {
            if (!place(x, y, z)) {
                drop();
            }
            return;
        }
        boolean whole = false;
        double best = Double.MAX_VALUE;
        int bestX = x;
        int bestZ = z;
        for (int cx = MathHelper.floor_double(boundingBox.minX); cx <= MathHelper
            .floor_double(boundingBox.maxX); cx++) {
            for (int cz = MathHelper.floor_double(boundingBox.minZ); cz <= MathHelper
                .floor_double(boundingBox.maxZ); cz++) {
                if (cx == x && cz == z || !worldObj.getBlock(cx, y - 1, cz)
                    .isNormalCube(worldObj, cx, y - 1, cz)) {
                    continue;
                }
                whole = true;
                double far = (cx + 0.5D - posX) * (cx + 0.5D - posX) + (cz + 0.5D - posZ) * (cz + 0.5D - posZ);
                if (far < best && fits(cx, y, cz)) {
                    best = far;
                    bestX = cx;
                    bestZ = cz;
                }
            }
        }
        if (best < Double.MAX_VALUE && place(bestX, y, bestZ)) {
            return;
        }
        if (whole && fits(x, y, z)) {
            // No room up there: over to the middle of the free column, and on down.
            setPosition(x + 0.5D, posY, z + 0.5D);
            motionX = 0.0D;
            motionZ = 0.0D;
            motionY = -0.04D;
            onGround = false;
            return;
        }
        drop();
    }

    private boolean fits(int x, int y, int z) {
        return worldObj.canPlaceEntityOnSide(block, x, y, z, true, 1, null, null);
    }

    private boolean place(int x, int y, int z) {
        if (!fits(x, y, z) || !allowed(x, y, z, true) || !worldObj.setBlock(x, y, z, block, meta, 3)) {
            return false;
        }
        setDead();
        if (block instanceof BlockFalling) {
            ((BlockFalling) block).func_149828_a(worldObj, x, y, z, meta);
        }
        return true;
    }

    private void drop() {
        if (isDead) {
            return;
        }
        setDead();
        for (ItemStack each : drops) {
            entityDropItem(each.copy(), 0.0F);
        }
        drops.clear();
    }

    /** The server moves it; the client smooths the steps and lets a held block follow the view without waiting. */
    private void followServer() {
        if (held()) {
            Entity holder = worldObj.getEntityByID(dataWatcher.getWatchableObjectInt(HELD) - 1);
            if (holder instanceof EntityPlayer) {
                Gauntlet.carry(this, (EntityPlayer) holder);
                return;
            }
        }
        if (steps > 0) {
            setPosition(
                posX + (targetX - posX) / steps,
                posY + (targetY - posY) / steps,
                posZ + (targetZ - posZ) / steps);
            steps--;
        }
    }

    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
        targetX = x;
        targetY = y;
        targetZ = z;
        steps = 2;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (block != null) {
            tag.setString("Block", String.valueOf(Block.blockRegistry.getNameForObject(block)));
        }
        tag.setByte("Meta", (byte) meta);
        tag.setInteger("BlockAge", age);
        if (owner != null) {
            tag.setString("BlockOwner", owner.toString());
            tag.setString("BlockOwnerName", ownerName);
        }
        NBTTagList list = new NBTTagList();
        for (ItemStack each : drops) {
            list.appendTag(each.writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("Drops", list);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        String name = tag.getString("Block");
        // getObject answers with air for a block of a mod that is gone; then its item form is dropped.
        block = name.isEmpty() || !Block.blockRegistry.containsKey(name) ? null
            : (Block) Block.blockRegistry.getObject(name);
        meta = tag.getByte("Meta") & 15;
        age = tag.getInteger("BlockAge");
        try {
            owner = tag.hasKey("BlockOwner") ? UUID.fromString(tag.getString("BlockOwner")) : null;
        } catch (IllegalArgumentException error) {
            owner = null;
        }
        ownerName = tag.getString("BlockOwnerName");
        drops.clear();
        NBTTagList list = tag.getTagList("Drops", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(i));
            if (stack != null) {
                drops.add(stack);
            }
        }
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeInt(Block.getIdFromBlock(block));
        buf.writeByte(meta);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        block = Block.getBlockById(buf.readInt());
        meta = buf.readByte() & 15;
    }
}
