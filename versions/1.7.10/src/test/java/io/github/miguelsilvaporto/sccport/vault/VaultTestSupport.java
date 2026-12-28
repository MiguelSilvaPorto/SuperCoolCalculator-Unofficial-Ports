package io.github.miguelsilvaporto.sccport.vault;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Helpers for vault tests: registered synthetic items and an in-memory network world. */
final class VaultTestSupport {

    private static final AtomicInteger NEXT_ITEM_ID = new AtomicInteger(27000);
    private static final AtomicInteger NEXT_ITEM_NAME = new AtomicInteger(1);
    private static boolean mappings;

    private VaultTestSupport() {}

    static synchronized void ensureTileMappings() {
        if (mappings) {
            return;
        }
        mappings = true;
        mapTile(TileEntityItemVault.class, "scc_vault_test_item");
        mapTile(TileEntityFluidVault.class, "scc_vault_test_fluid");
        mapTile(VaultTestFluidVault.class, "scc_vault_test_fluid_factory");
        mapTile(TileEntityEnergyVault.class, "scc_vault_test_energy_base");
        mapTile(RfEnergyBridge.tileClass(), "scc_vault_test_energy");
    }

    private static void mapTile(Class<? extends TileEntity> type, String id) {
        try {
            TileEntity.addMapping(type, id);
        } catch (IllegalArgumentException already) {
            // Another test class already mapped the same class in this JVM.
        }
    }

    static Item item(int maxStackSize) {
        Item item = new Item().setMaxStackSize(maxStackSize);
        int id = NEXT_ITEM_ID.getAndIncrement();
        registerForTests(item, id, "scc_vault_test:" + NEXT_ITEM_NAME.getAndIncrement());
        return item;
    }

    private static void registerForTests(Item item, int id, String name) {
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);

            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);

            Field inverseField = RegistryNamespaced.class.getDeclaredField("field_148758_b");
            inverseField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Item, String> inverse = (Map<Item, String>) inverseField.get(registry);
            inverse.put(item, name);

            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item", e);
        }
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage, String tagKey, int tagValue) {
        ItemStack stack = new ItemStack(item, count, damage);
        if (tagKey != null) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger(tagKey, tagValue);
            stack.stackTagCompound = tag;
        }
        return stack;
    }

    static final class FakeWorld implements StorageWorld {

        private static final class Position {

            final int x;
            final int y;
            final int z;

            Position(int x, int y, int z) {
                this.x = x;
                this.y = y;
                this.z = z;
            }

            @Override
            public boolean equals(Object obj) {
                if (!(obj instanceof Position)) {
                    return false;
                }
                Position other = (Position) obj;
                return x == other.x && y == other.y && z == other.z;
            }

            @Override
            public int hashCode() {
                return (x * 961 + y) * 31 + z;
            }
        }

        private final Map<Position, Block> blocks = new HashMap<Position, Block>();
        private final Map<Position, TileEntity> tiles = new HashMap<Position, TileEntity>();
        private final Map<Position, Integer> metadata = new HashMap<Position, Integer>();
        private final Set<Position> loaded = new HashSet<Position>();

        FakeWorld putBlock(int x, int y, int z, Block block, TileEntity tile) {
            Position pos = new Position(x, y, z);
            loaded.add(pos);
            blocks.put(pos, block);
            metadata.put(pos, Integer.valueOf(0));
            if (tile != null) {
                attach(tile, x, y, z, block);
                tiles.put(pos, tile);
            }
            return this;
        }

        private void attach(TileEntity tile, int x, int y, int z, Block block) {
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.blockType = block;
            tile.setWorldObj(null);
            tile.validate();
        }

        Block getBlockAt(int x, int y, int z) {
            return blocks.get(new Position(x, y, z));
        }

        <T extends TileEntityVaultStorage> T putVault(int x, int y, int z, VaultKind kind, StorageTier tier) {
            BlockVaultStorage block = VaultStorage.block(kind, tier);
            TileEntity tile = block.createNewTileEntity(null, 0);
            putBlock(x, y, z, block, tile);
            @SuppressWarnings("unchecked")
            T typed = (T) tile;
            return typed;
        }

        TileEntityCable putCable(int x, int y, int z) {
            BlockCable block = new BlockCable();
            TileEntityCable cable = new TileEntityCable(true);
            putBlock(x, y, z, block, cable);
            metadata.put(new Position(x, y, z), Integer.valueOf(BlockCable.META_CABLE));
            return cable;
        }

        FakeWorld setMetadata(int x, int y, int z, int meta) {
            metadata.put(new Position(x, y, z), Integer.valueOf(meta));
            return this;
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return loaded.contains(new Position(x, y, z));
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            Position pos = new Position(x, y, z);
            if (!loaded.contains(pos)) {
                throw new AssertionError("read unloaded " + x + "," + y + "," + z);
            }
            return tiles.get(pos);
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return null;
        }

        @Override
        public String getBlockName(int x, int y, int z) {
            Block block = blocks.get(new Position(x, y, z));
            return block == null ? null : block.getUnlocalizedName();
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            Position pos = new Position(x, y, z);
            if (!loaded.contains(pos)) {
                return false;
            }
            return NetworkBlocks.isNetworkBlock(blocks.get(pos));
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            Position pos = new Position(x, y, z);
            if (!loaded.contains(pos)) {
                return false;
            }
            Block block = blocks.get(pos);
            Integer meta = metadata.get(pos);
            return block instanceof BlockCable && meta != null && BlockCable.hasCable(meta.intValue());
        }

        @Override
        public Object worldKey() {
            return this;
        }
    }
}
