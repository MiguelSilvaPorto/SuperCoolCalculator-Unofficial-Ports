package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import sun.misc.Unsafe;

/** Breaking a storage block must leave the contents in its dropped item, never vanish with the tile entity. */
class VaultBlockDropsTest {

    private static final class Capture {

        static List<ItemStack> run(Block block, Runnable action) throws Exception {
            Method capture = Block.class.getDeclaredMethod("captureDrops", boolean.class);
            capture.setAccessible(true);
            capture.invoke(block, Boolean.TRUE);
            try {
                action.run();
                @SuppressWarnings("unchecked")
                List<ItemStack> result = new ArrayList<ItemStack>(
                    (List<ItemStack>) capture.invoke(block, Boolean.FALSE));
                return result;
            } catch (Exception e) {
                capture.invoke(block, Boolean.FALSE);
                throw e;
            }
        }
    }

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

    private static final int KINDS = 600;

    private static Object[] savedBlocks;
    private static Object[] savedItems;

    @SuppressWarnings("unchecked")
    private static Object[] snapshotRegistry(RegistryNamespaced registry) throws Exception {
        Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
        objectsField.setAccessible(true);
        Map<String, Object> objects = (Map<String, Object>) objectsField.get(registry);
        Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
        idMapField.setAccessible(true);
        ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
        Field idsField = ObjectIntIdentityMap.class.getDeclaredField("field_148749_a");
        idsField.setAccessible(true);
        Field listField = ObjectIntIdentityMap.class.getDeclaredField("field_148748_b");
        listField.setAccessible(true);
        return new Object[] { objects, new HashMap<String, Object>(objects), idMap, idsField,
            new IdentityHashMap<Object, Integer>((IdentityHashMap<Object, Integer>) idsField.get(idMap)), listField,
            new ArrayList<Object>((List<Object>) listField.get(idMap)) };
    }

    @SuppressWarnings("unchecked")
    private static void restoreRegistry(RegistryNamespaced registry, Object[] snapshot) throws Exception {
        Map<String, Object> objects = (Map<String, Object>) snapshot[0];
        objects.clear();
        objects.putAll((Map<String, Object>) snapshot[1]);
        ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) snapshot[2];
        Field idsField = (Field) snapshot[3];
        IdentityHashMap<Object, Integer> ids = (IdentityHashMap<Object, Integer>) idsField.get(idMap);
        ids.clear();
        ids.putAll((IdentityHashMap<Object, Integer>) snapshot[4]);
        Field listField = (Field) snapshot[5];
        List<Object> list = (List<Object>) listField.get(idMap);
        list.clear();
        list.addAll((List<Object>) snapshot[6]);
    }

    @SuppressWarnings("unchecked")
    private static void putRegistry(RegistryNamespaced registry, String name, int id, Object object) throws Exception {
        Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
        objectsField.setAccessible(true);
        ((Map<String, Object>) objectsField.get(registry)).put(name, object);
        Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
        idMapField.setAccessible(true);
        ((ObjectIntIdentityMap) idMapField.get(registry)).func_148746_a(object, id);
    }

    @BeforeAll
    static void mappings() throws Exception {
        VaultTestSupport.ensureTileMappings();
        savedBlocks = snapshotRegistry(Block.blockRegistry);
        savedItems = snapshotRegistry(Item.itemRegistry);
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY);
        if (Item.getItemFromBlock(block) == null) {
            int id = 28000;
            while (Block.blockRegistry.getObjectById(id) != null || Item.itemRegistry.getObjectById(id) != null) {
                id++;
            }
            String name = "scc_vault_test:item_singularity";
            putRegistry(Block.blockRegistry, name, id, block);
            putRegistry(Item.itemRegistry, name, id, new ItemBlock(block));
        }
    }

    @AfterAll
    static void restoreMappings() throws Exception {
        if (savedBlocks != null) {
            restoreRegistry(Block.blockRegistry, savedBlocks);
        }
        if (savedItems != null) {
            restoreRegistry(Item.itemRegistry, savedItems);
        }
    }

    private static EntityPlayer wrenchPlayer(VaultBlockWorld world) throws Exception {
        EntityPlayer player = (EntityPlayer) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(player);
        player.capabilities = new PlayerCapabilities();
        player.posX = 0.5D;
        player.posY = 10.0D;
        player.posZ = 0.5D;
        return player;
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> breakVault(BlockVaultStorage block, VaultBlockWorld world, String mode)
        throws Exception {
        List<ItemStack> drops = new ArrayList<ItemStack>();
        if ("wrench".equals(mode)) {
            EntityPlayer player = wrenchPlayer(world);
            assertTrue(PartWrenchLogic.dismantle(world, 0, 10, 0, player), "wrench refused the vault");
            for (ItemStack stack : player.inventory.mainInventory) {
                if (stack != null) {
                    drops.add(stack.copy());
                }
            }
            return drops;
        }
        Method capture = Block.class.getDeclaredMethod("captureDrops", boolean.class);
        capture.setAccessible(true);
        capture.invoke(block, Boolean.TRUE);
        try {
            if ("hand".equals(mode)) {
                assertTrue(block.removedByPlayer(world, null, 0, 10, 0, true));
            } else {
                block.dropBlockAsItemWithChance(world, 0, 10, 0, 0, 1.0F, 0);
                block.onBlockExploded(world, 0, 10, 0, null);
            }
            List<ItemStack> captured = (List<ItemStack>) capture.invoke(block, Boolean.FALSE);
            if (captured != null) {
                for (ItemStack stack : captured) {
                    if (stack != null) {
                        drops.add(stack.copy());
                    }
                }
            }
        } finally {
            capture.invoke(block, Boolean.FALSE);
        }
        return drops;
    }

    private static void checkLargeVault(File worldDirectory, String mode, boolean expectFile) throws Exception {
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY);
        VaultBlockWorld world = VaultBlockWorld.create(worldDirectory);
        TileEntityItemVault vault = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        Item item = VaultTestSupport.item(64);
        for (int i = 0; i < KINDS; i++) {
            assertEquals(2L, vault.insertKey(ItemKey.of(VaultTestSupport.stack(item, 1, 0, "k", i)), 2L, false));
        }
        vault.state()
            .setPriority(77);
        world.put(0, 10, 0, block, vault);

        List<ItemStack> drops = breakVault(block, world, mode);
        assertFalse(drops.isEmpty(), mode + " dropped nothing");
        File folder = new File(worldDirectory, VaultContentFiles.DIRECTORY);
        int references = 0;
        long restored = 0L;
        int placed = 0;
        EntityPlayer placer = null;
        for (ItemStack drop : drops) {
            NBTTagCompound blockTag = drop.stackTagCompound == null ? null
                : drop.stackTagCompound.getCompoundTag("BlockEntityTag");
            if (blockTag != null && blockTag.hasKey("storeId", 8)) {
                references++;
                String id = blockTag.getString("storeId");
                long version = blockTag.getLong("storeVersion");
                if (expectFile) {
                    assertTrue(
                        VaultContentFiles.exists(folder, id, version),
                        mode + " item names a vault file that was not written");
                } else {
                    assertFalse(
                        VaultContentFiles.exists(folder, id, version),
                        mode + " item names a vault file on a folder that cannot be written");
                }
            }
            TileEntityItemVault next = (TileEntityItemVault) block.createNewTileEntity(world, 0);
            world.put(0, 12 + placed, 0, block, next);
            block.onBlockPlacedBy(world, 0, 12 + placed, 0, placer, drop);
            restored += next.stored();
            assertEquals(
                77,
                next.state()
                    .priority(),
                mode + " vault settings were lost");
            placed++;
        }
        if (expectFile) {
            assertEquals(1, references, mode + " large vault must drop one file reference");
            assertEquals(1, drops.size(), mode + " large vault must drop one item");
        } else {
            assertEquals(0, references, mode + " no item may name a missing file");
        }
        assertEquals(2L * KINDS, restored, mode + " vault contents lost");
    }

    @Test
    void largeVaultFileReferencesSurviveHandWrenchAndExplosion(@TempDir Path temp) throws Exception {
        for (String mode : new String[] { "hand", "wrench", "explosion" }) {
            File directory = temp.resolve(mode)
                .toFile();
            assertTrue(directory.mkdirs());
            checkLargeVault(directory, mode, true);
        }
    }

    @Test
    void withoutAWrittenFileNoDismantledVaultItemNamesOne(@TempDir Path temp) throws Exception {
        for (String mode : new String[] { "hand", "wrench", "explosion" }) {
            File directory = temp.resolve(mode + "-blocked")
                .toFile();
            assertTrue(directory.mkdirs());
            assertTrue(new File(directory, VaultContentFiles.DIRECTORY).createNewFile());
            checkLargeVault(directory, mode, false);
        }
    }

    private static VaultContentPreparer.Prepared preparationOf(TileEntityVaultStorage vault) throws Exception {
        Field field = TileEntityVaultStorage.class.getDeclaredField("preparation");
        field.setAccessible(true);
        return (VaultContentPreparer.Prepared) field.get(vault);
    }

    private static void assertSettings(ItemStack stack, int priority, String message) {
        NBTTagCompound settings = BlockSettings.settingsOfItem(stack);
        assertNotNull(settings, message + ": missing BlockSettings on the item");
        assertEquals(priority, settings.getInteger("priority"), message + ": priority changed");
    }

    @Test
    void aVaultDismantledWhileItsPreparedFileIsBeingWrittenKeepsSettingsAndNamesThatFile(@TempDir Path temp)
        throws Exception {
        for (String mode : new String[] { "hand", "wrench", "explosion" }) {
            File directory = temp.resolve(mode + "-prepared-file")
                .toFile();
            assertTrue(directory.mkdirs());
            BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY);
            VaultBlockWorld world = VaultBlockWorld.create(directory);
            TileEntityItemVault vault = (TileEntityItemVault) block.createNewTileEntity(world, 0);
            Item item = VaultTestSupport.item(64);
            for (int i = 0; i < KINDS; i++) {
                assertEquals(2L, vault.insertKey(ItemKey.of(VaultTestSupport.stack(item, 1, 0, "k", i)), 2L, false));
            }
            vault.state()
                .setPriority(77);
            world.put(0, 10, 0, block, vault);
            vault.writeToNBT(new NBTTagCompound());
            assertNotNull(vault.contentId(), "the first large vault file was not written");
            long writtenBefore = vault.savedVersion();
            ItemKey extra = ItemKey.of(VaultTestSupport.stack(item, 1, 0, "extra", 0));
            assertEquals(1L, vault.insertKey(extra, 1L, false));

            VaultContentPreparer.Prepared prepared = preparationOf(vault);
            assertNotNull(prepared, mode + ": changing the large vault did not prepare a file");
            String id = prepared.id;
            long version = prepared.fileVersion;
            File folder = new File(directory, VaultContentFiles.DIRECTORY);
            assertFalse(
                VaultContentFiles.exists(folder, id, version),
                mode + ": the prepared file must still be unflushed before it is needed");

            long storedBeforePick = vault.stored();
            ItemStack picked = block.getPickBlock(null, world, 0, 10, 0, null);
            assertNotNull(picked);
            assertEquals(0L, VaultStorage.storedInItem(picked), "creative pick-block must not copy contents");
            assertSettings(picked, 77, mode + " pick-block");
            assertEquals(storedBeforePick, vault.stored(), "pick-block must not empty the vault");
            assertFalse(
                VaultContentFiles.exists(folder, id, version),
                mode + ": pick-block must not write or name the prepared file");
            assertEquals(writtenBefore, vault.savedVersion(), mode + ": pick-block changed the vault version");

            List<ItemStack> drops = breakVault(block, world, mode);
            assertEquals(1, drops.size(), mode + ": a prepared vault must drop one reference item");
            ItemStack drop = drops.get(0);
            assertSettings(drop, 77, mode + " dismantle");
            NBTTagCompound blockTag = drop.stackTagCompound.getCompoundTag("BlockEntityTag");
            assertEquals(id, blockTag.getString("storeId"), mode + ": the drop must name the vault file id");
            assertEquals(
                version,
                blockTag.getLong("storeVersion"),
                mode + ": the drop must name the version that was actually written");
            assertTrue(
                VaultContentFiles.exists(folder, id, version),
                mode + ": an item names a file that is not on disk");
            assertEquals(2L * KINDS + 1L, VaultStorage.storedInItem(drop), mode + ": the drop lost contents");

            TileEntityItemVault restored = (TileEntityItemVault) block.createNewTileEntity(world, 0);
            world.put(0, 12, 0, block, restored);
            block.onBlockPlacedBy(world, 0, 12, 0, null, drop);
            assertEquals(
                77,
                restored.state()
                    .priority(),
                mode + ": the restored vault lost its settings");
            assertEquals(2L * KINDS + 1L, restored.stored(), mode + ": the restored vault lost contents");
            assertEquals(1L, restored.countOf(extra), mode + ": the change prepared before dismantling is there");
        }
    }

    @Test
    void aPreparedFileThatCannotBeWrittenMakesNoItemNameAMissingFile(@TempDir Path temp) throws Exception {
        for (String mode : new String[] { "hand", "wrench" }) {
            File directory = temp.resolve(mode + "-prepared-blocked")
                .toFile();
            assertTrue(directory.mkdirs());
            BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.SINGULARITY);
            VaultBlockWorld world = VaultBlockWorld.create(directory);
            TileEntityItemVault vault = (TileEntityItemVault) block.createNewTileEntity(world, 0);
            Item item = VaultTestSupport.item(64);
            for (int i = 0; i < KINDS; i++) {
                assertEquals(2L, vault.insertKey(ItemKey.of(VaultTestSupport.stack(item, 1, 0, "k", i)), 2L, false));
            }
            vault.state()
                .setPriority(77);
            world.put(0, 10, 0, block, vault);
            vault.writeToNBT(new NBTTagCompound());
            assertNotNull(vault.contentId());
            ItemKey extra = ItemKey.of(VaultTestSupport.stack(item, 1, 0, "extra", 0));
            assertEquals(1L, vault.insertKey(extra, 1L, false));
            VaultContentPreparer.Prepared prepared = preparationOf(vault);
            assertNotNull(prepared, mode + ": changing the large vault did not prepare a file");

            File folder = new File(directory, VaultContentFiles.DIRECTORY);
            File moved = new File(directory, VaultContentFiles.DIRECTORY + "_moved");
            assertTrue(folder.renameTo(moved), mode + ": could not move the vault folder away");
            assertTrue(folder.createNewFile(), mode + ": could not block the vault folder");

            List<ItemStack> drops = breakVault(block, world, mode);
            assertFalse(drops.isEmpty(), mode + ": breaking dropped nothing");
            long restored = 0L;
            for (int i = 0; i < drops.size(); i++) {
                ItemStack drop = drops.get(i);
                assertSettings(drop, 77, mode + " inline part " + i);
                NBTTagCompound blockTag = drop.stackTagCompound == null ? null
                    : drop.stackTagCompound.getCompoundTag("BlockEntityTag");
                assertFalse(
                    blockTag != null && blockTag.hasKey("storeId", 8),
                    mode + ": no item may name a file that could not be written");
                TileEntityItemVault next = (TileEntityItemVault) block.createNewTileEntity(world, 0);
                world.put(0, 12 + i, 0, block, next);
                block.onBlockPlacedBy(world, 0, 12 + i, 0, null, drop);
                assertEquals(
                    77,
                    next.state()
                        .priority(),
                    mode + ": an inline part lost its settings");
                restored += next.stored();
            }
            assertEquals(2L * KINDS + 1L, restored, mode + ": the inline parts lost or doubled contents");
        }
    }

    @Test
    void breakingByPlayerDropsTheStoredContentsOnce() throws Exception {
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC);
        Item item = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(item, 1, 2, "owner", 17));
        VaultBlockWorld world = VaultBlockWorld.create();
        TileEntityItemVault tile = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        tile.insertKey(key, 1234L, false);
        world.put(0, 10, 0, block, tile);

        List<ItemStack> drops = Capture.run(block, new Runnable() {

            @Override
            public void run() {
                assertTrue(block.removedByPlayer(world, null, 0, 10, 0, true));
            }
        });
        assertFalse(world.blockExists(0, 10, 0), "the block must be removed");
        assertEquals(1, drops.size(), "the stored block item is dropped once");
        ItemStack drop = drops.get(0);
        assertNotNull(drop);
        assertEquals(1234L, VaultStorage.storedInItem(drop));

        // The later harvestBlock call must not drop a second, empty block item.
        List<ItemStack> afterHarvest = Capture.run(block, new Runnable() {

            @Override
            public void run() {
                block.harvestBlock(world, null, 0, 10, 0, 0);
            }
        });
        assertTrue(afterHarvest.isEmpty());

        TileEntityItemVault placed = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        assertTrue(VaultStorage.applyItemStore(drop, placed));
        assertEquals(1234L, placed.stored());
        assertEquals(1234L, placed.countOf(key));
    }
}
